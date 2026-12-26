package com.grid2026.ui;

import com.grid2026.bridge.Dom;
import com.grid2026.bridge.Js;
import com.grid2026.car.Team;
import com.grid2026.race.CarNumber;
import com.grid2026.race.Options;

/** 選車隊畫面的車號欄（4.0.0-alpha.66），放在車手名稱旁邊：直接輸入或按 −／＋。規則見 {@link CarNumber}。 */
final class NumberView {
    private NumberView() {
    }

    static final String CSS = ".driverRow{grid-template-columns:auto minmax(0,1fr) auto}\n.driverRow .dh{grid-column:1 / -1}\n.driverRow .nBox{display:flex;align-items:center;gap:4px}\n.driverRow .nBox .dl{margin-right:5px}\n"
            + "#menu .driverRow #pNum:not(#z){width:44px;padding-left:2px;padding-right:2px;text-align:center;font-family:var(--f-mono)}\n"
            + "#menu .driverRow .nBox button{flex:none;width:36px;min-height:38px;padding:0;font-size:18px;line-height:1}\n"
            + ".driverRow .nMsg{grid-column:1 / -1;font-size:11.5px;color:var(--signal)}\n.driverRow .nMsg[hidden]{display:none}\n"
            // 直拿的手機：自己一行，按鈕大一點
            + "@media (max-width:600px) and (orientation:portrait){.driverRow .nBox{grid-column:1 / -1}#menu .driverRow .nBox button{width:48px;min-height:44px}#menu .driverRow #pNum:not(#z){width:72px}}\n";

    private static Dom.El inp, msg;
    private static int timer;

    static void install() {
        Dom.El row = Dom.query("#menu .driverRow"), dh = Dom.query(row, ".dh"), box = Dom.create("span");
        box.setClassName("nBox");
        box.setInnerHTML("<span class=\"dl\">車號</span><button class=\"mini-btn\" id=\"numDn\" type=\"button\" aria-label=\"車號減一\">−</button>"
                + "<input id=\"pNum\" type=\"text\" inputmode=\"numeric\" autocomplete=\"off\" enterkeyhint=\"done\" aria-label=\"車號，1 到 99，空白時用車隊的車號\">"
                + "<button class=\"mini-btn\" id=\"numUp\" type=\"button\" aria-label=\"車號加一\">+</button>");
        row.insertBefore(box, dh);
        msg = Dom.create("span");
        msg.setClassName("nMsg");
        msg.setAttribute("aria-live", "polite");
        row.insertBefore(msg, dh);
        dh.setTextContent("名稱空白時顯示為「玩家1」，最多 16 字；車號 1–99，空白時用車隊的車號");
        inp = Dom.byId("pNum");
        show();
        // 整列是車手名稱的 label：點「車號」兩個字不要跳到名稱欄
        Dom.on(box, "click", e -> e.preventDefault(), false);
        Dom.on(inp, "input", e -> typed(), false);
        Dom.on(inp, "blur", e -> show(), false);
        Dom.on(Dom.byId("numDn"), "click", e -> step(-1), false);
        Dom.on(Dom.byId("numUp"), "click", e -> step(1), false);
        render();
    }

    private static void step(int d) {
        int n = CarNumber.mine(Team.ALL[Options.team]) + d;
        set(n < 1 ? CarNumber.MAX : n > CarNumber.MAX ? 1 : n);
        show();
    }

    /** 只留數字（全形也算），最多兩位。 */
    private static void typed() {
        String v = inp.getValue();
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < v.length() && b.length() < 2; i++) {
            char c = v.charAt(i);
            if (c >= '０' && c <= '９') c = (char) (c - '０' + '0');
            if (c >= '0' && c <= '9') b.append(c);
        }
        if (!v.equals(b.toString())) inp.setValue(b.toString());
        set(CarNumber.parse(b.toString()));
    }

    private static void show() {
        int n = CarNumber.picked();
        inp.setValue(n > 0 ? String.valueOf(n) : "");
    }

    private static void set(int n) {
        if (n == CarNumber.picked()) return;
        CarNumber.pick(n);
        Menus.renderStats();
        // 車庫的車、橫幅與後牆：停下來才重畫，連按時不會卡
        Dom.clearTimeout(timer);
        timer = Js.timeout(Garage::renumber, 180);
    }

    /** 車號或車隊改變：空白時的提示、撞號的說明。 */
    static void render() {
        if (inp == null) return;
        Team t = Team.ALL[Options.team];
        inp.setAttribute("placeholder", String.valueOf(t.nums[0]));
        int[] o = CarNumber.taken();
        msg.setHidden(o == null);
        if (o != null) msg.setTextContent(CarNumber.picked() + " 號原本是 " + Team.ALL[o[0]].drivers[o[1]] + " 的，比賽時改用 " + t.nums[0] + " 號");
    }
}
