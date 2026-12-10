package com.grid2026.track;

import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g3d.Material;
import com.badlogic.gdx.graphics.g3d.Model;
import com.badlogic.gdx.graphics.g3d.attributes.BlendingAttribute;
import com.badlogic.gdx.graphics.g3d.attributes.ColorAttribute;
import com.badlogic.gdx.graphics.g3d.attributes.DepthTestAttribute;
import com.badlogic.gdx.graphics.g3d.attributes.IntAttribute;
import com.badlogic.gdx.graphics.g3d.attributes.TextureAttribute;
import com.badlogic.gdx.graphics.g3d.utils.ModelBuilder;
import com.badlogic.gdx.utils.Array;
import com.grid2026.util.MathUtil;
import com.grid2026.util.MeshData;
import com.grid2026.util.ShadeAttribute;

/**
 * 把 {@link Track} 的資料做成 3D 網格：草地地形、緩衝區、路面、橡膠痕、白線、路緣石、護牆、天空球。
 *
 * <p>對應原版 js/track-scene.js 的 trackBuildSteps()。所有沿賽道的表面都用同一組「列」（{@link #buildRows}）：
 * 直道與緩彎每個取樣點 2 列（1.25 m），半徑小於 60 m 的彎 3 列（0.83 m），各表面邊緣剛好對齊。
 * 每個表面的偏移、高度抬升、貼圖長度都照原版數值：</p>
 * <pre>
 *   緩衝區  HWA-0.5 → 護牆+0.25    y+0.000  每 14 m 一張貼圖
 *   路面    -HWA → +HWA            y+0.030  每 8 m
 *   橡膠痕  賽車線 ±1.7            y+0.055  每 16 m（半透明）
 *   白線    HWA-0.45 → HWA-0.2     y+0.065  （不受光）
 *   路緣石  HWA → min(HWA+1.3, 護牆-0.2)，只在 |曲率| &gt; 1/260 處  y+0.075  每 3 m 一組紅白
 *   護牆    護牆距離+0.5，頂端路面上 1.1 m，底部埋進地面 0.4 m，顏色 0x2f3a46
 * </pre>
 * <p>建構分成數個步驟（{@link #buildStep}），網頁版載入畫面才能逐步更新進度。</p>
 */
public final class TrackMeshBuilder {

    /** 沿賽道取樣的函式（給第 i 個取樣點，回傳橫向偏移）。 */
    private interface SampleFn {
        float at(int i);
    }

    /** 沿賽道的開關（第 i 個取樣點這裡要不要畫）。 */
    private interface SampleFilter {
        boolean on(int i);
    }

    private final Track tr;
    private final TrackTextures tex;
    /** 產生出來的模型（由 {@link com.grid2026.race.TrackScene} 擁有並釋放）。 */
    public final Array<Model> models = new Array<>();

    // 列：第 c 列在取樣點 ROWI[c] 與下一點之間比例 ROWT[c] 的地方
    private int[] rowI;
    private float[] rowT;
    private int nRow;

    // 地形網格
    private int gnx, gnz;
    private float gx0, gz0, gsx, gsz;
    private float[] gy;

    public static final int BUILD_STEPS = 6;

    public TrackMeshBuilder(Track track, TrackTextures textures) {
        this.tr = track;
        this.tex = textures;
    }

    public static String stepName(int step) {
        switch (step) {
            case 0: return "產生地形高度";
            case 1: return "產生地形高度";
            case 2: return "鋪設草地";
            case 3: return "鋪設路面與緩衝區";
            case 4: return "畫上白線與路緣石";
            default: return "架設護牆";
        }
    }

    public void buildStep(int step) {
        switch (step) {
            case 0: buildRows(); terrainHeights(0, 2); break;
            case 1: terrainHeights(1, 2); carveGround(); break;
            case 2: groundModel(); break;
            case 3: roadAndRunoff(); break;
            case 4: linesAndKerbs(); break;
            default: walls(); sky(); break;
        }
    }

    // ------------------------------------------------------------------
    // 列
    // ------------------------------------------------------------------

    private void buildRows() {
        int n = tr.n;
        int[] sub = new int[n];
        int cnt = 0;
        for (int i = 0; i < n; i++) {
            float k = Math.max(Math.abs(tr.ks[i]), Math.abs(tr.ks[(i + 1) % n]));
            sub[i] = k > 1f / 60 ? (int) Math.ceil(tr.ds / 1.0) : 2;
            cnt += sub[i];
        }
        rowI = new int[cnt + 1];
        rowT = new float[cnt + 1];
        int c = 0;
        for (int i = 0; i < n; i++) {
            for (int k = 0; k < sub[i]; k++) {
                rowI[c] = i;
                rowT[c] = k / (float) sub[i];
                c++;
            }
        }
        rowI[c] = 0;
        rowT[c] = 0;
        nRow = c + 1;
    }

    /**
     * 沿賽道的帶狀網格（原版 ribbon）。f0/f1 = 左右邊的橫向偏移，yo = 抬升高度，uLen = 沿賽道每幾公尺一張貼圖，
     * filter = 哪些取樣點要畫（null = 全部），vs = 橫向每幾公尺一張貼圖（0 = 0..1 貼滿），cols = 橫向分幾格。
     */
    private MeshData ribbon(SampleFn f0, SampleFn f1, float yo, float uLen, SampleFilter filter, float vs, int cols) {
        int n = tr.n;
        int W = cols + 1;
        MeshData md = new MeshData(nRow * W);
        int v = 0, run = -1;
        for (int c = 0; c < nRow; c++) {
            int i = rowI[c];
            float t = rowT[c];
            int j = (i + 1) % n;
            boolean on = filter == null || (filter.on(i) && (t == 0 || filter.on(j)));
            if (!on) { run = -1; continue; }
            if (run < 0) run = v;
            float d0 = t != 0 ? MathUtil.lerp(f0.at(i), f0.at(j), t) : f0.at(i);
            float d1 = t != 0 ? MathUtil.lerp(f1.at(i), f1.at(j), t) : f1.at(i);
            float y = (t != 0 ? tr.surfY(i, t) : tr.py[i]) + yo;
            float u = (c == nRow - 1 ? tr.tl : (i + t) * tr.ds) / uLen;
            float px = tr.px[i], pz = tr.pz[i], nx = tr.nx[i], nz = tr.nz[i];
            if (t != 0) {
                px = MathUtil.lerp(tr.px[i], tr.px[j], t);
                pz = MathUtil.lerp(tr.pz[i], tr.pz[j], t);
                nx = MathUtil.lerp(tr.nx[i], tr.nx[j], t);
                nz = MathUtil.lerp(tr.nz[i], tr.nz[j], t);
                float l = MathUtil.hypot(nx, nz);
                if (l == 0) l = 1;
                nx /= l;
                nz /= l;
            }
            for (int q = 0; q <= cols; q++) {
                float d = d0 + (d1 - d0) * q / cols;
                md.vertex(px + nx * d, y, pz + nz * d, u, vs != 0 ? d / vs : q / (float) cols);
            }
            v += W;
            if (v - run >= 2 * W) {
                int p = v - 2 * W;
                for (int q = 0; q < cols; q++) {
                    int a = p + q, b = p + W + q;
                    md.tri(a, b, a + 1);
                    md.tri(a + 1, b, b + 1);
                }
            }
        }
        md.computeNormals();
        return md;
    }

    // ------------------------------------------------------------------
    // 地形
    // ------------------------------------------------------------------

    private void terrainHeights(int part, int parts) {
        if (gy == null) {
            float mg = 450;
            float bx0 = tr.minX - mg, bx1 = tr.maxX + mg, bz0 = tr.minZ - mg, bz1 = tr.maxZ + mg;
            gnx = (int) Math.ceil((bx1 - bx0) / tr.tcell);
            gnz = (int) Math.ceil((bz1 - bz0) / tr.tcell);
            gx0 = bx0;
            gz0 = bz0;
            gsx = (bx1 - bx0) / gnx;
            gsz = (bz1 - bz0) / gnz;
            gy = new float[(gnx + 1) * (gnz + 1)];
        }
        int a0 = (gnz + 1) * part / parts, a1 = (gnz + 1) * (part + 1) / parts;
        for (int a = a0; a < a1; a++) {
            for (int b = 0; b <= gnx; b++) {
                float x = gx0 + b * gsx, z = gz0 + a * gsz;
                gy[a * (gnx + 1) + b] = tr.terrainH(x, z) - 0.35f;
            }
        }
    }

    /** 畫出來的地面在 (x,z) 的高度：與網格三角形完全相同（原版 meshGroundY）。 */
    public float meshGroundY(float x, float z) {
        float fx = MathUtil.clamp((x - gx0) / gsx, 0, gnx - 1e-4f), fz = MathUtil.clamp((z - gz0) / gsz, 0, gnz - 1e-4f);
        int b = (int) Math.floor(fx), a = (int) Math.floor(fz);
        float u = fx - b, v = fz - a;
        float y0 = gy[a * (gnx + 1) + b], y1 = gy[a * (gnx + 1) + b + 1], y2 = gy[(a + 1) * (gnx + 1) + b], y3 = gy[(a + 1) * (gnx + 1) + b + 1];
        return u + v <= 1 ? y0 + u * (y1 - y0) + v * (y2 - y0) : y3 + (1 - u) * (y2 - y3) + (1 - v) * (y1 - y3);
    }

    /** 把網格頂點壓到點 (x,z) 以下 ymax（只往下移，一次就能滿足所有點）。 */
    private void lower(float x, float z, float ymax) {
        float fx = (x - gx0) / gsx, fz = (z - gz0) / gsz;
        if (fx < 0 || fz < 0 || fx >= gnx || fz >= gnz) return;
        float y = meshGroundY(x, z);
        if (y <= ymax) return;
        int b = (int) Math.floor(fx), a = (int) Math.floor(fz);
        float ex = y - ymax;
        int[] vs = fx - b + fz - a <= 1 ? new int[] {a, b, a, b + 1, a + 1, b} : new int[] {a, b + 1, a + 1, b, a + 1, b + 1};
        for (int k = 0; k < 6; k += 2) gy[vs[k] * (gnx + 1) + vs[k + 1]] -= ex;
    }

    /** 地面至少在每個路面、路緣石、緩衝區點下方 0.4 m（原版的 carve 步驟）。 */
    private void carveGround() {
        TrackPos tp = new TrackPos();
        int n = tr.n;
        for (int c = 0; c < n * 2; c += 2) {
            int i = c >> 1;
            float sv = c * tr.ds / 2, dl = tr.wl[i] + 0.25f, dr = tr.wr[i] + 0.25f;
            int M = (int) Math.ceil((dl + dr) / 2.5f);
            for (int k = 0; k <= M; k++) {
                float d = -dr + k * (dl + dr) / M;
                tr.at(sv, d, tp);
                lower(tp.x, tp.z, tp.y - 0.4f);
            }
        }
    }

    private void groundModel() {
        Material gm = new Material("ground", TextureAttribute.createDiffuse(tex.ground));
        ModelBuilder mb = new ModelBuilder();
        mb.begin();
        // 依列切成幾塊，每塊不超過 16 位元索引上限
        int rowsPer = Math.max(1, MeshData.MAX_VERTS / (gnx + 1) - 1);
        int part = 0;
        for (int a0 = 0; a0 < gnz; a0 += rowsPer) {
            int a1 = Math.min(gnz, a0 + rowsPer);
            MeshData md = new MeshData((a1 - a0 + 1) * (gnx + 1));
            for (int a = a0; a <= a1; a++) {
                for (int b = 0; b <= gnx; b++) {
                    float x = gx0 + b * gsx, z = gz0 + a * gsz, y = gy[a * (gnx + 1) + b];
                    // 法線：用相鄰高度的中央差分
                    float hl = gy[a * (gnx + 1) + Math.max(0, b - 1)], hr = gy[a * (gnx + 1) + Math.min(gnx, b + 1)];
                    float hd = gy[Math.max(0, a - 1) * (gnx + 1) + b], hu = gy[Math.min(gnz, a + 1) * (gnx + 1) + b];
                    float ddx = (hr - hl) / (2 * gsx), ddz = (hu - hd) / (2 * gsz);
                    float l = (float) Math.sqrt(ddx * ddx + 1 + ddz * ddz);
                    md.vertex(x, y, z, -ddx / l, 1 / l, -ddz / l, x / 50, z / 50);
                }
            }
            int W = gnx + 1;
            for (int a = 0; a < a1 - a0; a++) {
                for (int b = 0; b < gnx; b++) {
                    int i0 = a * W + b, i1 = i0 + 1, i2 = i0 + W, i3 = i2 + 1;
                    md.tri(i0, i2, i1);
                    md.tri(i1, i2, i3);
                }
            }
            md.addTo(mb, "ground" + (part++), gm);
        }
        // 外圍延伸到 5 km 的平地（原版 flat()），高度 = 平均高度 - 0.35
        float far = 5000, yf = tr.havg - 0.35f;
        float bx0 = gx0, bx1 = gx0 + gnx * gsx, bz0 = gz0, bz1 = gz0 + gnz * gsz;
        flat(mb, gm, bx0 - far, bx0, bz0 - far, bz1 + far, yf, 0);
        flat(mb, gm, bx1, bx1 + far, bz0 - far, bz1 + far, yf, 1);
        flat(mb, gm, bx0, bx1, bz0 - far, bz0, yf, 2);
        flat(mb, gm, bx0, bx1, bz1, bz1 + far, yf, 3);
        models.add(mb.end());
    }

    private static void flat(ModelBuilder mb, Material m, float xa, float xb, float za, float zb, float y, int k) {
        MeshData md = new MeshData(4);
        int a = md.vertex(xa, y, za, 0, 1, 0, xa / 50, za / 50);
        int b = md.vertex(xb, y, za, 0, 1, 0, xb / 50, za / 50);
        int c = md.vertex(xa, y, zb, 0, 1, 0, xa / 50, zb / 50);
        int d = md.vertex(xb, y, zb, 0, 1, 0, xb / 50, zb / 50);
        md.tri(a, c, b);
        md.tri(b, c, d);
        md.addTo(mb, "flat" + k, m);
    }

    // ------------------------------------------------------------------
    // 路面、緩衝區、白線、路緣石
    // ------------------------------------------------------------------

    private static Material texMat(String id, Texture t) {
        return new Material(id, TextureAttribute.createDiffuse(t), IntAttribute.createCullFace(GL20.GL_NONE));
    }

    private void roadAndRunoff() {
        final Track t = tr;
        ModelBuilder mb = new ModelBuilder();
        mb.begin();
        Material rm = texMat("runoff", tex.runoff);
        ribbon(i -> t.hwa[i] - 0.5f, i -> t.wl[i] + 0.25f, 0.0f, 14, null, 14, 2).addTo(mb, "runoffL", rm);
        ribbon(i -> -t.wr[i] - 0.25f, i -> -t.hwa[i] + 0.5f, 0.0f, 14, null, 14, 2).addTo(mb, "runoffR", rm);
        ribbon(i -> -t.hwa[i], i -> t.hwa[i], 0.03f, 8, null, 8, 2).addTo(mb, "road", texMat("road", tex.asphalt));
        // 賽車線上的橡膠痕：半透明、不寫深度
        Material rub = new Material("rubber", TextureAttribute.createDiffuse(tex.rubber), ShadeAttribute.unlit(),
                new BlendingAttribute(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA),
                new DepthTestAttribute(GL20.GL_LEQUAL, false), IntAttribute.createCullFace(GL20.GL_NONE));
        ribbon(i -> t.line[i] - 1.7f, i -> t.line[i] + 1.7f, 0.055f, 16, null, 0, 3).addTo(mb, "rubber", rub);
        models.add(mb.end());
    }

    private void linesAndKerbs() {
        final Track t = tr;
        ModelBuilder mb = new ModelBuilder();
        mb.begin();
        Material line = new Material("line", ColorAttribute.createDiffuse(0xf0 / 255f, 0xf0 / 255f, 0xf0 / 255f, 1f),
                ShadeAttribute.unlit(), IntAttribute.createCullFace(GL20.GL_NONE));
        ribbon(i -> t.hwa[i] - 0.45f, i -> t.hwa[i] - 0.2f, 0.065f, 10, null, 0, 1).addTo(mb, "lineL", line);
        ribbon(i -> -t.hwa[i] + 0.2f, i -> -t.hwa[i] + 0.45f, 0.065f, 10, null, 0, 1).addTo(mb, "lineR", line);
        SampleFilter kerbOn = i -> Math.abs(t.ks[i]) > 1f / 260;
        Material km = texMat("kerb", tex.kerb);
        ribbon(i -> t.hwa[i], i -> Math.min(t.hwa[i] + 1.3f, t.wl[i] - 0.2f), 0.075f, 3, kerbOn, 0, 1).addTo(mb, "kerbL", km);
        ribbon(i -> -Math.min(t.hwa[i] + 1.3f, t.wr[i] - 0.2f), i -> -t.hwa[i], 0.075f, 3, kerbOn, 0, 1).addTo(mb, "kerbR", km);
        models.add(mb.end());
    }

    // ------------------------------------------------------------------
    // 護牆
    // ------------------------------------------------------------------

    private float wallOff(int i, int side) {
        return (side > 0 ? tr.wl[i] : -tr.wr[i]) + side * 0.5f;
    }

    /** 一側護牆（原版 wallGeo）：頂端路面上 1.1 m，底部比地面再低 0.4 m（也檢查與前後點的中點），所以永遠立在地上。 */
    private MeshData wallGeo(int side) {
        int n = tr.n;
        MeshData md = new MeshData((n + 1) * 2);
        for (int c = 0; c <= n; c++) {
            int i = c % n;
            float d = wallOff(i, side);
            float x = tr.px[i] + tr.nx[i] * d, z = tr.pz[i] + tr.nz[i] * d;
            int h = (i - 1 + n) % n, j = (i + 1) % n;
            float dh = wallOff(h, side), dj = wallOff(j, side);
            float xa = tr.px[h] + tr.nx[h] * dh, za = tr.pz[h] + tr.nz[h] * dh;
            float xb = tr.px[j] + tr.nx[j] * dj, zb = tr.pz[j] + tr.nz[j] * dj;
            float bot = Math.min(Math.min(tr.py[i] - 0.6f, meshGroundY(x, z)),
                    Math.min(meshGroundY((x + xa) / 2, (z + za) / 2), meshGroundY((x + xb) / 2, (z + zb) / 2))) - 0.4f;
            float u = c * tr.ds;
            md.vertex(x, bot, z, u, 0);
            md.vertex(x, tr.py[i] + 1.1f, z, u, 1);
            if (c > 0) {
                int v = c * 2;
                md.tri(v - 2, v, v - 1);
                md.tri(v - 1, v, v + 1);
            }
        }
        md.computeNormals();
        return md;
    }

    private void walls() {
        int col = tr.def.theme.wall;
        Material wm = new Material("wall", ColorAttribute.createDiffuse(MathUtil.r(col), MathUtil.g(col), MathUtil.b(col), 1f),
                IntAttribute.createCullFace(GL20.GL_NONE));
        ModelBuilder mb = new ModelBuilder();
        mb.begin();
        wallGeo(1).addTo(mb, "wallL", wm);
        wallGeo(-1).addTo(mb, "wallR", wm);
        models.add(mb.end());
    }

    // ------------------------------------------------------------------
    // 天空球
    // ------------------------------------------------------------------

    /** 半徑 6000 m 的天空球（原版 SphereGeometry(6000,24,12)），由場景放在賽道中心。 */
    public Model skyModel;

    private void sky() {
        int ws = 24, hs = 12;
        float R = 6000;
        MeshData md = new MeshData((ws + 1) * (hs + 1));
        for (int y = 0; y <= hs; y++) {
            float th = MathUtil.PI * y / hs;
            for (int x = 0; x <= ws; x++) {
                float ph = MathUtil.TAU * x / ws;
                float sx = (float) (-Math.cos(ph) * Math.sin(th)), sy = (float) Math.cos(th), sz = (float) (Math.sin(ph) * Math.sin(th));
                md.vertex(sx * R, sy * R, sz * R, -sx, -sy, -sz, x / (float) ws, y / (float) hs);
            }
        }
        for (int y = 0; y < hs; y++) {
            for (int x = 0; x < ws; x++) {
                int a = y * (ws + 1) + x, b = a + ws + 1;
                md.tri(a, b, a + 1);
                md.tri(a + 1, b, b + 1);
            }
        }
        skyModel = md.toModel("sky", new Material("sky", ShadeAttribute.sky(), IntAttribute.createCullFace(GL20.GL_NONE),
                new DepthTestAttribute(GL20.GL_LEQUAL, false)));
    }
}
