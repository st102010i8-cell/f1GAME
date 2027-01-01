package com.grid2026.ui;

import com.grid2026.bridge.Dom;
import com.grid2026.bridge.Js;
import com.grid2026.bridge.Storage;
import com.grid2026.energy.Ers;
import com.grid2026.input.Controls;
import com.grid2026.input.TouchEdit;
import com.grid2026.input.TouchLayout;
import com.grid2026.race.Options;
import com.grid2026.render.RacingLineView;
import com.grid2026.save.Settings;
import com.grid2026.track.TrackDef;
import com.grid2026.track.TrackDefs;
import com.grid2026.tyre.Tyres;
import org.teavm.jso.JSObject;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * 選賽道畫面的新手引導（原 js/guide.js）：聚光燈——其餘變暗、亮出真正的元件，旁邊一張說明卡。
 *
 * <p>教的是選擇與準備一場比賽（開車由新手教學 {@link Tutorial} 教）。第一次進選賽道畫面、畫面穩定後自己打開，
 * 其他對話框（教學詢問、設定、排行榜、全螢幕說明）開著時不會開；「？引導」可以再開。「跳過」只是這次關掉；
 * 勾「不再顯示」或走到最後一步就不再自己打開。卡片上的每個數字都讀自遊戲本身的資料（輪胎、溫度、ERS 模式、
 * 按鍵設定、觸控配置）。亮起來的元件可以真的操作（在那裡選賽道、選輪胎都算數），周圍全部擋住。
 */
public final class Guide {
    private Guide() {
    }

    static final String KEY = "grid26.guide";
    static final double WAIT = 0.6, PAD = 6, GAP = 12, EDGE = 8;
    private static boolean on, tried, applied;
    private static int i;
    private static double calm;
    private static String sig = "", tyre = "M", ctl;

    public static boolean open() {
        return on;
    }

    /** 在第一步（手把的返回鍵這時是跳過）。 */
    static boolean first() {
        return i == 0;
    }

    /** 換了操作裝置：這一步的內容重寫（按鍵表）。 */
    public static void refresh() {
        if (!on) return;
        render();
        sig = "";
    }

    // 推薦的第一場設定（按下按鈕才套用）
    private static final String REC_TYRE = "M", REC_GEARBOX = "auto", REC_LINE = "full", REC_FORM = "auto";
    private static final int REC_LAPS = 3;
    private static final double REC_DIFF = 0.88;
    private static final String[] TOUCH = {"tWheel", "tLeft", "tRight", "tBrake", "tThr", "tUp", "tDn", "tX", "tOT", "tMode", "tCam", "tBack"};
    private static final String[] SHORT = {"方向盤", "◀", "▶", "煞車", "油門", "▲升", "▼降", "X", "OT", "電能", "視角", "後看"};
    private static final String[] KEYS = {"throttle", "brake", "left", "right", "shiftUp", "shiftDown", "aero", "overtake", "ersUp", "ersDown", "camera", "lookBack", "pitLim", "pitTyre", "line", "reset", "pause"};

    private static Dom.El $(String id) {
        return Dom.byId(id);
    }

    private static String esc(String s) {
        return Screens.esc(s);
    }

    private static String hex(double[] a) {
        StringBuilder b = new StringBuilder("#");
        for (double v : a) {
            int k = (int) Math.round(Math.max(0, Math.min(1, v)) * 255);
            String h = Integer.toHexString(k);
            if (h.length() < 2) b.append('0');
            b.append(h);
        }
        return b.toString();
    }

    private static String sw(String c) {
        return "<i class=\"gdSw\" style=\"background:" + c + "\"></i>";
    }

    private static boolean mflow() {
        return Dom.body().getClassList().contains("mflow");
    }

    private static boolean tt() {
        return Options.tt();
    }

    private static String pct(double v) {
        return (v >= 0 ? "+" : "−") + Math.abs(Math.round(v * 100)) + "%";
    }

    private static String fix1(double v) {
        return Js.fixed(v, 1);
    }

    private static String num(double v) {
        return Js.numStr(v);
    }

    private static boolean manual() {
        return "manual".equals(Settings.a("gearbox"));
    }

    // ---- 比賽裡觸控按鈕的位置：這個畫面尺寸存下的配置，沒有就是預設位置 ----
    private static final class Cell {
        final int k;
        final double x, y, w, h;

        Cell(int k, double x, double y, double w, double h) {
            this.k = k;
            this.x = x;
            this.y = y;
            this.w = w;
            this.h = h;
        }
    }

    private static List<Cell> touchMap() {
        Dom.El T = $("touch");
        boolean was = T.isHidden();
        String vis = T.getStyle().getPropertyValue("visibility");
        boolean man = manual(), h0 = $("tUp").isHidden(), h1 = $("tDn").isHidden();
        T.getStyle().setProperty("visibility", "hidden");
        T.setHidden(false);
        $("tUp").setHidden(!man);
        $("tDn").setHidden(!man);
        JSObject L = TouchLayout.copyForGuide();
        List<Cell> out = new ArrayList<>();
        double W = Dom.width(), H = Dom.height();
        double[] r = new double[4];
        for (int k = 0; k < TOUCH.length; k++) {
            Dom.El el = $(TOUCH[k]);
            if (el.isHidden() || el.getOffsetWidth() == 0) continue;
            JSObject l = Js.has(L, TOUCH[k]) ? Js.get(L, TOUCH[k]) : null;
            double x, y, w, h;
            if (l != null && !Js.isNull(l)) {
                double s = Js.num(l, "s");
                if (Double.isNaN(s) || s == 0) s = 1;
                w = el.getOffsetWidth() * s;
                h = el.getOffsetHeight() * s;
                x = Js.num(l, "cx") * W - w / 2;
                y = Js.num(l, "cy") * H - h / 2;
            } else {
                Dom.rect(el, r);
                x = r[0];
                y = r[1];
                w = r[2] - r[0];
                h = r[3] - r[1];
            }
            out.add(new Cell(k, x, y, w, h));
        }
        $("tUp").setHidden(h0);
        $("tDn").setHidden(h1);
        T.setHidden(was);
        T.getStyle().setProperty("visibility", vis);
        return out;
    }

    private static String touchHTML() {
        double W = Dom.width(), H = Dom.height();
        StringBuilder cells = new StringBuilder();
        for (Cell c : touchMap())
            cells.append("<b class=\"gdTc\" style=\"left:").append(fix1(c.x / W * 100)).append("%;top:").append(fix1(c.y / H * 100)).append("%;width:").append(fix1(c.w / W * 100))
                    .append("%;height:").append(fix1(c.h / H * 100)).append("%\"><span>").append(SHORT[c.k]).append("</span></b>");
        String m = Controls.steerMode(), sm = "drag".equals(m) ? "左下正方形轉向區：按住左右滑動" : "rotate".equals(m) ? "左下方向盤：按住繞圈轉動" : "buttons".equals(m) ? "左下 ◀ ▶ 兩個鍵" : "tilt".equals(m) ? "把手機當方向盤，左右轉動" : "";
        return "<div class=\"gdScr\" style=\"aspect-ratio:" + num(W) + "/" + num(H) + ";width:min(100%,calc(var(--gdScrH) * " + Js.fixed(W / H, 3) + "))\">" + cells + "</div>\n"
                + "  <ul class=\"gdList\"><li>轉向：" + sm + "</li><li>右下：<b>油門</b>與<b>煞車</b>踏板，手指越高踩越深</li>\n"
                + "  <li>" + (manual() ? "<b>▲升／▼降</b>：手動換檔" : "換檔：目前自動（設定 → 輔助與起跑可改手動，會多出 ▲升／▼降）") + "</li>\n"
                + "  <li>" + (Settings.aeroAuto() ? "直線／彎道模式會自動切換、" : "<b>X</b> 直道模式、") + "<b>OT</b> 超車模式、<b>電能</b> 切換 ERS 模式、<b>視角</b> 切換鏡頭、<b>後看</b>（↶）按住看後方</li>\n"
                + "  <li>位置是你目前這個尺寸的配置；可在「設定 → 駕駛與觸控 → 調整觸控配置」拖曳調整</li></ul>";
    }

    private static String keysHTML() {
        StringBuilder b = new StringBuilder("<table class=\"gdKeys\"><tbody>");
        for (String a : KEYS) {
            String name = a;
            for (String[] ac : Settings.ACTIONS) if (ac[0].equals(a)) name = ac[1];
            b.append("<tr><th>").append(esc(name)).append("</th><td>").append(Hud.keyHtml(a)).append("</td></tr>");
        }
        b.append("</tbody></table>\n  <p class=\"gdNote\">這是你目前的按鍵設定（含自訂），可在「設定 → " + (com.grid2026.input.Pad.active() ? "手把" : "按鍵操作") + "」修改。").append(manual() ? "" : "換檔目前是自動，不必按升降檔。").append("</p>");
        return b.toString();
    }

    private static boolean touchFirst() {
        String t = Settings.a("touch");
        return "on".equals(t) || ("auto".equals(t) && Dom.pointerCoarse());
    }

    // ---- 輪胎卡片（軟／中／硬）與輪胎面板說明，全部來自 Tyres ----
    private static String tyreHTML() {
        String k = tyre, cur = Tyres.pick("tyre");
        StringBuilder cards = new StringBuilder();
        for (int j = 0; j < 3; j++) {
            String c = Tyres.COMP[j];
            cards.append("<button type=\"button\" class=\"gdTy").append(c.equals(k) ? " on" : "").append("\" data-gd=\"ty:").append(c).append("\" aria-pressed=\"").append(c.equals(k))
                    .append("\"><i class=\"gdDot\" style=\"border-color:").append(Tyres.COL[j]).append("\"></i><b>").append(Tyres.NAME[j]).append("</b><small>")
                    .append("S".equals(c) ? "紅" : "M".equals(c) ? "黃" : "白").append(c.equals(cur) ? " · 目前" : "").append("</small>\n    <span>抓地 ")
                    .append("M".equals(c) ? "基準" : pct(Tyres.GRIP[j] - 1)).append("</span><span>磨耗 ×").append(num(Tyres.WEAR[j])).append("</span><span>升溫 ×")
                    .append(num(Tyres.HEAT[j])).append("</span></button>");
        }
        int ki = Tyres.index(k);
        return "<div class=\"gdTys\">" + cards + "</div><p class=\"gdTyN\">" + esc(Menus.tyreNote(k, 2)) + "</p>\n"
                + "  <p class=\"gdNote\">輪胎分 C1（最硬）到 C5（最軟）五級，每條賽道用其中三級當硬、中、軟；雨天另外有半雨胎（綠，雨後濕地）和全雨胎（藍，下雨）；上面是 C2 到 C4 的數字。點卡片比較；真正選用請點後面亮起的「起跑輪胎」按鈕，或下一步的推薦設定。</p>";
    }

    private static String tempHTML() {
        double T0 = Tyres.T0;
        double[] b = Tyres.BEST, h = Tyres.HUD;
        long low = Math.round(Tyres.LIFE_LOW * 100);
        double[][] demo = {{h[0] - 10, 96}, {T0, 88}, {b[0] + 10, 62}, {h[1] + 4, 31}};
        StringBuilder d = new StringBuilder();
        for (double[] x : demo) d.append("<b style=\"background:").append(Tyres.hudCol(x[0])).append("\">").append(num(x[1])).append("</b>");
        return "<div class=\"gdTyPanel\"><div class=\"gdTyGrid\">" + d + "</div><span>比賽畫面的輪胎面板：<br>四格＝四個輪胎，數字＝剩餘壽命 %</span></div>\n"
                + "  <ul class=\"gdList\"><li>" + sw(Tyres.COLD) + "<b>藍</b>＝太冷（" + num(h[0]) + "°C 以下），抓地不足</li>\n"
                + "  <li>" + sw(Tyres.OK) + "<b>綠</b>＝正常；" + num(b[0]) + "–" + num(b[1]) + "°C 抓地最好</li>\n"
                + "  <li>" + sw(Tyres.WARM) + sw(Tyres.HOT) + "<b>橘／紅</b>＝過熱（" + num(h[1]) + "°C 以上），磨耗加快、抓地下降</li>\n"
                + "  <li>出發時胎溫約 " + num(T0) + "°C，低於最佳區間：<b>第一圈煞車早一點、油門溫柔一點</b></li>\n"
                + (tt() ? "  <li>計時賽的輪胎<b>不會磨耗</b>，可以一直跑；胎溫還是會影響抓地</li>\n" : "  <li>剩餘壽命低於 <b>" + low + "%</b> 抓地明顯下降，車隊會用無線電提醒進站；開進維修道就會換新胎</li>\n")
                + "  <li>" + (tt() ? "計時賽在暫停選單選輪胎會立刻換上新胎" : "下一次進站要換的輪胎，在<b>暫停選單</b>選") + "</li></ul>";
    }

    // ---- 步驟：target() = 要照亮的元件（第一組看得到的），prep() = 讓它們出現在畫面上 ----
    private static final class Step {
        final String t;
        final boolean wide, look, last;
        final Supplier<Dom.El[]> target;
        final Runnable prep;
        final Supplier<String> b;

        Step(String t, boolean wide, boolean look, boolean last, Supplier<Dom.El[]> target, Runnable prep, Supplier<String> b) {
            this.t = t;
            this.wide = wide;
            this.look = look;
            this.last = last;
            this.target = target;
            this.prep = prep;
            this.b = b;
        }
    }

    private static Runnable tab(String t) {
        return () -> {
            if (!Dom.body().getClassList().contains("compact")) Menus.tdTab(t);
        };
    }

    private static Dom.El[] els(String... ids) {
        Dom.El[] o = new Dom.El[ids.length];
        for (int k = 0; k < ids.length; k++) o[k] = $(ids[k]);
        return o;
    }

    private static int trackIdx(String id) {
        for (int k = 0; k < TrackDefs.ALL.length; k++) if (TrackDefs.ALL[k].id.equals(id)) return k;
        return -1;
    }

    private static String diffNote(double d) {
        double[] K = {0.88, 0.92};
        return d == K[0] ? Menus.DIFF_NOTE[0] : Menus.DIFF_NOTE[1];
    }

    private static final Step[] STEPS = {
            new Step("選賽道", false, false, false, () -> els("trks"), tab("info"), () -> {
                int P = trackIdx("park"), R = trackIdx("at-1969");
                StringBuilder lbl = new StringBuilder();
                for (int k = 1; k < Menus.DIFF_LBL.length; k++) lbl.append(k > 1 ? "、" : "").append(Menus.DIFF_LBL[k]);
                StringBuilder bt = new StringBuilder();
                for (int k : new int[]{P, R})
                    if (k >= 0)
                        bt.append("<button type=\"button\" class=\"mini-btn\" data-gd=\"trk:").append(k).append("\">").append(esc(TrackDefs.ALL[k].zh)).append(' ').append(esc(TrackDefs.ALL[k].name)).append("</button>");
                return "賽道依難度排列，<b>★ 越多越難</b>（" + lbl + "）。第一次建議從入門的兩條開始：\n   <div class=\"gdBtns\">" + bt + "</div>\n   點左邊任何一條，背景就會飛到那條賽道上空。";
            }),
            new Step("賽道資訊", false, false, false, () -> els("tdSpec"), tab("info"), () -> {
                TrackDef d = TrackDefs.ALL[Options.track];
                String best = $("tsBest").getTextContent().trim();
                return "右邊面板是目前選的 <b>" + esc(d.name) + "</b>：長度 " + $("tsKm").getTextContent() + "、彎道 " + $("tsTurns").getTextContent() + "、直道模式區 "
                        + $("tsZones").getTextContent() + "、高低差 " + $("tsHr").getTextContent() + "。\n   <b>最佳單圈</b>是你在這條賽道計時賽的紀錄"
                        + (!best.isEmpty() && !"—".equals(best) ? "（目前 " + esc($("tsBest").getTextContent()) + "）" : "，跑過就會出現") + "。";
            }),
            new Step("模式：正賽或計時賽", false, false, false, () -> els("optMode"), tab("set"),
                    () -> "<ul class=\"gdList\"><li><b>正賽</b>：和其他電腦車一起從發車格起跑，比名次</li><li><b>計時賽</b>：賽道上只有你，專心跑單圈，成績進<b>排行榜</b></li></ul>第一次建議選<b>正賽</b>。"),
            new Step("圈數與對手強度", false, false, false, () -> tt() ? els("optMode") : els("optLaps", "optDiff"), tab("set"),
                    () -> tt() ? "圈數與對手強度只在<b>正賽</b>出現；切到正賽就能設定。建議 <b>3 圈</b>、對手<b>新手</b>或<b>簡單</b>。"
                            : "建議 <b>3 圈</b>（這條約 " + Menus.raceKm(TrackDefs.ALL[Options.track]) + "），對手選<b>新手</b>或<b>簡單</b>：<ul class=\"gdList\"><li>新手：" + esc(diffNote(0.88))
                            + "</li><li>簡單：" + esc(diffNote(0.92)) + "</li></ul>"),
            new Step("輪胎", true, false, false, () -> els("optTyre"), tab("set"), Guide::tyreHTML),
            new Step("胎溫與磨耗", true, false, false, () -> els("optTyre"), tab("set"), Guide::tempHTML),
            new Step("暖胎圈", false, false, false, () -> tt() ? els("optTT") : els("optForm"), tab("set"),
                    () -> tt() ? "計時賽沒有暖胎圈，改選出發方式：<b>從維修區出發</b>可以先自己暖胎，<b>跳過暖胎圈</b>直接以比賽速度開始計時。"
                            : "<ul class=\"gdList\"><li><b>自己跑</b>：" + esc(Menus.formNote("self")) + "</li><li><b>電腦帶跑</b>：" + esc(Menus.formNote("auto")) + "</li><li><b>跳過</b>："
                            + esc(Menus.formNote("skip")) + "</li></ul>第一次建議<b>電腦帶跑</b>：輪胎會先暖好。"),
            new Step("操作方式", true, true, false, () -> mflow() ? new Dom.El[0] : els("openSet2"), null, () -> {
                if (ctl == null) ctl = touchFirst() && !com.grid2026.input.Pad.active() ? "touch" : "keys";
                boolean t = "touch".equals(ctl);
                return "<div class=\"seg gdSeg\"><button type=\"button\" data-gd=\"ctl:touch\" aria-pressed=\"" + t + "\">觸控</button><button type=\"button\" data-gd=\"ctl:keys\" aria-pressed=\"" + !t
                        + "\">" + (com.grid2026.input.Pad.active() ? "手把" : "鍵盤") + "</button></div>" + (t ? touchHTML() : keysHTML());
            }),
            new Step("駕駛要點與 2026 規則", true, false, false, () -> new Dom.El[0], null, () -> {
                StringBuilder E = new StringBuilder();
                for (int k = 0; k < Ers.NAME.length; k++) E.append(k > 0 ? "、" : "").append("<b>").append(Ers.NAME[k]).append("</b> ").append(num(Ers.KW[k]));
                return "<ul class=\"gdList\"><li><b>先煞車、再轉彎</b>：直線上把速度降好，出彎方向回正再踩油門</li>\n"
                        + "   <li>賽車線顏色：" + sw(hex(RacingLineView.GO)) + "<b>綠</b>＝全油門、" + sw(hex(RacingLineView.LIFT)) + "<b>黃</b>＝收油、" + sw(hex(RacingLineView.BRAKE)) + "<b>紅</b>＝重煞</li>\n"
                        + "   <li><b>X 直道模式</b>：只在直道區段可以放平前後翼提高極速，進彎踩煞車會自動收回" + (Settings.aeroAuto() ? "（目前設定：自動切換，不用按）" : "") + "</li>\n"
                        + "   <li><b>ERS 電能模式</b>：" + E + " kW；輸出越低回收越多，長直道前留電</li>\n"
                        + "   <li><b>OT 超車模式</b>：" + num(Ers.OT_KW) + " kW；在偵測點與前車差 1 秒內，下一圈解鎖 350 kW，開著只放電不回充</li>\n"
                        + "   <li><b>尾流</b>：正賽的直道上，貼在前車正後方 35 公尺內阻力變小、越近越快（時速變藍色），追近後再抽到旁邊超車</li></ul>";
            }),
            new Step("新手推薦設定", false, false, false, () -> els("tdPaneSet"), tab("set"),
                    () -> "按下才會套用（之後都能再改）：<ul class=\"gdList\"><li>" + Tyres.NAME[Options.wxLevel() > 0 ? com.grid2026.car.Phy.bestComp(Options.wxLevel()) : Tyres.index(REC_TYRE)] + "、" + REC_LAPS + " 圈、對手新手</li><li>自動換檔、賽車線完整顯示</li><li>暖胎圈電腦帶跑</li></ul>\n"
                            + "   <button type=\"button\" class=\"btn" + (applied ? " ghost" : "") + "\" data-gd=\"apply\">" + (applied ? "✓ 已套用新手推薦設定" : "套用新手推薦設定") + "</button>"),
            new Step("準備好了", false, false, true, () -> mflow() ? els("mNext") : els("go"), null,
                    () -> "想先在空的練習賽道摸熟操作，就跑新手教學；已經會開，就直接上場。之後可以按右上角「？引導」再看一次。\n"
                            + "   <div class=\"gdEnd\"><button type=\"button\" class=\"btn\" data-gd=\"tut\">開始新手教學（實際駕駛約 3 分鐘）</button><button type=\"button\" class=\"btn ghost\" data-gd=\"go\">直接上場</button></div>"),
    };

    // ================= 開、關、換步 =================
    static void start(boolean auto) {
        if (on || !"tracks".equals(Game.state) || Flow.nav) return;
        on = true;
        tried = true;
        i = 0;
        applied = false;
        String ty = Tyres.pick("tyre");
        tyre = ty == null || ty.isEmpty() ? "M" : ty;
        ctl = null;
        Dom.setChecked($("gdNever"), false);
        $("gdNeverRow").setHidden(!auto && "done".equals(Storage.get(KEY)));
        $("guide").setHidden(false);
        go(0);
    }

    static void close(boolean done) {
        if (!on) return;
        on = false;
        $("guide").setHidden(true);
        sig = "";
        if (done || $("gdNever").isChecked()) Storage.set(KEY, "done");
        Dom.El b = $("guideBtn");
        if (b != null && Dom.laidOut(b)) Dom.focusNoScroll(b);
    }

    private static void go(int k) {
        if (k < 0 || k >= STEPS.length) return;
        i = k;
        Step s = STEPS[k];
        if (s.prep != null) s.prep.run();
        render();
        sig = "";
        place();
        Dom.focusNoScroll($("gdNext"));
    }

    private static void render() {
        Step s = STEPS[i];
        $("gdN").setTextContent("新手引導 " + (i + 1) + " / " + STEPS.length);
        $("gdT").setTextContent(s.t);
        $("gdB").setInnerHTML(s.b.get());
        Dom.scrollTop($("gdB"), 0);
        $("gdCard").getClassList().toggle("wide", s.wide);
        Dom.setDisabled($("gdPrev"), i == 0);
        $("gdNext").setTextContent(s.last ? "完成" : "下一步");
    }

    // ================= 光與卡片的位置（開著時每格：分頁淡入淡出、面板移動、視窗轉向） =================
    private static double clamp(double v, double a, double b) {
        return v < a ? a : v > b ? b : v;
    }

    private static void place() {
        if (!on) return;
        Step s = STEPS[i];
        double W = Dom.width(), H = Dom.height(), E = EDGE;
        double[] r = null, q = new double[4];
        for (Dom.El el : s.target.get()) {
            if (!Dom.laidOut(el)) continue;
            Dom.reveal(el);
            Dom.rect(el, q);
            if (r == null) r = q.clone();
            else {
                r[0] = Math.min(r[0], q[0]);
                r[1] = Math.min(r[1], q[1]);
                r[2] = Math.max(r[2], q[2]);
                r[3] = Math.max(r[3], q[3]);
            }
        }
        if (r != null) {
            r[0] = Math.max(2, r[0] - PAD);
            r[1] = Math.max(2, r[1] - PAD);
            r[2] = Math.min(W - 2, r[2] + PAD);
            r[3] = Math.min(H - 2, r[3] + PAD);
        }
        Dom.El card = $("gdCard");
        double cw = Math.min(card.getClassList().contains("wide") ? 460 : 380, W - 2 * E);
        if (r != null) {
            double sp = Math.max(W - r[2] - GAP - E, r[0] - GAP - E);
            if (sp >= 290 && sp < cw) cw = Math.floor(sp); // 窄一點，放得進光的旁邊
        }
        card.getStyle().setProperty("width", num(cw) + "px");
        card.getStyle().setProperty("max-height", num(H - 2 * E) + "px");
        double ch = Math.min(card.getOffsetHeight(), H - 2 * E);
        String sg = i + "|" + num(W) + "|" + num(H) + "|" + num(cw) + "|" + num(ch) + "|"
                + (r != null ? Math.round(r[0]) + "," + Math.round(r[1]) + "," + Math.round(r[2]) + "," + Math.round(r[3]) : "-");
        if (sg.equals(sig)) return;
        sig = sg;
        Dom.El hole = $("gdHole");
        Dom.El[] B = els("gdB0", "gdB1", "gdB2", "gdB3");
        hole.setClassName(r != null ? "" : "none");
        if (r != null) box(hole, r[0], r[1], r[2] - r[0], r[3] - r[1]);
        else box(hole, W / 2, H / 2, 0, 0);
        // 光讓點擊穿過去到它照亮的東西；只看不按的步驟（按鈕會開對話框）除外
        if (r == null || s.look) {
            box(B[0], 0, 0, W, H);
            for (int k = 1; k < 4; k++) box(B[k], 0, 0, 0, 0);
        } else {
            box(B[0], 0, 0, W, r[1]);
            box(B[1], 0, r[3], W, H - r[3]);
            box(B[2], 0, r[1], r[0], r[3] - r[1]);
            box(B[3], r[2], r[1], W - r[2], r[3] - r[1]);
        }
        double x, y;
        if (r == null) {
            x = (W - cw) / 2;
            y = (H - ch) / 2;
        } else {
            // 光的旁邊：右、左、下、上；第一個整張放得下的，否則蓋住最少的位置
            double mx = (r[0] + r[2]) / 2, my = (r[1] + r[3]) / 2;
            double[][] C = {{r[2] + GAP, clamp(my - ch / 2, E, H - E - ch)}, {r[0] - GAP - cw, clamp(my - ch / 2, E, H - E - ch)},
                    {clamp(mx - cw / 2, E, W - E - cw), r[3] + GAP}, {clamp(mx - cw / 2, E, W - E - cw), r[1] - GAP - ch}};
            double[] best = null;
            for (double[] c : C)
                if (c[0] >= E - 0.5 && c[1] >= E - 0.5 && c[0] + cw <= W - E + 0.5 && c[1] + ch <= H - E + 0.5) {
                    best = c;
                    break;
                }
            if (best == null) {
                double lo = Double.POSITIVE_INFINITY;
                for (double[] c : C) {
                    double a = clamp(c[0], E, W - E - cw), b = clamp(c[1], E, H - E - ch);
                    double ov = Math.max(0, Math.min(a + cw, r[2]) - Math.max(a, r[0])) * Math.max(0, Math.min(b + ch, r[3]) - Math.max(b, r[1]));
                    if (ov < lo - 1) {
                        lo = ov;
                        best = new double[]{a, b};
                    }
                }
            }
            x = best[0];
            y = best[1];
        }
        card.getStyle().setProperty("left", Math.round(x) + "px");
        card.getStyle().setProperty("top", Math.round(y) + "px");
    }

    private static void box(Dom.El el, double x, double y, double w, double h) {
        Dom.Style s = el.getStyle();
        s.setProperty("left", num(x) + "px");
        s.setProperty("top", num(y) + "px");
        s.setProperty("width", num(Math.max(0, w)) + "px");
        s.setProperty("height", num(Math.max(0, h)) + "px");
    }

    // ================= 推薦設定 =================
    private static void applyRec() {
        Settings.setU("tyre", REC_TYRE);
        Settings.setU("pitTyre", REC_TYRE);
        Settings.setA("gearbox", REC_GEARBOX);
        Settings.setA("line", REC_LINE);
        Settings.save();
        Options.mode = "race";
        if (Options.wxLevel() > 0) Menus.fitTyres(); // 濕路面用雨胎
        Menus.renderTyrePick();
        Garage.tyre();
        Options.laps = REC_LAPS;
        Options.diff = REC_DIFF;
        Options.form = REC_FORM;
        Storage.set("grid26.mode", Options.mode);
        Storage.set("grid26.laps", String.valueOf(Options.laps));
        Menus.segSyncAll();
        Menus.renderDiff();
        Menus.renderForm();
        Menus.renderMode();
        $("raceKm").setTextContent(Menus.raceKm(TrackDefs.ALL[Options.track]));
        applied = true;
        render();
        Game.toast("已套用新手推薦設定");
    }

    // ================= 每格（主迴圈）：第一次來，選賽道畫面穩定後打開；開著時跟著目標，畫面換掉就關 =================
    static void tick(double dt) {
        if (on) { // 畫面換了（在光裡按了上場、上一步）或從亮著的面板開了對話框：引導讓開
            if (!"tracks".equals(Game.state) || !$("veil").isHidden() || !$("settings").isHidden() || !$("lb").isHidden() || TouchEdit.on) {
                close(STEPS[i].last);
                return;
            }
            place();
            return;
        }
        if (tried || !"tracks".equals(Game.state) || Flow.nav || "done".equals(Storage.get(KEY)) || TouchEdit.on || Tutorial.active() || !$("tutAsk").isHidden()
                || !$("settings").isHidden() || !$("lb").isHidden() || !$("fsHelp").isHidden() || !$("veil").isHidden()) {
            calm = 0;
            return;
        }
        calm += dt;
        if (calm >= WAIT) start(true);
    }

    // ================= 按鈕與按鍵 =================
    static void install() {
        Dom.on($("guideBtn"), "click", e -> {
            if (on) return;
            if ("tracks".equals(Game.state) && !Flow.nav) {
                $("lb").setHidden(true);
                if (MobileFlow.mstep == 3) MobileFlow.mstep = 2;
                start(false);
            }
        }, false);
        Dom.on($("gdNext"), "click", e -> {
            if (STEPS[i].last) close(true);
            else go(i + 1);
        }, false);
        Dom.on($("gdPrev"), "click", e -> go(i - 1), false);
        Dom.on($("gdSkip"), "click", e -> close(false), false);
        Dom.on($("gdB"), "click", e -> {
            Dom.El b = Dom.closest(e.getTarget(), "[data-gd]");
            if (b == null) return;
            String d = Dom.data(b, "gd");
            int c = d.indexOf(':');
            String k = c < 0 ? d : d.substring(0, c), v = c < 0 ? "" : d.substring(c + 1);
            switch (k) {
                case "ty":
                    tyre = v;
                    render();
                    break;
                case "ctl":
                    ctl = v;
                    render();
                    break;
                case "trk": {
                    Dom.El el = Dom.child($("trks"), Integer.parseInt(v));
                    if (el != null) el.click();
                    render();
                    break;
                }
                case "apply":
                    applyRec();
                    break;
                case "tut":
                    close(true);
                    Tutorial.start();
                    break;
                case "go":
                    close(true);
                    Game.startRace();
                    break;
                default:
                    break;
            }
        }, false);
        Dom.onCapture(Dom.window(), "keydown", e -> {
            if (!on) return;
            if (Dom.closest(e.getTarget(), "input,textarea,select") != null && !"Escape".equals(e.getCode())) return;
            String code = e.getCode();
            if ("Escape".equals(code)) {
                e.preventDefault();
                close(false);
            } else if ("ArrowRight".equals(code)) {
                e.preventDefault();
                $("gdNext").click();
            } else if ("ArrowLeft".equals(code)) {
                e.preventDefault();
                if (i > 0) go(i - 1);
            }
        }, true);
    }
}
