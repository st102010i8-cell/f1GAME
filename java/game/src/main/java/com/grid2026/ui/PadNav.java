package com.grid2026.ui;

import com.grid2026.audio.Engine;
import com.grid2026.bridge.Dom;
import com.grid2026.bridge.Js;
import com.grid2026.input.Pad;
import com.grid2026.input.TouchEdit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.teavm.jso.JSObject;

/**
 * 用手把操作選單（4.0.0-alpha.5）：左搖桿或十字鍵移動外框、A 確認、B 返回、LB／RB 切換設定分頁、右搖桿捲動。
 *
 * <p>不另外維護按鈕清單：每次按下方向時，在最上層那個畫面裡找「看得到、可以按」的控制項，依畫面上的位置挑那個方向最近的一個，
 * 所以版面不同（手機分步、寬畫面兩欄）也都能用。確認就是點那個控制項，走的是和滑鼠、觸控完全相同的程式。
 */
public final class PadNav {
    private PadNav() {
    }

    /** 由上到下的畫面：元素、第一次進來先選哪一個（依序找看得到的）、返回按哪一個。 */
    private static final String[][] LAYERS = {{"veil", "", ""}, {"fsHelp", "fsHelpClose", "fsHelpClose"}, {"tutAsk", "tutYes", "tutNo"}, {"guide", "gdNext", "gdPrev,gdSkip"}, {"touchBar", "tbDone", "tbDone"},
            {"settings", "", "closeSet"}, {"tel", "telClose", "telClose"}, {"lb", "mNext,lbClose", "mPrev,lbClose"}, {"ach", "achClose", "achClose"}, {"season", "ssClose", "ssClose"}, {"career", "crGo,crT0,crT1,crT2,crT3,crT4,crT5", "crClose"}, {"daily", "dyGo", "dyClose"}, {"quali", "qRace", ""}, {"results", "again", ""}, {"pause", "resume", "resume"}, {"trackScreen", "mNext,go", "mPrev,backTeams"},
            {"menu", "mNext,toTracks", "mPrev"}};

    private static Dom.El cur;
    private static String layer = "";
    /** 每個畫面上次停在哪個控制項（關掉上層視窗回來時接著）。 */
    private static final Map<String, String> last = new HashMap<>();
    /** 選取框的位置（畫面重畫、元素換掉時找最近的接上）。 */
    private static final double[] at = new double[4];
    private static int dirP = -1;
    private static double rep, revT;
    private static boolean rev;

    /** 不用手把了：外框收起來。 */
    public static void clear() {
        revUp();
        if (cur != null) cur.getClassList().remove("padSel");
        cur = null;
        layer = "";
        dirP = -1;
    }

    private static boolean vis(String id) {
        Dom.El e = Dom.byId(id);
        return e != null && !e.isHidden() && Dom.laidOut(e);
    }

    private static List<Dom.El> items(String id) {
        List<Dom.El> out = new ArrayList<>();
        add(out, Dom.byId(id));
        if ("menu".equals(id) || "trackScreen".equals(id) || "lb".equals(id)) {
            if (vis("mNav")) add(out, Dom.byId("mNav"));
            if (vis("upd")) add(out, Dom.byId("upd"));
        }
        return out;
    }

    private static void add(List<Dom.El> out, Dom.El root) {
        if (root == null) return;
        JSObject a = Dom.focusables(root);
        for (int i = 0; i < Js.len(a); i++) out.add((Dom.El) Js.at(a, i));
    }

    private static String top() {
        for (String[] l : LAYERS) if (vis(l[0])) return l[0];
        return "";
    }

    private static String[] def(String id) {
        for (String[] l : LAYERS) if (l[0].equals(id)) return l;
        return LAYERS[0];
    }

    /** 每格（不在開車的時候、正在用手把）。 */
    public static void tick(double dt) {
        if (Replay.on()) {
            clear();
            Replay.pad(dt);
            return;
        }
        if (Podium.busy()) { // 頒獎典禮：A、B、選單鍵都是略過
            clear();
            if (Pad.hit(0) || Pad.hit(1) || Pad.hit(9)) Podium.skip();
            return;
        }
        String l = top();
        if ("veil".equals(l) && items(l).isEmpty() || l.isEmpty()) { // 載入中：不能按
            if (cur != null) clear();
            return;
        }
        if (Flow.nav) return; // 換頁動畫中
        if (!l.equals(layer)) enter(l);
        else if (cur == null || !Dom.alive(cur)) relocate();
        if (rev && (!Pad.held(0) || !"menu".equals(l))) revUp();
        // 方向：剛按下立刻動一格，按住 0.4 秒後連續
        int d = dir();
        if (d != dirP) {
            dirP = d;
            rep = 0.4;
            if (d >= 0) move(d);
        } else if (d >= 0 && (rep -= dt) <= 0) {
            rep = 0.12;
            move(d);
        }
        if (Pad.hit(0)) ok();
        else if (Pad.hit(1)) back();
        else if (Pad.hit(9) && "pause".equals(layer)) Dom.byId("resume").click();
        else if ((Pad.hit(4) || Pad.hit(5)) && "settings".equals(layer)) {
            SettingsView.stepTab(Pad.hit(5) ? 1 : -1);
            cur = null;
            pick(find("tab-" + SettingsView.tabName()));
        }
        // 右搖桿：上下捲動、選車隊畫面左右轉車
        double y = Pad.raw[3], x = Pad.raw[2];
        if (Pad.standard() && Math.abs(y) > 0.2) {
            Dom.El sc = cur == null ? null : Dom.scroller(cur);
            if (sc == null) sc = Dom.scroller("results".equals(layer) ? Dom.byId("resBody") : Dom.byId(layer));
            if (sc != null) Dom.scrollBy(sc, y * Math.abs(y) * 1100 * dt);
        }
        if (Pad.standard() && Math.abs(x) > 0.2 && "tel".equals(layer)) TelView.nudge(x * Math.abs(x) * dt * 0.6);
        if (Pad.standard() && Math.abs(x) > 0.2 && "menu".equals(layer)) {
            MobileFlow.yaw += x * dt * 2.4;
            MobileFlow.dragT = Js.now();
        }
    }

    /** 現在推的方向：0 上、1 下、2 左、3 右、−1 沒有。 */
    private static int dir() {
        if (Pad.held(12)) return 0;
        if (Pad.held(13)) return 1;
        if (Pad.held(14)) return 2;
        if (Pad.held(15)) return 3;
        double x = Pad.raw[0], y = Pad.raw[1], t = dirP >= 0 ? 0.4 : 0.55;
        if (Math.max(Math.abs(x), Math.abs(y)) < t) return -1;
        return Math.abs(y) >= Math.abs(x) ? y < 0 ? 0 : 1 : x < 0 ? 2 : 3;
    }

    /** 測試用：選到的元素（id 或文字）。 */
    public static String selected() {
        if (cur == null) return "";
        String id = cur.getId();
        return layer + "/" + (id == null || id.isEmpty() ? cur.getTextContent() : id);
    }

    private static Dom.El find(String id) {
        if (id == null || id.isEmpty()) return null;
        Dom.El e = Dom.byId(id);
        return e != null && Dom.shown(e) && Dom.alive(e) && e.getAttribute("disabled") == null ? e : null; // 還不能按的不選（生涯還沒選車隊時的出賽鈕）
    }

    private static Dom.El firstOf(String ids) {
        for (String id : com.grid2026.util.Str.split(ids, ',')) {
            Dom.El e = find(id);
            if (e != null && !"hidden".equals(e.getStyle().getPropertyValue("visibility"))) return e;
        }
        return null;
    }

    private static void enter(String l) {
        layer = l;
        dirP = dir(); // 還推著的方向不算新的一次
        rep = 0.4;
        if (cur != null) cur.getClassList().remove("padSel");
        cur = null;
        Dom.El e = find(last.get(l));
        if ("settings".equals(l)) e = find("tab-" + SettingsView.tabName());
        if (e == null) e = firstOf(def(l)[1]);
        if (e == null) {
            List<Dom.El> all = items(l);
            if (!all.isEmpty()) e = all.get(0);
        }
        pick(e);
    }

    /** 選取的元素被重畫換掉了：同一個 id，沒有就找位置最近的。 */
    private static void relocate() {
        cur = null;
        Dom.El e = find(last.get(layer));
        if (e == null) {
            double best = 1e18, cx = (at[0] + at[2]) / 2, cy = (at[1] + at[3]) / 2;
            double[] q = new double[4];
            for (Dom.El x : items(layer)) {
                Dom.rect(x, q);
                double dx = (q[0] + q[2]) / 2 - cx, dy = (q[1] + q[3]) / 2 - cy, s = dx * dx + dy * dy;
                if (s < best) {
                    best = s;
                    e = x;
                }
            }
        }
        pick(e);
    }

    private static void pick(Dom.El e) {
        if (e == null) return;
        if (cur != null) cur.getClassList().remove("padSel");
        cur = e;
        e.getClassList().add("padSel");
        last.put(layer, e.getId() == null ? "" : e.getId());
        double[] q = new double[4];
        Dom.rect(e, q);
        Dom.El sc = Dom.scroller(e);
        double[] v = {0, 0, Dom.width(), Dom.height()};
        if (sc != null) Dom.rect(sc, v);
        boolean bar = "career".equals(layer) || "lb".equals(layer) || "season".equals(layer) || "ach".equals(layer); // 這些視窗的關閉／出賽鈕固定在下面
        double bottom = v[3] - (vis("mNav") ? 64 : bar ? 90 : 14); // 手機的按鈕列固定在下面，不要被它蓋住
        if (bar && Dom.closest(e, ".crBar,#lbClose,#ssClose,#achClose") != null) bottom = 1e9;
        if (sc != null && (q[1] < v[1] + 54 || q[3] > bottom) || q[0] < 0 || q[2] > Dom.width()) Dom.center(e);
        Dom.rect(e, at);
    }

    private static void move(int d) {
        if (cur == null) return;
        String k = Dom.kind(cur);
        if (d >= 2 && "range".equals(k)) {
            if (Dom.stepRange(cur, d == 3 ? 1 : -1)) Dom.fire(cur, "input");
            return;
        }
        if (d >= 2 && "select".equals(k)) {
            boolean ch = Dom.stepSelect(cur, d == 3 ? 1 : -1);
            if (ch && !"ttSel".equals(cur.getId())) Dom.fire(cur, "change"); // 換賽道會重新載入：按 A 才確定
            return;
        }
        Dom.rect(cur, at);
        Dom.El sc = Dom.scroller(cur), best = null;
        double bs = 1e18;
        double[] q = new double[4];
        Dom.El root = Dom.byId(layer);
        boolean bar = Dom.sticky(cur, root);
        for (Dom.El e : items(layer)) {
            if (Js.same(e, cur)) continue;
            Dom.rect(e, q);
            double a, side;
            if (d == 0) a = at[1] - q[3];
            else if (d == 1) a = q[1] - at[3];
            else if (d == 2) a = at[0] - q[2];
            else a = q[0] - at[2];
            if (a < -6) continue; // 要整個在那個方向
            if (d < 2) side = Math.max(0, Math.max(q[0] - at[2], at[0] - q[2]));
            else side = Math.max(0, Math.max(q[1] - at[3], at[1] - q[3]));
            double off = d < 2 ? Math.abs((q[0] + q[2]) - (at[0] + at[2])) / 2 : Math.abs((q[1] + q[3]) - (at[1] + at[3])) / 2;
            double s = Math.max(0, a) + side * 3 + off * 0.12;
            if (d >= 2 && side > 0) s += 600; // 左右先找同一排
            Dom.El se = Dom.scroller(e);
            if (sc == null && se != null) { // 4.0.0-alpha.20：從外面進捲動區：只看現在露出來的（原本會整塊跳過，賽道畫面的分頁按下直接到「上場」）
                double[] v = new double[4];
                Dom.rect(se, v);
                double my = (q[1] + q[3]) / 2;
                if (my < v[1] || my > v[3]) continue;
            } else if (d < 2 && sc != null && !(se != null && Js.same(sc, se))) s += 4000; // 上下先在同一塊捲動區裡找
            if (d == 1 && !bar && Dom.sticky(e, root)) s += 4000; // 貼著底部的按鈕列會蓋在內容上面：往下先走完內容
            if (s < bs) {
                bs = s;
                best = e;
            }
        }
        if (best != null) pick(best);
    }

    private static void ok() {
        if (cur == null || !Dom.alive(cur)) return;
        String id = cur.getId(), k = Dom.kind(cur);
        if ("revBtn".equals(id)) { // 按住催油門
            rev = true;
            Engine.revDown();
            Menus.renderEngBtn();
            cur.getClassList().add("on");
            return;
        }
        if ("select".equals(k)) {
            Dom.fire(cur, "change");
            return;
        }
        if ("range".equals(k)) return;
        if ("text".equals(k) || "textarea".equals(k)) {
            cur.focus();
            return;
        }
        cur.click();
    }

    private static void revUp() {
        if (!rev) return;
        rev = false;
        Engine.revHold = false;
        Dom.byId("revBtn").getClassList().remove("on");
    }

    private static void back() {
        if (cur != null && ("text".equals(Dom.kind(cur)) || "textarea".equals(Dom.kind(cur)))) cur.blur();
        if ("results".equals(layer)) { // 結算：先移到「回選單」，再按一次才離開
            Dom.El g = find("toGarage");
            if (cur != null && g != null && Js.same(cur, g)) g.click();
            else pick(g);
            return;
        }
        Dom.El b = "guide".equals(layer) && Guide.first() ? find("gdSkip") : firstOf(def(layer)[2]);
        if (b != null) b.click();
    }
}
