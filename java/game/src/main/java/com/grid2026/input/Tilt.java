package com.grid2026.input;

import com.grid2026.bridge.Dom;
import com.grid2026.bridge.Js;
import com.grid2026.bridge.Motion;
import com.grid2026.save.Settings;
import com.grid2026.ui.Game;
import com.grid2026.ui.SettingsView;

/**
 * 傾斜轉向：把手機當方向盤轉。觸控轉向模式選「傾斜手機」（steerMode = tilt）時使用。
 *
 * <ul>
 *   <li>角度 = 重力在螢幕平面上的方向，所以手機拿直一點或躺平一點都一樣；快要平放時這個方向不準，改看左右哪一邊低。</li>
 *   <li>沒有感測器、玩家不同意、或還沒收到資料時，畫面上的方向盤照「左右滑動」用，不會沒辦法轉向。</li>
 *   <li>開車時螢幕自己轉了方向（轉太多）：先暫停，不讓方向盤突然跳到另一邊。</li>
 * </ul>
 */
public final class Tilt {
    private Tilt() {
    }

    /** 同意的狀態：""（還沒問）、granted、denied、prompt、none。 */
    private static String perm = "";
    private static boolean asking;
    private static int lastScreen = -1;
    /** 開車時選了傾斜卻收不到資料的秒數；-1 = 已經提示過。 */
    private static double wait;

    /** 玩家選了傾斜轉向。 */
    public static boolean selected() {
        return "tilt".equals(Settings.a("steerMode"));
    }

    /** 選了傾斜轉向，而且收得到資料。 */
    public static boolean live() {
        return selected() && !Double.isNaN(Motion.beta());
    }

    static void install() {
        // iPhone 每次重開網頁都要再同意一次，而且只能在點擊時問：玩家在選單裡點第一下時問
        Dom.onCapture(Dom.window(), "click touchend", e -> {
            if (selected() && !"granted".equals(perm) && !"denied".equals(perm) && !"none".equals(perm)) ask();
        }, true);
    }

    /** 換了轉向模式（或開機時）：開始或停止收資料。 */
    static void sync() {
        boolean on = selected();
        Motion.listen(on);
        lastScreen = -1;
        wait = 0;
        if (on && !"granted".equals(perm)) ask();
    }

    private static void ask() {
        if (asking) return;
        asking = true;
        Motion.ask(s -> {
            asking = false;
            boolean ch = !s.equals(perm);
            perm = s;
            if (ch && selected() && SettingsView.isOpen()) SettingsView.render();
        });
    }

    /** 設定畫面的說明：現在能不能用。 */
    public static String status() {
        if (live()) {
            long a = Math.round(angle() - zero());
            return "現在：" + (a == 0 ? "正中" : (a > 0 ? "右 " : "左 ") + Math.abs(a) + "°");
        }
        if ("denied".equals(perm)) return "你沒有允許使用動作感測，所以先用左右滑動。要改的話，把這個網頁（或主畫面的 App）完全關掉再打開，跳出詢問時按「允許」。";
        if ("none".equals(perm)) return "這個瀏覽器不能用傾斜，先用左右滑動。";
        if ("prompt".equals(perm)) return "點一下畫面，跳出詢問時按「允許」。";
        return "還沒收到傾斜資料；這台裝置沒有感測器時會用左右滑動。";
    }

    /** 轉到底要傾斜幾度。 */
    public static double range() {
        double v = Settings.an("tiltMax");
        return v >= 10 && v <= 80 ? v : 35;
    }

    /** 玩家設的正中角度（度；0 = 手機水平）。 */
    public static double zero() {
        double v = Settings.an("tiltZero");
        return Double.isNaN(v) ? 0 : v;
    }

    /** 把現在的角度當成正中；差太多（超過 45 度）多半是手機放著或拿反，不接受。 */
    public static boolean center() {
        if (!live()) return false;
        double a = angle();
        if (Math.abs(a) > 45) return false;
        Settings.setA("tiltZero", Math.round(a * 10) / 10.0);
        return true;
    }

    /** 手機像方向盤一樣轉了幾度：順時針（右轉）是正的，水平是 0。 */
    public static double angle() {
        return angle(Motion.beta(), Motion.gamma(), Motion.screenAngle());
    }

    static double angle(double beta, double gamma, int screen) {
        double b = Math.toRadians(beta), g = Math.toRadians(gamma), s = Math.toRadians(screen);
        // 「上」在手機座標裡的方向（x 往手機右邊、y 往手機頂端、z 往螢幕外），再換成畫面的右與上
        double ux = -Math.cos(b) * Math.sin(g), uy = Math.sin(b);
        double sx = ux * Math.cos(s) - uy * Math.sin(s), sy = ux * Math.sin(s) + uy * Math.cos(s);
        double m = Math.sqrt(sx * sx + sy * sy); // 1 = 螢幕直立、0 = 平放
        double wheel = Math.atan2(-sx, sy), side = Math.asin(Math.max(-1, Math.min(1, -sx)));
        double k = Math.max(0, Math.min(1, (m - 0.25) / 0.25)); // 螢幕離平放不到約 15 度只看左右、超過 30 度只看轉動
        return Math.toDegrees(side + (wheel - side) * k);
    }

    /** 車子可能在跑：比賽中或暖胎圈，而且沒有暫停。 */
    private static boolean moving() {
        return Game.driving() || Game.inRace() && !Game.paused() && Game.session.formOn();
    }

    /** 每格：方向盤的目標（-1 左到底、1 右到底）；現在不是用傾斜轉向時傳回 NaN。 */
    static double tick(double dt) {
        if (!selected()) return Double.NaN;
        if (!live()) {
            if (wait >= 0 && Game.touchOn() && (wait += dt) > 2) {
                wait = -1;
                Game.toast("收不到手機的傾斜，先用左右滑動轉向", 5);
            }
            return Double.NaN;
        }
        int sc = Motion.screenAngle();
        if (lastScreen >= 0 && sc != lastScreen && moving()) {
            Js.timeout(() -> {
                if (!moving()) return;
                Game.pause(true);
                Game.toast("螢幕轉向了，先幫你暫停", 4);
            }, 0);
        }
        lastScreen = sc;
        double v = (angle() - zero()) / range();
        return v < -1 ? -1 : v > 1 ? 1 : v;
    }
}
