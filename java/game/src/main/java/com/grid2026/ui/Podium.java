package com.grid2026.ui;

import com.grid2026.audio.Engine;
import com.grid2026.audio.PodiumMusic;
import com.grid2026.bridge.Dom;
import com.grid2026.bridge.Js;
import com.grid2026.car.Team;
import com.grid2026.race.Options;
import com.grid2026.race.RaceSession;
import com.grid2026.render.Night;
import com.grid2026.render.PodiumCue;
import com.grid2026.render.PodiumScene;
import com.grid2026.save.Settings;
import com.grid2026.util.JsMath;
import java.util.List;

/**
 * 正賽結束後的頒獎典禮流程（3.7）：黑幕淡入 → 黑幕後面一格一步建好場景（{@link PodiumScene}）→ 典禮 → 黑幕 → 結算表。
 * 名次用 {@link Standings}（和結算表同一份、進來時就固定）。右上角一直有「略過」，Enter、Esc 也可以。
 *
 * <p>典禮期間比賽的物理、賽道畫面、引擎聲、HUD、觸控按鈕、後照鏡都停著。場景建造失敗、超過 8 秒、或播放中出錯，都直接進結算，
 * 不影響成績。離開時場景全部釋放（{@link PodiumScene#dispose}），音樂 0.3 秒內淡出。
 */
public final class Podium {
    private Podium() {
    }

    /** 0 沒有、1 黑幕淡入（賽道畫面還在）、2 建場景、3 典禮、4 淡出（黑幕蓋上）、5 黑幕淡出（結算表已經在後面）。 */
    private static int ph;
    private static double pt, t, black, buildMs, outDur, from;
    private static Standings R;
    private static PodiumCue cue;
    private static PodiumScene scene;
    private static List<Runnable> steps;
    private static int stepI, capN;
    private static double blackT0, seek = Double.NaN;
    private static boolean calm;
    private static String capNow = "";

    /** 典禮進行中（含黑幕建場景）：Main 不跑物理、不畫賽道。 */
    public static boolean on() {
        return ph >= 2 && ph <= 4;
    }

    /** 換畫面中（任何一段）。 */
    static boolean busy() {
        return ph != 0;
    }

    static String html() {
        return "<div id=\"pod\" hidden><div id=\"podT\"><b>頒獎典禮</b><span id=\"podTr\"></span></div><div id=\"podCap\" hidden></div><div id=\"podRow\" hidden></div>"
                + "<div id=\"podMe\" hidden></div><div id=\"podV\"></div><button class=\"mini-btn\" type=\"button\" id=\"podSkip\">略過</button></div>";
    }

    static final String CSS = "#pod{position:fixed;inset:0;z-index:58;color:var(--ink);font-family:var(--f-body);-webkit-user-select:none;user-select:none;touch-action:none}\n#pod [hidden]{display:none!important}\n"
            + "#podV{position:absolute;inset:0;background:#05070a;pointer-events:none}\n"
            + "#podSkip{position:absolute;top:max(14px,calc(var(--sat) + 8px));right:max(16px,calc(var(--sar) + 10px));min-height:44px;min-width:76px;padding:0 20px;font-size:15px;border-radius:999px;"
            + "background:rgba(11,16,22,.72);border:1px solid rgba(232,237,243,.55);color:#fff;touch-action:manipulation}\n"
            + "#podT{position:absolute;top:max(16px,calc(var(--sat) + 10px));left:max(20px,calc(var(--sal) + 12px));display:flex;flex-direction:column;gap:2px;text-shadow:0 1px 3px rgba(0,0,0,.8);border-left:3px solid var(--signal);padding-left:10px}\n"
            + "#podT b{font:800 17px/1.2 var(--f-body);letter-spacing:.12em}\n#podT span{font:600 13px/1.3 var(--f-display);letter-spacing:.06em;color:#dbe2ea}\n"
            + "#podCap{position:absolute;left:max(24px,calc(var(--sal) + 16px));bottom:max(26px,calc(var(--sab) + 18px));display:flex;align-items:stretch;background:rgba(9,13,19,.86);border-radius:10px;overflow:hidden;"
            + "box-shadow:0 6px 24px rgba(0,0,0,.4);max-width:calc(100vw - 48px - var(--sal) - var(--sar));animation:podIn .35s ease-out}\n"
            + "#podCap .pos{display:flex;align-items:center;justify-content:center;min-width:74px;font:800 44px/1 var(--f-display);color:#12161c}\n"
            + "#podCap .tx{padding:10px 22px 11px 16px;border-left:6px solid var(--tc);min-width:0}\n#podCap .nm{font:800 27px/1.2 var(--f-body);white-space:nowrap;overflow:hidden;text-overflow:ellipsis}\n"
            + "#podCap .nm i{font:700 12px/1 var(--f-body);font-style:normal;background:var(--signal);color:#12161c;border-radius:4px;padding:3px 7px;margin-left:10px;vertical-align:5px}\n"
            + "#podCap .tm{display:flex;gap:14px;font:600 15px/1.35 var(--f-body);color:#c4cdd7;white-space:nowrap}\n#podCap .tm b{font:600 15px/1.35 var(--f-mono);color:#fff}\n"
            + "#podRow{position:absolute;left:50%;transform:translateX(-50%);bottom:max(20px,calc(var(--sab) + 14px));display:flex;gap:8px;max-width:calc(100vw - 32px - var(--sal) - var(--sar));animation:podUp .35s ease-out}\n"
            + "#podRow div{display:flex;align-items:center;gap:9px;background:rgba(9,13,19,.84);border-radius:8px;padding:7px 14px 7px 8px;border-bottom:3px solid var(--tc);min-width:0}\n"
            + "#podRow b{flex:none;width:28px;height:28px;border-radius:6px;display:flex;align-items:center;justify-content:center;font:800 19px/1 var(--f-display);color:#12161c}\n"
            + "#podRow span{font:700 15px/1.25 var(--f-body);white-space:nowrap;overflow:hidden;text-overflow:ellipsis;min-width:0}\n#podRow small{display:block;font:600 12px/1.25 var(--f-mono);color:#c4cdd7}\n"
            + ".pg0{background:linear-gradient(135deg,#f6dc8c,#cf9c30)}.pg1{background:linear-gradient(135deg,#e6ecf2,#98a3b0)}.pg2{background:linear-gradient(135deg,#e6ae80,#a9683a)}\n"
            + "#podMe{position:absolute;right:max(20px,calc(var(--sar) + 14px));bottom:max(26px,calc(var(--sab) + 18px));background:rgba(9,13,19,.86);border-radius:8px;border-left:4px solid var(--signal);padding:9px 16px;font:700 17px/1.3 var(--f-body);white-space:nowrap}\n"
            + "#podMe b{font:800 22px/1 var(--f-display);color:var(--signal);margin:0 4px}\n#podMe small{font:600 13px/1 var(--f-mono);color:#c4cdd7;margin-left:6px}\n"
            + "#pod.row #podMe{bottom:max(84px,calc(var(--sab) + 78px))}\n"
            + "@media (max-height:480px){#podCap .pos{min-width:58px;font-size:34px}#podCap .nm{font-size:21px}#podCap .tm,#podCap .tm b{font-size:13px}#podCap .tx{padding:7px 16px 8px 12px}#podCap,#podMe{bottom:max(14px,calc(var(--sab) + 6px))}"
            + "#podRow{bottom:max(10px,calc(var(--sab) + 4px))}#podRow div{padding:5px 12px 5px 7px}#podRow span{font-size:13px}#podRow small{font-size:11px}#podMe{font-size:15px;padding:7px 13px}#pod.row #podMe{bottom:max(64px,calc(var(--sab) + 58px))}}\n"
            + "@media (max-width:700px) and (orientation:portrait){#podRow{flex-direction:column;width:min(320px,calc(100vw - 40px))}#pod.row #podMe{bottom:max(190px,calc(var(--sab) + 184px))}#podMe{bottom:max(130px,calc(var(--sab) + 122px))}#podCap .nm{font-size:21px}}\n"
            + "@keyframes podIn{from{opacity:0;transform:translateX(-26px)}}\n@keyframes podUp{from{opacity:0}}\n@media (prefers-reduced-motion:reduce){#podCap,#podRow{animation:none}}\n";

    static void install() {
        Dom.on(Dom.byId("podSkip"), "click", e -> skip(), false);
        Dom.on(Dom.byId("resPod"), "click", e -> replay(), false);
        Dom.onCapture(Dom.window(), "keydown", e -> {
            if (ph == 0) return;
            String c = e.getCode();
            if (!"Enter".equals(c) && !"NumpadEnter".equals(c) && !"Escape".equals(c)) return;
            e.preventDefault();
            if (!e.isRepeat()) skip();
        }, true);
    }

    /** 這場比賽有頒獎典禮（正賽、不是教學、至少三台車）。 */
    static boolean allowed(RaceSession S, Standings r) {
        return !Options.tt() && !S.tut && r != null && r.rows.size() >= 3 && r.me >= 0;
    }

    /** 比賽結束：依設定播放典禮（關閉時直接進結算）。 */
    static void begin(RaceSession S, Standings r) {
        String m = Settings.a("podium");
        if (!allowed(S, r) || "off".equals(m)) {
            Game.results(r);
            return;
        }
        open(r, "short".equals(m) ? 2 : r.me < 3 ? 0 : 1);
    }

    /** 結算表的「重看頒獎」（設定是精簡或關閉時也放完整的）。 */
    private static void replay() {
        RaceSession S = Game.session;
        if (ph != 0 || Flow.nav || S == null || !"results".equals(Game.state) || !allowed(S, Game.standings)) return;
        open(Game.standings, Game.standings.me < 3 ? 0 : 1);
    }

    private static void open(Standings r, int kind) {
        R = r;
        calm = Js.reducedMotion();
        cue = PodiumCue.of(kind, r.me);
        Flow.nav = true;
        ph = 1;
        pt = 0;
        black = 0;
        capNow = "";
        seek = Double.NaN;
        Engine.silence();
        Js.fontLoad("800 84px \"Saira Condensed\""); // 背板用的字（黑幕淡入時先載好）
        Js.fontLoad("700 44px \"Saira Condensed\"");
        Dom.byId("podTr").setTextContent(r.track.name + " · " + r.track.zh);
        cap("", "");
        row(false);
        me(false);
        cover(0);
        Dom.byId("podT").setHidden(true);
        Dom.byId("pod").setHidden(false);
        Hud.radioClear();
    }

    /** 略過：還在黑幕就直接到結算；典禮中先蓋上黑幕（0.2 秒）。 */
    static void skip() {
        if (ph == 1 || ph == 2) finish();
        else if (ph == 3) leave(0.2);
    }

    private static void leave(double d) {
        ph = 4;
        pt = 0;
        outDur = d;
        PodiumMusic.stop();
    }

    /** 收掉典禮、把結算表放到黑幕後面，黑幕再淡出。 */
    private static void finish() {
        close();
        ph = 5;
        pt = 0;
        from = black;
        cap("", "");
        row(false);
        me(false);
        Dom.byId("podT").setHidden(true);
        Dom.byId("podSkip").setHidden(true);
        Game.results(R);
        com.grid2026.Main.resetClock();
        com.grid2026.Main.resetPhysics();
    }

    private static void close() {
        PodiumMusic.stop();
        steps = null;
        PodiumScene s = scene;
        scene = null;
        if (s == null) return;
        try {
            s.dispose();
        } catch (Throwable e) {
            Js.warn("[podium] " + e);
        }
    }

    private static void fail(String at, Throwable e) {
        Js.warn("[podium] " + at + "，直接進結算：" + (e == null ? "" : e + "\n" + Js.stack(e)));
        finish();
    }

    private static void cover(double o) {
        if (o == black && o != 0) return;
        black = o;
        Dom.byId("podV").getStyle().setProperty("opacity", Js.fixed(o, 3));
    }

    // ================= 每格 =================
    /** 每格（畫面時鐘，Main 在畫 3D 之前呼叫）：黑幕與建造。 */
    public static void tick(double dt) {
        if (ph == 0) return;
        pt += dt;
        if (ph == 1) {
            cover(Flow.ezIO3(pt / 0.35));
            if (pt < 0.35) return;
            cover(1);
            if (Game.session != null) Game.podiumOpen();
            ph = 2;
            pt = 0;
            stepI = 0;
            blackT0 = Js.now();
        } else if (ph == 2) build();
        else if (ph == 5) {
            cover(from * (1 - Flow.ezIO3(pt / 0.3)));
            if (pt < 0.3) return;
            ph = 0;
            Dom.byId("pod").setHidden(true);
            Dom.byId("podSkip").setHidden(false);
            Flow.nav = false;
        }
    }

    private static void build() {
        String at = "建立場景第 " + (stepI + 1) + " 步";
        try {
            if ("podium".equals(Js.query("fail")) && stepI == 3) Js.throwError("測試：頒獎場景出錯");
            if (steps == null) {
                Team[] tm = new Team[3];
                int[] nm = new int[3];
                for (int r = 0; r < 3; r++) {
                    tm[r] = R.rows.get(r).team;
                    nm[r] = R.rows.get(r).num;
                }
                scene = new PodiumScene(R.track, Night.isNight(R.track), tm, nm, cue, calm);
                steps = scene.steps();
            } else steps.get(stepI++).run();
        } catch (Throwable e) {
            fail(at, e);
            return;
        }
        if (stepI < steps.size()) {
            if (Js.now() - blackT0 > 8000) fail("場景超過 8 秒還沒好", null);
            return;
        }
        buildMs = Js.now() - blackT0;
        ph = 3;
        pt = 0;
        t = 0;
        Dom.byId("podT").setHidden(false);
        Perf.restart();
    }

    /** 典禮的一格：3D 畫面、字幕、音樂。只在 {@link #on} 時呼叫。 */
    public static void frame(double dt) {
        if (ph == 2 || scene == null) return;
        try {
            if (Double.isNaN(seek)) t += Math.min(0.1, dt);
            else {
                t = seek;
                dt = 0;
            }
            scene.tick(t, Math.min(0.1, dt));
            scene.draw();
            Perf.afterDraw();
            captions();
            if (ph == 3) PodiumMusic.tick(t, cue, scene.cheer(), calm);
        } catch (Throwable e) {
            fail("播放中出錯", e);
            return;
        }
        if (ph == 3) {
            cover(Double.isNaN(seek) ? 1 - Flow.ezIO3(pt / 0.45) : 0);
            if (t >= cue.end) leave(0.35);
        } else {
            cover(Math.max(black, Flow.ezIO3(pt / outDur)));
            if (pt >= outDur) finish();
        }
    }

    // ================= 字幕 =================
    private static void captions() {
        int k = -1;
        if (cue.kind < 2) for (int r = 0; r < 3; r++) if (t >= cue.cap0[r] && t < cue.cap1[r]) k = r;
        if (k >= 0) {
            Standings.Row c = R.rows.get(k);
            cap(String.valueOf(k), "<div class=\"pos pg" + k + "\">P" + (k + 1) + "</div><div class=\"tx\" style=\"--tc:" + c.team.base + "\"><div class=\"nm\">" + Screens.esc(c.name) + (c.me ? "<i>你</i>" : "")
                    + "</div><div class=\"tm\"><span>" + Screens.esc(c.team.name) + "</span><b>" + c.gap + "</b></div></div>");
        } else cap("", "");
        row(cue.kind == 2 ? t > 0.25 : t > cue.put + 0.6);
        me(R.me > 2);
    }

    private static void cap(String key, String html) {
        if (key.equals(capNow) && !key.isEmpty()) return;
        capNow = key;
        Dom.El e = Dom.byId("podCap");
        if (key.isEmpty()) {
            if (!e.isHidden()) e.setHidden(true);
            return;
        }
        e.setHidden(true); // 重新出現才會再跑一次滑入
        e.setInnerHTML(html);
        e.getOffsetWidth();
        e.setHidden(false);
    }

    /** 下方三張名牌（左到右：亞軍、冠軍、季軍，和台上的位置相同）。 */
    private static void row(boolean on) {
        Dom.El e = Dom.byId("podRow");
        if (e.isHidden() == !on) return;
        if (on) {
            StringBuilder b = new StringBuilder();
            for (int r : new int[] {1, 0, 2}) {
                Standings.Row c = R.rows.get(r);
                b.append("<div style=\"--tc:").append(c.team.base).append("\"><b class=\"pg").append(r).append("\">").append(r + 1).append("</b><span>").append(Screens.esc(c.name)).append("<small>").append(c.gap).append("</small></span></div>");
            }
            e.setInnerHTML(b.toString());
        }
        e.setHidden(!on);
        Dom.byId("pod").getClassList().toggle("row", on);
    }

    /** 玩家第四名以後：一直顯示自己的成績。 */
    private static void me(boolean on) {
        Dom.El e = Dom.byId("podMe");
        if (e.isHidden() == !on) return;
        if (on) e.setInnerHTML("你的成績：<b>P" + (R.me + 1) + "</b><small>" + R.rows.get(R.me).gap + "</small>");
        e.setHidden(!on);
    }

    // ================= 測試用 =================
    /** 測試用的網址參數 ?podium=N：正賽起跑 4 秒後直接結束，玩家排第 N 名（1 起算；0 = 沒有這個參數）。 */
    public static int testRank() {
        double v = Js.parseFloat(String.valueOf(Js.query("podium")));
        return Double.isNaN(v) ? 0 : (int) v;
    }

    /** ?podium=N&pen=S：結束時玩家另外被罰 S 秒（名次由正式的結算計算，罰完可能掉出前三名）。 */
    public static double testPen() {
        double v = Js.parseFloat(String.valueOf(Js.query("pen")));
        return Double.isNaN(v) ? 0 : v;
    }

    /** 測試用："pod" 狀態、"pod,seek,T" 停在時間 T、"pod,hold" 停在現在、"pod,go" 繼續、"pod,skip"、"pod,max,FROM,TO" 整段逐格檢查手與腳的誤差。 */
    public static String sim(String[] f) {
        if (f.length > 1 && "seek".equals(f[1])) seek = JsMath.parse(f[2]);
        else if (f.length > 1 && "hold".equals(f[1])) seek = t;
        else if (f.length > 1 && "go".equals(f[1])) seek = Double.NaN;
        else if (f.length > 1 && "skip".equals(f[1])) skip();
        StringBuilder b = new StringBuilder("{\"ph\":").append(ph).append(",\"t\":").append(num(t)).append(",\"build\":").append(num(buildMs)).append(",\"calm\":").append(calm);
        if (cue != null) {
            b.append(",\"kind\":").append(cue.kind).append(",\"end\":").append(num(cue.end)).append(",\"give\":").append(num(cue.give[0])).append(",\"raise\":").append(num(cue.raise[0]))
                    .append(",\"put\":").append(num(cue.put)).append(",\"pop\":").append(num(cue.pop)).append(",\"cap\":[");
            for (int r = 0; r < 3; r++) b.append(r > 0 ? "," : "").append(num(cue.cap0[r]));
            b.append(']');
        }
        if (f.length > 1 && "max".equals(f[1]) && scene != null) {
            double[] m = new double[6];
            double a = JsMath.parse(f[2]), e = JsMath.parse(f[3]);
            for (double q = a; q <= e; q += 1.0 / 60) {
                scene.tick(q, 1.0 / 60);
                double[] c = scene.check();
                for (int i = 0; i < 3; i++) if (c[i] > m[i]) {
                    m[i] = c[i];
                    m[i + 3] = q;
                }
            }
            b.append(",\"hand\":").append(num(m[0])).append(",\"foot\":").append(num(m[1])).append(",\"clip\":").append(num(m[2])).append(",\"at\":[").append(num(m[3])).append(',').append(num(m[4])).append(',').append(num(m[5])).append(']');
        }
        return b.append(",\"mem\":\"").append(com.grid2026.bridge.Three.memory(com.grid2026.render.Gfx.renderer)).append("\",\"nodes\":").append(PodiumMusic.live()).append('}').toString();
    }

    private static String num(double v) {
        return Double.isNaN(v) || Double.isInfinite(v) ? "null" : Js.fixed(v, 4);
    }
}
