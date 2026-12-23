package com.grid2026.input;

import com.grid2026.bridge.Dom;
import com.grid2026.bridge.Js;
import com.grid2026.save.Settings;
import org.teavm.jso.JSObject;

/**
 * 上方後視畫面的框（#rMirror）：大小、位置、透明度（3.4）。
 *
 * <ul>
 *   <li>設定存在 assist：平板／電腦用 mirrorSize、mirrorPos、mirrorAlpha，手機（body.compact）用 mirrorSizeM、mirrorPosM、mirrorAlphaM
 *       （與 touchLayout／touchLayoutM 的分法相同）。</li>
 *   <li>大小 50%–150%，100% 時手機寬約畫面的 18%、平板／電腦 300 px（與 3.3 相同）；高度依比例。</li>
 *   <li>位置：上方置中（無線電訊息下方）、左上（名次塔右邊）、右上（計時面板左邊）、自訂（觸控配置編輯器拖曳，存在配置的 rMirror）。</li>
 *   <li>3.3 已經在編輯器拖曳過後照鏡的玩家：沒有 mirrorPos 時，配置裡有 rMirror 就當作「自訂」，位置照舊。</li>
 * </ul>
 */
public final class MirrorBox {
    private MirrorBox() {
    }

    public static final String ID = "rMirror";
    /** 100% 大小時的寬度：手機是畫面寬的 18%，平板／電腦 300 px；高寬比與 3.3 的框相同（300×104）。 */
    static final double PHONE_W = 0.18, TAB_W = 300, HW = 104.0 / 300;
    public static final double MIN = 0.5, MAX = 1.5;
    /** 3.3 手機框的寬度（拖曳過的玩家搬到新的大小時用）。 */
    private static final double OLD_PHONE_W = 204;
    private static final double[] R = new double[4];

    private static boolean phone() {
        return Dom.body().getClassList().contains("compact");
    }

    private static String k(String base) {
        return phone() ? base + "M" : base;
    }

    private static JSObject custom() {
        JSObject L = TouchLayout.lay();
        if (!Js.has(L, ID)) return null;
        JSObject l = Js.get(L, ID);
        return l == null || Js.isNull(l) ? null : l;
    }

    /** 這個裝置 100% 大小時的寬度（CSS px）。 */
    public static double baseW() {
        return phone() ? Math.max(110, Math.round(Dom.width() * PHONE_W)) : TAB_W;
    }

    /** 大小倍率（0.5–1.5）。沒設定過：3.3 拖曳過的照它的縮放（換成新的 100% 寬度），否則 1。 */
    public static double size() {
        double v = Settings.an(k("mirrorSize"));
        if (!Double.isNaN(v) && v > 0) return clamp(v, MIN, MAX);
        JSObject l = custom();
        if (l != null) {
            double s = Js.num(l, "s");
            if (!Double.isNaN(s) && s > 0) return clamp(Math.round(s * (phone() ? OLD_PHONE_W / baseW() : 1) * 20) / 20.0, MIN, MAX);
        }
        return 1;
    }

    /** 位置：top（上方置中）、tl（左上）、tr（右上）、custom（自訂）。 */
    public static String pos() {
        String p = Settings.a(k("mirrorPos"));
        if ("top".equals(p) || "tl".equals(p) || "tr".equals(p)) return p;
        if ("custom".equals(p) || p == null || p.isEmpty()) return custom() != null ? "custom" : "top";
        return "top";
    }

    /** 透明度（0.6–1）。 */
    public static double alpha() {
        double v = Settings.an(k("mirrorAlpha"));
        return Double.isNaN(v) || v <= 0 ? 1 : clamp(v, 0.6, 1);
    }

    public static void setSize(double v) {
        v = clamp(Math.round(v * 100) / 100.0, MIN, MAX);
        Js.set(Settings.assist(), k("mirrorSize"), v);
        JSObject l = custom();
        if (l != null) Js.set(l, "s", 1); // 自訂位置的大小也由 mirrorSize 決定（框的寬高本身就是縮放後的大小）
        Settings.save();
        apply();
    }

    /** 換位置；上方置中／左上／右上會清掉自訂位置（編輯器裡拖曳時才變成自訂）。 */
    public static void setPos(String p) {
        Js.set(Settings.assist(), k("mirrorPos"), p);
        if (!"custom".equals(p)) Js.del(TouchLayout.lay(), ID);
        Settings.save();
        apply();
    }

    public static void setAlpha(double v) {
        Js.set(Settings.assist(), k("mirrorAlpha"), clamp(Math.round(v * 100) / 100.0, 0.6, 1));
        Settings.save();
        apply();
    }

    /** 「重設後照鏡位置」：這個裝置回到預設的位置與大小（上方置中、100%）。 */
    public static void reset() {
        // 寫入預設值（不用刪除：存檔時這一版不認得的欄位會從舊存檔補回來）
        Js.set(Settings.assist(), k("mirrorPos"), "top");
        Js.set(Settings.assist(), k("mirrorSize"), 1);
        Js.del(TouchLayout.lay(), ID);
        Settings.save();
        apply();
    }

    /** 編輯器裡開始拖曳後照鏡：變成「自訂」，大小照目前的設定（配置裡的縮放固定是 1）。 */
    static void editGrab(JSObject l) {
        Js.set(Settings.assist(), k("mirrorSize"), size());
        Js.set(Settings.assist(), k("mirrorPos"), "custom");
        Js.set(l, "s", 1);
    }

    /** 3.3 的存檔：自訂的後照鏡（配置裡有 rMirror、還沒有 mirrorPos）第一次打開時換成新的欄位，位置不變。 */
    public static void migrate() {
        for (String prof : new String[] {"touchLayout", "touchLayoutM"}) {
            JSObject L = Js.get(Settings.s, prof);
            if (L == null || Js.isNull(L) || !Js.has(L, ID)) continue;
            JSObject l = Js.get(L, ID);
            if (l == null || Js.isNull(l)) continue;
            String sx = "touchLayoutM".equals(prof) ? "M" : "";
            if (Js.has(Settings.assist(), "mirrorPos" + sx)) continue;
            double s = Js.num(l, "s");
            if (Double.isNaN(s) || s <= 0) s = 1;
            // 手機：3.3 的框寬 204 px，換成新的 100%（844 寬時約 152 px）後實際大小不變
            double nb = "M".equals(sx) ? Math.max(110, Math.round(Dom.width() * PHONE_W)) : TAB_W;
            double v = "M".equals(sx) ? s * OLD_PHONE_W / nb : s;
            Js.set(Settings.assist(), "mirrorPos" + sx, "custom");
            Js.set(Settings.assist(), "mirrorSize" + sx, clamp(Math.round(v * 20) / 20.0, MIN, MAX));
            Js.set(l, "s", 1);
        }
    }

    /** 框的位置與大小（CSS px）：左、上、寬、高。 */
    public static double[] box() {
        double W = Dom.width(), H = Dom.height();
        double w = Math.round(baseW() * size()), h = Math.round(w * HW);
        double[] sb = TouchLayout.safeBox();
        boolean ph = phone();
        // 無線電訊息（上方中間）的下緣
        double rTop = Dom.cssNum(Dom.byId("radio"), "top");
        if (Double.isNaN(rTop) || rTop < 0 || rTop > H / 2) rTop = sb[1] + (ph ? 0 : 8);
        double rH = ph ? 27 : 37, top = rTop + rH + (ph ? 6 : 15);
        // 名次塔的右緣、計時面板的左緣（沒顯示時用平常的位置）
        double towerR = edge("tower", 2, ph ? 134 : 192), lapL = edge("lap", 0, ph ? W - 262 : W - 274);
        String p = pos();
        double x;
        JSObject l = custom();
        if ("custom".equals(p) && l != null) {
            double cx = Js.num(l, "cx") * W, cy = Js.num(l, "cy") * H;
            x = cx - w / 2;
            top = cy - h / 2;
        } else if (ph && H > W && W <= 600) { // 4.0.0-alpha.20：手機直拿：上方放不下，固定在儀表右邊（和 Page 的直拿配置同一列）
            x = sb[2] - 8 - w;
            top = sb[1] + 238;
        } else if ("tl".equals(p)) x = towerR + 8;
        else if ("tr".equals(p)) x = lapL - 8 - w;
        else {
            x = W / 2 - w / 2;
            // 放大到會碰到名次塔或計時面板時，往空的那一邊挪
            if (x < towerR + 8) x = towerR + 8;
            if (x + w > lapL - 8) x = Math.max(towerR + 8, lapL - 8 - w);
        }
        x = clamp(x, sb[0] + 2, Math.max(sb[0] + 2, sb[2] - 2 - w));
        top = clamp(top, sb[1] + 2, Math.max(sb[1] + 2, sb[3] - 2 - h));
        return new double[] {Math.round(x), Math.round(top), w, h};
    }

    private static double edge(String id, int side, double def) {
        Dom.El el = Dom.byId(id);
        if (el == null || !Dom.shown(el) || el.getOffsetWidth() == 0) return def;
        Dom.rect(el, R);
        return R[side];
    }

    /** 把框放到設定的位置與大小（配置編輯器、設定畫面、畫面大小改變時都呼叫）。 */
    public static void apply() {
        Dom.El el = Dom.byId(ID);
        if (el == null) return;
        double[] b = box();
        Dom.Style st = el.getStyle();
        st.setProperty("left", b[0] + "px");
        st.setProperty("top", b[1] + "px");
        st.setProperty("width", b[2] + "px");
        st.setProperty("height", b[3] + "px");
        st.setProperty("right", "auto");
        st.setProperty("bottom", "auto");
        st.setProperty("transform", "none");
        st.setProperty("transform-origin", "");
        st.setProperty("opacity", String.valueOf(alpha()));
        st.setProperty("border-radius", (b[2] < 140 ? 7 : b[2] < 220 ? 9 : 12) + "px");
    }

    private static double clamp(double v, double a, double b) {
        return v < a ? a : v > b ? b : v;
    }
}
