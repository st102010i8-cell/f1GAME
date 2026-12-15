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
 */
public final class Loader {
    private Loader() {
    }

    /** 一個載入步驟；傳回 false 表示還沒好，下一格再跑一次。 */
    public interface Step {
        boolean run();
    }

    private static final class Item {
        final String lbl;
        final Step f;

        Item(String lbl, Step f) {
            this.lbl = lbl;
            this.f = f;
        }
    }

    /** 一串載入步驟。 */
    public static final class Steps {
        final List<Item> list = new ArrayList<>();

        /** 加一個有名稱的步驟（名稱顯示在進度條下面，原 flLbl）。 */
        public Steps add(String lbl, Step f) {
            list.add(new Item(lbl, f));
            return this;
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
        steps = s.list;
        stepI = 0;
        stepsDone = () -> out(() -> {
            Flow.nav = false;
            if (after != null) after.run();
        });
    }

    /**
     * 載入一段工作（原 flLoad）：黑幕淡入，蓋滿之後每格跑一步，跑完呼叫 done。
     * holdRace = true 時，到黑幕淡出之前比賽的物理都先不跑（開始比賽時用）。
     */
    public static void load(String text, Steps s, boolean holdRace, Runnable done) {
        load(text, s, holdRace, done, 0, 0);
    }

    /** delay／dur：黑幕什麼時候開始蓋、蓋多久（例如選賽道畫面的鏡頭下降開始之後）。 */
    public static void load(String text, Steps s, boolean holdRace, Runnable done, double delay, double dur) {
        boolean m = motion();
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
            stepsDone = () -> out(() -> {
                hold = false;
                Flow.nav = false;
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

    /** 每一格呼叫一次（原 flowTick 的 flChanTick + flStepTick）。 */
    public static void tick(double dt) {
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
        boolean r = true;
        try {
            r = s.f.run();
        } catch (RuntimeException e) {
            Js.error("[load] " + s.lbl + ": " + e);
        }
        if (r) stepI++;
        prog(stepI, steps.size(), null);
        if (stepI >= steps.size()) {
            steps = null;
            Runnable dn = stepsDone;
            stepsDone = null;
            if (dn != null) dn.run();
        }
    }
}
