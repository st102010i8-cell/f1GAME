package com.grid2026.ui;

import com.grid2026.bridge.Dom;
import com.grid2026.bridge.Js;
import com.grid2026.bridge.Params;
import com.grid2026.bridge.Three;
import com.grid2026.car.Team;
import com.grid2026.render.CameraRig;
import com.grid2026.render.CarModel;
import com.grid2026.render.Gfx;
import com.grid2026.util.Str;

/**
 * 賽車檢視頁（4.0，測試用）：網址加 {@code ?car} 打開，例如 {@code ?car=KST&view=side&lod=0}。
 * 不載入賽道，只有一台車與地面：拖曳旋轉、滾輪或兩指縮放，按鈕切換車隊、車號、細節等級、角度、襟翼與前輪轉向。
 *
 * <p>參數：car＝車隊代碼（省略是第一隊）、num＝0／1（第幾台車）、view＝side／front／rear／top／fq（斜前）／rq（斜後）、
 * lod＝0–2、gfx＝low／mid／high、ui＝0（不顯示按鈕，截圖用）。
 */
public final class CarViewer {
    private CarViewer() {
    }

    private static Three.Scene scene;
    private static Three.Camera persp, orth;
    private static CarModel car;
    private static int team, num, lod;
    private static boolean open, turn, spin;
    /** 角度（弧度）、距離、正投影的半寬（0 = 透視）。 */
    private static double yaw = 0.7, pitch = 0.22, dist = 8, half, aero, steer, last, cx, cy = 0.45, cz = 0.2, roll, fov;
    private static Three.Mesh ground;
    private static String info = "";

    public static boolean on() {
        return Js.query("car") != null;
    }

    private static Dom.El $(String id) {
        return Dom.byId(id);
    }

    public static void start() {
        Dom.injectCss("carViewCss", "body.carview>*:not(#gl):not(#carView){display:none!important}#carView{position:fixed;inset:0;pointer-events:none;color:#eef3f8;font:600 14px/1.35 \"Saira Condensed\",\"Noto Sans TC\",sans-serif;z-index:50}"
                + "#carView .r{position:absolute;left:max(10px,env(safe-area-inset-left));right:max(10px,env(safe-area-inset-right));display:flex;flex-wrap:wrap;gap:6px;pointer-events:none}"
                + "#carView button{pointer-events:auto;min-height:36px;padding:4px 12px;border:1px solid #51606f;border-radius:6px;background:rgba(17,24,32,.86);color:inherit;font:inherit}#carView button.on{background:#e8eef4;color:#101820}"
                + "#cvTop{top:max(10px,env(safe-area-inset-top))}#cvBot{bottom:max(34px,env(safe-area-inset-bottom))}#cvInfo{position:absolute;left:12px;bottom:10px;text-shadow:0 1px 2px #000}");
        Dom.body().getClassList().add("carview");
        StringBuilder a = new StringBuilder("<div id=\"carView\"><div class=\"r\" id=\"cvTop\">"), b = new StringBuilder("<div class=\"r\" id=\"cvBot\">");
        for (int i = 0; i < Team.ALL.length; i++) a.append(btn("team," + i, Team.ALL[i].code));
        a.append(btn("num,0", "1 號車")).append(btn("num,1", "2 號車"));
        a.append(btn("lod,0", "近")).append(btn("lod,1", "中")).append(btn("lod,2", "遠")).append("</div>");
        String[][] vs = {{"side", "正側"}, {"front", "正前"}, {"rear", "正後"}, {"top", "正上"}, {"fq", "斜前"}, {"rq", "斜後"}};
        for (String[] v : vs) b.append(btn("view," + v[0], v[1]));
        b.append(btn("aero", "襟翼")).append(btn("turn", "前輪轉向")).append(btn("spin", "自動旋轉")).append("</div>");
        Dom.appendHtml(Dom.body(), a.append(b).append("<div id=\"cvInfo\"></div></div>").toString());
        String cq = Js.query("car");
        for (int i = 0; i < Team.ALL.length; i++) if (Team.ALL[i].code.equalsIgnoreCase(cq)) team = i;
        num = "1".equals(Js.query("num")) ? 1 : 0;
        String l = Js.query("lod");
        lod = "1".equals(l) ? 1 : "2".equals(l) ? 2 : 0;
        if ("0".equals(Js.query("ui"))) $("carView").setHidden(true);
        scene();
        make();
        Js.globalFnArg("G26Jcar", CarViewer::cmd);
        String v = Js.query("view");
        view(v == null ? "fq" : v);
        Dom.on($("carView"), "click", e -> {
            Dom.El t = Dom.closest(e.getTarget(), "button");
            if (t != null) cmd(Dom.data(t, "c"));
        }, true);
        input();
        last = Js.now();
        Js.raf(CarViewer::frame);
    }

    private static String btn(String c, String label) {
        return "<button type=\"button\" data-c=\"" + c + "\">" + label + "</button>";
    }

    /** 與比賽相同的燈光，中性灰的背景與地面。 */
    private static void scene() {
        scene = Three.scene();
        Three.background(scene, Three.color(0x8d99a4).convertSRGBToLinear());
        scene.add(Three.hemi(0xdfe9f2, 0x3b4a2c, 0.85));
        Three.Light sun = Three.directional(0xfff1dc, 1.15), fill = Three.directional(0xcfe0ff, 0.45);
        sun.getPosition().set(-6, 9, 4.5);
        fill.getPosition().set(6, 5, -8);
        Three.castShadow(sun, true);
        Three.shadowMapSize(sun, 2048);
        Three.shadowSetup(sun, 4, 1, 30, -0.0006, 0.02);
        scene.add(sun);
        scene.add(sun.getTarget());
        scene.add(fill);
        ground = Three.mesh(Three.circle(30, 48), Three.lambert(Params.of().hex("color", 0x3a4046).get()));
        ground.getRotation().setX(-Math.PI / 2);
        ground.setReceiveShadow(true);
        scene.add(ground);
        persp = Three.perspective(30, 1, 0.1, 200);
        orth = Three.ortho(0.1, 60);
    }

    private static void make() {
        if (car != null) car.dispose();
        Team t = Team.ALL[team];
        car = CarModel.make(t, t.nums[num]);
        car.setAero(aero);
        setLod();
        scene.add(car.group);
    }

    private static void setLod() {
        car.setLevel(lod);
        info = "";
    }

    private static void view(String v) {
        half = 0;
        spin = false;
        cy = 0.45;
        cz = 0.2;
        cx = roll = fov = 0;
        dist = 9.5;
        double[] a = {0, 0};
        switch (v) {
            case "side": // 車頭朝左（與參考圖相同）：從車的 +x 側看
                a = new double[] {Math.PI / 2, 0};
                half = 3;
                break;
            case "front":
                a = new double[] {0, 0};
                half = 1.6;
                break;
            case "rear":
                a = new double[] {Math.PI, 0};
                half = 1.6;
                break;
            case "top": // 車頭朝左
                a = new double[] {Math.PI / 2, Math.PI / 2 - 1e-4};
                half = 3;
                break;
            case "rq":
                a = new double[] {Math.PI - 0.62, 0.3};
                break;
            default:
                a = new double[] {0.62, 0.3};
                break;
        }
        yaw = a[0];
        pitch = a[1];
    }

    /** 按鈕與測試共用的指令，例如 "team,2"、"lod,1"、"view,side"、"yaw,1.2"、"stats"。 */
    private static String cmd(String c) {
        String[] p = Str.split(c, ',');
        double v = p.length > 1 ? Js.parseFloat(p[1]) : 0;
        switch (p[0]) {
            case "team":
                team = (int) v;
                make();
                break;
            case "num":
                num = (int) v;
                make();
                break;
            case "lod":
                lod = (int) v;
                setLod();
                break;
            case "view":
                view(p[1]);
                break;
            case "aero":
                open = p.length > 1 ? v > 0 : !open;
                if (p.length > 1) aero = v;
                break;
            case "turn":
                turn = p.length > 1 ? v > 0 : !turn;
                if (p.length > 1) steer = v;
                break;
            case "spin":
                spin = !spin;
                break;
            case "yaw":
                yaw = v;
                break;
            case "pitch":
                pitch = v;
                break;
            case "dist":
                dist = v;
                half = 0;
                break;
            case "half":
                half = v;
                break;
            case "look":
                cy = v;
                cz = Js.parseFloat(p[2]);
                cx = p.length > 3 ? Js.parseFloat(p[3]) : 0;
                break;
            case "fov":
                fov = v;
                break;
            case "roll":
                roll = v;
                break;
            case "ground":
                ground.setVisible(v > 0);
                break;
            case "mask": // 輪廓：車白、背景黑
                Three.overrideMaterial(scene, v > 0 ? Three.basic(Params.of().hex("color", 0xffffff).i("side", Three.DOUBLE_SIDE).get()) : null);
                Three.background(scene, Three.color(v > 0 ? 0x000000 : 0x8d99a4).convertSRGBToLinear());
                ground.setVisible(v <= 0);
                car.shade(v <= 0);
                break;
            case "cockpit":
                CameraRig.cockpitView(car, v > 0);
                break;
            case "lamp": // 後照鏡的琥珀色側燈
                car.sideLight(v > 0);
                break;
            case "mem":
                return Three.memory(Gfx.renderer);
            case "stats":
                return Three.objStats(car.group);
            default:
                break;
        }
        return "";
    }

    private static double px, py, pinch;
    private static boolean drag;

    private static void input() {
        Dom.El g = $("gl");
        Dom.on(g, "pointerdown", e -> {
            drag = true;
            px = e.getClientX();
            py = e.getClientY();
        }, true);
        Dom.on(Dom.window(), "pointermove", e -> {
            if (!drag || !Double.isNaN(pinch) && pinch > 0) return;
            yaw -= (e.getClientX() - px) * 0.008;
            pitch = Math.max(-0.1, Math.min(Math.PI / 2 - 1e-4, pitch + (e.getClientY() - py) * 0.006));
            px = e.getClientX();
            py = e.getClientY();
        }, true);
        Dom.on(Dom.window(), "pointerup pointercancel", e -> drag = false, true);
        Dom.on(g, "wheel", e -> {
            double k = Js.num(e, "deltaY") > 0 ? 1.1 : 1 / 1.1;
            if (half > 0) half = Math.max(0.3, Math.min(6, half * k));
            else dist = Math.max(2.5, Math.min(30, dist * k));
        }, true);
    }

    private static void frame(double now) {
        Js.raf(CarViewer::frame);
        double dt = Math.min(0.1, Math.max(0, (now - last) / 1000));
        last = now;
        aero += ((open ? 1 : 0) - aero) * Math.min(1, dt * 6);
        if (Math.abs(aero - (open ? 1 : 0)) < 0.002) aero = open ? 1 : 0;
        steer += ((turn ? 0.34 : 0) - steer) * Math.min(1, dt * 6);
        if (spin) yaw += dt * 0.5;
        car.setAero(aero);
        for (Three.Obj3D o : car.steer) o.getRotation().setY(steer);
        car.sw.getRotation().setZ(-steer * 4.2);
        double cp = Math.cos(pitch), sp = Math.sin(pitch), d = half > 0 ? 20 : dist;
        Three.Camera c = half > 0 ? orth : persp;
        c.getPosition().set(cx + Math.sin(yaw) * cp * d, cy + sp * d, cz + Math.cos(yaw) * cp * d);
        c.getUp().set(Math.sin(roll) * Math.cos(yaw), Math.cos(roll), -Math.sin(roll) * Math.sin(yaw));
        c.lookAt(cx, cy, cz);
        double as = Gfx.aspect();
        if (half > 0) Three.orthoSize(orth, half, half / as);
        else {
            persp.setAspect(as);
            persp.setFov(fov > 0 ? fov : as < 1 ? 52 : 30);
            persp.updateProjectionMatrix();
        }
        CarModel.envSky();
        Gfx.renderer.render(scene, c);
        if (info.isEmpty()) {
            info = Three.objStats(car.group);
            String[] s = Str.split(info, ',');
            Team t = Team.ALL[team];
            $("cvInfo").setTextContent(t.name + " #" + t.nums[num] + "　三角形 " + s[0] + "　網格 " + s[1]);
        }
    }
}
