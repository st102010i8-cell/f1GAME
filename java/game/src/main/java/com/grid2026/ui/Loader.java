package com.grid2026.ui;

import com.grid2026.bridge.Dom;
import com.grid2026.bridge.Js;
import com.grid2026.save.Settings;
import java.util.ArrayList;
import java.util.List;

/**
 * 載入畫面（原 js/flow.js 的 veil 部分：flLoad、flProg、flStepTick、flVeilOut、flowCovered）。
 *
 * <p>黑幕淡入（0.2 秒左右）蓋住整個畫面後，每一格只跑一個步驟（步驟傳回 false 表示下一格再跑一次），
 * 進度條與步驟名稱跟著更新；全部跑完後黑幕淡出。黑幕完全蓋住時不畫 3D 畫面（那一格的時間給載入工作）。
 * 開機時黑幕從第一個畫面就在。淡入淡出用 easeInOutCubic（原 ezIO3）。
 *
 * <p>出錯（3.5.2）：必要的步驟丟出錯誤、或 {@link #LIMIT} 秒沒有進展，就停下來顯示錯誤畫面（{@link Fail}，寫出步驟名稱）；
 * 非必要的步驟（{@link Steps#opt}，例如字型）記錄後跳過。逾時用每格的時間累加（一格最多算 0.25 秒），切到背景分頁的時間不算。
 */
public final class Loader {
    private Loader() {
    }

    /** 一個載入步驟；傳回 false 表示還沒好，下一格再跑一次。 */
    public interface Step {
        boolean run();
    }

    /** 同一個步驟最多可以幾秒沒有進展（{@link #alive} 會重新計時）。 */
    static final double LIMIT = 15;
    private static final double MAX_DT = 0.25;

    private static final class Item {
        /** 進度條下面顯示的名稱（null = 不換字）；name = 出錯時寫出來的步驟名稱。 */
        final String lbl, name;
        final Step f;
        final boolean must;

        Item(String lbl, String name, Step f, boolean must) {
            this.lbl = lbl;
            this.name = name;
            this.f = f;
            this.must = must;
        }
    }

    /** 一串載入步驟。 */
    public static final class Steps {
        final List<Item> list = new ArrayList<>();

        /** 加一個有名稱的步驟（名稱顯示在進度條下面，原 flLbl）。 */
        public Steps add(String lbl, Step f) {
            list.add(new Item(lbl, lbl, f, true));
            return this;
        }

        /** 3.5.2：不換進度條文字的步驟，name 只在出錯時顯示。 */
        public Steps hid(String name, Step f) {
            list.add(new Item(null, name, f, true));
            return this;
        }

        public Steps hid(String name, Runnable r) {
            return hid(name, () -> {
                r.run();
                return true;
            });
        }

        /** 3.5.2：非必要的步驟：出錯或逾時就記錄後跳過，不影響後面。 */
        public Steps opt(String lbl, Step f) {
            list.add(new Item(lbl, lbl, f, false));
            return this;
        }

        public Steps opt(String lbl, Runnable r) {
            return opt(lbl, () -> {
                r.run();
                return true;
            });
        }

        /** 加一個一定一次跑完的步驟。 */
        public Steps add(String lbl, Runnable r) {
            return add(lbl, () -> {
                r.run();
                return true;
            });
        }
    }

    private static Dom.El veil, bar, label, title;
    // 黑幕的透明度動畫（原 flChan('veil')）
    private static double o = 1, fo = 1, to = 1, t, d = 1;
    private static boolean on;
    private static Runnable animDone;
    // 正在跑的步驟
    private static List<Item> steps;
    private static int stepI;
    private static Runnable stepsDone;
    /** 載入失敗時「回主選單」要做的事（null = 沒有這個選項）；booting = 開機的那一次；stall = 目前這一步多久沒有進展。 */
    private static Runnable back;
    private static boolean booting;
    private static double stall;
    private static boolean hold;
    private static String barW = "", lblNow = "";

    /** 找到標記（Page.build 之後呼叫一次）。 */
    public static void init() {
        veil = Dom.byId("veil");
        bar = Dom.byId("veilP");
        label = Dom.byId("veilS");
        title = Dom.byId("veilT");
    }

    /** 轉場動畫要不要做完整版（原 flowMotion：設定的「展示動畫」沒關、系統也沒要求減少動態）。 */
    public static boolean motion() {
        return !Js.isFalse(Settings.assist(), "showcase") && !Js.reducedMotion();
    }

    /** 換畫面中（原 FL.nav）：這段時間不接受再按一次開始之類的操作。 */
    public static boolean busy() {
        return Flow.nav;
    }

    /** 比賽已經擺好但黑幕還沒淡出（原 flowHoldRace）：物理先不跑。 */
    public static boolean hold() {
        return hold;
    }

    /** 3.5.2：目前的步驟有進展（例如車庫又做好一台車）：逾時重新計時。 */
    public static void alive() {
        stall = 0;
    }

    /** 黑幕完全蓋住畫面（原 flowCovered）：這一格不畫 3D 畫面。 */
    public static boolean covered() {
        return !veil.isHidden() && o >= 1 && !on;
    }

    private static double ez(double x) {
        x = x < 0 ? 0 : x > 1 ? 1 : x;
        return x < 0.5 ? 4 * x * x * x : 1 - (-2 * x + 2) * (-2 * x + 2) * (-2 * x + 2) / 2;
    }

    private static void write() {
        String os = o >= 0.9995 ? "" : o <= 0.0005 ? "0" : Js.fixed(o, 4);
        veil.getStyle().setProperty("opacity", os);
    }

    private static void set(double v) {
        on = false;
        animDone = null;
        o = v;
        write();
    }

    private static void anim(double target, double dur, double delay, Runnable done) {
        fo = o;
        to = target;
        t = -delay;
        d = Math.max(1e-3, dur);
        animDone = done;
        on = true;
    }

    /** 進度條與步驟名稱（原 flProg）。 */
    private static void prog(int i, int n, String lbl) {
        String w = (n > 0 ? Math.round(i * 100.0 / n) : 0) + "%";
        if (!w.equals(barW)) {
            barW = w;
            bar.getStyle().setProperty("width", w);
        }
        if (lbl != null && !lbl.equals(lblNow)) {
            lblNow = lbl;
            label.setTextContent(lbl);
        }
    }

    /**
     * 開機：黑幕從第一個畫面就蓋著（原 flowBoot），跑完步驟後淡出。
     */
    public static void boot(Steps s, Runnable after) {
        set(1);
        veil.setHidden(false);
        Flow.nav = true;
        title.setTextContent("載入中…");
        prog(0, 1, "");
        booting = true;
        back = null;
        steps = s.list;
        stepI = 0;
        stall = 0;
        stepsDone = () -> {
            booting = false;
            out(() -> {
                Flow.nav = false;
                if (after != null) after.run();
            });
        };
    }

    /**
     * 載入一段工作（原 flLoad）：黑幕淡入，蓋滿之後每格跑一步，跑完呼叫 done。
     * holdRace = true 時，到黑幕淡出之前比賽的物理都先不跑（開始比賽時用）。
     */
    public static void load(String text, Steps s, boolean holdRace, Runnable done) {
        load(text, s, holdRace, done, 0, 0, null);
    }

    /** delay／dur：黑幕什麼時候開始蓋、蓋多久（例如選賽道畫面的鏡頭下降開始之後）；onBack：失敗時「回主選單」要做的事。 */
    public static void load(String text, Steps s, boolean holdRace, Runnable done, double delay, double dur, Runnable onBack) {
        boolean m = motion();
        back = onBack;
        title.setTextContent(text);
        Flow.nav = true;
        hold = holdRace;
        prog(0, 1, "");
        if (veil.isHidden()) {
            set(0);
            veil.setHidden(false);
        }
        steps = null;
        anim(1, dur > 0 ? dur : (m ? 0.22 : 0.2), delay + Flow.since(), () -> {
            steps = s.list;
            stepI = 0;
            stall = 0;
            stepsDone = () -> out(() -> {
                hold = false;
                Flow.nav = false;
                back = null;
                if (done != null) done.run();
            });
        });
    }

    /** 黑幕淡出（原 flVeilOut）。 */
    private static void out(Runnable after) {
        anim(0, motion() ? 0.35 : 0.2, 0, () -> {
            veil.setHidden(true);
            if (after != null) after.run();
        });
    }

    /** 出錯時步驟的名稱；沒有名稱的寫出是第幾步、接在哪一步後面。 */
    private static String nameOf(int i) {
        if (steps == null || i >= steps.size()) return "載入";
        String n = steps.get(i).name;
        if (n != null) return n;
        for (int k = i - 1; k >= 0; k--) if (steps.get(k).name != null) return "第 " + (i + 1) + " 步（「" + steps.get(k).name + "」之後）";
        return "第 " + (i + 1) + " 步";
    }

    /** 停下來，顯示錯誤畫面。 */
    private static void stop(String name, boolean late, Throwable e) {
        Runnable b = back;
        boolean bt = booting;
        steps = null;
        stepsDone = null;
        animDone = null;
        on = false;
        o = 1;
        Fail.step(name, late, e, b, bt);
    }

    /** 3.5.2：不在步驟裡的錯誤（載入期間的畫面迴圈、交叉淡化時換畫面）也用同一個錯誤畫面；onBack 同 {@link #load}。 */
    public static void crash(String name, Throwable e, Runnable onBack) {
        if (onBack != null) back = onBack;
        stop(name != null ? name : nameOf(stepI), false, e);
    }

    /** 載入中（黑幕還在畫面上，而且沒有停在錯誤畫面）。 */
    public static boolean active() {
        return veil != null && !veil.isHidden() && !Fail.shown();
    }

    /** 錯誤畫面按了「回主選單」：換畫面的鎖、比賽先不跑、進行中的淡入淡出全部放開（黑幕還蓋著，接著的 load 從這裡開始）。 */
    static void release() {
        steps = null;
        stepsDone = null;
        animDone = null;
        back = null;
        on = false;
        o = 1;
        hold = false;
        Flow.nav = false;
    }

    /** 跑一步；測試用的網址參數 ?fail=… 在這裡讓指定的步驟出錯或一直沒完成。 */
    private static boolean run(Item s) {
        if (booting && ("賽道".equals(s.name) && Fail.sim("track") || "車庫".equals(s.name) && Fail.sim("garage")) || hold && "建立賽道".equals(s.name) && Fail.sim("race"))
            Js.throwError("測試：" + s.name + "出錯");
        if ("編譯材質".equals(s.name) && (booting && Fail.sim("hang") || hold && Fail.sim("racehang")) || "字型".equals(s.name) && Fail.sim("font")) return false;
        return s.f.run();
    }

    /** 每一格呼叫一次（原 flowTick 的 flChanTick + flStepTick）。 */
    public static void tick(double dt) {
        if (Fail.shown()) return;
        if (on) {
            t += dt;
            if (t >= 0) {
                o = fo + (to - fo) * ez(t / d);
                write();
                if (t >= d) {
                    on = false;
                    Runnable f = animDone;
                    animDone = null;
                    if (f != null) f.run();
                }
            }
        }
        if (steps == null || on || o < 1) return;
        Item s = steps.get(stepI);
        if (s.lbl != null) prog(stepI, steps.size(), s.lbl);
        boolean r;
        try {
            r = run(s);
            if (!r) {
                stall += Math.min(MAX_DT, dt);
                if (stall >= LIMIT) {
                    if (s.must) {
                        stop(nameOf(stepI), true, null);
                        return;
                    }
                    Js.warn("[load] " + nameOf(stepI) + "：" + (int) LIMIT + " 秒沒有完成，跳過");
                    r = true;
                }
            }
        } catch (Throwable e) {
            if (s.must) {
                stop(nameOf(stepI), false, e);
                return;
            }
            Js.warn("[load] " + nameOf(stepI) + "（跳過）：" + e);
            r = true;
        }
        if (r) {
            stepI++;
            stall = 0;
        }
        prog(stepI, steps.size(), null);
        if (stepI >= steps.size()) {
            steps = null;
            Runnable dn = stepsDone;
            stepsDone = null;
            if (dn != null) dn.run();
        }
    }
}
