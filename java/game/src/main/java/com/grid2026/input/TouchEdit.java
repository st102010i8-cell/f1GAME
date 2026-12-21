package com.grid2026.input;

import com.grid2026.bridge.Dom;
import com.grid2026.bridge.Js;
import com.grid2026.save.Settings;
import java.util.ArrayList;
import java.util.List;
import org.teavm.jso.JSObject;

/**
 * 觸控配置編輯器（原 input.js 的 openTouchEdit、tcSelect、drawTcLabels、tcFit、tcSize、touchBar 與各項目的拖曳）。
 *
 * <p>打開時所有觸控按鈕和可移動的 HUD 面板（儀表、地圖、輪胎、效能面板）都顯示出來，拖曳任一項目移動，選取後用
 * 滑桿或 −／＋ 調整大小（50%–180%）。位置存成中心點（畫面寬高的比例，拖曳時對齊 0.5% 的格子）與縮放，寫在
 * 設定的 touchLayout（平板／電腦）或 touchLayoutM（手機），鍵名與格式和原版相同。整個項目（含縮放）保持在
 * 安全區內。效能面板關著時，編輯器裡以虛線框和範例數字顯示，先擺好位置再打開。
 *
 * <p>項目名稱放在自己的一層（只有工具列更高），每個名稱取項目四周第一個不蓋到其他項目、其他名稱和工具列的
 * 位置。工具列放在上、下或中間，取蓋到最少項目的位置（選取中的項目算五倍），拖曳時只在明顯更好時才換位。
 */
public final class TouchEdit {
    private TouchEdit() {
    }

    /** 編輯器打開中（原 touchEdit）。 */
    public static boolean on;
    /** 選取的項目（原 tcSel）。 */
    private static String sel;
    /** 打開前各 HUD 面板是否隱藏（原 hudWasHidden）。 */
    private static boolean[] hudWasHidden;
    /** 剛打開：工具列直接取最好的位置（原 tcBarFresh）。 */
    private static boolean barFresh;

    /** 設定畫面重畫（由 ui 接上，避免 input 依賴 ui）。 */
    public static Runnable onDone;
    /** 打開時關掉設定畫面、取消按鍵綁定等待（由 ui 接上）。 */
    public static Runnable onOpen;
    /** 重新套用觸控按鈕的顯示（由 ui 接上，原 applyTouchVisibility）。 */
    public static Runnable applyVis;

    private static final String[] ALL;

    static {
        String[] tc = TouchLayout.TC, hud = TouchLayout.TC_HUD;
        ALL = new String[tc.length + hud.length];
        System.arraycopy(tc, 0, ALL, 0, tc.length);
        System.arraycopy(hud, 0, ALL, tc.length, hud.length);
    }

    private static Dom.El $(String id) {
        return Dom.byId(id);
    }

    private static double clamp(double v, double a, double b) {
        return v < a ? a : v > b ? b : v;
    }

    private static JSObject item(String id) {
        JSObject L = TouchLayout.lay();
        if (id == null || !Js.has(L, id)) return null;
        JSObject l = Js.get(L, id);
        return l == null || Js.isNull(l) ? null : l;
    }

    private static double scale(JSObject l) {
        double s = l == null ? 1 : Js.num(l, "s");
        return Double.isNaN(s) || s == 0 ? 1 : s;
    }

    /** 選取一個項目（null = 不選；原 tcSelect）。 */
    public static void select(String id) {
        sel = id;
        for (String k : ALL) $(k).getClassList().toggle("sel", k.equals(id));
        JSObject l = item(id);
        $("tbSel").setTextContent(id != null ? TouchLayout.NAME.get(id) + " 大小" : "尚未選取項目");
        $("tbProf").setTextContent("touchLayoutM".equals(TouchLayout.key()) ? "手機配置" : "平板／電腦配置");
        Dom.El sz = $("tbSize");
        boolean mir = MirrorBox.ID.equals(id); // 後照鏡的大小就是設定裡的「後照鏡大小」（3.4）
        double sv = mir ? MirrorBox.size() : l != null ? scale(l) : 1;
        sz.setValue(String.valueOf(sv));
        Js.set(sz, "disabled", id == null);
        $("tbVal").setTextContent(mir || l != null ? Math.round(sv * 100) + "%" : "—");
        drawLabels();
    }

    /** 打開編輯器（原 openTouchEdit）。 */
    public static void open() {
        if (onOpen != null) onOpen.run();
        on = true;
        for (String k : ALL) Dom.data($(k), "name", TouchLayout.NAME.get(k));
        for (String k : ALL) $(k).getClassList().remove("on");
        String[] hud = TouchLayout.TC_HUD;
        hudWasHidden = new boolean[hud.length];
        for (int n = 0; n < hud.length; n++) hudWasHidden[n] = $(hud[n]).isHidden();
        for (String k : hud) $(k).setHidden(false);
        perfPlaceholder(!Settings.ab("perf"));
        barFresh = true;
        select(null);
        if (applyVis != null) applyVis.run();
    }

    /** 「完成」：存檔、回到設定畫面。 */
    private static void done() {
        on = false;
        select(null);
        perfPlaceholder(false);
        if (hudWasHidden != null) {
            String[] hud = TouchLayout.TC_HUD;
            for (int n = 0; n < hud.length; n++) $(hud[n]).setHidden(hudWasHidden[n]);
        }
        hudWasHidden = null;
        $("tClutch").setHidden(true);
        Settings.save();
        if (onDone != null) onDone.run();
    }

    /** 效能顯示關著時，編輯器裡以實際大小的虛線框加範例數字顯示效能面板（原 perfPlaceholder）。 */
    private static void perfPlaceholder(boolean ph) {
        Dom.El el = $("perfHud");
        el.getClassList().toggle("ph", ph);
        if (ph) $("perfTxt").setTextContent("60 FPS · 平均 16.7 ms · 最長 18.0 ms\nJS 4.0 ms（最長 6.0）· 超過 33 ms：近 4 秒 0 格 · 累計 0 格\n物理 120 步/秒 · 繪製 300 次 · 500k 三角形 · 解析度 1.00x");
    }

    private static final double FIT_AIR = 4;

    private static double fitC(double c, double h, double lo, double hi) {
        h += FIT_AIR;
        return hi - lo < 2 * h ? (lo + hi) / 2 : clamp(c, lo + h, hi - h);
    }

    /** 編輯器裡項目的中心：整個項目（含縮放）留在安全區內（原 tcFit）。 */
    private static void fit(String id, JSObject l) {
        Dom.El el = $(id);
        if (el.getOffsetWidth() == 0) return;
        double s = scale(l);
        double[] b = TouchLayout.safeBox();
        double W = Dom.width(), H = Dom.height();
        Js.set(l, "cx", Math.round(fitC(Js.num(l, "cx") * W, el.getOffsetWidth() * s / 2, b[0], b[2]) / W * 10000) / 10000.0);
        Js.set(l, "cy", Math.round(fitC(Js.num(l, "cy") * H, el.getOffsetHeight() * s / 2, b[1], b[3]) / H * 10000) / 10000.0);
    }

    /** 調整選取項目的大小（原 tcSize）。 */
    private static void size(double v) {
        if (sel == null) return;
        if (MirrorBox.ID.equals(sel)) { // 後照鏡：50%–150%，與設定畫面的「後照鏡大小」同一個值
            double s = clamp(Math.round(v * 100) / 100.0, MirrorBox.MIN, MirrorBox.MAX);
            MirrorBox.setSize(s);
            $("tbSize").setValue(String.valueOf(s));
            $("tbVal").setTextContent(Math.round(s * 100) + "%");
            JSObject l = item(sel);
            if (l != null) fit(sel, l);
            TouchLayout.apply();
            return;
        }
        JSObject l = item(sel);
        if (l == null) return;
        double s = clamp(Math.round(v * 100) / 100.0, 0.5, 1.8);
        Js.set(l, "s", s);
        $("tbSize").setValue(String.valueOf(s));
        $("tbVal").setTextContent(Math.round(s * 100) + "%");
        fit(sel, l);
        TouchLayout.apply();
    }

    private static boolean miniFold() {
        return Dom.body().getClassList().contains("compact") && Dom.body().getClassList().contains("miniOff");
    }

    private static double ov(double[] a, double[] b) {
        return Math.max(0, Math.min(a[2], b[2]) - Math.max(a[0], b[0])) * Math.max(0, Math.min(a[3], b[3]) - Math.max(a[1], b[1]));
    }

    /** 項目名稱層與工具列的位置（原 drawTcLabels）。 */
    public static void drawLabels() {
        Dom.El lay = $("tcLabels");
        if (lay == null) return;
        if (!on) {
            if (!lay.isHidden()) {
                lay.setHidden(true);
                lay.setTextContent("");
            }
            return;
        }
        lay.setHidden(false);
        List<String> ids = new ArrayList<>();
        List<double[]> qs = new ArrayList<>();
        for (String id : ALL) {
            Dom.El e = $(id);
            if (e == null || !Dom.shown(e)) continue;
            double[] r = new double[4];
            Dom.rect(e, r);
            ids.add(id);
            qs.add(r);
        }
        double W = Dom.width(), H = Dom.height();
        // 工具列：上、下、中間取蓋到最少項目的位置（選取中的項目算五倍）；拖曳時只在明顯更好時才換
        {
            // 3.3：畫面比工具列寬很多時（手機橫放）也可以靠左、靠右放，上方的後照鏡與向後看按鈕不會一直被蓋住
            Dom.El tb = $("touchBar");
            double bw = tb.getOffsetWidth(), bh = tb.getOffsetHeight();
            double[] sb = TouchLayout.safeBox();
            // 3.4：多一排「後照鏡正下方」：手機上每個位置都會蓋到東西，原本常常選上方中間把後照鏡整個蓋住、點不到
            double mirB = -1;
            for (int n = 0; n < ids.size(); n++) if (MirrorBox.ID.equals(ids.get(n)) && qs.get(n)[1] < H / 3) mirB = qs.get(n)[3] + 8;
            double[] xs = {(W - bw) / 2, sb[0] + 12, sb[2] - 12 - bw}, ys = {sb[1] + 12, sb[3] - 12 - bh, (H - bh) / 2, mirB};
            int nx = W - bw > 160 ? 3 : 1, nk = 12;
            double[] cost = new double[nk];
            for (int k = 0; k < nk; k++) {
                cost[k] = Double.POSITIVE_INFINITY;
                if (k % 3 >= nx || ys[k / 3] < 0 || ys[k / 3] + bh > sb[3]) continue;
                double[] q = {xs[k % 3], ys[k / 3], xs[k % 3] + bw, ys[k / 3] + bh};
                double c = (k % 3) * 0.5 + (k / 3 == 3 ? 1 : 0); // 一樣好時置中、靠邊優先
                for (int n = 0; n < ids.size(); n++) {
                    double[] r = qs.get(n);
                    double o = ov(q, r), ar = Math.max(1, (r[2] - r[0]) * (r[3] - r[1]));
                    // 3.4：除了蓋到的面積，也看蓋掉「幾成」：小的項目（例如手機上方的後照鏡）整個被蓋住就點不到
                    c += o * (ids.get(n).equals(sel) ? 5 : 1) + o / ar * 2500;
                }
                cost[k] = c;
            }
            int row = tb.getClassList().contains("bot") ? 1 : tb.getClassList().contains("mid") ? 2 : tb.getClassList().contains("umir") ? 3 : 0;
            int cur = row * 3 + (tb.getClassList().contains("tbl") ? 1 : tb.getClassList().contains("tbr") ? 2 : 0);
            if (cur % 3 >= nx) cur -= cur % 3;
            if (Double.isInfinite(cost[cur])) cur = 0;
            int best = cur;
            for (int k = 0; k < nk; k++) if (cost[k] < cost[best]) best = k;
            if (barFresh || best != cur && cost[best] < cost[cur] * 0.7 - 400) {
                tb.getClassList().toggle("bot", best / 3 == 1);
                tb.getClassList().toggle("mid", best / 3 == 2);
                tb.getClassList().toggle("umir", best / 3 == 3);
                tb.getClassList().toggle("tbl", best % 3 == 1);
                tb.getClassList().toggle("tbr", best % 3 == 2);
                tb.getStyle().setProperty("top", best / 3 == 3 ? Js.fixed(ys[3], 1) + "px" : "");
            }
            // 工具列第一次量的時候還沒顯示（寬高 0）：下次再當作剛打開重新挑
            barFresh = bw == 0;
        }
        double[] bar = new double[4];
        Dom.rect($("touchBar"), bar);
        while (lay.getChildElementCount() < ids.size()) lay.appendChild(Dom.create("span"));
        int nCh = lay.getChildElementCount();
        for (int k = ids.size(); k < nCh; k++) Dom.child(lay, k).setHidden(true);
        // 選取中的項目先放
        List<Integer> order = new ArrayList<>();
        for (int n = 0; n < ids.size(); n++) if (ids.get(n).equals(sel)) order.add(n);
        for (int n = 0; n < ids.size(); n++) if (!ids.get(n).equals(sel)) order.add(n);
        List<double[]> placed = new ArrayList<>();
        for (int k = 0; k < order.size(); k++) {
            int v = order.get(k);
            String id = ids.get(v);
            Dom.El s = Dom.child(lay, k);
            s.setHidden(false);
            s.setTextContent(TouchLayout.NAME.get(id));
            s.getClassList().toggle("sel", id.equals(sel));
            Dom.data(s, "for", id);
            double w = s.getOffsetWidth(), h = s.getOffsetHeight(), g = 4;
            double[] r = qs.get(v);
            double cx = (r[0] + r[2]) / 2, cy = (r[1] + r[3]) / 2;
            double[][] cand = {{cx - w / 2, r[1] - g - h}, {cx - w / 2, r[3] + g}, {r[0], r[1] - g - h}, {r[2] - w, r[1] - g - h}, {r[0], r[3] + g}, {r[2] - w, r[3] + g},
                {r[0] - g - w, cy - h / 2}, {r[2] + g, cy - h / 2}, {cx - w / 2, r[1] + 2}, {cx - w / 2, r[3] - h - 2}};
            double[] best = null;
            double bs = Double.POSITIVE_INFINITY;
            for (int n = 0; n < cand.length; n++) {
                double x = clamp(cand[n][0], 2, W - w - 2), y = clamp(cand[n][1], 2, H - h - 2);
                double[] q = {x, y, x + w, y + h};
                double sc = n * 0.01 + 3 * ov(q, bar);
                for (int o = 0; o < ids.size(); o++) sc += (o == v ? 0.3 : 1) * ov(q, qs.get(o));
                for (double[] p : placed) sc += 2 * ov(q, p);
                if (sc < bs) {
                    bs = sc;
                    best = q;
                }
            }
            s.getStyle().setProperty("left", Js.fixed(best[0], 1) + "px");
            s.getStyle().setProperty("top", Js.fixed(best[1], 1) + "px");
            placed.add(best);
        }
    }

    /** 畫面變成／不再是手機配置時，選取取消（原 updCompact 裡的那一步）。 */
    public static void compactChanged() {
        if (on) select(null);
    }

    /** 啟動時一次：工具列按鈕與每個項目的拖曳。 */
    public static void install() {
        Dom.on($("tbDone"), "click", e -> done(), false);
        // 回到這個配置的預設：所有按鈕和面板，包含地圖和效能面板
        Dom.on($("tbReset"), "click", e -> {
            Js.set(Settings.s, TouchLayout.key(), Js.obj());
            select(null);
            TouchLayout.apply();
        }, false);
        Dom.on($("tbSize"), "input", e -> size(Js.parseFloat($("tbSize").getValue())), false);
        Dom.on($("tbMinus"), "click", e -> size(Js.parseFloat($("tbSize").getValue()) - 0.05), false);
        Dom.on($("tbPlus"), "click", e -> size(Js.parseFloat($("tbSize").getValue()) + 0.05), false);
        for (String id : ALL) grab(id);
    }

    /** 一個項目的拖曳：按下時記下中心點與手指的距離，移動時中心點對齊 0.5% 的格子。 */
    private static void grab(String id) {
        Dom.El el = $(id);
        if (el == null) return;
        final double[] g = {Double.NaN, 0};
        Dom.on(el, "pointerdown", e -> {
            if (!on) return;
            e.preventDefault();
            e.stopPropagation();
            Dom.Rect r = el.getBoundingClientRect();
            JSObject old = item(id);
            double W = Dom.width(), H = Dom.height();
            JSObject l = Js.obj();
            Js.set(l, "cx", (r.getLeft() + r.getWidth() / 2) / W);
            Js.set(l, "cy", (r.getTop() + r.getHeight() / 2) / H);
            double ow = el.getOffsetWidth();
            Js.set(l, "s", old != null ? scale(old) : Math.round(r.getWidth() / (ow == 0 ? r.getWidth() : ow) * 100) / 100.0);
            if ("mini".equals(id)) { // 地圖的框（保留）
                double w = old != null ? Js.num(old, "w") : Double.NaN;
                if (old != null && !Double.isNaN(w) && w != 0) {
                    Js.set(l, "w", w);
                    Js.set(l, "h", Js.num(old, "h"));
                } else if (!miniFold()) {
                    Js.set(l, "w", el.getOffsetWidth());
                    Js.set(l, "h", el.getOffsetHeight());
                }
            }
            if (MirrorBox.ID.equals(id)) MirrorBox.editGrab(l); // 拖曳後照鏡：位置變成「自訂」（與設定畫面同步）
            Js.set(TouchLayout.lay(), id, l);
            g[0] = e.getClientX() - Js.num(l, "cx") * W;
            g[1] = e.getClientY() - Js.num(l, "cy") * H;
            $("touchBar").getClassList().add("dim");
            select(id);
            Dom.capturePointer(el, e.getPointerId());
            TouchLayout.apply();
        }, false);
        Dom.on(el, "pointermove", e -> {
            if (!on || Double.isNaN(g[0])) return;
            e.preventDefault();
            JSObject l = item(id);
            if (l == null) return;
            Js.set(l, "cx", Math.round((e.getClientX() - g[0]) / Dom.width() * 200) / 200.0);
            Js.set(l, "cy", Math.round((e.getClientY() - g[1]) / Dom.height() * 200) / 200.0);
            fit(id, l);
            TouchLayout.apply();
        }, false);
        Dom.on(el, "pointerup pointercancel", e -> {
            if (!Double.isNaN(g[0])) $("touchBar").getClassList().remove("dim");
            g[0] = Double.NaN;
            drawLabels();
        }, false);
    }
}
