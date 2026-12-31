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
 * 正賽結束後的頒獎典禮與結算背景（3.7；4.0.0-alpha.5 改成同一個場景）：黑幕淡入 → 黑幕後面一格一步建好場景（{@link PodiumScene}）
 * → 典禮 → 場景留著、結算表直接疊上去（不再黑一次）。名次用 {@link Standings}（和結算表同一份、進來時就固定）。
 * 右上角一直有「略過」，Enter、Esc、手把 A 也可以：人物直接變成結算的樣子（拿著獎盃站在台上）。典禮設定「關閉」時不播典禮，直接是這個畫面。
 *
 * <p>典禮與結算期間比賽的物理、賽道畫面、引擎聲、HUD、觸控按鈕、後照鏡都停著；結算背景最多 30 FPS。場景建造失敗、超過 8 秒、
 * 或播放中出錯，都退回原本的結算背景（賽道），不影響成績。離開結算（再跑一次、換賽道、回車庫）時場景全部釋放（{@link PodiumScene#dispose}）。
 */
public final class Podium {
    private Podium() {
    }

    /** 0 沒有、1 黑幕淡入（賽道畫面還在）、2 建場景、3 典禮、5 場景失敗，黑幕淡出（原本的結算背景）、6 結算背景、7 重看前的淡出。 */
    private static int ph;
    /** 建好之後直接進結算（典禮關閉、還在黑幕就按略過）；結算背景是不是直接切過去的。 */
    private static boolean direct, cut;
    /** 結算背景：過了幾秒、離上次畫多久、多久沒量版面。 */
    private static double restT, restAcc, restDt, areaT;
    private static double restSeek = Double.NaN;
    private static double pt, t, black, buildMs, from;
    private static Standings R;
    private static PodiumCue cue;
    private static PodiumScene scene;
    private static List<PodiumScene.Step> steps;
    private static int stepI, capN;
    private static double blackT0, seek = Double.NaN;
    private static boolean calm;
    private static String capNow = "", brokeAt;
    private static Throwable broke;

    /** 典禮進行中（含黑幕建場景）：Main 不跑物理、不畫賽道。 */
    public static boolean on() {
        return ph == 2 || ph == 3 || ph == 7;
    }

    /** 結算畫面正在用頒獎台當背景：Main 不跑物理、不畫賽道，每格呼叫 {@link #restFrame}。 */
    public static boolean rest() {
        return ph == 6;
    }

    /** 典禮或換畫面中（結算背景不算）。 */
    static boolean busy() {
        return ph != 0 && ph != 6;
    }

    static String html() {
        return "<div id=\"pod\" hidden><div id=\"podT\"><b>頒獎典禮</b><span id=\"podTr\"></span></div><div id=\"podCap\" hidden></div><div id=\"podRow\" hidden></div>"
                + "<div id=\"podMe\" hidden></div><div id=\"podV\"></div><button class=\"mini-btn\" type=\"button\" id=\"podSkip\">略過</button></div>";
    }

    static final String CSS = "#pod{position:fixed;inset:0;z-index:58;color:var(--ink);font-family:var(--f-body);-webkit-user-select:none;user-select:none;touch-action:none}\n#pod [hidden]{display:none!important}\n"
            + "#podV{position:absolute;inset:0;background:#05070a;pointer-events:none}\n"
            + "#podSkip{position:absolute;top:max(14px,calc(var(--sat) + 8px));right:max(16px,calc(var(--sar) + 10px));min-height:44px;min-width:76px;padding:0 20px;font-size:15px;border-radius:999px;"
            + "background:rgba(11,16,22,.72);border:1px solid rgba(232,237,243,.55);color:#fff;touch-action:manipulation}\n"
            + "#podT{position:absolute;top:max(16px,calc(var(--sat) + 10px));left:max(20px,calc(var(--sal) + 12px));display:flex;flex-direction:column;gap:2px;background:rgba(9,13,19,.84);border-radius:8px;border-left:4px solid var(--signal);padding:7px 14px 8px 10px}\n"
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
            // 結算表疊在頒獎台上（4.0.0-alpha.5）：寬畫面與手機橫放在左邊、直放在下面；表格自己捲動，按鈕固定在卡片最下面
            + "body.podRes #results{justify-content:flex-start;align-items:center;overflow:hidden;background:linear-gradient(90deg,rgba(6,9,13,.74),rgba(6,9,13,.34) 50%,rgba(6,9,13,0) 70%)}\n"
            + "body.podRes #results .res{width:clamp(420px,51vw,660px);margin:0;box-sizing:border-box;max-height:100%;display:flex;flex-direction:column;background:rgba(10,14,20,.8);-webkit-backdrop-filter:none;backdrop-filter:none;animation:resIn .45s ease-out}\n"
            + "body.podRes #results .res>*{flex:none}\nbody.podRes #results .tblwrap{flex:0 1 auto;min-height:72px;overflow:auto;-webkit-overflow-scrolling:touch;overscroll-behavior:contain}\n"
            + "body.podRes #results th{position:sticky;top:0;background:#0d131a;z-index:1}\nbody.podRes #results .resAct{position:static;margin-top:10px;padding:0;background:none}\n"
            + "body.podRes #results td,body.podRes #results th{white-space:nowrap;padding:6px 7px}\nbody.podRes #results .resAct{grid-template-columns:repeat(4,minmax(0,1fr))}\nbody.podRes #results .resAct .btn{white-space:nowrap;font-size:16px;letter-spacing:.04em;padding-left:6px;padding-right:6px}\n"
            + "@media (min-width:1500px) and (min-height:800px){body.podRes #results .res{width:min(42vw,860px);padding:22px 26px}body.podRes #results .res table{font-size:16px}body.podRes #results th{font-size:14px}body.podRes #results td,body.podRes #results th{padding:8px 10px}body.podRes #results .resSum b{font-size:24px}body.podRes #results .resSum span{font-size:13px}body.podRes #results .resAct .btn{font-size:18px}}\n"
            + "body.podRes.compact #results .res{width:58vw;padding:8px 12px 10px;background:rgba(10,14,20,.84)}\nbody.podRes.compact #results h2{font-size:20px;margin:0}\nbody.podRes.compact #results .resSum{margin:4px 0 2px;gap:6px}\nbody.podRes.compact #results .resSum div{padding:4px 8px}\n"
            + "body.podRes.compact #results td,body.podRes.compact #results th{padding:4px 5px;font-size:11px;letter-spacing:0;white-space:nowrap}\nbody.podRes.compact #results .resAct{margin-top:8px;gap:6px;grid-template-columns:repeat(4,minmax(0,1fr))}\nbody.podRes.compact #results .resAct .btn{font-size:14px;padding:6px 4px;min-height:44px}\n"
            + "@media (max-width:1100px){body.podRes #results .res table{font-size:12px}body.podRes #results td,body.podRes #results th{padding:6px 5px;letter-spacing:0}}\n"
            + "@media (orientation:portrait){body.podRes #results{align-items:flex-end;justify-content:center;background:linear-gradient(0deg,rgba(6,9,13,.8),rgba(6,9,13,.4) 55%,rgba(6,9,13,0) 72%)}body.podRes #results .res,body.podRes.compact #results .res{width:min(620px,100%);max-height:60%}"
            + "}\n@media (max-width:760px){#results td:nth-child(3),#results th:nth-child(3){display:none}#results .tmS{display:block!important}}\n#results .tmS{display:none;color:var(--dim);font-size:11px}\n"
            + "@keyframes resIn{from{opacity:0;transform:translateX(-24px)}}\n"
            + "@keyframes podIn{from{opacity:0;transform:translateX(-26px)}}\n@keyframes podUp{from{opacity:0}}\n@media (prefers-reduced-motion:reduce){#podCap,#podRow,body.podRes #results .res{animation:none}}\n";

    static void install() {
        Dom.on(Dom.byId("podSkip"), "click", e -> skip(), false);
        Dom.on(Dom.byId("resPod"), "click", e -> replay(), false);
        Dom.onCapture(Dom.window(), "keydown", e -> {
            if (!busy() || ph == 5) return;
            String c = e.getCode();
            if (!"Enter".equals(c) && !"NumpadEnter".equals(c) && !"Escape".equals(c)) return;
            e.preventDefault();
            if (!e.isRepeat()) skip();
        }, true);
    }

    /** 這場比賽有頒獎典禮（正賽、不是教學、至少三台車）。 */
    static boolean allowed(RaceSession S, Standings r) {
        return !Options.solo() && !S.tut && r != null && r.rows.size() >= 3 && r.me >= 0;
    }

    /** 比賽結束：依設定播放典禮（關閉時直接進結算）。 */
    static void begin(RaceSession S, Standings r) {
        String m = Settings.a("podium");
        if (!allowed(S, r)) {
            Game.results(r);
            return;
        }
        open(r, "short".equals(m) || "off".equals(m) ? 2 : r.me < 3 ? 0 : 1, "off".equals(m));
    }

    /** 結算表的「重看頒獎」（設定是精簡或關閉時也放完整的）。 */
    private static void replay() {
        RaceSession S = Game.session;
        if (busy() || Flow.nav || S == null || !"results".equals(Game.state) || !allowed(S, Game.standings)) return;
        int kind = Game.standings.me < 3 ? 0 : 1;
        if (ph != 6 || scene == null) { // 場景不在（之前失敗過）：重新建
            open(Game.standings, kind, false);
            return;
        }
        // 場景還在：很快地暗一下，從頭播，不用重新載入
        cue = PodiumCue.of(kind, R.me);
        Flow.nav = true;
        ph = 7;
        pt = 0;
        capNow = "";
        body(false);
        Game.podiumOpen();
        Dom.byId("podT").setHidden(true);
        Dom.byId("podSkip").setHidden(false);
        Dom.byId("pod").setHidden(false);
    }

    private static void body(boolean on) {
        Dom.body().getClassList().toggle("podRes", on);
    }

    private static void open(Standings r, int kind, boolean dir) {
        close();
        direct = dir;
        seek = restSeek = Double.NaN;
        R = r;
        calm = Js.reducedMotion();
        cue = PodiumCue.of(kind, r.me);
        Flow.nav = true;
        ph = 1;
        pt = 0;
        stepI = 0;
        broke = null;
        black = 0;
        capNow = "";
        Engine.silence();
        Js.fontLoad("800 84px \"Saira Condensed\""); // 背板用的字（黑幕淡入時先載好）
        Js.fontLoad("700 44px \"Saira Condensed\"");
        Dom.byId("podTr").setTextContent(r.track.name + " · " + r.track.zh);
        cap("", "");
        row(false);
        me(false);
        cover(0);
        Dom.byId("podT").setHidden(true);
        Dom.byId("podSkip").setHidden(dir);
        Dom.byId("pod").setHidden(false);
        Hud.radioClear();
    }

    /** 略過：典禮中直接切到結算的樣子；還在黑幕就等場景建好直接進結算。 */
    static void skip() {
        if (ph == 1 || ph == 2) {
            direct = true;
            Dom.byId("podSkip").setHidden(true);
        } else if (ph == 3 || ph == 7) toRest(true);
    }

    /** 進結算：場景留著，結算表疊上去。c = 人物直接是最後的樣子（不是從噴香檳接過去）。 */
    private static void toRest(boolean c) {
        PodiumMusic.stop();
        ph = 6;
        pt = 0;
        cut = c;
        restT = 0;
        restAcc = 1;
        restDt = 0;
        areaT = 9;
        from = black;
        t = cue.end;
        hideUi();
        Flow.nav = false;
        body(true);
        Game.results(R);
        com.grid2026.Main.resetClock();
        com.grid2026.Main.resetPhysics();
        Perf.restart();
    }

    private static void hideUi() {
        cap("", "");
        row(false);
        me(false);
        Dom.byId("podT").setHidden(true);
        Dom.byId("podSkip").setHidden(true);
        Dom.byId("pod").setHidden(black <= 0);
    }

    /** 離開結算（黑幕已經蓋滿）：釋放場景。 */
    static void leave() {
        if (ph == 0 && scene == null) return;
        close();
        body(false);
        ph = 0;
        black = 0;
        Dom.byId("pod").setHidden(true);
        Dom.byId("podSkip").setHidden(false);
        Flow.nav = false;
    }

    /** 場景不能用：收掉、改用原本的結算背景，黑幕再淡出。 */
    private static void finish() {
        close();
        body(false);
        ph = 5;
        pt = 0;
        from = black;
        cap("", "");
        row(false);
        me(false);
        Dom.byId("podT").setHidden(true);
        Dom.byId("podSkip").setHidden(true);
        Dom.byId("pod").setHidden(false);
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
        Js.warn("[podium] " + at + "，改用原本的結算背景：" + (e == null ? "" : e + "\n" + Js.stack(e)));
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
            if (pt < 0.35) {
                if (pt > 0.05) build(false);
                return;
            }
            cover(1);
            if (Game.session != null) Game.podiumOpen();
            ph = 2;
            pt = 0;
            blackT0 = Js.now();
        } else if (ph == 2) build(true);
        else if (ph == 7) {
            cover(Flow.ezIO3(pt / 0.22));
            if (pt < 0.22) return;
            cover(1);
            scene.recue(cue);
            startShow();
        } else if (ph == 6) {
            if (black <= 0) return;
            cover(pt >= 0.45 ? 0 : from * (1 - Flow.ezIO3(pt / 0.45)));
            if (black <= 0) Dom.byId("pod").setHidden(true);
        }
        else if (ph == 5) {
            cover(from * (1 - Flow.ezIO3(pt / 0.3)));
            if (pt < 0.3) return;
            ph = 0;
            Dom.byId("pod").setHidden(true);
            Dom.byId("podSkip").setHidden(false);
            Flow.nav = false;
        }
    }

    /** 建場景的一格。covered = 黑幕已經蓋滿；還沒蓋滿時一格只做一步，出錯也先記著，等蓋滿再退回原本的結算背景。 */
    private static void build(boolean covered) {
        if (broke != null) {
            if (covered) fail(brokeAt, broke);
            return;
        }
        if (!covered && stepI >= PodiumScene.COVERED) return;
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
            } else if (steps.get(stepI).run()) stepI++;
        } catch (Throwable e) {
            if (covered) fail(at, e);
            else {
                broke = e;
                brokeAt = at;
            }
            return;
        }
        if (!covered) return;
        if (stepI < steps.size()) {
            if (Js.now() - blackT0 > 8000) fail("場景超過 8 秒還沒好", null);
            return;
        }
        buildMs = Js.now() - blackT0;
        if (direct) toRest(true);
        else startShow();
    }

    private static void startShow() {
        ph = 3;
        pt = 0;
        t = 0;
        Dom.byId("podT").setHidden(false);
        Perf.restart();
    }

    /** 典禮的一格：3D 畫面、字幕、音樂。只在 {@link #on} 時呼叫。 */
    public static void frame(double dt) {
        if (ph == 2 || scene == null) return;
        if (ph == 7) { // 正在暗下去：最後的結算背景再畫幾格
            restDraw(Math.min(0.1, dt));
            return;
        }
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
            PodiumMusic.tick(t, cue, scene.cheer(), calm);
        } catch (Throwable e) {
            fail("播放中出錯", e);
            return;
        }
        cover(Double.isNaN(seek) ? 1 - Flow.ezIO3(pt / 0.45) : 0);
        if (t >= cue.end && Double.isNaN(seek)) toRest(false);
    }

    /** 結算背景的一格（每個畫面更新都呼叫，自己限制在 30 FPS）；只在 {@link #rest} 時呼叫。畫了才傳回 true。 */
    public static boolean restFrame(double dt) {
        if (scene == null) return false;
        restAcc += dt;
        restDt += dt;
        if (restAcc < 1 / 30.0 - 0.001) return false;
        restAcc = Math.max(0, Math.min(restAcc - 1 / 30.0, 0.02)); // 多出來的留到下一格，平均剛好 30
        double d = Math.min(0.1, restDt);
        restDt = 0;
        restDraw(d);
        return true;
    }

    private static void restDraw(double d) {
        try {
            if (Double.isNaN(restSeek)) restT += d;
            else {
                restT = restSeek;
                d = 0;
            }
            if ((areaT += d) > 0.4 || d == 0) {
                areaT = 0;
                area();
            }
            scene.rest(cue.end + restT, restT, cut, d);
            scene.draw();
            Perf.afterDraw();
        } catch (Throwable e) {
            fail("結算背景出錯", e);
        }
    }

    /** 量結算表的位置，頒獎台放在剩下比較大的那一塊（旁邊或上面）。 */
    private static void area() {
        Dom.El c = Dom.query("#results .res");
        if (c == null || Dom.byId("results").isHidden()) return;
        double[] q = new double[4];
        Dom.rect(c, q);
        double W = Dom.width(), H = Dom.height();
        if (q[2] <= q[0]) return;
        double right = W - q[2], left = q[0], top = q[1];
        if (Math.max(left, right) < W * 0.25) scene.area(0.5, top / 2 / H + 0.02, 1, Math.max(0.2, top / H));
        else if (right >= left) scene.area((q[2] + W) / 2 / W, 0.5, right / W, 1);
        else scene.area(left / 2 / W, 0.5, left / W, 1);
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
        else if (f.length > 1 && "rest".equals(f[1])) restSeek = f.length > 2 ? JsMath.parse(f[2]) : Double.NaN; // 結算背景停在第幾秒（沒有數字 = 繼續）
        StringBuilder b = new StringBuilder("{\"ph\":").append(ph).append(",\"t\":").append(num(t)).append(",\"build\":").append(num(buildMs)).append(",\"calm\":").append(calm).append(",\"rest\":").append(num(ph == 6 ? restT : -1)).append(",\"cut\":").append(cut).append(",\"scene\":").append(scene != null);
        if (cue != null) {
            b.append(",\"kind\":").append(cue.kind).append(",\"end\":").append(num(cue.end)).append(",\"give\":").append(num(cue.give[0])).append(",\"raise\":").append(num(cue.raise[0]))
                    .append(",\"put\":").append(num(cue.put)).append(",\"pop\":").append(num(cue.pop)).append(",\"cap\":[");
            for (int r = 0; r < 3; r++) b.append(r > 0 ? "," : "").append(num(cue.cap0[r]));
            b.append(']');
        }
        if (cue != null) {
            b.append(",\"put\":").append(num(cue.put)).append(",\"cap1\":").append(num(cue.cap1[0])).append(",\"walk\":[").append(num(cue.walk[0])).append(',').append(num(cue.walk[1])).append(',').append(num(cue.walk[2])).append(']');
        }
        if (f.length > 1 && "max".equals(f[1]) && scene != null) {
            double[] m = new double[6];
            double a = JsMath.parse(f[2]), e = JsMath.parse(f[3]);
            for (double q = a; q <= e; q += 1.0 / 60) {
                if (ph == 6) scene.rest(cue.end + q, q, cut, 1.0 / 60);
                else scene.tick(q, 1.0 / 60);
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
