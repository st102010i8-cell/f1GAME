package com.grid2026.save;

import com.grid2026.bridge.Js;
import com.grid2026.bridge.Json;
import com.grid2026.bridge.Storage;
import org.teavm.jso.JSObject;

import java.util.HashMap;
import java.util.Map;

/**
 * 玩家設定（原 js/settings.js）：鍵位、輔助、觸控配置、車輛設定，存在 localStorage 的 grid26.settings。
 *
 * <p>資料格式與原版完全相同（同一個 JSON 物件），所以設定本身就放在一個 JS 物件裡，這個類別只提供讀寫方法：
 * <ul>
 *   <li>讀取：預設值 {@link #DEF_SET}，再把存檔的 assist、setup 欄位蓋上去；touchLayout／touchLayoutM 是物件就整個沿用；
 *       keys 只沿用這一版有的動作、而且是陣列的。</li>
 *   <li>儲存：settingsKeep 的規則——存檔裡這一版不認得的欄位（最上層、assist、setup、keys 底下）原樣寫回，
 *       與經典版共用同一個 key 也不會互相刪掉對方的設定。</li>
 * </ul>
 */
public final class Settings {
    private Settings() {
    }

    /** localStorage 的 key。 */
    public static final String KEY = "grid26.settings";
    /** 預設設定（原 DEF_SET，JSON 原文）。 */
    public static final String DEF_SET = "{\"keys\":{\"throttle\":[\"KeyW\",\"ArrowUp\"],\"brake\":[\"KeyS\",\"ArrowDown\"],\"left\":[\"KeyA\",\"ArrowLeft\"],\"right\":[\"KeyD\",\"ArrowRight\"],"
            + "\"shiftUp\":[\"KeyE\",\"PageUp\"],\"shiftDown\":[\"KeyQ\",\"PageDown\"],\"aero\":[\"Space\",null],\"overtake\":[\"ShiftLeft\",\"ShiftRight\"],\"ersUp\":[\"KeyF\",\"Equal\"],"
            + "\"ersDown\":[\"KeyV\",\"Minus\"],\"camera\":[\"KeyC\",null],\"lookBack\":[\"KeyB\",null],\"pitLim\":[\"KeyN\",null],\"pitTyre\":[\"KeyT\",null],\"line\":[\"KeyL\",null],\"reset\":[\"KeyR\",null],\"mute\":[\"KeyM\",null],\"fullscreen\":[\"KeyG\",null],"
            + "\"pause\":[\"Escape\",\"KeyP\"]},"
            + "\"assist\":{\"gearbox\":\"auto\",\"aero\":\"auto\",\"aeroV\":1,\"steer\":1,\"weight\":1,\"dead\":10,\"steerMode\":\"drag\",\"tiltMax\":35,\"tiltZero\":0,\"vol\":70,\"radioV\":true,\"radioVol\":80,\"line\":\"full\",\"lineStyle\":\"3d\",\"fps\":0,"
            + "\"gfx\":\"mid\",\"launch\":\"manual\",\"guard\":true,\"perf\":false,\"perfMenu\":false,\"touch\":\"auto\",\"ramp\":false,\"abs\":\"auto\",\"brkRamp\":true,\"wheelLock\":120,\"autoPit\":true,\"pitLim\":\"auto\",\"cpGauge\":\"small\",\"showcase\":true,"
            + "\"stands\":true,\"crowdSnd\":true,\"mirror\":\"auto\",\"lookBack\":\"hold\",\"ghost\":true,\"ghostOp\":45,\"podium\":\"full\",\"camFx\":true},\"touchLayout\":{},\"touchLayoutM\":{},"
            + "\"setup\":{\"df\":0,\"gearing\":\"std\",\"bias\":56,\"ers\":\"balance\",\"tyre\":\"M\",\"pitTyre\":\"M\",\"pitTyre2\":\"M\",\"mode\":2,\"prevMode\":2,\"trim\":[0,0,0,0],\"charge\":2}}";
    /** 動作與中文名稱（原 ACTIONS，設定畫面的鍵位表順序）。 */
    public static final String[][] ACTIONS = {{"throttle", "油門"}, {"brake", "煞車"}, {"left", "左轉"}, {"right", "右轉"}, {"shiftUp", "升檔"}, {"shiftDown", "降檔"},
            {"aero", "直道模式 X / Z"}, {"overtake", "Overtake 超車模式"}, {"ersUp", "電能模式 往上"}, {"ersDown", "電能模式 往下"}, {"camera", "切換視角"}, {"lookBack", "向後看"}, {"pitLim", "維修道限速器（手動時）"}, {"pitTyre", "下次進站的輪胎（會變天時）"},
            {"line", "賽車線 完整／僅彎道／關閉"}, {"reset", "回到賽道"}, {"mute", "引擎聲開關"}, {"fullscreen", "全螢幕"}, {"pause", "暫停"}};

    /** 目前的設定（JS 物件，格式即存檔格式）。 */
    public static JSObject s;
    /** 實體按鍵代碼 → 動作（原 KEYMAP）。 */
    public static final Map<String, String> KEYMAP = new HashMap<>();
    /** 存檔後要通知的（重建觸控顯示、設定摘要等）。 */
    public static Runnable onSave;

    /** 讀入（啟動時一次）。 */
    public static void load() {
        s = Json.parse(DEF_SET);
        JSObject st = Json.parse(orEmpty(Storage.get(KEY)));
        if (st != null && !Js.isNull(st)) {
            JSObject a = Js.get(st, "assist"), u = Js.get(st, "setup");
            if (a != null && !Js.isNull(a)) {
                Js.assign(assist(), a);
                // 4.0.0-alpha.46：直道模式預設改成自動。舊存檔裡的「手動」是以前的預設值，換成自動一次；之後玩家自己選的手動會保留（aeroV 會一起存檔）
                if (!Js.has(a, "aeroV")) setA("aero", "auto");
            }
            if (u != null && !Js.isNull(u)) Js.assign(setup(), u);
            JSObject tl = Js.get(st, "touchLayout"), tm = Js.get(st, "touchLayoutM");
            if (isObj(tl)) Js.set(s, "touchLayout", tl);
            if (isObj(tm)) Js.set(s, "touchLayoutM", tm);
            JSObject k = Js.get(st, "keys");
            if (isObj(k)) {
                JSObject mine = Js.get(s, "keys");
                for (String[] ac : ACTIONS) {
                    JSObject v = Js.get(k, ac[0]);
                    if (v != null && Js.isArray(v)) Js.set(mine, ac[0], v);
                }
                // 後來新增的動作：舊存檔若已把預設的鍵給了別的動作，就先不設定，避免一鍵兩用
                freeKey(k, mine, "lookBack", "KeyB");
                freeKey(k, mine, "pitLim", "KeyN");
                freeKey(k, mine, "pitTyre", "KeyT");
            }
        }
        JSObject S = setup();
        double m = Js.num(S, "mode");
        if (!(m >= 0 && m <= 3)) Js.set(S, "mode", 2);
        double pm = Js.num(S, "prevMode");
        if (!(pm >= 0 && pm <= 2)) Js.set(S, "prevMode", 2);
        JSObject tr = Js.get(S, "trim");
        if (tr == null || !Js.isArray(tr) || Js.len(tr) != 4) Js.set(S, "trim", Json.parse("[0,0,0,0]"));
        buildKeyMap();
    }

    /** 存檔 k 裡還沒有動作 act 時：它的預設鍵 code 已經給了別的動作，就改成沒有設定。 */
    private static void freeKey(JSObject k, JSObject mine, String act, String code) {
        JSObject old = Js.get(k, act);
        if (old != null && Js.isArray(old)) return;
        for (String[] ac : ACTIONS) {
            if (act.equals(ac[0])) continue;
            JSObject arr = Js.get(mine, ac[0]);
            if (arr == null || !Js.isArray(arr)) continue;
            for (int i = 0; i < Js.len(arr); i++) {
                JSObject c = Js.at(arr, i);
                if (c != null && !Js.isNull(c) && code.equals(Js.asString(c))) {
                    Js.set(mine, act, Json.parse("[null,null]"));
                    return;
                }
            }
        }
    }

    /** 4.0.0-alpha.86：維修道限速器由玩家自己開關（和自動進站只能選一個：車隊開車時限速器用不到）。 */
    public static boolean pitManual() {
        return "manual".equals(a("pitLim")) && Js.isFalse(assist(), "autoPit");
    }

    /** 判罰的嚴謹程度（4.0.0-alpha.117）；沒選過的照舊設定：以前選「賽道界線：只警告」的是寬鬆，其他是標準。 */
    public static com.grid2026.race.Judge judge() {
        String v = a("judge");
        return com.grid2026.race.Judge.of(v == null || v.isEmpty() || "undefined".equals(v) ? "warn".equals(a("limits")) ? "easy" : "std" : v);
    }

    /** 選判罰的嚴謹程度並存檔；舊版的「賽道界線」跟著改，退回舊版時一樣。 */
    public static void judge(String v) {
        setA("judge", v);
        setA("limits", "easy".equals(v) ? "warn" : "pen");
    }

    private static String orEmpty(String v) {
        return v == null ? "null" : v;
    }

    private static boolean isObj(JSObject o) {
        return o != null && !Js.isNull(o) && Js.isPlainObject(o);
    }

    /** 存檔：存檔裡這一版不認得的欄位原樣保留（原 settingsKeep + saveSettings）。 */
    public static void save() {
        JSObject o = Json.parse(orEmpty(Storage.get(KEY)));
        JSObject out;
        if (o == null || Js.isNull(o) || !Js.isPlainObject(o) || Js.isArray(o)) out = s;
        else {
            out = Js.assign(Js.assign(Js.obj(), o), s);
            Js.set(out, "assist", Js.assign(Js.assign(Js.obj(), sub(o, "assist")), assist()));
            Js.set(out, "setup", Js.assign(Js.assign(Js.obj(), sub(o, "setup")), setup()));
            Js.set(out, "keys", Js.assign(Js.assign(Js.obj(), sub(o, "keys")), Js.get(s, "keys")));
        }
        Storage.set(KEY, Json.stringify(out));
        buildKeyMap();
        if (onSave != null) onSave.run();
    }

    private static JSObject sub(JSObject o, String k) {
        JSObject v = Js.get(o, k);
        return v != null && !Js.isNull(v) && Js.isPlainObject(v) && !Js.isArray(v) ? v : Js.obj();
    }

    /** 重建按鍵對照（原 buildKeyMap）。 */
    public static void buildKeyMap() {
        KEYMAP.clear();
        JSObject keys = Js.get(s, "keys");
        for (String a : Js.keys(keys)) {
            JSObject arr = Js.get(keys, a);
            if (arr == null || !Js.isArray(arr)) continue;
            for (int i = 0; i < Js.len(arr); i++) {
                JSObject c = Js.at(arr, i);
                if (c != null && !Js.isNull(c)) KEYMAP.put(Js.asString(c), a);
            }
        }
        if (!KEYMAP.containsKey("Escape")) KEYMAP.put("Escape", "pause"); // 清掉暫停鍵後，按鍵設定不能再指定 Esc（Esc 是取消），所以 Esc 固定能暫停
    }

    public static JSObject assist() {
        return Js.get(s, "assist");
    }

    public static JSObject setup() {
        return Js.get(s, "setup");
    }

    // ---- 常用欄位 ----
    public static String a(String k) {
        return Js.str(assist(), k);
    }

    public static double an(String k) {
        return Js.num(assist(), k);
    }

    /** assist 欄位的 JS 真假值。 */
    public static boolean ab(String k) {
        return Js.bool(assist(), k);
    }

    public static String u(String k) {
        return Js.str(setup(), k);
    }

    public static double un(String k) {
        return Js.num(setup(), k);
    }

    /** 直道模式自動開關（直道模式區內自動展開，煞車或進彎前自動收回）。 */
    public static boolean aeroAuto() {
        return "auto".equals(a("aero"));
    }

    public static void setA(String k, String v) {
        Js.set(assist(), k, v);
    }

    public static void setA(String k, double v) {
        Js.set(assist(), k, v);
    }

    public static void setA(String k, boolean v) {
        Js.set(assist(), k, v);
    }

    public static void setU(String k, double v) {
        Js.set(setup(), k, v);
    }

    public static void setU(String k, String v) {
        Js.set(setup(), k, v);
    }

    // ---- 玩家名稱（原 normalizePlayerName／playerName） ----
    public static final String DEFAULT_PLAYER = "玩家1";

    /** 空白 → 玩家1，連續空白併成一個，最多 16 個字。 */
    public static String normalizePlayerName(String v) {
        String t = com.grid2026.util.Str.collapseSpaces(v == null ? "" : v);
        int[] cps = t.codePoints().limit(16).toArray();
        String r = new String(cps, 0, cps.length);
        return r.isEmpty() ? DEFAULT_PLAYER : r;
    }

    public static String playerName() {
        return normalizePlayerName(Storage.get("grid26.name"));
    }
}
