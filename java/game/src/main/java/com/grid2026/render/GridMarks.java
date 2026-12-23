package com.grid2026.render;

import com.grid2026.bridge.Canvas2D;
import com.grid2026.bridge.Dom;
import com.grid2026.bridge.Params;
import com.grid2026.bridge.Three;
import com.grid2026.car.CarState;
import com.grid2026.car.Team;
import com.grid2026.race.Formation;
import com.grid2026.race.Race;
import com.grid2026.race.RaceSession;
import com.grid2026.track.TrackData;
import com.grid2026.util.FloatList;
import com.grid2026.util.IntList;

/**
 * 路面上的發車格（原 js/formation.js 的 buildGridMarks、gridMarkRace、gridMarkTick）。
 *
 * <p>全場每一格都畫白框與號碼（跟賽道一起建、合併成靜態網格）。有暖胎圈時另外疊三層：自己的格子（黃色外框與半透明底，
 * 停妥後變綠）、停錯的格子（紅框閃爍）、格子上方「你的位置 · Pn」的箭頭看板（接近時出現，最後幾公尺淡出，離鏡頭太近也淡出）。
 * 疊層的幾何每場比賽重建，不參與合併（frustumCulled = false）。
 */
public final class GridMarks {
    private GridMarks() {
    }

    /** 格框（原 GBOX）：半寬、車頭前、車尾後、白線寬、前橫線寬、號碼長與寬、號碼與框的間隔。 */
    static final double HW = 1.4, F = 3.0, B = 3.4, T = 0.16, TF = 0.3, NL = 1.5, NW = 2.0, NG = 0.4;
    static final double ARROW_R = 450, FADE0 = 10, FADE1 = 34;
    static final int COL_GO = 0xffcc1a, COL_OK = 0x2fe06a, COL_BAD = 0xff3b30;

    private static TrackData Tr;
    private static double G0, slotD;
    private static Three.Mesh own, fill, wrong;
    private static Three.Obj3D arrow;
    private static Three.Material arrowMat;
    private static Dom.El acv;
    private static Three.Texture atex;
    private static int wrongK = -1, gp = -1, ownCol = -1;
    private static boolean keep;
    private static double t;
    private static RaceSession lastS;
    private static final TrackData.At P = new TrackData.At();

    /** 第 k 格的位置（原 gridSlot）：s = 起跑線後 15 m 起每格 8 m，d = 左右交錯。 */
    private static double slotS(int k) {
        return G0 - 15 - k * Race.GRID_GAP;
    }

    private static double slotDk(int k) {
        return (k % 2 != 0 ? -1 : 1) * slotD;
    }

    /** 幾何暫存：頂點、UV、索引。 */
    private static final class G {
        final FloatList p = new FloatList(), u = new FloatList();
        final IntList i = new IntList();
    }

    /** 路面上 s0..s1（沿路）、d0..d1（橫向，d0 = 左緣）的四邊形，四角都經過 at()，所以跟著坡度與傾斜；uv = {u0,v0,u1,v1}。 */
    private static void quad(G g, double s0, double s1, double d0, double d1, double y, double[] uv) {
        int v = g.p.size() / 3;
        double[][] c = {{s0, d0}, {s1, d0}, {s1, d1}, {s0, d1}};
        for (double[] q : c) {
            Tr.at(q[0], q[1], P);
            g.p.add3(P.x, P.y + y, P.z);
        }
        if (uv != null) {
            g.u.add2(uv[0], uv[1]);
            g.u.add2(uv[0], uv[3]);
            g.u.add2(uv[2], uv[3]);
            g.u.add2(uv[2], uv[1]);
        }
        g.i.add3(v, v + 1, v + 2);
        g.i.add3(v, v + 2, v + 3);
    }

    /** 一格的框（兩條邊、前橫線、後橫線）。 */
    private static void box(G g, int k, double t, double tf, double y) {
        double s = slotS(k), d = slotDk(k);
        quad(g, s - B, s + F, d + HW, d + HW - t, y, null);
        quad(g, s - B, s + F, d - HW + t, d - HW, y, null);
        quad(g, s + F - tf, s + F, d + HW - t, d - HW + t, y, null);
        quad(g, s - B, s - B + t, d + HW - t, d - HW + t, y, null);
    }

    private static Three.Geometry geo(G g) {
        Three.Geometry geo = Three.geometry();
        geo.setAttribute("position", Three.attrCopy(g.p.raw(), g.p.size(), 3));
        if (g.u.size() > 0) geo.setAttribute("uv", Three.attrCopy(g.u.raw(), g.u.size(), 2));
        Three.index(geo, g.i.raw(), g.i.size());
        geo.computeBoundingSphere();
        return geo;
    }

    private static Three.Color lin(int hex) {
        return Three.color(hex).convertSRGBToLinear();
    }

    /** 跟賽道一起建（TrackScene.lines 之後）：白框與號碼（靜態），疊層與箭頭（每場設定）。 */
    static void build(TrackData tr, double g0, double hw) {
        Tr = tr;
        G0 = g0;
        slotD = Math.min(3, hw - 2);
        lastS = null;
        int n = 0;
        for (Team tm : Team.ALL) n += tm.nums.length;
        G wb = new G(), nb = new G();
        int cols = 8, rows = (n + cols - 1) / cols, cw = 256, ch = 182;
        Dom.El cv = Canvas2D.canvas(cols * cw, rows * ch);
        Canvas2D.Ctx cx = Canvas2D.ctx(cv);
        cx.setFillStyle("#fff");
        cx.setTextAlign("center");
        cx.setTextBaseline("middle");
        cx.setFont("800 168px \"Saira Condensed\",Arial Narrow,sans-serif");
        for (int k = 0; k < n; k++) {
            box(wb, k, T, TF, 0.066);
            int x = k % cols, y = k / cols;
            double s0 = slotS(k) - B - NG - NL, d = slotDk(k);
            Canvas2D.fillTextMax(cx, String.valueOf(k + 1), x * cw + cw / 2.0, y * ch + ch / 2.0 + 8, cw - 24);
            quad(nb, s0, s0 + NL, d + NW / 2, d - NW / 2, 0.067, new double[]{(double) x / cols, 1 - (double) (y + 1) / rows, (double) (x + 1) / cols, 1 - (double) y / rows});
        }
        Three.Texture tex = TrackScene.tex(Three.canvasTexture(cv));
        tex.setEncoding(Three.SRGB_ENCODING);
        tex.setAnisotropy(Math.min(8, Gfx.maxAniso));
        Three.Material paint = TrackScene.keep(Three.basic(Params.of().hex("color", 0xf0f0f0).i("side", Three.DOUBLE_SIDE).get()));
        Three.Geometry wg = geo(wb), ng = geo(nb);
        TrackScene.geos.add(wg);
        TrackScene.geos.add(ng);
        TrackScene.add(wg, paint);
        TrackScene.add(ng, TrackScene.keep(Three.basic(Params.of().o("map", tex).b("transparent", true).n("alphaTest", 0.3).b("depthWrite", false).i("side", Three.DOUBLE_SIDE).get())));
        own = overlay(1, 4);
        fill = overlay(0.2, 4);
        wrong = overlay(1, 5);
        acv = Canvas2D.canvas(512, 330);
        atex = TrackScene.tex(Three.canvasTexture(acv));
        atex.setEncoding(Three.SRGB_ENCODING);
        arrowMat = TrackScene.keep(Three.spriteMaterial(Params.of().o("map", atex).b("transparent", true).b("depthTest", false).b("depthWrite", false).b("fog", false).get()));
        Look.glow(arrowMat);
        arrow = Three.sprite(arrowMat);
        Three.spriteCenter(arrow, 0.5, 0);
        arrow.setRenderOrder(12);
        arrow.setVisible(false);
        arrow.setFrustumCulled(false);
        TrackScene.group.add(arrow);
        wrongK = -1;
        gp = -1;
        ownCol = -1;
        keep = false;
        t = 0;
    }

    private static Three.Mesh overlay(double op, int ord) {
        Three.Geometry g = Three.geometry();
        TrackScene.geos.add(g);
        Three.Mesh m = TrackScene.add(g, TrackScene.keep(Look.glow(Three.basic(Params.of().o("color", lin(COL_GO)).b("transparent", true).n("opacity", op)
                .b("depthWrite", false).i("side", Three.DOUBLE_SIDE).b("polygonOffset", true).n("polygonOffsetFactor", -3).n("polygonOffsetUnits", -3).get()))));
        m.setVisible(false);
        m.setFrustumCulled(false);
        m.setRenderOrder(ord);
        return m;
    }

    private static void swapGeo(Three.Mesh m, Three.Geometry g) {
        Three.Geometry old = m.getGeometry();
        TrackScene.geos.remove(old);
        old.dispose();
        TrackScene.geos.add(g);
        m.setGeometry(g);
    }

    /** 每場比賽（原 gridMarkRace）：有暖胎圈時，玩家那一格的框、底色與箭頭看板。 */
    private static void race(RaceSession S) {
        CarState c = S.player != null ? S.player.st : null;
        keep = S.formOn() && c != null;
        wrongK = -1;
        wrong.setVisible(false);
        arrow.setVisible(false);
        if (!keep) {
            own.setVisible(false);
            fill.setVisible(false);
            return;
        }
        G b = new G(), f = new G();
        box(b, c.gp, 0.24, 0.38, 0.072);
        double s = slotS(c.gp), d = slotDk(c.gp);
        quad(f, s - B, s + F, d + HW, d - HW, 0.07, null);
        swapGeo(own, geo(b));
        swapGeo(fill, geo(f));
        if (gp != c.gp) {
            gp = c.gp;
            Canvas2D.Ctx x = Canvas2D.ctx(acv);
            int W = 512;
            String txt = "你的位置 · P" + (c.gp + 1);
            x.clearRect(0, 0, W, 330);
            x.setFont("800 66px \"Saira Condensed\",\"PingFang TC\",\"Microsoft JhengHei\",sans-serif");
            double tw = Math.min(W - 16, Canvas2D.textWidth(x, txt) + 64), x0 = (W - tw) / 2;
            x.setFillStyle("rgba(11,16,22,.92)");
            x.setStrokeStyle("#ffcc1a");
            x.setLineWidth(8);
            x.beginPath();
            Canvas2D.roundRect(x, x0, 8, tw, 124, 30);
            x.fill();
            x.stroke();
            x.setFillStyle("#ffcc1a");
            x.setTextAlign("center");
            x.setTextBaseline("middle");
            Canvas2D.fillTextMax(x, txt, W / 2.0, 72, tw - 40);
            x.beginPath();
            x.moveTo(W / 2.0 - 92, 170);
            x.lineTo(W / 2.0 + 92, 170);
            x.lineTo(W / 2.0, 322);
            x.closePath();
            x.setFillStyle("#ffcc1a");
            x.fill();
            x.setLineWidth(10);
            x.setStrokeStyle("rgba(11,16,22,.9)");
            x.stroke();
            atex.setNeedsUpdate(true);
        }
    }

    private static double sstep(double a, double b, double x) {
        double u = Math.max(0, Math.min(1, (x - a) / (b - a)));
        return u * u * (3 - 2 * u);
    }

    /** 每格（原 gridMarkTick）。S = 目前的比賽（沒有時 null），racing = 正在比賽畫面。 */
    public static void tick(RaceSession S, boolean racing, double dt) {
        if (own == null || Tr == null) return;
        if (S != lastS) {
            lastS = S;
            if (S != null && S.T == Tr) race(S);
            else keep = false;
        }
        CarState c = S != null && S.player != null ? S.player.st : null;
        Formation F = S != null ? S.race.form : null;
        boolean k = keep && racing && c != null && (F.on || S.race.raceT < 0);
        if (own.isVisible() != k) {
            own.setVisible(k);
            fill.setVisible(k);
        }
        if (!k) {
            arrow.setVisible(false);
            wrong.setVisible(false);
            return;
        }
        t += dt;
        double rem = S.world.formRem(c);
        boolean done = !F.on || c.fParked || (c.gOn && Math.abs(rem) < Formation.FORM_PARK_S + 0.5);
        int col = done ? COL_OK : COL_GO;
        if (ownCol != col) {
            ownCol = col;
            own.getMaterial().getColor().copy(lin(col));
            fill.getMaterial().getColor().copy(lin(col));
        }
        fill.getMaterial().setOpacity(done ? 0.24 : 0.14 + 0.08 * Math.sin(t * 4));
        // 停錯的格子：紅框
        int wk = F.on ? F.wrong : -1;
        if (wk != wrongK) {
            wrongK = wk;
            if (wk >= 0) {
                G b = new G();
                box(b, wk, 0.24, 0.38, 0.073);
                swapGeo(wrong, geo(b));
                wrong.getMaterial().getColor().copy(lin(COL_BAD));
            }
            wrong.setVisible(wk >= 0);
        }
        if (wk >= 0) wrong.getMaterial().setOpacity(0.65 + 0.35 * Math.sin(t * 7));
        // 格子上方的箭頭：開回來的路上出現、最後幾公尺淡出（停錯格時一直顯示）；離鏡頭 20 m 內也淡出
        double a = 0;
        if (F.on && !done && rem < ARROW_R && rem > -Formation.FORM_CREEP) {
            a = sstep(FADE0, FADE1, Math.abs(rem));
            if (wk >= 0) a = Math.max(a, 0.85);
        }
        Tr.at(slotS(c.gp), slotDk(c.gp), P);
        double y = P.y + 1.9 + 0.28 * Math.sin(t * 2.6);
        Three.Vec3 cp = Gfx.camera.getPosition();
        double dx = cp.getX() - P.x, dy = cp.getY() - y, dz = cp.getZ() - P.z, dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
        a *= sstep(8, 20, dist);
        arrow.setVisible(a > 0.01);
        if (!arrow.isVisible()) return;
        arrow.getPosition().set(P.x, y, P.z);
        double H = Math.max(2.3, dist * 0.085);
        arrow.getScale().set(H * 512 / 330, H, 1);
        arrowMat.setOpacity(a);
    }

    /** 換賽道時（TrackScene.dispose）。 */
    static void dispose() {
        own = fill = wrong = null;
        arrow = null;
        arrowMat = null;
        Tr = null;
        lastS = null;
    }
}
