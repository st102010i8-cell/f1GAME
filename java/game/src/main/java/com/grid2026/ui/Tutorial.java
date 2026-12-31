package com.grid2026.ui;

import com.grid2026.bridge.Dom;
import com.grid2026.bridge.Js;
import com.grid2026.bridge.Json;
import com.grid2026.bridge.Storage;
import com.grid2026.car.CarState;
import com.grid2026.energy.Ers;
import com.grid2026.input.Controls;
import com.grid2026.race.Options;
import com.grid2026.race.RaceSession;
import com.grid2026.render.CameraRig;
import com.grid2026.save.Settings;
import com.grid2026.track.TrackData;
import java.util.ArrayList;
import java.util.List;

/**
 * 新手教學（原 js/tutorial.js）：在練習賽道上一步一步帶。說明卡讓模擬停住，任務卡等玩家做到那件事。
 * 開始時記下原本的賽道與模式（教學用練習賽道、計時賽、從維修區出發），比賽清掉時還原。
 */
public final class Tutorial {
    private Tutorial() {
    }

    /** 一步：標題、是說明（停住）還是任務、要亮起來的元素、內文、任務的檢查。 */
    private abstract static class Step {
        final String t;
        final boolean fin;

        Step(String t, boolean fin) {
            this.t = t;
            this.fin = fin;
        }

        boolean info() {
            return false;
        }

        String[] hi() {
            return new String[0];
        }

        /** 這一步在介紹後照鏡：卡片要讓開。 */
        boolean mirror() {
            return false;
        }

        abstract String body();

        void enter(St st) {
        }

        void exit(St st) {
        }

        /** 任務的進度：傳回 null = 完成，否則是進度文字。 */
        String run(CarState p, double dt, St st) {
            return null;
        }
    }

    /** 一步自己的暫存（原 tut.st）。 */
    private static final class St {
        double l, r, h;
        boolean b;
        int m0 = -1, c0;
        String t0;
    }

    private static final class Info extends Step {
        private final String b;
        private final String[] h;

        Info(String t, String b, boolean fin, String... h) {
            super(t, fin);
            this.b = b;
            this.h = h;
        }

        @Override
        boolean info() {
            return !fin;
        }

        @Override
        String[] hi() {
            return h;
        }

        @Override
        String body() {
            return b;
        }
    }

    private static final class Tut {
        int i = -1;
        St st = new St();
        boolean info, frz = true;
        double okT;
    }

    private static Tut tut;
    /** 教學前的賽道、模式與計時賽出發方式（原 tutSave）。 */
    private static int saveTrack = -1;
    private static String saveMode, saveTtStart;

    private static boolean touch() {
        return com.grid2026.input.Pad.touchHints();
    }

    /** 換了操作裝置：目前這一步的說明與亮框改成那個裝置的（4.0.0-alpha.5）。 */
    public static void refresh() {
        if (tut == null || tut.i < 0 || Dom.byId("tut").isHidden()) return;
        Step s = STEPS.get(tut.i);
        Dom.byId("tutB").setInnerHTML(s.body());
        hi(s.hi());
    }

    private static String tK(String a) {
        return Hud.keyHtml(a);
    }

    private static RaceSession S() {
        return Game.session;
    }

    /** 把玩家的車放到賽道 s0 的中線上、停住。 */
    private static void place(double s0) {
        RaceSession S = S();
        if (S == null) return;
        TrackData T = S.T;
        TrackData.At q = T.at(s0, 0, new TrackData.At());
        S.editPlayer(c -> {
            c.x = q.x;
            c.y = q.y;
            c.z = q.z;
            c.h = q.h;
            c.s = T.wrapS(s0);
            c.d = 0;
            c.idx = q.i;
            c.v = 0;
            c.yaw = 0;
            c.steer = 0;
            c.gear = 1;
            c.pside = 0;
            c.xmode = false;
            c.aero = 0;
        });
    }

    private static double zoneS() {
        TrackData T = S().T;
        return T.zoneA != null && T.zoneA.length > 0 ? T.wrapS(T.zoneA[0] + 8) : -30;
    }

    private static String gearbox() {
        return Settings.a("gearbox");
    }

    /** 煞車段落的提示：防鎖死煞車（4.0.0-alpha.5）。 */
    private static String absNote() {
        String m = Settings.a("abs");
        if ("off".equals(m)) return "一邊重煞一邊轉彎會推頭，要在入彎前先放掉一部分煞車（或到「設定 → 輔助與起跑」打開<b>防鎖死煞車</b>）。";
        return "一邊煞車一邊轉彎時，<b>防鎖死煞車</b>會自動放掉一部分煞車讓車頭轉得進去，煞車條旁會亮起「ABS」" + ("on".equals(m) ? "。" : "（預設只在用鍵盤煞車時作用）。");
    }

    private static final List<Step> STEPS = new ArrayList<>();

    static {
        STEPS.add(new Info("歡迎來到 Grid 2026", "約 3 分鐘：開車、看儀表，再認識 2026 規則的<b>直道模式</b>、<b>電能部署</b>、<b>Overtake</b>。場上只有你一台車。", false));
        STEPS.add(new Info("看懂儀表", "中間大數字是<b>檔位</b>，下面是<b>時速</b>；外圈白弧是<b>轉速</b>，內圈黃弧是<b>電量</b>。", false, "cluster"));
        STEPS.add(new Step("油門", false) {
            @Override
            String[] hi() {
                return touch() ? new String[] {"tThr"} : new String[0];
            }

            @Override
            String body() {
                return (touch() ? "按住右下的<b>油門踏板</b>，手指放得越高踩得越深。" : "按住 " + tK("throttle") + " 踩油門。") + "把時速拉到 <b>150 km/h</b>。";
            }

            @Override
            String run(CarState p, double dt, St st) {
                long v = Math.max(0, Math.round(p.v * 3.6));
                return v >= 150 ? null : "目前 " + v + " / 150 km/h";
            }
        });
        STEPS.add(new Step("煞車", false) {
            @Override
            String[] hi() {
                return touch() ? new String[] {"tBrake"} : new String[0];
            }

            @Override
            String body() {
                return (touch() ? "按住<b>煞車踏板</b>" : "按住 " + tK("brake")) + "，把時速降到 <b>60 km/h 以下</b>。賽車線變<b>紅色</b>就是該重煞的地方。" + absNote();
            }

            @Override
            String run(CarState p, double dt, St st) {
                RaceSession.Input in = S().input;
                if (Math.max(in.brkK, in.brkT) > 0.3) st.b = true;
                long v = Math.max(0, Math.round(p.v * 3.6));
                return st.b && v < 60 ? null : "目前 " + v + " km/h，目標 60 以下";
            }
        });
        STEPS.add(new Step("轉向", false) {
            @Override
            String[] hi() {
                if (!touch()) return new String[0];
                return "buttons".equals(Controls.steerMode()) ? new String[] {"tLeft", "tRight"} : new String[] {"tWheel"};
            }

            @Override
            String body() {
                String h;
                if (touch()) {
                    String m = Controls.steerMode();
                    h = "tilt".equals(m) ? "把手機當<b>方向盤</b>，左右轉動；轉回水平就會回正。左下的方向盤會顯示現在的角度。" : "drag".equals(m) ? "在左下的<b>正方形轉向區</b>按住後左右滑動，放開會自動回正。"
                            : "rotate".equals(m) ? "按住左下的<b>方向盤</b>，繞著中心轉動，放開會自動回正。" : "按住左下的<b>◀</b> 或 <b>▶</b> 鍵就會轉向，手指可以直接滑到另一個鍵。";
                } else h = "用 " + tK("left") + " 左轉、" + tK("right") + " 右轉。";
                return h + "左右各轉一次。記得<b>先煞車、再進彎</b>。";
            }

            @Override
            String run(CarState p, double dt, St st) {
                if (p.steer > 0.5) st.l += dt;
                if (p.steer < -0.5) st.r += dt;
                boolean L = st.l > 0.3, R = st.r > 0.3;
                return L && R ? null : "左轉 " + (L ? "✓" : "—") + "　右轉 " + (R ? "✓" : "—");
            }
        });
        STEPS.add(new Step("換檔", false) {
            @Override
            boolean info() {
                return !"manual".equals(gearbox());
            }

            @Override
            String[] hi() {
                return touch() && "manual".equals(gearbox()) ? new String[] {"tUp", "tDn"} : new String[] {"cluster"};
            }

            @Override
            String body() {
                if ("manual".equals(gearbox()))
                    return "你用的是<b>手動換檔</b>：" + (touch() ? "「▲ 升」升檔、「▼ 降」降檔" : tK("shiftUp") + " 升檔、" + tK("shiftDown") + " 降檔") + "。轉速弧線快滿時升檔。加速並升到 <b>3 檔</b>。";
                return "目前是<b>自動換檔</b>，不用管；想手動可到「設定 → 輔助與起跑」切換。";
            }

            @Override
            String run(CarState p, double dt, St st) {
                return p.gear >= 3 ? null : "目前 " + p.gear + " 檔，目標 3 檔";
            }
        });
        STEPS.add(new Step("直道模式 X-MODE", false) {
            @Override
            String[] hi() {
                return touch() && !Dom.byId("tX").isHidden() ? new String[] {"mX", "tX"} : new String[] {"mX"};
            }

            @Override
            void enter(St st) {
                place(zoneS());
            }

            @Override
            String body() {
                return "2026 年沒有 DRS，改成<b>主動空力</b>：在直道區段放平前後翼提高極速，踩煞車自動收回。已移到直道起點，"
                        + (Settings.aeroAuto() ? "你的設定是自動切換，<b>踩油門加速</b>就會看到「直線模式」亮起。" : "踩油門後按 " + (touch() ? "<b>X</b> 鈕" : tK("aero")) + " 展開。");
            }

            @Override
            String run(CarState p, double dt, St st) {
                if (S().T.zoneAt(p.s) < 0) {
                    place(zoneS());
                    Game.toast("再試一次");
                    st.h = 0;
                }
                if (p.aero > 0.6 && p.v > 8) st.h += dt;
                return st.h > 1.5 ? null : p.aero > 0.6 ? "直線模式已展開，繼續加速" : "直線模式尚未展開";
            }
        });
        STEPS.add(new Step("電能模式 ERS", false) {
            @Override
            String[] hi() {
                return touch() ? new String[] {"mERS", "mDep", "tMode"} : new String[] {"mERS", "mDep"};
            }

            @Override
            void enter(St st) {
                st.m0 = (int) Settings.un("mode");
                st.t0 = Json.stringify(Js.get(Settings.setup(), "trim"));
            }

            @Override
            void exit(St st) {
                if (st.t0 != null) {
                    Settings.setU("mode", st.m0);
                    Js.set(Settings.setup(), "trim", Json.parse(st.t0));
                    Settings.save();
                }
            }

            @Override
            String body() {
                return "電能四種模式：<b>無</b> 0、<b>中</b> 140、<b>快</b> 220、<b>超</b> 280 kW；輸出越低回收越多。" + (touch() ? "點「超／快／中／無」" : "按 " + tK("ersUp") + "／" + tK("ersDown"))
                        + "換一個模式試試。";
            }

            @Override
            String run(CarState p, double dt, St st) {
                boolean ch = (int) Settings.un("mode") != st.m0 || !Json.stringify(Js.get(Settings.setup(), "trim")).equals(st.t0);
                int m = RaceSession.ersMode();
                return ch ? null : "目前：" + Ers.FULL[m] + " · " + Math.round(Ers.deployKW(S().input.otOn, p.otAvail, m)) + " kW";
            }
        });
        STEPS.add(new Step("Overtake 超車模式", false) {
            @Override
            String[] hi() {
                return touch() ? new String[] {"mOT", "tOT"} : new String[] {"mOT"};
            }

            @Override
            void exit(St st) {
                RaceSession S = S();
                if (S == null) return;
                S.editPlayer(c -> {
                    c.otAvail = false;
                    c.otActive = false;
                });
                S.input.otOn = false;
            }

            @Override
            String body() {
                return "OT 平常 315 kW；在<b>偵測點</b>與前車差 <b>1 秒內</b>，下一圈解鎖 <b>350 kW</b>。開著只放電不回充。按 " + (touch() ? "<b>OT</b> 鈕" : tK("overtake")) + " 試試看。";
            }

            @Override
            String run(CarState p, double dt, St st) {
                if (!p.otActive) S().editPlayer(c -> c.otAvail = true);
                else st.h += dt;
                return st.h > 2 ? null : p.otActive ? "Overtake 啟動中，看儀表的電量環" : "OVERTAKE 燈已亮，等你啟動";
            }
        });
        STEPS.add(new Step("切換視角", false) {
            @Override
            String[] hi() {
                return touch() ? new String[] {"tCam"} : new String[0];
            }

            @Override
            void enter(St st) {
                st.c0 = Options.camMode;
            }

            @Override
            String body() {
                return "按 " + (touch() ? "<b>視角</b>鈕" : tK("camera")) + " 切換<b>追尾</b>、<b>駕駛艙</b>、<b>車頂</b>視角。";
            }

            @Override
            String run(CarState p, double dt, St st) {
                return Options.camMode != st.c0 ? null : "目前：" + CameraRig.CAM_NAME[Options.camMode];
            }
        });
        STEPS.add(new Step("後照鏡與向後看", false) {
            @Override
            boolean info() {
                return true;
            }

            @Override
            boolean mirror() {
                return true;
            }

            @Override
            String body() {
                return "畫面上方的寬幅畫面是<b>後照鏡</b>（駕駛艙視角改看車上的左右後照鏡；鏡中左右和真的一樣）。"
                        + (touch() ? "按住<b>↶ 後</b>鈕" : "按住 " + tK("lookBack")) + " <b>向後看</b>，放開回到前方；可在「設定 → 輔助與起跑」改成按一下切換或關掉後照鏡。";
            }

            @Override
            String[] hi() {
                return touch() ? new String[] {"tBack"} : new String[0];
            }
        });
        STEPS.add(new Step("起跑與賽道界線", false) {
            @Override
            boolean info() {
                return true;
            }

            @Override
            String body() {
                return "紅燈<b>全部熄滅</b>才能出發，偷跑罰 3 秒。出界會變滑、撞牆會掉速；卡住時" + (touch() ? "到暫停選單按「回到賽道」" : "按 " + tK("reset") + " 回到賽道") + "。";
            }
        });
        STEPS.add(new Info("維修區與輪胎", "輪胎會磨損、抓地變差。駛入維修道會自動限速 <b>80 km/h</b>，開著自動進站時車隊會幫你換胎。", false));
        STEPS.add(new Info("教學完成", "完成！可以留下自由練習，或回到車庫選車隊和賽道。", true));
    }

    /** 教學進行中。 */
    public static boolean active() {
        return tut != null;
    }

    /** 教學中不記住賽道（原 tutSave）。 */
    public static boolean saving() {
        return saveTrack >= 0;
    }

    /** 教學畫面停住等玩家看完說明（按 Enter 繼續）。 */
    public static boolean frozen() {
        return tut != null && tut.frz;
    }

    private static void hi(String[] ids) {
        List<Dom.El> on = new ArrayList<>();
        Fullscreen.JSObjectList.each(Dom.queryAll(".tutHi"), on::add);
        for (Dom.El e : on) e.getClassList().remove("tutHi");
        for (String id : ids) {
            Dom.El e = Dom.byId(id);
            if (e != null) e.getClassList().add("tutHi");
        }
    }

    private static void exitStep() {
        if (tut == null || tut.i < 0 || tut.i >= STEPS.size() || S() == null || S().player == null) return;
        STEPS.get(tut.i).exit(tut.st);
    }

    private static void go(int i) {
        exitStep();
        tut.i = i;
        tut.st = new St();
        tut.okT = 0;
        Step s = STEPS.get(i);
        tut.info = s.info();
        tut.frz = tut.info || s.fin;
        s.enter(tut.st);
        Dom.byId("tutN").setTextContent("步驟 " + (i + 1) + " / " + STEPS.size());
        Dom.byId("tutBar").getStyle().setProperty("width", Js.fixed((i + 1) * 100.0 / STEPS.size(), 4) + "%");
        Dom.byId("tutT").setTextContent(s.t);
        Dom.byId("tutB").setInnerHTML(s.body());
        Dom.El p = Dom.byId("tutP");
        p.setTextContent("");
        p.setClassName("");
        p.setHidden(tut.frz);
        Dom.El nx = Dom.byId("tutNext");
        nx.setTextContent(s.fin ? "自由練習" : tut.info ? "下一步" : "略過這一步");
        nx.setClassName(tut.frz ? "pri" : "");
        Dom.byId("tutSkip").setTextContent(s.fin ? "回到車庫" : "跳過教學");
        hi(s.hi());
        Dom.byId("tut").setHidden(false);
        placeCard(s);
    }

    /** 手機：這一步要看或要按的東西會被教學卡片蓋住時，卡片往下移（樣式 #tut.low 在 Page）。 */
    private static void placeCard(Step s) {
        Dom.El card = Dom.byId("tut");
        card.getClassList().remove("low");
        if (!Dom.body().getClassList().contains("compact")) return;
        boolean low = s.mirror() && Options.camMode != 1;
        double[] a = new double[4], b = new double[4];
        Dom.rect(card, a);
        for (String id : s.hi()) {
            Dom.El e = Dom.byId(id);
            if (e == null || !Dom.shown(e)) continue;
            Dom.rect(e, b);
            if (a[0] < b[2] && b[0] < a[2] && a[1] < b[3] && b[1] < a[3]) low = true;
        }
        if (low) card.getClassList().add("low");
    }

    /** 手機橫拿與平板直拿：教學卡片會蓋住上方後照鏡的一半，除了介紹後照鏡的那一步，先收起後照鏡。 */
    public static boolean coversMirror() {
        return tut != null && tut.i >= 0 && Dom.body().getClassList().contains("compact") && Dom.width() > 640
                && !Dom.byId("tut").getClassList().contains("low");
    }

    /** 每格（比賽中）：任務卡檢查玩家做到了沒，做到了停 1.1 秒再到下一步。 */
    public static void tick(double dt) {
        if (tut == null || tut.i < 0) return;
        Step s = STEPS.get(tut.i);
        if (tut.frz) return;
        if (tut.okT > 0) {
            tut.okT -= dt;
            if (tut.okT <= 0) go(tut.i + 1);
            return;
        }
        RaceSession S = S();
        if (S == null || S.player == null) return;
        String r = s.run(S.player.st, dt, tut.st);
        Dom.El el = Dom.byId("tutP");
        if (r == null) {
            el.setTextContent("✓ 完成");
            el.setClassName("ok");
            tut.okT = 1.1;
        } else if (!r.equals(el.getTextContent())) el.setTextContent(r);
    }

    /** 「下一步」／「略過這一步」／「自由練習」（Enter 也是）。 */
    public static void next() {
        if (tut == null) return;
        if (STEPS.get(tut.i).fin) free();
        else go(tut.i + 1);
    }

    /** 離開引導、留在賽道上自由練習；原本的選項在比賽清掉時還原。 */
    private static void free() {
        exitStep();
        tut = null;
        Dom.byId("tut").setHidden(true);
        hi(new String[0]);
        RaceSession S = S();
        if (S != null) {
            S.tut = false;
            if (S.player != null) S.editPlayer(c -> c.laps = -1);
        }
        Dom.byId("tower").setHidden(false);
        Game.radio("自由練習。按暫停可以回到車庫", "free", 1);
    }

    /** 清掉比賽時：結束教學、還原原本的賽道與模式。 */
    static void end() {
        exitStep();
        tut = null;
        Dom.byId("tut").setHidden(true);
        hi(new String[0]);
        if (saveTrack >= 0) {
            Options.track = saveTrack;
            Options.mode = saveMode;
            Options.ttStart = saveTtStart;
            saveTrack = -1;
        }
    }

    /** 開始教學：練習賽道、計時賽、從維修區出發；比賽在黑幕後面載入，第一格之前把課程擺好。 */
    static void start() {
        if (Flow.nav) return;
        askClose();
        exitStep();
        if (saveTrack < 0) {
            saveTrack = Options.track;
            saveMode = Options.mode;
            saveTtStart = Options.ttStart;
        }
        Options.track = 0;
        Options.mode = "tt";
        Options.ttStart = "pit";
        tut = new Tut();
        Game.startRace(() -> {
            Dom.byId("tower").setHidden(true);
            Dom.byId("radio").getClassList().remove("on");
            place(-30);
            S().editPlayer(c -> c.laps = -1);
            go(0);
        });
    }

    /** 只問一次：不管回答什麼都記住（之後從選車畫面右上的「新手教學」進來）。 */
    private static void askClose() {
        Storage.set("grid26.tutNoAsk", "1");
        Dom.byId("tutAsk").setHidden(true);
    }

    /** 開機時問要不要先看教學（grid26.tutNoAsk 不是 "1" 時）。 */
    static void bootAsk() {
        if (!Bench.on() && !"1".equals(Storage.get("grid26.tutNoAsk"))) Dom.byId("tutAsk").setHidden(false);
    }

    static void install() {
        Dom.on(Dom.byId("tutNext"), "click", e -> {
            Dom.byId("tutNext").blur();
            next();
        }, false);
        Dom.on(Dom.byId("tutSkip"), "click", e -> {
            Dom.byId("tutSkip").blur();
            Game.toTeams(false);
        }, false);
        Dom.on(Dom.byId("openTut"), "click", e -> start(), false);
        Dom.on(Dom.byId("tutYes"), "click", e -> start(), false);
        Dom.on(Dom.byId("tutNo"), "click", e -> askClose(), false);
    }
}
