package com.grid2026;

import com.grid2026.audio.Engine;
import com.grid2026.bridge.Dom;
import com.grid2026.bridge.Js;
import com.grid2026.bridge.JsHooks;
import com.grid2026.bridge.Three;
import com.grid2026.input.Controls;
import com.grid2026.input.TouchLayout;
import com.grid2026.race.Options;
import com.grid2026.race.RaceSession;
import com.grid2026.render.CameraRig;
import com.grid2026.render.Gfx;
import com.grid2026.save.Settings;
import com.grid2026.track.TrackData;
import com.grid2026.ui.Game;
import com.grid2026.ui.Hud;
import com.grid2026.ui.Loader;
import com.grid2026.ui.Page;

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
        Page.build();
        Loader.init();
        Gfx.init();
        Gfx.applyQuality(Settings.a("gfx"));
        Hud.init();
        Controls.install();
        Game.install();
        Settings.onSave = Game::applyTouchVisibility;
        java.util.Arrays.fill(rafGaps, Double.POSITIVE_INFINITY);
        Js.globalFn("G26J", Main::status);
        // 開機的載入步驟（原 flowBoot）：字型（最多等 1.2 秒）、賽道、編譯材質、先畫一次，然後黑幕淡出到選單
        double t0 = Js.now();
        Js.fontLoad(FONT);
        Loader.boot(new Loader.Steps()
                .add("字型", () -> Js.fontReady(FONT) || Js.now() - t0 > 1200)
                .add("賽道", Game::ensureTrack)
                .add("編譯材質", () -> {
                    tracksCam(Game.track);
                    Gfx.renderer.compile(Gfx.scene, Gfx.camera);
                })
                .add(null, () -> {
                    tracksCam(Game.track);
                    Three.warmRender(Gfx.renderer, Gfx.scene, Gfx.camera);
                    Game.toMenu();
                }), null);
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
        Hud.update(S, 0);
        Gfx.draw();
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
        while (physAcc >= PHYS_DT && steps < PHYS_MAX) {
            S.step(PHYS_DT);
            physAcc -= PHYS_DT;
            steps++;
            if (Game.session != S) return; // 事件換了畫面（例如結算後重新開始）
        }
        if (physAcc > PHYS_DT * 3) physAcc = PHYS_DT * 3;
        physAlpha = physAcc / PHYS_DT;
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
            if (cap > 0) {
                int every = (int) Math.max(1, Math.round(1000 / cap / vsyncMs));
                if (++capPhase < every) return;
                capPhase = 0;
            }
        }
        double frameMs = Math.min(250, now - last);
        double dt = Math.min(0.05, Math.max(0.0005, frameMs / 1000));
        last = now;
        Loader.tick(dt);
        Hud.tickToast(dt);
        Game.applyCamClass();
        RaceSession S = Game.session;
        {
            boolean cd = Game.inRace() && S.race.raceT < 0;
            if (Dom.body().getClassList().contains("countdown") != cd) Dom.body().getClassList().toggle("countdown", cd);
        }
        menuAng += dt;
        if (Game.inRace() && !Game.paused() && !Loader.hold()) {
            runPhysics(frameMs / 1000);
            S = Game.session;
            if (S != null && S.player != null && "race".equals(Game.state)) {
                RaceSession.Car p = S.player;
                CameraRig.syncModels(S.cars, physAlpha, Options.camMode, dt);
                Gfx.sunFollow(p.rx, p.ry, p.rz);
                CameraRig.update(S.T, p, Options.camMode, dt);
                Hud.update(S, dt);
                Hud.tickRadio(dt);
                Controls.tickWheel(dt, p.st.v);
                TouchLayout.guardTick(dt);
                Hud.tickLaunchUI(S, Game.touchOn());
                Engine.tick(now, p.st, Math.max(S.input.thr, S.input.thrT), S.formOn(), 0);
            }
        } else if ("results".equals(Game.state) && S != null && S.player != null) {
            runPhysics(frameMs / 1000);
            S = Game.session;
            if (S != null && S.player != null) {
                CameraRig.syncModels(S.cars, physAlpha, Options.camMode, dt);
                CameraRig.update(S.T, S.player, Options.camMode, dt);
            }
            Engine.tick(now, null, 0, false, 0);
        } else {
            if (Game.onMenu() && Game.track != null) {
                tracksCam(Game.track);
                Gfx.sunFollow(Game.track.cx, Game.track.havg, Game.track.cz);
            }
            Engine.tick(now, null, 0, false, 0);
        }
        if (!Loader.covered()) Gfx.draw(); // 黑幕完全蓋住時不畫（那一格給載入工作）
    }

    /** 給自動測試讀的狀態（JSON 字串）：畫面、比賽階段、時間、玩家的車。 */
    private static String status() {
        RaceSession S = Game.session;
        StringBuilder b = new StringBuilder("{\"version\":\"").append(Page.VERSION).append("\",\"state\":\"").append(Game.state).append("\",\"phase\":\"")
                .append(Game.phaseName()).append("\",\"paused\":").append(Game.paused()).append(",\"cam\":").append(Options.camMode);
        if (S != null && S.player != null) {
            com.grid2026.car.CarState p = S.player.st;
            b.append(",\"raceT\":").append(num(S.race.raceT)).append(",\"simT\":").append(num(S.race.simT)).append(",\"cars\":").append(S.cars.size())
                    .append(",\"form\":").append(S.formOn()).append(",\"v\":").append(num(p.v)).append(",\"s\":").append(num(p.s)).append(",\"laps\":").append(num(p.laps))
                    .append(",\"gear\":").append(p.gear).append(",\"x\":").append(num(p.x)).append(",\"z\":").append(num(p.z)).append(",\"best\":").append(num(p.best))
                    .append(",\"lights\":").append(S.race.lightsOn).append(",\"seed\":").append((long) S.seed);
        }
        return b.append('}').toString();
    }

    private static String num(double v) {
        return Double.isNaN(v) || Double.isInfinite(v) ? "null" : String.valueOf(v);
    }
}
