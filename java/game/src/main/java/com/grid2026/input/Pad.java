package com.grid2026.input;

import com.grid2026.audio.Engine;
import com.grid2026.bridge.Dom;
import com.grid2026.bridge.Js;
import com.grid2026.bridge.Pads;
import com.grid2026.car.CarState;
import com.grid2026.race.RaceSession;
import com.grid2026.save.Settings;
import com.grid2026.ui.Game;
import com.grid2026.ui.PadNav;
import com.grid2026.ui.Tutorial;
import com.grid2026.util.JsMath;
import org.teavm.jso.JSObject;

/**
 * 手把（4.0.0-alpha.5）：Gamepad API 的「standard」配置（Xbox、PlayStation 等），其他配置可以手動指定。
 *
 * <ul>
 *   <li>比賽中：搖桿與扳機走原本的類比路徑（{@code steerT}、{@code thrT}、{@code brkT}），死區、曲線、靈敏度用手把自己的，
 *       核心看到 {@code padIn} 就不再套一次觸控的死區；數位按鍵看「剛按下」。</li>
 *   <li>選單、暫停、結算、頒獎：交給 {@link PadNav}。</li>
 *   <li>換畫面時還按著的按鍵要放開後才算新的一次（{@link #blk}），不會一確認就誤觸比賽裡的功能。</li>
 *   <li>最後用過的裝置生效（{@link #dev}）；用手把時觸控按鍵收起來，碰螢幕或按鍵盤就換回去。</li>
 *   <li>斷線：輸入立刻歸零，比賽中自動暫停並提示。沒有手把時 {@link #any} 是 false，每格只多一個判斷。</li>
 *   <li>好幾支手把（4.0.0-alpha.7）：一次只用一支（{@link #idx}）。正在用手把開車時不會換；其他時候，按下另一支手把的任一按鍵才換過去，
 *       或在設定的「手把」分頁選。正在用的那支不見了，一律先停下來（{@link #lost}），不會自己改用另一支。</li>
 * </ul>
 */
public final class Pad {
    private Pad() {
    }

    public static final int KEY = 0, TOUCH = 1, PAD = 2;

    /** 可以指定的功能：代號、名稱、預設（bN 按鍵、aN 搖桿軸；standard 配置）。 */
    public static final String[][] ACTS = {{"steer", "轉向", "a0"}, {"throttle", "油門", "b7"}, {"brake", "煞車", "b6"}, {"shiftUp", "升檔", "b5"}, {"shiftDown", "降檔", "b4"},
            {"aero", "直道模式 X / Z", "b0"}, {"overtake", "Overtake 超車模式", "b1"}, {"lookBack", "向後看", "b2"}, {"camera", "切換視角", "b3"}, {"ersUp", "電能模式 往上", "b12"},
            {"ersDown", "電能模式 往下", "b13"}, {"line", "賽車線切換", "b14"}, {"clutch", "離合器（起步用，按住）", "b15"}, {"pause", "暫停", "b9"}, {"reset", "回到賽道（按住 0.5 秒）", "b8"},
            {"pitLim", "維修道限速器（手動時）", "b11"}, {"pitTyre", "下次進站的輪胎（會變天時）", "b10"}};
    private static final int N = ACTS.length, STEER = 0, THR = 1, BRK = 2, UP = 3, DOWN = 4, AERO = 5, OT = 6, BACK = 7, CAM = 8, ERSU = 9, ERSD = 10, LINE = 11, CLUTCH = 12, PAUSE = 13, RESET = 14, LIM = 15, TYRE = 16;

    /** 有正在用的手把。 */
    public static boolean on;
    /** 有任何一支手把連接著（正在用的那支斷線後，別支可能還在）。 */
    public static boolean any;
    /** 目前使用的裝置。 */
    public static int dev = KEY;
    private static int idx = -1;
    /** 連接了幾支；每一支上一格按著的按鍵（−1 = 還沒看過）、這一格的。 */
    private static int count;
    private static final int[] mask = new int[Pads.MAX], now = new int[Pads.MAX];
    /** 目前這支真的動過（剛插上、還沒碰過的不算）。 */
    private static boolean used;
    /** 這一格與上一格的原始資料、還沒放開不算數的按鍵。 */
    public static final float[] raw = new float[Pads.LEN];
    private static final float[] prev = new float[Pads.LEN], seen = new float[Pads.LEN];
    private static final boolean[] blk = new boolean[Pads.BT], ana = new boolean[Pads.BT];
    private static boolean driving, supported, rumbleOk, fresh;
    private static double resetT, rumT, hitT, absPh;
    private static boolean resetDone;
    /** 比賽中斷線了，還沒繼續。 */
    private static boolean gone;

    /** 一個功能的對應：按鍵或軸；軸當成扳機用時 rest → end 是 0 → 1，當成轉向用時 inv 反向。 */
    private static final class Bind {
        boolean axis, inv, ok;
        /** 十字鍵用一個軸回報的手把：值要剛好在那個位置。 */
        boolean hat;
        int i;
        double rest = Double.NaN, end = 1;
    }

    private static final Bind[] MAP = new Bind[N];
    private static final boolean[] was = new boolean[N];
    /** 離合器：放開過才能再按（燈滅時比賽會把它歸零，和觸控一樣要重新按）。 */
    private static boolean clArm;
    private static double dead, sens, curve, thrDead, brkDead, vib;

    // ================= 啟動、連接 =================
    /** 啟動時一次。 */
    public static void install() {
        dev = Dom.coarse() || "on".equals(Settings.a("touch")) ? TOUCH : KEY;
        load();
        java.util.Arrays.fill(mask, -1);
        supported = Pads.listen(Pad::plug, Pad::unplug);
    }

    public static boolean supported() {
        return supported;
    }

    /** 正在用手把。 */
    public static boolean active() {
        return on && dev == PAD;
    }

    public static String name() {
        return on ? Pads.name(idx) : "";
    }

    /** 第 i 支手把的名稱，去掉後面括號裡的廠商代碼。 */
    public static String shortName(int i) {
        String n = Pads.name(i);
        int c = n.indexOf(" (");
        return n.isEmpty() ? "手把" : c > 0 ? n.substring(0, c) : n;
    }

    public static boolean standard() {
        return raw[42] != 0;
    }

    public static boolean canRumble() {
        return on && rumbleOk;
    }

    /** 正在用手把開車（暫停、選單、設定、觸控編輯都不算）。 */
    private static boolean busy() {
        return on && dev == PAD && Game.inRace() && !Game.paused() && !TouchEdit.on;
    }

    /** 重新數一次連接了幾支；數量變了就更新設定分頁。 */
    private static void recount() {
        int n = Pads.scan(now);
        for (int i = 0; i < Pads.MAX; i++) if (now[i] < 0) mask[i] = -1;
        any = n > 0;
        if (n == count) return;
        count = n;
        com.grid2026.ui.PadTab.changed();
    }

    private static boolean there(int i) {
        return i >= 0 && i < Pads.MAX && now[i] >= 0;
    }

    /** 有手把接上（瀏覽器的事件）。 */
    private static void plug(int i) {
        recount();
        if (idx >= 0 && i != idx && !there(idx)) lost(); // 正在用的那支其實已經不在了
        if (idx < 0 || i == idx) { // 第一支，或同一支重新連接（編號可能不同）
            adopt(i, false);
            return;
        }
        // 已經有一支在用：新的這支要按下按鍵才換過去；開車中完全不換
        if (busy()) Game.toast("偵測到另一支手把，可在暫停或設定中切換", 3.5);
        else if (Game.inRace() && Game.paused() && !gone) notice("偵測到另一支手把：按它的任一按鍵就換成它");
    }

    /** 改用第 i 支手把；press = 是按了它的按鍵才換的（裝置也一起換成手把）。 */
    private static void adopt(int i, boolean press) {
        boolean other = idx >= 0 && i != idx;
        if (other) zero();
        int got = Pads.poll(i, raw); // 先讀一次，才知道是不是標準配置
        if (got != i) return; // 事件到了，手把又不見了：下一格再處理
        idx = i;
        on = any = true;
        fresh = true;
        clArm = true;
        used = press;
        rumbleOk = Pads.canRumble(idx);
        java.util.Arrays.fill(ana, false);
        java.util.Arrays.fill(blk, true); // 連接（或換過來）的那一下不算
        load();
        if (press || gone) use(PAD); // 斷線後接回來：下一次按鍵就直接算數
        if (gone) notice(press ? "已換成這支手把：按 " + btn(0) + " 或「繼續比賽」接著跑" : "手把已重新連接：按 " + btn(0) + " 或「繼續比賽」接著跑");
        else if (press && other) {
            if (Game.inRace() && Game.paused()) notice("已換成手把 " + (idx + 1) + "「" + shortName(idx) + "」");
            else Game.toast("已換成手把 " + (idx + 1) + "「" + shortName(idx) + "」", 2);
        }
        com.grid2026.ui.PadTab.changed();
    }

    private static void unplug(int i) {
        if (i >= 0 && i < Pads.MAX) mask[i] = -1;
        recount();
        if (i == idx) lost();
    }

    /** 設定分頁：連接著的手把編號。 */
    public static int[] list() {
        int n = 0;
        for (int i = 0; i < Pads.MAX; i++) if (now[i] >= 0) n++;
        int[] r = new int[n];
        for (int i = 0, k = 0; i < Pads.MAX; i++) if (now[i] >= 0) r[k++] = i;
        return r;
    }

    public static int current() {
        return idx;
    }

    /** 設定分頁：選要用哪一支。 */
    public static void choose(int i) {
        recount();
        if (i == idx || !there(i)) return;
        mask[i] = now[i];
        adopt(i, false);
        used = true;
    }

    /** 另一支手把剛按下按鍵：傳回它的編號（沒有是 −1）。 */
    private static int pressed() {
        recount();
        int r = -1;
        for (int i = 0; i < Pads.MAX; i++) {
            int n = now[i], p = mask[i];
            mask[i] = n;
            // 第一次看到就按著的，只有在目前這支還沒動過時才算（瀏覽器要按一下才交出手把，兩支會同時出現）
            if (n > 0 && i != idx && r < 0 && (p >= 0 ? (n & ~p) != 0 : !used)) r = i;
        }
        return r;
    }

    /** 正在用的手把不見了：輸入歸零；正在用它開車就暫停。還插著的別支不會自己接手，要按它的按鍵。 */
    private static void lost() {
        boolean using = dev == PAD;
        recount();
        java.util.Arrays.fill(raw, 0);
        java.util.Arrays.fill(prev, 0);
        zero();
        on = false;
        idx = -1;
        used = true;
        driving = false;
        if (using) {
            boolean race = Game.inRace();
            use(KEY);
            if (race) {
                gone = true;
                if (!Game.paused()) Game.pause(true);
                notice("手把已斷線，比賽已暫停。" + (count > 0 ? "按另一支手把的任一按鍵就能用它繼續；也可以重新連接，或改用鍵盤、觸控" : "重新連接後按一下手把，就可以繼續；也可以改用鍵盤或觸控"));
            }
        }
        com.grid2026.ui.PadTab.changed();
    }

    /** 暫停選單上方的提示（null = 收起來）。 */
    private static void notice(String s) {
        Dom.El e = Dom.byId("padGone");
        if (e == null) return;
        e.setHidden(s == null);
        if (s != null) e.setTextContent(s);
    }

    /** 比賽繼續（暫停結束）：斷線提示收起來。 */
    public static void resumed() {
        gone = false;
        notice(null);
    }

    // ================= 設定 =================
    /** 這支手把用的對應表：standard 一份、其他配置另外一份。 */
    private static String mapKey() {
        return on && !standard() ? "padMapX" : "padMap";
    }

    /** 目前的對應（"" = 沒有指定）。 */
    public static String bindOf(int a) {
        JSObject m = Js.get(Settings.assist(), mapKey());
        if (m != null && !Js.isNull(m) && Js.has(m, ACTS[a][0])) {
            String s = Js.str(m, ACTS[a][0]);
            return s == null ? "" : s;
        }
        if (a >= LIM && m != null && !Js.isNull(m)) // 後來新增的：預設的鍵已經給了別的功能，就先不設定
            for (int k = 0; k < a; k++) if (ACTS[a][2].equals(Js.has(m, ACTS[k][0]) ? Js.str(m, ACTS[k][0]) : null)) return "";
        return ACTS[a][2];
    }

    public static void setBind(int a, String v) {
        JSObject m = Js.get(Settings.assist(), mapKey());
        if (m == null || Js.isNull(m) || !Js.isPlainObject(m)) {
            m = Js.obj();
            Js.set(Settings.assist(), mapKey(), m);
        }
        Js.set(m, ACTS[a][0], v);
        load();
    }

    public static void resetBinds() {
        Js.set(Settings.assist(), mapKey(), Js.obj());
        load();
    }

    public static double opt(String k, double d) {
        double v = Settings.an(k);
        return Double.isNaN(v) ? d : v;
    }

    /** 讀設定（改了設定、換手把時）。 */
    public static void load() {
        for (int a = 0; a < N; a++) MAP[a] = parse(bindOf(a));
        dead = opt("padDead", 8) / 100;
        sens = opt("padSens", 1);
        curve = opt("padCurve", 45) / 100;
        thrDead = opt("padThr", 4) / 100;
        brkDead = opt("padBrk", 4) / 100;
        String v = Settings.a("padVib");
        vib = "off".equals(v) ? 0 : "weak".equals(v) ? 0.45 : 1;
    }

    private static Bind parse(String s) {
        Bind b = new Bind();
        if (s == null || s.length() < 2) return b;
        if (s.charAt(0) == '-') {
            b.inv = true;
            s = s.substring(1);
        }
        String[] f = com.grid2026.util.Str.split(s.substring(1), ':');
        double i = JsMath.parse(f[0]);
        b.axis = s.charAt(0) == 'a';
        if (!(i >= 0 && i < (b.axis ? Pads.AX : Pads.BT))) return b;
        b.i = (int) i;
        if (f.length == 3) {
            b.rest = JsMath.parse(f[1]);
            b.end = JsMath.parse(f[2]);
            b.hat = Math.abs(b.rest) > 1.05;
        }
        b.ok = true;
        return b;
    }

    // ================= 裝置 =================
    /** 剛用過哪一種裝置（鍵盤、觸控、手把）：換了就更新畫面。 */
    public static void use(int d) {
        if (d == dev) return;
        if (dev == PAD) zero();
        dev = d;
        if (d == PAD) {
            Controls.releasePads();
            Engine.wake();
        }
        Dom.body().getClassList().toggle("padOn", d == PAD);
        Game.applyTouchVisibility();
        Tutorial.refresh();
        com.grid2026.ui.Guide.refresh();
        com.grid2026.ui.Hud.hintsChanged();
        if (d != PAD) PadNav.clear();
    }

    /** 用鍵盤（mapped = 比賽用的鍵）或碰到螢幕／滑鼠：換回那個裝置。 */
    public static void other(boolean touch) {
        // 手把正按著油門、煞車或打著方向：手指或滑鼠只是擦到，不換（不然油門會斷掉）；手把放著不動時才換回去
        if (busy() && (val(THR) > 0.3 || val(BRK) > 0.3 || Math.abs(val(STEER)) > 0.3)) return;
        use(touch ? TOUCH : KEY);
    }

    /** 按了鍵盤（act = 比賽用的功能，沒有是 null）。用手把開車時，和開車無關的鍵（換視角、靜音、音量鍵……）不換裝置，不然按著的油門會斷掉。 */
    public static void key(String act) {
        if (busy() && (act == null || "camera lookBack pitLim pitTyre line mute fullscreen ersUp ersDown".contains(act))) return;
        use(KEY);
    }

    /** 畫面上的提示要不要講觸控按鈕：觸控按鈕顯示著，而且不是正在用鍵盤或手把。 */
    public static boolean touchHints() {
        return Game.touchOn() && dev == TOUCH;
    }

    /** 手把的輸入全部放開（斷線、換裝置、暫停）。 */
    private static void zero() {
        LookBack.release(2);
        java.util.Arrays.fill(was, false);
        resetT = 0;
        RaceSession S = Game.session;
        if (S == null) return;
        RaceSession.Input in = S.input;
        in.thrT = in.brkT = in.steerT = in.clutchT = 0;
        in.steerTOn = false;
        S.core.padIn = false;
    }

    // ================= 每格 =================
    /** 每格（畫面迴圈一開始，有手把時才呼叫）。 */
    public static void frame(double dt) {
        if (idx >= 0) {
            System.arraycopy(raw, 0, prev, 0, raw.length);
            if (Pads.poll(idx, raw) != idx) { // 讀到別支（或一支都沒有）：這一支不見了
                lost();
                return;
            }
        }
        if (count > 1 || idx < 0) {
            int k = pressed();
            if (k >= 0 && !busy() && !com.grid2026.ui.PadTab.waiting()) {
                adopt(k, true);
                return;
            }
        }
        if (idx < 0) return;
        boolean first = false;
        if (fresh) { // 第一次讀到：以現在的位置當作靜止（有些扳機放開時是 −1）
            fresh = false;
            load();
            System.arraycopy(raw, 0, prev, 0, raw.length);
            System.arraycopy(raw, 0, seen, 0, raw.length);
            com.grid2026.ui.PadTab.changed();
            // 瀏覽器要等玩家按下第一個按鍵才會回報手把，所以第一次讀到時常常正按著（例如油門）：直接算有在用。別種配置放開時也可能不是 0，不能這樣判斷
            if (standard()) for (int b = 0; b < Pads.BT; b++) first |= raw[8 + b] > 0.5;
        }
        for (int b = 0; b < Pads.BT; b++) {
            float v = raw[8 + b];
            if (v < 0.3) blk[b] = false;
            if (v > 0.02 && v < 0.98) ana[b] = true;
        }
        boolean mv = moved() || first;
        if (mv) used = true;
        // 4.0.0-alpha.81：開車中按了一下鍵盤（例如方向鍵），手把的扳機還一直按著：鍵盤放開後接回手把，不用先放開扳機再按
        boolean still = !mv && used && dev == KEY && driving && standard() && Game.driving() && (val(THR) > 0.5 || val(BRK) > 0.5) && keysUp(Game.session.input);
        backT = still ? backT + dt : 0;
        if (backT > 0.15) {
            backT = 0;
            mv = true;
        }
        if (mv && dev != PAD) {
            use(PAD);
            if (!driving) block(); // 選單裡的第一下只叫出外框，不直接確認
        }
        if (com.grid2026.ui.PadTab.frame(dt)) return; // 設定頁正在等新的按鍵
        boolean drive = Game.inRace() && !Game.paused() && !TouchEdit.on;
        if (drive != driving) {
            driving = drive;
            clArm |= drive && Game.session.race.raceT < 0; // 進到起跑格時已經按著的離合器直接算
            block();
            if (!drive && dev == PAD) zero();
        }
        if (dev != PAD) return;
        if (drive) drive(dt);
        else PadNav.tick(dt);
    }

    private static double backT;

    private static boolean keysUp(RaceSession.Input i) {
        return i.thrK + i.brkK + i.left + i.right + i.ot + i.clutchK == 0;
    }

    /** 現在按著的都要放開後才算新的一次。 */
    public static void block() {
        for (int b = 0; b < Pads.BT; b++) blk[b] = raw[8 + b] >= 0.3;
        for (int a = 0; a < N; a++) was[a] = false;
    }

    /** 這一格有沒有動手把（按下任何按鍵、搖桿離開原來的位置）。 */
    private static boolean moved() {
        boolean m = false;
        for (int b = 8; b < 8 + Pads.BT; b++) if (raw[b] > 0.5 && prev[b] <= 0.5) m = true;
        for (int a = 0; a < Pads.AX; a++) if (Math.abs(raw[a] - seen[a]) > 0.4) {
            seen[a] = raw[a];
            m = true;
        }
        return m;
    }

    /** 選單用：第 b 個按鍵剛按下（還沒放開過的不算）。 */
    public static boolean hit(int b) {
        return raw[8 + b] > 0.5 && prev[8 + b] <= 0.5 && !blk[b];
    }

    public static boolean held(int b) {
        return raw[8 + b] > 0.5 && !blk[b];
    }

    // ================= 開車 =================
    /** 功能 a 的值：按鍵 0–1；軸當扳機 0–1；轉向 −1..1（右正）。 */
    private static double val(int a) {
        Bind b = MAP[a];
        if (!b.ok) return 0;
        if (!b.axis) return blk[b.i] && a != CLUTCH && !(a <= BRK && (ana[b.i] || b.i == 6 || b.i == 7)) ? 0 : raw[8 + b.i]; // 類比扳機不用先放開；離合器也是，不然載入時就按好離合器和油門會變成搶跑
        double v = raw[b.i];
        if (a == STEER) return b.inv ? -v : v;
        if (Double.isNaN(b.rest)) return Math.abs(v);
        if (b.hat) return Math.abs(v - b.end) < 0.12 ? 1 : 0;
        return Math.max(0, Math.min(1, (v - b.rest) / (b.end - b.rest)));
    }

    /** 轉向的手感：中間的死區、兩端 3% 的餘裕、曲線（0 線性、1 柔和），車速越快中間越柔和。輸入與輸出都是 −1..1。 */
    public static double shape(double v, double dz, double cv, double sn, double kmh) {
        double a = Math.abs(v);
        if (a <= dz) return 0;
        double x = Math.min(1, (a - dz) / Math.max(0.05, 0.97 - dz)), hs = Math.max(0, Math.min(1, (kmh - 80) / 220));
        x = x * (1 - cv) + x * x * x * cv;
        x = Math.pow(x, 1 + 0.35 * hs) * sn;
        return Math.signum(v) * Math.min(1, x);
    }

    /** 扳機：死區以外重新從 0 開始，踩到底一定是 1。 */
    public static double pedal(double v, double dz) {
        return v <= dz ? 0 : Math.min(1, (v - dz) / Math.max(0.05, 0.99 - dz));
    }

    /** 換算後的轉向（右正）、油門、煞車：開車與設定頁的即時顯示共用。 */
    public static double steerOut(double kmh) {
        return shape(val(STEER), dead, curve, sens, kmh);
    }

    public static double thrOut() {
        return pedal(val(THR), thrDead);
    }

    public static double brkOut() {
        return pedal(val(BRK), brkDead);
    }

    /** 設定頁改震動強度時震一下。 */
    public static void test() {
        if (on && rumbleOk && vib > 0) Pads.rumble(idx, vib, vib, 250);
    }

    private static void drive(double dt) {
        RaceSession S = Game.session;
        RaceSession.Input in = S.input;
        CarState p = S.player.st;
        if (Tutorial.frozen()) { // 教學的說明卡
            if (hit(0)) Tutorial.next();
            in.thrT = in.brkT = 0;
            return;
        }
        S.core.padIn = true;
        in.steerTOn = true;
        in.steerT = -steerOut(Math.abs(p.v) * 3.6); // 核心是左正
        in.thrT = thrOut();
        in.brkT = brkOut();
        if (val(CLUTCH) <= 0.5) {
            clArm = true;
            in.clutchT = 0;
        } else if (clArm && Game.clutchPhase()) {
            clArm = false;
            in.clutchT = 1;
        }
        for (int a = UP; a < N; a++) {
            boolean d = val(a) > 0.5, edge = d && !was[a];
            if (a == BACK && d != was[a]) {
                if (d) LookBack.press(2);
                else LookBack.release(2);
            }
            was[a] = d;
            if (a == RESET) {
                if (!d) {
                    resetT = 0;
                    resetDone = false;
                } else if (!resetDone && (resetT += dt) >= 0.5) {
                    resetDone = true;
                    if (S.race.raceT > 0) Game.resetPlayer();
                } else if (edge) Game.toast("按住 " + label(RESET) + " 回到賽道");
                continue;
            }
            if (edge) press(a, in);
            if (!Game.inRace() || Game.paused()) return; // 暫停了：這一格到此為止
        }
        rumble(S, p, dt);
    }

    private static void press(int a, RaceSession.Input in) {
        switch (a) {
            case UP:
            case DOWN:
                if ("manual".equals(Settings.a("gearbox"))) in.shiftReq = a == UP ? 1 : -1;
                else if (a == UP) Game.toast("自動變速中 · 到設定切換手動");
                break;
            case AERO:
                Game.pressAero(in);
                break;
            case OT:
                Game.toggleOT();
                break;
            case CAM:
                Game.cycleCam();
                break;
            case ERSU:
                Game.cycleMode(1);
                break;
            case ERSD:
                Game.cycleMode(-1);
                break;
            case TYRE:
                Game.cyclePitTyre();
                break;
            case LIM:
                Game.toggleLimiter();
                break;
            case LINE:
                com.grid2026.ui.Screens.cycleLine();
                break;
            case PAUSE:
                Game.pause(true);
                break;
            default:
                break;
        }
    }

    /** 碰撞、撞牆：下一次震動用最強的。 */
    public static void bump() {
        if (active()) hitT = 0.22;
    }

    /** 震動：壓路緣石、出界、輪胎打滑、防鎖死介入、碰撞。每 0.1 秒送一次。 */
    private static void rumble(RaceSession S, CarState p, double dt) {
        if (vib == 0 || !rumbleOk) return;
        hitT = Math.max(0, hitT - dt);
        absPh += dt;
        if ((rumT -= dt) > 0) return;
        double s = 0, w = 0, ad = Math.abs(p.d), hw = S.T.hwAt(p.s), v = Math.abs(p.v);
        if (v > 6) {
            if (ad > hw + 1.4) {
                s = 0.3;
                w = 0.35;
            } else if (S.T.onKerb(p.s, p.d)) w = 0.55;
        }
        if (!Double.isNaN(p.wallT) && p.simT - p.wallT < 0.15) hitT = 0.15; // 撞牆
        if (p.lSpin > 0 || p.slide > 0.12) s = Math.max(s, 0.35);
        if (S.core.absOn) w = Math.max(w, ((int) (absPh * 10) & 1) == 0 ? 0.7 : 0.25);
        if (hitT > 0) s = w = 1;
        if (s + w <= 0) return;
        rumT = 0.1;
        Pads.rumble(idx, s * vib, w * vib, 130);
    }

    // ================= 按鍵名稱 =================
    private static final String[] XB = {"A", "B", "X", "Y", "LB", "RB", "LT", "RT", "View", "Menu", "LS", "RS", "十字鍵 ↑", "十字鍵 ↓", "十字鍵 ←", "十字鍵 →", "Xbox"},
            PS = {"✕", "○", "□", "△", "L1", "R1", "L2", "R2", "Share", "Options", "L3", "R3", "十字鍵 ↑", "十字鍵 ↓", "十字鍵 ←", "十字鍵 →", "PS"};

    private static boolean ps() {
        String n = name().toLowerCase();
        return n.contains("054c") || n.contains("dualsense") || n.contains("dualshock") || n.contains("playstation") || n.equals("wireless controller");
    }

    /** 第 b 個按鍵的名稱。 */
    public static String btn(int b) {
        if (on && !standard()) return "按鍵 " + b;
        String[] n = ps() ? PS : XB;
        return b < n.length ? n[b] : "按鍵 " + b;
    }

    /** 對應的文字（設定頁）。 */
    public static String text(String s) {
        Bind b = parse(s);
        if (!b.ok) return "未設定";
        if (!b.axis) return btn(b.i);
        String[] ax = {"左搖桿 左右", "左搖桿 上下", "右搖桿 左右", "右搖桿 上下"};
        String n = b.i < 4 && (!on || standard()) ? ax[b.i] : "軸 " + b.i;
        return n + (b.inv ? "（反向）" : "");
    }

    public static String label(int a) {
        return text(bindOf(a));
    }

    /** 鍵盤動作代號在手把上的提示（沒有對應的是 null）：左右轉都是轉向。 */
    public static String hint(String act) {
        String k = "left".equals(act) || "right".equals(act) ? "steer" : act;
        for (int a = 0; a < N; a++) if (ACTS[a][0].equals(k)) {
            String l = label(a);
            if (a != STEER) return l;
            int c = l.indexOf(' ');
            return (c > 0 && l.endsWith("左右") ? l.substring(0, c) : l) + ("left".equals(act) ? " ←" : " →");
        }
        return null;
    }

    /** 測試用：目前的裝置、送進比賽的輸入、選單選到的元素。 */
    public static String sim() {
        StringBuilder b = new StringBuilder("{\"on\":").append(on).append(",\"any\":").append(any).append(",\"idx\":").append(idx).append(",\"count\":").append(count).append(",\"dev\":").append(dev).append(",\"std\":").append(standard()).append(",\"sel\":\"").append(PadNav.selected()).append('"');
        RaceSession S = Game.session;
        if (S != null && S.player != null) {
            RaceSession.Input i = S.input;
            CarState p = S.player.st;
            b.append(",\"steerT\":").append(Js.fixed(i.steerT, 4)).append(",\"steerOn\":").append(i.steerTOn).append(",\"thrT\":").append(Js.fixed(i.thrT, 4)).append(",\"brkT\":").append(Js.fixed(i.brkT, 4)).append(",\"clutch\":").append(i.clutchT)
                    .append(",\"ot\":").append(i.otOn).append(",\"steer\":").append(Js.fixed(p.steer, 4)).append(",\"x\":").append(p.xmode).append(",\"mode\":").append(RaceSession.ersMode()).append(",\"line\":\"").append(Settings.a("line"))
                    .append("\",\"gear\":").append(p.gear).append(",\"kmh\":").append(Js.fixed(p.v * 3.6, 1)).append(",\"d\":").append(Js.fixed(p.d, 2)).append(",\"abs\":").append(S.core.absOn);
        }
        return b.append('}').toString();
    }
}
