package com.grid2026.input;

import com.grid2026.bridge.Dom;
import com.grid2026.bridge.Js;
import com.grid2026.race.RaceSession;
import com.grid2026.save.Settings;
import com.grid2026.ui.Game;

/**
 * 鍵盤與觸控輸入（原 js/input.js 的駕駛部分）。
 *
 * <ul>
 *   <li>鍵盤：依設定的鍵位（{@link Settings#KEYMAP}，預設與原版相同）；起步階段直道模式／OT 鍵當離合器。</li>
 *   <li>觸控：油門與煞車是類比踏板（按的位置越高越用力，0.2–1）、手指滑到另一個踏板會直接換過去；
 *       方向盤三種操作（左右滑動、轉動、左右兩顆鍵；手機還可以選傾斜，見 {@link Tilt}），放開會自動回正（速度越快回得越快）；升降檔、直道模式、OT、
 *       電能模式、視角按鈕；離合器（起跑）。</li>
 *   <li>每根手指只被一個控制項跟著，手指離開、取消或視窗失焦都會放開。</li>
 * </ul>
 * 觸控配置編輯器（移動、縮放按鈕）在 alpha.3 加入；這一版的按鈕位置是樣式表的預設位置。
 */
public final class Controls {
    private Controls() {
    }

    /** 方向盤角度、目標角度、是否握著（原 wAng、wTgt、wHeld）。 */
    static double wAng, wTgt, wPrev, wX;
    static boolean wHeld;
    /** 方向盤現在標成「只顯示角度」（傾斜轉向）。 */
    private static boolean tiltShown;
    private static final java.util.List<TPad> pads = new java.util.ArrayList<>();

    private static RaceSession.Input in() {
        return Game.session != null ? Game.session.input : DUMMY;
    }

    private static final RaceSession.Input DUMMY = new RaceSession.Input();

    // ================= 鍵盤 =================
    /** 裝上所有監聽（啟動時一次）。 */
    public static void install() {
        Dom.onCapture(Dom.window(), "keydown", Controls::keyDown, true);
        Dom.onCapture(Dom.window(), "keyup", Controls::keyUp, false);
        Dom.onCapture(Dom.window(), "blur", e -> {
            RaceSession.Input i = in();
            i.thrK = i.brkK = i.left = i.right = i.ot = 0;
            i.clutchK = 0;
            releaseAll();
            if (Game.inRace() && Game.session.race.raceT > 0 && !Game.paused()) Game.pause(true);
        }, false);
        // 3.3.1：切到背景、換方向、視窗寬度改變（旋轉、分割畫面）時一律放開，不會卡住
        Dom.onCapture(Dom.document(), "visibilitychange", e -> {
            if (!Dom.pageHidden()) return;
            releaseAll();
            // 手機切到別的程式、來電、鎖螢幕時不一定會送出 blur：在這裡也暫停，回來時車子才不會自己往前衝
            if (Game.inRace() && (Game.session.race.raceT > 0 || Game.session.formOn()) && !Game.paused()) Game.pause(true);
        }, false);
        Dom.onCapture(Dom.window(), "orientationchange", e -> releaseAll(), false);
        Dom.onCapture(Dom.window(), "resize", e -> {
            double w = Dom.width();
            if (w != lastW) { // 只有高度改變（網址列收合）不算，手指還按著的不放開
                lastW = w;
                releaseAll();
            }
        }, false);
        // 3.3.1 保險：螢幕上已經沒有任何手指（瀏覽器漏送某根手指的 pointerup／pointercancel 也一樣），所有觸控控制項一律放開
        Dom.onCapture(Dom.window(), "touchend touchcancel", e -> {
            if (Dom.touchCount(e) == 0) releaseNoFinger();
        }, true);
        Dom.onCapture(Dom.window(), "pointerdown", e -> {
            boolean mouse = "mouse".equals(e.getPointerType());
            com.grid2026.input.Pad.other(!mouse || Game.touchOn()); // 4.0.0-alpha.5：碰螢幕就換回觸控
            if (!mouse) downs.add(e.getPointerId());
        }, true);
        Dom.onCapture(Dom.window(), "pointerup pointercancel", e -> {
            if ("mouse".equals(e.getPointerType())) return;
            downs.remove((Integer) e.getPointerId());
            if (downs.isEmpty()) Js.timeout(() -> {
                if (downs.isEmpty()) releaseNoFinger();
            }, 0);
        }, true);
        lastW = Dom.width();
        Tilt.install();
        touch();
        // 開車時不要選取文字、長按選單、縮放捲動
        Dom.onCapture(Dom.document(), "contextmenu selectstart gesturestart gesturechange dragstart", e -> {
            if (Dom.closest(e.getTarget(), "textarea,input,select") == null) e.preventDefault();
        }, false);
        // 點兩下不要放大：同一個地方很快點第二下時擋掉瀏覽器的動作；按鈕與選項照常連點（樣式已經用 touch-action 關掉放大）
        final double[] last = {-1e9, 0, 0};
        Dom.on(Dom.document(), "touchend", e -> {
            double t = e.getTimeStamp(), x = Dom.touchX(e), y = Dom.touchY(e);
            boolean twice = t - last[0] < 350 && Math.abs(x - last[1]) < 40 && Math.abs(y - last[2]) < 40;
            last[0] = t;
            last[1] = x;
            last[2] = y;
            if (twice && Dom.closest(e.getTarget(), "button,a,label,input,select,textarea,summary,[role=button],[tabindex]") == null) e.preventDefault();
        }, false);
        Dom.on(Dom.document(), "dblclick", e -> {
            if (Dom.closest(e.getTarget(), "textarea,input,select") == null) e.preventDefault();
        }, false);
        Dom.on(Dom.document(), "touchmove", e -> {
            if (Game.inRace() && !TouchEdit.on && Dom.closest(e.getTarget(), ".ov,#touchBar,input,select") == null) e.preventDefault();
        }, false);
    }

    private static void keyDown(Dom.Ev e) {
        Pad.key(Settings.KEYMAP.get(e.getCode()));
        if (com.grid2026.ui.SettingsView.captureKey(e)) return; // 設定畫面正在等新的按鍵
        if (Dom.closest(e.getTarget(), "input,textarea,select") != null) return; // 正在輸入文字
        if (com.grid2026.ui.SettingsView.isOpen()) {
            if ("Escape".equals(e.getCode())) com.grid2026.ui.SettingsView.close();
            return;
        }
        if (com.grid2026.ui.TelView.key(e)) return; // 遙測比較開著：左右鍵移動、Esc 關閉
        if (com.grid2026.ui.SeasonView.isOpen() && "Escape".equals(e.getCode())) { // 積分榜在選賽道與結算畫面都能打開
            e.preventDefault();
            com.grid2026.ui.SeasonView.close();
            return;
        }
        if (com.grid2026.ui.AwardView.isOpen()) { // 成就
            if ("Escape".equals(e.getCode())) {
                e.preventDefault();
                com.grid2026.ui.AwardView.close();
            }
            return;
        }
        if (com.grid2026.ui.DailyView.isOpen()) { // 每日挑戰
            if ("Escape".equals(e.getCode())) {
                e.preventDefault();
                com.grid2026.ui.DailyView.close();
            }
            return;
        }
        if (com.grid2026.ui.CareerView.isOpen()) { // 生涯總部
            if ("Escape".equals(e.getCode())) {
                e.preventDefault();
                com.grid2026.ui.CareerView.close();
            }
            return;
        }
        if (com.grid2026.ui.LbView.isOpen()) { // 排行榜：暫停選單也能打開，Esc 只關排行榜，不要在它後面繼續比賽
            if ("Escape".equals(e.getCode()) && !e.isRepeat()) {
                e.preventDefault();
                com.grid2026.ui.LbView.close();
            }
            return;
        }
        String act = Settings.KEYMAP.get(e.getCode());
        if ("fullscreen".equals(act)) { // 選單裡也能用
            e.preventDefault();
            if (!e.isRepeat()) com.grid2026.ui.Fullscreen.toggle();
            return;
        }
        if ("tracks".equals(Game.state) && "Escape".equals(e.getCode()) && !e.isRepeat() && !com.grid2026.ui.Guide.open()) { // 選賽道畫面按 Esc = 上一步（上面有視窗時先關視窗）
            e.preventDefault();
            if (!com.grid2026.ui.Flow.nav) Game.toTeams(true);
            return;
        }
        if (!Game.inRace()) return;
        if (com.grid2026.ui.Tutorial.frozen() && !Game.paused() && "Enter".equals(e.getCode())) {
            e.preventDefault();
            if (!e.isRepeat()) com.grid2026.ui.Tutorial.next();
            return;
        }
        if (act == null) return;
        e.preventDefault();
        RaceSession.Input i = in();
        if (("aero".equals(act) || "overtake".equals(act)) && Game.clutchPhase()) {
            i.clutchK = 1;
            return;
        }
        switch (act) {
            case "throttle":
                i.thrK = 1;
                break;
            case "brake":
                i.brkK = 1;
                break;
            case "left":
                i.left = 1;
                break;
            case "right":
                i.right = 1;
                break;
            case "overtake":
                i.ot = 1;
                break;
            default:
                break;
        }
        if (e.isRepeat()) return;
        if (Game.paused() && ("reset".equals(act) || "pitLim".equals(act) || "pitTyre".equals(act) || "overtake".equals(act) || "aero".equals(act) || act.startsWith("shift") || act.startsWith("ers"))) return; // 暫停中按到 R 不會把車停下來重置，也不換檔、不換電能
        switch (act) {
            case "aero":
                Game.pressAero(i);
                break;
            case "shiftUp":
                if ("manual".equals(Settings.a("gearbox"))) i.shiftReq = 1;
                else Game.toast("自動變速中 · 到設定切換手動");
                break;
            case "shiftDown":
                if ("manual".equals(Settings.a("gearbox"))) i.shiftReq = -1;
                break;
            case "ersUp":
                Game.cycleMode(1);
                break;
            case "ersDown":
                Game.cycleMode(-1);
                break;
            case "overtake":
                Game.toggleOT();
                break;
            case "camera":
                Game.cycleCam();
                break;
            case "lookBack":
                LookBack.press(0);
                break;
            case "pitLim":
                Game.toggleLimiter();
                break;
            case "pitTyre":
                Game.cyclePitTyre();
                break;
            case "line":
                com.grid2026.ui.Screens.cycleLine();
                break;
            case "reset":
                if (Game.session.race.raceT > 0) Game.resetPlayer();
                break;
            case "mute":
                Game.toggleMute();
                break;
            case "pause":
                releasePads();
                Game.pause(!Game.paused());
                break;
            default:
                break;
        }
    }

    private static void keyUp(Dom.Ev e) {
        String act = Settings.KEYMAP.get(e.getCode());
        if (act == null) return;
        RaceSession.Input i = in();
        if ("aero".equals(act) || "overtake".equals(act)) i.clutchK = 0;
        switch (act) {
            case "throttle":
                i.thrK = 0;
                break;
            case "brake":
                i.brkK = 0;
                break;
            case "left":
                i.left = 0;
                break;
            case "right":
                i.right = 0;
                break;
            case "overtake":
                i.ot = 0;
                break;
            case "lookBack":
                LookBack.release(0);
                break;
            default:
                break;
        }
    }

    // ================= 觸控 =================
    /** 一個控制項只跟著一根手指（原 pad）。 */
    static final class TPad {
        final Dom.El el;
        final Dom.Handler move;
        final Runnable end;
        final double leave;
        TPad sib;
        /** 滑到旁邊那一顆的判斷：true = 比較靠近哪一顆（轉向鍵），false = 要真的滑到上面（踏板）。 */
        boolean near;
        /** 有沒有手指按著。不能用 id 的正負判斷：iPhone、iPad 的 Safari 會給負的 pointerId。 */
        boolean held;
        int id;

        TPad(Dom.El el, Dom.Handler move, Runnable end, double leave) {
            this.el = el;
            this.move = move;
            this.end = end;
            this.leave = leave;
            Dom.on(el, "pointerdown", e -> {
                if (TouchEdit.on) return;
                e.preventDefault();
                take(e);
            }, false);
            Dom.on(el, "pointermove", e -> {
                if (TouchEdit.on || !held || e.getPointerId() != id) return;
                if (sib != null && !sib.held && (near ? sib.dist(e) + 4 < dist(e) : Dom.hit(sib.el, e.getClientX(), e.getClientY(), 0))) {
                    fin();
                    sib.take(e);
                    return;
                }
                if (leave > 0 && !Dom.hit(el, e.getClientX(), e.getClientY(), leave)) {
                    fin();
                    return;
                }
                move.handle(e);
            }, false);
            Dom.Handler endH = e -> {
                if (held && e.getPointerId() == id) fin();
            };
            Dom.on(el, "pointerup pointercancel lostpointercapture", endH, false);
            Dom.onCapture(Dom.window(), "pointerup pointercancel", endH, true);
            pads.add(this);
        }

        /** 手指離控制項的外框多遠（像素；在裡面是 0）。 */
        double dist(Dom.Ev e) {
            Dom.Rect r = el.getBoundingClientRect();
            double dx = Math.max(0, Math.max(r.getLeft() - e.getClientX(), e.getClientX() - r.getRight()));
            double dy = Math.max(0, Math.max(r.getTop() - e.getClientY(), e.getClientY() - r.getBottom()));
            return Math.sqrt(dx * dx + dy * dy);
        }

        void take(Dom.Ev e) {
            int pid = e.getPointerId();
            if (held) {
                if (id == pid) { // 同一根手指重複送來的 pointerdown
                    move.handle(e);
                    return;
                }
                // 3.3.1：舊的手指漏收 pointerup／pointercancel（iPad 邊緣手勢、系統彈窗……）：先放開舊的，再接新的手指，
                // 不然一直算按著，之後的按壓都被忽略，按鈕卡在按下的狀態
                fin();
            }
            held = true;
            id = pid;
            Dom.capturePointer(el, id);
            el.getClassList().add("on");
            move.handle(e);
        }

        void fin() {
            if (!held) return;
            held = false;
            Dom.releasePointer(el, id);
            el.getClassList().remove("on");
            end.run();
        }
    }

    /** 轉向（方向盤、左右鍵）的觸控範圍比看得到的外框大這麼多（像素）；靠螢幕邊緣的那一側更大，因為外面沒有別的東西。 */
    private static final double REACH = 48, REACH_EDGE = 110;

    /** 手指落在轉向控制項旁邊的空地：當成按到最近的那一個。按到別的按鈕時照那個按鈕的。 */
    private static void nearSteer(Dom.Ev e, TPad... steer) {
        if (TouchEdit.on || !Game.inRace() || Game.paused() || Tilt.live() || "mouse".equals(e.getPointerType()) || Dom.closest(e.getTarget(), "#gl") == null) return;
        double x = e.getClientX(), y = e.getClientY(), w = Dom.width();
        TPad best = null;
        double bd = 1e9;
        for (TPad p : steer) {
            if (!Dom.shown(p.el)) continue;
            Dom.Rect r = p.el.getBoundingClientRect();
            boolean leftSide = r.getLeft() + r.getRight() < w;
            double ml = leftSide ? REACH_EDGE : REACH, mr = leftSide ? REACH : REACH_EDGE;
            if (x < r.getLeft() - ml || x > r.getRight() + mr || y < r.getTop() - REACH || y > r.getBottom() + REACH_EDGE) continue;
            double d = p.dist(e);
            if (d < bd) {
                bd = d;
                best = p;
            }
        }
        if (best == null) return;
        e.preventDefault();
        best.take(e);
    }

    /** 左右鍵按著沒有、最後按的是哪一顆：兩根手指同時按著時照最後按的，放開後回到還按著的那一顆。 */
    private static final boolean[] key = new boolean[2];
    private static int keyLast;

    private static void steerKey(int k, boolean on) {
        if (on && !key[k]) keyLast = k;
        key[k] = on;
        in().tL = key[0] && (!key[1] || keyLast == 0) ? 1 : 0;
        in().tR = key[1] && (!key[0] || keyLast == 1) ? 1 : 0;
    }

    /** 放開所有觸控控制項（原 releasePads）。 */
    public static void releasePads() {
        for (TPad p : pads) p.fin();
    }

    /** 失焦、切到背景、換方向：觸控控制項、鍵盤與觸控的向後看全部放開（3.3.1）。 */
    public static void releaseAll() {
        LookBack.releaseAll();
        releasePads();
        downs.clear();
        for (Dom.El el : taps) el.getClassList().remove("on");
    }

    /** 螢幕上已經沒有手指：觸控的控制項與向後看放開（鍵盤按著的不動；3.3.1）。 */
    private static void releaseNoFinger() {
        downs.clear();
        releasePads();
        LookBack.release(1);
        for (Dom.El el : taps) el.getClassList().remove("on");
    }

    /** 按下中的觸控 pointer（不含滑鼠；3.3.1 的保險用）。 */
    private static final java.util.List<Integer> downs = new java.util.ArrayList<>();
    /** 一般按鈕（升降檔、X、OT、視角）：放開保險時一起把亮著的樣式拿掉。 */
    private static final java.util.List<Dom.El> taps = new java.util.ArrayList<>();
    private static double lastW;

    private static double clamp(double v, double a, double b) {
        return v < a ? a : v > b ? b : v;
    }

    private static double lerp(double a, double b, double t) {
        return a + (b - a) * t;
    }

    /** 踏板的力道：按的位置越高越用力（0.2–1；原 pedalVal）。 */
    private static double pedalVal(Dom.El el, Dom.Ev e) {
        Dom.Rect r = el.getBoundingClientRect();
        return clamp(0.2 + 0.8 * (r.getBottom() - e.getClientY()) / r.getHeight(), 0.2, 1);
    }

    private static void tap(String id, Runnable down) {
        Dom.El el = Dom.byId(id);
        if (el == null) return;
        taps.add(el);
        Dom.on(el, "pointerdown", e -> {
            if (TouchEdit.on) return;
            e.preventDefault();
            el.getClassList().add("on");
            Game.buzz(8);
            down.run();
        }, false);
        Dom.on(el, "pointerup pointercancel pointerleave", e -> {
            if (!TouchEdit.on) el.getClassList().remove("on");
        }, false);
    }

    private static TPad clutchPad;
    /** 燈滅後最多等幾秒：螢幕上的離合器還按著就自動放開。比自己放開慢很多，占不到便宜，但車子不會一直停在起跑格。 */
    private static final double CLUTCH_MAX = 1;

    /** 起步階段每格：燈滅太久還按著螢幕上的離合器，就幫玩家放開。 */
    public static void tickClutch(double raceT) {
        if (raceT > CLUTCH_MAX && clutchPad.held) clutchPad.fin();
    }

    /** 觸控方向盤正被握著（3.3.1：電腦帶跑時的接手判斷）。 */
    public static boolean wheelHeld() {
        return wHeld;
    }

    /** 方向盤可轉的最大角度（弧度）。 */
    static double wheelLock() {
        double v = Settings.an("wheelLock");
        return (v == 0 || Double.isNaN(v) ? 120 : v) * Math.PI / 180;
    }

    public static String steerMode() {
        String m = Settings.a("steerMode");
        return m == null || m.isEmpty() || "tilt".equals(m) && !Tilt.live() ? "drag" : m; // 收不到傾斜資料時照左右滑動
    }

    private static void touch() {
        Dom.El thr = Dom.byId("tThr"), brk = Dom.byId("tBrake");
        TPad pThr = new TPad(thr, e -> {
            in().thrT = pedalVal(thr, e);
            Dom.child(thr, 0).getStyle().setProperty("height", in().thrT * 100 + "%");
        }, () -> {
            in().thrT = 0;
            Dom.child(thr, 0).getStyle().setProperty("height", "0");
        }, 48);
        TPad pBrk = new TPad(brk, e -> {
            in().brkT = pedalVal(brk, e);
            Dom.child(brk, 0).getStyle().setProperty("height", in().brkT * 100 + "%");
        }, () -> {
            in().brkT = 0;
            Dom.child(brk, 0).getStyle().setProperty("height", "0");
        }, 48);
        pThr.sib = pBrk;
        pBrk.sib = pThr;
        clutchPad = new TPad(Dom.byId("tClutch"), e -> in().clutchT = 1, () -> in().clutchT = 0, 0);
        // 方向盤：在任何地方抓住，繞中心轉；放開回正
        Dom.El wheel = Dom.byId("tWheel");
        Dom.El svg = Dom.byId("wheelSvg");
        if (svg != null) svg.setInnerHTML(WHEEL_SVG);
        TPad pWheel = new TPad(wheel, e -> {
            String m = steerMode();
            if ("tilt".equals(m)) return; // 畫面上的方向盤只顯示角度
            Dom.Rect r = wheel.getBoundingClientRect();
            double L = wheelLock();
            if ("buttons".equals(m)) {
                boolean left = e.getClientX() < r.getLeft() + r.getWidth() / 2;
                in().tL = left ? 1 : 0;
                in().tR = left ? 0 : 1;
                wheelBtnRender();
                return;
            }
            if ("rotate".equals(m)) {
                double dx = e.getClientX() - (r.getLeft() + r.getWidth() / 2), dy = e.getClientY() - (r.getTop() + r.getHeight() / 2);
                if (Math.sqrt(dx * dx + dy * dy) < r.getWidth() * 0.09) return;
                double a = Math.atan2(dy, dx);
                if (!wHeld) {
                    wHeld = true;
                    wPrev = a;
                    wTgt = wAng;
                }
                double d = a - wPrev;
                if (d > Math.PI) d -= 2 * Math.PI;
                if (d < -Math.PI) d += 2 * Math.PI;
                wPrev = a;
                wTgt = clamp(wTgt + d, -L, L);
                return;
            }
            if (!wHeld) {
                wHeld = true;
                wX = e.getClientX();
                wTgt = wAng;
            }
            wTgt = clamp(wTgt + (e.getClientX() - wX) / (r.getWidth() * 0.42) * L, -L, L);
            wX = e.getClientX();
        }, () -> {
            wHeld = false;
            in().tL = in().tR = 0;
            wheelBtnRender();
        }, 0);
        // 左右兩顆轉向鍵：手指從一顆滑到另一顆直接換過去
        TPad sl = new TPad(Dom.byId("tLeft"), e -> steerKey(0, true), () -> steerKey(0, false), 0);
        TPad sr = new TPad(Dom.byId("tRight"), e -> steerKey(1, true), () -> steerKey(1, false), 0);
        sl.sib = sr;
        sr.sib = sl;
        sl.near = sr.near = true;
        Dom.on(Dom.document(), "pointerdown", e -> nearSteer(e, pWheel, sl, sr), false);
        tap("tUp", () -> in().shiftReq = 1);
        tap("tDn", () -> in().shiftReq = -1);
        tap("tX", () -> Game.pressAero(in()));
        tap("tOT", Game::toggleOT);
        tap("tCam", Game::cycleCam);
        tap("tLim", Game::toggleLimiter);
        // 向後看：按住型的觸控鈕，手指滑出按鈕 24 px、多指、取消、失焦都會放開
        {
            Dom.El tb = Dom.byId("tBack");
            final boolean[] dn = {false};
            if (tb != null) new TPad(tb, e -> {
                if (dn[0]) return;
                dn[0] = true;
                Game.buzz(8);
                LookBack.press(1);
            }, () -> {
                dn[0] = false;
                LookBack.release(1);
            }, 24);
        }
        Dom.El tm = Dom.byId("tMode");
        if (tm != null) Dom.on(tm, "pointerdown", e -> {
            if (TouchEdit.on) return;
            e.preventDefault();
            Dom.El b = Dom.closest(e.getTarget(), "b");
            if (b != null) {
                double m = Dom.dataNum(b, "m");
                if (!Double.isNaN(m)) Game.setMode((int) m);
            }
        }, false);
        applySteerMode();
    }

    private static void wheelBtnRender() {
        Dom.byId("tLeft").getClassList().toggle("on", in().tL != 0);
        Dom.byId("tRight").getClassList().toggle("on", in().tR != 0);
    }

    /** 方向盤上方的死區黃弧（原 drawDz）。 */
    public static void drawDz() {
        double d = Settings.an("dead");
        if (Double.isNaN(d)) d = 10;
        double a = d / 100 * (wheelLock() * 180 / Math.PI) * Math.PI / 180, x = 96 * Math.sin(a), y = 100 - 96 * Math.cos(a);
        Dom.El arc = Dom.byId("dzArc");
        if (arc != null) arc.setAttribute("d", a < 0.005 ? "" : "M " + Js.fixed(100 - x, 1) + " " + Js.fixed(y, 1) + " A 96 96 0 0 1 " + Js.fixed(100 + x, 1) + " " + Js.fixed(y, 1));
    }

    /** 方向盤三種模式：按鈕模式顯示左右兩顆鍵，滑動／轉動模式顯示方向盤（原 applySteerMode）。 */
    public static void applySteerMode() {
        Tilt.sync();
        boolean btn = "buttons".equals(steerMode());
        Dom.El wb = Dom.byId("wheelBtns");
        if (wb != null) wb.setHidden(true);
        Dom.byId("tWheel").setHidden(btn);
        Dom.byId("tLeft").setHidden(!btn);
        Dom.byId("tRight").setHidden(!btn);
        wAng = wTgt = 0;
        wHeld = false;
        in().tL = in().tR = 0;
        wheelBtnRender();
    }

    /** 方向盤每格：握著時有阻尼與轉速上限地追目標，放開時回正（原 tickWheel）。 */
    public static void tickWheel(double dt, double speed) {
        if (com.grid2026.input.Pad.active()) {
            if (Game.session != null) Game.session.core.tiltIn = false;
            return;
        } // 用手把時轉向由手把決定（觸控方向盤收著）
        double L = wheelLock(), v = Math.abs(speed), hs = clamp((v * 3.6 - 80) / 220, 0, 1);
        double W = Settings.an("weight");
        if (W == 0 || Double.isNaN(W)) W = 1;
        double tilt = Tilt.tick(dt);
        boolean tl = !Double.isNaN(tilt);
        if (Game.session != null) Game.session.core.tiltIn = tl;
        if (tl != tiltShown) {
            tiltShown = tl;
            Dom.byId("tWheel").getClassList().toggle("tilt", tl);
        }
        if (tl) {
            wHeld = false;
            wTgt = tilt * L;
        }
        if (wHeld || tl) {
            double maxW = lerp(9, 4.2, hs) / W * L / 2.094;
            wAng += clamp((wTgt - wAng) * Math.min(1, dt * lerp(22, 12, hs) / W), -maxW * dt, maxW * dt);
        } else if (wAng != 0) {
            wAng *= Math.exp(-dt * (2.2 + 7.5 * clamp(v / 60, 0, 1)) / W);
            if (Math.abs(wAng) < 0.012) wAng = 0;
            wTgt = wAng;
        }
        boolean on = wHeld || tl || wAng != 0;
        RaceSession.Input i = in();
        if (on || i.steerTOn) {
            i.steerTOn = on;
            i.steerT = -wAng / L;
            Dom.El svg = Dom.byId("wheelSvg");
            if (svg != null) svg.getStyle().setProperty("transform", "rotate(" + com.grid2026.bridge.Js.fixed(wAng, 4) + "rad)");
        }
    }

    /** 經典 F1 方向盤圖形（viewBox 200×200，原 WHEEL_SVG）。 */
    static final String WHEEL_SVG = "<circle cx=\"100\" cy=\"100\" r=\"96\" fill=\"none\" stroke=\"rgba(232,237,243,.28)\" stroke-width=\"2\" stroke-dasharray=\"3 9\"/>\n"
            + "<path d=\"M30 78 Q30 52 56 52 L144 52 Q170 52 170 78 L170 132 Q170 150 152 150 L138 150 Q128 150 126 138 L124 126 L76 126 L74 138 Q72 150 62 150 L48 150 Q30 150 30 132 Z\" fill=\"rgba(26,35,48,.94)\" stroke=\"rgba(232,237,243,.6)\" stroke-width=\"2\"/>\n"
            + "<rect x=\"74\" y=\"66\" width=\"52\" height=\"34\" rx=\"4\" fill=\"#0b1016\" stroke=\"#3a4757\"/>\n"
            + "<rect x=\"94\" y=\"45\" width=\"12\" height=\"11\" rx=\"2\" fill=\"#f2b33d\"/>\n"
            + "<circle cx=\"50\" cy=\"76\" r=\"5\" fill=\"#35d873\"/><circle cx=\"150\" cy=\"76\" r=\"5\" fill=\"#ff4141\"/>\n"
            + "<circle cx=\"62\" cy=\"92\" r=\"4\" fill=\"#8794a3\"/><circle cx=\"138\" cy=\"92\" r=\"4\" fill=\"#8794a3\"/>\n"
            + "<rect x=\"34\" y=\"102\" width=\"14\" height=\"42\" rx=\"6\" fill=\"rgba(232,237,243,.2)\"/>\n"
            + "<rect x=\"152\" y=\"102\" width=\"14\" height=\"42\" rx=\"6\" fill=\"rgba(232,237,243,.2)\"/>";
}
