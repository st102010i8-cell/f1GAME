package com.grid2026.ui;

import com.grid2026.bridge.Dom;
import com.grid2026.bridge.Js;
import com.grid2026.bridge.LookGl;
import com.grid2026.bridge.Storage;
import com.grid2026.race.Options;
import com.grid2026.render.Atmos;
import com.grid2026.render.Gfx;
import com.grid2026.render.Look;
import com.grid2026.save.Settings;
import com.grid2026.track.TrackDef;
import com.grid2026.track.TrackDefs;

/**
 * 效能實測（4.0.0-alpha.4，測試用）：網址加 ?bench 就自動開一場 12 台車的正賽，由自動駕駛沿賽車線跑 30 秒（同一個種子，每次路線相同），
 * 最後顯示平均 FPS、最低 FPS（任一秒）、最慢 1% 的格子與卡頓次數，方便在手機、平板上比較。
 *
 * <p>參數（都可省略）：gfx＝low／mid／high／cine、track＝賽道代號（預設紅牛賽道）、tod＝dawn／day／dusk／night、look＝old（原本的畫法）。
 * 固定解析度、不受 FPS 上限影響；期間不寫入任何設定、存檔與排行榜。這次開著分頁測過的結果會列在一起比較。
 */
public final class Bench {
    private Bench() {
    }

    private static final double WARM = 3, LEN = 30;
    private static final String KEY = "grid26.bench";
    private static boolean on, done, started, auto;
    private static final float[] fr = new float[30 * 260];
    private static int n;
    private static double t0 = -1, cpu;
    private static Dom.El box;

    public static boolean on() {
        return on;
    }

    /** 測完了：畫面停住（不再畫，省電）。 */
    public static boolean done() {
        return done;
    }

    /** 啟動時（設定與選項讀進來之後）：換成測試用的選項，只留在記憶體裡。 */
    public static void init() {
        if (Js.query("bench") == null) return;
        on = true;
        Storage.lock();
        String g = Js.query("gfx"), tr = Js.query("track"), td = Js.query("tod");
        Js.set(Settings.assist(), "gfx", "low".equals(g) || "high".equals(g) || "cine".equals(g) ? g : "mid");
        Js.set(Settings.assist(), "showcase", false);
        Js.set(Settings.assist(), "perf", false);
        int i = TrackDefs.indexOf(tr == null ? "at-1969" : tr);
        Options.track = Math.max(0, i);
        Options.tod = td == null ? "auto" : td;
        Options.mode = "race";
        Options.form = "skip";
        Options.laps = 3;
        Options.cars = 12;
        Options.camMode = 0;
        Options.seed = "5";
    }

    /** 選單準備好之後：自動進比賽。 */
    static void boot() {
        if (!on) return;
        Dom.appendHtml(Dom.body(), "<div id=\"bench\"><b id=\"benchT\">效能實測</b><span id=\"benchS\">載入賽道…</span></div>");
        box = Dom.byId("bench");
        Js.timeout(() -> Game.startRace(), 400);
    }

    static final String CSS = "#bench{position:fixed;z-index:97;left:50%;top:calc(6px + var(--sat));transform:translateX(-50%);display:flex;gap:10px;align-items:baseline;padding:6px 14px;border-radius:10px;"
            + "background:rgba(11,16,22,.86);border:1px solid var(--signal);color:var(--ink);font:600 13px/1.4 var(--f-body);white-space:nowrap}\n#bench b{color:var(--signal)}\n"
            + "#bench.end{inset:0;transform:none;top:0;left:0;border:0;border-radius:0;display:block;overflow:auto;white-space:normal;background:rgba(11,16,22,.97);padding:max(16px,var(--sat)) max(18px,var(--sar)) max(20px,var(--sab)) max(18px,var(--sal))}\n"
            + "#bench.end>div{max-width:820px;margin:0 auto}\n#bench h2{margin:0 0 6px;font:800 22px/1.3 var(--f-body);color:var(--signal)}\n#bench p{margin:4px 0;color:#aab5c1;font-weight:400}\n"
            + "#bench .bn{display:grid;grid-template-columns:repeat(auto-fit,minmax(120px,1fr));gap:8px;margin:12px 0}\n#bench .bn div{background:rgba(255,255,255,.06);border-radius:10px;padding:10px 12px;color:#aab5c1;font-weight:500}\n"
            + "#bench .bn i{display:block;font:800 26px/1.2 var(--f-mono);color:var(--ink);font-style:normal}\n#bench table{width:100%;border-collapse:collapse;margin:10px 0;font:500 12.5px/1.5 var(--f-body)}\n"
            + "#bench th,#bench td{text-align:right;padding:5px 6px;border-bottom:1px solid rgba(255,255,255,.12);white-space:nowrap}\n#bench th:first-child,#bench td:first-child{text-align:left}\n"
            + "#bench .bb{display:flex;flex-wrap:wrap;gap:8px;margin:12px 0}\n#bench .bb button{min-height:44px;padding:0 16px;border-radius:8px;border:1px solid rgba(255,255,255,.25);background:rgba(255,255,255,.08);color:var(--ink);font:600 14px var(--f-body)}\n"
            + "#bench .bb button.on{background:var(--signal);color:#12161c;border-color:var(--signal)}\n";

    private static void say(String s) {
        Dom.byId("benchS").setTextContent(s);
    }

    /** 每一格（畫面迴圈一開始）：gap = 跟上一格隔多久、js = 上一格主執行緒的時間（毫秒）。 */
    public static void frame(double now, double gap, double js) {
        if (!on || done || box == null) return;
        if (!Game.inRace() || Game.session == null || Loader.hold()) return;
        double rt = Game.session.race.raceT;
        if (!auto && rt >= 0) { // 燈滅才起步
            auto = true;
            com.grid2026.Main.autopilot();
        }
        if (rt < WARM) {
            say(rt < 0 ? "等待起跑…" : "即將開始…");
            return;
        }
        if (!started || gap > 3000) { // 切到別的分頁再回來：重新開始算
            started = true;
            t0 = now;
            n = 0;
            cpu = 0;
            return;
        }
        if (n < fr.length) fr[n++] = (float) gap;
        cpu += js;
        double el = (now - t0) / 1000;
        if (n % 12 == 0) say("測量中 " + Js.fixed(Math.max(0, LEN - el), 0) + " 秒 · 請不要碰螢幕");
        if (el >= LEN) finish(el);
    }

    private static void finish(double el) {
        done = true;
        double avg = n / el, min = 1e9, acc = 0;
        int a = 0;
        for (int b = 0; b < n; b++) { // 任一段連續一秒的最低 FPS
            acc += fr[b];
            while (acc > 1000 && a < b) {
                min = Math.min(min, (b - a) * 1000.0 / acc + 0.0);
                acc -= fr[a++];
            }
        }
        if (min > 1e8) min = avg;
        float[] s = java.util.Arrays.copyOf(fr, n);
        java.util.Arrays.sort(s);
        double med = s[n / 2], low = 0;
        int k = Math.max(1, n / 100), stut = 0;
        for (int i = 0; i < k; i++) low += s[n - 1 - i];
        low = 1000 / (low / k);
        for (int i = 0; i < n; i++) if (fr[i] > Math.max(40, med * 2.2)) stut++;
        String g = Settings.a("gfx"), q = Gfx.qualityName();
        TrackDef d = TrackDefs.ALL[Options.track];
        String look = Look.on ? "新畫面" : "原本的畫法", tod = Atmos.NAME[Atmos.of(d)];
        String res = Js.fixed(Dom.width() * Gfx.renderer.getPixelRatio(), 0) + "×" + Js.fixed(Dom.height() * Gfx.renderer.getPixelRatio(), 0);
        String row = q + "|" + look + "|" + tod + "|" + Js.fixed(avg, 1) + "|" + Js.fixed(min, 1) + "|" + Js.fixed(low, 1) + "|" + stut + "|" + Js.fixed(cpu / Math.max(1, n), 1);
        String old = Js.tabGet(KEY), all = (old == null || old.isEmpty() ? "" : old + "\n") + row;
        Js.tabSet(KEY, all);
        StringBuilder h = new StringBuilder("<div><h2>效能實測結果</h2><p>" + d.zh + "（" + tod + "）· " + q + " · " + look + " · 12 台車 · 30 秒 · v" + Page.VERSION + "</p><div class=\"bn\">");
        String[][] c = {{Js.fixed(avg, 1), "平均 FPS"}, {Js.fixed(min, 1), "最低 FPS（任一秒）"}, {Js.fixed(low, 1), "最慢 1% 的 FPS"}, {String.valueOf(stut), "卡頓次數"}};
        for (String[] r : c) h.append("<div><i>").append(r[0]).append("</i>").append(r[1]).append("</div>");
        h.append("</div><p>畫面 ").append(res).append("（").append(Js.fixed(Gfx.renderer.getPixelRatio(), 2)).append(" 倍）· 每格主執行緒 ").append(Js.fixed(cpu / Math.max(1, n), 1)).append(" 毫秒 · ").append(LookGl.gpu(Gfx.renderer))
                .append("</p><p>卡頓＝超過 40 毫秒、而且比平常的一格長 2.2 倍以上。iPhone 與 iPad 的畫面最多每秒 60 格，兩種都到 60 就代表都跑得動。</p>");
        h.append("<table><tr><th>這次開著分頁測過的</th><th>平均</th><th>最低</th><th>最慢 1%</th><th>卡頓</th><th>主執行緒</th></tr>");
        for (String line : com.grid2026.util.Str.split(all, '\n')) {
            String[] f = com.grid2026.util.Str.split(line, '|');
            if (f.length < 8) continue;
            h.append("<tr><td>").append(f[0]).append(" · ").append(f[1]).append(" · ").append(f[2]).append("</td><td>").append(f[3]).append("</td><td>").append(f[4]).append("</td><td>").append(f[5]).append("</td><td>").append(f[6])
                    .append("</td><td>").append(f[7]).append(" ms</td></tr>");
        }
        h.append("</table><p>換一個再測：</p><div class=\"bb\">");
        String[][] gs = {{"low", "低"}, {"mid", "中"}, {"high", "高"}, {"cine", "電影"}};
        boolean oldLook = "old".equals(Js.query("look"));
        for (String[] r : gs) h.append("<button type=\"button\" data-q=\"gfx=").append(r[0]).append(oldLook ? "&look=old" : "").append("\"").append(r[0].equals(g) ? " class=\"on\"" : "").append(">").append(r[1]).append("畫質</button>");
        h.append("</div><div class=\"bb\"><button type=\"button\" data-q=\"gfx=").append(g).append("\"").append(oldLook ? "" : " class=\"on\"").append(">新畫面</button><button type=\"button\" data-q=\"gfx=").append(g).append("&look=old\"")
                .append(oldLook ? " class=\"on\"" : "").append(">原本的畫法</button></div><div class=\"bb\"><button type=\"button\" id=\"benchC\">複製結果</button><button type=\"button\" id=\"benchX\">回到遊戲</button></div></div>");
        box.setClassName("end");
        box.setInnerHTML(h.toString());
        String keep = "&track=" + d.id + (Js.query("tod") != null ? "&tod=" + Options.tod : "");
        String text = "Grid 2026 v" + Page.VERSION + " · " + d.id + " · " + res + " · " + LookGl.gpu(Gfx.renderer) + "\n畫質|畫法|時段|平均|最低|最慢1%|卡頓|主執行緒ms\n" + all;
        Dom.on(box, "click", e -> {
            Dom.El t = Dom.closest(e.getTarget(), "button");
            if (t == null) return;
            String q2 = t.getAttribute("data-q");
            if (q2 != null) Js.search("?bench=1&" + q2 + keep);
            else if ("benchX".equals(t.getId())) Js.search("");
            else Js.copyText(text, () -> t.setTextContent("已複製"), () -> t.setTextContent("無法複製，請截圖"));
        }, false);
        Js.info("[bench] " + row);
    }
}
