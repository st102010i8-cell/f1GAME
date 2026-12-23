#!/usr/bin/env python3
"""Build java/web/src/main/webapp/lib/assets.js: the few external (CC0) art files, shrunk to what the game needs.

Usage:  python3 tools/build_assets.py SRC          (needs: pip install pillow numpy fast-simplification)
SRC holds the unpacked downloads (see CREDITS.md):
  leafy_grass_diff_4k.jpg, sand_03_diff_4k.jpg, concrete_wall_009_diff_4k.jpg,
  asphalt_track_diff_4k.jpg, asphalt_track_disp_4k.png                          (Poly Haven, anywhere below SRC)
  glTF/*.gltf, *.bin, *.png                                                     (Quaternius Stylized Nature MegaKit)

Output: window.G26A = {tex: {name: data URL}, geo: {name: {v, i, n}}}
  tex  ground detail (neutral grey, tileable, multiplied by the track's own colour), concrete wall, leaf atlas, far trees
  geo  vertices 12 bytes each: int16 xyz (1/2000 m), int8 normal xyz, uint8 shade, uint8 uv; leaf cards are quads
       (4 vertices each, most important first, so a lower quality draws only the first n), trunks have an index i
"""
import base64, io, json, pathlib, sys
import numpy as np
from PIL import Image, ImageDraw, ImageFilter
import fast_simplification

src = pathlib.Path(sys.argv[1])
out = pathlib.Path(__file__).resolve().parent.parent / 'java/web/src/main/webapp/lib/assets.js'
rng = np.random.default_rng(26)
find = lambda n: next(src.rglob(n))
b64 = lambda b: base64.b64encode(b).decode()
T, G = {}, {}


def data(im, fmt, **k):
    f = io.BytesIO()
    im.save(f, fmt, **k)
    return f"data:image/{fmt.lower()};base64,{b64(f.getvalue())}"


def wrap_blur(a, r):
    """Gaussian blur of a tileable H×W×C float array."""
    h, w = a.shape[:2]
    g = np.exp(-2 * (np.pi * r) ** 2 * (np.fft.fftfreq(h)[:, None] ** 2 + np.fft.rfftfreq(w)[None] ** 2))
    return np.stack([np.fft.irfft2(np.fft.rfft2(a[..., c]) * g, s=(h, w)) for c in range(a.shape[2])], 2)


def detail(name, size, chroma, gain, blur):
    """Colour photo → neutral detail: divide by the blurred photo (no visible tiling), keep a little of the hue."""
    im = Image.open(find(name))
    im.draft('RGB', (size * 2, size * 2))
    a = np.asarray(im.convert('RGB').resize((size, size), Image.LANCZOS), float) / 255
    d = a / np.maximum(wrap_blur(a, blur), .02)
    l = d.mean(2, keepdims=True)
    d = 1 + (l - 1) * gain + (d - l) * chroma
    d *= 1 / d.mean((0, 1))
    return Image.fromarray(np.clip(d * 127.5, 0, 255).astype('uint8'))


T['grass'] = data(detail("leafy_grass_diff_4k.jpg", 512, .30, 1.0, 40), 'JPEG', quality=72)
T['sand'] = data(detail('sand_03_diff_4k.jpg', 512, .6, 1.7, 40), 'JPEG', quality=72)

# asphalt: the photo levelled to the game's road colour, and its normals from the height map (tile = 2.7 m)
d = np.asarray(detail('asphalt_track_diff_4k.jpg', 512, .22, .62, 24), float) / 127.5
T['road'] = data(Image.fromarray(np.clip(d * [60, 63, 67], 0, 255).astype('uint8')), 'JPEG', quality=80)
h = np.asarray(Image.open(find('asphalt_track_disp_4k.png')), float).reshape(1024, 4, 1024, 4).mean((1, 3)).reshape(512, 2, 512, 2).mean((1, 3))
h = (h - wrap_blur(h[..., None], 12)[..., 0]) / h.std()
h = wrap_blur(h[..., None], .6)[..., 0]
nx, ny = (np.roll(h, 1, 1) - np.roll(h, -1, 1)) * .55, (np.roll(h, 1, 0) - np.roll(h, -1, 0)) * .55
l = np.sqrt(nx * nx + ny * ny + 1)
T['roadN'] = data(Image.fromarray(np.clip(np.dstack([128 + 127 * nx / l, 128 + 127 * ny / l, 128 + 127 / l]), 0, 255).astype('uint8')), 'JPEG', quality=50)

# concrete wall: one row of cast panels = 4 m × 1.1 m of wall
im = Image.open(find('concrete_wall_009_diff_4k.jpg')).convert('RGB')
im = im.crop((0, 1370, 4096, 2720)).resize((512, 144), Image.LANCZOS)
a = np.asarray(im, float)
a = (a.mean(2, keepdims=True) * .55 + a * .45) * 1.04
a[:7] = a[:7] * .55 + 235 * .45                                   # lit top edge
a[-22:] *= np.linspace(1, .62, 22)[:, None, None]                # dirty foot
for _ in range(9):                                               # tyre scuffs
    y, x, n = rng.integers(70, 118), rng.integers(10, 380), rng.integers(40, 120)
    a[y:y + 2, x:x + n] *= .90
T['wall'] = data(Image.fromarray(np.clip(a, 0, 255).astype('uint8')), 'JPEG', quality=80)

# ---- leaf atlas (512×256, grey + alpha): left broad-leaf cluster, right conifer branch ----
S = 256


def mask(name):
    m = Image.open(find(name)).convert('RGBA').getchannel('A')
    return m.crop(m.getbbox())


leaf = mask('Leaves_NormalTree_C.png')
g, al = np.full((S, S), 150.), np.zeros((S, S))
for k in range(17):
    s = int(S * rng.uniform(.34, .46))
    m = leaf.resize((s, s), Image.LANCZOS).rotate(rng.uniform(0, 360), Image.BICUBIC, expand=True)
    w, r = m.size[0], S * .30 * np.sqrt(rng.uniform())
    t = rng.uniform(0, 6.283)
    x, y = (int(np.clip(S / 2 + f(t) * r - w / 2, 3, S - w - 3)) for f in (np.cos, np.sin))
    m = np.asarray(m, float) / 255
    k0 = (150 + 95 * k / 16) * (1.08 - .22 * np.linspace(0, 1, w)[:, None])
    g[y:y + w, x:x + w] = g[y:y + w, x:x + w] * (1 - m) + k0 * m
    al[y:y + w, x:x + w] = np.maximum(al[y:y + w, x:x + w], m)
atlas = np.zeros((S, 2 * S, 2))
atlas[:, :S, 0], atlas[:, :S, 1] = g, al * 255
pm = Image.open(find('Leaf_Pine_C.png')).convert('RGBA').getchannel('A').resize((S, S), Image.LANCZOS)
pa = np.asarray(pm, float) / 255
yy, xx = np.mgrid[0:S, 0:S] / S
rib = np.abs(np.sin((yy * 1.0 - np.abs(xx - .5) * .9) * 62)) * .28           # needles running off the middle
atlas[:, S:, 0] = np.clip(250 * (.62 + rib + .55 * np.abs(xx - .5)), 0, 255)
atlas[:, S:, 1] = pa * 255 * np.where((rib < .05) & (np.abs(xx - .5) > .10), .35, 1)
T['leaf'] = data(Image.fromarray(np.clip(atlas, 0, 255).astype('uint8'), 'LA'), 'PNG', optimize=True)


# ---- trees ----
def load(name):
    p = find(name + '.gltf')
    g, b = json.loads(p.read_text()), p.with_suffix('.bin').read_bytes()

    def acc(i):
        a = g['accessors'][i]
        v, k = g['bufferViews'][a['bufferView']], {'VEC4': 4, 'VEC3': 3, 'VEC2': 2, 'SCALAR': 1}[a['type']]
        return np.frombuffer(b, {5126: '<f4', 5123: '<u2', 5125: '<u4'}[a['componentType']], a['count'] * k, v['byteOffset'] + a.get('byteOffset', 0)).reshape(-1, k)
    r = {}
    for p in g['meshes'][0]['primitives']:
        A, m = p['attributes'], g['materials'][p['material']]['name']
        r['bark' if 'Bark' in m else 'leaf'] = (acc(A['POSITION']).astype(float), acc(A['TEXCOORD_0']).astype(float), acc(p['indices']).ravel().astype(int).reshape(-1, 3))
    return r


def comps(n, tri):
    par = np.arange(n)

    def f(x):
        while par[x] != x:
            par[x] = par[par[x]]
            x = par[x]
        return x
    for t in tri:
        r = f(t[0])
        par[f(t[1])] = r
        par[f(t[2])] = r
    return np.array([f(i) for i in range(n)])


def cards(P, U, tri):
    """Every connected leaf piece → one flat quad: least-squares map from its picture coordinates to space."""
    q = []
    root = comps(len(P), tri)
    for r in np.unique(root):
        k = root == r
        u, p = U[k] - np.floor(U[k].min(0)), P[k]
        M = np.c_[u, np.ones(len(u))]
        c = np.linalg.lstsq(M, p, rcond=None)[0]
        q.append(np.array([[0, 0, 1], [1, 0, 1], [1, 1, 1], [0, 1, 1]]) @ c)
    return np.array(q)


def pack(pos, nrm, shade, uv):
    n = len(pos)
    d = np.zeros(n, dtype=[('p', '<i2', 3), ('n', 'i1', 3), ('s', 'u1'), ('t', 'u1', 2)])
    d['p'] = np.round(pos * 2000)
    d['n'] = np.round(nrm / (np.linalg.norm(nrm, axis=1, keepdims=True) + 1e-9) * 127)
    d['s'] = np.clip(shade * 200, 0, 255)
    d['t'] = np.round(uv * 255)
    return d.tobytes()


def spread(c, n):
    """Order: farthest-point first, so any prefix covers the whole crown."""
    o, d = [int(np.argmax(c[:, 1]))], np.full(len(c), 1e9)
    while len(o) < min(n, len(c)):
        d = np.minimum(d, np.linalg.norm(c - c[o[-1]], axis=1))
        o.append(int(np.argmax(d)))
    return o


SPR = {}


def tree(key, name, height, wide, pine=False, trunk=110, quads=220):
    m = load(name)
    top = max(v[0][:, 1].max() for v in m.values())
    sc = np.array([wide, 1, wide]) * height / top
    P, U, t = m['leaf']
    q = cards(P * sc, U, t)
    k = np.sqrt(max(1, len(q) / quads)) * .92 if len(q) > quads else 1   # fewer, larger cards
    q = q[spread(q.mean(1), quads)]
    q = q.mean(1, keepdims=True) + (q - q.mean(1, keepdims=True)) * k
    c = q.reshape(-1, 3)
    y0, y1 = c[:, 1].min(), c[:, 1].max()
    mid = np.array([0, y0 + (y1 - y0) * (.35 if pine else .45), 0])
    rad = np.linalg.norm((c - mid)[:, [0, 2]], axis=1)
    n = (c - mid) / np.array([1, 1.3 if pine else 1, 1]) + np.array([0, .25 * (y1 - y0) * .5, 0])
    h = (c[:, 1] - y0) / (y1 - y0)
    s = (.50 + .42 * h + .30 * rad / rad.max()) * np.repeat(rng.uniform(.88, 1.1, len(q)), 4)
    off, e = (.5, .498) if pine else (0, .498)
    uv = np.tile([[off + .002, .002], [off + e, .002], [off + e, .998], [off + .002, .998]], (len(q), 1))
    G[key] = {'v': b64(pack(c, n, s, uv)), 'n': len(q)}
    b = None
    if 'bark' in m:
        P, _, t = m['bark']
        P = P * sc
        _, ix, inv = np.unique(np.round(P, 3), axis=0, return_index=True, return_inverse=True)
        P, t = P[ix], inv.reshape(-1)[t]
        t = t[(t[:, 0] != t[:, 1]) & (t[:, 1] != t[:, 2]) & (t[:, 0] != t[:, 2])]
        root = comps(len(P), t)
        r, cnt = np.unique(root, return_counts=True)
        ext = [np.ptp(P[root == x], axis=0).max() for x in r]
        big = r[np.argsort(ext)[::-1][:5]]                       # trunk and main branches; twigs hide in the leaves
        t = t[np.isin(root[t[:, 0]], big)]
        P, t = fast_simplification.simplify(P.astype('f4'), t.astype('i4'), target_count=trunk)
        use, t = np.unique(t, return_inverse=True)
        P, t = P[use].astype(float), t.reshape(-1, 3)
        N = np.zeros_like(P)
        fn = np.cross(P[t[:, 1]] - P[t[:, 0]], P[t[:, 2]] - P[t[:, 0]])
        for k in range(3):
            np.add.at(N, t[:, k], fn)
        sh = 1.12 - .5 * np.clip((P[:, 1] - y0) / (y1 - y0), 0, 1)
        G[key + 'T'] = {'v': b64(pack(P, N, sh, np.zeros((len(P), 2)))), 'i': b64(t.astype('<u2').tobytes()), 'n': len(t)}
        b = (P, t, sh)
    SPR[key] = (c, uv, s, n / np.linalg.norm(n, axis=1, keepdims=True), b)
    print(key, name, 'cards', len(q), 'trunk', b is not None and len(b[1]), 'size', np.ptp(c, axis=0).round(1))


tree('pine', 'Pine_5', 13.2, .72, pine=True)
tree('oak', 'CommonTree_1', 11.4, 1.25)
tree('ash', 'CommonTree_3', 12.6, 1.05)
tree('birch', 'CommonTree_5', 13.0, .85)
tree('bush', 'Bush_Common', 1.7, 1.1, quads=70)


# ---- far trees: the same models drawn into a small picture (grey: leaves tinted by the point colour) ----
def sprite(key):
    c, uv, s, n, b = SPR[key]
    R, W = 384, 14.6
    z, L, A = np.full((R, R), -1e9), np.zeros((R, R)), np.zeros((R, R))
    at = np.asarray(Image.open(io.BytesIO(base64.b64decode(T['leaf'].split(',')[1]))), float)

    def tri(p, t, k, tex):
        x, y = (p[:, 0] / W + .5) * R, (1 - (p[:, 1] + .2) / W) * R
        x0, x1, y0, y1 = int(max(x.min(), 0)), int(min(x.max() + 1, R)), int(max(y.min(), 0)), int(min(y.max() + 1, R))
        d = (y[1] - y[2]) * (x[0] - x[2]) + (x[2] - x[1]) * (y[0] - y[2])
        if abs(d) < 1e-6 or x1 <= x0 or y1 <= y0:
            return
        Y, X = np.mgrid[y0:y1, x0:x1] + .5
        a = ((y[1] - y[2]) * (X - x[2]) + (x[2] - x[1]) * (Y - y[2])) / d
        e = ((y[2] - y[0]) * (X - x[2]) + (x[0] - x[2]) * (Y - y[2])) / d
        f = 1 - a - e
        zz, ok = a * p[0, 2] + e * p[1, 2] + f * p[2, 2], (a >= 0) & (e >= 0) & (f >= 0)
        v = a * k[0] + e * k[1] + f * k[2]
        if tex:
            U = np.clip((a * t[0, 0] + e * t[1, 0] + f * t[2, 0]) * 2 * S, 0, 2 * S - 1).astype(int)
            V = np.clip((a * t[0, 1] + e * t[1, 1] + f * t[2, 1]) * S, 0, S - 1).astype(int)
            ok &= at[V, U, 1] > 100
            v = v * at[V, U, 0] / 255
        w = (slice(y0, y1), slice(x0, x1))
        ok &= zz > z[w]
        z[w][ok], L[w][ok], A[w][ok] = zz[ok], v[ok], 255
    lit = s * (.62 + .38 * np.clip(n @ np.array([.4, .75, .5]), 0, 1))
    if b:
        for t in b[1]:
            tri(b[0][t], None, b[2][t] * .34, False)
    for i in range(0, len(c), 4):
        for k in ([0, 1, 2], [0, 2, 3]):
            j = [i + q for q in k]
            tri(c[j], uv[j], lit[j], True)
    f = A > 0                                                     # grow the colour under the transparent edge
    blur = lambda m: np.asarray(Image.fromarray(np.clip(m * 255, 0, 255).astype('uint8')).filter(ImageFilter.BoxBlur(6)), float) / 255
    L = np.where(f, L, blur(L * f) / np.maximum(blur(f * 1.), .01))
    im = np.dstack([np.clip(L * 225, 0, 255), A]).astype('uint8')
    return Image.fromarray(im, 'LA').resize((128, 128), Image.LANCZOS)


for k in ('pine', 'oak'):
    T['far_' + k] = data(sprite(k), 'PNG', optimize=True)

txt = '// 外部素材（CC0），由 tools/build_assets.py 產生，來源見 CREDITS.md\nwindow.G26A=' + json.dumps({'tex': T, 'geo': G}, separators=(',', ':')) + ';\n'
out.write_text(txt, encoding='utf-8')
for d in (T, G):
    print({k: len(v if isinstance(v, str) else json.dumps(v)) for k, v in d.items()})
print(out, len(txt))
