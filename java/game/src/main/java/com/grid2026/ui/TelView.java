package com.grid2026.ui;

import com.grid2026.bridge.Canvas2D;
import com.grid2026.bridge.Dom;
import com.grid2026.bridge.Js;
import com.grid2026.race.Ghost;
import com.grid2026.race.RaceSession;
import com.grid2026.save.Settings;
import com.grid2026.track.Corners;
import com.grid2026.util.Fmt;

/**
 * 遙測比較（4.0.0-alpha.11）：計時賽暫停時打開，把剛跑完的一圈和這條賽道的最快圈疊在一起——速度、油門、煞車、時間差四列，
 * 橫軸是沿賽道的距離，同一個彎上下對齊。拖動（或左右鍵、手把右搖桿）看任一點的數值，可以只看一個分段。
 *
 * <p>只讀 {@link RaceSession} 收好的兩圈（{@link Ghost}），不影響比賽與存檔。
 */
public final class TelView {
    private TelView() {
    }

    static final String CSS = "#tel{z-index:90}\n#tel .telBox{width:min(1100px,100%);height:min(620px,100%);box-sizing:border-box;margin:auto;display:flex;flex-direction:column;gap:6px;padding:12px 14px}\n"
            + "#tel .telTop{display:flex;flex-wrap:wrap;align-items:center;gap:4px 14px}\n#tel h2{margin:0;font-size:20px;line-height:1.2;white-space:nowrap}\n"
            + "#tel .telKey{display:flex;flex-wrap:wrap;gap:2px 14px;flex:1 1 auto;font:600 12.5px/1.4 var(--f-body);color:var(--ink)}\n#tel .telKey span{white-space:nowrap}\n"
            + "#tel .telKey i{display:inline-block;width:18px;height:3px;border-radius:2px;margin-right:6px;vertical-align:middle}\n#tel .telKey em{font-style:normal;color:#ff8f80;margin-left:6px}\n"
            + "#tel .seg{flex:none;flex-wrap:nowrap}\n#tel .seg button{min-width:44px;flex:none}\n"
            + "#telPlot{flex:1;min-height:150px;position:relative;touch-action:none;cursor:crosshair}\n#telCv{position:absolute;left:0;top:0;width:100%;height:100%;display:block;border-radius:8px}\n"
            + "#telRead{display:flex;flex-wrap:wrap;gap:0 16px;font:600 12.5px/1.6 var(--f-body);color:#aab5c1;font-variant-numeric:tabular-nums}\n#telRead span{white-space:nowrap}\n#telRead b{color:var(--ink)}\n"
            + "#telNote{margin:0;font:500 12px/1.5 var(--f-body);color:#aab5c1}\n#telNote[hidden]{display:none}\n"
            + "body.compact #tel .telBox{padding:6px 10px;gap:4px}\nbody.compact #tel h2{font-size:16px}\nbody.compact #telRead,body.compact #tel .telKey{font-size:11.5px}\n"
            + "@media (max-width:640px){#tel .telTop{justify-content:space-between}#tel .telKey{order:3;flex:1 0 100%}}\n" // 直拿手機：圖例自己一行，不會被按鈕蓋住
            + "#telOpen:disabled{opacity:.5;cursor:default}\n";

    private static final String ME = "#c98500", REF = "#3987e5", INK = "#e8edf3", DIM = "#97a3b0", GRID = "#1f2933", CORNER = "#2a3642";
    private static final String FONT = "\"PingFang TC\",\"Microsoft JhengHei\",\"Noto Sans TC\",system-ui,sans-serif";
    /** 左邊留給列名與刻度的寬度、右邊留白、上面留給彎號。 */
    private static final double LEFT = 62, RIGHT = 10, TOP = 20;

    private static Ghost me, ref;
    private static double tl;
    /** 看哪一段（0 全圈、1–3 分段）與游標在這一圈的位置（公尺）。 */
    private static int part;
    private static double cur;
    /** 每一筆的時間差（秒，正的 = 這一圈比較慢）；沒有對手是 null。 */
    private static double[] gap;
    private static boolean drag;

    /** 啟動時一次：視窗與暫停選單的按鈕。 */
    static void build() {
        Dom.appendHtml(Dom.body(), "<div class=\"ov dim\" id=\"tel\" role=\"dialog\" aria-labelledby=\"telTitle\" hidden><div class=\"card telBox\"><div class=\"telTop\"><h2 id=\"telTitle\">遙測比較</h2><div class=\"telKey\" id=\"telKey\"></div>"
                + "<div class=\"seg\" id=\"telPart\"><button type=\"button\" data-v=\"0\">全圈</button><button type=\"button\" data-v=\"1\">S1</button><button type=\"button\" data-v=\"2\">S2</button><button type=\"button\" data-v=\"3\">S3</button></div>"
                + "<button class=\"mini-btn\" id=\"telClose\" type=\"button\">關閉</button></div><div id=\"telPlot\"><canvas id=\"telCv\" aria-label=\"速度、油門、煞車與時間差的曲線\"></canvas></div>"
                + "<div id=\"telRead\"></div><p id=\"telNote\" hidden></p></div></div>");
        Dom.appendHtml(Dom.byId("ttGrp"), "<button class=\"btn ghost\" id=\"telOpen\" type=\"button\" hidden>遙測比較</button>");
    }

    static void install() {
        Dom.on(Dom.byId("telOpen"), "click", e -> open(), false);
        Dom.on(Dom.byId("telClose"), "click", e -> close(), false);
        Dom.on(Dom.byId("telPart"), "click", e -> {
            Dom.El b = Dom.closest(e.getTarget(), "button");
            if (b != null) setPart((int) Js.parseFloat(b.getAttribute("data-v")));
        }, false);
        Dom.El p = Dom.byId("telPlot");
        Dom.on(p, "pointerdown", e -> {
            drag = true;
            Dom.capturePointer(p, e.getPointerId());
            point(e);
        }, false);
        Dom.on(p, "pointermove", e -> {
            if (drag || "mouse".equals(e.getPointerType())) point(e);
        }, false);
        Dom.on(p, "pointerup pointercancel", e -> drag = false, false);
        Dom.on(Dom.window(), "resize", e -> {
            if (isOpen()) draw();
        }, false);
        Dom.resizeObs("#telPlot", () -> {
            if (isOpen()) draw();
        });
    }

    /** 暫停選單的按鈕：計時賽才有，還沒跑完一圈時不能按。 */
    static void button(boolean on) {
        Dom.El b = Dom.byId("telOpen");
        boolean ok = Game.session != null && Game.session.telLap != null;
        b.setHidden(!on);
        Dom.setDisabled(b, !ok);
        b.setTextContent(ok ? "遙測比較（上一圈）" : "遙測比較（先跑完一圈）");
    }

    public static boolean isOpen() {
        return !Dom.byId("tel").isHidden();
    }

    static void open() {
        RaceSession S = Game.session;
        if (S == null || S.telLap == null) return;
        me = S.telLap;
        ref = S.telRef;
        tl = S.T.tl;
        me.prepare(S.T);
        if (ref != null) ref.prepare(S.T);
        gap = null;
        if (ref != null) {
            gap = new double[me.n];
            for (int i = 0; i < me.n; i++) gap[i] = me.timeOfSample(i) - ref.timeAt(me.progAt(i));
        }
        cur = worst();
        StringBuilder b = new StringBuilder("<span><i style=\"background:" + ME + "\"></i>這一圈 " + Fmt.lap(me.lap));
        if (!S.telValid) b.append("<em>超出界線，不計</em>");
        b.append("</span>");
        if (ref != null) {
            b.append("<span><i style=\"background:" + REF + "\"></i>").append(ref.friend ? "朋友 " : ref != S.ghost && S.ghost != null ? "之前的最快圈 " : "最快圈 ").append(Fmt.lap(ref.lap));
            if (ref.friend || !ref.name.equals(Settings.playerName())) b.append(" · ").append(Screens.esc(ref.name));
            b.append("</span>");
        }
        Dom.byId("telKey").setInnerHTML(b.toString());
        String note = ref == null ? "這條賽道之前沒有最快圈可以比，先只顯示這一圈。" : ref.tel != null ? "" : ref.friend ? "朋友的代碼裡沒有油門和煞車資料，只能比速度和時間差。"
                : "最快圈是舊版存的，沒有油門和煞車資料，只能比速度和時間差；" + (S.ghost != null && S.ghost.tel != null ? "下一圈起就都能比。" : "跑出更快的一圈後就都能比。");
        Dom.byId("telNote").setTextContent(note);
        Dom.byId("telNote").setHidden(note.isEmpty());
        Dom.byId("tel").setHidden(false);
        setPart(0);
    }

    public static void close() {
        Dom.byId("tel").setHidden(true);
        drag = false;
        me = ref = null;
        gap = null;
    }

    /** 鍵盤：開著的時候收下所有按鍵（除了全螢幕），不會傳到後面的比賽。 */
    public static boolean key(Dom.Ev e) {
        if (!isOpen()) return false;
        String c = e.getCode();
        if ("Escape".equals(c)) {
            e.preventDefault();
            if (!e.isRepeat()) close();
        } else if ("ArrowLeft".equals(c) || "ArrowRight".equals(c)) {
            e.preventDefault();
            nudge("ArrowLeft".equals(c) ? -0.004 : 0.004);
        } else return !"fullscreen".equals(Settings.KEYMAP.get(c));
        return true;
    }

    /** 游標移動（目前看的範圍的幾分之幾）。 */
    static void nudge(double f) {
        if (me == null) return;
        cur = clampCur(cur + f * (to() - from()));
        draw();
    }

    private static double from() {
        return part == 0 ? 0 : (part - 1) * tl / 3;
    }

    private static double to() {
        return part == 0 ? tl : part * tl / 3;
    }

    private static double clampCur(double s) {
        return Math.max(from(), Math.min(to(), s));
    }

    private static void setPart(int p) {
        part = p;
        cur = clampCur(cur);
        Dom.El g = Dom.byId("telPart");
        for (int i = 0; i < g.getChildElementCount(); i++) Dom.child(g, i).setAttribute("aria-pressed", String.valueOf(i == p));
        draw();
    }

    private static void point(Dom.Ev e) {
        if (me == null) return;
        double[] r = new double[4];
        Dom.rect(Dom.byId("telPlot"), r);
        cur = clampCur(from() + (e.getClientX() - r[0] - LEFT) / Math.max(1, r[2] - r[0] - LEFT - RIGHT) * (to() - from()));
        draw();
    }

    /** 打開時游標先放在 200 公尺內輸最多時間的地方；沒有對手時在起點。 */
    private static double worst() {
        if (gap == null) return 0;
        double best = 0, at = 0;
        int j = 0;
        for (int i = 0; i < me.n; i++) {
            while (me.progAt(i) - me.progAt(j) > 200) j++;
            if (gap[i] - gap[j] > best) {
                best = gap[i] - gap[j];
                at = (me.progAt(i) + me.progAt(j)) / 2;
            }
        }
        return at;
    }

    // ================= 畫圖 =================
    private static Canvas2D.Ctx c;
    private static double w;

    private static double x(double s) {
        return LEFT + (s - from()) / (to() - from()) * (w - LEFT - RIGHT);
    }

    /** 一圈在第 i 筆的值：0 速度、1 油門、2 煞車；沒有是 NaN。 */
    private static double val(Ghost g, int ch, int i) {
        return ch == 0 ? g.speed(i) : g.tel == null ? Double.NaN : g.tel[ch == 1 ? Ghost.THR : Ghost.BRK][i];
    }

    private static double valAt(Ghost g, int ch) {
        double k = g.sampleAt(cur);
        int i = Math.min(g.n - 2, (int) k);
        double a = val(g, ch, i), b = val(g, ch, i + 1);
        return a + (b - a) * (k - i);
    }

    private static double gapAt() {
        double k = me.sampleAt(cur);
        int i = Math.min(me.n - 2, (int) k);
        return gap[i] + (gap[i + 1] - gap[i]) * (k - i);
    }

    private static void text(String t, double x, double y, String col, int px, String align) {
        c.setFillStyle(col);
        c.setFont("600 " + px + "px " + FONT);
        c.setTextAlign(align);
        c.fillText(t, x, y);
    }

    /** 一列的底：列名、單位、刻度線；lo、hi 是上下界。 */
    private static void row(String name, String unit, double y, double h, double lo, double hi, double[] ticks, int dec) {
        text(name, 6, y + h / 2 - 1, INK, 12, "left");
        text(unit, 6, y + h / 2 + 11, DIM, 10, "left");
        c.setLineWidth(1);
        for (double q : ticks) {
            double yy = Math.round(y + h - (q - lo) / (hi - lo) * h) + 0.5;
            c.setStrokeStyle(GRID);
            c.beginPath();
            c.moveTo(LEFT, yy);
            c.lineTo(w - RIGHT, yy);
            c.stroke();
            text(("秒".equals(unit) && q > 1e-9 ? "+" : "秒".equals(unit) && q < -1e-9 ? "−" : "") + Js.fixed(Math.abs(q), Math.abs(q) < 1e-9 ? 0 : dec), LEFT - 5, yy + 3.5, DIM, 10, "right");
        }
    }

    /** 一條線；ch = 3 是時間差。 */
    private static void line(Ghost g, int ch, double y, double h, double lo, double hi, String col) {
        c.setStrokeStyle(col);
        c.setLineWidth(2);
        c.setLineJoin("round");
        c.beginPath();
        boolean pen = false;
        double a = from(), b = to();
        for (int i = 0; i < g.n; i++) {
            // 前後各多畫一筆，線才會接到範圍的邊（外面的部分已經裁掉）
            if (g.progAt(Math.min(g.n - 1, i + 1)) < a || g.progAt(Math.max(0, i - 1)) > b) continue;
            double v = ch == 3 ? gap[i] : val(g, ch, i);
            if (Double.isNaN(v)) {
                pen = false;
                continue;
            }
            double px = x(g.progAt(i)), py = y + h - (Math.max(lo, Math.min(hi, v)) - lo) / (hi - lo) * h;
            if (pen) c.lineTo(px, py);
            else c.moveTo(px, py);
            pen = true;
        }
        c.stroke();
    }

    private static void draw() {
        if (me == null) return;
        Dom.El cv = Dom.byId("telCv");
        double[] r = new double[4];
        Dom.rect(Dom.byId("telPlot"), r);
        w = r[2] - r[0];
        double h = r[3] - r[1], k = Math.max(1, Math.min(2.5, Dom.dpr()));
        if (w < 80 || h < 80) return;
        int cw = (int) Math.round(w * k), chh = (int) Math.round(h * k);
        if (cv.getWidth() != cw) cv.setWidth(cw);
        if (cv.getHeight() != chh) cv.setHeight(chh);
        c = Canvas2D.ctx(cv);
        c.save();
        c.scale(k, k);
        c.setFillStyle("#10161d");
        c.fillRect(0, 0, w, h);

        // 四列的高度：速度最高，其餘依比例；沒有對手時不畫時間差
        double sp = 12, free = h - TOP - 8 - sp * (gap == null ? 2 : 3), u = free / (gap == null ? 4.4 : 5.6);
        double y0 = TOP, h0 = u * 2.4, y1 = y0 + h0 + sp, h1 = u, y2 = y1 + h1 + sp, y3 = y2 + h1 + sp, h3 = u * 1.2;

        int[] cn = Corners.of(Game.session.T.def.id);
        double lastX = -99;
        for (int i = 0; i < cn.length; i++) {
            if (cn[i] < from() || cn[i] > to()) continue;
            double xx = x(cn[i]);
            c.setStrokeStyle(CORNER);
            c.setLineWidth(1);
            c.beginPath();
            c.moveTo(xx, TOP - 4);
            c.lineTo(xx, h - 6);
            c.stroke();
            if (xx - lastX < 24) continue; // 太近的彎只留前一個的編號
            text("T" + (i + 1), xx, 12, DIM, 10, "center");
            lastX = xx;
        }

        double lo = 1e9, hi = 0;
        for (Ghost g : new Ghost[] {me, ref}) if (g != null) for (int i = 0; i < g.n; i++) {
            double v = g.speed(i);
            if (Double.isNaN(v)) continue;
            lo = Math.min(lo, v);
            hi = Math.max(hi, v);
        }
        lo = Math.max(0, Math.floor(lo / 50) * 50);
        hi = Math.max(lo + 50, Math.ceil(hi / 50) * 50);
        double st = h0 < 60 || hi - lo > 300 ? 100 : 50;
        int nt = 0;
        double t0 = Math.ceil(lo / st) * st;
        for (double q = t0; q <= hi; q += st) nt++;
        double[] tk = new double[nt];
        for (int i = 0; i < nt; i++) tk[i] = t0 + i * st;
        row("速度", "km/h", y0, h0, lo, hi, tk, 0);
        row("油門", "%", y1, h1, 0, 100, new double[] {0, 100}, 0);
        row("煞車", "%", y2, h1, 0, 100, new double[] {0, 100}, 0);
        double g0 = 0, g1 = 0;
        if (gap != null) { // 時間差的刻度：依現在看的這一段，一定包含 0
            for (int i = 0; i < me.n; i++) if (me.progAt(i) >= from() && me.progAt(i) <= to()) {
                g0 = Math.min(g0, gap[i]);
                g1 = Math.max(g1, gap[i]);
            }
            double gs = 0.1;
            for (double q : new double[] {0.1, 0.2, 0.5, 1, 2, 5, 10, 20, 60, 120}) {
                gs = q;
                if (g1 - g0 <= q * 2) break;
            }
            int a = (int) Math.floor(g0 / gs + 1e-9), b = Math.max(a + 1, (int) Math.ceil(g1 / gs - 1e-9));
            double[] gt = new double[b - a + 1];
            for (int i = 0; i < gt.length; i++) gt[i] = (a + i) * gs;
            g0 = a * gs;
            g1 = b * gs;
            row("時間差", "秒", y3, h3, g0, g1, gt, gs < 1 ? 1 : 0);
        }

        c.save();
        c.beginPath();
        c.rect(LEFT, 0, w - LEFT - RIGHT, h);
        c.clip();
        if (ref != null) {
            line(ref, 0, y0, h0, lo, hi, REF);
            line(ref, 1, y1, h1, 0, 100, REF);
            line(ref, 2, y2, h1, 0, 100, REF);
        }
        line(me, 0, y0, h0, lo, hi, ME);
        line(me, 1, y1, h1, 0, 100, ME);
        line(me, 2, y2, h1, 0, 100, ME);
        if (gap != null) {
            line(me, 3, y3, h3, g0, g1, INK);
            text("往上＝變慢，往下＝追回來", LEFT + 4, y3 + 11, DIM, 10, "left");
        }
        c.restore();

        double cx = x(cur);
        c.setStrokeStyle("#ffffff");
        c.setLineWidth(1);
        Canvas2D.lineDash(c, 3, 3);
        c.beginPath();
        c.moveTo(cx, TOP - 4);
        c.lineTo(cx, h - 4);
        c.stroke();
        Canvas2D.lineDash(c, 0, 0);
        c.restore();
        read(cn);
    }

    private static String pair(String name, int ch, String unit) {
        String b = "<span>" + name + " <b>" + Js.fixed(valAt(me, ch), 0) + "</b>";
        if (ref != null) {
            double v = valAt(ref, ch);
            b += "／" + (Double.isNaN(v) ? "—" : Js.fixed(v, 0));
        }
        return b + unit + "</span>";
    }

    /** 下面那一行：游標在哪裡、兩圈在同一個地方的數值（這一圈／最快圈）。 */
    private static void read(int[] cn) {
        int k = Corners.at(Game.session.T.def, tl, cur);
        String where = "直道";
        if (k > 0) {
            double d = cur - cn[k - 1];
            if (d > tl / 2) d -= tl;
            if (d < -tl / 2) d += tl;
            long m = Math.round(Math.abs(d));
            where = "第 " + k + " 彎" + (m < 5 ? "" : (d < 0 ? "前 " : "後 ") + m + " m");
        }
        StringBuilder b = new StringBuilder("<span><b>" + where + "</b></span>");
        b.append(pair("速度", 0, " km/h")).append(pair("油門", 1, "%")).append(pair("煞車", 2, "%"));
        if (gap != null) {
            double g = gapAt();
            b.append("<span>時間差 <b>").append(Math.abs(g) < 0.005 ? "0.00" : (g > 0 ? "+" : "−") + Js.fixed(Math.abs(g), 2)).append(" 秒</b></span>");
        }
        Dom.byId("telRead").setInnerHTML(b.toString());
    }
}
