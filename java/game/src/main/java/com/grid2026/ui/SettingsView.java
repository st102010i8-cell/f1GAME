package com.grid2026.ui;

import com.grid2026.audio.Engine;
import com.grid2026.audio.Voice;
import com.grid2026.bridge.Dom;
import com.grid2026.bridge.Js;
import com.grid2026.bridge.Json;
import com.grid2026.bridge.Storage;
import com.grid2026.car.Phy;
import com.grid2026.energy.Ers;
import com.grid2026.input.Controls;
import com.grid2026.input.Tilt;
import com.grid2026.input.TouchEdit;
import com.grid2026.render.Gfx;
import com.grid2026.save.Settings;
import org.teavm.jso.JSObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 設定畫面（原 js/screens.js 的 settings 區塊）：快速設定、按鍵、操作、車輛調校、輔助五個分頁。
 *
 * <p>同一時間只有一個分頁放著控制項（元素 id 不會重複）；每一列的 HTML 與原版逐字相同。分組可以收合，
 * 哪幾組開著在頁面開著的期間記住。按鍵設定：點格子再按新的鍵，Esc 取消、Backspace 清除，
 * 同一個鍵只能對應一個動作（別的動作上的同一個鍵會被清掉）。設定代碼：grid26.settings 的內容加上車手名稱，
 * 編成一串 G26. 開頭的文字，換裝置時貼上就能還原（套用後重新載入）。
 */
public final class SettingsView {
    private SettingsView() {
    }

    private static final String[] TABS = {"quick", "keys", "pad", "assist", "setup", "aids"};
    private static String curTab = "quick";
    /** 從哪個畫面打開（"menu"、"trackScreen"、"pause"）。 */
    private static String from;
    /** 等待按鍵的動作與欄位（null = 沒有在等）。 */
    private static String capA;
    private static int capSl;
    private static final Map<String, Boolean> GRP_OPEN = new HashMap<>();

    static void install() {
        guardRanges();
        for (String t : TABS) Dom.on(Dom.byId("tab-" + t), "click", e -> tab(t), false);
        Dom.on(Dom.byId("openSet1"), "click", e -> open("menu", null), false);
        Dom.on(Dom.byId("openSet2"), "click", e -> open("trackScreen", null), false);
        Dom.on(Dom.byId("openSet3"), "click", e -> open("pause", null), false);
        Dom.on(Dom.byId("closeSet"), "click", e -> close(), false);
    }

    public static boolean isOpen() {
        return !Dom.byId("settings").isHidden();
    }

    /** 打開設定（原 openSettings）；tab 不是 null 時直接切到那個分頁。 */
    public static void open(String fromScreen, String tab) {
        from = fromScreen;
        Dom.byId("settings").setHidden(false);
        if (tab != null) tab(tab);
        else render();
    }

    /** 配置編輯器按「完成」：回到設定畫面（原 show('settings',true);renderSettings()）。 */
    public static void reopen() {
        Dom.byId("settings").setHidden(false);
        render();
    }

    public static void close() {
        capA = null;
        PadTab.cancel();
        Dom.body().getClassList().remove("mirPeek");
        Dom.byId("settings").setHidden(true);
    }

    static String tabName() {
        return curTab;
    }

    /** 往左／往右一個分頁（手把的 LB／RB）。 */
    static void stepTab(int d) {
        for (int i = 0; i < TABS.length; i++) if (TABS[i].equals(curTab)) {
            tab(TABS[(i + d + TABS.length) % TABS.length]);
            return;
        }
    }

    /** 說明文字裡的按鍵：玩家實際設定的按鍵；用觸控時是畫面上的按鈕。 */
    private static String act(String action, String touch) {
        return com.grid2026.input.Pad.touchHints() ? touch : " " + Hud.keyHtml(action) + " ";
    }

    private static void tab(String t) {
        PadTab.cancel();
        capA = null;
        if (!t.equals(curTab)) Dom.scrollTop(Dom.byId("settings"), 0); // 換分頁從最上面看起
        curTab = t;
        for (String x : TABS) {
            Dom.byId("tab-" + x).setAttribute("aria-selected", String.valueOf(x.equals(t)));
            Dom.byId("pane-" + x).setHidden(!x.equals(t));
        }
        render();
    }

    /** 設定畫面右上角的 FPS 與畫質（原 main.js 每半秒寫一次）。 */
    public static void stat(String fps) {
        if (isOpen()) Dom.byId("setStat").setTextContent(fps + " FPS | " + Gfx.qualityName());
    }

    // ================= 按鍵擷取（原 input.js 開頭） =================
    /** 等待按鍵時吃掉這個按鍵；傳回 true 表示已處理。 */
    public static boolean captureKey(Dom.Ev e) {
        if (capA == null) {
            if (!"Escape".equals(e.getCode()) || !PadTab.cancel()) return false; // 正在等手把按鍵：Esc 取消
            e.preventDefault();
            render();
            return true;
        }
        e.preventDefault();
        e.stopPropagation();
        if ("Escape".equals(e.getCode())) {
            capA = null;
            render();
            return true;
        }
        JSObject keys = Js.get(Settings.s, "keys");
        if ("Backspace".equals(e.getCode())) Js.setNull(Js.get(keys, capA), capSl);
        else {
            for (String k : Js.keys(keys)) {
                JSObject arr = Js.get(keys, k);
                if (arr == null || !Js.isArray(arr)) continue;
                for (int i = 0; i < Js.len(arr); i++) {
                    JSObject c = Js.at(arr, i);
                    if (c != null && !Js.isNull(c) && Js.asString(c).equals(e.getCode())) Js.setNull(arr, i);
                }
            }
            Js.setStr(Js.get(keys, capA), capSl, e.getCode());
        }
        capA = null;
        Settings.save();
        render();
        return true;
    }

    /** 按鍵名稱（原 keyName）。 */
    static String keyName(String c) {
        if (c == null || c.isEmpty()) return "未設定";
        switch (c) {
            case "Space": return "空白鍵";
            case "ShiftLeft": return "左 Shift";
            case "ShiftRight": return "右 Shift";
            case "ControlLeft": return "左 Ctrl";
            case "ControlRight": return "右 Ctrl";
            case "AltLeft": return "左 Alt";
            case "AltRight": return "右 Alt";
            case "ArrowUp": return "↑";
            case "ArrowDown": return "↓";
            case "ArrowLeft": return "←";
            case "ArrowRight": return "→";
            case "Escape": return "Esc";
            case "Enter": return "Enter";
            case "Tab": return "Tab";
            case "PageUp": return "PgUp";
            case "PageDown": return "PgDn";
            case "Backspace": return "Backspace";
            case "Equal": return "=";
            case "Minus": return "-";
            case "Comma": return ",";
            case "Period": return ".";
            case "Slash": return "/";
            case "Backslash": return "\\";
            case "Semicolon": return ";";
            case "Quote": return "'";
            case "BracketLeft": return "[";
            case "BracketRight": return "]";
            case "Backquote": return "`";
            default: break;
        }
        if (c.startsWith("Key")) return c.substring(3);
        if (c.startsWith("Digit")) return c.substring(5);
        if (c.startsWith("Numpad")) return "數字鍵 " + c.substring(6);
        return c;
    }

    // ================= 共用 =================
    /** 一排選項按鈕（原 segHTML）。 */
    /** 判罰的嚴謹程度的按鈕（比賽設定、生涯、設定頁共用；4.0.0-alpha.117）。 */
    static String[][] judges() {
        String[][] o = new String[com.grid2026.race.Judge.ALL.length][];
        for (int i = 0; i < o.length; i++) o[i] = new String[] {com.grid2026.race.Judge.ALL[i].key, com.grid2026.race.Judge.ALL[i].name};
        return o;
    }

    static String seg(String id, String cur, String[][] o) {
        StringBuilder b = new StringBuilder("<div class=\"seg\" id=\"").append(id).append("\">");
        for (String[] x : o)
            b.append("<button type=\"button\" id=\"").append(id).append('-').append(x[0]).append("\" data-v=\"").append(x[0]).append("\" aria-pressed=\"").append(x[0].equals(cur))
                    .append("\">").append(x[1]).append("</button>");
        return b.append("</div>").toString();
    }

    interface Pick {
        void pick(String v);
    }

    /** 點選項：改設定、存檔、重畫（原 bindSeg）。 */
    private static void bindSeg(String id, Pick fn) {
        Dom.El el = Dom.byId(id);
        if (el == null) return;
        for (int i = 0; i < el.getChildElementCount(); i++) {
            Dom.El b = Dom.child(el, i);
            Dom.on(b, "click", e -> {
                fn.pick(b.getAttribute("data-v"));
                Settings.save();
                render();
            }, false);
        }
    }

    private static Dom.El rng;
    private static String rngV;

    /** 手指從滑桿上開始捲動時，瀏覽器在按下的那一刻就改了數值：先記下原值，變成捲動（pointercancel）就還原。 */
    static void guardRanges() {
        Dom.onCapture(Dom.window(), "pointerdown", e -> {
            rng = "touch".equals(e.getPointerType()) ? Dom.closest(e.getTarget(), ".ov input[type=range]") : null;
            rngV = rng == null ? null : rng.getValue();
        }, true);
        Dom.onCapture(Dom.window(), "pointerup", e -> rng = null, true);
        Dom.onCapture(Dom.window(), "pointercancel", e -> {
            Dom.El r = rng;
            rng = null;
            if (r == null || rngV.equals(r.getValue())) return;
            r.setValue(rngV);
            Dom.fire(r, "input");
        }, true);
    }

    private static void onIn(String id, Dom.Handler f) {
        Dom.El e = Dom.byId(id);
        if (e != null) Dom.on(e, "input", f, false);
    }

    private static String n(double v) {
        return Menus.num(v);
    }

    private static String f2(double v) {
        return Js.fixed(v, 2);
    }

    /** assist 欄位（null/undefined → NaN）。 */
    private static double an(String k) {
        return Settings.an(k);
    }

    private static String vol() {
        double v = an("vol");
        return n(Double.isNaN(v) ? 70 : v);
    }

    private static boolean off(String k) {
        return Js.isFalse(Settings.assist(), k);
    }

    private static String or(String v, String d) {
        return v == null || v.isEmpty() ? d : v;
    }

    /** 設定分組可以收合（原 grpWrap）；def = 第一次打開時要不要展開。 */
    private static void grpWrap(Dom.El pane, String key, int g, String title, List<Dom.El> nodes, boolean def) {
        String id = key + g;
        Dom.El d = Dom.create("details");
        d.setClassName("grp");
        Boolean o = GRP_OPEN.get(id);
        if (o == null ? def : o) d.setOpen(true);
        int cnt = 0;
        for (Dom.El x : nodes) if (x != null && (x.getClassList().contains("srow") || x.getClassList().contains("krow"))) cnt++;
        d.setInnerHTML("<summary>" + title + "<span class=\"cnt\">" + cnt + " 項</span></summary><div class=\"gbody\"></div>");
        Dom.El body = Dom.child(d, 1);
        for (Dom.El x : nodes) if (x != null) body.appendChild(x);
        double born = Js.now();
        Dom.on(d, "toggle", e -> {
            GRP_OPEN.put(id, d.isOpen());
            if (Js.now() - born < 150) return; // 重畫時預設展開也會送出這個事件：不是玩家點的，不要捲動
            // 3.4：展開後自動捲到讓展開的內容看得到（手機上最下面的區塊展開時常常在畫面外）
            if (d.isOpen()) Js.timeout(() -> {
                Dom.El ov = Dom.byId("settings"), tabs = Dom.query("#settings .tabs");
                // 手機上分頁列固定在上面（sticky），要扣掉它的高度
                double th = tabs != null && Dom.body().getClassList().contains("compact") ? tabs.getOffsetHeight() : 0;
                Dom.revealIn(d, ov, th);
            }, 30);
        }, false);
        pane.appendChild(d);
    }

    /** 把分頁裡的 .srow 依分組包起來（原 groupRows）：{標題, 列索引…, 預設展開}。 */
    private static void groupRows(Dom.El pane, String key, Object[][] groups) {
        List<Dom.El> rows = new ArrayList<>();
        for (int i = 0; i < pane.getChildElementCount(); i++) {
            Dom.El c = Dom.child(pane, i);
            if (c.getClassList().contains("srow")) rows.add(c);
        }
        for (int g = 0; g < groups.length; g++) {
            int[] idx = (int[]) groups[g][1];
            List<Dom.El> l = new ArrayList<>();
            for (int i : idx) l.add(i < rows.size() ? rows.get(i) : null);
            grpWrap(pane, key, g, (String) groups[g][0], l, (Boolean) groups[g][2]);
        }
    }

    /** 「手把」分頁：即時測試留在最上面，其他分成兩組。 */
    private static void groupPad(Dom.El p) {
        List<Dom.El> map = new ArrayList<>(), feel = new ArrayList<>();
        boolean end = false;
        for (int i = 1; i < p.getChildElementCount(); i++) {
            Dom.El c = Dom.child(p, i);
            (end ? feel : map).add(c);
            if ("padMapEnd".equals(c.getId())) end = true;
        }
        grpWrap(p, "pd", 0, "按鍵對應", map, true);
        grpWrap(p, "pd", 1, "手感與震動", feel, true);
    }

    private static Object[] grp(String t, int[] idx, boolean def) {
        return new Object[] {t, idx, def};
    }

    // ================= 各列的 HTML（與原版相同） =================
    private static String rowGfx() {
        return "<div class=\"srow\"><div class=\"lbl\">畫面畫質</div>" + seg("sGfx", or(Settings.a("gfx"), "mid"), new String[][] {{"low", "低 省電流暢"}, {"mid", "中 均衡"}, {"high", "高 高畫質"}, {"cine", "電影 最高"}})
                + "<p><b>低</b> 解析度較低、無陰影特效，只放主看台與第 1 彎看台（觀眾是貼圖、不會動），影子是車底的貼片，最省電 · <b>中</b> 清晰（手機約 2.5 倍）、全部看台，近處觀眾會晃動、車子經過時起身，車子有即時影子 · <b>高</b> 最清晰（手機用到螢幕本身的解析度）、大樓看台與樹木也有影子，觀眾揮手揮旗、起跑超車衝線全場歡呼、大螢幕即時排名與完整特效 · <b>電影</b> 影子最細緻；<b>比較耗電，裝置會發熱</b>，建議接電源或用新的裝置。</p></div>";
    }

    private static String rowCamFx() {
        return "<div class=\"srow\"><div class=\"lbl\">鏡頭速度感</div>" + seg("sCamFx", off("camFx") ? "off" : "on", new String[][] {{"on", "開"}, {"off", "關"}})
                + "<p>追尾視角：車速越快視野越寬，煞車時鏡頭靠近，高速與壓路緣時輕微震動。容易暈的話可以關掉。</p></div>";
    }

    private static String rowStands() {
        return "<div class=\"srow\"><div class=\"lbl\">看台與觀眾</div>" + seg("sStands", off("stands") ? "off" : "on", new String[][] {{"on", "顯示"}, {"off", "隱藏"}})
                + "<p>主看台、彎道看台、草坡觀眾區與街道賽陽台。可以關掉，比較有無看台時的 FPS。</p></div>";
    }

    private static String rowCrowdSnd() {
        return "<div class=\"srow\"><div class=\"lbl\">觀眾歡呼聲</div>" + seg("sCrowdSnd", off("crowdSnd") ? "off" : "on", new String[][] {{"on", "開"}, {"off", "關"}})
                + "<p>接近大看台時聽得到觀眾聲，起跑、超車、衝線時更響；跟著引擎聲的音量與開關。</p></div>";
    }

    private static String rowFps() {
        double f = an("fps");
        String cur = Double.isNaN(f) || f == 0 ? "0" : n(f);
        return "<div class=\"srow\"><div class=\"lbl\">畫面更新率上限</div>" + seg("sFps", cur, new String[][] {{"0", "不限制"}, {"60", "60 FPS"}, {"30", "30 FPS 省電"}})
                + "<p>發熱或想省電時選 30／60。跑不到目標更新率時會自動降低解析度。</p></div>";
    }

    private static String rowPerf() {
        return "<div class=\"srow\"><div class=\"lbl\">顯示效能資訊</div>" + seg("sPerf", Settings.ab("perf") ? "on" : "off", new String[][] {{"off", "關閉"}, {"on", "開啟"}})
                + "<p>比賽與計時賽進行中，在畫面左側（可在「調整觸控配置」移動）顯示 FPS、平均與最長的每格耗時、每格的 JS 耗時、近 4 秒的每格耗時圖（紅線是 33 毫秒）與超過 33 毫秒的格數，以及物理每秒步數、繪製呼叫數、三角形數、解析度倍率。選單、設定、暫停與結算不顯示。</p></div>"
                + "<div class=\"srow\"><div class=\"lbl\">選單也顯示效能資訊</div>" + seg("sPerfM", Settings.ab("perfMenu") ? "on" : "off", new String[][] {{"off", "關閉"}, {"on", "開啟"}})
                + "<p>要先打開「顯示效能資訊」。選車隊、選賽道時放在畫面下方中央，手機與設定、暫停、結算畫面改成最上緣的一行，不會蓋住車隊與賽道清單，也不會擋到點擊。</p></div>";
    }

    private static String rowShow() {
        return "<div class=\"srow\"><div class=\"lbl\">選車展示動畫</div>" + seg("sShow", off("showcase") ? "off" : "on", new String[][] {{"on", "開"}, {"off", "關（靜態車庫）"}})
                + "<p>進入選車隊畫面時鐵捲門升起、燈光亮起、鏡頭推進並環繞；換車隊時舊車退出、新車開進。點一下畫面可跳過開場。選賽道畫面的空拍鏡頭會沿著賽道慢慢飛行；關閉時改成一個固定的俯瞰畫面，所有過場都改成 0.2 秒的淡入淡出。系統開啟「減少動態效果」時一律使用靜態畫面。</p></div>";
    }

    private static String rowPodium() {
        return "<div class=\"srow\"><div class=\"lbl\">頒獎典禮</div>" + seg("sPod", or(Settings.a("podium"), "full"), new String[][] {{"full", "完整"}, {"short", "精簡"}, {"off", "關閉"}})
                + "<p>正賽結束後、結算表之前播放。<b>完整</b> 約 25 秒（第四名以後約 15 秒） · <b>精簡</b> 約 8 秒 · <b>關閉</b> 不播放，結算時前三名直接站在頒獎台上 · 右上角「略過」、Enter 或 Esc 直接看結算表，結算表可以重看。系統開啟「減少動態效果」時鏡頭固定、紙片變少。</p></div>";
    }

    private static String rowSteerMode() {
        return "<div class=\"srow\"><div class=\"lbl\">觸控轉向模式</div>" + seg("sSteerMode", or(Settings.a("steerMode"), "drag"), new String[][] {{"drag", "左右滑動"}, {"rotate", "旋轉方向盤"}, {"buttons", "左右按鍵"}, {"tilt", "傾斜手機"}})
                + "<p><b>滑動</b> 按住左右拖 · <b>旋轉</b> 繞中心轉 · <b>按鍵</b> 按住 ◀ 或 ▶（兩鍵可在「調整觸控配置」分開擺放、各自調大小） · <b>傾斜</b> 把手機當方向盤轉。</p>" + tiltHtml() + "</div>";
    }

    /** 選了傾斜轉向才出現的選項（和「觸控轉向模式」同一列，不影響分組的列號）。 */
    private static String tiltHtml() {
        if (!Tilt.selected()) return "";
        return "<p id=\"tiltNow\" style=\"color:var(--signal)\">" + Tilt.status() + "</p><div class=\"lbl\">傾斜多少轉到底</div>" + seg("sTilt", n(Tilt.range()), new String[][] {{"25", "25° 靈敏"}, {"35", "35° 預設"}, {"45", "45° 細膩"}})
                + "<div class=\"row2\" style=\"margin-top:8px\"><button class=\"btn ghost\" id=\"tiltC\" type=\"button\">設為正中</button>"
                + (Tilt.zero() != 0 ? "<button class=\"btn ghost\" id=\"tiltR\" type=\"button\">改回水平</button>" : "") + "</div><p>手機水平就是直走。習慣歪著拿的人，用平常的姿勢拿好再按「設為正中」。</p>";
    }

    private static void bindTilt() {
        if (!Tilt.selected()) return;
        bindSeg("sTilt", v -> Settings.setA("tiltMax", Js.parseFloat(v)));
        Dom.on(Dom.byId("tiltC"), "click", e -> {
            if (Tilt.center()) {
                Settings.save();
                render();
            } else Dom.byId("tiltNow").setTextContent(Tilt.live() ? "手機歪太多了，拿好再按一次。" : Tilt.status());
        }, false);
        Dom.El r = Dom.byId("tiltR");
        if (r != null) Dom.on(r, "click", e -> {
            Settings.setA("tiltZero", 0);
            Settings.save();
            render();
        }, false);
        tiltLoop(++tiltRun);
    }

    private static int tiltRun;

    /** 設定開著時即時顯示角度；重畫或關掉就停。 */
    private static void tiltLoop(int run) {
        Js.timeout(() -> {
            Dom.El el = Dom.byId("tiltNow");
            if (run != tiltRun || el == null || !isOpen()) return;
            if (Tilt.live()) el.setTextContent(Tilt.status());
            tiltLoop(run);
        }, 150);
    }

    private static String rowWeight() {
        double w = com.grid2026.util.JsMath.or(an("weight"), 1);
        return "<div class=\"srow\"><div class=\"lbl\">方向盤重量 <b id=\"wgtV\">" + f2(w) + "×</b></div><input type=\"range\" id=\"sWgt\" min=\"0.6\" max=\"1.6\" step=\"0.1\" value=\"" + Js.numStr(w)
                + "\"><p>越大越沉穩、跟手越慢；車速越快本來就越重。</p></div>";
    }

    /** 第一人稱儀表（4.0）：wheel = 只看方向盤的螢幕（預設）、small、bar；以前選過精簡條的人沿用。 */
    static String cockpitGauge() {
        return or(Settings.a("cpDash"), "bar".equals(Settings.a("cpGauge")) ? "bar" : "wheel");
    }

    private static String rowCpG() {
        return "<div class=\"srow\"><div class=\"lbl\">第一人稱儀表</div>" + seg("sCpG", cockpitGauge(), new String[][] {{"wheel", "方向盤螢幕"}, {"small", "小型轉速表"}, {"bar", "精簡檔位／時速條"}})
                + "<p><b>方向盤螢幕</b> 檔位、時速、電量、轉速與直線／彎道模式都在方向盤上，畫面最乾淨；起跑時仍會顯示轉速表。</p></div>";
    }

    private static String rowMirror() {
        return "<div class=\"srow\"><div class=\"lbl\">後照鏡</div>" + seg("sMirror", mirrorMode(), new String[][] {{"off", "關閉"}, {"auto", "自動"}, {"top", "畫面上方"}})
                + "<p><b>自動</b> 駕駛艙視角看車上的左右後照鏡，追尾與車頂視角在畫面上方顯示寬幅後視畫面 · <b>畫面上方</b> 所有視角都在上方顯示後視畫面（可在「調整觸控配置」拖曳、縮放）。"
                + "鏡中左右與真的後照鏡相同：從左後方超車的車出現在鏡子左邊。只在比賽與計時賽中出現；低畫質每 2 格更新一次，FPS 不足時會先降低後照鏡解析度。</p></div>";
    }

    // ================= 3.4：後照鏡大小、位置、透明度 =================
    private static final double[] MIR_PRE = {0.75, 1.0, 1.3};
    private static final String[] MIR_PRE_K = {"s", "m", "l"};

    private static String mirProf() {
        return Dom.body().getClassList().contains("compact") ? "手機" : "平板／電腦";
    }

    private static String mirPreset(double v) {
        for (int i = 0; i < MIR_PRE.length; i++) if (Math.abs(v - MIR_PRE[i]) < 0.001) return MIR_PRE_K[i];
        return "";
    }

    private static String rowMirrorSize() {
        double v = com.grid2026.input.MirrorBox.size();
        return "<div class=\"srow mir\"><div class=\"lbl\">後照鏡大小（" + mirProf() + "） <b id=\"mirSzV\">" + Math.round(v * 100) + "%</b></div>"
                + seg("sMirSz", mirPreset(v), new String[][] {{"s", "小"}, {"m", "中"}, {"l", "大"}})
                + "<input type=\"range\" id=\"sMirSzR\" min=\"0.5\" max=\"1.5\" step=\"0.05\" value=\"" + Js.numStr(v) + "\" aria-label=\"後照鏡大小微調\">"
                + "<p>畫面上方的後視畫面。手機 100% 約畫面寬的 18%、平板 300 px；手機與平板分開記錄。比賽中暫停後在這裡調整，畫面會即時預覽。</p></div>";
    }

    private static String rowMirrorPos() {
        return "<div class=\"srow mir\"><div class=\"lbl\">後照鏡位置（" + mirProf() + "）</div>"
                + seg("sMirPos", com.grid2026.input.MirrorBox.pos(), new String[][] {{"top", "上方置中"}, {"tl", "左上"}, {"tr", "右上"}, {"custom", "自訂"}})
                + "<p>上方置中在無線電訊息下方；左上在名次表右邊；右上在計時面板左邊。<b>自訂</b>：到「調整觸控配置」拖曳後照鏡（拖過就自動變成自訂）。</p>"
                + "<button class=\"btn ghost\" id=\"mirReset\" type=\"button\" style=\"margin-top:8px\">重設後照鏡位置</button></div>";
    }

    private static String rowMirrorAlpha() {
        double a = com.grid2026.input.MirrorBox.alpha();
        return "<div class=\"srow mir\"><div class=\"lbl\">後照鏡透明度 <b id=\"mirAV\">" + Math.round(a * 100) + "%</b></div>"
                + "<input type=\"range\" id=\"sMirA\" min=\"0.6\" max=\"1\" step=\"0.05\" value=\"" + Js.numStr(a) + "\" aria-label=\"後照鏡透明度\">"
                + "<p>100% 完全不透明；調低可以透過後視畫面看到後面的賽道。</p></div>";
    }

    private static int peekTimer = -1;

    /** 暫停中調整後照鏡：設定畫面先淡出 1.6 秒（只留後照鏡的選項），看得到比賽畫面上的後照鏡即時變化。 */
    private static void peek() {
        if (!Game.inRace() || !Game.paused()) return;
        Dom.body().getClassList().add("mirPeek");
        if (peekTimer >= 0) Dom.clearTimeout(peekTimer);
        peekTimer = Js.timeout(() -> {
            peekTimer = -1;
            Dom.body().getClassList().remove("mirPeek");
        }, 1600);
    }

    /** 正在預覽後照鏡（主迴圈這段時間在暫停的比賽畫面上畫後照鏡）。 */
    public static boolean peeking() {
        return Dom.body().getClassList().contains("mirPeek");
    }

    private static void bindMirrorAdj() {
        bindSeg("sMirSz", v -> {
            for (int i = 0; i < MIR_PRE_K.length; i++) if (MIR_PRE_K[i].equals(v)) com.grid2026.input.MirrorBox.setSize(MIR_PRE[i]);
            peek();
        });
        onIn("sMirSzR", e -> {
            double v = Js.parseFloat(Dom.byId("sMirSzR").getValue());
            com.grid2026.input.MirrorBox.setSize(v);
            Dom.byId("mirSzV").setTextContent(Math.round(v * 100) + "%");
            String pk = mirPreset(v);
            Dom.El sg = Dom.byId("sMirSz");
            for (int i = 0; i < sg.getChildElementCount(); i++) Dom.child(sg, i).setAttribute("aria-pressed", String.valueOf(Dom.child(sg, i).getAttribute("data-v").equals(pk)));
            peek();
        });
        bindSeg("sMirPos", v -> {
            if ("custom".equals(v)) { // 自訂：打開觸控配置編輯器、選好後照鏡
                Js.timeout(() -> {
                    TouchEdit.open();
                    TouchEdit.select(com.grid2026.input.MirrorBox.ID);
                }, 0);
                return;
            }
            com.grid2026.input.MirrorBox.setPos(v);
            peek();
        });
        onIn("sMirA", e -> {
            double v = Js.parseFloat(Dom.byId("sMirA").getValue());
            com.grid2026.input.MirrorBox.setAlpha(v);
            Dom.byId("mirAV").setTextContent(Math.round(v * 100) + "%");
            peek();
        });
        Dom.El r = Dom.byId("mirReset");
        if (r != null) Dom.on(r, "click", e -> {
            com.grid2026.input.MirrorBox.reset();
            render();
            peek();
        }, false);
    }

    /** 4.0.0-alpha.5：防鎖死煞車、鍵盤煞車漸進。 */
    private static String rowAbs() {
        String m = Settings.a("abs");
        return "<div class=\"srow\"><div class=\"lbl\">防鎖死煞車</div>" + seg("sAbs", "on".equals(m) || "off".equals(m) ? m : "auto", new String[][] {{"auto", "自動"}, {"on", "開"}, {"off", "關"}})
                + "<p>一邊煞車一邊轉彎時，自動放掉一部分煞車，讓車頭轉得進去；直線煞車不受影響。介入時煞車條旁亮「ABS」，細線是你踩的位置。"
                + "<b>自動</b> 只在用鍵盤煞車時作用 · <b>開</b> 觸控與手把也作用 · <b>關</b> 完全照你踩的：煞車太重時轉不進彎，要在入彎前先放掉一部分煞車。計時賽成績會標出那一圈有沒有介入。</p></div>"
                + "<div class=\"srow\"><div class=\"lbl\">鍵盤煞車漸進</div>" + seg("sBrkRamp", off("brkRamp") ? "off" : "on", new String[][] {{"off", "關（一按全煞車）"}, {"on", "開（約 0.15 秒到全煞車）"}})
                + "<p>輕點就能只煞一點點，入彎前比較好控制；放開約 0.08 秒歸零。</p></div>";
    }

    private static String rowLookBack() {
        return "<div class=\"srow\"><div class=\"lbl\">向後看</div>" + seg("sLookBack", "toggle".equals(Settings.a("lookBack")) ? "toggle" : "hold", new String[][] {{"hold", "按住"}, {"toggle", "按一下切換"}})
                + "<p>預設按 B（可在「按鍵」分頁更換），觸控用「向後看」按鈕。<b>按住</b> 放開就看回前方 · <b>切換</b> 按一下看後面、再按一下回來。看後方時畫面上方顯示「後方」，操作照常，賽車線仍只畫前方。</p></div>";
    }

    /** 後照鏡設定（off／auto／top；不認得的值當作 auto）。 */
    private static String mirrorMode() {
        String m = Settings.a("mirror");
        return "off".equals(m) || "top".equals(m) ? m : "auto";
    }

    /** 安全車：偶爾、每場都有、關。 */
    private static String rowSafety() {
        return "<div class=\"srow\"><div class=\"lbl\">安全車</div>" + seg("sSafety", com.grid2026.race.Options.sc, new String[][] {{"some", "偶爾"}, {"always", "每場都有"}, {"off", "關"}})
                + "<p>有車停在賽道上時全場減速、不可超車，差距重新拉近，再重新起跑。車隊會幫你限速；超過別人要讓回去，沒讓回才罰時。用在正賽、錦標賽與生涯，下一場開始生效。</p></div>";
    }

    /** 3.6：計時賽的幽靈車：開關、透明度。 */
    private static String rowGhost() {
        int op = (int) Math.round(com.grid2026.render.GhostCar.opacity() * 100);
        return "<div class=\"srow\"><div class=\"lbl\">幽靈車（計時賽）</div>" + seg("sGhost", off("ghost") ? "off" : "on", new String[][] {{"on", "開"}, {"off", "關"}})
                + "<p>半透明的車重播這條賽道你最快的一圈，跟你同時過線出發，計時面板顯示即時差距（領先綠、落後紅）。沒有碰撞，不影響圈速。每條賽道存一圈，刷新個人最佳時換掉；在排行榜可以刪除。</p></div>"
                + "<div class=\"srow\"><div class=\"lbl\">幽靈車透明度 <b id=\"ghV\">" + op + "%</b></div><input type=\"range\" id=\"sGhostOp\" min=\"15\" max=\"80\" step=\"5\" value=\"" + op
                + "\"><p>數字越大越清楚；離你的車很近時會自動變得更透明。</p></div>";
    }

    private static String rowLine() {
        return "<div class=\"srow\"><div class=\"lbl\">賽車線顯示</div>" + seg("sLine", or(Settings.a("line"), "full"), new String[][] {{"full", "完整顯示"}, {"corner", "僅限彎道"}, {"off", "關閉"}})
                + "<p><b>綠</b> 全油門 · <b>黃</b> 準備煞車 · <b>紅</b> 立刻重煞；" + (com.grid2026.input.Pad.touchHints() ? "暫停選單裡也可以切換" : "按" + act("line", "") + "切換") + "。</p></div>";
    }

    private static String rowLineStyle() {
        return "<div class=\"srow\"><div class=\"lbl\">賽車線樣式</div>" + seg("sLineStyle", "flat".equals(Settings.a("lineStyle")) ? "flat" : "3d", new String[][] {{"3d", "立體"}, {"flat", "平面"}})
                + "<p><b>立體</b> 一節節 V 形箭頭、貼著路面起伏 · <b>平面</b> 連續光帶。低畫質時立體箭頭改用簡化形狀（無斜切、無側面光影）。</p></div>";
    }

    private static String rowVol() {
        return "<div class=\"srow\"><div class=\"lbl\">引擎聲 <b id=\"volV\">" + vol() + "%</b></div>" + seg("sMute", Engine.muted ? "off" : "on", new String[][] {{"on", "開"}, {"off", "關"}})
                + "<input type=\"range\" id=\"sVol\" min=\"0\" max=\"100\" step=\"5\" value=\"" + vol() + "\" style=\"margin-top:10px\"><p>各車隊引擎聲不同；選車時可試聽" + (com.grid2026.input.Pad.touchHints() ? "" : "，比賽中按" + act("mute", "") + "開關") + "。</p></div>"
                + "<div class=\"srow\"><div class=\"lbl\">無線電語音 <b id=\"rvolV\">" + n(Voice.vol()) + "%</b></div>" + seg("sRadioV", Voice.enabled() ? "on" : "off", new String[][] {{"on", "開"}, {"off", "關"}})
                + "<input type=\"range\" id=\"sRvol\" min=\"0\" max=\"100\" step=\"5\" value=\"" + n(Voice.vol()) + "\" style=\"margin-top:10px\"><p>比賽中只唸三種：何時進站、安全車、輪胎消耗，其他無線電只顯示文字。拉動音量可以試聽；引擎聲關閉時不會唸。</p></div>";
    }

    /** 快速、操作分頁共用的控制項事件（原 bindAssistCtl）。 */
    private static void bindAssistCtl() {
        JSObject A = Settings.assist();
        bindSeg("sGear", v -> Js.set(A, "gearbox", v));
        bindSeg("sLine", v -> Js.set(A, "line", v));
        bindSeg("sFps", v -> Js.set(A, "fps", Js.parseFloat(v)));
        bindSeg("sPerf", v -> Js.set(A, "perf", "on".equals(v)));
        bindSeg("sPerfM", v -> Js.set(A, "perfMenu", "on".equals(v)));
        bindSeg("sMute", v -> {
            Engine.setMuted("off".equals(v));
            Menus.renderEngBtn();
        });
        onIn("sVol", e -> {
            double v = Js.parseFloat(Dom.byId("sVol").getValue());
            Js.set(A, "vol", v);
            Dom.byId("volV").setTextContent(n(v) + "%");
            Settings.save();
        });
        bindSeg("sRadioV", v -> {
            Js.set(A, "radioV", "on".equals(v));
            if (Voice.enabled()) Voice.sample();
            else Voice.stop();
        });
        onIn("sRvol", e -> {
            double v = Js.parseFloat(Dom.byId("sRvol").getValue());
            Js.set(A, "radioVol", v);
            Dom.byId("rvolV").setTextContent(n(v) + "%");
            Settings.save();
            Voice.sample();
        });
        bindSeg("sGfx", v -> {
            Js.set(A, "gfx", v);
            Game.applyGfx();
        });
        bindSeg("sLock", v -> {
            Js.set(A, "wheelLock", Js.parseFloat(v));
            Controls.drawDz();
        });
        onIn("sDead", e -> {
            double v = Js.parseFloat(Dom.byId("sDead").getValue());
            Js.set(A, "dead", v);
            Dom.byId("deadV").setTextContent(n(v) + "%");
            Controls.drawDz();
            Settings.save();
        });
        bindSeg("sAero", v -> Js.set(A, "aero", v));
        bindSeg("sRamp", v -> Js.set(A, "ramp", "on".equals(v)));
        bindSeg("sTouch", v -> Js.set(A, "touch", v));
        bindSeg("sSteerMode", v -> {
            Js.set(A, "steerMode", v);
            Controls.applySteerMode();
        });
        bindTilt();
        bindSeg("sCpG", v -> Js.set(A, "cpDash", v));
        bindSeg("sCamFx", v -> Js.set(A, "camFx", "on".equals(v)));
        bindSeg("sPod", v -> Js.set(A, "podium", v));
        bindSeg("sShow", v -> {
            Js.set(A, "showcase", "on".equals(v));
            if (!"on".equals(v)) Garage.skip();
        });
        bindSeg("sStands", v -> {
            Js.set(A, "stands", "on".equals(v));
            Game.crowdGfx();
        });
        bindSeg("sCrowdSnd", v -> Js.set(A, "crowdSnd", "on".equals(v)));
        bindSeg("sMirror", v -> Js.set(A, "mirror", v));
        bindSeg("sLookBack", v -> Js.set(A, "lookBack", v));
        {
            Dom.El et = Dom.byId("editTouch");
            if (et != null) Dom.on(et, "click", e -> TouchEdit.open(), false);
        }
        onIn("sWgt", e -> {
            double v = Js.parseFloat(Dom.byId("sWgt").getValue());
            Js.set(A, "weight", v);
            Dom.byId("wgtV").setTextContent(f2(v) + "×");
            Settings.save();
        });
        onIn("sSteer", e -> {
            double v = Js.parseFloat(Dom.byId("sSteer").getValue());
            Js.set(A, "steer", v);
            Dom.byId("steerV").setTextContent(f2(v) + "×");
            Settings.save();
        });
    }

    /** 重畫目前的分頁（原 renderSettings）。 */
    public static void render() {
        for (String t : TABS) if (!t.equals(curTab)) Dom.byId("pane-" + t).setInnerHTML(""); // 只有一個分頁放控制項，元素 id 不會重複
        JSObject A = Settings.assist();
        if ("quick".equals(curTab)) {
            Dom.byId("pane-quick").setInnerHTML("<p class=\"note\" style=\"margin-bottom:6px\">最常調整的設定；其他選項在後面的分頁。</p>" + rowGfx() + rowCamFx() + rowStands() + rowFps() + rowPerf() + rowShow()
                    + rowSteerMode() + rowWeight() + rowCpG() + rowMirror() + rowLookBack() + rowLine() + rowLineStyle() + rowVol());
            bindAssistCtl();
            bindSeg("sLine", v -> Js.set(A, "line", v));
            bindSeg("sLineStyle", v -> {
                Js.set(A, "lineStyle", v);
                Screens.renderPause();
            });
            return;
        }
        if ("pad".equals(curTab)) {
            Dom.El p = Dom.byId("pane-pad");
            p.setInnerHTML(PadTab.html());
            PadTab.bind();
            groupPad(p);
            return;
        }
        if ("keys".equals(curTab)) {
            StringBuilder b = new StringBuilder("<p class=\"note\" style=\"margin-bottom:8px\">點一下按鍵格子，再按下新的鍵即可更換。Esc 取消，Backspace 清除。同一個鍵只能對應一個動作。</p>");
            JSObject keys = Js.get(Settings.s, "keys");
            for (String[] ac : Settings.ACTIONS) {
                b.append("<div class=\"krow\"><span>").append(ac[1]).append("</span>");
                JSObject arr = Js.get(keys, ac[0]);
                for (int sl = 0; sl < 2; sl++) {
                    JSObject cv = arr != null && Js.isArray(arr) ? Js.at(arr, sl) : null;
                    String c = cv != null && !Js.isNull(cv) ? Js.asString(cv) : null;
                    boolean w = ac[0].equals(capA) && capSl == sl;
                    b.append("<button type=\"button\" class=\"keyb").append(w ? " wait" : "").append(c != null && !c.isEmpty() ? "" : " empty").append("\" id=\"key-").append(ac[0]).append('-').append(sl)
                            .append("\" data-a=\"").append(ac[0]).append("\" data-sl=\"").append(sl).append("\">").append(w ? "按下按鍵…" : keyName(c)).append("</button>");
                }
                b.append("</div>");
            }
            b.append("<div class=\"row2\" style=\"margin-top:14px\"><button class=\"btn ghost\" id=\"resetKeys\" type=\"button\">恢復預設按鍵</button></div>")
                    .append("<div class=\"srow\" style=\"margin-top:18px\"><div class=\"lbl\">設定與進度備份</div><p>設定與進度都存在這個瀏覽器；換裝置、改從主畫面圖示開啟時用代碼還原。代碼包含設定、生涯與錦標賽進度、成就、每日挑戰、排行榜、各賽道的幽靈車（所以會比較長）。這台裝置已經有的生涯、成就和成績不會被蓋掉。</p><div class=\"row2\"><button class=\"btn\" id=\"cfgCopy\" type=\"button\">⧉ 複製設定代碼</button><button class=\"btn ghost\" id=\"cfgUse\" type=\"button\">⇩ 套用下方代碼</button></div><textarea id=\"cfgBox\" rows=\"3\" placeholder=\"把設定代碼貼在這裡，再按「套用下方代碼」\" autocomplete=\"off\" autocapitalize=\"off\" spellcheck=\"false\"></textarea><p class=\"note\" id=\"cfgMsg\" style=\"margin-top:6px\"></p></div>");
            Dom.El p = Dom.byId("pane-keys");
            p.setInnerHTML(b.toString());
            Dom.on(Dom.byId("cfgCopy"), "click", e -> {
                String code = Js.cfgCode(Settings.s, Storage.get("grid26.name"), com.grid2026.save.GhostStore.all()); // 3.6：包含各賽道的幽靈車
                Dom.El bx = Dom.byId("cfgBox");
                bx.setValue(code);
                bx.focus();
                Dom.select(bx);
                Js.copyText(code, () -> Dom.byId("cfgMsg").setTextContent("已複製到剪貼簿，貼到備忘錄保存即可。"), () -> Dom.byId("cfgMsg").setTextContent("代碼已放在上面的框裡，請全選後複製。"));
            }, false);
            Dom.on(Dom.byId("cfgUse"), "click", e -> {
                String code = Dom.byId("cfgBox").getValue();
                if (Js.cfgApply(code)) {
                    int[] g = com.grid2026.save.GhostStore.restore(Js.cfgGhosts(code));
                    int d = Js.cfgData(code);
                    Dom.byId("cfgMsg").setTextContent("已套用" + ((d & 1) != 0 ? "，匯入生涯進度" : (d & 2) != 0 ? "，保留這台裝置原本的生涯" : "") + ((d & 4) != 0 ? "，匯入排行榜" : "") + ((d & 8) != 0 ? "，匯入成就" : "") + ((d & 16) != 0 ? "，匯入每日挑戰" : "") + (g[0] > 0 ? "，匯入 " + g[0] + " 條賽道的幽靈車" : "") + (g[2] > 0 ? "，" + g[2] + " 條保留這台裝置比較快的" : "")
                            + (g[1] > 0 ? "，" + g[1] + " 條因為存檔空間不足沒有匯入" : "") + "，重新載入中…");
                    Js.timeout(Js::reload, g[1] > 0 ? 2500 : 700);
                } else Dom.byId("cfgMsg").setTextContent("這不是有效的設定代碼。");
            }, false);
            JSObject kb = Dom.queryAll(p, ".keyb");
            for (int i = 0; i < Js.len(kb); i++) {
                Dom.El k = (Dom.El) Js.at(kb, i);
                Dom.on(k, "click", e -> {
                    capA = k.getAttribute("data-a");
                    capSl = (int) Js.parseFloat(k.getAttribute("data-sl"));
                    render();
                }, false);
            }
            Dom.on(Dom.byId("resetKeys"), "click", e -> {
                Js.set(Settings.s, "keys", Js.get(Json.parse(Settings.DEF_SET), "keys"));
                capA = null;
                Settings.save();
                render();
            }, false);
            List<Dom.El> kids = new ArrayList<>();
            for (int i = 0; i < p.getChildElementCount(); i++) kids.add(Dom.child(p, i));
            Dom.El cfg = kids.remove(kids.size() - 1);
            p.setInnerHTML("");
            grpWrap(p, "ky", 0, "按鍵對應", kids, true);
            List<Dom.El> one = new ArrayList<>();
            one.add(cfg);
            grpWrap(p, "ky", 1, "設定與進度備份", one, false);
            return;
        }
        if ("assist".equals(curTab)) {
            double steer = an("steer"), dead = an("dead");
            String deadS = n(Double.isNaN(dead) ? 10 : dead);
            Dom.byId("pane-assist").setInnerHTML(rowVol() + rowGfx() + rowCamFx() + rowStands() + rowCrowdSnd() + rowFps() + rowPerf() + rowShow() + rowPodium()
                    + "<div class=\"srow\"><div class=\"lbl\">轉向靈敏度 <b id=\"steerV\">" + f2(steer) + "×</b></div><input type=\"range\" id=\"sSteer\" min=\"0.6\" max=\"1.4\" step=\"0.05\" value=\""
                    + Js.numStr(steer) + "\"></div>" + rowWeight()
                    + "<div class=\"srow\"><div class=\"lbl\">方向盤死區 <b id=\"deadV\">" + deadS + "%</b></div><input type=\"range\" id=\"sDead\" min=\"0\" max=\"25\" step=\"1\" value=\"" + deadS
                    + "\"><p>此角度內的晃動不轉向（方向盤上方的黃弧）。</p></div>"
                    + "<div class=\"srow\"><div class=\"lbl\">鍵盤油門漸進</div>" + seg("sRamp", Settings.ab("ramp") ? "on" : "off", new String[][] {{"off", "關（一按全油門）"}, {"on", "開（約 0.3 秒到全油門）"}})
                    + "<p>出彎較不易打滑。</p></div>"
                    + "<div class=\"srow\"><div class=\"lbl\">觸控操作</div>" + seg("sTouch", Settings.a("touch"), new String[][] {{"auto", "自動偵測"}, {"on", "永遠顯示"}, {"off", "隱藏"}})
                    + "<p>按得越高踩得越深，兩個踏板之間可直接滑過。</p></div>" + rowSteerMode()
                    + "<div class=\"srow\"><div class=\"lbl\">方向盤轉角（轉到底需要的角度）</div>" + seg("sLock", n(an("wheelLock")), new String[][] {{"90", "90° 靈敏"}, {"120", "120° 預設"}, {"180", "180° 細膩"}})
                    + "</div>"
                    + "<div class=\"srow\"><div class=\"lbl\">觸控按鈕配置</div><button class=\"btn ghost\" id=\"editTouch\" type=\"button\">調整按鈕與儀表位置、大小</button><p>拖曳按鈕、儀表與地圖到順手的位置，並調整大小。</p></div>");
            bindAssistCtl();
            groupRows(Dom.byId("pane-assist"), "as", new Object[][] {grp("畫面與音效", new int[] {0, 1, 2, 3, 4, 5, 6, 7, 8}, true), grp("轉向手感", new int[] {9, 10, 11, 12}, false),
                    grp("觸控操作", new int[] {13, 14, 15, 16}, false)}); // 編號是這一頁第幾列（rowPerf 是兩列）
            return;
        }
        if ("aids".equals(curTab)) {
            Dom.byId("pane-aids").setInnerHTML("<p class=\"note\" style=\"margin-bottom:8px\">可以依習慣開關的輔助都集中在這裡。</p>" + rowLine() + rowLineStyle()
                    + "<div class=\"srow\"><div class=\"lbl\">起跑方式</div>" + seg("sLaunch", or(Settings.a("launch"), "manual"), new String[][] {{"manual", "手動離合器彈射"}, {"auto", "自動起步"}})
                    + "<p>手動：紅燈時按住離合器、轉速停在綠區，燈滅放開（完美起步抓地 +30%）。自動：紅燈時車會停住，先踩著油門也不會搶跑，燈滅就起步。</p></div>"
                    + "<div class=\"srow\"><div class=\"lbl\">自動進站</div>" + seg("sAutoPit", off("autoPit") ? "off" : "on", new String[][] {{"on", "開"}, {"off", "關"}})
                    + "<p>駛入維修道後由車隊限速、換胎、出站，再交還控制。</p></div>"
                    + "<div class=\"srow\"><div class=\"lbl\">維修道限速器</div>" + seg("sPitLim", Settings.pitManual() ? "manual" : "auto", new String[][] {{"auto", "自動限速"}, {"manual", "手動（自己按）"}})
                    + "<p>手動：進維修道前自己煞到 80 km/h、按" + (com.grid2026.input.Pad.touchHints() ? "畫面上的「限速」鈕" : " " + Hud.keyHtml("pitLim") + " ") + "打開限速器，出站再按一次關掉；選手動會關掉自動進站。正賽在維修道裡超過 " + Settings.judge().pitMan + " km/h 罰 5 秒，2 秒後還在超速再罰一次；罰過後才打開限速器，會先給你 7 秒煞下來。限速器只收油門，超速時還要踩煞車。</p></div>"
                    + "<div class=\"srow\"><div class=\"lbl\">判罰的嚴謹程度</div>" + seg("sJudge", Settings.judge().key, judges())
                    + "<p>" + Settings.judge().note + "玩家與電腦車同一套標準，下一場開始生效。<b>計時賽固定最嚴</b>，不看這個選項：四輪一超出白線，這一圈就不計。</p></div>"
                    + "<div class=\"srow\"><div class=\"lbl\">變速箱</div>" + seg("sGear", Settings.a("gearbox"), new String[][] {{"auto", "自動換檔"}, {"manual", "手動換檔"}})
                    + "<p>手動用" + act("shiftUp", "「升」") + "升檔、" + act("shiftDown", "「降」") + "降檔；換檔燈閃紫色時升檔。</p></div>"
                    + "<div class=\"srow\"><div class=\"lbl\">直線／彎道模式（主動空力）</div>" + seg("sAero", Settings.a("aero"), new String[][] {{"auto", "自動切換"}, {"manual", "手動"}})
                    + "<p>自動：直道模式區內自動展開直線模式，煞車或進彎前自動切回彎道模式。手動：自己按" + act("aero", "「彎道／直線」") + "展開，煞車與進彎前一樣會自動收回。</p></div>"
                    + "<div class=\"srow\"><div class=\"lbl\">煞車優先（防誤觸）</div>" + seg("sGuard", off("guard") ? "off" : "on", new String[][] {{"on", "開"}, {"off", "關"}})
                    + "<p>觸控煞車超過 15% 時切斷油門，避免兩指誤觸。</p></div>" + rowAbs() + rowMirror() + rowMirrorSize() + rowMirrorPos() + rowMirrorAlpha() + rowLookBack() + rowGhost() + rowSafety());
            bindSeg("sLine", v -> Js.set(A, "line", v));
            bindSeg("sLineStyle", v -> {
                Js.set(A, "lineStyle", v);
                Screens.renderPause();
            });
            bindSeg("sLaunch", v -> Js.set(A, "launch", v));
            bindSeg("sGear", v -> Js.set(A, "gearbox", v));
            bindSeg("sAero", v -> Js.set(A, "aero", v));
            bindSeg("sGuard", v -> Js.set(A, "guard", "on".equals(v)));
            bindSeg("sAbs", v -> Js.set(A, "abs", v));
            bindSeg("sBrkRamp", v -> Js.set(A, "brkRamp", "on".equals(v)));
            bindSeg("sJudge", v -> {
                Settings.judge(v);
                SeasonView.judge();
            });
            bindSeg("sAutoPit", v -> {
                Js.set(A, "autoPit", "on".equals(v));
                if ("on".equals(v)) Js.set(A, "pitLim", "auto");
            });
            bindSeg("sPitLim", v -> {
                Js.set(A, "pitLim", v);
                if ("manual".equals(v)) Js.set(A, "autoPit", false);
            });
            bindSeg("sMirror", v -> Js.set(A, "mirror", v));
            bindSeg("sLookBack", v -> Js.set(A, "lookBack", v));
            bindSeg("sSafety", v -> {
                com.grid2026.race.Options.sc = v;
                com.grid2026.bridge.Storage.set("grid26.sc", v);
            });
            bindSeg("sGhost", v -> Js.set(A, "ghost", "on".equals(v)));
            onIn("sGhostOp", e -> {
                double v = Js.parseFloat(Dom.byId("sGhostOp").getValue());
                Js.set(A, "ghostOp", v);
                Dom.byId("ghV").setTextContent(Math.round(v) + "%");
                Settings.save();
            });
            bindMirrorAdj();
            groupRows(Dom.byId("pane-aids"), "ai", new Object[][] {grp("駕駛輔助", new int[] {0, 1, 9, 10, 6, 7, 8}, true), grp("後照鏡與向後看", new int[] {11, 12, 13, 14, 15}, true),
                    grp("計時賽幽靈車", new int[] {16, 17}, true), grp("起跑、進站、判罰與安全車", new int[] {2, 3, 4, 5, 18}, false)});
            return;
        }
        // 車輛調校
        JSObject S = Settings.setup();
        double df = Settings.un("df"), bias = Settings.un("bias");
        double ratio = Ers.ratio(Settings.u("gearing"));
        Dom.byId("pane-setup").setInnerHTML("<div class=\"srow\"><div class=\"lbl\">下壓力（前後翼角度） <b id=\"dfV\">" + (df > 0 ? "+" : "") + n(df) + "</b></div><input type=\"range\" id=\"sDf\" min=\"-3\" max=\"3\" step=\"1\" value=\""
                + n(df) + "\"><p id=\"dfNote\">" + dfNote(df) + "</p></div>"
                + "<div class=\"srow\"><div class=\"lbl\">齒比</div>" + seg("sRatio", Settings.u("gearing"), new String[][] {{"short", "短（加速快）"}, {"std", "標準"}, {"long", "長（極速高）"}})
                + "<p>8 檔撞到轉速上限的時速約 " + (long) com.grid2026.util.JsMath.round(Phy.gearTop(8, ratio)) + " km/h，1 檔約 " + (long) com.grid2026.util.JsMath.round(Phy.gearTop(1, ratio)) + " km/h。</p></div>"
                + "<div class=\"srow\"><div class=\"lbl\">煞車平衡 <b id=\"biasV\">" + n(bias) + "% 前</b></div><input type=\"range\" id=\"sBias\" min=\"50\" max=\"62\" step=\"1\" value=\"" + n(bias)
                + "\"><p>往後：轉向靈活 · 往前：穩定但轉向遲鈍。</p></div>"
                + "<div class=\"srow\"><div class=\"lbl\">起跑時的電能模式</div>" + seg("sMode", n(Settings.un("mode")), new String[][] {{"0", "無 0"}, {"1", "中 140"}, {"2", "快 220"}, {"3", "超 280 kW"}})
                + "<p>" + (com.grid2026.input.Pad.touchHints() ? "比賽中按畫面上的「超、快、中、無」" : act("ersUp", "") + "／" + act("ersDown", "")) + "切換，輸出越低回收越多。OT（" + act("overtake", "「OT」鈕") + "）315 kW，前車 1 秒內 350 kW，開啟時不回充。</p></div>"
                + "<div class=\"srow\"><div class=\"lbl\">能量回收倍率（遊戲輔助）</div>" + seg("sCharge", n(Settings.un("charge")), new String[][] {{"1", "×1 擬真"}, {"1.5", "×1.5"}, {"2", "×2 預設"}, {"3", "×3 輕鬆"}})
                + "<p>重煞、鬆油與直道末端都會充電；×2 時多數賽道可整場不斷電。</p></div>");
        onIn("sDf", e -> {
            double v = Js.parseFloat(Dom.byId("sDf").getValue()); // 只更新文字：整頁重畫會換掉正在拖的滑桿，拖一格就停住
            Js.set(S, "df", v);
            Dom.byId("dfV").setTextContent((v > 0 ? "+" : "") + n(v));
            Dom.byId("dfNote").setTextContent(dfNote(v));
            Settings.save();
        });
        onIn("sBias", e -> {
            double v = Js.parseFloat(Dom.byId("sBias").getValue());
            Js.set(S, "bias", v);
            Dom.byId("biasV").setTextContent(n(v) + "% 前");
            Settings.save();
        });
        bindSeg("sRatio", v -> Js.set(S, "gearing", v));
        bindSeg("sMode", v -> Js.set(S, "mode", Js.parseFloat(v)));
        bindSeg("sCharge", v -> Js.set(S, "charge", Js.parseFloat(v)));
        groupRows(Dom.byId("pane-setup"), "su", new Object[][] {grp("空力與機械", new int[] {0, 1, 2}, true), grp("電能", new int[] {3, 4}, false)});
    }

    /** 下壓力滑桿下面的說明。 */
    private static String dfNote(double df) {
        return "彎道抓地 " + (long) com.grid2026.util.JsMath.round((1 + 0.05 * df) * 100) + "%，估計直道模式極速約 " + (long) estTop(df)
                + " km/h。高下壓力適合摩納哥、匈牙利；低下壓力適合蒙札、斯帕。";
    }

    /** 估計直道模式極速（原 est）：CdA 隨下壓力增加 3%／格。 */
    private static double estTop(double df) {
        double CdA = Phy.CDA_X * (1 + 0.03 * df);
        return com.grid2026.util.JsMath.round(Math.cbrt((Phy.ICE + Phy.ERS * 0.15) / (0.5 * Phy.RHO * CdA)) * 3.6);
    }
}
