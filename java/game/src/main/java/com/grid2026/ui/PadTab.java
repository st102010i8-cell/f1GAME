package com.grid2026.ui;

import com.grid2026.bridge.Dom;
import com.grid2026.bridge.Js;
import com.grid2026.bridge.Pads;
import com.grid2026.input.Pad;
import com.grid2026.save.Settings;

/**
 * 設定的「手把」分頁（4.0.0-alpha.5）：連接狀態與名稱、即時測試（搖桿、扳機、每個按鍵、換算後的轉向與踏板）、
 * 每個功能重新指定（重複時互換並提示）、恢復預設、死區、靈敏度、曲線、震動。不是標準配置的手把用同一套方式逐項指定。
 */
public final class PadTab {
    private PadTab() {
    }

    /** 正在等哪一個功能的新按鍵（−1 = 沒有）、是不是已經全部放開、還剩幾秒。 */
    private static int cap = -1;
    private static boolean ready;
    private static double left;
    private static final float[] base = new float[Pads.LEN];
    private static String msg = "";
    private static Dom.El[] keys;
    private static final int[] keyOn = new int[Pads.BT];
    private static boolean shownOn;
    /** 測試模式：手把只亮燈、不操作選單；按住 B（○）1 秒結束。 */
    private static boolean testing;
    private static double testT;

    static final String CSS = "body.padOn .padSel{outline:3px solid #fff!important;outline-offset:2px;box-shadow:0 0 0 2px #0b1016,0 0 0 8px rgba(255,190,40,.75)!important;border-radius:6px;position:relative;z-index:2}\nbody.padOn .tab.padSel{outline-offset:-4px;box-shadow:inset 0 0 0 1px rgba(255,190,40,.9)!important}\n"
            + "body.padOn #tutNext::after{content:\"（\" var(--padA) \"）\"}\n#padGone{margin:0 0 12px;padding:10px 14px;border-radius:8px;border-left:4px solid var(--signal);background:rgba(242,179,61,.14);color:var(--ink);font:600 14px/1.5 var(--f-body)}\n"
            + ".padWait{padding:18px 14px;margin:4px 0 6px;border:1px dashed #4a5867;border-radius:10px;text-align:center}\n.padWait b{display:block;font:800 19px/1.4 var(--f-body);color:var(--signal)}\n.padWait span{font-size:13px;color:var(--dim);line-height:1.6}\n"
            + ".padInfo{display:flex;flex-wrap:wrap;gap:6px 12px;align-items:center;margin:2px 0 10px;font-size:14px}\n.padInfo b{font-weight:700;overflow-wrap:anywhere}\n.padInfo i{font-style:normal;font-size:12px;border-radius:999px;padding:3px 10px;background:rgba(53,216,115,.16);color:#7df0a8}\n.padInfo i.x{background:rgba(242,179,61,.18);color:var(--signal)}\n"
            + ".padLive{display:grid;grid-template-columns:92px 92px minmax(0,1fr);gap:12px;align-items:center;padding:12px 12px 24px;background:var(--raise);border-radius:10px}\n"
            + ".padStk{position:relative;width:92px;height:92px;border-radius:50%;border:2px solid #4a5867;box-sizing:border-box}\n.padStk::before,.padStk::after{content:\"\";position:absolute;background:#33404e}\n.padStk::before{left:50%;top:8px;bottom:8px;width:1px}\n.padStk::after{top:50%;left:8px;right:8px;height:1px}\n"
            + ".padStk i{position:absolute;left:50%;top:50%;width:20px;height:20px;margin:-10px;border-radius:50%;background:var(--signal);z-index:1}\n.padStk u{position:absolute;left:0;right:0;bottom:-7px;text-align:center;font:600 11px/1 var(--f-body);color:var(--dim);text-decoration:none;transform:translateY(100%)}\n"
            + ".padBars{display:grid;gap:7px;font-size:12px}\n.padBars div{display:grid;grid-template-columns:64px minmax(0,1fr) 40px;gap:8px;align-items:center}\n.padBars s{position:relative;height:12px;border-radius:6px;background:#0d131a;overflow:hidden;text-decoration:none}\n"
            + ".padBars s i{position:absolute;top:0;bottom:0;left:0;width:0;background:#35d873}\n.padBars s.st i{background:var(--signal)}\n.padBars s.br i{background:#ff5a4a}\n.padBars em{font:600 12px/1 var(--f-mono);font-style:normal;text-align:right}\n"
            + ".padKeys{display:flex;flex-wrap:wrap;gap:6px;margin:16px 0 4px}\n.padKeys span{min-width:34px;text-align:center;font:700 12px/1 var(--f-body);padding:8px 8px;border-radius:7px;background:var(--raise);border:1px solid var(--rule);color:var(--dim)}\n.padKeys span.on{background:var(--signal);border-color:var(--signal);color:#0b1016}\n"
            + ".padMany{margin:0 0 14px}\n.padMany p{margin:6px 0 0}\n.padList{display:grid;gap:8px}\n.padPick{display:grid;grid-template-columns:auto minmax(0,1fr) auto;gap:4px 12px;align-items:center;width:100%;min-height:48px;padding:10px 14px;text-align:left;border-radius:10px;border:1px solid var(--rule);background:var(--raise);color:var(--ink);font:500 13px/1.4 var(--f-body);cursor:pointer}\n.padPick b{font-weight:800;font-size:14px;white-space:nowrap}\n.padPick span{color:var(--dim);overflow-wrap:anywhere}\n.padPick i{font-style:normal;font-size:12px;white-space:nowrap;color:var(--dim)}\n.padPick.on{border-color:var(--signal)}\n.padPick.on i{color:var(--signal);font-weight:700}\n"
            + ".krow.pad{grid-template-columns:minmax(0,1fr) 190px}\n#padMsg{min-height:20px;margin:6px 0;color:var(--signal);font-size:13px}\nbody.compact .krow.pad{grid-template-columns:minmax(0,1fr) 150px}\n"
            + "@media (max-width:560px){.padLive{grid-template-columns:92px 92px;justify-content:space-around;row-gap:24px}.padBars{grid-column:1/-1}}\n";

    // ================= 畫面 =================
    static String html() {
        StringBuilder b = new StringBuilder();
        b.append("<div class=\"srow\">");
        if (!Pad.supported()) b.append("<div class=\"padWait\"><b>這個瀏覽器不支援手把</b><span>請改用新版的 Chrome、Edge、Safari 或 Firefox。</span></div>");
        else if (!Pad.on && Pad.any) b.append("<div class=\"padWait\"><b>請按手把任一按鍵</b><span>按哪一支，就用哪一支；也可以在下面選。</span></div>").append(pads());
        else if (!Pad.on) b.append("<div class=\"padWait\"><b>請按手把任一按鍵</b><span>先用 USB 或藍牙接上手把（iPad、iPhone、Android：在系統的藍牙設定配對），再按一下任一按鍵，瀏覽器才會偵測到它。<br>支援 Xbox、PlayStation，以及其他標準配置的手把。</span></div>");
        else {
            boolean st = Pad.standard();
            b.append("<div class=\"padInfo\"><b>").append(Screens.esc(Pad.name())).append("</b>").append(st ? "<i>標準配置</i>" : "<i class=\"x\">不是標準配置</i>").append("</div>");
            b.append(pads());
            if (!st) b.append("<p style=\"margin:0 0 10px\">這支手把的按鍵順序和一般手把不同，請在下面的「按鍵對應」逐項按一下格子，再按手把上想用的按鍵或推搖桿。</p>");
            b.append("<div class=\"padLive\">").append(stick(0, "左搖桿")).append(stick(1, "右搖桿")).append("<div class=\"padBars\">").append(bar(0, "轉向", "st")).append(bar(1, "油門", ""))
                    .append(bar(2, "煞車", "br")).append("</div></div><div class=\"padKeys\">");
            int n = Math.min(Pads.BT, (int) Pad.raw[41]);
            for (int i = 0; i < n; i++) b.append("<span id=\"padK").append(i).append("\">").append(st ? Pad.btn(i) : String.valueOf(i)).append("</span>");
            b.append("</div><button class=\"btn ").append(testing ? "" : "ghost").append("\" id=\"padTest\" type=\"button\" style=\"margin-top:10px\">").append(testing ? "測試中：按住 " + Pad.btn(1) + " 1 秒結束" : "測試每個按鍵")
                    .append("</button><p>").append(testing ? "現在手把不會操作選單，可以放心按每一個鍵。" : "開始測試後，手把暫時不操作選單。").append("按一下、推一下，對應的地方就會亮。轉向、油門、煞車顯示的是套用死區與曲線之後、車子真正收到的值").append(st ? "。</p>" : "；其他搖桿軸：<span id=\"padAx\"></span></p>");
        }
        b.append("</div>");
        for (int a = 0; a < Pad.ACTS.length; a++) {
            String v = Pad.bindOf(a);
            b.append("<div class=\"krow pad\"><span>").append(Pad.ACTS[a][1]).append("</span><button type=\"button\" class=\"keyb").append(cap == a ? " wait" : v.isEmpty() ? " empty" : "").append("\" id=\"pk-").append(a)
                    .append("\">").append(cap == a ? wait(a) : Screens.esc(Pad.text(v))).append("</button></div>");
        }
        b.append("<div style=\"padding:6px 0 8px\" id=\"padMapEnd\"><p id=\"padMsg\" role=\"status\">").append(Screens.esc(msg)).append("</p><button class=\"btn ghost\" id=\"padDef\" type=\"button\">恢復預設對應</button></div>");
        b.append(range("padDead", "轉向死區", Pad.opt("padDead", 8), 0, 30, 1, "%", "搖桿放開時的小晃動不轉向；車子自己偏一邊就調大。"))
                .append(range("padSens", "轉向靈敏度", Pad.opt("padSens", 1), 0.5, 1.5, 0.05, "×", "推同樣的距離，數字越大轉得越多。"))
                .append(range("padCurve", "轉向曲線", Pad.opt("padCurve", 45), 0, 100, 5, "", "0 是線性；越大中間越柔和、越容易微調，推到底一樣是全轉。車速越快會自動再柔和一點。"))
                .append(range("padThr", "油門死區", Pad.opt("padThr", 4), 0, 30, 1, "%", "")).append(range("padBrk", "煞車死區", Pad.opt("padBrk", 4), 0, 30, 1, "%", "扳機放開時還有一點數值就調大；踩到底一定是 100%。"));
        if (Pad.canRumble()) {
            String v = Settings.a("padVib");
            b.append("<div class=\"srow\"><div class=\"lbl\">震動</div><div class=\"seg\" id=\"sPadVib\">");
            for (String[] o : new String[][] {{"off", "關"}, {"weak", "弱"}, {"strong", "強"}})
                b.append("<button type=\"button\" id=\"sPadVib-").append(o[0]).append("\" data-v=\"").append(o[0]).append("\" aria-pressed=\"").append(o[0].equals("off".equals(v) || "weak".equals(v) ? v : "strong")).append("\">").append(o[1]).append("</button>");
            b.append("</div><p>壓路緣石、碰撞、防鎖死介入、輪胎打滑時震動。</p></div>");
        }
        return b.toString();
    }

    /** 連接兩支以上（或正在用的那支斷線、別支還在）：全部列出來，選一支用。 */
    private static String pads() {
        int[] l = Pad.list();
        if (l.length < 2 && (l.length == 0 || Pad.on)) return "";
        StringBuilder b = new StringBuilder("<div class=\"padMany\"><div class=\"lbl\">使用哪一支手把</div><div class=\"padList\" role=\"radiogroup\" aria-label=\"使用哪一支手把\">");
        for (int i : l) {
            boolean me = i == Pad.current();
            b.append("<button type=\"button\" role=\"radio\" class=\"padPick").append(me ? " on" : "").append("\" id=\"padPick-").append(i).append("\" data-i=\"").append(i).append("\" aria-checked=\"").append(me)
                    .append("\"><b>手把 ").append(i + 1).append("</b><span>").append(Screens.esc(Pad.shortName(i))).append("</span><i>").append(me ? "使用中" : "改用這支").append("</i></button>");
        }
        return b.append("</div><p>按下另一支手把的任一按鍵也會換成它；比賽進行中不會換，要先暫停。</p></div>").toString();
    }

    private static String stick(int i, String t) {
        return "<div class=\"padStk\"><i id=\"padS" + i + "\"></i><u>" + t + "</u></div>";
    }

    private static String bar(int i, String t, String c) {
        return "<div><span>" + t + "</span><s class=\"" + c + "\"><i id=\"padB" + i + "\"></i></s><em id=\"padN" + i + "\">0</em></div>";
    }

    private static String range(String k, String t, double v, double lo, double hi, double step, String u, String note) {
        return "<div class=\"srow\"><div class=\"lbl\">" + t + " <b id=\"" + k + "V\">" + show(v, u) + "</b></div><input type=\"range\" id=\"s-" + k + "\" min=\"" + Js.numStr(lo) + "\" max=\"" + Js.numStr(hi) + "\" step=\"" + Js.numStr(step)
                + "\" value=\"" + Js.numStr(v) + "\" aria-label=\"" + t + "\">" + (note.isEmpty() ? "" : "<p>" + note + "</p>") + "</div>";
    }

    private static String show(double v, String u) {
        return "×".equals(u) ? Js.fixed(v, 2) + "×" : Math.round(v) + u;
    }

    private static String wait(int a) {
        return a == 0 ? "把搖桿往右推到底…" : a < 3 ? "按下扳機或按鍵…" : "按下手把按鍵…";
    }

    static void bind() {
        for (int a = 0; a < Pad.ACTS.length; a++) {
            final int k = a;
            Dom.on(Dom.byId("pk-" + a), "click", e -> {
                if (!Pad.on) msg = "請先接上手把，並按一下任一按鍵";
                else if (cap == k) cancel();
                else {
                    cap = k;
                    ready = false;
                    left = 8;
                    msg = "8 秒內按手把；Esc 或再點一下格子取消";
                }
                SettingsView.render();
            }, false);
        }
        for (int i : Pad.list()) {
            Dom.El p = Dom.byId("padPick-" + i);
            if (p != null) Dom.on(p, "click", e -> Pad.choose(i), false);
        }
        Dom.El ts = Dom.byId("padTest");
        if (ts != null) Dom.on(ts, "click", e -> {
            testing = !testing;
            testT = 0;
            SettingsView.render();
        }, false);
        Dom.on(Dom.byId("padDef"), "click", e -> {
            cancel();
            Pad.resetBinds();
            msg = "已恢復預設對應";
            Settings.save();
            SettingsView.render();
        }, false);
        String[][] R = {{"padDead", "%"}, {"padSens", "×"}, {"padCurve", ""}, {"padThr", "%"}, {"padBrk", "%"}};
        for (String[] r : R) {
            Dom.El s = Dom.byId("s-" + r[0]);
            Dom.on(s, "input", e -> {
                double v = Js.parseFloat(s.getValue());
                Js.set(Settings.assist(), r[0], v);
                Dom.byId(r[0] + "V").setTextContent(show(v, r[1]));
                Pad.load();
                Settings.save();
            }, false);
        }
        Dom.El vb = Dom.byId("sPadVib");
        if (vb != null) Dom.on(vb, "click", e -> {
            Dom.El b = Dom.closest(e.getTarget(), "button");
            if (b == null) return;
            Js.set(Settings.assist(), "padVib", b.getAttribute("data-v"));
            Pad.load();
            Settings.save();
            SettingsView.render();
            Pad.test();
        }, false);
        keys = new Dom.El[Pads.BT];
        for (int i = 0; i < keys.length; i++) {
            keys[i] = Dom.byId("padK" + i);
            keyOn[i] = 0;
        }
        shownOn = Pad.on;
    }

    /** 手把接上、拔掉、換一支：分頁開著就重畫。 */
    public static void changed() {
        cap = -1;
        testing = false;
        Dom.rootVar("--padA", "\"" + Pad.btn(0) + "\"");
        if (open()) SettingsView.render();
    }

    /** 正在等新的按鍵或測試按鍵：這時按別支手把不換過去。 */
    public static boolean waiting() {
        return open() && (cap >= 0 || testing);
    }

    private static boolean open() {
        return SettingsView.isOpen() && "pad".equals(SettingsView.tabName());
    }

    /** 離開分頁、關掉設定、Esc：不等了。傳回原本是不是在等。 */
    static boolean cancel() {
        boolean w = cap >= 0 || testing;
        cap = -1;
        testing = false;
        msg = "";
        return w;
    }

    // ================= 每格（有手把時） =================
    /** 即時顯示；正在等新的按鍵時傳回 true（這一格的手把操作不給選單用）。 */
    public static boolean frame(double dt) {
        if (!open()) {
            cap = -1;
            testing = false;
            return false;
        }
        if (shownOn != Pad.on) SettingsView.render();
        live();
        if (testing) {
            testT = Pad.raw[8 + 1] > 0.5 ? testT + dt : 0;
            if (testT > 1) {
                testing = false;
                Pad.block();
                SettingsView.render();
            }
            return true;
        }
        if (cap < 0) return false;
        capture(dt);
        return true;
    }

    private static void live() {
        float[] r = Pad.raw;
        for (int i = 0; i < 2; i++) {
            Dom.El d = Dom.byId("padS" + i);
            if (d == null) return;
            d.getStyle().setProperty("transform", "translate(" + Js.fixed(r[i * 2] * 34, 1) + "px," + Js.fixed(r[i * 2 + 1] * 34, 1) + "px)");
        }
        double st = Pad.steerOut(0);
        Dom.Style s = Dom.byId("padB0").getStyle();
        s.setProperty("left", Js.fixed(st < 0 ? 50 + st * 50 : 50, 1) + "%");
        s.setProperty("width", Js.fixed(Math.abs(st) * 50, 1) + "%");
        Dom.byId("padN0").setTextContent(String.valueOf(Math.round(st * 100)));
        for (int i = 1; i < 3; i++) {
            double v = i == 1 ? Pad.thrOut() : Pad.brkOut();
            Dom.byId("padB" + i).getStyle().setProperty("width", Js.fixed(v * 100, 1) + "%");
            Dom.byId("padN" + i).setTextContent(String.valueOf(Math.round(v * 100)));
        }
        for (int i = 0; i < Pads.BT; i++) {
            int on = r[8 + i] > 0.12 ? 1 : 0;
            if (keys[i] == null || on == keyOn[i]) continue;
            keyOn[i] = on;
            keys[i].getClassList().toggle("on", on == 1);
        }
        Dom.El ax = Dom.byId("padAx");
        if (ax != null) {
            StringBuilder b = new StringBuilder();
            for (int i = 0; i < Math.min(8, (int) r[40]); i++) b.append(i > 0 ? "　" : "").append(i).append("：").append(Js.fixed(r[i], 2));
            ax.setTextContent(b.toString());
        }
    }

    private static void capture(double dt) {
        float[] r = Pad.raw;
        if (!ready) { // 先等現在按著的（按 A 進來的那一下）放開，記下靜止的位置
            for (int i = 0; i < Pads.BT; i++) if (r[8 + i] > 0.3) return;
            ready = true;
            System.arraycopy(r, 0, base, 0, base.length);
            return;
        }
        if ((left -= dt) <= 0) {
            cancel();
            msg = "沒有收到按鍵，維持原本的設定";
            SettingsView.render();
            return;
        }
        if (cap != 0) for (int i = 0; i < Pads.BT; i++) if (r[8 + i] > 0.5 && base[8 + i] < 0.4) {
            assign("b" + i);
            return;
        }
        for (int i = 0; i < Pads.AX; i++) {
            double d = r[i] - base[i];
            if (Math.abs(d) < 0.6) continue;
            if (cap == 0) assign((d < 0 ? "-a" : "a") + i);
            else if (Math.abs(base[i]) > 1.05) assign("a" + i + ":" + Js.fixed(base[i], 3) + ":" + Js.fixed(r[i], 3)); // 十字鍵當成一個軸回報的手把
            else assign("a" + i + ":" + (base[i] < -0.7 ? "-1" : base[i] > 0.7 ? "1" : "0") + ":" + (d > 0 ? "1" : "-1"));
            return;
        }
    }

    /** 指定；別的功能已經用了同一個就互換，並說清楚。 */
    private static void assign(String v) {
        int a = cap;
        cap = -1;
        String old = Pad.bindOf(a);
        msg = Pad.ACTS[a][1] + "：" + Pad.text(v);
        if (!v.equals(old)) for (int k = 0; k < Pad.ACTS.length; k++) {
            if (k == a || !same(Pad.bindOf(k), v)) continue;
            boolean fit = !old.isEmpty() && (k == 0) == (a == 0); // 轉向只能用搖桿軸
            Pad.setBind(k, fit ? old : "");
            msg = "重複：「" + Pad.text(v) + "」原本是「" + Pad.ACTS[k][1] + "」，已改給「" + Pad.ACTS[a][1] + "」；" + (fit ? "「" + Pad.ACTS[k][1] + "」換成「" + Pad.text(old) + "」" : "「" + Pad.ACTS[k][1] + "」現在沒有設定");
        }
        Pad.setBind(a, v);
        Pad.block();
        Settings.save();
        SettingsView.render();
    }

    /** 同一個按鍵，或同一個軸的同一邊。 */
    private static boolean same(String x, String y) {
        if (x.equals(y)) return true;
        String p = x.startsWith("-") ? x.substring(1) : x, q = y.startsWith("-") ? y.substring(1) : y;
        boolean fx = p.indexOf(':') < 0, fy = q.indexOf(':') < 0; // 轉向用掉整個軸
        if (!p.startsWith("a") || !q.startsWith("a") || !fx && !fy) return false;
        return ax(p).equals(ax(q));
    }

    private static String ax(String p) {
        int c = p.indexOf(':');
        return c < 0 ? p : p.substring(0, c);
    }
}
