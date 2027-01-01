package com.grid2026.ui;

import com.grid2026.Main;
import com.grid2026.audio.Engine;
import com.grid2026.bridge.Dom;
import com.grid2026.bridge.Js;
import com.grid2026.car.CarState;
import com.grid2026.car.Phy;
import com.grid2026.input.Pad;
import com.grid2026.race.RaceSession;
import com.grid2026.race.ReplayTape;
import com.grid2026.render.CameraRig;
import com.grid2026.render.Crowd;
import com.grid2026.render.Effects;
import com.grid2026.render.Gfx;
import com.grid2026.render.TvCam;
import com.grid2026.util.Fmt;
import com.grid2026.util.JsMath;
import java.util.ArrayList;
import java.util.List;

/**
 * 賽後重播（4.0.0-alpha.17）：結算表的「看重播」。整場比賽（{@link ReplayTape}）可以拖曳、暫停、慢動作，直接跳到精彩時刻，
 * 換看任何一台車，鏡頭有電視（{@link TvCam}）、空拍、追尾、車頂四種。
 *
 * <p>重播時每台車改用另外一份狀態，核心裡的成績不動；離開後回到結算表。
 */
public final class Replay {
    private Replay() {
    }

    private static final String[] CAM = {"電視", "空拍", "追尾", "車頂"};
    private static final double[] SPEED = {1, .5, .25, 2};

    private static boolean on, play, busy;
    private static int cam, spd, who, shown = -1;
    private static double t, len, idle, uiT, adv;
    private static ReplayTape tape;
    private static RaceSession S;
    private static CarState[] st = new CarState[0];
    private static double[] fx;
    private static List<ReplayTape.Mark> marks = new ArrayList<>();

    /** 重播中：Main 不跑物理，每格呼叫 {@link #frame}。 */
    public static boolean on() {
        return on;
    }

    static String html() {
        return "<div id=\"rep\" hidden><div id=\"repT\"><b>重播</b><span id=\"repW\"></span><small id=\"repS\"></small></div><div id=\"repM\" hidden></div>"
                + "<div id=\"repB\"><div id=\"repL\"><div id=\"repK\" aria-hidden=\"true\"></div><input type=\"range\" id=\"repR\" min=\"0\" max=\"1000\" step=\"1\" value=\"0\" aria-label=\"重播時間\"></div><div id=\"repC\">"
                + b("repPrev", "上一段", "上一個精彩時刻") + b("repPlay", "暫停", "播放或暫停") + b("repNext", "下一段", "下一個精彩時刻") + b("repSpd", "1×", "播放速度") + b("repCar0", "◀ 車", "看前一名") + b("repCar1", "車 ▶", "看後一名")
                + b("repCam", "鏡頭：電視", "換鏡頭") + b("repShot", "拍照", "停下來拍照") + b("repX", "回結算", "離開重播") + "</div></div>" + Photo.html() + "</div>";
    }

    private static String b(String id, String text, String label) {
        return "<button class=\"mini-btn\" type=\"button\" id=\"" + id + "\" aria-label=\"" + label + "\">" + text + "</button>";
    }

    static final String CSS = "#rep{position:fixed;inset:0;z-index:57;color:var(--ink);font-family:var(--f-body);-webkit-user-select:none;user-select:none;touch-action:none}\n#rep [hidden]{display:none!important}\n"
            + "#repT{position:absolute;top:max(14px,calc(var(--sat) + 8px));left:max(18px,calc(var(--sal) + 10px));display:flex;flex-direction:column;gap:2px;padding:8px 16px 9px 12px;border-left:4px solid var(--tc,var(--signal));background:rgba(9,13,19,.78);border-radius:0 8px 8px 0}\n"
            + "#repT b{font:800 12px/1.2 var(--f-body);letter-spacing:.14em;color:var(--signal)}\n#repT span{font:800 21px/1.2 var(--f-body);color:#fff;white-space:nowrap}\n#repT small{font:600 13px/1.3 var(--f-mono);color:#c4cdd7}\n"
            + "#repM{position:absolute;top:max(18px,calc(var(--sat) + 12px));left:50%;transform:translateX(-50%);max-width:46vw;padding:9px 18px;border-radius:999px;background:rgba(9,13,19,.82);font:700 16px/1.3 var(--f-body);text-align:center}\n"
            + "#repB{position:absolute;left:0;right:0;bottom:0;padding:26px max(18px,calc(var(--sar) + 12px)) max(12px,calc(var(--sab) + 8px)) max(18px,calc(var(--sal) + 12px));background:linear-gradient(0deg,rgba(6,9,13,.86),rgba(6,9,13,0));transition:opacity .3s}\n"
            + "#rep.idle #repB{opacity:0}\n#repL{position:relative;height:34px}\n#repR{position:absolute;inset:0;width:100%;height:34px;margin:0;accent-color:var(--signal);touch-action:none}\n"
            + "#repK{position:absolute;left:8px;right:8px;top:2px;height:8px;pointer-events:none}\n#repK i{position:absolute;width:3px;height:8px;margin-left:-1px;border-radius:2px;background:#fff;opacity:.85}\n#repK i.me{background:var(--signal)}\n"
            + "#repC{display:grid;grid-auto-flow:column;grid-auto-columns:minmax(0,1fr);gap:8px;max-width:1000px;margin:4px auto 0}\n#repC button{min-height:44px;min-width:0;padding:0 4px;font-size:15px;white-space:nowrap;border-radius:8px;background:rgba(20,27,36,.86);border:1px solid rgba(232,237,243,.35);color:#fff;touch-action:manipulation}\n"
            + "#repC #repPlay{background:var(--signal);color:#12161c;border-color:transparent;font-weight:800}\n#repC button.padSel{outline:3px solid #fff}\n"
            + "body.podRes #results .resAct,body.podRes.compact #results .resAct{grid-template-columns:none;grid-auto-flow:column;grid-auto-columns:minmax(0,1fr)}\n"
            + "body.podRes #results .resAct .btn{padding-left:2px;padding-right:2px;letter-spacing:0}\n"
            + "@media (max-width:900px){#repC{gap:6px}#repC button{font-size:13px}#repT span{font-size:17px}#repM{font-size:14px;padding:7px 14px}}\n"
            + "@media (min-width:621px) and (max-width:1020px){#repM{left:auto;right:max(18px,calc(var(--sar) + 12px));transform:none;max-width:calc(100vw - 330px)}}\n"
            + "@media (max-width:620px){#repC{grid-auto-flow:row;grid-template-columns:repeat(5,minmax(0,1fr))}#repC button{font-size:12px;padding:0}#repC #repX{grid-column:span 2}#repM{top:max(96px,calc(var(--sat) + 90px));max-width:86vw}"
            + "body.podRes #results .resAct,body.podRes.compact #results .resAct{display:grid;grid-auto-flow:row;grid-template-columns:repeat(3,minmax(0,1fr))}}\n@media (prefers-reduced-motion:reduce){#repB{transition:none}}\n";

    static void install() {
        click("resRep", Replay::open);
        click("repX", Replay::close);
        click("repPlay", Replay::toggle);
        click("repPrev", () -> hop(-1));
        click("repNext", () -> hop(1));
        click("repSpd", Replay::speed);
        click("repCar0", () -> car(-1));
        click("repCar1", () -> car(1));
        click("repCam", Replay::camera);
        click("repShot", Replay::photo);
        Photo.install();
        Dom.El r = Dom.byId("repR");
        Dom.on(r, "input", e -> seek(Js.parseFloat(r.getValue()) / 1000 * len), false);
        Dom.on(Dom.byId("rep"), "pointerdown pointermove", e -> idle = 0, true);
        Dom.onCapture(Dom.window(), "keydown", e -> {
            if (!on || busy || e.isCtrlKey() || e.isMetaKey() || e.isAltKey()) return;
            idle = 0;
            boolean first = !e.isRepeat();
            if (Photo.on) {
                if (Photo.key(e.getCode(), first)) e.preventDefault();
                return;
            }
            switch (e.getCode()) {
                case "Escape": if (first) close(); break;
                case "Space": if (first) toggle(); break;
                case "ArrowLeft": seek(t - 3); break;
                case "ArrowRight": seek(t + 3); break;
                case "ArrowUp": car(-1); break;
                case "ArrowDown": car(1); break;
                case "KeyC": if (first) camera(); break;
                case "KeyS": if (first) speed(); break;
                case "KeyF": if (first) photo(); break;
                case "KeyP": hop(-1); break;
                case "KeyN": hop(1); break;
                default: return;
            }
            e.preventDefault();
        }, true);
    }

    private static void click(String id, Runnable f) {
        Dom.on(Dom.byId(id), "click", e -> {
            idle = 0;
            f.run();
        }, false);
    }

    /** 這場比賽有東西可以重播。 */
    static boolean allowed(RaceSession s) {
        return s != null && !s.tut && s.tape != null && s.tape.length() > 2 && s.player != null;
    }

    private static void open() {
        if (on || busy || Flow.nav || Podium.busy() || !allowed(Game.session) || !"results".equals(Game.state)) return;
        busy = Flow.nav = true;
        Snap.crossfade(() -> {
            begin();
            busy = Flow.nav = false;
        }, Flow.motion() ? .35 : .15);
    }

    private static void begin() {
        S = Game.session;
        tape = S.tape;
        tape.stop();
        len = tape.length();
        who = S.cars.indexOf(S.player);
        marks = tape.marks(S.cars, who); // 換成重播用的狀態之前算好（要用正式的完賽時間）
        int n = S.cars.size();
        st = new CarState[n];
        fx = new double[n * 2];
        for (int k = 0; k < n; k++) {
            RaceSession.Car c = S.cars.get(k);
            st[k] = new CarState();
            c.st = st[k];
            c.hasPrev = false;
            c.visV = Double.NaN;
        }
        StringBuilder q = new StringBuilder();
        for (ReplayTape.Mark m : marks) q.append("<i class=\"").append(m.k == who ? "me" : "").append("\" style=\"left:").append(Js.fixed(m.t / len * 100, 2)).append("%\"></i>");
        Dom.byId("repK").setInnerHTML(q.toString());
        on = play = true;
        cam = spd = 0;
        shown = -1;
        idle = uiT = adv = 0;
        CameraRig.tape = fx;
        CameraRig.resetChase();
        t = marks.isEmpty() ? 0 : marks.get(0).t;
        TvCam.cut();
        Game.state = "replay";
        Screens.show(null);
        Dom.byId("rep").setHidden(false);
        Dom.byId("repB").setHidden(false); // 上次可能是拍照中直接離開的
        Game.applyTouchVisibility();
        labels();
        Engine.wake();
        Main.resetClock();
        Perf.restart();
    }

    private static void close() {
        if (!on || busy) return;
        busy = Flow.nav = true;
        Snap.crossfade(() -> {
            leave();
            Game.results(Game.standings);
            busy = Flow.nav = false;
        }, Flow.motion() ? .35 : .15);
    }

    /** 收掉重播（回結算，或比賽被清掉）。 */
    static void leave() {
        if (!on) return;
        on = false;
        Photo.leave();
        CameraRig.tape = null;
        CameraRig.lodZoom = 1;
        CameraRig.resetChase();
        TvCam.close();
        Engine.silence();
        if (S != null) S.rebind();
        S = null;
        tape = null;
        st = new CarState[0];
        Dom.byId("rep").setHidden(true);
        Main.resetClock();
        Main.resetPhysics();
        Perf.restart();
    }

    // ================= 操作 =================
    private static void toggle() {
        if (!play && t >= len - .05) seek(0);
        play = !play;
        labels();
    }

    private static void seek(double v) {
        if (Double.isNaN(v)) return;
        double to = Math.max(0, Math.min(len, v));
        if (Math.abs(to - t) > 1) TvCam.cut();
        t = to;
        for (RaceSession.Car c : S.cars) {
            c.visV = Double.NaN;
            c.visMark = null;
        }
        CameraRig.resetChase();
        uiT = 0;
    }

    private static void hop(int d) {
        ReplayTape.Mark best = null;
        for (ReplayTape.Mark m : marks) {
            if (d > 0 && m.t > t + .3) {
                best = m;
                break;
            }
            if (d < 0 && m.t < t - 2.5) best = m;
        }
        if (best == null) {
            if (d < 0) seek(0);
            return;
        }
        who = best.k;
        play = true;
        TvCam.cut();
        seek(best.t);
        labels();
    }

    private static void speed() {
        spd = (spd + 1) % SPEED.length;
        labels();
    }

    private static void camera() {
        cam = (cam + 1) % CAM.length;
        TvCam.cut();
        CameraRig.resetChase();
        labels();
    }

    static void car(int d) {
        int[] o = tape.order(t, S.cars);
        int i = 0;
        while (o[i] != who) i++;
        who = o[(i + d + o.length) % o.length];
        if (Photo.on) Photo.follow(S.cars.get(who));
        TvCam.cut();
        CameraRig.resetChase();
        labels();
    }

    /** 停在這一刻，鏡頭交給 {@link Photo}。 */
    private static void photo() {
        if (busy || Photo.on) return;
        play = false;
        labels();
        Dom.byId("repB").setHidden(true);
        Photo.open(S.T, S.cars.get(who));
    }

    static void photoDone() {
        Dom.byId("repB").setHidden(false);
        idle = 0;
        TvCam.cut();
        CameraRig.resetChase();
    }

    /** 拍照時前後移動一點點時間：往後直接播過去（煙霧、火花照常），往前用跳的。 */
    static void step(double d) {
        if (d > 0) adv = Math.min(d, len - t);
        else seek(t + d);
    }

    private static void labels() {
        Dom.byId("repPlay").setTextContent(play ? "暫停" : "播放");
        Dom.byId("repSpd").setTextContent(SPEED[spd] == .5 ? "½×" : SPEED[spd] == .25 ? "¼×" : (int) SPEED[spd] + "×");
        Dom.byId("repCam").setTextContent("鏡頭：" + CAM[cam]);
        uiT = 0;
    }

    /** 手把：A 播放、B 離開、左右 3 秒、上下換車、LB／RB 精彩時刻、X 速度、Y 鏡頭、選單鍵拍照。 */
    static void pad(double dt) {
        if (busy) return;
        if (Photo.on) {
            Photo.pad(dt);
            return;
        }
        for (int k = 0; k < 16; k++) if (Pad.hit(k)) idle = 0;
        if (Pad.hit(1)) close();
        else if (Pad.hit(0)) toggle();
        else if (Pad.hit(2)) speed();
        else if (Pad.hit(3)) camera();
        else if (Pad.hit(9)) photo();
        else if (Pad.hit(4)) hop(-1);
        else if (Pad.hit(5)) hop(1);
        else if (Pad.hit(12)) car(-1);
        else if (Pad.hit(13)) car(1);
        else if (Pad.hit(14)) seek(t - 3);
        else if (Pad.hit(15)) seek(t + 3);
    }

    // ================= 每格 =================
    /** 一格：車的位置、鏡頭、效果；之後由 Main 畫出來。 */
    public static void frame(double now, double dt) {
        double sim = play ? dt * SPEED[spd] : adv;
        adv = 0;
        if (play && t + sim >= len) {
            sim = Math.max(0, len - t);
            play = false;
            idle = 0;
            labels();
        }
        t += sim;
        for (int k = 0; k < st.length; k++) tape.read(t, k, st[k], S.T, fx);
        if (S.sky != null) com.grid2026.render.Weather.at(S.sky, tape.clock(t));
        RaceSession.Car c = S.cars.get(who);
        double z = Math.tan(Math.toRadians(Gfx.camera.getFov() / 2)) / .6;
        CameraRig.lodZoom = Photo.on ? .15 : z * z; // 拉近拍遠處的車時，用近處的細節
        CameraRig.syncModels(S.cars, 1, 0, sim);
        com.grid2026.render.SafetyCarView.replay(tape, t, sim);
        Gfx.sunFollow(c.rx, c.ry, c.rz);
        if (Photo.on) Photo.frame();
        else if (cam < 2) TvCam.update(S.T, c, cam == 0, dt, sim);
        else CameraRig.update(S.T, c, cam == 2 ? 0 : 2, Math.max(sim, 1e-4));
        Crowd.tick(dt, S, "results");
        Effects.tick(sim, true, true, c.rx, c.ry, c.rz, c.rh);
        CarState s = c.st;
        if (!c.me) { // 電腦車沒有轉速：依車速挑檔位
            s.gear = 1;
            while (s.gear < 8 && Phy.rpmFor(s.v * 3.6, s.gear, 1) > 11400) s.gear++;
            s.rpm = Math.max(4000, Phy.rpmFor(s.v * 3.6, s.gear, 1));
            s.uThr = c.visA > -2 ? 1 : 0;
        }
        Engine.tick(now, play && SPEED[spd] == 1 ? s : null, s.uThr, false, Crowd.level(play));
        idle += dt;
        Dom.byId("rep").getClassList().toggle("idle", play && idle > 4);
        Photo.capture(); // 有按拍照時
        if ((uiT -= dt) <= 0) {
            uiT = .2;
            info(c);
        }
    }

    private static void info(RaceSession.Car c) {
        int[] o = tape.order(t, S.cars);
        int p = 0;
        while (o[p] != who) p++;
        double rt = tape.raceT(t);
        int lap = (int) Math.max(1, Math.min(com.grid2026.race.Options.laps, c.st.laps + 1));
        Dom.byId("repW").setTextContent("P" + (p + 1) + " · " + c.name + (c.me ? "（你）" : ""));
        Dom.byId("repS").setTextContent((c.st.finished ? "已衝線" : "第 " + lap + " 圈") + " · " + (rt < 0 ? "起跑前" : Fmt.lap(rt)) + " · " + Math.round(Math.abs(c.st.v) * 3.6) + " km/h");
        Dom.byId("rep").getStyle().setProperty("--tc", c.team.base);
        Dom.byId("repR").setValue(String.valueOf(Math.round(t / len * 1000)));
        int m = -1;
        for (int i = 0; i < marks.size(); i++) if (t >= marks.get(i).t - .1 && t < marks.get(i).t + 7) m = i;
        if (m != shown) {
            shown = m;
            Dom.El e = Dom.byId("repM");
            e.setHidden(m < 0);
            if (m >= 0) e.setTextContent(marks.get(m).text);
        }
    }

    /** 測試用："rep" 狀態、"rep,open"、"rep,seek,T"（停在 T）、"rep,go"、"rep,cam,N"、"rep,car,N"、"rep,next"、"rep,close"、"rep,photo"、"rep,pose,方向,仰角,距離,焦段"。 */
    public static String sim(String[] f) {
        String a = f.length > 1 ? f[1] : "";
        double v = f.length > 2 ? JsMath.parse(f[2]) : 0;
        if ("open".equals(a)) open();
        else if (on) switch (a) {
            case "seek": seek(v); play = false; labels(); break;
            case "go": play = true; labels(); break;
            case "cam": cam = (int) v - 1; camera(); break;
            case "car": who = (int) v; TvCam.cut(); break;
            case "next": hop(1); break;
            case "close": close(); break;
            case "photo": photo(); break;
            case "pose": Photo.sim(new double[] {v, JsMath.parse(f[3]), JsMath.parse(f[4]), JsMath.parse(f[5])}); break;
            default:
        }
        StringBuilder b = new StringBuilder("{\"on\":" + on + ",\"t\":" + Js.fixed(t, 2) + ",\"len\":" + Js.fixed(len, 2) + ",\"who\":" + who + ",\"tv\":" + (on ? TvCam.debug() : "null") + ",\"photo\":" + Photo.sim(null) + ",\"marks\":[");
        for (int i = 0; i < marks.size(); i++) b.append(i > 0 ? "," : "").append("\"").append(Js.fixed(marks.get(i).t, 1)).append(' ').append(marks.get(i).text).append("\"");
        return b.append("]}").toString();
    }
}
