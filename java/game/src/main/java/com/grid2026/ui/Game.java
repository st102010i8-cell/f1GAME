package com.grid2026.ui;

import com.grid2026.track.TrackDef;
import com.grid2026.render.Night;
import com.grid2026.input.TouchEdit;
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
import com.grid2026.race.CarNumber;
import com.grid2026.race.Options;
import com.grid2026.race.Quali;
import com.grid2026.race.Race;
import com.grid2026.race.RaceSession;
import com.grid2026.render.CameraRig;
import com.grid2026.render.Gfx;
import com.grid2026.render.GhostCar;
import com.grid2026.render.TrackScene;
import com.grid2026.save.Career;
import com.grid2026.save.Settings;
import com.grid2026.track.TrackBuilder;
import com.grid2026.track.TrackData;
import com.grid2026.track.TrackDefs;
import org.teavm.jso.JSObject;

/**
 * 遊戲流程（原 js/screens.js、js/state.js、js/flow.js、js/camera.js 的一部分）：選車隊 → 選賽道 → 比賽 → 結算，
 * 換畫面的過場（選單淡出滑出、交叉淡化、黑幕載入），暫停、重新開始；
 * 視角、電能模式、Overtake、回到賽道、靜音等動作；觸控按鈕要不要顯示、手機版的緊湊排版。
 */
public final class Game {
    private Game() {
    }

    /** "menu"（選車隊）、"tracks"（選賽道）、"race"、"results"（原 state）。 */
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

    /**
     * 會唸出來的無線電（RaceSession 給的 key）：玩家只要聽到何時進站、安全車、輪胎消耗，其他都只顯示文字。
     * box 輪胎壽命、due 還要進站幾次、wet 與 skyTy… 輪胎不適合路面、sc… 安全車。
     */
    static boolean spoken(String key) {
        return key != null && ("box".equals(key) || "due".equals(key) || "wet".equals(key) || key.startsWith("skyTy") || key.startsWith("sc"));
    }

    // ================= 畫面這一側的比賽事件 =================
    static final RaceSession.Ui UI = new RaceSession.Ui() {
        @Override
        public void radio(String msg, String key, double cool) {
            Hud.radio(msg, spoken(key), "pos".equals(key));
        }

        @Override
        public void toast(String msg) {
            Hud.toast(msg);
        }

        @Override
        public void verdict(String msg) {
            Hud.radioNow(msg, true);
        }

        @Override
        public void foul(String msg) {
            Hud.radioNow(msg, false);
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
        public void bump() {
            com.grid2026.input.Pad.bump();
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
            com.grid2026.render.Crowd.event(kind);
        }
    };

    public static void toast(String m) {
        Hud.toast(m);
    }

    /** 維修道限速器（設定選手動時）：開、關。 */
    public static void toggleLimiter() {
        if (session == null || !inRace() || paused() || Tutorial.frozen()) return;
        if (!session.core.pitMan) {
            toast(Js.isFalse(Settings.assist(), "autoPit") ? "維修道會自動限速 · 到設定改成手動限速器" : "自動進站會幫你限速 · 到設定改成手動限速器");
            return;
        }
        session.core.limOn = !session.core.limOn;
        toast(!session.core.limOn ? "限速器關" : session.player.st.v * 3.6 > session.race.rules.lv().pitMan ? "限速器開 · 超速中，還要踩煞車" : "限速器開（80 km/h）");
        buzz(12);
    }

    /** 變天的比賽：換下次進站要裝的輪胎（按鍵、手把、名次塔下面的按鈕）。 */
    public static void cyclePitTyre() {
        if (session == null || !inRace() || paused() || Tutorial.frozen()) return;
        if (session.sky == null) {
            toast("下次進站的輪胎到暫停選單選");
            return;
        }
        session.cyclePit();
        toast("下次進站：" + Hud.pitText(session));
        buzz(12);
    }

    /** 停留 sec 秒的提示（比較長的句子）。 */
    public static void toast(String m, double sec) {
        Hud.toast(m, sec);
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
    /** 建好選定賽道的資料與場景（換了賽道才重建；原 ensureTrack）：選賽道畫面建到一半的先建完。 */
    public static void ensureTrack() {
        TrackPreview.settle(true);
        if (builtTrack == Options.track && TrackScene.group != null) {
            loadCore(Options.track);
            Night.apply();
            TrackScene.markTeam(Options.team);
            return;
        }
        sceneBuild(Options.track);
    }

    /** 只載入賽道資料（沒有場景；原 loadCoreTrack）：已經是這條就不動。 */
    static void loadCore(int idx) {
        TrackDef def = TrackDefs.ALL[idx];
        if (track != null && track.def == def) return;
        if (session != null) {
            session.quit();
            session = null;
        }
        track = TrackBuilder.build(def);
    }

    /** 建出第 idx 條賽道的場景（原 buildTrackScene + applyGfx + markTeam）。 */
    static void sceneBuild(int idx) {
        loadCore(idx);
        TrackScene.build(track);
        builtTrack = idx;
        TrackScene.markTeam(Options.team);
        CameraRig.resetChase();
        Menus.tpStatFix(track);
    }

    /** 丟掉目前的賽道場景（原 trackBuildAbort）：一次只保留一個。 */
    static void sceneAbort() {
        if (TrackScene.group != null) TrackScene.dispose();
        builtTrack = -1;
    }

    /** 已建好場景的賽道編號（-1 = 沒有）。 */
    public static int builtTrack() {
        return builtTrack;
    }

    // ================= 流程（原 js/flow.js 的換畫面） =================
    /** 換了隊伍：車庫的車與賽道上的隊伍標記（原 markTeam）。 */
    public static void markTeam() {
        if (track != null) TrackScene.markTeam(Options.team);
    }

    /** 畫質改了（原 applyGfx）：渲染器、陰影、特效、看台；在選車畫面時車庫在黑幕後重建。 */
    public static void applyGfx() {
        Gfx.applyQuality(Settings.a("gfx"));
        crowdGfx();
        Night.lights();
        if ("menu".equals(state)) flowGarageRebuild();
    }

    /** 看台顯示與否、畫質（原 crowdGfx）。 */
    public static void crowdGfx() {
        com.grid2026.render.Crowd.gfx();
    }

    // ---- 選單的通道（原 flChan 那幾行） ----
    static Flow.Chan cMenu, cL, cR, cB, cNav, cTracks, cResults, cPause, cSkip;

    static void flowInit() {
        cMenu = Flow.chan("menu", false, Dom.byId("menu"));
        TrackPreview.init();
        Garage.install();
        Tutorial.install();
        cL = Flow.chan("mL", true);
        cR = Flow.chan("mR", true);
        cB = Flow.chan("mB", true);
        cNav = Flow.chan("nav", true, Dom.byId("mNav"));
        cTracks = Flow.chan("tracks", false, Dom.byId("trackScreen"));
        cResults = Flow.chan("results", false, Dom.byId("results"));
        cPause = Flow.chan("pause", false, Dom.byId("pause"));
        cSkip = Flow.chan("skip", false, Dom.byId("garSkip"));
        Flow.set(cSkip, 0);
        Snap.init();
    }

    private static java.util.List<Dom.El> els(String... sel) {
        java.util.List<Dom.El> l = new java.util.ArrayList<>();
        for (String s : sel) {
            Dom.El e = Dom.query(s);
            if (e != null) l.add(e);
        }
        return l;
    }

    /** 選單哪些部分從哪邊滑進來：寬畫面 = 左右兩欄；手機選車步驟 = 左上、右上、下排（原 flMenuParts）。 */
    private static void menuParts() {
        Dom.El b = Dom.body();
        boolean compact = b.getClassList().contains("compact"), step1 = compact && b.getClassList().contains("mflow") && MobileFlow.mstep == 1;
        Flow.setEls(cL, step1 ? els("#menu .topbar", "#mTeam") : els("#menu .menuMain"));
        Flow.setEls(cR, step1 ? els("#carCtl") : compact ? els() : els("#menu .side"));
        Flow.setEls(cB, step1 ? els("#menu .teams") : els());
    }

    /** 選單淡出、各部分往外滑（原 flMenuOut）。 */
    static void menuOut(double d, double delay) {
        boolean m = Flow.motion();
        menuParts();
        Flow.anim(cMenu, 0, 0, 0, d, delay, null);
        if (m) {
            Flow.anim(cL, 1, -22, 0, d, delay, null);
            Flow.anim(cR, 1, 22, 0, d, delay, null);
            Flow.anim(cB, 1, 0, 18, d, delay, null);
        }
    }

    static void menuHide() {
        boolean m = Flow.motion();
        menuParts();
        Flow.set(cMenu, 0);
        Flow.set(cL, 1, m ? -28 : 0, 0);
        Flow.set(cR, 1, m ? 28 : 0, 0);
        Flow.set(cB, 1, 0, m ? 22 : 0);
    }

    static void menuIn(double d, double delay) {
        menuParts();
        if (!Flow.motion()) {
            Flow.set(cL, 1);
            Flow.set(cR, 1);
            Flow.set(cB, 1);
        }
        Flow.anim(cMenu, 1, 0, 0, d, delay, Garage::frostReset);
        Flow.anim(cL, 1, 0, 0, d, delay, null);
        Flow.anim(cR, 1, 0, 0, d, delay, null);
        Flow.anim(cB, 1, 0, 0, d, delay, null);
    }

    static void menuReset() {
        for (Flow.Chan c : new Flow.Chan[] {cMenu, cL, cR, cB}) Flow.set(c, 1);
    }

    /** 只留這些畫面（原 flShowOnly）。 */
    static void showOnly(String... keep) {
        for (String s : Screens.SCREENS) {
            boolean k = false;
            for (String x : keep) if (x.equals(s)) k = true;
            Dom.El e = Dom.byId(s);
            if (!k && !e.isHidden()) e.setHidden(true);
            if (k && e.isHidden()) e.setHidden(false);
        }
    }

    /** 車庫開場的畫面元素：0 選單在畫面外、1 跳過提示出現、2 提示淡出 + 選單進來、3 全部立刻進來（原 flowIntroUI）。 */
    public static void introUI(int stage, double late) {
        Dom.El b = Dom.body();
        double k = -Math.max(0, Math.min(0.1, late));
        if (stage == 0) {
            menuHide();
            Flow.set(cNav, 0, 0, Flow.motion() ? 18 : 0);
            Flow.set(cSkip, 0);
            b.getClassList().add("garIntro");
        } else if (stage == 1) Flow.anim(cSkip, 1, 0, 0, 0.25, k, null);
        else {
            Flow.anim(cSkip, 0, 0, 0, stage == 2 ? 0.25 : 0.2, k, null);
            b.getClassList().remove("garIntro");
            double d = stage == 2 ? 0.4 : 0.2;
            menuIn(d, k);
            Flow.anim(cNav, 1, 0, 0, d, k, null);
        }
    }

    /** 清掉比賽（原 clearRace）。 */
    static void clearRace() {
        Replay.leave();
        Podium.leave();
        Tutorial.end();
        if (session != null) {
            session.quit();
            session = null;
        }
        Quali.clear();
        GhostCar.dispose();
        com.grid2026.render.SafetyCarView.dispose();
        Hud.radioClear(); // 還沒播完的無線電不要留到選單上
        Hud.formHudClear();
        hudShow(false);
        Dom.byId("startl").setHidden(true);
        applyTouchVisibility();
    }

    /** 選車畫面 → 選賽道畫面（原 flowToTracks）。 */
    public static void toTracks() {
        if (Flow.nav) return;
        CareerView.exit();
        DailyView.exit();
        Engine.silence();
        boolean m = Flow.motion(), fromMenu = "menu".equals(state) && Garage.ready();
        Menus.renderTrackDetail();
        Flow.set(cTracks, 0);
        if (cSkip.o > 0 || cSkip.on) Flow.anim(cSkip, 0, 0, 0, 0.15, 0, null); // 開場的「點一下跳過」不跟到選賽道畫面
        if (!fromMenu) { // 從結算畫面（或還沒有車庫）：比賽畫面交叉淡化成賽道空拍
            Flow.nav = true;
            if (!Dom.byId("results").isHidden()) Flow.anim(cResults, 0, 0, 0, m ? 0.25 : 0.2, 0, null);
            if (!Dom.byId("pause").isHidden()) Flow.anim(cPause, 0, 0, 0, m ? 0.25 : 0.2, 0, null);
            Snap.crossfade(() -> {
                try {
                    clearRace();
                    Garage.leave();
                    state = "tracks";
                    MobileFlow.mstep = 2;
                    ensureTrack();
                    TrackPreview.prepare();
                    TrackPreview.enter();
                } catch (Throwable e) { // 3.5.2：不會卡在換畫面中（按鈕都沒反應）
                    Loader.crash("選賽道畫面", e, () -> backToMenu(null));
                    return;
                }
                Dom.byId("trackScreen").setHidden(false);
                applyTouchVisibility();
                Flow.anim(cTracks, 1, 0, 0, m ? 0.35 : 0.2, 0, () -> {
                    showOnly("trackScreen");
                    Flow.set(cResults, 1);
                    Flow.set(cPause, 1);
                    Flow.nav = false;
                });
            }, m ? 0.35 : 0.2);
            return;
        }
        Flow.nav = true;
        MobileFlow.stepAttr("1 2");
        Dom.byId("trackScreen").setHidden(false);
        TrackPreview.prepare();
        Runnable end = () -> {
            showOnly("trackScreen");
            menuReset();
            MobileFlow.stepAttr(null);
            Flow.nav = false;
        };
        Runnable enter = () -> {
            state = "tracks";
            MobileFlow.mstep = 2;
            MobileFlow.dirty();
            TrackPreview.enter();
        };
        if (!m) {
            menuOut(0.2, 0);
            Flow.anim(cTracks, 1, 0, 0, 0.2, 0, null);
            Snap.crossfade(enter, 0.2);
            Flow.seq(Flow.at(0.2, end));
            return;
        }
        menuOut(0.25, 0);
        // 鏡頭往後退、環繞慢慢停下，交給交叉淡化時畫面是靜止的
        Garage.easeOut(0.3);
        Flow.anim(cTracks, 1, 0, 0, 0.48, 0.12, null);
        Flow.seq(Flow.at(0.3, () -> Snap.crossfade(enter, 0.3)), Flow.at(0.6, end));
    }

    /** 回選車畫面（原 flowToTeams）：從選賽道畫面車庫還在（交叉淡化）；其他情況在黑幕後建車庫。開場不再重播。 */
    public static void toTeams(boolean fromTracks) {
        if (Flow.nav) return;
        CareerView.exit();
        DailyView.exit();
        QuickStart.render();
        Engine.silence();
        boolean m = Flow.motion();
        boolean ready = "tracks".equals(state) && Garage.current() && fromTracks;
        if (ready) {
            Flow.nav = true;
            MobileFlow.stepAttr("1 2");
            Flow.anim(cTracks, 0, 0, 0, m ? 0.35 : 0.2, 0, null);
            Snap.crossfade(() -> {
                TrackPreview.leave(false);
                state = "menu";
                MobileFlow.mstep = 1;
                MobileFlow.dirty();
                menuHide();
                Dom.byId("menu").setHidden(false);
                Garage.enter(false, m ? 0.35 : 0);
                menuIn(m ? 0.35 : 0.2, m ? 0.1 : 0);
            }, m ? 0.35 : 0.2);
            Flow.seq(Flow.at(m ? 0.5 : 0.22, () -> {
                showOnly("menu");
                Flow.set(cTracks, 1);
                MobileFlow.stepAttr(null);
                Flow.nav = false;
            }));
            return;
        }
        Loader.load("載入車庫…", new Loader.Steps()
                .hid("離開目前畫面", () -> {
                    TrackPreview.leave(false);
                    clearRace();
                    state = "menu";
                    MobileFlow.mstep = 1;
                    MobileFlow.dirty();
                    showOnly("menu");
                    menuReset();
                    Flow.set(cTracks, 1);
                    Flow.set(cResults, 1);
                    Flow.set(cPause, 1);
                    applyTouchVisibility();
                })
                .add("車庫", (Loader.Step) Garage::build)
                .hid("車庫的車", (Loader.Step) Garage::buildStep)
                .opt("賽道預覽", Game::ensureTrack)
                .hid("進入車庫", () -> {
                    Garage.enter(false, 0);
                    CareerView.reopen(); // 從生涯的比賽回來：回到生涯總部，看得到積分與下一站
                }), false, null);
    }

    /** 3.5.2：進比賽（或換畫面）失敗後「回主選單」：丟掉做到一半的車與比賽，在黑幕後重建車庫。 */
    private static void backToMenu(Map<Integer, CarModel> pool) {
        if (pool != null) {
            for (CarModel m : pool.values()) m.dispose();
            pool.clear();
        }
        try {
            clearRace();
        } catch (Throwable e) {
            Js.warn("[fail] " + e);
            session = null;
        }
        Dom.byId("trackScreen").setHidden(true);
        toTeams(false);
    }

    /**
     * 手機的第 0 ⇄ 1 步（車手名稱 ⇄ 車隊）：選單淡出、換步驟、再淡入；第一次打開車隊那一步時改由車庫開場帶進選單（原 flowStep）。
     */
    static void flowStep(int to) {
        if (Flow.nav || MobileFlow.mstep == to) return;
        Flow.nav = true;
        double d = Flow.motion() ? 0.2 : 0.1;
        menuOut(d, 0);
        Flow.anim(cNav, 0, 0, 0, d, 0, null);
        Flow.seq(Flow.at(d, () -> {
            MobileFlow.mstep = to;
            if (to == 0) Engine.silence();
            MobileFlow.dirty();
            MobileFlow.tick();
            Garage.frostReset();
            boolean intro = to == 1 && Garage.introWaiting() && Flow.motion();
            if (intro) {
                Flow.nav = false;
                return;
            }
            menuHide();
            if (!Flow.motion()) Flow.set(cMenu, 0);
            menuIn(d, 0);
            Flow.anim(cNav, 1, 0, 0, d, 0, null);
            Flow.seq(Flow.at(d, () -> Flow.nav = false));
        }));
    }

    /** 在選車畫面改了畫質：黑幕後重建車庫（原 flowGarageRebuild）。 */
    static void flowGarageRebuild() {
        if (Flow.nav || !Garage.ready()) return;
        Loader.load("套用畫質…", new Loader.Steps()
                .add("車庫", (Loader.Step) Garage::rebuild)
                .hid("車庫的車", (Loader.Step) Garage::buildStep)
                .hid("進入車庫", () -> Garage.enter(false, 0)), false, null);
    }

    // ================= 開機 =================
    /** 開機時、第一格之前：畫面上的初始狀態（原 main.js 的 BOOT 區塊）。 */
    public static void bootUi() {
        Menus.renderTyrePick();
        Menus.renderStats();
        Menus.renderSetupSummary();
        Controls.drawDz();
        Controls.applySteerMode();
        String ver = "(v " + Page.VERSION + ")";
        JSObject vs = Dom.queryAll(".ver");
        for (int i = 0; i < Js.len(vs); i++) ((Dom.El) Js.at(vs, i)).setTextContent(ver);
        Tutorial.bootAsk();
        showOnly("menu");
        state = "menu";
    }

    public static boolean bootGarage() {
        return Garage.build();
    }

    public static boolean bootGarageStep() {
        return Garage.buildStep();
    }

    /** 開機最後一步：車庫開場（原 garageEnter({intro:true})）。 */
    public static void bootMenu() {
        state = "menu";
        showOnly("menu");
        applyTouchVisibility();
        MobileFlow.tick(); // 先標好手機分步：第一次玩（從車手名稱那一步開始）時開場才知道要等，不會把選單藏起來又停住
        Garage.enter(true, 0);
        Bench.boot();
    }

    // ================= 每格的畫面雜項 =================
    /** 每格（原 frameBody 開頭）：輪胎面板與版本標籤顯示與否、手機分步、引導。 */
    public static void frameUi(double now, double frameMs) {
        {
            boolean th = !"race".equals(state) && !com.grid2026.input.TouchEdit.on;
            Dom.El te = Dom.byId("tyreHud");
            if (te.isHidden() != th) te.setHidden(th);
        }
        {
            boolean h = "race".equals(state) || "results".equals(state) || "podium".equals(state) || "replay".equals(state) || !Dom.byId("menu").isHidden() || SettingsView.isOpen() || Dom.body().getClassList().contains("compact");
            Dom.El e = Dom.byId("verTag");
            if (e.isHidden() != h) e.setHidden(h);
        }
        if (!"race".equals(state)) Hud.launchOff();
        MobileFlow.tick();
        Guide.tick(frameMs / 1000);
        AwardView.tick(frameMs / 1000);
        DailyView.tick(frameMs / 1000);
        Update.tick(now, "menu".equals(state) || "tracks".equals(state));
        com.grid2026.bridge.WakeLock.tick(now, inRace() && !paused() || Podium.busy() || Replay.on());
    }

    public static void startRace() {
        startRace(null);
    }

    /**
     * 開始一場比賽（上場、再跑一次、重新開始、暫停換賽道、教學；原 flowRace）：全部在黑幕後面準備好——
     * 清理場景、建立賽道、12 台車（3.4 起六個車隊；比賽設定可改成 10 台）一台一格、排位與起跑、編譯材質、先畫一次——黑幕淡出之前物理不跑。
     * 從選賽道畫面出發時：選單淡出、空拍鏡頭轉向起跑線往下飛，黑幕蓋住後半段。after 在比賽擺好、第一格之前執行。
     */
    public static void startRace(Runnable after) {
        startRace(after, false);
    }

    /** keepGrid = 接著目前的排位賽（再跑一圈、進入正賽、正賽重新開始）；否則起跑位置選「排位賽」時先跑新的排位賽。 */
    static void startRace(Runnable after, boolean keepGrid) {
        if (Flow.nav) return;
        Quali.begin(Options.start == Race.START_Q && !Options.tt() && !Tutorial.active() && !Bench.on() && Js.query("podium") == null, keepGrid);
        Engine.silence();
        Controls.releasePads();
        Menus.fitOnce();
        boolean m = Flow.motion();
        double delay = 0, dur = m ? 0.22 : 0.2;
        if ("tracks".equals(state) && TrackPreview.on) {
            Flow.anim(cTracks, 0, 0, 0, m ? 0.3 : 0.2, 0, null);
            if (m && TrackPreview.descend(0.8)) {
                delay = 0.42;
                dur = 0.38;
            }
        }
        Map<Integer, CarModel> pool = new HashMap<>();
        Loader.Steps st = new Loader.Steps()
                .add("清理場景", () -> {
                    TrackPreview.leave(true);
                    Garage.leave();
                    Replay.leave();
                    Podium.leave(); // 4.0.0-alpha.5：結算背景的頒獎台這時才釋放
                    if (session != null) session.quit();
                    session = null;
                    com.grid2026.input.Pad.resumed();
                    GhostCar.dispose();
                    com.grid2026.render.SafetyCarView.dispose();
                    hudShow(false);
                })
                .add("建立賽道", Game::ensureTrack);
        int n = 0;
        for (Team t : Team.ALL) n += t.nums.length;
        int k = 0;
        for (int ti = 0; ti < Team.ALL.length; ti++)
            for (int j = 0; j < Team.ALL[ti].nums.length; j++) {
                final Team t = Team.ALL[ti];
                final int key = ti * 2 + j, num = CarNumber.of(ti, j);
                final boolean own = ti == Options.team;
                st.add("賽車 " + (++k) + " / " + n, () -> {
                    pool.put(key, CarModel.make(t, num, own));
                });
            }
        st.add("排位與起跑", () -> {
                    startRaceNow(pool);
                    showOnly();
                    Flow.set(cTracks, 1);
                    Flow.set(cResults, 1);
                    Flow.set(cPause, 1);
                    menuReset();
                    if (after != null) after.run();
                })
                .add("編譯材質", () -> {
                    com.grid2026.render.SafetyCarView.prepare(session);
                    GhostCar.prepare(session); // 3.6：計時賽的幽靈車（先放進場景，材質一起編譯）
                    GhostCar.compile(true);
                    com.grid2026.render.SafetyCarView.compile(true);
                    Main.raceWarmFrame();
                    Gfx.renderer.compile(Gfx.scene, Gfx.camera);
                    GhostCar.compile(false);
                    com.grid2026.render.SafetyCarView.compile(false);
                    TrackPreview.raceCompile();
                })
                .add("第一個畫面", Main::raceWarmFrame);
        Loader.load("載入賽道…", st, true, () -> {
            Main.resetPhysics();
            Main.resetClock();
        }, delay, dur, () -> backToMenu(pool));
    }

    /** 新的一場比賽（原 startRaceNow）；pool 是先做好的車（沒有的話當場做）。 */
    private static void startRaceNow(Map<Integer, CarModel> pool) {
        boolean day = com.grid2026.save.Daily.cur != null; // 每日挑戰和生涯一樣，不蓋掉平常的選擇
        if (!Career.racing && !day) Storage.set("grid26.team", String.valueOf(Options.team)); // 生涯的車隊與賽道不蓋掉平常的選擇
        if (!Tutorial.saving() && !Career.racing && !day) Storage.set("grid26.track", TrackDefs.ALL[Options.track].id);
        Garage.leave();
        ensureTrack();
        if (session != null) session.quit();
        session = new RaceSession(track, UI);
        session.tut = Tutorial.active();
        session.start(pool, Gfx.scene);
        DailyView.raceStart();
        SeasonView.raceStart(!Options.solo() && !session.tut && !Bench.on());
        for (CarModel m : pool.values()) m.dispose();
        pool.clear();
        state = "race";
        CameraRig.resetChase();
        com.grid2026.input.LookBack.reset(); // 新比賽：向後看歸零（3.3）
        Hud.reset(track);
        Screens.show(null);
        hudShow(true);
        Dom.byId("startl").setHidden(Options.solo() || session.formOn());
        CareerView.intro();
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

    /** 這場比賽的正式成績（進結算的那一刻固定下來；3.7）。 */
    static Standings standings;

    /** 比賽結束 3.5 秒後（原 showResults）：成績固定下來，先頒獎（3.7，可在設定關閉），再顯示結算表。 */
    static void showResults() {
        session.input.clear();
        Controls.releasePads();
        if (Quali.on) {
            qualiDone();
            return;
        }
        standings = new Standings(session);
        if (session.sky != null && com.grid2026.save.Daily.cur == null) { // 比完一場：換一個新的天氣預報，起跑輪胎跟著換成適合的
            com.grid2026.race.Sky.roll();
            Menus.fitTyres();
        }
        SeasonView.finish(standings);
        AwardView.race(session, standings);
        DailyView.finish(session, standings);
        state = "results"; // 黑幕淡入的這段時間：賽道畫面與車子照常
        hudShow(false);
        applyTouchVisibility();
        Podium.begin(session, standings);
    }

    /** 排位賽跑完一圈（或在暫停選單結束）：車停在原地，顯示排位結果。 */
    static void qualiDone() {
        state = "results";
        session.race.paused = true;
        hudShow(false);
        Hud.radioClear();
        applyTouchVisibility();
        com.grid2026.input.Pad.block();
        AwardView.quali();
        QualiView.show();
    }

    /** 典禮開始（黑幕已經蓋滿）：結算表收起來，賽道不畫、物理不跑。 */
    static void podiumOpen() {
        state = "podium";
        Screens.show(null);
        applyTouchVisibility();
    }

    /** 結算表。 */
    static void results(Standings r) {
        state = "results";
        applyTouchVisibility();
        com.grid2026.input.Pad.block();
        Screens.showResults(r);
    }

    /** 正在比賽中（起跑後、沒有暫停）。 */
    public static boolean driving() {
        return inRace() && session.race.raceT > 0 && !paused();
    }

    /** 暫停／繼續（原 racePause + screen）。 */
    public static void pause(boolean on) {
        if (session == null || !"race".equals(state)) return;
        Controls.releasePads();
        session.pause(on);
        if (on) Hud.radioPause();
        Dom.byId("pReset").setHidden(!(session.race.raceT > 0));
        Screens.show(on ? "pause" : null);
        if (!on) {
            com.grid2026.input.Pad.resumed();
            Main.resetClock();
        }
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
        String g = SettingsView.cockpitGauge();
        b.getClassList().toggle("cpbar", "bar".equals(g));
        b.getClassList().toggle("cpwheel", "wheel".equals(g) && !Tutorial.active());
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

    /** 上一格有沒有在操作（油門、煞車、轉向；3.3.1 電腦帶跑時的接手判斷）。 */
    private static boolean formInPrev;

    /**
     * 每格（物理之前，3.3.1）：
     * <ul>
     *   <li>告訴暖胎圈「玩家正在向後看、開著設定或選單」：這時停太久不累計；</li>
     *   <li>電腦帶跑時，踩油門、煞車、轉向（鍵盤、觸控踏板、方向盤或左右鍵，任何一種「新按下」）都立刻接手——
     *       不只靠 pointerdown／keydown 事件，手指早就放在控制項上、或事件漏收也一樣。</li>
     * </ul>
     */
    public static void formInputTick() {
        if (session == null || !inRace() || session.player == null) {
            formInPrev = false;
            return;
        }
        session.race.form.uiHold = com.grid2026.input.LookBack.active() || SettingsView.isOpen() || TouchEdit.on || paused();
        RaceSession.Input i = session.input;
        boolean act = i.thrK > 0 || i.thrT > 0.05 || i.brkK > 0 || i.brkT > 0.05 || i.left > 0 || i.right > 0 || i.tL > 0 || i.tR > 0 || Controls.wheelHeld()
                || com.grid2026.input.Pad.active() && Math.abs(i.steerT) > 0.15;
        if (act && !formInPrev && !paused() && !TouchEdit.on && session.formOn() && session.player.st.fa != 0) formTakeover();
        formInPrev = act;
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
        if (b.getClassList().contains("compact") != c) {
            b.getClassList().toggle("compact", c);
            TouchEdit.compactChanged();
        }
        boolean edit = TouchEdit.on;
        String t = Settings.a("touch");
        boolean want = "on".equals(t) || ("auto".equals(t) && Dom.coarse());
        boolean on = edit || (want && inRace() && !com.grid2026.input.Pad.active()); // 4.0.0-alpha.5：用手把時收起來
        Dom.byId("touch").setHidden(!on);
        b.getClassList().toggle("touching", on);
        b.getClassList().toggle("tcEdit", edit);
        boolean man = "manual".equals(Settings.a("gearbox")) || edit;
        Dom.byId("tUp").setHidden(!man);
        Dom.byId("tDn").setHidden(!man);
        Dom.byId("tX").setHidden(Settings.aeroAuto() && !edit && !c); // 4.0.0-alpha.46：自動時不需要按；手機沒有直道模式標籤，留著當「直線／彎道」燈號
        if (edit) Dom.byId("tClutch").setHidden(false);
        Dom.byId("touch").getClassList().toggle("edit", edit);
        Dom.byId("touchBar").setHidden(!edit);
        // 自訂位置（grid26.settings 的 touchLayout／touchLayoutM）
        if (on) TouchLayout.apply();
        else {
            TouchLayout.applyHud();
            TouchEdit.drawLabels();
        }
        if (on && !edit) TouchLayout.schedule();
    }

    /** 按了直道模式（鍵盤、觸控、手把共用）：自動時只提示，不送進物理。 */
    public static void pressAero(RaceSession.Input in) {
        if (Settings.aeroAuto()) toast("直線／彎道模式自動切換中 · 到設定切換手動");
        else in.xPress = true;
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
        flowInit();
        SeasonView.install();
        NumberView.install();
        QuickStart.install();
        Menus.install();
        CareerView.install();
        Screens.install();
        AwardView.install();
        DailyView.install();
        QualiView.install();
        Guide.install();
        SettingsView.install();
        Podium.install();
        Replay.install();
        Fullscreen.install();
        MobileFlow.install();
        Dom.onCapture(Dom.window(), "resize", e -> applyTouchVisibility(), false);
        TouchEdit.applyVis = Game::applyTouchVisibility;
        TouchEdit.onOpen = SettingsView::close;
        TouchEdit.onDone = () -> {
            applyTouchVisibility();
            SettingsView.reopen();
        };
        TouchEdit.install();
        // 暖胎圈電腦帶跑時：點畫面或駕駛控制項、按駕駛鍵就接手
        Dom.onCapture(Dom.window(), "pointerdown", e -> {
            if (!inRace() || paused() || TouchEdit.on || !session.formOn() || session.player.st.fa == 0) return;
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
        Dom.onCapture(Dom.document(), "visibilitychange", e -> {
            Engine.pageHidden(Dom.pageHidden());
            Perf.restart(); // 3.5.2：背景的時間不算進 FPS
        }, false);
    }

    /** 比賽階段名稱（測試與除錯用）。 */
    public static String phaseName() {
        if (session == null) return "none";
        int p = session.race.phase;
        return p == Race.PH_GRID ? "grid" : p == Race.PH_FORMATION ? "formation" : p == Race.PH_GRID_RETURN ? "gridReturn" : p == Race.PH_LIGHTS ? "lights"
                : p == Race.PH_RACE ? "race" : p == Race.PH_FINISH ? "finish" : p == Race.PH_RESULTS ? "results" : "menu";
    }
}
