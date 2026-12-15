package com.grid2026.ui;

import com.grid2026.track.TrackDef;

/**
 * 選賽道畫面的 3D 空拍預覽（原 js/track-preview.js）。
 * 暫時版本：選了賽道就直接建好場景，鏡頭繞著整條賽道轉。
 */
public final class TrackPreview {
    private TrackPreview() {
    }

    public static boolean on;
    public static int want = -1;
    public static double calm;

    static boolean idle() {
        return true;
    }

    static double outlineCap(TrackDef def) {
        return 1;
    }

    static void request(boolean force) {
        Game.ensureTrack();
    }

    static void prepare() {
        want = com.grid2026.race.Options.track;
    }

    static void enter() {
        on = true;
        want = com.grid2026.race.Options.track;
        Game.ensureTrack();
        Menus.olFull();
    }

    static void leave(boolean race) {
        on = false;
    }

    static boolean descend(double d) {
        return false;
    }

    public static boolean steady() {
        return false;
    }

    /** 選賽道畫面有自己的空拍畫面要畫（暫時版本沒有，用一般的環繞鏡頭）。 */
    public static boolean active() {
        return false;
    }

    public static void tick(double dt) {
    }

    public static void draw() {
    }

    public static void frost(double now) {
    }
}
