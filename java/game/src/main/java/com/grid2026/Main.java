package com.grid2026;

import com.grid2026.audio.Engine;
import com.grid2026.bridge.Dom;
import com.grid2026.bridge.Js;
import com.grid2026.bridge.JsHooks;
import com.grid2026.bridge.Three;
import com.grid2026.input.Controls;
import com.grid2026.input.LookBack;
import com.grid2026.input.TouchLayout;
import com.grid2026.race.Options;
import com.grid2026.race.RaceSession;
import com.grid2026.render.CameraRig;
import com.grid2026.render.Gfx;
import com.grid2026.render.Mirror;
import com.grid2026.ui.Screens;
import com.grid2026.ui.TelView;
import com.grid2026.ui.Perf;
import com.grid2026.ui.Podium;
import com.grid2026.render.RacingLineView;
import com.grid2026.render.Effects;
import com.grid2026.render.GridMarks;
import com.grid2026.save.Settings;
import com.grid2026.track.TrackData;
import com.grid2026.ui.Game;
import com.grid2026.ui.Hud;
import com.grid2026.ui.Loader;
import com.grid2026.ui.Page;
import com.grid2026.render.GhostCar;
import com.grid2026.ui.Fail;
import com.grid2026.ui.Flow;
import com.grid2026.ui.Menus;
import com.grid2026.ui.Snap;
import com.grid2026.ui.Garage;
import com.grid2026.ui.TrackPreview;
import com.grid2026.ui.Tutorial;
import com.grid2026.render.Crowd;
import com.grid2026.util.JsMath;

/**
 * 程式進入點與主迴圈（原 js/main.js）。
 *
 * <p>物理以固定的 1/120 秒一步、從累積器扣除，與畫面更新率無關；每畫一格最多追 5 步，所以一次卡頓不會變成慢動作，
 * 累積超過 3 步的部分直接丟掉。畫面畫在最後兩個物理狀態之間（physAlpha），所以 30、45、60 FPS 動起來一樣平順。
 * 畫面更新率以最近 48 個間隔的第 40 百分位估計，貼近 120／90／60／30 Hz；設定了 FPS 上限時每 n 次更新畫一次。
 */
public final class Main {
    private Main() {
    }

    /** 物理步長與每格最多步數（原 PHYS_DT、PHYS_MAX）。 */
    public static final double PHYS_DT = 1.0 / 120;
    public static final int PHYS_MAX = 5;
    private static double physAcc, physAlpha = 1, last, menuAng;
    private static double vsyncMs = 1000.0 / 60, lastRaf;
    private static int capPhase, rafN, rafI;
    private static final double[] rafGaps = new double[48], rafSort = new double[48];
    private static final double[] VS_HZ = {1000.0 / 120, 1000.0 / 90, 1000.0 / 60, 1000.0 / 30};

    public static void main(String[] args) {
        JsHooks.install();
        Settings.load();
        Options.load();
        com.grid2026.ui.Bench.init(); // 4.0.0-alpha.4：?bench＝效能實測（測試用）
        Page.build();
        Dom.watchViewport(); // 3.4：--vvh＝實際看得到的畫面高度（全螢幕面板用）
        Loader.init();
        // 3.5.2：先試能不能取得 WebGL；沒有、或後面任何一步出錯，都在載入黑幕裡顯示錯誤畫面（原本會一直轉圈）
        if (Fail.simNoGl() || !Js.webglOk()) {
            Fail.noWebgl();
            return;
        }
        try {
            start();
        } catch (Throwable e) {
            Fail.boot(stage, e);
        }
    }

    /** 啟動做到哪裡（出錯時顯示）。 */
    private static String stage = "";

    private static void start() {
        stage = "建立 3D 渲染器";
        com.grid2026.input.MirrorBox.migrate(); // 3.4：3.3 拖曳過的後照鏡位置換成新的設定欄位（位置不變）
        Fail.simInit();
        Gfx.init();
        Fail.watchContext(); // 3.5.2：3D 畫面中途中斷時暫停並提示
        if (com.grid2026.ui.CarViewer.on()) { // 4.0：?car＝賽車檢視頁（測試用），不載入遊戲
            stage = "賽車檢視頁";
            String q = Js.query("gfx");
            Effects.init();
            Gfx.applyQuality(q == null ? Settings.a("gfx") : q);
            com.grid2026.ui.CarViewer.start();
            return;
        }
        stage = "特效、聲音與畫質";
        Effects.init();
        Engine.onPop = Effects::pop;
        Gfx.applyQuality(Settings.a("gfx"));
        stage = "儀表與操作";
        Hud.init();
        Controls.install();
        com.grid2026.input.Pad.install(); // 4.0.0-alpha.5：手把
        stage = "選單";
        Game.install();
        Settings.onSave = Game::applyTouchVisibility;
        java.util.Arrays.fill(rafGaps, Double.POSITIVE_INFINITY);
        Js.globalFn("G26J", Main::status);
        Js.globalFnArg("G26Jsim", Main::sim);
        stage = "載入步驟";
        // 開機的載入步驟（原 flowBoot）：字型（最多等 1.2 秒）、賽道、編譯材質、先畫一次，然後黑幕淡出到選單
        double t0 = Js.now();
        Js.fontLoad(FONT);
        Loader.boot(new Loader.Steps()
                .opt("字型", () -> Js.fontReady(FONT) || Js.now() - t0 > 1200)
                .add("賽道", Game::ensureTrack)
                .add("編譯材質", () -> {
                    tracksCam(Game.track);
                    Gfx.renderer.compile(Gfx.scene, Gfx.camera);
                })
                .hid("第一次繪製", () -> {
                    tracksCam(Game.track);
                    Three.warmRender(Gfx.renderer, Gfx.scene, Gfx.camera);
                    com.grid2026.render.Look.check(); // 有材質編譯失敗就改用原本的畫法
                })
                .add("車庫", (Loader.Step) Game::bootGarage)
                .hid("車庫的車", (Loader.Step) Game::bootGarageStep)
                .hid("進入選單", Game::bootMenu), null);
        Game.bootUi();
        last = Js.now();
        Js.raf(Main::frame);
    }

    /** 車庫與車號用的字型（原 flowBoot 等的那一個）。 */
    private static final String FONT = "italic 800 84px \"Saira Condensed\"";

    /** 比賽擺好後、黑幕淡出前先畫一次（原 raceWarmFrame）。 */
    public static void raceWarmFrame() {
        RaceSession S = Game.session;
        if (S == null || S.player == null) return;
        RaceSession.Car p = S.player;
        CameraRig.syncModels(S.cars, 1, Options.camMode, 0);
        Gfx.sunFollow(p.rx, p.ry, p.rz);
        CameraRig.update(S.T, p, Options.camMode, 1.0 / 60);
        lineTick();
        Hud.update(S, 0);
        Crowd.tick(0, S, Game.state);
        com.grid2026.render.PitCrew.warm(true);
        p.model.warmHands(true);
        draw();
        com.grid2026.render.PitCrew.warm(false);
        p.model.warmHands(false);
    }

    /** 賽車線（每格；原 updateLine）。 */
    private static void lineTick() {
        RacingLineView.update(Game.session, Game.inRace(), Screens.lineMode(), "flat".equals(Settings.a("lineStyle")), Options.camMode == 1);
    }

    /** 畫一格並記下繪製次數（原 draw）。 */
    private static void draw() {
        Mirror.beforeDraw(); // 後照鏡先畫進 render target（駕駛艙鏡片在主畫面裡用到這一格的畫面）
        Gfx.draw();
        Perf.afterDraw();
        Mirror.afterDraw(); // 上方後視畫面疊在主畫面上
    }

    /** 比賽進行中每格（鏡頭更新之後）：後照鏡與「後方」標籤。 */
    private static boolean ovWas;

    /** 3.4：設定、暫停、排行榜、成績打開時 body 加上 ovOpen（左下角的版本號收起來，不疊在內容上）。 */
    private static void ovTick() {
        boolean on = !Dom.byId("settings").isHidden() || !Dom.byId("pause").isHidden() || !Dom.byId("lb").isHidden() || TelView.isOpen() || com.grid2026.ui.SeasonView.isOpen() || com.grid2026.ui.CareerView.isOpen() || com.grid2026.ui.AwardView.isOpen() || com.grid2026.ui.DailyView.isOpen() || !Dom.byId("results").isHidden() || !Dom.byId("quali").isHidden() || Podium.on() || com.grid2026.ui.Replay.on();
        if (on != ovWas) {
            ovWas = on;
            Dom.body().getClassList().toggle("ovOpen", on);
        }
    }

    private static void mirrorTick(RaceSession.Car p, double dt) {
        Mirror.frame(Game.session.cars, p, Options.camMode, CameraRig.lookBack, dt);
        Mirror.tag(CameraRig.lookBack);
    }

    /** 新比賽：物理累積器歸零。 */
    public static void resetPhysics() {
        physAcc = 0;
        physAlpha = 1;
    }

    /** 暫停結束：這一格不要把暫停的時間算進去。 */
    public static void resetClock() {
        last = Js.now();
    }

    /** 跑物理（原 runPhysics）：一次卡頓之後幾格慢慢追回，更長的停頓直接丟掉。 */
    private static void runPhysics(double dt) {
        physAcc += Math.min(dt, 0.25);
        int steps = 0;
        RaceSession S = Game.session;
        if (Tutorial.frozen()) { // 教學的說明卡：時間停住（累積的時間丟掉）
            physAcc = Math.min(physAcc, PHYS_DT * 3) % PHYS_DT;
            physAlpha = 1;
            return;
        }
        while (physAcc >= PHYS_DT && steps < PHYS_MAX) {
            if (simAutoRT && S.player != null) autoInput(S);
            S.step(PHYS_DT);
            physAcc -= PHYS_DT;
            steps++;
            if (Game.session != S) {
                Perf.addSteps(steps);
                return; // 事件換了畫面（例如結算後重新開始）
            }
            if (S.player != null) Effects.afterStep(S.player.st, S.T, "race".equals(Game.state));
        }
        if (physAcc > PHYS_DT * 3) physAcc = PHYS_DT * 3;
        physAlpha = physAcc / PHYS_DT;
        Perf.addSteps(steps);
    }

    private static double vsSnap(double m) {
        for (double h : VS_HZ) if (Math.abs(m - h) < h * 0.15) return h;
        return m;
    }

    /** 選單時繞著整條賽道慢慢轉的鏡頭（原 tracksCam）。 */
    private static void tracksCam(TrackData T) {
        double a = menuAng * 0.06, r = T.rad * 1.05 + 250;
        Gfx.camera.getPosition().set(T.cx + Math.cos(a) * r, T.havg + T.rad * 0.75 + 250, T.cz + Math.sin(a) * r);
        Gfx.camera.getUp().set(0, 1, 0);
        Gfx.camera.setNear(0.3);
        Gfx.camera.lookAt(T.cx, T.havg, T.cz);
        Gfx.camera.setFov(45);
        Gfx.camera.updateProjectionMatrix();
    }

    private static void frame(double now) {
        Js.raf(Main::frame);
        {
            double g = now - lastRaf;
            lastRaf = now;
            if (g > 2 && g < 100) {
                rafGaps[rafI] = g;
                rafI = (rafI + 1) % 48;
                if (rafN < 48) rafN++;
                if (rafN >= 6) {
                    System.arraycopy(rafGaps, 0, rafSort, 0, 48);
                    java.util.Arrays.sort(rafSort);
                    vsyncMs = vsSnap(rafSort[(int) Math.floor(rafN * 0.4)]);
                }
            }
        }
        {
            double cap = Settings.an("fps");
            if (cap > 0 && !com.grid2026.ui.Bench.on()) {
                int every = (int) Math.max(1, Math.round(1000 / cap / vsyncMs));
                if (++capPhase < every) return;
                capPhase = 0;
            }
        }
        if (com.grid2026.ui.Bench.on()) {
            com.grid2026.ui.Bench.frame(now, now - benchLast, benchJs);
            benchLast = now;
            if (com.grid2026.ui.Bench.done()) return; // 測完：停住不再畫
        }
        if (Fail.lost()) { // 3D 畫面中斷中：整個停住，恢復後接著跑
            last = now;
            return;
        }
        double t0 = Js.now(), fMs = Math.min(250, now - last);
        try {
            frameBody(now);
        } catch (RuntimeException | Error e) {
            if (!Loader.active()) throw e; // 遊戲中的錯誤照舊（寫在 console，下一格繼續）
            Loader.crash(null, e, null); // 載入期間：不會一直轉圈
        }
        benchJs = Js.now() - t0;
        Perf.frame(now, fMs, benchJs);
    }

    private static double benchLast, benchJs;

    /** 效能實測：玩家的車交給自動駕駛，照實際時間跑。 */
    public static void autopilot() {
        simAutoRT = true;
    }

    private static void frameBody(double now) {
        // 觸控裝置停了 2 秒以上（系統的警告視窗會把網頁整個停住）：手指多半已經離開，先暫停
        if (now - last > 2000 && !simDrive && Dom.coarse() && Game.driving()) Game.pause(true);
        double frameMs = Math.min(250, now - last);
        double dt = Math.min(0.05, Math.max(0.0005, frameMs / 1000));
        last = now;
        Perf.tick(now, frameMs);
        Perf.renderScaleCheck();
        if (com.grid2026.input.Pad.any) com.grid2026.input.Pad.frame(frameMs / 1000); // 4.0.0-alpha.5：沒有手把時不查詢
        // 向後看（3.3）：只在比賽進行中；其他時候「後方」標籤收起
        CameraRig.lookBack = Game.inRace() && !Game.paused() && "race".equals(Game.state) && LookBack.active();
        ovTick();
        if (!CameraRig.lookBack) Mirror.tag(false);
        if (!Game.inRace()) Mirror.idle();
        if (Game.inRace() && !Game.paused() && !Loader.hold() || "tracks".equals(Game.state) && TrackPreview.steady() && !Flow.animating())
            Perf.dynResolution(frameMs, dt);
        lineTick();
        Hud.tickToast(dt);
        Game.applyCamClass();
        RaceSession S = Game.session;
        {
            boolean cd = Game.inRace() && S.race.raceT < 0;
            if (Dom.body().getClassList().contains("countdown") != cd) Dom.body().getClassList().toggle("countdown", cd);
        }
        if (now - Garage.dragT() > 2500) menuAng += dt;
        Game.frameUi(now, frameMs);
        // 過場與性能條用實際的每格時間（最多 0.25 秒；resetClock 之後這一格的時間戳可能比較早，不可以是負的）
        double uiDt = Math.max(0, frameMs / 1000);
        Loader.tick(uiDt);
        Flow.tick(uiDt);
        Menus.tick(uiDt);
        Podium.tick(uiDt); // 3.7：頒獎典禮的黑幕與場景建造
        if (Podium.on()) { // 典禮中：不跑物理、不畫賽道，引擎聲停著
            Perf.dynResolution(frameMs, dt);
            Podium.frame(uiDt);
            Engine.tick(now, null, 0, false, 0);
            return;
        }
        if (com.grid2026.ui.Replay.on() && !Loader.covered()) { // 4.0.0-alpha.17：賽後重播：不跑物理，車的位置來自錄影
            Perf.dynResolution(frameMs, dt);
            com.grid2026.ui.Replay.frame(now, dt);
            draw();
            Snap.afterDraw();
            return;
        }
        if (Podium.rest() && !Loader.covered()) { // 4.0.0-alpha.5：結算畫面用頒獎台當背景：不跑物理、不畫賽道，最多 30 FPS
            if (Podium.restFrame(uiDt)) {
                Engine.tick(now, null, 0, false, 0);
                Snap.afterDraw(); // 換賽道時的交叉淡化要這一格的畫面
            }
            return;
        }
        if (Loader.covered()) return; // 黑幕完全蓋住：不畫，這一格給載入工作
        boolean menuish = Game.onMenu() || "tracks".equals(Game.state);
        boolean gar = Game.onMenu() && Garage.ready(), tp = "tracks".equals(Game.state) && TrackPreview.active();
        if (gar || tp) Engine.tick(now, null, 0, false, Crowd.level("race".equals(Game.state) && !Game.paused()), true, Dom.shown(Dom.byId("revBtn"))); // 選賽道畫面也要更新，不然最後一個預覽音會一直響
        if (gar) {
            if (!Flow.animating()) Perf.dynResolution(frameMs, dt);
            Garage.tick();
            Garage.draw();
        } else if (tp) {
            TrackPreview.tick(uiDt);
            TrackPreview.draw();
            TrackPreview.frost(now);
        } else if (Game.inRace() && !Game.paused() && Loader.hold()) { // 黑幕正在淡出：等它淡完比賽才開始
            RaceSession.Car p = S.player;
            CameraRig.syncModels(S.cars, physAlpha, Options.camMode, dt);
            CameraRig.update(S.T, p, Options.camMode, dt);
            mirrorTick(p, dt);
            Hud.update(S, dt);
            Crowd.tick(dt, S, Game.state);
            draw();
        } else {
            if (Podium.testRank() > 0 && Game.inRace() && !Options.solo() && !S.tut && S.race.raceT > 4) S.testFinish(Podium.testRank(), Podium.testPen()); // 測試用（3.7）：?podium=N&pen=S
            Game.formInputTick(); // 3.3.1：暖胎圈的「停太久」暫停條件、電腦帶跑時的接手
            if (Game.inRace() && !Game.paused() && (!simDrive || simFreeze)) {
                if (!simFreeze) runPhysics(frameMs / 1000);
                S = Game.session;
                if (S != null && S.player != null && "race".equals(Game.state)) {
                    RaceSession.Car p = S.player;
                    CameraRig.syncModels(S.cars, physAlpha, Options.camMode, dt);
                    Gfx.sunFollow(p.rx, p.ry, p.rz);
                    CameraRig.update(S.T, p, Options.camMode, dt);
                    if (S.ghostMode()) GhostCar.tick(S, physAlpha, dt); // 3.6：計時賽的幽靈車
                    com.grid2026.render.SafetyCarView.tick(S, physAlpha, simFreeze ? 0 : dt);
                    mirrorTick(p, dt);
                    GridMarks.tick(S, true, dt);
                    Crowd.tick(dt, S, Game.state);
                    Hud.update(S, dt);
                    Hud.tickRadio(dt);
                    Controls.tickWheel(dt, p.st.v);
                    TouchLayout.guardTick(dt);
                    Engine.tick(now, p.st, Math.max(S.input.thr, S.input.thrT), S.formOn(), Crowd.level("race".equals(Game.state) && !Game.paused()));
                    Effects.tick(simFreeze ? 0 : dt, true, true, p.rx, p.ry, p.rz, p.rh);
                    Hud.tickLaunchUI(S, Game.touchOn());
                    Tutorial.tick(dt);
                }
            } else if ("results".equals(Game.state) && S != null && S.player != null) {
                GridMarks.tick(S, false, dt);
                runPhysics(frameMs / 1000);
                S = Game.session;
                if (S != null && S.player != null) {
                    CameraRig.syncModels(S.cars, physAlpha, Options.camMode, dt);
                    CameraRig.update(S.T, S.player, Options.camMode, dt);
                    com.grid2026.render.SafetyCarView.tick(S, physAlpha, dt);
                }
                Crowd.tick(dt, S, Game.state);
                Engine.tick(now, null, 0, false, Crowd.level("race".equals(Game.state) && !Game.paused()));
            } else {
                GridMarks.tick(S, false, dt);
                if (menuish && Game.track != null) {
                    tracksCam(Game.track);
                    Gfx.sunFollow(Game.track.cx, Game.track.havg, Game.track.cz);
                }
                Engine.tick(now, null, 0, false, Crowd.level("race".equals(Game.state) && !Game.paused()), menuish, Dom.shown(Dom.byId("revBtn")));
                if (Game.inRace() && Game.paused() && S != null && S.player != null && com.grid2026.ui.SettingsView.peeking()) {
                    // 3.4：暫停中在設定畫面調整後照鏡：比賽畫面停住，上方後視畫面照新的大小、位置、透明度畫出來
                    Mirror.preview = true;
                    Mirror.frame(S.cars, S.player, Options.camMode, false, dt);
                    Mirror.preview = false;
                }
            }
            draw();
        }
        Snap.afterDraw();
    }

    /** 測試用：由 G26Jsim 直接推進物理，畫面迴圈不再跑物理。 */
    private static boolean simDrive;
    /** 測試用：畫面照常（鏡頭、後照鏡、HUD），但物理停住（截圖時車子不會動）。 */
    private static boolean simFreeze;

    /** 測試用（安全車）：狀態。 */
    private static String safety(RaceSession S, String a) {
        com.grid2026.ai.SafetyCar c = S.world.sc;
        if ("sc,fail".equals(a)) c.failNow();
        if (a.startsWith("sc,behind,")) {
            S.world.loadAll();
            c.behind((int) JsMath.parse(a.substring(10)));
            S.world.storeAll();
        }
        int me = S.cars.indexOf(S.player);
        return "{\"mode\":" + c.mode + ",\"ph\":" + c.phase + ",\"t\":" + num(c.t) + ",\"shown\":" + c.shown + ",\"s\":" + num(c.car.s) + ",\"d\":" + num(c.car.d) + ",\"v\":" + num(c.car.v)
                + ",\"dead\":" + c.dead + ",\"gone\":" + c.gone + ",\"owed\":" + c.owedTo() + ",\"give\":" + num(c.giveT) + ",\"passed\":" + c.passedSc + ",\"tl\":" + num(S.T.tl) + ",\"cap\":" + num(Math.min(999, c.cap(me))) + "}";
    }

    /**
     * 測試用（圈速對照）：用固定的輸入直接跑 n 個物理步，不經過畫面迴圈。
     * 參數 "油門,煞車,觸控方向盤,方向盤是否按住,步數"；傳回 "s,d,v,h,x,z,laps,lastLap,best,idx,raceT"。
     * 參數 "track" 傳回 JSON：賽車線的世界座標（x、z）與玩家車隊的速度曲線（p）。
     */
    private static String sim(String a) {
        RaceSession S = Game.session;
        if ("hold".equals(a)) {
            simDrive = true; // 從現在起畫面迴圈不跑物理（比賽開始前呼叫，起點才會一樣）
            return "";
        }
        if (a.startsWith("say,")) return com.grid2026.audio.Voice.test(a.substring(4)); // 測試用：無線電語音拆成哪些片段
        if ("crowd".equals(a)) return Crowd.stats(); // 測試用：看台與觀眾統計
        if ("pad".equals(a)) return com.grid2026.input.Pad.sim(); // 測試用（4.0.0-alpha.5）：手把狀態
        if (a.startsWith("gridcheck")) return gridCheck(a); // 測試用（3.4）：每條賽道 12 台車的發車格與維修區車位
        if ("pod".equals(a) || a.startsWith("pod,")) return Podium.sim(com.grid2026.util.Str.split(a, ',')); // 測試用（3.7）
        if ("rep".equals(a) || a.startsWith("rep,")) return com.grid2026.ui.Replay.sim(com.grid2026.util.Str.split(a, ',')); // 測試用（4.0.0-alpha.17）
        if (S == null || S.player == null) return "";
        if (a.startsWith("fin,")) { // 測試用：玩家現在衝線、第 N 名（罰時照已經記的）
            S.testFinish((int) com.grid2026.util.JsMath.parse(a.substring(4)), 0);
            return "";
        }
        if (a.startsWith("rule,")) { // 測試用（4.0.0-alpha.6）："rule,車,種類,對方"：記一筆判罰
            String[] f = com.grid2026.util.Str.split(a, ',');
            S.testRule((int) com.grid2026.util.JsMath.parse(f[1]), (int) com.grid2026.util.JsMath.parse(f[2]), (int) com.grid2026.util.JsMath.parse(f[3]));
            return "";
        }
        if ("track".equals(a)) {
            TrackData T = S.T;
            double[] prof = S.world.profOf(S.race.pk);
            StringBuilder x = new StringBuilder(), z = new StringBuilder(), p = new StringBuilder();
            for (int i = 0; i < T.n; i++) {
                String sep = i > 0 ? "," : "";
                x.append(sep).append(T.px[i] + T.nx[i] * T.line[i]);
                z.append(sep).append(T.pz[i] + T.nz[i] * T.line[i]);
                p.append(sep).append(prof[i]);
            }
            return "{\"n\":" + T.n + ",\"ds\":" + T.ds + ",\"x\":[" + x + "],\"z\":[" + z + "],\"p\":[" + p + "]}";
        }
        if ("lapest".equals(a)) { // 測試用（4.0.0-alpha.20）：每台電腦車的預估圈速
            StringBuilder b = new StringBuilder("[");
            for (RaceSession.Car c : S.cars) if (c != S.player) b.append(b.length() > 1 ? "," : "").append(num(S.world.lapEst(c.ti, c.st.skill)));
            return b.append("]").toString();
        }
        if ("sc".equals(a) || a.startsWith("sc,")) return safety(S, a); // 測試用（安全車）："sc" 狀態、"sc,fail" 現在就有車故障
        if (a.startsWith("tow,")) S.race.towMax = JsMath.parse(a.substring(4)); // 測試用：玩家尾流的上限
        if ("tow".equals(a) || a.startsWith("tow,")) return num(S.core.tow);
        if ("aistats".equals(a)) return S.world.driverStats(); // 測試用（3.5）：電腦車的超車、失誤、出賽道、碰撞統計
        if ("scenestats".equals(a)) return com.grid2026.bridge.Three.sceneStats(Gfx.renderer, Gfx.scene); // 測試用（3.5）：貼圖記憶體、網格數
        if (a.startsWith("viewcam")) return viewCam(S, a); // 測試用（3.5）：固定位置的對照截圖
        if (a.startsWith("gridcam")) { // 測試用（3.4）：攝影機固定在發車格斜上方看整個發車區（"gridcam,off" 還原）
            if (a.endsWith("off")) {
                CameraRig.testCam = null;
                return "";
            }
            TrackData T = S.T;
            double g = S.gridLine(), n = S.cars.size(), mid = g - 15 - (n - 1) * com.grid2026.race.Race.GRID_GAP / 2;
            TrackData.At c = T.at(mid, 0, new TrackData.At()), e = T.at(g - 15 - (n - 1) * com.grid2026.race.Race.GRID_GAP - 25, 0, new TrackData.At());
            double side = T.hasPit ? -T.pitSide : 1, ox = Math.cos(c.h) * side, oz = -Math.sin(c.h) * side; // 維修區的另一側
            CameraRig.testCam = new double[] {e.x + ox * 28, c.y + 34, e.z + oz * 28, c.x, c.y, c.z};
            return "";
        }
        if (a.startsWith("pitcam")) { // 測試用（4.0.0-alpha.84）："pitcam,in|out[,高度]"：從斜上方看維修道的入口或出口（"pitcam,off" 還原）
            TrackData T = S.T;
            if (a.endsWith("off") || !T.hasPit) {
                CameraRig.testCam = null;
                return "";
            }
            String[] f = com.grid2026.util.Str.split(a, ',');
            boolean in = "in".equals(f[1]);
            double r = in ? 15 : T.pitLen - 15, up = f.length > 2 ? JsMath.parse(f[2]) : 30;
            TrackData.At c = T.at(T.pitA + r, T.pitSide * T.hw, new TrackData.At()), e = T.at(T.pitA + r + (in ? -50 : 50), T.pitSide * (T.hw - 8), new TrackData.At());
            CameraRig.testCam = new double[] {e.x, c.y + up, e.z, c.x, c.y, c.z};
            return "";
        }
        if ("freeze".equals(a)) { // 測試用：物理停住、畫面照常
            simDrive = true;
            simFreeze = true;
            simAutoRT = false;
            CameraRig.poseHold = true; // 3.5：車身姿態也停住
            return "";
        }
        if (a.startsWith("film,")) { // 測試用（3.5.1）："film,k,n"：自動駕駛跑 n 步、更新車身姿態、追尾跟拍第 k 台車並立刻畫一張（連續截圖用）
            String[] f = com.grid2026.util.Str.split(a, ',');
            int k = (int) JsMath.parse(f[1]), n = (int) JsMath.parse(f[2]);
            simDrive = true;
            for (int i = 0; i < n && Game.session == S; i++) {
                if (f.length > 5) { // 4.0.0-alpha.12："film,k,n,油門,煞車,方向盤"：用固定的輸入開（截出賽道的圖）
                    S.input.thrK = JsMath.parse(f[3]);
                    S.input.brkK = JsMath.parse(f[4]);
                    S.input.steerT = JsMath.parse(f[5]);
                    S.input.steerTOn = true;
                } else autoInput(S);
                S.step(PHYS_DT);
            }
            CameraRig.syncModels(S.cars, 1, Options.camMode, n * PHYS_DT);
            carCam(S, "carcam," + k + ",chase");
            Gfx.sunFollow(S.cars.get(k).rx, S.cars.get(k).ry, S.cars.get(k).rz);
            CameraRig.update(S.T, S.player, Options.camMode, n * PHYS_DT);
            Effects.tick(n * PHYS_DT, true, true, S.player.rx, S.player.ry, S.player.rz, S.player.rh);
            draw();
            com.grid2026.car.CarState c = S.world.cars[k];
            return num(c.s) + "," + num(c.d) + "," + num(c.v) + "," + num(S.cars.get(k).visRoll);
        }
        if (a.startsWith("carcam")) return carCam(S, a); // 測試用（3.5）：攝影機對著某台車（"carcam,k,side|front|rear|chase|top"）
        if ("intrude".equals(a)) return com.grid2026.render.TrackScene.landscapeCheck(); // 測試用（3.5）：景物有沒有伸進護牆以內
        if ("vis".equals(a)) { // 測試用（3.5）：每台車的車身姿態（點頭、側傾）與位置
            StringBuilder b = new StringBuilder("[");
            for (int k = 0; k < S.cars.size(); k++) {
                RaceSession.Car c = S.cars.get(k);
                com.grid2026.car.CarState st = S.world.cars[k];
                if (k > 0) b.append(',');
                b.append("{\"k\":").append(k).append(",\"me\":").append(st.me).append(",\"v\":").append(num(st.v)).append(",\"a\":").append(num(c.visA)).append(",\"lat\":")
                        .append(num(c.visLat)).append(",\"pitch\":").append(num(c.visPitch)).append(",\"roll\":").append(num(c.visRoll)).append(",\"prog\":")
                        .append(num(S.world.progress(st))).append(",\"d\":").append(num(st.d)).append(",\"s\":").append(num(st.s)).append('}');
            }
            return b.append(']').toString();
        }
        if ("pitT".equals(a)) return num(S.player.st.pitT);
        if ("crew".equals(a)) return com.grid2026.render.PitCrew.check();
        if ("crewat".equals(a)) return com.grid2026.render.PitCrew.trace();
        if (a.startsWith("pitin,")) { // 測試用（4.0.0-alpha.22）："pitin,m"：玩家的車放到自己車位前 m 公尺的維修道，交給自動進站
            TrackData T = S.T;
            S.world.loadAll();
            com.grid2026.car.CarState c = S.player.st;
            double back = JsMath.parse(a.substring(6)), sB = T.wrapS(c.boxS - back), d = T.pitSide * (T.pitL0 + T.pitL1) / 2;
            TrackData.At q = T.at(sB, d, new TrackData.At());
            c.x = q.x;
            c.z = q.z;
            c.y = q.y;
            c.h = q.h;
            c.s = sB;
            c.d = d;
            c.idx = q.i;
            c.v = 15;
            c.yaw = c.steer = 0;
            c.pside = 1;
            c.ap = 1;
            c.apBlock = c.pitDone = false;
            c.apIn = T.pitSide * d;
            c.apR0 = T.pitT;
            c.pitT = 0;
            S.player.hasPrev = false;
            S.world.storeAll();
            return num(T.pitRel(sB));
        }
        if (a.startsWith("place,")) { // 測試用：第 k 台車放到玩家後方 back 公尺、左方 side 公尺（負數 = 右方），方向與玩家相同
            String[] f = com.grid2026.util.Str.split(a, ',');
            int k = (int) JsMath.parse(f[1]);
            double back = JsMath.parse(f[2]), side = JsMath.parse(f[3]);
            S.world.loadAll(); // 車的狀態存在核心的陣列裡：先讀出、改完再寫回
            RaceSession.Car me = S.player, o = S.cars.get(k);
            com.grid2026.car.CarState m = me.st, c = o.st;
            double fx = Math.sin(m.h), fz = Math.cos(m.h), lx = fz, lz = -fx; // 車的左邊 = 車的 +x
            c.x = m.x - fx * back + lx * side;
            c.z = m.z - fz * back + lz * side;
            c.y = m.y;
            c.h = m.h;
            o.px = c.x;
            o.pz = c.z;
            o.py = c.y;
            o.ph = c.h;
            S.world.storeAll();
            return "{\"x\":" + num(c.x) + ",\"z\":" + num(c.z) + "}";
        }
        if ("release".equals(a)) { // 測試用：畫面迴圈重新接手物理（截圖前）
            simDrive = false;
            simFreeze = false;
            CameraRig.poseHold = false;
            resetClock();
            return "";
        }
        if ("cars".equals(a)) { // 每台車的狀態（JSON 陣列）
            StringBuilder b = new StringBuilder("{\"phase\":").append(S.race.phase).append(",\"raceT\":").append(num(S.race.raceT)).append(",\"form\":").append(S.formOn()).append(",\"cars\":[");
            for (int k = 0; k < S.cars.size(); k++) {
                com.grid2026.car.CarState c = S.cars.get(k).st;
                if (k > 0) b.append(',');
                b.append("{\"me\":").append(S.cars.get(k) == S.player).append(",\"gp\":").append(c.gp).append(",\"laps\":").append(c.laps).append(",\"fin\":").append(c.finished)
                        .append(",\"s\":").append(num(c.s)).append(",\"d\":").append(num(c.d)).append(",\"x\":").append(num(c.x)).append(",\"y\":").append(num(c.y)).append(",\"z\":").append(num(c.z))
                        .append(",\"h\":").append(num(c.h)).append(",\"v\":").append(num(c.v)).append(",\"pen\":").append(num(c.penalty)).append(",\"inPit\":").append(c.inPit)
                        .append(",\"best\":").append(num(c.best)).append(",\"pitDone\":").append(c.pitDone)
                        .append(",\"ty\":[").append((int) c.tyComp).append(',').append(num(c.wear)).append(',').append(num((c.tyT0 + c.tyT1) / 2)).append(',').append(num((c.tyT2 + c.tyT3) / 2)).append(']')
                        .append(",\"rem\":").append(num(S.formOn() ? S.world.formRem(c) : Double.NaN)).append(",\"parked\":").append(c.fParked).append('}');
            }
            return b.append("]}").toString();
        }
        if (a.startsWith("auto,")) { // 測試用自動駕駛：追蹤賽車線、依速度曲線踩油門與煞車，跑 n 步
            simDrive = true;
            int n = (int) JsMath.parse(a.substring(5));
            TrackData T = S.T;
            for (int k = 0; k < n && Game.session == S; k++) {
                autoInput(S);
                S.step(PHYS_DT);
            }
            return sim("cars");
        }
        if (a.startsWith("ghost,")) { // 測試用（3.6）：切換幽靈車（"ghost,on|off"，不存檔）
            Js.set(Settings.assist(), "ghost", a.endsWith("on"));
            return "";
        }
        if ("ghost".equals(a)) { // 測試用（3.6）：幽靈車的狀態
            com.grid2026.race.Ghost g = S.chase();
            double[] q = GhostCar.pos();
            double gs = Double.NaN;
            if (g != null && S.ghostTime(1) >= 0) { // 播放中的位置在賽道上的進度（驗收：衝線時間）
                double[] o = new double[3];
                g.at(S.ghostTime(1), o);
                gs = S.T.trackPos(o[0], o[1], S.T.nearest(o[0], o[1], 0, S.T.n), new TrackData.Pos()).s;
            }
            return "{\"tl\":" + num(S.T.tl) + ",\"gs\":" + num(gs) + ",\"has\":" + (g != null) + ",\"lap\":" + num(g != null ? g.lap : Double.NaN) + ",\"n\":" + (g != null ? g.n : 0) + ",\"friend\":" + (g != null && g.friend) + ",\"pb\":" + (g != null && g.pb) + ",\"vis\":" + GhostCar.visible()
                    + ",\"t\":" + num(S.ghostTime(1)) + ",\"x\":" + num(q != null ? q[0] : Double.NaN) + ",\"z\":" + num(q != null ? q[1] : Double.NaN) + ",\"delta\":" + num(S.ghostDelta())
                    + ",\"laps\":" + num(S.player.st.laps) + ",\"last\":" + num(S.player.st.lastLap) + "}";
        }
        if (a.startsWith("autopit,")) { // 測試用（4.0.0-alpha.75）：自動駕駛在第幾圈（從 0 起算）的圈末進站，-1 = 不進站
            autoPitLap = (int) JsMath.parse(a.substring(8));
            return "";
        }
        if (a.startsWith("pitman,")) { // 測試用（4.0.0-alpha.86）："pitman,90"：手動限速器時，自動駕駛用這個時速（km/h）開過維修道，在車位停到換好胎
            manPitV = JsMath.parse(a.substring(7)) / 3.6;
            return "";
        }
        if ("sky".equals(a)) { // 測試用（4.0.0-alpha.110）：變天的比賽現在的天氣與各車的抓地倍率
            com.grid2026.race.Sky k = S.sky;
            if (k == null) return "null";
            double t = S.race.raceT;
            StringBuilder b = new StringBuilder("{\"t\":").append(num(t)).append(",\"on\":").append(num(k.on)).append(",\"off\":").append(num(k.off)).append(",\"kind\":").append(k.plan.kind)
                    .append(",\"rain\":").append(num(k.rain(t))).append(",\"cloud\":").append(num(k.cloud(t))).append(",\"wet\":").append(num(k.wet(t))).append(",\"pick\":").append(S.pitComp()).append(",\"k\":[");
            for (int i = 0; i < S.cars.size(); i++) b.append(i > 0 ? "," : "").append(num(S.world.skyK(i)));
            return b.append("]}").toString();
        }
        if ("pits".equals(a)) { // 測試用（4.0.0-alpha.86）：各車的進站紀錄、限速器、維修道裡的位置
            StringBuilder b = new StringBuilder("{\"lim\":").append(S.core.limOn).append(",\"man\":").append(S.core.pitMan).append(",\"pits\":[");
            for (com.grid2026.race.Rules.Pit p : S.race.rules.pits)
                b.append(b.charAt(b.length() - 1) == '[' ? "" : ",").append("[").append(p.k).append(',').append(p.lap).append(',').append(num(p.lane)).append(',').append(num(p.stop)).append(']');
            b.append("],\"recs\":[");
            for (com.grid2026.race.Rules.Rec e : S.race.rules.recs)
                if (e.k == S.race.pk) b.append(b.charAt(b.length() - 1) == '[' ? "" : ",").append("[").append(e.type).append(',').append(num(e.sec)).append(',').append(num(e.val)).append(']');
            return b.append("]}").toString();
        }
        if (a.startsWith("autoset,")) {
            String[] f = com.grid2026.util.Str.split(a, ',');
            autoK = JsMath.parse(f[1]);
            autoM = JsMath.parse(f[2]);
            return "";
        }
        if ("autort".equals(a)) { // 測試用（3.5）：畫面迴圈即時跑物理，玩家的車由自動駕駛開（截電腦車車身動態的圖）
            simDrive = false;
            simFreeze = false;
            simAutoRT = true;
            CameraRig.poseHold = false;
            resetClock();
            return "";
        }
        String[] f = com.grid2026.util.Str.split(a, ',');
        simDrive = true;
        RaceSession.Input in = S.input;
        in.thrK = JsMath.parse(f[0]);
        in.brkK = JsMath.parse(f[1]);
        in.steerT = JsMath.parse(f[2]);
        in.steerTOn = "1".equals(f[3]);
        int n = (int) JsMath.parse(f[4]);
        for (int k = 0; k < n && Game.session == S; k++) S.step(PHYS_DT);
        com.grid2026.car.CarState c = S.player.st;
        return c.s + "," + c.d + "," + c.v + "," + c.h + "," + c.x + "," + c.z + "," + c.laps + "," + c.lastLap + "," + c.best + "," + c.idx + "," + S.race.raceT;
    }

    /** 測試用（3.5.2）：自動駕駛的速度倍率與離路邊的距離（"autoset,0.8,2.6" = 保守：不壓出賽道界線，計時賽的圈才有效）。 */
    private static double autoK = 1, autoM = 0;

    /** 測試用（3.5）：即時跑物理時由自動駕駛開玩家的車。 */
    private static boolean simAutoRT;

    /** 測試用自動駕駛的一步：追蹤賽車線、依速度曲線踩油門與煞車。 */
    private static int autoPitLap = -1;
    private static double manPitV = 79 / 3.6;

    private static void autoInput(RaceSession S) {
        TrackData T = S.T;
        {
            {
                com.grid2026.car.CarState c = S.player.st;
                double[] prof = S.world.profOf(S.race.pk);
                int i = c.idx;
                double L = 8 + Math.max(0, c.v) * 0.5;
                int j = (int) ((i + Math.round(L / T.ds)) % T.n);
                double ld = T.line[j], mm = Math.max(0, T.hwa[j] - autoM);
                if (autoM > 0) ld = Math.max(-mm, Math.min(mm, ld));
                double toPit = T.tl - T.pitRel(c.s), inPit = T.pitRel(c.s);
                boolean box = T.hasPit && c.laps == autoPitLap && c.ap == 0 && (toPit < 200 || inPit < T.pitT + 40);
                boolean man = S.core.pitMan && c.ap == 0 && c.inPit;
                if (box) ld = T.pitSide * (toPit < 200 ? T.hwa[j] - 1.6 : (T.pitL0 + T.pitL1) / 2);
                double rb = T.pitRel(c.boxS) - inPit;
                if (man) ld = T.pitSide * (rb > -4 && rb < 26 && !c.pitDone ? T.pitMid : (T.pitL0 + T.pitL1) / 2);
                double tx = T.px[j] + T.nx[j] * ld, tz = T.pz[j] + T.nz[j] * ld;
                double ang = Math.atan2(tx - c.x, tz - c.z) - c.h;
                while (ang > Math.PI) ang -= 2 * Math.PI;
                while (ang < -Math.PI) ang += 2 * Math.PI;
                double vt = 1e9;
                for (int q = 0; q <= 90; q++) {
                    double pp = prof[(i + q) % T.n] * autoK;
                    vt = Math.min(vt, Math.sqrt(pp * pp + 2 * 18 * q * T.ds));
                }
                if (box) vt = Math.min(vt, Math.sqrt(21 * 21 + 2 * 9 * Math.max(0, toPit < 200 ? toPit + T.pitT - 15 : T.pitT - 15 - inPit)));
                if (man) {
                    vt = manPitV;
                    if (!c.pitDone && rb > -4) vt = rb < 1.5 ? 0 : Math.min(vt, Math.sqrt(2 * 4.5 * rb));
                }
                RaceSession.Input in = S.input;
                in.thrK = c.v < vt - 0.5 ? 1 : 0;
                in.brkK = c.v > vt + 1.5 ? 1 : 0;
                in.steerT = Math.max(-1, Math.min(1, ang * 2.2));
                if (c.ap != 0) in.thrK = in.brkK = in.steerT = 0; // 自動進站：放手
                in.steerTOn = true;
            }
        }
    }

    /**
     * 測試用（3.4）："gridcheck,n[,k]"：建出第 k 條賽道（或全部），回傳 JSON：n 台車的每一格（s、橫向位置、該處曲率半徑、
     * 路面半寬、離護牆的距離）、最後一格離前一個彎的距離，以及維修道（起點、長度、進出段）與每個車隊車位的相對位置。
     */
    private static String gridCheck(String a) {
        String[] f = com.grid2026.util.Str.split(a, ',');
        int n = f.length > 1 ? (int) JsMath.parse(f[1]) : 12, only = f.length > 2 ? (int) JsMath.parse(f[2]) : -1;
        StringBuilder b = new StringBuilder("[");
        for (int t = 0; t < com.grid2026.track.TrackDefs.ALL.length; t++) {
            if (only >= 0 && t != only) continue;
            com.grid2026.track.TrackDef def = com.grid2026.track.TrackDefs.ALL[t];
            TrackData T = com.grid2026.track.TrackBuilder.build(def);
            double g = f.length > 3 ? JsMath.parse(f[3]) : Double.isNaN(def.grid) ? 0 : def.grid, sd = Math.min(3, T.hw - 2);
            double minR = 1e9, minRoom = 1e9;
            for (int k = 0; k < n; k++) {
                double ss = T.wrapS(g - 15 - k * com.grid2026.race.Race.GRID_GAP), dd = (k % 2 != 0 ? -1 : 1) * sd;
                for (double q = -3.4; q <= 3.0; q += 0.5) {
                    int i = (int) Math.floor(T.wrapS(ss + q) / T.ds) % T.n;
                    double ks = Math.abs(T.ks[i]);
                    if (ks > 1e-9) minR = Math.min(minR, 1 / ks);
                    double room = (dd > 0 ? T.wl[i] : T.wr[i]) - Math.abs(dd) - 1.0; // 車寬一半約 1 m
                    minRoom = Math.min(minRoom, room);
                }
            }
            if (b.length() > 1) b.append(',');
            // 第一個彎（曲率半徑小於 250 m）離發車格最前面一格多遠
            double t1 = -1;
            for (double q = g - 15; q < g + 600; q += T.ds) if (Math.abs(T.ks[(int) Math.floor(T.wrapS(q) / T.ds) % T.n]) > 1.0 / 250) {
                t1 = q - (g - 15);
                break;
            }
            b.append("{\"t1\":").append(num(Math.round(t1))).append(",\"id\":\"").append(def.id).append("\",\"grid\":").append(num(g)).append(",\"hw\":").append(num(T.hw)).append(",\"lastSlot\":").append(num(T.wrapS(g - 15 - (n - 1) * com.grid2026.race.Race.GRID_GAP)))
                    .append(",\"minR\":").append(num(Math.round(minR))).append(",\"minRoom\":").append(num(Math.round(minRoom * 100) / 100.0))
                    .append(",\"pitA\":").append(num(T.pitA)).append(",\"pitLen\":").append(num(T.pitLen)).append(",\"pitT\":").append(num(T.pitT)).append(",\"boxes\":[");
            for (int k = 0; k < T.pitBoxes.length; k++) b.append(k > 0 ? "," : "").append(num(Math.round(T.pitRel(T.pitBoxes[k]) * 10) / 10.0));
            b.append("]}");
        }
        return b.append(']').toString();
    }

    /**
     * 測試用（3.5）："viewcam,kind"：攝影機放到由賽道資料決定的固定位置（修改前後一樣），kind =
     * straight（最長直道的中段）、brake（降速最多的煞車區前）、corner（最慢的彎道前）；"viewcam,off" 還原。傳回位置的 s。
     */
    /** 測試用（3.5）：攝影機對著第 k 台車：側面、前方斜角、後方、上方。 */
    private static String carCam(RaceSession S, String a) {
        String[] f = com.grid2026.util.Str.split(a, ',');
        if (f.length < 3) {
            CameraRig.testCam = null;
            return "";
        }
        int k = (int) JsMath.parse(f[1]);
        if (k < 0 || k >= S.cars.size()) return "";
        RaceSession.Car c = S.cars.get(k);
        double fx = Math.sin(c.rh), fz = Math.cos(c.rh), lx = fz, lz = -fx, x = c.rx, y = c.ry, z = c.rz;
        double[] cam;
        switch (f[2]) {
            case "lane": // 4.0.0-alpha.22：從維修道看換胎
                double g = -S.T.pitSide;
                cam = new double[] {x + lx * 5 * g + fx * 4, y + 1.7, z + lz * 5 * g + fz * 4, x + fx * .3, y + .55, z + fz * .3};
                break;
            case "wheel":
                g = -S.T.pitSide;
                cam = new double[] {x + lx * 2.9 * g + fx * 4.6, y + 1.5, z + lz * 2.9 * g + fz * 4.6, x + lx * 1.2 * g + fx * 1.7, y + .55, z + lz * 1.2 * g + fz * 1.7};
                break;
            case "front":
                cam = new double[] {x + fx * 7 + lx * 3.2, y + 1.0, z + fz * 7 + lz * 3.2, x, y + 0.35, z};
                break;
            case "rear":
                cam = new double[] {x - fx * 13 + lx * 1.5, y + 2.6, z - fz * 13 + lz * 1.5, x + fx * 8, y + 0.5, z + fz * 8};
                break;
            case "chase": // 3.5.1：追尾視角（跟著車頭方向，看電腦車過彎順不順）
                cam = new double[] {x - fx * 7.5, y + 2.4, z - fz * 7.5, x + fx * 6, y + 0.6, z + fz * 6};
                break;
            case "top":
                cam = new double[] {x - fx * 6 + lx * 9, y + 9, z - fz * 6 + lz * 9, x + fx * 4, y, z + fz * 4};
                break;
            default:
                cam = new double[] {x + lx * 6.5 + fx * 0.5, y + 0.75, z + lz * 6.5 + fz * 0.5, x, y + 0.35, z};
                break;
        }
        CameraRig.testCam = cam;
        return "";
    }

    private static String viewCam(RaceSession S, String a) {
        if (a.endsWith("off")) {
            CameraRig.testCam = null;
            return "";
        }
        TrackData T = S.T;
        int N = T.n;
        double DS = T.ds;
        double[] P = S.world.prof[0];
        String kind = a.length() > 8 ? a.substring(8) : "straight";
        if (kind.startsWith("at,")) { // 測試用（4.0.0-alpha.6）："viewcam,at,s,d,高,看的s,看的d,看的高"：放在賽道座標上
            String[] f = com.grid2026.util.Str.split(kind, ',');
            double[] q = new double[6];
            for (int i = 0; i < 6; i++) q[i] = com.grid2026.util.JsMath.parse(f[i + 1]);
            TrackData.At c = T.at(q[0], q[1], new TrackData.At()), e = T.at(q[3], q[4], new TrackData.At());
            CameraRig.testCam = new double[] {c.x, c.y + q[2], c.z, e.x, e.y + q[5], e.z};
            return "";
        }
        if (kind.startsWith("lm")) { // 測試用（4.0.0-alpha.14）："viewcam,lm0"：從賽道上看第 k 個代表景物
            double[] v = com.grid2026.render.TrackScene.landmarkView((int) com.grid2026.util.JsMath.parse(kind.substring(2)));
            if (v == null) return "";
            TrackData.At c = T.at(v[0], 0, new TrackData.At());
            CameraRig.testCam = new double[] {c.x, c.y + 2.6, c.z, v[1], v[2] + 14, v[3]};
            return num(v[0]);
        }
        double sCam, sLook, hCam, dCam = 0;
        if ("straight".equals(kind)) {
            int best = 0, bl = 0, run = 0, st = 0;
            for (int c = 0; c < 2 * N; c++) {
                int i = c % N;
                if (Math.abs(T.ks[i]) < 1.0 / 900) {
                    if (run == 0) st = c;
                    run++;
                    if (run > bl && run <= N) {
                        bl = run;
                        best = st;
                    }
                } else run = 0;
            }
            double mid = (best + bl / 2.0) * DS;
            sCam = mid - 25;
            sLook = mid + 40;
            hCam = 2.4;
        } else {
            // 降速最多的地方：往前 250 m 內的最低速度與目前速度的差
            int bi = 0;
            double bd = -1;
            int w = (int) Math.round(250 / DS);
            for (int i = 0; i < N; i++) {
                double mn = 1e9;
                for (int q = 1; q <= w; q += 2) mn = Math.min(mn, P[(i + q) % N]);
                double dd = P[i] - mn;
                if (dd > bd) {
                    bd = dd;
                    bi = i;
                }
            }
            int apex = bi;
            double mv = 1e9;
            for (int q = 0; q <= w; q++) if (P[(bi + q) % N] < mv) {
                mv = P[(bi + q) % N];
                apex = (bi + q) % N;
            }
            if ("brake".equals(kind)) {
                sCam = bi * DS - 15;
                sLook = apex * DS;
                hCam = 2.2;
            } else {
                sCam = apex * DS - 45;
                sLook = apex * DS + 15;
                hCam = 3.2;
            }
            dCam = T.lerpS(T.line, sCam);
        }
        TrackData.At c = T.at(T.wrapS(sCam), dCam, new TrackData.At()), l = T.at(T.wrapS(sLook), T.lerpS(T.line, T.wrapS(sLook)), new TrackData.At());
        CameraRig.testCam = new double[] {c.x, T.groundY(T.wrapS(sCam), dCam) + hCam, c.z, l.x, T.groundY(T.wrapS(sLook), T.lerpS(T.line, T.wrapS(sLook))) + 0.8, l.z};
        return "{\"s\":" + num(T.wrapS(sCam)) + ",\"look\":" + num(T.wrapS(sLook)) + "}";
    }

    /** 給自動測試讀的狀態（JSON 字串）：畫面、比賽階段、時間、玩家的車。 */
    private static String status() {
        RaceSession S = Game.session;
        StringBuilder b = new StringBuilder("{\"version\":\"").append(Page.VERSION).append("\",\"state\":\"").append(Game.state).append("\",\"phase\":\"")
                .append(Game.phaseName()).append("\",\"paused\":").append(Game.paused()).append(",\"cam\":").append(Options.camMode)
                .append(",\"team\":").append(Options.team).append(",\"mode\":\"").append(Options.mode).append("\",\"lapsOpt\":").append(Options.laps)
                .append(",\"sel\":\"").append(Game.track != null ? Game.track.def.id : "").append('"');
        if (S != null && S.player != null) {
            com.grid2026.car.CarState p = S.player.st;
            b.append(",\"raceT\":").append(num(S.race.raceT)).append(",\"simT\":").append(num(S.race.simT)).append(",\"cars\":").append(S.cars.size())
                    .append(",\"form\":").append(S.formOn()).append(",\"v\":").append(num(p.v)).append(",\"s\":").append(num(p.s)).append(",\"laps\":").append(num(p.laps))
                    .append(",\"gear\":").append(p.gear).append(",\"x\":").append(num(p.x)).append(",\"z\":").append(num(p.z)).append(",\"best\":").append(num(p.best))
                    .append(",\"lights\":").append(S.race.lightsOn).append(",\"seed\":").append((long) S.seed)
                    .append(",\"track\":\"").append(S.T.def.id).append('"')
                    .append(",\"fa\":").append(num(p.fa)).append(",\"stall\":").append(num(S.race.form.stallT)).append(",\"stallLeft\":").append(num(S.race.form.stallLeft()))
                    .append(",\"parkT\":").append(num(S.race.form.parkT))
                    .append(",\"back\":").append(CameraRig.lookBack).append(",\"lb\":").append(LookBack.active()).append(",\"mirror\":").append(Mirror.debug()).append(",\"perf\":").append(Perf.debug());
        }
        return b.append('}').toString();
    }

    private static String num(double v) {
        return Double.isNaN(v) || Double.isInfinite(v) ? "null" : String.valueOf(v);
    }
}
