package com.grid2026.render;

import com.grid2026.bridge.Assets;
import com.grid2026.bridge.Params;
import com.grid2026.bridge.Three;
import com.grid2026.track.TrackData;
import com.grid2026.track.TrackDef;

import java.util.ArrayList;
import java.util.List;

/**
 * 賽道周邊的造景（3.5）：樹木（三種樹型、近處立體、遠處面向鏡頭的貼片）、地平線的遠山或城市剪影、
 * 各賽道的特色景物（原創造型）、工作人員崗亭與電視攝影塔。
 *
 * <ul>
 *   <li>樹木：針葉、闊葉、白楊三種，用 InstancedMesh；離賽道 95 公尺內是立體模型，更遠用 Points 貼片（一次繪製幾百棵），
 *       大小、顏色隨機。數量跟著設定的樹木密度與畫質。</li>
 *   <li>地平線：一圈圓筒貼圖（遠山／森林／城市天際線／沙丘／海岸），顏色往霧的顏色混，下緣接進霧裡；不吃霧、不寫深度。</li>
 *   <li>特色：紅牛賽道後方阿爾卑斯山（雪頂）、斯帕森林與丘陵、鈴鹿摩天輪與雲霄飛車輪廓、摩納哥港口水面與遊艇、
 *       新加坡城市天際線與窗戶燈光、吉達海岸線、贊德沃特沙丘、巴庫市區天際線（舊城牆原本就有）；其他賽道依主題。</li>
 *   <li>所有景物都用 TrackData.trackDist（離中心線的距離）與看台位置檢查，不會進入賽道、緩衝區與護牆範圍；
 *       放在地面上（meshGroundY），不浮空、不插進地裡。</li>
 * </ul>
 */
final class Landscape {
    private Landscape() {
    }

    private static TrackData T;
    /** 夜間要調暗的材質（地平線剪影）與白天的顏色。 */
    private static final List<Three.Material> NIGHT = new ArrayList<>();
    private static final List<Integer> DAY = new ArrayList<>();
    private static Three.Material skyline;
    /** 每個放下的景物的位置與半徑 {x, z, r}（測試用：檢查有沒有伸進賽道、緩衝區與護牆）。 */
    private static final List<double[]> FOOT = new ArrayList<>();

    static void foot(double x, double z, double r, int kind) {
        FOOT.add(new double[] {x, z, r, kind});
    }

    /**
     * 測試用（3.5）：每個景物離護牆線（中心線＋wl／wr，依它在賽道的哪一側）最近的距離（扣掉自己的半徑）。
     * 傳回 JSON：數量、最小間距、間距小於 0 的數量、最小間距是哪一種景物（0 樹、1 遠處的樹、2 沙丘、3 崗亭、4 攝影塔、5 摩天輪、6 雲霄飛車、7 遊艇、8 代表景物）。
     */
    /** (x, z) 半徑 r 的東西離護牆線（每一段賽道各自的 wl／wr）的最小間距；負的 = 伸進護牆以內。 */
    static double wallClear(TrackData t, double x, double z, double r) {
        double c = 1e9;
        for (int j = 0; j < t.n; j++) {
            double dx = x - t.px[j], dz = z - t.pz[j], d = Math.sqrt(dx * dx + dz * dz);
            if (d - r - 60 > c) continue;
            double side = dx * t.nx[j] + dz * t.nz[j], wall = side >= 0 ? t.wl[j] : t.wr[j];
            c = Math.min(c, d - r - wall);
        }
        return c;
    }

    static String check(TrackData t) {
        double minC = 1e9;
        int bad = 0, minKind = -1;
        int[] perKind = new int[9];
        for (double[] f : FOOT) {
            double c = wallClear(t, f[0], f[1], f[2]);
            perKind[(int) f[3]]++;
            if (c < 0) bad++;
            if (c < minC) {
                minC = c;
                minKind = (int) f[3];
            }
        }
        StringBuilder b = new StringBuilder("{\"n\":").append(FOOT.size()).append(",\"minClear\":").append(Math.round(minC * 100) / 100.0).append(",\"minKind\":").append(minKind)
                .append(",\"bad\":").append(bad).append(",\"kinds\":[");
        for (int k = 0; k < perKind.length; k++) b.append(k > 0 ? "," : "").append(perKind[k]);
        return b.append("]}").toString();
    }

    private static Three.Geometry g(Three.Geometry x) {
        TrackScene.geos.add(x);
        return x;
    }

    private static Three.Material keep(Three.Material m) {
        return TrackScene.keep(m);
    }

    private static Three.Mesh add(Three.Geometry geo, Three.Material m) {
        return TrackScene.add(g(geo), m);
    }

    private static void inst(Three.Instanced im) {
        im.setFrustumCulled(false); // r128 的 InstancedMesh 用原始幾何（在原點）判斷在不在畫面裡，會整批消失
        Scenery.INST.add(im);
        Scenery.INST_FULL.add(im.getCount());
        TrackScene.group.add(im);
    }

    private static double gy(double x, double z) {
        return TrackScene.meshGroundY(x, z);
    }

    /** 一個離賽道至少 minD、最多 maxD（中心線距離）且不在看台的位置；找不到傳回 null。 */
    private static double[] spot(double minD, double maxD, double clear, int tries) {
        for (int k = 0; k < tries; k++) {
            double a = Math.random() * Math.PI * 2, r = Math.sqrt(Math.random()) * (T.rad + maxD);
            double x = T.cx + Math.cos(a) * r, z = T.cz + Math.sin(a) * r;
            double d = T.trackDist(x, z, maxD + 40);
            if (d > minD && d < maxD && !Crowd.blocks(x, z, clear) && !Landmarks.blocks(x, z, clear)) return new double[] {x, z, d};
        }
        return null;
    }

    static void dispose() {
        LODS.clear();
        CARDS.clear();
        windows = null;
        NIGHT.clear();
        DAY.clear();
        skyline = null;
    }

    /** 換賽道時（Scenery 之後）：樹、地平線、特色景物、崗亭與攝影塔。 */
    static void build(TrackData t, TrackDef def, TrackScene.Theme th) {
        T = t;
        windows = null;
        FOOT.clear();
        Landmarks.feet();
        NIGHT.clear();
        DAY.clear();
        skyline = null;
        trees(def, th);
        horizon(def, th);
        landmarks(def, th);
        facilities(def);
        Palms.build(t, def);
    }

    // ================= 樹木 =================
    private static void trees(TrackDef def, TrackScene.Theme th) {
        int want = th.trees;
        if ("be-1925".equals(def.id)) want = (int) (want * 1.4); // 斯帕：茂密森林
        if ("it-1922".equals(def.id)) want = (int) (want * 1.8); // 蒙札：在皇家公園的樹林裡
        double wallClr = Math.min(def.wall, 24) + 14;
        List<double[]> near = new ArrayList<>(), far = new ArrayList<>();
        int tries = 0, cap = Assets.has() ? 2000 : Gfx.lv >= 2 ? 460 : Gfx.lv >= 1 ? 260 : 140; // 有素材時只畫鏡頭附近的（見 view），不必限制
        TrackData.At at = new TrackData.At();
        while (near.size() + far.size() < want && tries < want * 25) {
            tries++;
            double a = Math.random() * Math.PI * 2, r = Math.sqrt(Math.random()) * (T.rad + 520);
            double x = T.cx + Math.cos(a) * r, z = T.cz + Math.sin(a) * r;
            // 4.0.0-alpha.9：大多沿著賽道兩旁長、一叢叢的（原本平均撒在整片場地，賽道邊很空）
            int have = near.size() + far.size();
            boolean grove = have > 20 && th.bld == 0;
            if (grove && tries % 4 != 0) {
                List<double[]> from = near.isEmpty() || !far.isEmpty() && Math.random() * have > near.size() ? far : near;
                double[] m = from.get((int) (Math.random() * from.size()));
                double g = 5 + Math.random() * 11;
                x = m[0] + Math.cos(a) * g;
                z = m[1] + Math.sin(a) * g;
            } else if (th.bld == 0 && tries % 8 != 0) {
                T.at(Math.random() * T.n * T.ds, (Math.random() < .5 ? -1 : 1) * (wallClr + Math.pow(Math.random(), 1.6) * 100), at);
                x = at.x;
                z = at.z;
            }
            double d = T.trackDist(x, z, 120);
            if (d <= wallClr || Crowd.blocks(x, z, 7) || Landmarks.blocks(x, z, 6)) continue;
            double[] q = {x, z, 0.7 + Math.random() * 0.8, Math.random(), 0};
            if (d < 160 && wallClear(T, x, z, 4.5 * q[2]) < 4) continue; // 緩衝區特別寬的地方：每一段的護牆線都要避開
            if (d < 80 && near.size() < cap) near.add(q);
            else if (Math.random() < (Gfx.lv >= 2 ? 1 : Gfx.lv >= 1 ? 0.6 : 0.4)) far.add(q); // 遠處的貼片：中畫質 60%、低畫質 40%
        }
        Three.Color base = Three.color(th.tree), col = Three.color(0xffffff);
        // ---- 近處：三種樹型（各自的樹冠＋共用的樹幹） ----
        if (!near.isEmpty()) {
            // 4.0.0-alpha.9：樹木模型（Quaternius，CC0）：葉片數依畫質減少、每片放大補滿；沒有載入素材時用程式產生的樹冠
            boolean as = Assets.has();
            int K = as ? 4 : 3;
            Three.Geometry[] crowns = new Three.Geometry[K], trunks = new Three.Geometry[K];
            if (as) {
                String[] names = {"pine", "oak", "ash", "birch"};
                int n = Gfx.lv >= 2 ? 220 : Gfx.lv >= 1 ? 110 : 48;
                for (int k = 0; k < K; k++) {
                    crowns[k] = g(Assets.leaves(names[k], n, Gfx.lv >= 2 ? 1 : Gfx.lv >= 1 ? 1.28 : 1.75));
                    trunks[k] = g(Assets.trunk(names[k] + "T"));
                }
            } else {
                crowns[0] = g(Foliage.conifer(Gfx.lv));
                crowns[1] = g(Foliage.broad(Gfx.lv));
                crowns[2] = g(Foliage.poplar(Gfx.lv));
                for (int k = 0; k < K; k++) {
                    trunks[k] = g(Three.cylinder(0.42, 0.55, 5, 5));
                    trunks[k].translate(0, 2.5, 0);
                }
            }
            // 斯帕與斯皮爾堡多針葉；沙漠、海岸、市區沒有針葉
            boolean dry = as && ("desert".equals(def.theme) || "corniche".equals(def.theme) || "city".equals(def.theme));
            double conif = dry ? 0 : as && ("forest".equals(def.theme) || "at-1969".equals(def.id)) ? .62 : .45;
            int[] counts = new int[K], kind = new int[near.size()];
            for (int i = 0; i < kind.length; i++) {
                double v = near.get(i)[3], w = (v - conif) / (1 - conif);
                kind[i] = v < conif ? 0 : as ? (w < .4 ? 1 : w < .75 ? 2 : 3) : w < .73 ? 1 : 2;
                counts[kind[i]]++;
            }
            boolean blossom = as && "jp-1962".equals(def.id); // 鈴鹿：四月的比賽，部分闊葉樹是櫻花
            Three.Material leafMat = keep(as ? Three.lambert(Params.of().o("map", Assets.tex("leaf", true, false, 1)).b("vertexColors", true).n("alphaTest", .35).get())
                    : Three.lambert(Params.of().o("map", Foliage.leaves()).b("vertexColors", true).get()));
            Three.Material barkMat = keep(Three.lambert(Params.of().hex("color", 0x5b4532).b("vertexColors", as).get()));
            Three.Obj3D o = Three.obj3d();
            double[] fr = as ? new double[] {3.4, 4.7, 3.6, 3.4} : new double[] {3.6, 4.1, 1.7}, hu = as ? new double[] {-.01, .03, .015, .045} : new double[] {0, .03, -.01}, li = as ? new double[] {.0, .08, .06, .10} : new double[] {0, .05, -.03};
            for (double[] q : near) q[4] = 1;
            if (as) far.addAll(near); // 離鏡頭遠的時候改畫貼片（見 view）
            for (int type = 0; type < K; type++) {
                if (counts[type] == 0) continue;
                Three.Instanced cr = Three.instanced(crowns[type], leafMat, counts[type]), tr = Three.instanced(trunks[type], barkMat, counts[type]);
                int ci = 0;
                for (int i = 0; i < kind.length; i++) {
                    if (kind[i] != type) continue;
                    double[] q = near.get(i);
                    double sc = q[2];
                    o.getPosition().set(q[0], gy(q[0], q[1]) - 0.2, q[1]);
                    o.getScale().set(sc, sc * (0.9 + Math.random() * 0.25), sc);
                    o.getRotation().setY(Math.random() * 6);
                    o.updateMatrix();
                    cr.setMatrixAt(ci, o.getMatrix());
                    tr.setMatrixAt(ci++, o.getMatrix());
                    foot(q[0], q[1], fr[type] * sc, 0);
                    Contact.add(q[0], q[1], (fr[type] + .4) * sc);
                    if (blossom && type != 0 && Math.random() < .45) col.setHex(0xff9dbb).offsetHSL(0, 0, (Math.random() - .5) * 0.06);
                    else col.copy(base).offsetHSL(hu[type] + (Math.random() - .5) * 0.05, 0, li[type] + (Math.random() - .5) * 0.09);
                    cr.setColorAt(ci - 1, col);
                }
                Mirror.mark(cr);
                inst(cr);
                Mirror.mark(tr);
                inst(tr);
                if (as) for (int side = 0; side < 2; side++) LODS.add(new Lod(side == 0 ? cr : tr, near, kind, type));
            }
            if (as && Gfx.lv >= 1) bushes(near, th, col);
        }
        // ---- 遠處：面向鏡頭的貼片（Points），一次繪製 ----
        boolean as = Assets.has();
        double pines = "desert".equals(def.theme) || "corniche".equals(def.theme) || "city".equals(def.theme) ? 0 : "forest".equals(def.theme) || "at-1969".equals(def.id) ? .62 : .45;
        for (int pass = 0; pass < (as ? 2 : 1); pass++) { // 素材有兩種剪影（針葉、闊葉），各一次
            List<double[]> L = new ArrayList<>();
            for (double[] q : far) if (!as || q[3] < pines == (pass == 0)) L.add(q);
            if (L.isEmpty()) continue;
            float[] pos = new float[L.size() * 3], cc = new float[L.size() * 3];
            for (int i = 0; i < L.size(); i++) {
                double[] q = L.get(i);
                pos[i * 3] = (float) q[0];
                pos[i * 3 + 1] = (float) (gy(q[0], q[1]) + (as ? 7.0 : 6.2 * q[2]));
                pos[i * 3 + 2] = (float) q[1];
                if (q[4] == 0) foot(q[0], q[1], 7.5 * q[2], 1); // 貼片 15 × 比例的一半
                col.copy(base).offsetHSL((Math.random() - .5) * 0.05 + (as && pass == 1 ? .025 : 0), 0, (Math.random() - .5) * 0.1 + (as && pass == 1 ? .07 : 0));
                cc[i * 3] = (float) col.getR();
                cc[i * 3 + 1] = (float) col.getG();
                cc[i * 3 + 2] = (float) col.getB();
            }
            Three.Geometry pg = g(Three.geometry());
            Three.Attr pa = Three.attr(pos, 3);
            pg.setAttribute("position", pa);
            if (as) CARDS.add(new Cards(L, near, pos, pa));
            pg.setAttribute("color", Three.attr(cc, 3));
            Three.Obj3D pts = Three.points(pg, keep(Three.pointsMaterial(Params.of().n("size", 15).o("map", as ? Assets.tex(pass == 0 ? "far_pine" : "far_oak", true, false, 1) : treeSprite()).b("vertexColors", true)
                    .n("alphaTest", as ? .4 : 0.5).b("sizeAttenuation", true).get())));
            Mirror.mark(pts);
            Three.userData(pts, "q", 0);
            TrackScene.group.add(pts);
        }
    }

    // ================= 樹木的遠近切換（4.0.0-alpha.9） =================
    /** 一批立體的樹（或灌木）：每格只把鏡頭附近、在前方的排到前面畫，其餘的由貼片代替。 */
    private static final class Lod {
        final Three.Instanced m;
        final float[] all, buf, colAll, colBuf;
        final double[] x, z;
        int shown = -1;
        long key;

        Lod(Three.Instanced m, List<double[]> at, int[] kind, int type) {
            this.m = m;
            int n = m.getCount(), c = 0;
            all = new float[n * 16];
            buf = new float[n * 16];
            colAll = new float[n * 3];
            colBuf = new float[n * 3];
            x = new double[n];
            z = new double[n];
            for (int i = 0; i < at.size(); i++)
                if (kind == null || kind[i] == type) {
                    x[c] = at.get(i)[0];
                    z[c++] = at.get(i)[1];
                }
            Assets.instRead(m, all, colAll);
            Assets.instShare(m, buf, colBuf);
            full();
        }

        void full() {
            System.arraycopy(all, 0, buf, 0, all.length);
            System.arraycopy(colAll, 0, colBuf, 0, colAll.length);
            m.setCount(x.length);
            Assets.instDirty(m);
            shown = -1;
        }

        void view(double cx, double cz, double fx, double fz, double r) {
            long k = 7;
            int n = 0;
            for (int i = 0; i < x.length; i++) if (seen(x[i], z[i], cx, cz, fx, fz, r)) {
                k = k * 31 + i;
                n++;
            }
            if (n == shown && k == key) return;
            shown = n;
            key = k;
            n = 0;
            for (int i = 0; i < x.length; i++) if (seen(x[i], z[i], cx, cz, fx, fz, r)) {
                System.arraycopy(all, i * 16, buf, n * 16, 16);
                System.arraycopy(colAll, i * 3, colBuf, n * 3, 3);
                n++;
            }
            m.setCount(n);
            m.setVisible(n > 0);
            Assets.instDirty(m);
        }

        /** 在半徑 r 內，而且不在鏡頭後面（留 14 m）。 */
        private static boolean seen(double x, double z, double cx, double cz, double fx, double fz, double r) {
            double dx = x - cx, dz = z - cz;
            return dx * dx + dz * dz < r * r && dx * fx + dz * fz > -14;
        }
    }

    /** 貼片：立體的樹在半徑內時，把同一棵的貼片藏到地下。 */
    private static final class Cards {
        final double[][] q;
        final float[] pos, y;
        final boolean[] solid;
        final Three.Attr attr;

        Cards(List<double[]> L, List<double[]> near, float[] pos, Three.Attr attr) {
            java.util.HashSet<double[]> s = new java.util.HashSet<>(near); // 陣列以身分比較
            q = L.toArray(new double[0][]);
            this.pos = pos;
            this.attr = attr;
            y = new float[q.length];
            solid = new boolean[q.length];
            for (int i = 0; i < q.length; i++) {
                y[i] = pos[i * 3 + 1];
                solid[i] = s.contains(q[i]);
            }
        }

        void view(double cx, double cz, double r) {
            boolean ch = false;
            for (int i = 0; i < q.length; i++) {
                if (!solid[i]) continue;
                double dx = q[i][0] - cx, dz = q[i][1] - cz;
                float v = dx * dx + dz * dz < r * r ? -9999 : y[i];
                if (pos[i * 3 + 1] != v) {
                    pos[i * 3 + 1] = v;
                    ch = true;
                }
            }
            if (ch) attr.setNeedsUpdate(true);
        }
    }

    private static final List<Lod> LODS = new ArrayList<>();
    private static final List<Cards> CARDS = new ArrayList<>();

    /** 每格（主場景畫之前）：依鏡頭位置決定哪些樹是立體的。 */
    static void view() {
        if (LODS.isEmpty()) return;
        Three.Vec3 c = Gfx.camera.getPosition();
        double[] d = Gfx.viewDir();
        double l = Math.hypot(d[0], d[2]), fx = l > .3 ? d[0] / l : 0, fz = l > .3 ? d[2] / l : 0, r = Gfx.lv >= 2 ? 190 : Gfx.lv >= 1 ? 130 : 85;
        for (Lod o : LODS) o.view(c.getX(), c.getZ(), fx, fz, r);
        for (Cards k : CARDS) k.view(c.getX(), c.getZ(), r);
    }

    /** 烤場景影子之前：所有的樹都畫。 */
    static void viewAll() {
        for (Lod o : LODS) {
            o.full();
            o.m.setVisible(true);
        }
    }

    /** 近處的樹腳下與空地上的灌木（中畫質以上）。 */
    private static void bushes(List<double[]> near, TrackScene.Theme th, Three.Color col) {
        int want = (int) (near.size() * (Gfx.lv >= 2 ? .9 : .5));
        if (want == 0) return;
        List<double[]> at = new ArrayList<>();
        for (int k = 0; k < want * 3 && at.size() < want; k++) {
            double[] q = near.get((int) (Math.random() * near.size()));
            double a = Math.random() * 6.283, r = 2.5 + Math.random() * 5, x = q[0] + Math.cos(a) * r, z = q[1] + Math.sin(a) * r;
            if (wallClear(T, x, z, 2.5) < 3 || Crowd.blocks(x, z, 3)) continue;
            at.add(new double[] {x, z});
        }
        if (at.isEmpty()) return;
        Three.Instanced b = Three.instanced(g(Assets.leaves("bush", Gfx.lv >= 2 ? 44 : 22, Gfx.lv >= 2 ? 1.1 : 1.45)),
                keep(Three.lambert(Params.of().o("map", Assets.tex("leaf", true, false, 1)).b("vertexColors", true).n("alphaTest", .35).get())), at.size());
        Three.Obj3D o = Three.obj3d();
        Three.Color base = Three.color(th.tree);
        for (int i = 0; i < at.size(); i++) {
            double[] q = at.get(i);
            double sc = .55 + Math.random() * .7;
            o.getPosition().set(q[0], gy(q[0], q[1]) - .1, q[1]);
            o.getScale().set(sc, sc, sc);
            o.getRotation().setY(Math.random() * 6);
            o.updateMatrix();
            b.setMatrixAt(i, o.getMatrix());
            col.copy(base).offsetHSL(.02 + (Math.random() - .5) * .06, 0, .05 + (Math.random() - .5) * .08);
            b.setColorAt(i, col);
        }
        Mirror.mark(b);
        inst(b);
        LODS.add(new Lod(b, at, null, 0));
    }

    private static Three.Texture treeTex;

    /** 遠處樹木的貼片：一棵樹的剪影（白色，用頂點顏色上色）。 */
    private static Three.Texture treeSprite() {
        if (treeTex != null) return treeTex;
        treeTex = Gfx.canvasTex(128, 128, Foliage::sprite, false);
        Gfx.keep(treeTex);
        return treeTex;
    }

    // ================= 地平線 =================
    /** 主題 → 剪影的種類。 */
    private static String horizonKind(TrackDef def, TrackScene.Theme th) {
        switch (def.id) {
            case "at-1969":
                return "alps";
            case "be-1925":
                return "forest";
            case "sg-2008":
            case "az-2016":
            case "mc-1929":
                return "city";
            case "nl-1948":
                return "dunes";
            case "sa-2021":
                return "coast";
            default:
                break;
        }
        switch (def.theme) {
            case "city":
                return "city";
            case "forest":
                return "forest";
            case "desert":
                return "mesa";
            case "dune":
                return "dunes";
            case "corniche":
                return "coast";
            default:
                return "hills";
        }
    }

    private static int hx(String c) {
        return Integer.parseInt(c.substring(1), 16);
    }

    private static void horizon(TrackDef def, TrackScene.Theme th) {
        String kind = horizonKind(def, th);
        int W = Gfx.lv >= 2 ? 2048 : 1024, H = Gfx.lv >= 2 ? 256 : 128;
        Three.Color fog = Three.color(th.fog), far = Three.color(th.hill).lerp(fog, 0.62), near = Three.color(th.hill).lerp(fog, 0.38);
        if ("city".equals(kind)) {
            far = Three.color(0x8c96a2).lerp(fog, 0.5);
            near = Three.color(0x6a737e).lerp(fog, 0.35);
        } else if ("alps".equals(kind)) {
            far = Three.color(0x7d8aa0).lerp(fog, 0.45);
            near = Three.color(0x5f7360).lerp(fog, 0.4);
        } else if ("dunes".equals(kind) || "mesa".equals(kind)) {
            far = Three.color(0xcdb98c).lerp(fog, 0.5);
            near = Three.color(0xb99f70).lerp(fog, 0.35);
        }
        if (Look.on) { // 剪影本來的顏色（霧由著色器加）：遠的一層稍微淡一點
            fog = Three.color(0xb8c4d0);
            far = Three.color(th.hill).lerp(fog, 0.34);
            near = Three.color(th.hill).lerp(Three.color(0x20302c), 0.30);
            if ("city".equals(kind)) {
                far = Three.color(0x9aa2ac);
                near = Three.color(0x6a7078);
            }
        }
        final Three.Color fogC = fog;
        String fc = "#" + far.getHexString(), nc = "#" + near.getHexString();
        boolean lit = "city".equals(kind);
        // 城市的大樓先排好（剪影與夜間窗戶用同一組）：{x, 寬, 高}（0–1，依貼圖寬高）
        List<double[]> blds = new ArrayList<>();
        if (lit)
            for (int layer = 0; layer < 2; layer++) {
                double x = 0;
                while (x < 1) {
                    double bw = 0.006 + Math.random() * 0.016, bh = layer == 0 ? 0.15 + Math.random() * 0.45 : 0.08 + Math.random() * 0.28;
                    if (Math.random() < 0.06 && layer == 0) bh = 0.7; // 幾棟摩天大樓
                    blds.add(new double[] {x, bw, bh, layer});
                    x += bw;
                }
            }
        Three.Texture tx = Gfx.canvasTex(W, H, (c, w, h) -> {
            c.clearRect(0, 0, w, h);
            for (int layer = 0; layer < 2; layer++) {
                c.setFillStyle(layer == 0 ? fc : nc);
                double base = h * (layer == 0 ? 0.62 : 0.8);
                c.beginPath();
                c.moveTo(0, h);
                if ("city".equals(kind)) {
                    for (double[] b : blds) {
                        if (b[3] != layer) continue;
                        c.lineTo(b[0] * w, h - b[2] * h);
                        c.lineTo((b[0] + b[1]) * w, h - b[2] * h);
                    }
                } else {
                    // 山、丘陵、森林、沙丘、台地：週期性的起伏（左右接得起來）
                    for (int x = 0; x <= w; x += 4) {
                        double u = x / (double) w * Math.PI * 2, y;
                        if ("alps".equals(kind))
                            y = base - h * (0.38 + 0.22 * Math.sin(u * 3 + layer) + 0.14 * Math.abs(Math.sin(u * 11 + 1.3)) + 0.06 * Math.sin(u * 29)) * (layer == 0 ? 1 : 0.45);
                        else if ("forest".equals(kind))
                            y = base - h * (0.12 + 0.06 * Math.sin(u * 4 + layer) + 0.03 * Math.sin(u * 60) + 0.04 * Math.abs(Math.sin(u * 170)));
                        else if ("dunes".equals(kind)) y = base - h * (0.08 + 0.06 * Math.sin(u * 5 + layer) + 0.03 * Math.sin(u * 13));
                        else if ("mesa".equals(kind)) y = base - h * (Math.sin(u * 4 + layer) > 0.3 ? 0.26 : 0.08) - h * 0.02 * Math.sin(u * 40);
                        else if ("coast".equals(kind)) y = base - h * (layer == 0 ? 0.14 + 0.08 * Math.sin(u * 3) : 0.04);
                        else y = base - h * (0.16 + 0.1 * Math.sin(u * 3 + layer) + 0.05 * Math.sin(u * 9));
                        c.lineTo(x, y);
                    }
                }
                c.lineTo(w, h);
                c.closePath();
                c.fill();
                if ("alps".equals(kind) && layer == 0) { // 雪頂：最高的地方塗白
                    c.setFillStyle("rgba(245,248,252,.85)");
                    for (int x = 0; x <= w; x += 4) {
                        double u = x / (double) w * Math.PI * 2;
                        double y = base - h * (0.38 + 0.22 * Math.sin(u * 3) + 0.14 * Math.abs(Math.sin(u * 11 + 1.3)) + 0.06 * Math.sin(u * 29));
                        double sl = h * (0.24 + 0.05 * Math.sin(u * 17) + 0.03 * Math.sin(u * 41 + 2)); // 雪線高低起伏
                        if (y >= sl) continue;
                        if (!Look.on) c.fillRect(x, y, 4, sl - y + 2);
                        else { // 每一格畫成梯形，雪線是平滑的斜線
                            double u2 = (x + 4) / (double) w * Math.PI * 2, y2 = base - h * (0.38 + 0.22 * Math.sin(u2 * 3) + 0.14 * Math.abs(Math.sin(u2 * 11 + 1.3)) + 0.06 * Math.sin(u2 * 29));
                            double s2 = Math.max(y2, h * (0.24 + 0.05 * Math.sin(u2 * 17) + 0.03 * Math.sin(u2 * 41 + 2)));
                            c.beginPath();
                            c.moveTo(x, y);
                            c.lineTo(x + 4.3, y2);
                            c.lineTo(x + 4.3, s2 + 1);
                            c.lineTo(x, sl + 1);
                            c.fill();
                        }
                    }
                }
            }

            if (Look.on) return; // 新的畫法：下緣融進霧裡由著色器依時段算
            // 下緣淡進霧的顏色
            Three.Color fg = fogC;
            com.grid2026.bridge.Canvas2D.Gradient gr = c.createLinearGradient(0, h * 0.7, 0, h);
            gr.addColorStop(0, "rgba(" + (int) (fg.getR() * 255) + "," + (int) (fg.getG() * 255) + "," + (int) (fg.getB() * 255) + ",0)");
            gr.addColorStop(1, "rgba(" + (int) (fg.getR() * 255) + "," + (int) (fg.getG() * 255) + "," + (int) (fg.getB() * 255) + ",1)");
            c.setFillGradient(gr);
            c.fillRect(0, h * 0.7, w, h * 0.3);
        }, true);
        tx.setWrapT(Three.CLAMP_WRAPPING); // 上緣不可以接到下緣（否則天空會有一條線）
        TrackScene.texs.add(tx);
        // 圓筒只比剪影高一點（每一格都要畫，越矮越省）
        double R = Math.min(T.rad + 2700, 5300), Hh = Math.max(380, R * 0.115);
        Three.Geometry cyl = g(Three.cylinderOpen(R, Hh, 48));
        Three.Attr uv = cyl.getAttribute("uv");
        for (int i = 0; i < uv.getCount(); i++) uv.setXY(i, uv.getX(i) * 2, uv.getY(i));
        Three.Material m = keep(Three.basic(Params.of().o("map", tx).b("transparent", true).b("depthWrite", false).b("fog", Look.on).i("side", Three.BACK_SIDE).get()));
        Look.skyline(m);
        Three.Mesh ring = add(cyl, m);
        ring.getPosition().set(T.cx, T.havg + Hh / 2 - 30, T.cz);
        ring.setRenderOrder(-1);
        ring.setFrustumCulled(false);
        Mirror.mark(ring);
        NIGHT.add(m);
        DAY.add(0xffffff);
        skyline = m;
        // 城市：夜間亮起的窗戶（同樣大小的第二圈，加法混色，只有夜間顯示）
        if (lit) {
            Three.Texture wt = Gfx.canvasTex(W, H, (c, w, h) -> {
                c.setFillStyle("#000000");
                c.fillRect(0, 0, w, h);
                for (double[] b : blds) {
                    double x0 = b[0] * w, bw = b[1] * w, top = h - b[2] * h;
                    for (double y = top + 3; y < h * 0.86; y += 4)
                        for (double x = x0 + 1; x < x0 + bw - 1; x += 3) {
                            if (Math.random() > (b[3] == 0 ? 0.32 : 0.22)) continue;
                            double r = Math.random();
                            c.setFillStyle(r < 0.7 ? "#ffd28a" : r < 0.9 ? "#f4f2e6" : "#9fd4ff");
                            c.fillRect(x, y, 1.6, 1.6);
                        }
                }
            }, false);
            wt.setWrapT(Three.CLAMP_WRAPPING);
            TrackScene.texs.add(wt);
            Three.Material wm = keep(Three.basic(Params.of().o("map", wt).b("transparent", true).i("blending", Three.ADDITIVE_BLENDING).b("depthWrite", false).b("fog", false)
                    .i("side", Three.BACK_SIDE).get()));
            windows = TrackScene.add(cyl, wm);
            windows.getPosition().set(T.cx, T.havg + Hh / 2 - 30, T.cz);
            windows.setRenderOrder(-1);
            windows.setFrustumCulled(false);
            windows.setVisible(false);
            Three.userData(windows, "keep", 1);
            Mirror.mark(windows);
        }
    }

    private static Three.Mesh windows;

    /** 夜間（Night.apply）：地平線剪影調暗（城市的窗戶仍看得到）。 */
    static void night(boolean n) {
        if (!Look.on) for (Three.Material m : NIGHT) m.getColor().setHex(n ? 0x2a2e38 : 0xffffff);
        if (windows != null) windows.setVisible(n);
        Landmarks.night(n);
    }

    // ================= 特色景物 =================
    private static void landmarks(TrackDef def, TrackScene.Theme th) {
        switch (def.id) {
            case "jp-1962":
                ferrisWheel();
                break;
            case "mc-1929":
                sea(true);
                break;
            case "sa-2021":
                sea(false);
                break;
            case "nl-1948":
                dunes(90);
                break;
            default:
                if ("dune".equals(def.theme)) dunes(50);
                break;
        }
    }

    /** 鈴鹿：摩天輪（輪圈、輪輻、車廂、支架）與一段雲霄飛車的軌道輪廓。原創造型。 */
    private static void ferrisWheel() {
        double[] p = null;
        for (int k = 0; k < 40 && p == null; k++) {
            p = spot(70, 260, 40, 30);
            if (p != null && wallClear(T, p[0], p[1], 33) < 10) p = null;
        }
        if (p == null) return;
        double R = 32, cy = R + 6, x = p[0], z = p[1], y0 = gy(x, z);
        double face = Math.atan2(T.cx - x, T.cz - z); // 輪面朝向賽道中心
        foot(x, z, R + 1, 5);
        Three.Obj3D wheel = Three.group();
        wheel.getPosition().set(x, y0 + cy, z);
        wheel.getRotation().setY(face);
        Three.Material steel = keep(Three.lambert(Params.of().hex("color", 0xe8ecef).get()));
        Three.Material cab = keep(Three.lambert(Params.of().hex("color", 0xd94c4c).get()));
        Three.Mesh rim = Three.mesh(g(Three.torus(R, 0.45, 8, 48)), steel);
        wheel.add(rim);
        Three.Mesh rim2 = Three.mesh(g(Three.torus(R * 0.55, 0.3, 6, 32)), steel);
        wheel.add(rim2);
        for (int k = 0; k < 16; k++) {
            double a = k / 16.0 * Math.PI * 2;
            Three.Mesh sp = Three.mesh(g(Three.cylinder(0.12, 0.12, R, 4)), steel);
            sp.getPosition().set(Math.cos(a) * R / 2, Math.sin(a) * R / 2, 0);
            sp.getRotation().setZ(a - Math.PI / 2);
            wheel.add(sp);
            Three.Mesh cb = Three.mesh(g(Three.box(2.2, 2.4, 2.2)), k % 3 == 0 ? steel : cab);
            cb.getPosition().set(Math.cos(a) * R, Math.sin(a) * R - 2, 0);
            wheel.add(cb);
        }
        TrackScene.geos.addAll(Gfx.mergeChildren(wheel, null, 0)); // 輪子的零件依材質合併（2 次繪製）
        TrackScene.group.add(wheel);
        // A 字形支架
        for (int sd = -1; sd <= 1; sd += 2) {
            Three.Mesh leg = add(Three.cylinder(0.5, 0.7, cy + 2, 6), steel);
            double lx = Math.sin(face + Math.PI / 2) * sd * 6, lz = Math.cos(face + Math.PI / 2) * sd * 6;
            leg.getPosition().set(x + lx * 0.5, y0 + cy / 2, z + lz * 0.5);
            leg.getRotation().set(0, face, sd * 0.16, "YXZ");
        }
        // 雲霄飛車：一圈高低起伏的軌道（細的方柱連成）
        Three.Material rail = keep(Three.lambert(Params.of().hex("color", 0xf2b33d).get()));
        double cx = x + Math.sin(face) * -70, cz = z + Math.cos(face) * -70;
        if (T.trackDist(cx, cz, 140) < 42 + 45 || Crowd.blocks(cx, cz, 45) || wallClear(T, cx, cz, 42) < 10) return; // 軌道外圈 42 m，離賽道中心線至少再 45 m
        int seg = 36;
        foot(cx, cz, 42, 6);
        double px0 = 0, py0 = 0, pz0 = 0;
        for (int k = 0; k <= seg; k++) {
            double a = k / (double) seg * Math.PI * 2, rx = cx + Math.cos(a) * 42, rz = cz + Math.sin(a) * 26, ry = gy(rx, rz) + 8 + 10 * Math.max(0, Math.sin(a * 2)) + 4 * Math.sin(a * 5);
            if (k > 0) {
                double dx = rx - px0, dy = ry - py0, dz = rz - pz0, L = Math.sqrt(dx * dx + dy * dy + dz * dz);
                Three.Mesh b = add(Three.box(0.7, 0.35, L), rail);
                b.getPosition().set((rx + px0) / 2, (ry + py0) / 2, (rz + pz0) / 2);
                b.lookAt(rx, ry, rz);
                if (k % 3 == 0) {
                    Three.Mesh post = add(Three.cylinder(0.18, 0.18, ry - gy(rx, rz), 4), steel);
                    post.getPosition().set(rx, (ry + gy(rx, rz)) / 2, rz);
                }
            }
            px0 = rx;
            py0 = ry;
            pz0 = rz;
        }
    }

    /**
     * 海面（摩納哥港口、吉達海岸）：在地形網格外、離賽道最近的那一側鋪一大片水面，岸邊附近放遊艇（摩納哥）。
     * 水面只在地形網格之外，不會蓋到賽道或緩衝區。
     */
    private static void sea(boolean yachts) {
        double mg = 450, bx0 = T.bb[0] - mg, bx1 = T.bb[1] + mg, bz0 = T.bb[2] - mg, bz1 = T.bb[3] + mg;
        // 四個邊裡賽道離得最近的一邊
        double[][] side = {{bx0, (bz0 + bz1) / 2}, {bx1, (bz0 + bz1) / 2}, {(bx0 + bx1) / 2, bz0}, {(bx0 + bx1) / 2, bz1}};
        int best = 0;
        double bd = 1e9;
        for (int k = 0; k < 4; k++) {
            double d = T.trackDist(side[k][0], side[k][1], 3000);
            if (d < bd) {
                bd = d;
                best = k;
            }
        }
        double far = 4500, xa, xb, za, zb;
        if (best == 0) {
            xa = bx0 - far;
            xb = bx0;
            za = bz0 - far;
            zb = bz1 + far;
        } else if (best == 1) {
            xa = bx1;
            xb = bx1 + far;
            za = bz0 - far;
            zb = bz1 + far;
        } else if (best == 2) {
            xa = bx0 - far;
            xb = bx1 + far;
            za = bz0 - far;
            zb = bz0;
        } else {
            xa = bx0 - far;
            xb = bx1 + far;
            za = bz1;
            zb = bz1 + far;
        }
        Three.Geometry wg = g(Three.plane(xb - xa, zb - za));
        wg.rotateX(-Math.PI / 2);
        Three.Material wm = keep(Gfx.lv >= 2 ? Three.standard(Params.of().hex("color", 0x1f5f86).n("roughness", 0.22).n("metalness", 0.1).get())
                : Three.lambert(Params.of().hex("color", 0x2a6a90).get()));
        Three.Mesh w = add(wg, wm);
        w.getPosition().set((xa + xb) / 2, T.havg - 0.2, (za + zb) / 2);
        Mirror.mark(w);
        if (!yachts) return;
        // 遊艇：白色船身＋船艙，停在岸邊 40–260 公尺的水面上
        Three.Geometry hull = g(Three.box(5, 1.6, 18));
        hull.translate(0, 0.6, 0);
        Three.Geometry cabin = g(Three.box(3.6, 2, 7));
        cabin.translate(0, 2.4, -1.5);
        int n = Gfx.lv >= 2 ? 26 : Gfx.lv >= 1 ? 16 : 8;
        Three.Instanced ih = Three.instanced(hull, keep(Three.lambert(Params.of().hex("color", 0xf4f6f8).get())), n);
        Three.Instanced ic = Three.instanced(cabin, keep(Three.lambert(Params.of().hex("color", 0x2b3a4c).get())), n);
        Three.Obj3D o = Three.obj3d();
        for (int k = 0; k < n; k++) {
            double t = Math.random(), off = 40 + Math.random() * 220, x, z;
            if (best == 0) {
                x = bx0 - off;
                z = bz0 + t * (bz1 - bz0);
            } else if (best == 1) {
                x = bx1 + off;
                z = bz0 + t * (bz1 - bz0);
            } else if (best == 2) {
                x = bx0 + t * (bx1 - bx0);
                z = bz0 - off;
            } else {
                x = bx0 + t * (bx1 - bx0);
                z = bz1 + off;
            }
            double sc = 0.7 + Math.random() * 0.9;
            foot(x, z, 9 * sc, 7);
            o.getPosition().set(x, T.havg - 0.2, z);
            o.getScale().set(sc, sc, sc);
            o.getRotation().setY(Math.random() * 6);
            o.updateMatrix();
            ih.setMatrixAt(k, o.getMatrix());
            ic.setMatrixAt(k, o.getMatrix());
        }
        ih.setFrustumCulled(false);
        ic.setFrustumCulled(false);
        Mirror.mark(ih);
        Mirror.mark(ic);
        TrackScene.group.add(ih);
        TrackScene.group.add(ic);
    }

    /** 沙丘：離賽道 45–320 公尺的沙色土丘（半埋在地裡），草稀疏。 */
    private static void dunes(int n) {
        int cnt = (int) (n * (Gfx.lv >= 2 ? 1.3 : Gfx.lv >= 1 ? 1 : 0.6));
        Three.Geometry dg = g(Three.sphere(1, 10, 6));
        Three.Instanced im = Three.instanced(dg, keep(Three.lambert(Params.of().hex("color", 0xd8c48f).get())), cnt);
        Three.Obj3D o = Three.obj3d();
        int k = 0;
        for (int tries = 0; k < cnt && tries < cnt * 30; tries++) {
            double[] p = spot(45, 320, 14, 1);
            if (p == null) continue;
            double rx = 14 + Math.random() * 26, rz = 10 + Math.random() * 20, ry = 5 + Math.random() * 8;
            // 半徑不能伸進賽道：中心離賽道的距離要大於最大半徑＋15 m，也不能伸進任何一段的護牆線
            if (p[2] < Math.max(rx, rz) + 15 || wallClear(T, p[0], p[1], Math.max(rx, rz)) < 3) continue;
            o.getPosition().set(p[0], gy(p[0], p[1]) - ry * 0.35, p[1]);
            foot(p[0], p[1], Math.max(rx, rz), 2);
            o.getScale().set(rx, ry, rz);
            o.getRotation().setY(Math.random() * 6);
            o.updateMatrix();
            im.setMatrixAt(k++, o.getMatrix());
        }
        im.setCount(k);
        im.setFrustumCulled(false);
        Mirror.mark(im);
        TrackScene.group.add(im);
    }

    // ================= 賽道設施 =================
    /** 工作人員崗亭（每 300 公尺左右，在護牆後面）與電視攝影塔（最急的幾個彎外側）。 */
    private static void facilities(TrackDef def) {
        int N = T.n;
        double DS = T.ds;
        TrackData.At at = new TrackData.At();
        // ---- 崗亭 ----
        List<double[]> posts = new ArrayList<>();
        double step = Gfx.lv >= 1 ? 300 : 500;
        for (double s = 60; s < T.tl - 60; s += step) {
            int i = ((int) Math.floor(s / DS)) % N;
            int side = (posts.size() % 2 == 0) ? 1 : -1;
            for (int t2 = 0; t2 < 2; t2++, side = -side) {
                double wall = side > 0 ? T.wl[i] : T.wr[i], d = side * (wall + 3.5);
                T.at(s, d, at);
                if (wallClear(T, at.x, at.z, 1.6) < 1.0 || Crowd.blocks(at.x, at.z, 4)) continue;
                posts.add(new double[] {at.x, at.z, at.h});
                foot(at.x, at.z, 1.6, 3);
                break;
            }
        }
        if (!posts.isEmpty()) {
            Three.Geometry hut = g(Three.box(2.2, 2.5, 2.2));
            hut.translate(0, 1.25, 0);
            Three.Geometry roof = g(Three.box(2.6, 0.18, 2.6));
            roof.translate(0, 2.6, 0);
            Three.Instanced ih = Three.instanced(hut, keep(Three.lambert(Params.of().hex("color", 0xf07d2a).get())), posts.size());
            Three.Instanced ir = Three.instanced(roof, keep(Three.lambert(Params.of().hex("color", 0xe9ecef).get())), posts.size());
            Three.Obj3D o = Three.obj3d();
            for (int k = 0; k < posts.size(); k++) {
                double[] q = posts.get(k);
                o.getPosition().set(q[0], gy(q[0], q[1]), q[1]);
                o.getRotation().setY(q[2]);
                o.updateMatrix();
                ih.setMatrixAt(k, o.getMatrix());
                ir.setMatrixAt(k, o.getMatrix());
            }
            Three.userData(ih, "q", 1);
            Three.userData(ir, "q", 1);
            ih.setFrustumCulled(false);
            ir.setFrustumCulled(false);
            Mirror.mark(ih);
            Mirror.mark(ir);
            TrackScene.group.add(ih);
            TrackScene.group.add(ir);
        }
        // ---- 電視攝影塔：最急的彎（彼此相隔 300 公尺以上）外側，護牆後 8 公尺 ----
        int towers = Gfx.lv >= 2 ? 6 : Gfx.lv >= 1 ? 4 : 2;
        List<Integer> picks = new ArrayList<>();
        Integer[] order = new Integer[N];
        for (int i = 0; i < N; i++) order[i] = i;
        java.util.Arrays.sort(order, (a, b) -> Double.compare(Math.abs(T.ks[b]), Math.abs(T.ks[a])));
        Three.Material steel = keep(Three.lambert(Params.of().hex("color", 0xb8c0c8).get()));
        Three.Material cam = keep(Three.lambert(Params.of().hex("color", 0x22262b).get()));
        for (int oi = 0; oi < N && picks.size() < towers; oi++) {
            int i = order[oi];
            boolean ok = true;
            for (int pj : picks) if (T.cdist(i, pj) < 300) ok = false;
            if (!ok) continue;
            double side = T.ks[i] > 0 ? -1 : 1, wall = side > 0 ? T.wl[i] : T.wr[i], d = side * (wall + 8);
            T.at(i * DS, d, at);
            if (wallClear(T, at.x, at.z, 2.2) < 2.0 || Crowd.blocks(at.x, at.z, 5)) continue;
            picks.add(i);
            foot(at.x, at.z, 2.2, 4);
            double y0 = gy(at.x, at.z), hgt = 9;
            for (int lx = -1; lx <= 1; lx += 2)
                for (int lz = -1; lz <= 1; lz += 2) {
                    Three.Mesh leg = add(Three.box(0.16, hgt, 0.16), steel);
                    leg.getPosition().set(at.x + lx * 1.1, y0 + hgt / 2, at.z + lz * 1.1);
                }
            Three.Mesh deck = add(Three.box(3, 0.25, 3), steel);
            deck.getPosition().set(at.x, y0 + hgt, at.z);
            Three.Mesh c = add(Three.box(0.6, 0.6, 1.1), cam);
            c.getPosition().set(at.x, y0 + hgt + 0.8, at.z);
            c.getRotation().setY(at.h + (side > 0 ? -Math.PI / 2 : Math.PI / 2));
        }
    }
}
