package com.grid2026.render;

import com.grid2026.bridge.Params;
import com.grid2026.bridge.Three;
import com.grid2026.track.TrackData;
import com.grid2026.track.TrackDef;
import com.grid2026.util.FloatList;
import com.grid2026.util.Rng;
import java.util.ArrayList;
import java.util.List;

/**
 * 海邊與沙漠賽道沿路的棕櫚樹（4.0.0-alpha.14）：巴林、吉達、巴庫、濱海灣、摩納哥。
 * 種在護牆外、一排排間隔固定；所有的樹共用一份幾何，一次繪製。
 */
final class Palms {
    private Palms() {
    }

    /** 每條賽道兩棵之間的距離（公尺）；0 = 不種。 */
    private static double gap(TrackDef def) {
        switch (def.id) {
            case "bh-2002":
                return 34;
            case "sa-2021":
                return 30;
            case "sg-2008":
                return 26;
            case "mc-1929":
                return 22;
            case "az-2016":
                return 44;
            default:
                return 0;
        }
    }

    static void build(TrackData T, TrackDef def) {
        double gap = gap(def);
        if (gap == 0) return;
        if (Gfx.lv < 1) gap *= 2;
        double[] st = {def.id.hashCode() & 0x7fffffff};
        List<double[]> L = new ArrayList<>();
        TrackData.At p = new TrackData.At();
        for (int sd = -1; sd <= 1; sd += 2)
            for (double s = 8; s < T.tl - 8; s += gap) {
                if (Math.sin(s / 170 + sd) < -.45) continue; // 一段一段的，不是整圈都有
                int i = (int) Math.floor(s / T.ds) % T.n;
                double d = (sd > 0 ? T.wl[i] : T.wr[i]) + 6.5 + Rng.next(st, 0) * 1.4;
                T.at(s, sd * d, p);
                if (Landscape.wallClear(T, p.x, p.z, 3.4) < .6 || Crowd.blocks(p.x, p.z, 4.5) || Landmarks.blocks(p.x, p.z, 2)) continue;
                boolean near = false;
                for (Scenery.Post q : Scenery.POSTS) if (Math.hypot(q.x - p.x, q.z - p.z) < 5) near = true;
                if (!near) L.add(new double[] {p.x, p.z, .8 + Rng.next(st, 0) * .4, Rng.next(st, 0) * 6.283});
            }
        if (L.isEmpty()) return;
        Three.Geometry g = palm(Gfx.lv >= 2 ? 13 : Gfx.lv >= 1 ? 11 : 8, Gfx.lv >= 2 ? 5 : 3);
        TrackScene.geos.add(g);
        Three.Instanced im = Three.instanced(g, TrackScene.keep(Three.lambert(Params.of().b("vertexColors", true).i("side", Three.DOUBLE_SIDE).get())), L.size());
        Three.Obj3D o = Three.obj3d();
        for (int k = 0; k < L.size(); k++) {
            double[] q = L.get(k);
            o.getPosition().set(q[0], TrackScene.meshGroundY(q[0], q[1]) - .2, q[1]);
            o.getScale().set(q[2], q[2], q[2]);
            o.getRotation().setY(q[3]);
            o.updateMatrix();
            im.setMatrixAt(k, o.getMatrix());
            Landscape.foot(q[0], q[1], 3.4 * q[2], 0);
            Contact.add(q[0], q[1], 1.6);
        }
        im.setFrustumCulled(false);
        Mirror.mark(im);
        TrackScene.group.add(im);
    }

    /** 一棵棕櫚：微彎的樹幹、向外彎垂的葉子（每片兩半，中間折起來）。 */
    private static Three.Geometry palm(int fronds, int seg) {
        FloatList p = new FloatList(4096), n = new FloatList(4096), c = new FloatList(4096);
        double[] st = {3301};
        double H = 9.2;
        // 樹幹
        int ring = 5, lv = 2;
        for (int k = 0; k < lv; k++)
            for (int i = 0; i < ring; i++) {
                double[][] q = new double[4][];
                for (int e = 0; e < 4; e++) {
                    double t = (k + (e >> 1)) / (double) lv, a = (i + (e & 1)) * 2 * Math.PI / ring, r = .30 - .13 * t + (t == 0 ? .1 : 0);
                    q[e] = new double[] {Math.cos(a) * r + .7 * t * t, H * t, Math.sin(a) * r, Math.cos(a), Math.sin(a)};
                }
                for (int e : new int[] {0, 2, 1, 1, 2, 3}) {
                    p.add3(q[e][0], q[e][1], q[e][2]);
                    n.add3(q[e][3], 0, q[e][4]);
                    double v = .8 + .2 * q[e][1] / H;
                    c.add3(.20 * v, .145 * v, .095 * v);
                }
            }
        // 葉子
        for (int f = 0; f < fronds; f++) {
            double a = f * 2.39996, up = f % 3 == 0 ? .95 : f % 3 == 1 ? .45 : .05, len = 3.4 + Rng.next(st, 0) * .7, ca = Math.cos(a), sa = Math.sin(a);
            double[][] m = new double[seg + 1][];
            for (int k = 0; k <= seg; k++) {
                double t = k / (double) seg, out = len * (t - .18 * t * t * (1 - up)), y = up * 1.9 * t - (2.3 + up * .8) * t * t;
                m[k] = new double[] {.7 + ca * out, H + .1 + y, sa * out, .62 * Math.sin(Math.PI * Math.min(1, .16 + .84 * t)) + .03};
            }
            for (int k = 0; k < seg; k++)
                for (int sd = -1; sd <= 1; sd += 2) {
                    double[] A = m[k], B = m[k + 1];
                    double[] A2 = {A[0] - sa * sd * A[3], A[1] - A[3] * .42, A[2] + ca * sd * A[3]}, B2 = {B[0] - sa * sd * B[3], B[1] - B[3] * .42, B[2] + ca * sd * B[3]};
                    double[][] q = {A, B, A2, A2, B, B2};
                    for (int e = 0; e < 6; e++) {
                        p.add3(q[e][0], q[e][1], q[e][2]);
                        n.add3(-sa * sd * .35 + ca * .2, .9, ca * sd * .35 + sa * .2);
                        double t = (k + (e == 1 || e >= 4 ? 1 : 0)) / (double) seg, v = (.62 + .5 * t) * (sd > 0 ? 1 : .84) * (.8 + .2 * up);
                        c.add3(.115 * v, .205 * v, .058 * v);
                    }
                }
        }
        Three.Geometry g = Three.geometry();
        g.setAttribute("position", Three.attrCopy(p.raw(), p.size(), 3));
        g.setAttribute("normal", Three.attrCopy(n.raw(), n.size(), 3));
        g.setAttribute("color", Three.attrCopy(c.raw(), c.size(), 3));
        return g;
    }
}
