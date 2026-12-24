package com.grid2026.ui;

import com.grid2026.bridge.Dom;
import com.grid2026.bridge.Js;
import com.grid2026.save.Settings;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 過場動畫的基礎（原 js/flow.js 的前半）：畫面元素的「通道」（透明度與位移，從不改大小或版面位置）、
 * 單一數值的緩動、時間軸。
 *
 * <p>全部跑在畫面時鐘上（兩格之間的實際時間，一格最多 0.25 秒），所以 30、60、120 FPS 下花的時間都一樣；
 * 每個動作都用 ease-in-out cubic 從「現在的位置」緩動，中途被打斷會順順地接下去，不會從頭再來。
 * will-change 只在通道動的時候設（設在毛玻璃面板的祖先上會讓模糊失效，見 style.css）。
 */
public final class Flow {
    private Flow() {
    }

    /** ease-in-out cubic（原 ezIO3），x 先限制在 0..1。 */
    public static double ezIO3(double x) {
        x = x < 0 ? 0 : x > 1 ? 1 : x;
        return x < 0.5 ? 4 * x * x * x : 1 - (-2 * x + 2) * (-2 * x + 2) * (-2 * x + 2) / 2;
    }

    /** 選車展示動畫開著、系統沒有要求減少動態效果（原 garMotion／flowMotion）。 */
    public static boolean motion() {
        return !Js.isFalse(Settings.assist(), "showcase") && !Js.reducedMotion();
    }

    /** 一個通道：一組元素共用的透明度與位移。 */
    public static final class Chan {
        final String name;
        List<Dom.El> els;
        final boolean tf;
        public double o = 1, x, y;
        double fo = 1, fx, fy, to = 1, tx, ty, t, d = 1;
        public boolean on;
        Runnable done;

        Chan(String name, List<Dom.El> els, boolean tf) {
            this.name = name;
            this.els = els;
            this.tf = tf;
        }
    }

    private static final List<Chan> LIST = new ArrayList<>();
    private static final Map<String, Chan> CH = new HashMap<>();
    private static int anim;
    private static double frameT;
    private static boolean inTick;

    /** 換畫面中（原 FL.nav）：這段時間不接受新的換畫面。 */
    public static boolean nav;

    private static Runnable tapRun;
    private static String tapState;
    private static double tapAt = -1e9, tapT;

    /**
     * 換畫面的按鈕：動畫中按的先記住，動畫做完再執行（慢的手機動畫會拖長，以前按了沒有反應）。
     * 和上一次按隔不到 0.6 秒的當成連按，不記，免得按兩下就直接開始比賽。
     */
    static void tap(Dom.Ev e, Runnable r) {
        double gap = e.getTimeStamp() - tapAt;
        tapAt = e.getTimeStamp();
        if (!nav) {
            tapRun = null;
            r.run();
        } else if (!(gap < 600)) {
            tapRun = r;
            tapState = Game.state;
            tapT = Js.now();
        }
    }

    private static void tapTick() {
        if (tapRun == null || nav) return;
        Runnable r = tapRun;
        tapRun = null;
        if (Js.now() - tapT < 5000 && tapState.equals(Game.state)) r.run();
    }

    /** 上一格的過場步驟到現在的時間（步驟進行中是 0）：兩格之間要求的動畫從那時開始算（原 flSince）。 */
    static double since() {
        return inTick || frameT == 0 ? 0 : Math.min(0.25, Math.max(0, (Js.now() - frameT) / 1000));
    }

    /** 建立通道（原 flChan）。 */
    public static Chan chan(String name, boolean tf, Dom.El... els) {
        List<Dom.El> l = new ArrayList<>();
        for (Dom.El e : els) if (e != null) l.add(e);
        Chan c = new Chan(name, l, tf);
        CH.put(name, c);
        LIST.add(c);
        return c;
    }

    public static Chan ch(String name) {
        return CH.get(name);
    }

    private static String f4(double v) {
        return Js.fixed(v, 4);
    }

    static void write(Chan c) {
        double o = c.o;
        String os = o >= 0.9995 ? "" : o <= 0.0005 ? "0" : f4(o);
        String tr = c.tf && (Math.abs(c.x) > 0.01 || Math.abs(c.y) > 0.01) ? "translate3d(" + Js.fixed(c.x, 2) + "px," + Js.fixed(c.y, 2) + "px,0)" : "";
        for (Dom.El e : c.els) {
            Dom.Style s = e.getStyle();
            if (os.isEmpty()) s.removeProperty("opacity");
            else s.setProperty("opacity", os);
            if (c.tf) {
                if (tr.isEmpty()) s.removeProperty("transform");
                else s.setProperty("transform", tr);
            }
        }
    }

    private static void will(Chan c, boolean on) {
        for (Dom.El e : c.els) {
            if (on) e.getStyle().setProperty("will-change", c.tf ? "opacity,transform" : "opacity");
            else e.getStyle().removeProperty("will-change");
        }
    }

    /** 從現在的位置緩動到透明度 o、位移 (x, y)，d 秒，延遲 delay（原 flAnim）。 */
    public static void anim(Chan c, double o, double x, double y, double d, double delay, Runnable done) {
        c.fo = c.o;
        c.fx = c.x;
        c.fy = c.y;
        c.to = o;
        c.tx = x;
        c.ty = y;
        c.t = -delay - since();
        c.d = Math.max(1e-3, d);
        c.done = done;
        if (!c.on) {
            c.on = true;
            anim++;
            will(c, true);
        }
    }

    public static void anim(Chan c, double o, double d) {
        anim(c, o, 0, 0, d, 0, null);
    }

    /** 立刻設定（原 flSet）。 */
    public static void set(Chan c, double o, double x, double y) {
        if (c.on) {
            c.on = false;
            anim--;
            will(c, false);
            c.done = null;
        }
        c.o = o;
        c.x = x;
        c.y = y;
        write(c);
    }

    public static void set(Chan c, double o) {
        set(c, o, 0, 0);
    }

    /** 換掉通道的元素（舊元素的樣式清掉）。 */
    static void setEls(Chan c, List<Dom.El> els) {
        if (c.els.size() == els.size()) {
            boolean same = true;
            for (int i = 0; i < els.size(); i++) if (c.els.get(i) != els.get(i)) same = false;
            if (same) return;
        }
        set(c, c.o, 0, 0);
        for (Dom.El e : c.els) {
            e.getStyle().removeProperty("transform");
            e.getStyle().removeProperty("opacity");
            e.getStyle().removeProperty("will-change");
        }
        c.els = els;
        write(c);
    }

    private static void chanTick(double dt) {
        for (int i = 0; i < LIST.size(); i++) {
            Chan c = LIST.get(i);
            if (!c.on) continue;
            c.t += dt;
            if (c.t < 0) continue;
            double k = ezIO3(c.t / c.d);
            c.o = c.fo + (c.to - c.fo) * k;
            c.x = c.fx + (c.tx - c.fx) * k;
            c.y = c.fy + (c.ty - c.fy) * k;
            write(c);
            if (c.t >= c.d) {
                c.on = false;
                anim--;
                will(c, false);
                Runnable f = c.done;
                c.done = null;
                if (f != null) f.run();
            }
        }
    }

    // ---- 單一數值（鏡頭推拉、環繞停住；原 flVal） ----
    public interface Get {
        double get();
    }

    public interface Put {
        void put(double v);
    }

    private static final class Val {
        Get get;
        Put set;
        String key;
        double from, to, t, d;
    }

    private static final List<Val> VALS = new ArrayList<>();

    /** key 相同的會取代前一個。 */
    public static void val(String key, Get get, Put set, double to, double d, double delay) {
        Val v = new Val();
        v.get = get;
        v.set = set;
        v.key = key;
        v.from = get.get();
        v.to = to;
        v.t = -delay - since();
        v.d = Math.max(1e-3, d);
        for (int i = 0; i < VALS.size(); i++)
            if (VALS.get(i).key.equals(key)) {
                VALS.set(i, v);
                return;
            }
        VALS.add(v);
    }

    private static void valTick(double dt) {
        for (int i = VALS.size() - 1; i >= 0; i--) {
            Val v = VALS.get(i);
            v.t += dt;
            if (v.t < 0) continue;
            double k = ezIO3(v.t / v.d);
            v.set.put(v.from + (v.to - v.from) * k);
            if (k >= 1) VALS.remove(i);
        }
    }

    // ---- 時間軸（原 flSeq） ----
    private static double seqT;
    private static int seqI;
    private static List<Object[]> seq;

    /** 依時間排好的動作：每個元素是 {秒數(Double), Runnable}。 */
    public static void seq(Object[]... list) {
        List<Object[]> l = new ArrayList<>();
        for (Object[] o : list) l.add(o);
        l.sort((a, b) -> Double.compare((Double) a[0], (Double) b[0]));
        seq = l;
        seqI = 0;
        seqT = -since();
    }

    public static Object[] at(double t, Runnable r) {
        return new Object[] {t, r};
    }

    private static void seqTick(double dt) {
        List<Object[]> S = seq;
        if (S == null) return;
        seqT += dt;
        while (seq == S && seqI < S.size() && (Double) S.get(seqI)[0] <= seqT) {
            Runnable f = (Runnable) S.get(seqI++)[1];
            f.run();
        }
        if (seq == S && seqI >= S.size()) seq = null;
    }

    /** 有東西在動（原 flowAnimating）。 */
    public static boolean animating() {
        return anim > 0 || seq != null || !VALS.isEmpty() || Snap.pending();
    }

    /** 每格（原 flowTick）。 */
    public static void tick(double dt) {
        inTick = true;
        chanTick(dt);
        valTick(dt);
        seqTick(dt);
        inTick = false;
        frameT = Js.now();
        tapTick();
    }
}
