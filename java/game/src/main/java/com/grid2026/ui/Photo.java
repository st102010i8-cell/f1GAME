package com.grid2026.ui;

import com.grid2026.bridge.Dom;
import com.grid2026.bridge.Js;
import com.grid2026.bridge.Shot;
import com.grid2026.bridge.Three;
import com.grid2026.input.Pad;
import com.grid2026.race.RaceSession;
import com.grid2026.render.Gfx;
import com.grid2026.render.Look;
import com.grid2026.track.TrackData;
import java.util.ArrayList;
import java.util.List;
import org.teavm.jso.JSObject;

/**
 * 重播拍照：重播停在這一刻，鏡頭繞著車自由轉、拉近拉遠、平移、換焦段，再把畫面存成圖片（不含按鈕）。
 * 鏡頭的角度與平移都記在車的座標裡，所以前後移動時間、換車時構圖不變。
 */
final class Photo {
    private Photo() {
    }

    private static final double MIN = 1.2, MAX = 60, REACH = 15, WALL = 1.6, FENCE = 4.5, MM0 = 16, MM1 = 200;

    static boolean on;
    /** 預覽開著；正在拍（等瀏覽器轉成圖片）；下一格要拍。 */
    private static boolean view, busy, want;
    private static JSObject img;
    /** 鏡頭：相對車頭的方向、仰角、距離、焦段（毫米），注視點在車的座標裡（左、上、前）。 */
    private static double yaw, pitch, dist, mm, ox, oy, oz;
    private static RaceSession.Car car;
    private static TrackData T;
    private static final TrackData.Pos Q = new TrackData.Pos();

    /** 按住的手指（iPhone 的編號可能是負的，所以用清單比對）。 */
    private static final class Finger {
        int id;
        double x, y;
        boolean pan;
    }

    private static final List<Finger> F = new ArrayList<>();

    static String html() {
        return "<div id=\"phB\" hidden><div id=\"phH\"></div><div id=\"phL\"><span>焦段</span><input type=\"range\" id=\"phR\" min=\"0\" max=\"100\" step=\"1\" value=\"0\" aria-label=\"焦段\"><b id=\"phM\"></b></div><div id=\"phC\">"
                + b("phT0", "◀ 0.1 秒", "往前 0.1 秒") + b("phT1", "0.1 秒 ▶", "往後 0.1 秒") + b("phC0", "◀ 車", "看前一名") + b("phC1", "車 ▶", "看後一名") + b("phZ", "重設鏡頭", "重設鏡頭") + b("phGo", "拍照", "拍照") + b("phX", "回重播", "離開拍照") + "</div></div>"
                + "<div id=\"phV\" role=\"dialog\" aria-label=\"拍好的照片\" hidden><img id=\"phI\" alt=\"拍好的照片\"><small id=\"phN\" aria-live=\"polite\"></small><div>" + b("phS", "存成圖片", "存成圖片") + b("phA", "繼續拍", "關閉照片") + "</div></div>";
    }

    private static String b(String id, String text, String label) {
        return "<button class=\"mini-btn\" type=\"button\" id=\"" + id + "\" aria-label=\"" + label + "\">" + text + "</button>";
    }

    static final String CSS = "#phB{position:absolute;left:0;right:0;bottom:0;padding:26px max(18px,calc(var(--sar) + 12px)) max(12px,calc(var(--sab) + 8px)) max(18px,calc(var(--sal) + 12px));background:linear-gradient(0deg,rgba(6,9,13,.86),rgba(6,9,13,0));transition:opacity .2s}\n"
            + "#rep.mv #phB,#rep.mv #repT{opacity:.15}\n#rep.ph{cursor:grab}\n#rep.mv{cursor:grabbing}\n"
            + "#phH{text-align:center;font:600 13px/1.4 var(--f-body);color:#dfe5ec;text-shadow:0 1px 3px #000}\n"
            + "#phL{display:flex;align-items:center;gap:10px;max-width:560px;margin:0 auto;font:700 14px/1 var(--f-body);height:36px}\n#phL b{font:700 14px/1 var(--f-mono);min-width:58px;text-align:right}\n#phR{flex:1;min-width:0;height:34px;margin:0;accent-color:var(--signal);touch-action:none}\n"
            + "#phC{display:grid;grid-auto-flow:column;grid-auto-columns:minmax(0,1fr);gap:8px;max-width:900px;margin:2px auto 0}\n"
            + "#phC button,#phV button{min-height:44px;min-width:0;padding:0 4px;font-size:15px;white-space:nowrap;border-radius:8px;background:rgba(20,27,36,.86);border:1px solid rgba(232,237,243,.35);color:#fff;touch-action:manipulation}\n"
            + "#phC #phGo,#phV #phS{background:var(--signal);color:#12161c;border-color:transparent;font-weight:800}\n"
            + "#phV{position:absolute;inset:0;display:flex;flex-direction:column;align-items:center;justify-content:center;gap:10px;background:rgba(6,9,13,.88);cursor:default;padding:max(12px,var(--sat)) max(14px,var(--sar)) max(12px,var(--sab)) max(14px,var(--sal))}\n"
            + "#phI{min-height:0;flex:0 1 auto;max-width:100%;max-height:calc(var(--vvh,100vh) - 130px);object-fit:contain;border:3px solid #fff;border-radius:4px}\n#phN{font:600 13px/1.4 var(--f-body);color:#dfe5ec;text-align:center}\n#phV div{display:flex;gap:10px}\n#phV button{min-width:130px}\n"
            + "@media (max-width:900px){#phC{gap:6px}#phC button{font-size:13px}}\n@media (max-height:480px){#phH{display:none}}\n"
            + "@media (max-width:620px){#phC{grid-auto-flow:row;grid-template-columns:repeat(4,minmax(0,1fr))}#phC #phGo{grid-column:span 2}}\n"
            + "@media (max-width:620px) and (orientation:landscape){#phC{grid-template-columns:repeat(7,minmax(0,1fr))}#phC #phGo{grid-column:auto}}\n#rep.ph #repM{display:none}\n";

    static void install() {
        click("phT0", () -> Replay.step(-.1));
        click("phT1", () -> Replay.step(.1));
        click("phC0", () -> Replay.car(-1));
        click("phC1", () -> Replay.car(1));
        click("phZ", Photo::reset);
        click("phGo", Photo::shoot);
        click("phX", Photo::close);
        click("phS", Photo::save);
        click("phA", Photo::shut);
        Dom.El r = Dom.byId("phR"), root = Dom.byId("rep");
        Dom.on(r, "input", e -> {
            mm = MM0 * Math.pow(MM1 / MM0, Js.parseFloat(r.getValue()) / 100);
            lens();
        }, false);
        Dom.on(root, "pointerdown", e -> {
            if (!on || view || Dom.closest(e.getTarget(), "#phB button,#phL") != null) return;
            drop(e.getPointerId());
            if (F.size() >= 2) return;
            Finger f = new Finger();
            f.id = e.getPointerId();
            f.x = e.getClientX();
            f.y = e.getClientY();
            f.pan = e.getButton() > 0 || Js.bool(e, "shiftKey");
            F.add(f);
            Dom.capturePointer(root, f.id);
            root.getClassList().add("mv");
        }, true);
        Dom.on(root, "pointermove", e -> move(e.getPointerId(), e.getClientX(), e.getClientY()), true);
        Dom.on(root, "pointerup pointercancel lostpointercapture", e -> {
            drop(e.getPointerId());
            if (F.isEmpty()) root.getClassList().remove("mv");
        }, true);
        Dom.on(root, "wheel", e -> {
            if (!on || view) return;
            e.preventDefault();
            double d = Js.num(e, "deltaY") * (Js.num(e, "deltaMode") == 1 ? 33 : 1); // Firefox 用「行」當單位
            zoom(Math.exp(Math.max(-120, Math.min(120, d)) * .0012));
        }, false);
    }

    private static void click(String id, Runnable f) {
        Dom.on(Dom.byId(id), "click", e -> f.run(), false);
    }

    // ================= 開關 =================
    /** 從重播現在的鏡頭接手：方向不變，靠近到看得到整台車的距離。 */
    static void open(TrackData t, RaceSession.Car c) {
        T = t;
        car = c;
        on = true;
        view = busy = want = false;
        F.clear();
        reset();
        Three.Camera cam = Gfx.camera;
        double dx = cam.getPosition().getX() - c.rx, dy = cam.getPosition().getY() - c.ry - .5, dz = cam.getPosition().getZ() - c.rz, l = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (l > 4) {
            yaw = Math.atan2(dx, dz) - c.rh;
            pitch = Math.max(.12, Math.min(.9, Math.asin(dy / l)));
        }
        boolean touch = Dom.coarse();
        Dom.byId("phH").setTextContent(Pad.dev == Pad.PAD ? "左搖桿轉鏡頭 · 右搖桿平移 · " + Pad.btn(6) + "／" + Pad.btn(7) + " 拉遠拉近 · " + Pad.btn(4) + "／" + Pad.btn(5) + " 焦段 · " + Pad.btn(0) + " 拍照 · " + Pad.btn(1) + " 回重播"
                : touch ? "一指轉鏡頭 · 兩指縮放與平移" : "拖曳轉鏡頭 · 滾輪拉近拉遠 · 右鍵拖曳平移 · Enter 拍照");
        show();
    }

    private static void show() {
        Dom.byId("phB").setHidden(!on);
        Dom.byId("phV").setHidden(!view);
        Dom.byId("rep").getClassList().toggle("ph", on);
        if (!on) Dom.byId("rep").getClassList().remove("mv");
    }

    /** 收掉（回重播，或整個重播被關掉）。 */
    static void leave() {
        if (!on) return;
        on = false;
        shut();
        F.clear();
        want = busy = false;
        show();
        car = null;
        T = null;
    }

    private static void close() {
        leave();
        Replay.photoDone();
    }

    private static void reset() {
        yaw = 2.5;
        pitch = .16;
        mm = 35;
        dist = 7.5 * Math.max(1, 1.25 / Gfx.aspect()); // 直拿的手機畫面窄：退後一點才看得到整台車
        ox = oz = 0;
        oy = .5;
        lens();
    }

    static void follow(RaceSession.Car c) {
        car = c;
    }

    // ================= 鏡頭 =================
    private static void lens() {
        mm = Math.max(MM0, Math.min(MM1, mm));
        Dom.byId("phR").setValue(String.valueOf(Math.round(100 * Math.log(mm / MM0) / Math.log(MM1 / MM0))));
        Dom.byId("phM").setTextContent(Math.round(mm) + " mm");
    }

    private static void turn(double a, double b) {
        yaw += a;
        pitch = Math.max(-.35, Math.min(1.55, pitch + b));
    }

    private static void zoom(double k) {
        dist = Math.max(MIN, Math.min(MAX, dist * k));
    }

    /** 畫面上往右 x、往下 y 像素：注視點反方向移動，被拖的東西跟著手指走。 */
    private static void pan(double x, double y) {
        double k = 2 * dist * 12 / mm / Math.max(1, Dom.height()), sp = Math.sin(pitch), cp = Math.cos(pitch), s = Math.sin(yaw), c = Math.cos(yaw);
        x *= k;
        y *= k;
        ox += -x * c - y * sp * s;
        oz += x * s - y * sp * c;
        oy += y * cp;
        double l = Math.sqrt(ox * ox + oz * oz);
        if (l > REACH) {
            ox *= REACH / l;
            oz *= REACH / l;
        }
        oy = Math.max(0, Math.min(8, oy));
    }

    private static void drop(int id) {
        for (int i = F.size() - 1; i >= 0; i--) if (F.get(i).id == id) F.remove(i);
    }

    private static void move(int id, double x, double y) {
        Finger f = null, o = null;
        for (Finger q : F) if (q.id == id) f = q;
        else o = q;
        if (!on || view || f == null) return;
        double dx = x - f.x, dy = y - f.y;
        if (o == null) {
            if (f.pan) pan(dx, dy);
            else turn(-dx * .006, dy * .005);
        } else {
            double a = Math.hypot(f.x - o.x, f.y - o.y), b = Math.hypot(x - o.x, y - o.y);
            if (a > 20 && b > 20) zoom(a / b);
            pan(dx / 2, dy / 2);
        }
        f.x = x;
        f.y = y;
    }

    /** 每格：擺好鏡頭。 */
    static void frame() {
        Look.motion(0, 0);
        double h = car.rh, s = Math.sin(h), c = Math.cos(h);
        double tx = car.rx + ox * c + oz * s, ty = car.ry + oy, tz = car.rz - ox * s + oz * c;
        double a = h + yaw, cp = Math.cos(pitch), dx = Math.sin(a) * cp, dy = Math.sin(pitch), dz = Math.cos(a) * cp, d = clear(tx, ty, tz, dx, dy, dz);
        double x = tx + dx * d, y = ty + dy * d, z = tz + dz * d;
        y = Math.max(y, ground(x, z) + .2);
        Three.Camera cam = Gfx.camera;
        cam.getUp().set(0, 1, 0);
        cam.getPosition().set(x, y, z);
        cam.lookAt(tx, ty, tz);
        cam.setFov(Math.toDegrees(2 * Math.atan(12 / mm)));
        cam.setNear(.1);
        cam.updateProjectionMatrix();
    }

    /** 從注視點往鏡頭看過去，碰到護牆、圍網或維修道牆就停在前面（不會拍到牆的背面）；高過圍網就可以出去。 */
    private static double clear(double x, double y, double z, double dx, double dy, double dz) {
        double y0 = ground(x, z), lane = lane();
        if (!inside(lane, 0)) return dist; // 注視點自己就在牆外
        int n = (int) Math.ceil(dist / .25);
        for (int k = 1; k <= n; k++) {
            double d = Math.min(dist, k * .25), g = ground(x + dx * d, z + dz * d);
            if (!inside(lane, y + dy * d - Math.max(g, y0 - 3))) return Math.max(MIN * .5, d - .5);
        }
        return dist;
    }

    /** {@link #ground} 剛算過的那一點在維修道牆的哪一邊：1 = 維修道、-1 = 賽道、0 = 這一段沒有牆。 */
    private static double lane() {
        if (!T.hasPit) return 0;
        double r = T.pitRel(Q.s);
        return r > T.pitT - 2 && r < T.pitLen - T.pitT + 2 ? Q.d * T.pitSide > T.pitPW ? 1 : -1 : 0;
    }

    /** {@link #ground} 剛算過的那一點，離地 up 公尺時，沒有被牆隔開。 */
    private static boolean inside(double lane, double up) {
        double l = lane();
        if (lane != 0 && l != 0 && l != lane && up < WALL) return false;
        return up > FENCE || Q.d < T.wl[Q.i] - .2 && Q.d > -T.wr[Q.i] + .2;
    }

    private static double ground(double x, double z) {
        T.trackPos(x, z, car.st.idx, Q);
        double y = T.groundY(Q.s, Math.max(-T.wr[Q.i], Math.min(T.wl[Q.i], Q.d)));
        return Q.d > T.wl[Q.i] || Q.d < -T.wr[Q.i] ? Math.max(y, T.terrainH(x, z)) : y;
    }

    // ================= 拍照 =================
    private static void shoot() {
        if (!on || view || busy) return;
        busy = want = true;
    }

    /** 鏡頭與車都擺好之後、主畫面畫之前：用比較高的解析度多畫一張轉成圖片，同一格裡再換回來，螢幕上看不到。 */
    static void capture() {
        if (!want) return;
        want = false;
        double w = Dom.width(), h = Dom.height(), big = Math.max(w, h), was = Gfx.renderer.getPixelRatio();
        double side = Gfx.lv == 0 ? 1920 : Dom.coarse() ? 2560 : 3840;
        JSObject o = Js.obj();
        try {
            Gfx.renderer.setPixelRatio(Math.min(Shot.maxSide(Gfx.renderer) / big, Math.max(side / big, Gfx.ratioBase())));
            Gfx.resize();
            com.grid2026.render.Weather.pixels();
            Gfx.draw();
            Shot.take(o, Dom.byId("gl"), r -> taken(o, r == 1));
        } finally {
            Gfx.renderer.setPixelRatio(was);
            Gfx.resize();
            com.grid2026.render.Weather.pixels();
        }
    }

    private static void taken(JSObject o, boolean ok) {
        if (!on || !busy) { // 等的時候已經離開
            Shot.free(o);
            return;
        }
        busy = false;
        view = true;
        img = ok ? o : null;
        Dom.El i = Dom.byId("phI");
        i.setHidden(!ok);
        Dom.byId("phS").setHidden(!ok);
        if (ok) i.setAttribute("src", Js.str(o, "u"));
        Dom.byId("phN").setTextContent(ok ? Math.round(Js.num(o, "w")) + " × " + Math.round(Js.num(o, "h")) : "這張沒有拍成，請再拍一次");
        F.clear();
        Dom.byId("rep").getClassList().remove("mv");
        show();
    }

    private static void save() {
        if (!view || img == null) return;
        JSObject o = img;
        boolean ios = Dom.fsIos() || Dom.fsPad();
        Shot.save(o, "Grid2026-" + car.team.code + "-" + Shot.stamp() + ".jpg", ios, r -> {
            if (view && img == o && r > 0) Dom.byId("phN").setTextContent(r == 1 ? "圖片已下載" : "完成");
        });
    }

    private static void shut() {
        if (img != null) Shot.free(img);
        img = null;
        view = false;
        Dom.byId("phI").setAttribute("src", "data:,");
        show();
    }

    // ================= 鍵盤與手把 =================
    /** 傳回有沒有用到這個鍵。 */
    static boolean key(String k, boolean first) {
        if (view) {
            if (!first) return true;
            if ("Escape".equals(k)) shut();
            else if ("Enter".equals(k) || "NumpadEnter".equals(k)) save();
            else return false;
            return true;
        }
        switch (k) {
            case "Escape": if (first) close(); break;
            case "Enter": case "NumpadEnter": case "KeyF": if (first) shoot(); break;
            case "ArrowLeft": Replay.step(-.1); break;
            case "ArrowRight": Replay.step(.1); break;
            case "ArrowUp": Replay.car(-1); break;
            case "ArrowDown": Replay.car(1); break;
            case "KeyA": turn(-.06, 0); break;
            case "KeyD": turn(.06, 0); break;
            case "KeyW": turn(0, .05); break;
            case "KeyS": turn(0, -.05); break;
            case "KeyQ": zoom(1.06); break;
            case "KeyE": zoom(1 / 1.06); break;
            case "KeyR": if (first) reset(); break;
            default: return false;
        }
        return true;
    }

    private static double axis(int k) {
        double v = Pad.raw[k];
        return Math.abs(v) < .15 ? 0 : (v - Math.signum(v) * .15) / .85;
    }

    static void pad(double dt) {
        if (view) {
            if (Pad.hit(0)) save();
            else if (Pad.hit(1)) shut();
            return;
        }
        if (Pad.hit(1)) {
            close();
            return;
        }
        if (Pad.hit(0)) shoot();
        if (Pad.hit(2)) reset();
        if (Pad.hit(12)) Replay.car(-1);
        if (Pad.hit(13)) Replay.car(1);
        if (Pad.hit(14)) Replay.step(-.1);
        if (Pad.hit(15)) Replay.step(.1);
        turn(axis(0) * dt * 1.8, -axis(1) * dt * 1.2);
        double px = Dom.height() * .6 * dt;
        pan(-axis(2) * px, -axis(3) * px);
        double z = (Pad.held(6) ? 1 : 0) - (Pad.held(7) ? 1 : 0), l = (Pad.held(5) ? 1 : 0) - (Pad.held(4) ? 1 : 0);
        if (z != 0) zoom(Math.exp(z * dt * 1.2));
        if (l != 0) {
            mm *= Math.exp(l * dt);
            lens();
        }
    }

    /** 測試用："pose,方向,仰角,距離,焦段"；沒有參數就是狀態。 */
    static String sim(double[] p) {
        if (on && p != null) {
            yaw = p[0];
            pitch = p[1];
            dist = p[2];
            mm = p[3];
            lens();
        }
        return "{\"on\":" + on + ",\"view\":" + view + ",\"busy\":" + busy + ",\"yaw\":" + Js.fixed(yaw, 3) + ",\"pitch\":" + Js.fixed(pitch, 3) + ",\"dist\":" + Js.fixed(dist, 2) + ",\"mm\":" + Js.fixed(mm, 1)
                + ",\"o\":[" + Js.fixed(ox, 2) + "," + Js.fixed(oy, 2) + "," + Js.fixed(oz, 2) + "],\"fingers\":" + F.size() + "}";
    }
}
