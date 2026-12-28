#!/usr/bin/env python3
"""Build java/web/src/main/webapp/lib/people.js: the people in the garage, on the podium and in the podium crowd.

Usage:  python3 tools/build_people.py ASSETS       (needs: pip install pillow numpy; about two minutes)
ASSETS is the assets folder of the npm package ara3d-data 1.4.0 (npm pack ara3d-data@1.4.0, then unpack): the MakeHuman
base mesh, body shapes, clothes and skins, all CC0 1.0 (see CREDITS.md). Its motion capture data is not used.

Output: window.G26P = {bind, fing, suit, formal, skin, grip}
  bind    world matrix (3 rows of 4) of each of the 35 bones in the bind pose, in the order of people/rig.py BN
  fing    offsets hand -> knuckles, knuckles -> finger middle, hand -> thumb, for the left and the right hand
  grip    the driver's left glove and sleeve holding the wheel (cockpit view, wheel coordinates, 4 bones: hand, forearm,
          index finger, thumb); joint = wrist, elbow, and the pivots and axes of the two fingers
  meshes  v = 22 bytes per vertex (int16 xyz 0.1 mm, int8 normal, uint8 zone, uint16 uv, 4 bones, 4 weights),
          i = one index list per level of detail (near, low quality, crowd), r = the parts in it: name -> [start, count],
          f = eight faces as int8 offsets (0.2 mm); tex/mask/norm = data URLs
"""
import json, pathlib, sys
if len(sys.argv) != 2:
    sys.exit(__doc__)
sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
from people.suit import *
from people import skin, grip

out = pathlib.Path(__file__).resolve().parent.parent / 'java/web/src/main/webapp/lib/people.js'
url = lambda kind, b: f'data:image/{kind};base64,{b64(b)}'
r5 = lambda a: [round(float(x), 5) for x in np.ravel(a)]
grey = lambda a: np.repeat(np.asarray(a)[..., None], 3, 2)

R = {'bind': [r5(np.c_[W0[n][0], W0[n][1]]) for n in BN], 'fing': [r5(d[s]) for s in 'LR' for d in (F1, F2, TH)]}

X, W, N, Ns, T, U, uv, legs, imp = suit_mesh()
m = Mesh()
m.add('suit', X, N, W, lods(X, T, U, (6000, 2400, 620), imp), uv, legs)
C, K, nm, _ = suit_tex(X, W, N, Ns, T, U, uv)
R['suit'] = {**m.out(), 'tex': url('jpeg', jpg(C, 80)), 'mask': url('png', png(K)), 'norm': url('jpeg', jpg(nm[::2, ::2], 80))}

X, W, N, T, U, uv = formal_mesh()
m = Mesh()
m.add('suit', X, N, W, lods(X, T, U, (4200, 1800, 500)), uv, 0)
c = img('outfit_male_elegantsuit01.jpg', 512)
c[:14] = c[20, 300]                                    # 角落的網址文字（不在任何面上）
R['formal'] = {**m.out(), 'tex': url('jpeg', jpg(c, 84))}

m, base = skin.skin_mesh()
C, K = skin.skin_tex(base)
R['skin'] = {**m.out(True), 'tex': url('jpeg', jpg(C, 82)), 'mask': url('png', png(K))}

m, C, K, nm, joint = grip.build()
R['grip'] = {**m.out(), 'tex': url('jpeg', jpg(C, 80)), 'mask': url('png', png(K)), 'norm': url('jpeg', jpg(nm, 78)), 'joint': joint}

js = ('/* 人物模型：由 tools/build_people.py 從 MakeHuman 的資料產生（CC0 1.0，來源見 CREDITS.md） */\nwindow.G26P=' + json.dumps(R, separators=(',', ':')) + ';\n')
out.write_text(js, encoding='utf-8')
for k in ('suit', 'formal', 'skin', 'grip'):
    print(k, R[k]['n'], 'vertices', R[k]['r'], {q: len(v) for q, v in R[k].items() if isinstance(v, str)})
print(out, len(js), 'bytes')
