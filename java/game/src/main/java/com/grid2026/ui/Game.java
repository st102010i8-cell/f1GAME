package com.grid2026.ui;

import com.grid2026.input.TouchLayout;
import java.util.Map;
import java.util.HashMap;
import com.grid2026.car.Team;
import com.grid2026.render.CarModel;
import com.grid2026.Main;
import com.grid2026.audio.Engine;
import com.grid2026.bridge.Dom;
import com.grid2026.bridge.Js;
import com.grid2026.bridge.Storage;
import com.grid2026.car.Phy;
import com.grid2026.energy.Ers;
import com.grid2026.input.Controls;
import com.grid2026.race.Options;
import com.grid2026.race.Race;
import com.grid2026.race.RaceSession;
import com.grid2026.render.CameraRig;
import com.grid2026.render.Gfx;
import com.grid2026.render.TrackScene;
import com.grid2026.save.Settings;
import com.grid2026.track.TrackBuilder;
import com.grid2026.track.TrackData;
import com.grid2026.track.TrackDefs;

/**
 * 遊戲流程（原 js/screens.js、js/state.js、js/camera.js 的一部分）：選單 → 比賽 → 結算，暫停、重新開始、回到選單；
 * 視角、電能模式、Overtake、回到賽道、靜音等動作；觸控按鈕要不要顯示、手機版的緊湊排版。
 */
public final class Game {
    private Game() {
    }

    /** "menu"、"race"、"results"（原 state）。 */
    public static String state = "menu";
    /** 目前這場比賽（沒有時 null）。 */
    public static RaceSession session;
    /** 已建好場景的賽道。 */
    public static TrackData track;
    private static int builtTrack = -1;

    // ================= 狀態 =================
    public static boolean inRace() {
        return "race".equals(state) && session != null && session.player != null;
    }

    public static boolean onMenu() {
        return "menu".equals(state);
    }

    public static boolean paused() {
        return session != null && session.race.paused;
    }

    /** 起步階段（要踩離合器；原 clutchPhase）：不在暖胎圈、燈還沒熄或還在起步中。 */
    public static boolean clutchPhase() {
        return inRace() && session.clutchOn() && !session.formOn() && (session.race.raceT < 0 || session.player.st.launchPend);
    }

    // ================= 畫面這一側的比賽事件 =================
    static final RaceSession.Ui UI = new RaceSession.Ui() {
        @Override
        public void radio(String msg, String key, double cool) {
            Hud.radio(msg);
        }

        @Override
        public void toast(String msg) {
            Hud.toast(msg);
        }

        @Override
        public void lamps(int n) {
            Hud.lamps(n);
            TrackScene.lamps(n);
        }

        @Override
        public void startLights(boolean on) {
            Dom.byId("startl").setHidden(!on);
        }

        @Override
        public void buzz(int... p) {
            Game.buzz(p);
        }

        @Override
        public void results() {
            showResults();
        }

        @Override
        public void formHud() {
            if (session != null) Hud.formHud(session, true);
        }

        @Override
        public void crowd(String kind) {
            // 看台與群眾在 alpha.4 加入
        }
    };

    public static void toast(String m) {
        Hud.toast(m);
    }

    /** 有冷卻時間的無線電（同一個 key 在 cool 秒內只說一次）。 */
    public static void radio(String msg, String key, double cool) {
        if (session != null) session.radioPublic(msg, key, cool);
    }

    public static void buzz(int... p) {
        if (p.length == 1) Js.vibrate(p[0]);
        else Js.vibrateP(p);
    }

    // ================= 賽道 =================
    /** 建好選定賽道的資料與場景（換了賽道才重建；原 ensureTrack）。 */
    public static void ensureTrack() {
        if (builtTrack == Options.track && track != null) {
            TrackScene.markTeam(Options.team);
            return;
        }
        if (session != null) {
            session.quit();
            session = null;
        }
        track = TrackBuilder.build(TrackDefs.ALL[Options.track]);
        TrackScene.build(track);
        builtTrack = Options.track;
        TrackScene.markTeam(Options.team);
        CameraRig.resetChase();
    }

    static void menuTrackChanged() {
        ensureTrack();
    }

    static void menuTeamChanged() {
        TrackScene.markTeam(Options.team);
    }

    // ================= 流程 =================
    /** 顯示選單。 */
    public static void toMenu() {
        Controls.releasePads();
        if (session != null) {
            session.quit();
            session = null;
        }
        state = "menu";
        Engine.silence();
        hudShow(false);
        Dom.byId("startl").setHidden(true);
        Screens.renderMenu();
        Screens.show("menu2");
        applyTouchVisibility();
        Hud.formHudClear();
    }

    /** 選單的「開始比賽」。 */
    public static void startFromMenu() {
        Storage.set("grid26.team", String.valueOf(Options.team));
        Storage.set("grid26.track", TrackDefs.ALL[Options.track].id);
        startRace();
    }

    /**
     * 開始一場比賽（開始、再跑一次、重新開始；原 flowRace）：全部在載入畫面後面準備好——
     * 清理場景、建立賽道、10 台車一台一格、排位與起跑、編譯材質、先畫一次——黑幕淡出之前物理不跑。
     */
    public static void startRace() {
        if (Loader.busy()) return;
        Engine.silence();
        Controls.releasePads();
        Map<Integer, CarModel> pool = new HashMap<>();
        Loader.Steps st = new Loader.Steps()
                .add("清理場景", () -> {
                    if (session != null) session.quit();
                    session = null;
                    hudShow(false);
                })
                .add("建立賽道", Game::ensureTrack);
        int n = 0;
        for (Team t : Team.ALL) n += t.nums.length;
        int k = 0;
        for (int ti = 0; ti < Team.ALL.length; ti++)
            for (int j = 0; j < Team.ALL[ti].nums.length; j++) {
                final Team t = Team.ALL[ti];
                final int key = ti * 2 + j, num = t.nums[j];
                st.add("賽車 " + (++k) + " / " + n, () -> {
                    pool.put(key, CarModel.make(t, num));
                });
            }
        st.add("排位與起跑", () -> startRaceNow(pool))
                .add("編譯材質", () -> {
                    Main.raceWarmFrame();
                    Gfx.renderer.compile(Gfx.scene, Gfx.camera);
                })
                .add("第一個畫面", Main::raceWarmFrame);
        Loader.load("載入賽道…", st, true, () -> {
            Main.resetPhysics();
            Main.resetClock();
        });
    }

    /** 新的一場比賽（原 startRaceNow）；pool 是先做好的車（沒有的話當場做）。 */
    private static void startRaceNow(Map<Integer, CarModel> pool) {
        ensureTrack();
        if (session != null) session.quit();
        session = new RaceSession(track, UI);
        session.start(pool, Gfx.scene);
        for (CarModel m : pool.values()) m.dispose();
        pool.clear();
        state = "race";
        CameraRig.resetChase();
        Hud.reset(track);
        Screens.show(null);
        hudShow(true);
        Dom.byId("startl").setHidden(Options.tt() || session.formOn());
        Hud.lamps(0);
        TrackScene.lamps(0);
        applyTouchVisibility();
        Hud.formHud(session, true);
        Main.resetPhysics();
        Engine.wake();
    }

    public static void restart() {
        startRace();
    }

    private static final String[] HUDS = {"tower", "lap", "cluster", "mini"};

    private static void hudShow(boolean on) {
        for (String h : HUDS) Dom.byId(h).setHidden(!on);
        Dom.byId("tyreHud").setHidden(!on);
    }

    /** 進入結算（原 showResults）。 */
    static void showResults() {
        session.input.clear();
        hudShow(false);
        state = "results";
        applyTouchVisibility();
        Screens.showResults(session);
    }

    /** 暫停／繼續（原 racePause + screen）。 */
    public static void pause(boolean on) {
        if (session == null || !"race".equals(state)) return;
        Controls.releasePads();
        session.pause(on);
        Screens.show(on ? "pause" : null);
        if (!on) Main.resetClock();
    }

    // ================= 動作 =================
    /** 切換視角（原 cycleCam）。 */
    public static void cycleCam() {
        Options.camMode = (Options.camMode + 1) % 3;
        Storage.set("grid26.cam", String.valueOf(Options.camMode));
        toast(CameraRig.CAM_NAME[Options.camMode]);
        TouchLayout.schedule(); // 駕駛艙視角要避開頭盔護環（原 camLayoutDue）
    }

    /** 每格：body 的視角 class（原 applyCamClass）。 */
    static String camClass = "";

    public static void applyCamClass() {
        Dom.El b = Dom.body();
        b.getClassList().toggle("cpbar", "bar".equals(Settings.a("cpGauge")));
        String k = String.valueOf(Options.camMode);
        if (k.equals(camClass)) return;
        camClass = k;
        Dom.data(b, "cam", k);
        for (int i = 0; i < 3; i++) b.getClassList().toggle("cam" + i, i == Options.camMode);
    }

    /** 電能模式（原 setMode）。 */
    public static void setMode(int m) {
        m = Math.max(0, Math.min(3, m));
        if (m == RaceSession.ersMode()) return;
        Settings.setU("mode", m);
        Settings.save();
        buzz(15);
        boolean ot = session != null && session.input.otOn;
        toast(Ers.FULL[m] + " · " + (long) Ers.KW[m] + " kW" + (ot ? "（OT 開啟中）" : ""));
    }

    public static void cycleMode(int d) {
        setMode(RaceSession.ersMode() + d);
    }

    /** Overtake 開關（原 toggleOT）。 */
    public static void toggleOT() {
        if (!inRace()) return;
        RaceSession.Input in = session.input;
        if (session.formOn()) {
            toast("暖胎圈不可使用 OT");
            buzz(20);
            return;
        }
        if (!in.otOn && session.player.st.soc <= Phy.BATT * 0.01) {
            toast("電池沒電，OT 開不了");
            buzz(20);
            return;
        }
        in.otOn = !in.otOn;
        if (in.otOn) buzz(40, 30, 90);
        else buzz(15);
        int m = RaceSession.ersMode();
        toast(in.otOn ? Ers.otText(session.player.st.otAvail) : "OT 關閉 · 回到「" + Ers.NAME[m] + "」" + (long) Ers.KW[m] + " kW");
    }

    /** 卡住了：回到賽道中央、停住（原 resetPlayer）。 */
    public static void resetPlayer() {
        session.reset();
    }

    public static void toggleMute() {
        Engine.setMuted(!Engine.muted);
        toast(Engine.muted ? "引擎聲 關" : "引擎聲 開");
    }

    /** 暖胎圈：把車交給玩家（點畫面、駕駛鍵或「接手」；原 formTakeover）。 */
    public static void formTakeover() {
        if (!inRace() || !session.formOn()) return;
        com.grid2026.car.CarState p = session.player.st;
        if (p.fa == 0 || p.fParked || p.gOn) return;
        session.takeover();
    }

    // ================= 觸控與排版 =================
    /** 手機橫放等小畫面（原 isCompact）。 */
    static boolean isCompact() {
        return Dom.height() < 600 || Dom.width() < 932;
    }

    /** 觸控按鈕顯示與否（原 applyTouchVisibility 的顯示部分；配置編輯器在 alpha.3）。 */
    public static void applyTouchVisibility() {
        boolean c = isCompact();
        Dom.El b = Dom.body();
        if (b.getClassList().contains("compact") != c) b.getClassList().toggle("compact", c);
        String t = Settings.a("touch");
        boolean want = "on".equals(t) || ("auto".equals(t) && Dom.coarse());
        boolean on = want && inRace();
        Dom.byId("touch").setHidden(!on);
        b.getClassList().toggle("touching", on);
        boolean man = "manual".equals(Settings.a("gearbox"));
        Dom.byId("tUp").setHidden(!man);
        Dom.byId("tDn").setHidden(!man);
        // 自訂位置（grid26.settings 的 touchLayout／touchLayoutM）
        if (on) TouchLayout.apply();
        else TouchLayout.applyHud();
        if (on) TouchLayout.schedule();
    }

    public static boolean touchOn() {
        return !Dom.byId("touch").isHidden();
    }

    /** 啟動時一次：事件。 */
    public static void install() {
        TouchLayout.state = new TouchLayout.State() {
            @Override
            public boolean inRace() {
                return Game.inRace();
            }

            @Override
            public int camMode() {
                return Options.camMode;
            }
        };
        TouchLayout.toast = Hud::toast;
        Screens.installMenu();
        Dom.onCapture(Dom.window(), "resize", e -> applyTouchVisibility(), false);
        // 暖胎圈電腦帶跑時：點畫面或駕駛控制項、按駕駛鍵就接手
        Dom.onCapture(Dom.window(), "pointerdown", e -> {
            if (!inRace() || paused() || !session.formOn() || session.player.st.fa == 0) return;
            if (Dom.closest(e.getTarget(), "#gl,#tWheel,#tLeft,#tRight,#tBrake,#tThr") != null) formTakeover();
        }, true);
        Dom.onCapture(Dom.window(), "keydown", e -> {
            if (e.isRepeat() || !inRace() || paused() || !session.formOn() || session.player.st.fa == 0) return;
            if (Dom.closest(e.getTarget(), "input,textarea,select") != null) return;
            String act = Settings.KEYMAP.get(e.getCode());
            if ("throttle".equals(act) || "brake".equals(act) || "left".equals(act) || "right".equals(act)) formTakeover();
        }, true);
        // 瀏覽器只允許在使用者操作中啟動聲音
        Dom.onCapture(Dom.window(), "pointerdown keydown touchend", e -> Engine.wake(), true);
        Dom.onCapture(Dom.document(), "visibilitychange", e -> Engine.pageHidden(Dom.pageHidden()), false);
    }

    /** 比賽階段名稱（測試與除錯用）。 */
    public static String phaseName() {
        if (session == null) return "none";
        int p = session.race.phase;
        return p == Race.PH_GRID ? "grid" : p == Race.PH_FORMATION ? "formation" : p == Race.PH_GRID_RETURN ? "gridReturn" : p == Race.PH_LIGHTS ? "lights"
                : p == Race.PH_RACE ? "race" : p == Race.PH_FINISH ? "finish" : p == Race.PH_RESULTS ? "results" : "menu";
    }
}
