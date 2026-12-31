package com.grid2026.render;

import com.grid2026.ai.RacingLine;
import com.grid2026.ai.World;
import com.grid2026.bridge.Js;
import com.grid2026.bridge.Params;
import com.grid2026.bridge.Three;
import com.grid2026.car.CarState;
import com.grid2026.race.RaceSession;
import com.grid2026.track.TrackData;

import static com.grid2026.util.JsMath.clamp;
import static com.grid2026.util.JsMath.lerp;

/**
 * 賽車線顯示（移植自原 js/graphics.js 的 RACING LINE 與 track-scene.js 的 rlMesh）。
 *
 * <p>顏色是「以現在的車速，要煞多重才過得了前面最慢的那一點」：綠 = 全油門、黃 = 收油、紅 = 重煞；
 * X 模式時紅色那段會閃。模式：完整顯示／僅限彎道（只在彎道與要煞車的地方淡入）／關閉。
 * 樣式：平面（貼著路面的一條帶子）或立體（一節節 V 形箭頭）。暖胎圈時一律用箭頭，帶玩家開進自己的發車格。
 *
 * <ul>
 * <li>平面：整圈一條帶子，每格只替車前方 150 個取樣點上顏色與透明度（其餘透明）。</li>
 * <li>立體：每隔 2.2 m 一個 1.6 m 長的箭頭，矩陣換賽道時先算好；每格把車前 150 m 內約 70 個複製進一個
 * InstancedMesh，各自有顏色與透明度（透明度是自己加的 instAlpha 屬性）。</li>
 * </ul>
 */
public final class RacingLineView {
    private RacingLineView() {
    }

    private static final int RL_W = RacingLine.RL_W;
    private static final double CHEV_L = 1.6, CHEV_W = 0.68, CHEV_PITCH = 2.2, CHEV_AHEAD = 150;
    private static final int CHEV_CAP = 80;
    /** 綠（全油門）、黃（收油）、紅（重煞），線性 RGB 0–1。 */
    public static final double[] GO = {0.16, 1, 0.42}, LIFT = {1, 0.84, 0.1}, BRAKE = {1, 0.16, 0.14};

    private static TrackData T;
    private static int N;
    private static Three.Mesh rlMesh;
    private static Three.Attr rlAttr;
    private static float[] rlCol;
    private static int rlI0, rlN;
    private static final double[] rlSev = new double[RL_W];

    // 立體箭頭
    private static Three.Instanced chev;
    private static int chevN;
    private static double chevS;
    private static float[] chevMats;
    private static final float[] arr = new float[CHEV_CAP * 16], icol = new float[CHEV_CAP * 3], alpha = new float[CHEV_CAP];
    private static boolean chevSimple;

    private static double sstep(double a, double b, double x) {
        double t = clamp((x - a) / (b - a), 0, 1);
        return t * t * (3 - 2 * t);
    }

    /** 換賽道時建立（TrackScene.build 最後呼叫；與賽道一起釋放）。 */
    static void build(Three.Obj3D G) {
        T = TrackScene.T;
        N = TrackScene.N;
        // 平面：整圈一條 0.68 m 寬的帶子，每列 2 個頂點 × RGBA
        {
            Three.Geometry g = TrackScene.ribbon(i -> T.line[i] - 0.34, i -> T.line[i] + 0.34, 0.09, 16, null, 0, 1);
            rlCol = new float[TrackScene.NROW * 8];
            rlAttr = Three.colorAttr4(g, rlCol);
            Three.dynamic(rlAttr);
            rlMesh = Three.mesh(g, TrackScene.keep(Look.glow(Three.basic(Params.of().b("vertexColors", true).b("transparent", true).b("depthWrite", false).i("side", Three.DOUBLE_SIDE)
                    .b("fog", false).b("polygonOffset", true).n("polygonOffsetFactor", -2).n("polygonOffsetUnits", -2).get()))));
            rlMesh.setRenderOrder(3);
            rlMesh.setFrustumCulled(false);
            rlMesh.setVisible(false);
            Mirror.mark(rlMesh); // 賽車線只畫在前方，後照鏡不畫（3.3）
            rlI0 = 0;
            rlN = 0;
            G.add(rlMesh);
        }
        // 立體：整圈每個箭頭的矩陣先算好
        {
            int n = Math.max(1, (int) Math.round(T.tl / CHEV_PITCH));
            double S = T.tl / n;
            chevMats = new float[n * 16];
            for (int k = 0; k < n; k++) chevMat(k * S, s -> T.lerpS(T.line, s), chevMats, k * 16);
            chevSimple = Gfx.lv == 0;
            Three.Material m = TrackScene.keep(Three.basic(Params.of().b("vertexColors", true).b("transparent", true).b("depthWrite", true).b("fog", false)
                    .b("polygonOffset", true).n("polygonOffsetFactor", -2).n("polygonOffsetUnits", -2).get()));
            Look.glow(m);
            Three.instAlphaShader(m, "chevron");
            chev = Three.instanced(chevronGeo(chevSimple), m, CHEV_CAP);
            Three.instMatrix(chev, arr);
            Three.instColor(chev, icol);
            chev.setCount(0);
            chev.setFrustumCulled(false);
            chev.setRenderOrder(3);
            chev.setVisible(false);
            Three.userData(chev, "chevron", 1);
            Mirror.mark(chev);
            G.add(chev);
            chevN = n;
            chevS = S;
        }
    }

    /** 換賽道或離開時（TrackScene.dispose）。 */
    static void dispose() {
        if (chev != null) {
            chev.getGeometry().dispose();
            chev.dispose();
        }
        chev = null;
        rlMesh = null;
    }

    /**
     * 箭頭的形狀：3 cm 厚、邊緣有斜角；明暗直接寫在頂點顏色（頂面亮、斜角稍暗、側面更暗），不管太陽怎麼照都看得出立體。
     * 低畫質：平的 V 形、單色。
     */
    private static Three.Geometry chevronGeo(boolean simple) {
        double L = CHEV_L, W = CHEV_W, sl = 0.62;
        double[] pts = {0, L / 2, W / 2, L / 2 - sl, W / 2, -L / 2, 0, -L / 2 + sl, -W / 2, -L / 2, -W / 2, L / 2 - sl};
        double bt = simple ? 0 : 0.007, bs = simple ? 0 : 0.016;
        Three.Geometry g = Three.extrudeBevel(pts, 0.03 - 2 * bt, !simple, bt, bs, -bs, 1, 1);
        g.rotateX(Math.PI / 2);
        g.translate(0, 0.03 - bt, 0); // 形狀的 +y 變成前方（+z），往下擠出：底在 y 0、頂在 0.03
        Three.Attr n = g.getAttribute("normal");
        int cnt = n.getCount();
        float[] col = new float[cnt * 3];
        for (int k = 0; k < cnt; k++) {
            double ny = n.getY(k), v = simple ? 1 : ny > 0.95 ? 1 : ny > 0.2 ? 0.8 : ny > -0.5 ? 0.58 : 0.42;
            col[k * 3] = col[k * 3 + 1] = col[k * 3 + 2] = (float) v;
        }
        g.setAttribute("color", Three.attr(col, 3));
        Three.instFloat(g, "instAlpha", alpha);
        return g;
    }

    /** 低畫質用平的箭頭：畫質改變時就地換幾何。 */
    static void quality() {
        if (chev == null) return;
        boolean simple = Gfx.lv == 0;
        if (simple == chevSimple) return;
        Three.Geometry old = chev.getGeometry();
        chev.setGeometry(chevronGeo(simple));
        old.dispose();
        chevSimple = simple;
    }

    /** 路徑上 s 處（橫向位置由 ln 給）的箭頭矩陣，寫進 out[off..off+16)（原 chevMat）。 */
    interface Ln {
        double at(double s);
    }

    private static final TrackData.At A = new TrackData.At(), B = new TrackData.At(), C = new TrackData.At(), Lp = new TrackData.At(), Rp = new TrackData.At();

    private static void chevMat(double s, Ln ln, float[] out, int off) {
        T.at(s - CHEV_L / 2, ln.at(s - CHEV_L / 2), A);
        T.at(s + CHEV_L / 2, ln.at(s + CHEV_L / 2), B);
        double d = ln.at(s);
        T.at(s, d, C);
        T.at(s, d + 0.4, Lp);
        T.at(s, d - 0.4, Rp);
        double zx = B.x - A.x, zy = B.y - A.y, zz = B.z - A.z, zl = Math.sqrt(zx * zx + zy * zy + zz * zz);
        if (zl > 0) {
            zx /= zl;
            zy /= zl;
            zz /= zl;
        }
        double xx = Lp.x - Rp.x, xy = Lp.y - Rp.y, xz = Lp.z - Rp.z, dot = xx * zx + xy * zy + xz * zz;
        xx -= zx * dot;
        xy -= zy * dot;
        xz -= zz * dot;
        double xl = Math.sqrt(xx * xx + xy * xy + xz * xz);
        if (xl > 0) {
            xx /= xl;
            xy /= xl;
            xz /= xl;
        }
        // Y = Z × X
        double yx = zy * xz - zz * xy, yy = zz * xx - zx * xz, yz = zx * xy - zy * xx;
        out[off] = (float) xx;
        out[off + 1] = (float) xy;
        out[off + 2] = (float) xz;
        out[off + 3] = 0;
        out[off + 4] = (float) yx;
        out[off + 5] = (float) yy;
        out[off + 6] = (float) yz;
        out[off + 7] = 0;
        out[off + 8] = (float) zx;
        out[off + 9] = (float) zy;
        out[off + 10] = (float) zz;
        out[off + 11] = 0;
        out[off + 12] = (float) (C.x + yx * 0.02);
        out[off + 13] = (float) (C.y + yy * 0.02);
        out[off + 14] = (float) (C.z + yz * 0.02);
        out[off + 15] = 1;
    }

    /** 帶子上取樣點 i 的每一列都上同一個顏色（原 rlSet）。 */
    private static void rlSet(int i, double r, double g, double b, double a) {
        int[] R0 = TrackScene.ROW0;
        for (int k = R0[i]; k < R0[i + 1]; k++) put(k * 8, r, g, b, a);
        if (i == 0) put((TrackScene.NROW - 1) * 8, r, g, b, a);
    }

    private static void put(int o, double r, double g, double b, double a) {
        rlCol[o] = (float) r;
        rlCol[o + 1] = (float) g;
        rlCol[o + 2] = (float) b;
        rlCol[o + 3] = (float) a;
        rlCol[o + 4] = (float) r;
        rlCol[o + 5] = (float) g;
        rlCol[o + 6] = (float) b;
        rlCol[o + 7] = (float) a;
    }

    /**
     * 每格更新（原 updateLine）。
     *
     * @param S       目前的比賽（沒有時傳 null）
     * @param racing  是不是在比賽畫面
     * @param mode    full／corner／off
     * @param flat    賽車線樣式是平面
     * @param cockpit 駕駛艙視角
     */
    public static void update(RaceSession S, boolean racing, String mode, boolean flat, boolean cockpit) {
        if (rlMesh == null) return;
        RaceSession.Car pc = S != null ? S.player : null;
        CarState p = pc != null ? pc.st : null;
        double[] prof = p != null && pc.ti >= 0 && pc.ti < S.world.prof.length ? S.world.profOf(S.race.pk) : null;
        boolean form = S != null && S.formOn();
        // 進維修道時也顯示（計時賽從那裡出發）；只有車隊代開（自動進站）和停進發車格之後才藏起來
        boolean vis = !"off".equals(mode) && racing && p != null && prof != null && prof.length == N && p.ap == 0 && !(form && (p.fParked || p.gOn));
        boolean guide = vis && form && chev != null; // 暖胎圈：不管樣式，箭頭帶玩家開進自己的格子
        boolean d3 = vis && chev != null && (!flat || guide);
        if (rlMesh.isVisible() != (vis && !d3)) rlMesh.setVisible(vis && !d3);
        if (chev != null && chev.isVisible() != d3) chev.setVisible(d3);
        if (!vis) return;
        for (int c = 0; c < rlN; c++) rlSet((rlI0 + c) % N, 0, 0, 0, 0);
        RacingLine.severity(prof, N, T.ds, p.v, p.idx, pc.team.grip * S.roadK(), rlSev);
        int i0 = (p.idx + 2) % N;
        boolean flash = p.aero > 0.5 && (((long) (Js.now() / 110)) & 1) != 0;
        if (d3) {
            rlI0 = i0;
            rlN = 0;
            rlAttr.setNeedsUpdate(true);
            updateChevrons(S, p, i0, mode, flash, guide, cockpit);
            return;
        }
        for (int c = 0; c < RL_W; c++) {
            int j = (i0 + c) % N;
            double sv = rlSev[c], y = sstep(0.26, 0.38, sv), rd = sstep(0.58, 0.72, sv);
            double r = lerp(lerp(GO[0], LIFT[0], y), BRAKE[0], rd), g = lerp(lerp(GO[1], LIFT[1], y), BRAKE[1], rd), b = lerp(lerp(GO[2], LIFT[2], y), BRAKE[2], rd);
            double a = 0.66 * Math.min(1, c / 4.0) * Math.min(1, (RL_W - c) / 36.0);
            if ("corner".equals(mode)) a *= Math.max(sstep(0.14, 0.28, sv), clamp(Math.abs(T.ks[j]) * 320 - 0.6, 0, 1));
            if (flash && rd > 0.5) a *= 0.25;
            rlSet(j, r, g, b, a);
        }
        rlI0 = i0;
        rlN = RL_W;
        rlAttr.setNeedsUpdate(true);
    }

    /**
     * 車前 150 m 內每個箭頭的顏色（與平面同一套規則）與透明度（原 updateChevrons）。
     * 暖胎圈引導：箭頭沿著車開進自己格子的路徑（formLineD），最後 FORM_COL 公尺變黃，停在格子上。
     */
    private static void updateChevrons(RaceSession S, CarState p, int i0, String mode, boolean flash, boolean guide, boolean cp) {
        double Sd = chevS, TL = T.tl;
        int n = chevN;
        int k0 = (int) Math.floor(p.s / Sd) + 1, cnt = 0;
        World W = S.world;
        double rem = guide ? W.formRem(p) : 0;
        for (int q = 0; q < n && cnt < CHEV_CAP; q++) {
            int k = (k0 + q) % n;
            double along = ((k * Sd - p.s) % TL + TL) % TL;
            if (along > CHEV_AHEAD) break;
            double rs = rem - along;
            boolean gd = guide && rs < World.FORM_APP + 10;
            if (guide && rs < 0) break; // 格子之後不畫
            double co = ((k * Sd / T.ds - i0) % N + N) % N;
            if (co > N - RL_W) co = 0; // 剛好在第一個上色點前面：用它的顏色
            int c0 = (int) Math.floor(co);
            if (c0 >= RL_W - 1) break;
            double sv = lerp(rlSev[c0], rlSev[c0 + 1], co - c0);
            int j = (i0 + c0) % N;
            double y = sstep(0.26, 0.38, sv), rd = sstep(0.58, 0.72, sv);
            double r = lerp(lerp(0.16, 1, y), 1, rd), g = lerp(lerp(1, 0.84, y), 0.16, rd), bl = lerp(lerp(0.42, 0.1, y), 0.14, rd);
            if (guide) {
                double t = sstep(World.FORM_COL + 12, World.FORM_COL - 4, rs);
                r = lerp(r, LIFT[0], t);
                g = lerp(g, LIFT[1], t);
                bl = lerp(bl, LIFT[2], t);
            }
            // 車頭 4 m 內淡出（駕駛艙更遠，鏡頭前不會冒出東西），往 150 m 淡入；駕駛艙幾乎是側看，用全強度
            double a = (cp ? 0.95 : 0.82) * sstep(cp ? 5 : 2.6, cp ? 14 : 6.6, along) * Math.min(1, (CHEV_AHEAD - along) / 30);
            if ("corner".equals(mode) && !gd) a *= Math.max(sstep(0.14, 0.28, sv), clamp(Math.abs(T.ks[j]) * 320 - 0.6, 0, 1));
            if (flash && rd > 0.5) a *= 0.25;
            if (a < 0.01) continue;
            if (gd) {
                final double ks = k * Sd, rs0 = rs;
                chevMat(ks, s -> W.formLineD(p, rs0 - (s - ks), s, false), arr, cnt * 16);
            } else System.arraycopy(chevMats, k * 16, arr, cnt * 16, 16);
            icol[cnt * 3] = (float) r;
            icol[cnt * 3 + 1] = (float) g;
            icol[cnt * 3 + 2] = (float) bl;
            alpha[cnt] = (float) a;
            cnt++;
        }
        chev.setCount(cnt);
        Three.instUpdate(chev);
    }

    /** 給測試讀：平面帶子與箭頭是否顯示、箭頭數量。 */
    public static String debug() {
        if (rlMesh == null) return "{}";
        return "{\"flat\":" + rlMesh.isVisible() + ",\"chev\":" + (chev != null && chev.isVisible()) + ",\"n\":" + (chev != null ? chev.getCount() : 0) + "}";
    }
}
