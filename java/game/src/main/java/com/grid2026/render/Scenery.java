package com.grid2026.render;

import com.grid2026.ai.RacingLine;
import com.grid2026.bridge.Canvas2D;
import com.grid2026.bridge.Params;
import com.grid2026.bridge.People;
import com.grid2026.bridge.Three;
import com.grid2026.car.Team;
import com.grid2026.track.TrackData;
import com.grid2026.track.TrackDef;
import com.grid2026.util.JsMath;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

import static com.grid2026.render.TrackScene.DS;
import static com.grid2026.render.TrackScene.N;
import static com.grid2026.render.TrackScene.T;
import static com.grid2026.render.TrackScene.add;
import static com.grid2026.render.TrackScene.bankY;
import static com.grid2026.render.TrackScene.clearOf;
import static com.grid2026.render.TrackScene.geos;
import static com.grid2026.render.TrackScene.keep;
import static com.grid2026.render.TrackScene.lay;
import static com.grid2026.render.TrackScene.meshGroundY;
import static com.grid2026.render.TrackScene.ribbon;
import static com.grid2026.render.TrackScene.tex;
import static com.grid2026.util.JsMath.clamp;

/**
 * 賽道旁的東西（移植自原 js/track-scene.js 維修區之後的部分）：直道模式看板（X MODE／Z MODE）、
 * Overtake 偵測點與維修區限速的號誌架、彎前的距離牌（50／100／150／200），以及依畫質顯示的裝飾：
 * 彎道外側的防撞墊、直道的廣告看板（中畫質以上）、碎石區、車位前的維修員、雲與第二層遠山（高畫質），
 * 還有樹木、建築與遠山。
 *
 * <p>擺放位置用 Math.random（純外觀，與原版一樣每次載入略有不同）。看台與觀眾在第 4 階段加入，
 * 到時樹木與建築要避開看台（原 crowdBlocks）。
 */
final class Scenery {
    private Scenery() {
    }

    /** 看板立在護牆後面這麼遠（避開 0.35 m 的廣告看板和它的柱子）。 */
    static final double SIGN_BACK = 1.75;
    /** 看板離地這麼高開始（比 2.5 m 的廣告看板高 0.3 m）。 */
    static final double SIGN_CLEAR = 2.8;

    /** 賽道旁每一根柱子、橋墩與看板底座（x、z、種類）：測試時檢查有沒有立在路面或維修道上。 */
    static final class Post {
        final double x, z;
        final String kind;

        Post(double x, double z, String kind) {
            this.x = x;
            this.z = z;
            this.kind = kind;
        }
    }

    static final List<Post> POSTS = new ArrayList<>();
    /** 依「樹木密度」調整數量的 InstancedMesh（樹冠、樹幹、建築）與它們的完整數量。 */
    static final List<Three.Instanced> INST = new ArrayList<>();
    static final List<Integer> INST_FULL = new ArrayList<>();
    /** 雲的材質（夜間賽道會調暗）。 */
    static final List<Three.Material> CLOUD_MATS = new ArrayList<>();

    /** 雲的貼圖：只有雲用、換賽道不釋放（原 CLOUD_TEX）。 */
    private static Three.Texture[] cloudTex;

    /** 各車位前站著的人：兩種姿勢，每種 衣服、頸手鞋、頭盔、色帶。 */
    private static final Three.Instanced[] PITMEN = new Three.Instanced[8];
    private static int pitHide;

    /** 正在換胎的車位（位元）不站人：那一隊由 {@link PitCrew} 出場。 */
    static void pitMen(int hide) {
        if (hide == pitHide || PITMEN[0] == null) return;
        pitHide = hide;
        Three.Obj3D o = Three.obj3d();
        TrackData.At q = new TrackData.At();
        for (int t = 0; t < T.pitBoxes.length; t++)
            for (int e = 0; e < 4; e++) {
                T.at(T.pitBoxes[t] - 3.4 + e * 2.27, T.pitSide * (T.pitFront - .75), q);
                o.getPosition().set(q.x, q.y + .045, q.z);
                o.getRotation().set(0, q.h - Math.PI / 2 * T.pitSide + (e - 1.5) * -.16 * T.pitSide, 0, "XYZ");
                double k = (hide >> t & 1) != 0 ? 0 : .97 + (e + t) % 3 * .03;
                o.getScale().set(k, k, k);
                o.updateMatrix();
                for (int j = 0; j < 4; j++) PITMEN[(e + t) % 2 * 4 + j].setMatrixAt(t * 2 + e / 2, o.getMatrix());
            }
        for (Three.Instanced m : PITMEN) Three.instUpdate(m);
    }

    static void dispose() {
        java.util.Arrays.fill(PITMEN, null);
        for (Three.Instanced m : INST) m.dispose();
        INST.clear();
        INST_FULL.clear();
        CLOUD_MATS.clear();
        POSTS.clear();
        Landmarks.dispose();
    }

    /** 看板能放的位置（原 signSpot）：傳回 {離中心線距離, 額外抬高}；放不下傳回 null。 */
    static double[] signSpot(double s0, int side) {
        int i = ((int) Math.floor(T.wrapS(s0) / DS)) % N;
        double r = T.pitRel(s0);
        boolean pit = side == T.pitSide && (r < T.pitLen + 15 || r > T.tl - 15);
        if (pit) {
            boolean onWall = r > T.pitT + 10 && r < T.pitLen - T.pitT - 10;
            return onWall ? new double[]{T.pitPW, 1.6} : null; // 進出維修道的路上沒有牆
        }
        double W = side > 0 ? T.wl[i] : T.wr[i];
        for (double off : new double[]{W + SIGN_BACK, W + 0.8}) {
            double x = T.px[i] + T.nx[i] * off * side, z = T.pz[i] + T.nz[i] * off * side;
            if (clearOf(i, x, z, 0.6)) return new double[]{off, 0};
        }
        return null;
    }

    private static Three.Geometry g(Three.Geometry x) {
        geos.add(x);
        return x;
    }

    /** 深色底、彩色字的看板（4 × 2 m，原 board）。 */
    static Three.Mesh board(String text, String color) {
        Three.Texture t = tex(Gfx.canvasTex(256, 128, (c, w, h) -> {
            c.setFillStyle("#10161d");
            c.fillRect(0, 0, w, h);
            c.setFillStyle(color);
            c.setFont("800 74px \"Saira Condensed\",Arial Narrow,sans-serif");
            c.setTextAlign("center");
            c.setTextBaseline("middle");
            Canvas2D.fillTextMax(c, text, w / 2.0, h / 2.0 + 4, w - 20); // 字型沒載到時用比較寬的字，也不會被切掉
        }, false));
        return Three.mesh(g(Three.plane(4, 2)), keep(Look.back(Look.sign(Three.basic(Params.of().o("map", t).i("side", Three.DOUBLE_SIDE).get())), true)));
    }

    private static Three.Mesh post(double w, double h, Three.Material m) {
        return add(g(Three.box(w, h, w)), m);
    }

    static void build(TrackDef def, TrackScene.Theme th) {
        POSTS.clear();
        INST.clear();
        INST_FULL.clear();
        CLOUD_MATS.clear();
        TrackData.At p = new TrackData.At();
        Three.Material postMat = keep(Three.lambert(Params.of().hex("color", 0x2f3a46).get()));
        // ---- 直道模式看板 ----
        for (int z = 0; z < T.zoneA.length; z++) {
            double[] ss = {T.zoneA[z], T.zoneB[z]};
            String[] tx = {"X MODE", "Z MODE"}, cl = {"#f2b33d", "#e8edf3"};
            for (int q = 0; q < 2; q++) {
                for (int side = 1; side >= -1; side -= 2) {
                    double[] sp = signSpot(ss[q], side);
                    if (sp == null) continue;
                    T.at(ss[q], side * sp[0], p);
                    Three.Mesh b = board(tx[q], cl[q]);
                    b.getPosition().set(p.x, p.y + SIGN_CLEAR + 1 + sp[1], p.z);
                    b.getRotation().setY(p.h + Math.PI + side * 0.26);
                    TrackScene.group.add(b);
                    Three.Mesh ps = post(0.15, SIGN_CLEAR + sp[1], postMat);
                    ps.getPosition().set(p.x, p.y + (SIGN_CLEAR + sp[1]) / 2, p.z);
                    POSTS.add(new Post(p.x, p.z, sp[1] != 0 ? "pitwall" : "board"));
                }
            }
        }
        // ---- 跨過賽道的號誌架：兩根柱子在路面外、橫樑、看板在車道正上方 ----
        if (T.otdet >= 0) gantry(T.otdet, gantryOff(T.otdet, 1), -gantryOff(T.otdet, -1), "DETECT", "#ff5ad1", 5.4, postMat);
        gantry(T.pitA + T.pitT, T.pitSide * T.pitPW, T.pitSide * (T.pitFront + 0.2), "PIT 80", "#f2b33d", 5.0, postMat);
        // ---- 煞車區前的距離牌（在看台之前擺，看台會避開它們） ----
        double[] prof = distanceBoards();
        // ---- 看台、草坡與陽台（Crowd）：現在決定位置，讓樹木和建築避開；靜態合併之後才蓋 ----
        Crowd.plan(T, prof);
        Landmarks.build(T, def); // 4.0.0-alpha.14：各賽道的代表景物（先佔好位置，樹木和大樓避開）
        // ---- 依畫質的裝飾（userData.q：1 = 中畫質以上，2 = 只有高畫質） ----
        extras(def, th);
        // ---- 樹木、建築、遠山 ----
        scenery(def, th);
        Landscape.build(T, def, th); // 3.5：樹木、地平線剪影、特色景物、崗亭與攝影塔
    }

    private static double gantryOff(double s0, int side) {
        double[] sp = signSpot(s0, side);
        if (sp != null) return sp[0];
        int i = ((int) Math.floor(T.wrapS(s0) / DS)) % N;
        return (side > 0 ? T.wl[i] : T.wr[i]) + 0.75; // 被夾住時柱子立在護牆正後方
    }

    private static void gantry(double s0, double dA, double dB, String txt, String col, double hgt, Three.Material postMat) {
        TrackData.At a = T.at(s0, dA, new TrackData.At()), b = T.at(s0, dB, new TrackData.At());
        double y = Math.max(a.y, b.y) + hgt, len = JsMath.hypot(a.x - b.x, a.z - b.z);
        for (TrackData.At q : new TrackData.At[]{a, b}) {
            Three.Mesh ps = add(g(Three.box(0.3, y - q.y + 0.3, 0.3)), postMat);
            ps.getPosition().set(q.x, (y + q.y) / 2, q.z);
            POSTS.add(new Post(q.x, q.z, "PIT 80".equals(txt) ? "pitgantry" : "gantry"));
        }
        Three.Mesh bm = add(g(Three.box(len + 0.3, 0.3, 0.3)), postMat);
        bm.getPosition().set((a.x + b.x) / 2, y, (a.z + b.z) / 2);
        bm.getRotation().setY(a.h);
        Three.Mesh sg = board(txt, col);
        sg.getPosition().set((a.x + b.x) / 2, y + 1.15, (a.z + b.z) / 2);
        sg.getRotation().setY(a.h + Math.PI);
        TrackScene.group.add(sg);
    }

    /** 每個煞車區前的 50／100／150／200 距離牌（彎道外側，放不下就放內側）。 */
    private static double[] distanceBoards() {
        Team t0 = Team.ALL[0];
        double[] prof = RacingLine.profile(T, T.ks, T.gr, t0.grip, t0.power);
        List<Integer> corners = new ArrayList<>();
        int i0 = 0;
        while (prof[(i0 + 1) % N] < prof[i0] - 0.01 && i0 < N) i0++;
        int st = -1;
        for (int c = 1; c <= N + 1; c++) {
            int i = (i0 + c) % N, j = (i + 1) % N;
            boolean braking = prof[j] < prof[i] - 0.01;
            if (braking && st < 0) st = i;
            if (!braking && st >= 0) {
                if (prof[st] - prof[i] > 18) corners.add(i);
                st = -1;
            }
        }
        HashMap<Integer, Three.Material> dmat = new HashMap<>();
        Three.Material bmat = keep(Three.lambert(Params.of().hex("color", 0x2f3a46).get()));
        Three.Geometry panel = g(Three.plane(1.6, 1.2)), post = g(Three.box(0.1, 1, 0.1));
        TrackData.At p = new TrackData.At();
        int nc = corners.size();
        for (int k = 0; k < nc; k++) {
            int ci = corners.get(k), prev = corners.get((k - 1 + nc) % nc);
            double gap = nc > 1 ? ((ci - prev + N) % N) * DS : T.tl;
            double sg = Math.signum(T.ks[(ci + 8) % N]);
            int out = sg == 0 || Double.isNaN(sg) ? 1 : (int) sg;
            for (int dist : new int[]{50, 100, 150, 200}) {
                if (dist > gap - 40) break;
                double s0 = ci * DS - dist;
                int side = out;
                double[] sp = signSpot(s0, side);
                if (sp == null) {
                    side = -out;
                    sp = signSpot(s0, side);
                }
                if (sp == null) continue;
                double k2 = clamp(sp[0] / 9, 1, 1.9);
                T.at(s0, side * sp[0], p);
                Three.Material m = dmat.get(dist);
                if (m == null) {
                    final String txt = String.valueOf(dist);
                    Three.Texture tx = tex(Gfx.canvasTex(256, 192, (c, w, h) -> {
                        c.setFillStyle("#f4f5f2");
                        c.fillRect(0, 0, w, h);
                        c.setStrokeStyle("#14181d");
                        c.setLineWidth(10);
                        c.strokeRect(5, 5, w - 10, h - 10);
                        c.setFillStyle("#14181d");
                        c.setFont("800 116px \"Saira Condensed\",Arial Narrow,sans-serif");
                        c.setTextAlign("center");
                        c.setTextBaseline("middle");
                        c.fillText(txt, w / 2.0, h / 2.0 + 8);
                    }, false));
                    m = keep(Look.back(Look.sign(Three.basic(Params.of().o("map", tx).i("side", Three.DOUBLE_SIDE).get())), true));
                    dmat.put(dist, m);
                }
                Three.Mesh b = add(panel, m);
                b.getScale().set(k2, k2, 1);
                b.getPosition().set(p.x, p.y + SIGN_CLEAR + 0.6 * k2 + sp[1], p.z);
                b.getRotation().setY(p.h + Math.PI + side * 0.26);
                double ph = SIGN_CLEAR + sp[1];
                Three.Mesh ps = add(post, bmat);
                ps.getScale().setY(ph);
                ps.getPosition().set(p.x, p.y + ph / 2, p.z);
                POSTS.add(new Post(p.x, p.z, sp[1] != 0 ? "pitwall" : "dist"));
            }
        }
        return prof;
    }

    private static Three.Instanced inst(Three.Geometry geo, Three.Material m, int n) {
        Three.Instanced im = Three.instanced(g(geo), keep(m), n);
        return im;
    }

    private static double hd(int i) {
        return Math.atan2(T.tx[i], T.tz[i]);
    }

    /** 放在 sd 那一側護牆線外 off 公尺、取樣點 a 到 b 之間：方向跟著護牆，len &gt; 0 時長度剛好接滿。 */
    private static void onWall(Three.Obj3D o, int a, int b, double sd, double off, double len) {
        int i = ((a % N) + N) % N, j = ((b % N) + N) % N;
        double[] W = sd > 0 ? T.wl : T.wr;
        double da = sd * (W[i] + off), db = sd * (W[j] + off);
        double xa = T.px[i] + T.nx[i] * da, za = T.pz[i] + T.nz[i] * da, xb = T.px[j] + T.nx[j] * db, zb = T.pz[j] + T.nz[j] * db;
        o.getPosition().set((xa + xb) / 2, (T.py[i] + bankY(T.bk[i], da) + T.py[j] + bankY(T.bk[j], db)) / 2, (za + zb) / 2);
        o.getRotation().set(0, Math.atan2(xb - xa, zb - za), 0, "XYZ");
        o.getScale().set(1, 1, len > 0 ? Math.max(0.3, (Math.hypot(xb - xa, zb - za) - 0.04) / len) : 1);
    }

    private static void extras(TrackDef def, TrackScene.Theme th) {
        Three.Obj3D o = Three.obj3d();
        Three.Color col = Three.color(0xffffff);
        // 彎道外側的防撞墊：貼著護牆內面，一塊接一塊跟著牆轉（車子碰得到的位置就是墊子表面）；傾斜彎跟著抬高
        {
            List<double[]> L = new ArrayList<>();
            for (int i = 0; i < N; i++) {
                if (T.br[i] != 0 || Math.abs(T.ks[i]) < 1.0 / 150) continue;
                int sg = T.ks[i] > 0 ? 1 : -1;
                double W = sg > 0 ? T.wl[i] : T.wr[i];
                if (W < T.hwa[i] + 3) continue;
                if (sg == T.pitSide && T.pitRel(i * DS) <= T.pitLen) continue;
                L.add(new double[]{i, sg});
            }
            if (!L.isEmpty()) {
                Three.Geometry bx = Three.box(0.7, 1.0, 2.3);
                bx.translate(0, 0.5, 0);
                Three.Instanced im = inst(bx, Three.lambert(Params.of().o("map", Barrier.blockTex()).get()), L.size());
                for (int k = 0; k < L.size(); k++) {
                    int i = (int) L.get(k)[0];
                    onWall(o, i, i + 1, L.get(k)[1], 0.12, 2.3);
                    o.updateMatrix();
                    im.setMatrixAt(k, o.getMatrix());
                    col.setHex(((i >> 1) % 2) != 0 ? 0xd4282c : 0xeeeeee);
                    im.setColorAt(k, col);
                }
                Three.userData(im, "q", 1);
                TrackScene.group.add(im);
            }
        }
        // 直道護牆上的廣告看板（4.0.0-alpha.8：有品牌的橫幅，沿著護牆與坡度連續排列，見 Barrier）
        Barrier.boards(def);
        // 每個車位前的維修員
        {
            int n = T.hasPit && People.has() ? T.pitBoxes.length * 2 : 0;
            Three.Geometry[][] g = n > 0 ? PitCrew.standing() : new Three.Geometry[0][];
            Three.Color dark = GarageRoom.col("#17191c");
            for (int k = 0; k < g.length; k++)
                for (int j = 0; j < 4; j++) {
                    if (j < 2) People.addCol3(g[k][j], n);
                    Three.Material m = j == 0 ? People.material("suit", null, 0, true) : j == 1 ? People.material("skin", null, 0, true) : Three.lambert(Params.of().hex("color", 0xffffff).b("vertexColors", true).get());
                    Three.Instanced ib = PITMEN[k * 4 + j] = inst(g[k][j], m, n);
                    for (int i = 0; i < n; i++) {
                        Team t = Team.ALL[i / 2];
                        ib.setColorAt(i, j == 1 ? dark : GarageRoom.col(j == 3 ? t.acc : t.base));
                        if (j > 1) continue;
                        People.col2(g[k][j], i, j == 1 ? dark : GarageRoom.col(t.base).multiplyScalar(.22).add(GarageRoom.col("#15181c").multiplyScalar(.8)));
                        People.col3(g[k][j], i, GarageRoom.col(t.acc));
                    }
                    ib.setFrustumCulled(false);
                    Three.userData(ib, "q", 2);
                    TrackScene.group.add(ib);
                }
            pitHide = -1;
            pitMen(0);
        }
        // 雲與第二層較朦朧的遠山
        {
            Three.Texture[] ct = cloudTextures();
            for (Three.Texture t : ct)
                CLOUD_MATS.add(keep(Three.spriteMaterial(Params.of().o("map", t).hex("color", 0xffffff).b("transparent", true).n("opacity", 0.8).b("depthWrite", false).b("fog", false).get())));
            for (int k = 0; k < 16; k++) {
                double a = k / 16.0 * Math.PI * 2 + Math.random() * 0.3, r = T.rad + 900 + Math.random() * 1900;
                Three.Obj3D sp = Three.sprite(CLOUD_MATS.get(k % CLOUD_MATS.size()));
                Three.userData(sp, "cloud", 1);
                Mirror.mark(sp); // 後照鏡不畫雲與遠山（3.3）
                sp.getPosition().set(T.cx + Math.cos(a) * r, T.havg + 520 + Math.random() * 520, T.cz + Math.sin(a) * r);
                double w = 650 + Math.random() * 650;
                sp.getScale().set(w, w * 0.36, 1);
                Three.userData(sp, "q", 2);
                if (!Look.on) TrackScene.group.add(sp); // 新的畫法：雲畫在天空裡（Look.dome）
            }
            // 3.5：第二層遠山（六角錐）改由 Landscape 的地平線剪影（一圈貼圖、淡進霧裡）取代
        }
    }

    /** 看台占用的地方（含看台前面到護牆的範圍）。 */
    private static boolean crowdBlocks(double x, double z, double m) {
        return Crowd.blocks(x, z, m);
    }

    private static void scenery(TrackDef def, TrackScene.Theme th) {
        // 3.5：樹木改由 Landscape 產生（三種樹型、近處立體、遠處貼片）
        if (th.bld > 0) {
            List<double[]> bp = new ArrayList<>();
            int t2 = 0;
            while (bp.size() < th.bld && t2 < th.bld * 25) {
                t2++;
                double a = Math.random() * Math.PI * 2, r = Math.sqrt(Math.random()) * (T.rad + 260);
                double x = T.cx + Math.cos(a) * r, z = T.cz + Math.sin(a) * r;
                double d = T.trackDist(x, z, 60);
                if (d > def.wall + 18 && !crowdBlocks(x, z, 16) && !Landmarks.blocks(x, z, 20)) bp.add(new double[]{x, z, Math.min(d - def.wall - 10, 28)});
            }
            if (!bp.isEmpty()) {
                Three.Geometry bx = Three.box(1, 1, 1);
                bx.translate(0, 0.5, 0);
                Three.Material bm = Three.lambert(Params.of().hex("color", 0xffffff).get());
                Look.facade(bm);
                Three.Instanced im = inst(bx, bm, bp.size());
                Three.Obj3D o = Three.obj3d();
                Three.Color col = Three.color(0xffffff);
                int[] pal = {0xe9e1d3, 0xd8cdb8, 0xc9b79c, 0xb7c0c6, 0xf0ece4, 0xd9a98a};
                Three.userData(im, "bld", 1);
                for (int i = 0; i < bp.size(); i++) {
                    double[] q = bp.get(i);
                    double w = Math.max(5, Math.min(q[2] * 0.9, 14 + Math.random() * 16));
                    o.getPosition().set(q[0], meshGroundY(q[0], q[1]) - 1.15, q[1]);
                    o.getScale().set(w, 10 + Math.random() * 38, w * (0.7 + Math.random() * 0.6));
                    o.getRotation().setY(Math.random() * Math.PI);
                    o.updateMatrix();
                    im.setMatrixAt(i, o.getMatrix());
                    col.setHex(pal[(int) (Math.random() * pal.length)]);
                    if (Look.on) col.convertSRGBToLinear();
                    im.setColorAt(i, col);
                }
                addInst(im);
            }
        }
        // 3.5：近一點的丘陵改成圓頂（原本六角錐看起來像帳篷）；更遠的山由 Landscape 的地平線剪影負責
        // 4.0.0-alpha.14：草地與森林主題的山是深綠色、霧少一點（原本遠看像一片雪）
        boolean green = th.bld == 0 && !"desert".equals(def.theme) && !"dune".equals(def.theme);
        Three.Material hillMat = keep(Look.distant(Three.lambert(Params.of().hex("color", Look.on && green ? ("prairie".equals(def.theme) ? 0x6d7246 : 0x4a5f3c) : !Look.on ? th.hill : th.bld == 420 ? 0x56625a : "dune".equals(def.theme) ? 0x9c9468 : 0x9a7a50).get())));
        Three.Geometry dome = g(Three.spherePart(1, 12, 5, 0, Math.PI * 2, 0, Math.PI / 2));
        for (int k = 0; k < 18; k++) {
            double a = k / 18.0 * Math.PI * 2, r = T.rad + 1600 + Math.random() * 700, rw = 420 + Math.random() * 420, hh = 70 + Math.random() * 120;
            Three.Mesh h = add(dome, hillMat);
            h.getScale().set(rw, hh, rw * (0.7 + Math.random() * 0.5));
            h.getRotation().setY(Math.random() * 6);
            h.getPosition().set(T.cx + Math.cos(a) * r, T.havg - hh * 0.3, T.cz + Math.sin(a) * r);
            Mirror.mark(h);
        }
    }

    private static void addInst(Three.Instanced im) {
        im.setFrustumCulled(false); // 3.5：r128 的 InstancedMesh 用原始幾何（在原點）判斷在不在畫面裡，建築會整批消失
        INST.add(im);
        INST_FULL.add(im.getCount());
        TrackScene.group.add(im);
    }

    /** 依畫質顯示裝飾（userData.q）與調整樹木、建築的數量（原 applyGfx 的賽道部分）。 */
    static void applyQuality(int lv, double trees) {
        if (TrackScene.group == null) return;
        TrackScene.group.traverse(o -> {
            double q = Three.userNum(o, "q");
            if (!Double.isNaN(q)) o.setVisible(lv >= q);
        });
        for (int k = 0; k < INST.size(); k++) INST.get(k).setCount((int) Math.max(1, Math.ceil(INST_FULL.get(k) * trees)));
    }

    // ---- 雲的貼圖（原 cloudTexture）：逐個像素算，不用畫布漸層 ----
    // 畫布存的是預乘 alpha 的顏色、漸層逐色版抖動，邊緣很淡的地方上傳到 WebGL 時還原 alpha 會變成彩色雜點。
    // 這裡每個像素（包括全透明的）都是白到淺灰（R = G = B，218..255），只有 alpha 漸淡。
    private static final int CLOUD_W = 256, CLOUD_H = 128;

    private static Three.Texture[] cloudTextures() {
        if (cloudTex == null) {
            cloudTex = new Three.Texture[]{cloudTexture(), cloudTexture(), cloudTexture()};
            for (Three.Texture t : cloudTex) Gfx.keep(t);
        }
        return cloudTex;
    }

    private static Three.Texture cloudTexture() {
        int W = CLOUD_W, H = CLOUD_H, n = 5 + (int) (Math.random() * 4);
        byte[] data = new byte[W * H * 4];
        double[][] B = new double[n][];
        for (int k = 0; k < n; k++) {
            double r = H * (0.16 + Math.random() * 0.2), x = W * 0.2 + Math.random() * W * 0.6, y = H * 0.5 + (Math.random() - 0.35) * H * 0.2;
            B[k] = new double[]{x, y, r};
        }
        for (int y = 0; y < H; y++)
            for (int x = 0; x < W; x++) {
                double keep = 1, top = 1;
                for (double[] b : B) {
                    double bx = b[0], by = b[1], r = b[2];
                    double q = ((x - bx) * (x - bx) + (y - by) * (y - by)) / (r * r);
                    if (q >= 1) continue;
                    double f = (1 - q) * (1 - q);
                    keep *= 1 - 0.9 * f;
                    if (f > 0.2) top = Math.min(top, (y - by) / r);
                }
                double ex = Math.min(x, W - 1 - x) / (W * 0.08), ey = Math.min(y, H - 1 - y) / (H * 0.1), edge = Math.min(1, Math.min(ex, ey));
                double a = (1 - keep) * edge * edge * (3 - 2 * edge);
                int gv = (int) Math.round(255 - 37 * clamp((top + 0.15) / 1.15, 0, 1)), i = ((H - 1 - y) * W + x) * 4;
                data[i] = data[i + 1] = data[i + 2] = (byte) gv;
                data[i + 3] = (byte) Math.round(255 * clamp(a, 0, 1));
            }
        return Three.dataTexture(data, W, H, "cloud");
    }
}
