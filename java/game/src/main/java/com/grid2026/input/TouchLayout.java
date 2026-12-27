package com.grid2026.input;

import com.grid2026.bridge.Dom;
import com.grid2026.bridge.Js;
import com.grid2026.save.Settings;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.teavm.jso.JSObject;

/**
 * 觸控按鈕與可移動 HUD 的位置（原 js/input.js 的 applyTouchLayout、applyHudLayout、splitSteerKeys、safeBox、
 * keepOutZones、resolveTouchOverlaps、scheduleTouchCheck、tickTouchGuard）。
 *
 * <p>自訂位置存在設定的 touchLayout（平板／電腦）或 touchLayoutM（手機，body.compact），每個項目
 * {cx, cy, s}：中心點（畫面寬高的比例）與縮放；小地圖另存 w、h。鍵名與格式和原版完全相同，舊存檔直接用。
 *
 * <p>防重疊：每個觸控按鈕（踏板用實際可按的範圍）和其他按鈕、HUD 面板、安全區邊緣至少留 8 px；駕駛艙視角時
 * 也避開頭盔護環和前方路面。重疊的按鈕在執行時移到最近的空位（存檔不改），自訂位置被移動時每次開啟提示一次。
 * 離合器只在發車格出現，最後擺：沒有自訂位置時放在方向盤右邊（靠下、再置中），不行就放在方向盤上方。
 */
public final class TouchLayout {
    private TouchLayout() {
    }

    /** 觸控按鈕（原 TC）。 */
    public static final String[] TC = {"tWheel", "tLeft", "tRight", "tBrake", "tThr", "tUp", "tDn", "tX", "tOT", "tMode", "tClutch", "tCam", "tBack", "tLim"};
    /** 也可以移動的 HUD 面板（原 TC_HUD）；儀表與輪胎面板的自訂位置只在用觸控時生效，地圖與效能面板一直生效。 */
    public static final String[] TC_HUD = {"cluster", "mini", "tyreHud", "perfHud", "rMirror"};
    private static final List<String> HUD_ALWAYS = Arrays.asList("perfHud", "mini", "rMirror");
    private static final List<String> FIXED = Arrays.asList("tWheel", "tLeft", "tRight", "tThr", "tBrake");
    private static final String[] GUARD_HUD = {"tower", "lap", "mini", "cluster", "tyreHud", "rMirror"};
    /** 只在起步時出現的面板：X、OT 起步時用不到，不為它們讓位，否則整場都停在被推開的位置。 */
    private static final String[] GUARD_START = {"startl", "launchTip"};
    /** 項目名稱（原 TC_NAME）。 */
    public static final Map<String, String> NAME = new HashMap<>();

    static {
        String[] kv = {"tLeft", "左轉鍵 ◀", "tRight", "右轉鍵 ▶", "tClutch", "離合器（起跑）", "tMode", "電能模式", "tERSp", "電能微調 +",
            "tERSm", "電能微調 −", "tCam", "切換視角", "tWheel", "方向盤", "tBrake", "煞車踏板", "tThr", "油門踏板", "tUp", "升檔", "tDn", "降檔",
            "tX", "直道模式", "tOT", "Overtake", "cluster", "儀表板", "mini", "賽道地圖", "tyreHud", "輪胎狀態", "perfHud", "效能面板", "tBack", "向後看", "tLim", "維修道限速器", "rMirror", "後照鏡"};
        for (int i = 0; i < kv.length; i += 2) NAME.put(kv[i], kv[i + 1]);
    }

    /** 每個項目之間至少留的距離（原 TC_GAP）。 */
    public static final double GAP = 8;
    private static final double FIT_AIR = 4;

    /** 目前的比賽狀態（由 ui/Game 提供，避免 input 依賴 ui）。 */
    public interface State {
        boolean inRace();

        int camMode();
    }

    public static State state;
    /** 駕駛艙視角時車上左右後照鏡在畫面上的範圍（3.3，由 render/Mirror 每 0.5 秒更新；沒有時是 null）：觸控按鈕避開。 */
    public static double[][] mirrorZones;
    /** 顯示一則提示（由 ui/Game 接到 HUD 的提示列）。 */
    public static java.util.function.Consumer<String> toast;
    private static boolean notified;
    private static int timer = -1;
    private static double guardT;
    private static final double[] R = new double[4];

    private static Dom.El $(String id) {
        return Dom.byId(id);
    }

    private static boolean compact() {
        return Dom.body().getClassList().contains("compact");
    }

    /** 這個裝置用哪一份配置（原 tlKey）。 */
    public static String key() {
        return compact() ? "touchLayoutM" : "touchLayout";
    }

    /** 這個裝置的配置物件，沒有時建立一個空的（原 TLay）。 */
    public static JSObject lay() {
        JSObject L = Js.get(Settings.s, key());
        if (L == null || Js.isNull(L)) {
            L = Js.obj();
            Js.set(Settings.s, key(), L);
        }
        return L;
    }

    private static JSObject item(JSObject L, String id) {
        if (!Js.has(L, id)) return null;
        JSObject l = Js.get(L, id);
        return l == null || Js.isNull(l) ? null : l;
    }

    private static double scale(JSObject l) {
        double s = Js.num(l, "s");
        return Double.isNaN(s) || s == 0 ? 1 : s;
    }

    private static double round3(double v) {
        return Math.round(v * 1000) / 1000.0;
    }

    /**
     * 按鈕模式但只存了方向盤的位置（原 splitSteerKeys）：左右鍵各放在方向盤位置的兩側，存回設定。
     */
    private static boolean splitSteerKeys(JSObject L) {
        JSObject w = item(L, "tWheel");
        if (w == null || item(L, "tLeft") != null || item(L, "tRight") != null) return false;
        double H = $("tLeft").getOffsetHeight();
        if (H == 0) return false;
        double sc = scale(w), half = (H - 8) / 2 * sc, dx = (half / 2 + 4 * sc) / Dom.width();
        JSObject l = Js.obj(), r = Js.obj();
        Js.set(l, "cx", round3(Js.num(w, "cx") - dx));
        Js.set(l, "cy", Js.num(w, "cy"));
        Js.set(l, "s", sc);
        Js.set(r, "cx", round3(Js.num(w, "cx") + dx));
        Js.set(r, "cy", Js.num(w, "cy"));
        Js.set(r, "s", sc);
        Js.set(L, "tLeft", l);
        Js.set(L, "tRight", r);
        Settings.save();
        return true;
    }

    /** 引導用：目前配置的複本（按鈕模式時左右鍵分開放），不改設定裡的配置。 */
    public static JSObject copyForGuide() {
        JSObject L = com.grid2026.bridge.Json.copy(lay());
        if ("buttons".equals(Controls.steerMode())) splitSteerKeys(L);
        return L;
    }

    /** 把自訂位置套到觸控按鈕上，沒有自訂的回到預設（原 applyTouchLayout）。 */
    public static void apply() {
        JSObject L = lay();
        if ("buttons".equals(Controls.steerMode())) splitSteerKeys(L);
        double W = Dom.width(), H = Dom.height();
        for (String id : TC) {
            Dom.El el = $(id);
            JSObject l = item(L, id);
            Dom.Style st = el.getStyle();
            if (l != null && el.getOffsetWidth() > 0) {
                st.setProperty("left", (Js.num(l, "cx") * W - el.getOffsetWidth() / 2) + "px");
                st.setProperty("top", (Js.num(l, "cy") * H - el.getOffsetHeight() / 2) + "px");
                st.setProperty("right", "auto");
                st.setProperty("bottom", "auto");
                st.setProperty("transform", "scale(" + scale(l) + ")");
            } else if (l == null) {
                st.setProperty("left", "");
                st.setProperty("top", "");
                st.setProperty("right", "");
                st.setProperty("bottom", "");
                st.setProperty("transform", "");
            }
        }
        backDefault(L);
        limDefault(L);
        applyHud();
        TouchEdit.drawLabels();
    }

    /**
     * 向後看按鈕（3.3）沒有自訂位置時：手機放在方向盤右上角的上方（離合器的預設位置在方向盤左上方），
     * 平板／電腦放在「視角」按鈕上方（右邊是離合器的預設位置）；離左邊緣至少 24 px（3.3.1）；之後的防重疊照常處理。
     */
    private static void backDefault(JSObject L) {
        if (item(L, "tBack") != null) return;
        Dom.El b = $("tBack"), c = $("tCam");
        if (b == null || c == null || b.getOffsetWidth() == 0 || c.getOffsetWidth() == 0) return;
        Dom.rect(c, R);
        Dom.Style st = b.getStyle();
        if (compact()) {
            // 手機：上方一排已經很擠（配置編輯器的工具列也在那裡），放在方向盤右上角的上方
            Dom.El w = $("tWheel");
            if (w == null || w.getOffsetWidth() == 0) w = $("tLeft");
            if (w != null && w.getOffsetWidth() > 0) {
                Dom.rect(w, R);
                st.setProperty("left", (R[2] - b.getOffsetWidth() + 10) + "px");
                st.setProperty("top", (R[1] - GAP - 4 - b.getOffsetHeight()) + "px");
            } else {
                st.setProperty("left", (R[2] + GAP + 2) + "px");
                st.setProperty("top", ((R[1] + R[3]) / 2 - b.getOffsetHeight() / 2.0) + "px");
            }
        } else {
            st.setProperty("left", ((R[0] + R[2]) / 2 - b.getOffsetWidth() / 2.0) + "px");
            st.setProperty("top", (R[1] - GAP - 2 - b.getOffsetHeight()) + "px");
        }
        // 3.3.1：離螢幕左邊緣至少 24 px（也不進安全區），避免被瀏覽器的邊緣返回手勢吃掉觸控
        double minL = Math.max(BACK_EDGE, safeBox()[0]), l = Dom.cssNum(b, "left");
        if (!Double.isNaN(l) && l < minL) st.setProperty("left", minL + "px");
        st.setProperty("right", "auto");
        st.setProperty("bottom", "auto");
        st.setProperty("transform", "");
    }

    /** 限速器按鈕（只有手動限速器時顯示）沒有自訂位置時：放在向後看按鈕右邊；之後的防重疊照常處理。 */
    private static void limDefault(JSObject L) {
        if (item(L, "tLim") != null) return;
        Dom.El b = $("tLim"), c = $("tBack");
        if (b.getOffsetWidth() == 0 || c == null || c.getOffsetWidth() == 0) return;
        Dom.rect(c, R);
        Dom.Style st = b.getStyle();
        st.setProperty("left", (R[2] + GAP + 2) + "px");
        st.setProperty("top", ((R[1] + R[3]) / 2 - b.getOffsetHeight() / 2.0) + "px");
        st.setProperty("right", "auto");
        st.setProperty("bottom", "auto");
        st.setProperty("transform", "");
    }

    /** 向後看按鈕的預設位置離螢幕左邊緣至少這麼多（CSS px；3.3.1）。 */
    static final double BACK_EDGE = 24;

    private static double fitC(double c, double h, double lo, double hi) {
        h += FIT_AIR;
        return hi - lo < 2 * h ? (lo + hi) / 2 : Math.max(lo + h, Math.min(hi - h, c));
    }

    private static boolean miniFold() {
        return compact() && Dom.body().getClassList().contains("miniOff");
    }

    /** 小地圖保留第一次拖曳時的大小（原 hudBox）。 */
    private static void hudBox(String id, JSObject l) {
        if (!"mini".equals(id)) return;
        Dom.El el = $(id);
        double w = Js.num(l, "w");
        if ((Double.isNaN(w) || w == 0) && !miniFold() && !Dom.body().getClassList().contains("cam1") && el.getOffsetWidth() > 0) {
            Js.set(l, "w", el.getOffsetWidth());
            Js.set(l, "h", el.getOffsetHeight());
            w = el.getOffsetWidth();
        }
        boolean on = !Double.isNaN(w) && w != 0 && !miniFold();
        el.getStyle().setProperty("width", on ? w + "px" : "");
        el.getStyle().setProperty("height", on ? Js.num(l, "h") + "px" : "");
    }

    /** 可移動 HUD 面板的位置（原 applyHudLayout）：以中心點的 vw、vh 定位，畫面上保持在安全區內（存檔不改）。 */
    public static void applyHud() {
        JSObject L = lay();
        boolean tch = TouchEdit.on || Dom.body().getClassList().contains("touching");
        double W = Dom.width(), H = Dom.height();
        for (String id : TC_HUD) {
            Dom.El el = $(id);
            if (el == null || MirrorBox.ID.equals(id)) continue; // 後照鏡的框由 MirrorBox 放（3.4：大小、位置、透明度）
            JSObject l = item(L, id);
            Dom.Style st = el.getStyle();
            boolean act = tch || HUD_ALWAYS.contains(id);
            if (act && l != null) {
                hudBox(id, l);
                double cx = Js.num(l, "cx") * W, cy = Js.num(l, "cy") * H;
                if (el.getOffsetWidth() > 0) {
                    double s = scale(l);
                    double[] b = safeBox();
                    cx = fitC(cx, el.getOffsetWidth() * s / 2, b[0], b[2]);
                    cy = fitC(cy, el.getOffsetHeight() * s / 2, b[1], b[3]);
                }
                st.setProperty("left", Js.fixed(cx / W * 100, 3) + "vw");
                st.setProperty("top", Js.fixed(cy / H * 100, 3) + "vh");
                st.setProperty("right", "auto");
                st.setProperty("bottom", "auto");
                st.setProperty("transform-origin", "50% 50%");
                st.setProperty("transform", "translate(-50%,-50%) scale(" + scale(l) + ")");
            } else {
                for (String p : new String[] {"left", "top", "right", "bottom", "transform", "transform-origin", "width", "height"}) st.setProperty(p, "");
            }
        }
        MirrorBox.apply();
    }

    /** 安全區（瀏海、圓角、Home 指示條以內；原 safeBox）：左、上、右、下。 */
    public static double[] safeBox() {
        Dom.El p = $("safeProbe");
        return new double[] {Dom.cssNum(p, "paddingLeft") - 0.5, Dom.cssNum(p, "paddingTop") - 0.5,
            Dom.width() - Dom.cssNum(p, "paddingRight") + 0.5, Dom.height() - Dom.cssNum(p, "paddingBottom") + 0.5};
    }

    /**
     * 駕駛艙視角不能放按鈕的地方（原 keepOutZones，量測頭盔護環得到的形狀，只隨長寬比伸縮）：
     * 護環上緣 ≈ 33.5% − 19.5·|x'|、下緣 ≈ 40% − 7.5·|x'|，中間支柱 |x'| < .03 到 60%，前方路面 |x'| < .45、35%–58%；
     * x' = (x/寬 − .5)·長寬比。
     */
    private static List<double[]> keepOut() {
        List<double[]> out = new ArrayList<>();
        if (state == null || state.camMode() != 1 || !state.inRace()) return out;
        double W = Dom.width(), H = Dom.height(), A = W / H;
        for (double xp = -A / 2; xp < A / 2; xp += 0.1) {
            double m = Math.abs(xp + 0.05);
            out.add(new double[] {(0.5 + xp / A) * W, (0.335 - 0.195 * m) * H, (0.5 + (xp + 0.1) / A) * W, (0.40 - 0.075 * m) * H});
        }
        out.add(new double[] {(0.5 - 0.03 / A) * W, 0.33 * H, (0.5 + 0.03 / A) * W, 0.60 * H});
        out.add(new double[] {(0.5 - 0.45 / A) * W, 0.35 * H, (0.5 + 0.45 / A) * W, 0.58 * H});
        if (mirrorZones != null) for (double[] z : mirrorZones) out.add(z); // 3.3：車上的左右後照鏡
        return out;
    }

    private static boolean hit(double[] a, double[] b, double g) {
        return a[0] < b[2] + g && b[0] < a[2] + g && a[1] < b[3] + g && b[1] < a[3] + g;
    }

    private static double[] ctl(Dom.El el) {
        double[] r = new double[4];
        Dom.ctlRect(el, r);
        return r;
    }

    private static List<double[]> hudRects(String[] ids) {
        List<double[]> hud = new ArrayList<>();
        for (String id : ids) {
            Dom.El e = $(id);
            if (e == null || !Dom.shown(e)) continue;
            double[] r = new double[4];
            Dom.rect(e, r);
            hud.add(r);
        }
        return hud;
    }

    private static boolean active() {
        return state != null && state.inRace() && !$("touch").isHidden();
    }

    /** 等畫面排好再檢查一次、0.4 秒後再一次（原 scheduleTouchCheck）。 */
    public static void schedule() {
        if (timer >= 0) Dom.clearTimeout(timer);
        timer = Js.timeout(() -> {
            timer = -1;
            resolve();
            Js.timeout(TouchLayout::resolve, 400);
        }, 60);
    }

    /** 重新擺放觸控按鈕，避開重疊（原 resolveTouchOverlaps）。 */
    public static void resolve() {
        if (!active()) return;
        apply(); // 每次都從存檔／預設的位置開始
        JSObject L = lay();
        double[] sb = safeBox();
        List<double[]> zones = keepOut();
        List<String> vis = new ArrayList<>();
        for (String id : TC) if (Dom.shown($(id))) vis.add(id);
        List<String> order = new ArrayList<>();
        for (String id : FIXED) if (vis.contains(id)) order.add(id);
        for (String id : vis) if (!FIXED.contains(id) && !"tClutch".equals(id)) order.add(id);
        if (vis.contains("tClutch")) order.add("tClutch");
        List<double[]> hud = hudRects(GUARD_HUD), start = hudRects(GUARD_START);
        {
            // 無線電訊息的位置一直保留（沒有訊息時也是）
            Dom.El rd = $("radio");
            double cx = Dom.cssNum(rd, "left"), mw = Dom.cssNum(rd, "maxWidth"), ty = Dom.cssNum(rd, "top");
            if (Double.isNaN(mw) || mw == 0) mw = 320;
            if (!Double.isNaN(cx) && !Double.isInfinite(cx) && !Double.isNaN(ty) && !Double.isInfinite(ty))
                hud.add(new double[] {cx - mw / 2, ty, cx + mw / 2, ty + 48});
        }
        List<double[]> placed = new ArrayList<>();
        List<String> movedCustom = new ArrayList<>();
        Map<String, double[]> spotOf = new HashMap<>();
        for (String id : order) {
            Dom.El el = $(id);
            double[][] r = {ctl(el)};
            Bad bad = q -> q[0] < sb[0] || q[1] < sb[1] || q[2] > sb[2] || q[3] > sb[3] || any(placed, q, GAP) || any(hud, q, GAP) || any(zones, q, 0)
                    || !"tX".equals(id) && !"tOT".equals(id) && any(start, q, GAP);
            double[] steer = spotOf.get("tWheel");
            if (steer == null) {
                double[] a = spotOf.get("tLeft"), b = spotOf.get("tRight");
                steer = a != null && b != null ? new double[] {Math.min(a[0], b[0]), Math.min(a[1], b[1]), Math.max(a[2], b[2]), Math.max(a[3], b[3])}
                        : a != null ? a : b;
            }
            if ("tClutch".equals(id) && steer != null && (item(L, "tClutch") == null || bad.is(r[0]))) {
                double[] w = steer;
                double cw = r[0][2] - r[0][0], ch = r[0][3] - r[0][1], G = GAP + 4, mid = (w[0] + w[2]) / 2;
                double[][] cand = {{w[2] + G, w[3] - ch}, {w[2] + G, (w[1] + w[3] - ch) / 2}, {w[0], w[1] - G - ch}, {mid - cw / 2, w[1] - G - ch}, {w[2] - cw, w[1] - G - ch}};
                for (double[] c : cand) {
                    double[] q = {c[0], c[1], c[0] + cw, c[1] + ch};
                    if (!bad.is(q)) {
                        if (item(L, "tClutch") != null) movedCustom.add(NAME.get(id));
                        moveBy(el, q[0] - r[0][0], q[1] - r[0][1]);
                        r[0] = q;
                        break;
                    }
                }
            }
            if (!FIXED.contains(id) && bad.is(r[0])) {
                double[] best = null;
                double maxR = Math.max(Dom.width(), Dom.height());
                for (int rad = 6; rad <= maxR && best == null; rad += 6) {
                    int n = Math.max(8, Math.round(rad / 6f));
                    for (int k = 0; k < n; k++) {
                        double a = (double) k / n * Math.PI * 2;
                        double dx = Math.round(Math.cos(a) * rad), dy = Math.round(Math.sin(a) * rad);
                        double[] q = {r[0][0] + dx, r[0][1] + dy, r[0][2] + dx, r[0][3] + dy};
                        if (!bad.is(q)) {
                            best = new double[] {dx, dy};
                            break;
                        }
                    }
                }
                if (best != null) {
                    moveBy(el, best[0], best[1]);
                    r[0] = new double[] {r[0][0] + best[0], r[0][1] + best[1], r[0][2] + best[0], r[0][3] + best[1]};
                    if (item(L, id) != null) movedCustom.add(NAME.get(id));
                }
            }
            placed.add(r[0]);
            spotOf.put(id, r[0]);
        }
        if (!movedCustom.isEmpty() && !notified) {
            notified = true;
            if (toast != null) toast.accept(movedCustom.size() + " 個自訂按鈕和其他元件重疊，已暫時移到最近的空位");
        }
    }

    private interface Bad {
        boolean is(double[] q);
    }

    private static boolean any(List<double[]> list, double[] q, double g) {
        for (double[] p : list) if (hit(q, p, g)) return true;
        return false;
    }

    /** 移動 dx、dy 像素（只在執行時，存檔不改）。 */
    private static void moveBy(Dom.El el, double dx, double dy) {
        double l = Dom.cssNum(el, "left"), t = Dom.cssNum(el, "top");
        el.getStyle().setProperty("left", (l + dx) + "px");
        el.getStyle().setProperty("top", (t + dy) + "px");
        el.getStyle().setProperty("right", "auto");
        el.getStyle().setProperty("bottom", "auto");
    }

    /**
     * 比賽中每 0.5 秒檢查一次（原 tickTouchGuard）：面板變大、按鈕出現、換了視角之後，只要有按鈕離其他東西不到 8 px
     * 或超出安全區，就重新擺放。
     */
    public static void guardTick(double dt) {
        if ((guardT -= dt) > 0) return;
        guardT = 0.5;
        if (!active()) return;
        double[] sb = safeBox();
        List<double[]> zones = keepOut(), hud = hudRects(GUARD_HUD), start = hudRects(GUARD_START);
        List<String> ids = new ArrayList<>();
        List<double[]> ctl = new ArrayList<>();
        for (String id : TC) {
            Dom.El e = $(id);
            if (e != null && Dom.shown(e)) {
                ids.add(id);
                ctl.add(ctl(e));
            }
        }
        for (int k = 0; k < ctl.size(); k++) {
            if (FIXED.contains(ids.get(k))) continue;
            double[] q = ctl.get(k);
            boolean bad = q[0] < sb[0] || q[1] < sb[1] || q[2] > sb[2] || q[3] > sb[3] || any(hud, q, GAP - 0.5) || any(zones, q, 0)
                    || !"tX".equals(ids.get(k)) && !"tOT".equals(ids.get(k)) && any(start, q, GAP - 0.5);
            for (int m = 0; m < ctl.size() && !bad; m++) if (m != k && hit(q, ctl.get(m), GAP - 0.5)) bad = true;
            if (bad) {
                resolve();
                return;
            }
        }
    }
}
