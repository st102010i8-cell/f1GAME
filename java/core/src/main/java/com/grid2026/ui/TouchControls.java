package com.grid2026.ui;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.math.MathUtils;

/**
 * 觸控操作：畫面分成四個區域，多指同時按也可以（iPhone、iPad Safari 都測過多點觸控）。
 *
 * <pre>
 *  ┌──────────────┬──────────────┬────────────┬────────────┐
 *  │   左轉區      │   右轉區      │   煞車區    │   油門區    │
 *  │  （左 1/4）   │  （左 2/4）   │            │  （最右）   │
 *  │   [ ◀ ]      │   [ ▶ ]      │  [ 煞車 ]   │  [ 油門 ]   │
 *  └──────────────┴──────────────┴────────────┴────────────┘
 * </pre>
 * <p>整個區域都算按鈕（不只畫出來的圓），拇指不用精準對準；按鈕畫在下方，按住時變亮。
 * 右上角的小按鈕把車放回賽道中央。對應原版的「按鈕」轉向模式（tLeft / tRight）與油門、煞車踏板。</p>
 */
public final class TouchControls {
    public float throttle, brake, left, right;
    /** 是否顯示（觸控裝置一開始就顯示；鍵盤一按就隱藏，再碰螢幕又出現）。 */
    public boolean visible;
    private boolean resetHeld, resetEdge;

    private float w, h, u;
    /** 重置按鈕的位置與半徑。 */
    private float rx, ry, rr;
    /** 下排按鈕的幾何（layout 時算好，畫圖與判定共用同一組數字）。 */
    private float bu, r, by, lx, rxx, gx, gw, gh, bx, bw, bh, padY;
    /** 觸控分區界線：x < b1 左轉、< b2 右轉、< b3 煞車、其餘油門。 */
    private float b1, b2, b3;

    /** 下排（轉向 + 踏板）在 u=1 時需要的總寬度，用來在直向畫面縮小按鈕。 */
    private static final float ROW_UNITS = 440f;

    /**
     * 畫面尺寸改變時重新排版。u = 版面單位（短邊 / 360）。
     * 手機直拿時寬度只有 360u，放不下整排按鈕，所以下排改用 bu = u × 縮放比例。
     */
    public void layout(float width, float height) {
        w = width;
        h = height;
        u = Math.min(width, height) / 360f;
        rr = 18 * u;
        rx = width - 30 * u;
        ry = height - 30 * u;
        bu = u * Math.min(1f, width / (ROW_UNITS * u));
        r = 42 * bu;
        by = 72 * bu;
        lx = 70 * bu;
        rxx = lx + 2.4f * r + 10 * bu;
        gw = 64 * bu;
        gh = 130 * bu;
        gx = width - 58 * bu;
        bw = 92 * bu;
        bh = 64 * bu;
        bx = gx - gw / 2 - 18 * bu - bw;
        padY = 24 * bu;
        // 分區界線取在相鄰兩個按鈕的中間，畫在哪裡就按得到哪裡
        b1 = (lx + rxx) / 2;
        b2 = (rxx + r + bx) / 2;
        b3 = (bx + bw + gx - gw / 2) / 2;
    }

    /** 下排左邊轉向鍵的右緣（給 HUD 判斷速度面板放不放得下）。 */
    public float steerRightEdge() {
        return rxx + r;
    }

    /** 下排踏板（煞車）的左緣。 */
    public float pedalLeftEdge() {
        return bx;
    }

    /** 每個物理步輪詢所有手指（螢幕座標 y 向下）。 */
    public void poll() {
        throttle = brake = left = right = 0;
        boolean resetNow = false;
        boolean any = false;
        for (int p = 0; p < 10; p++) {
            if (!Gdx.input.isTouched(p)) continue;
            any = true;
            float x = Gdx.input.getX(p), yUp = h - Gdx.input.getY(p);
            float dx = x - rx, dy = yUp - ry;
            if (dx * dx + dy * dy < (rr * 1.6f) * (rr * 1.6f)) { resetNow = true; continue; }
            if (x < b1) left = 1;
            else if (x < b2) right = 1;
            else if (x < b3) brake = 1;
            else throttle = 1;
        }
        if (any) visible = true;
        resetEdge = resetNow && !resetHeld;
        resetHeld = resetNow;
    }

    public boolean resetPressed() {
        boolean e = resetEdge;
        resetEdge = false;
        return e;
    }

    private static final Color BG = new Color(0.05f, 0.07f, 0.1f, 0.38f);
    private static final Color BG_ON = new Color(1f, 1f, 1f, 0.35f);
    private static final Color FG = new Color(1f, 1f, 1f, 0.85f);
    private static final Color GAS = new Color(0.18f, 0.88f, 0.42f, 0.9f);
    private static final Color BRK = new Color(1f, 0.23f, 0.19f, 0.9f);

    /** 畫按鈕（ShapeRenderer 已用螢幕座標 begin(Filled)）。 */
    public void draw(ShapeRenderer sr) {
        if (!visible) return;
        // 轉向
        circle(sr, lx, by, r, left > 0);
        circle(sr, rxx, by, r, right > 0);
        sr.setColor(FG);
        float a = r * 0.42f;
        sr.triangle(lx - a, by, lx + a * 0.6f, by + a, lx + a * 0.6f, by - a);
        sr.triangle(rxx + a, by, rxx - a * 0.6f, by + a, rxx - a * 0.6f, by - a);
        // 踏板：油門在最右（直立長條），煞車在左邊（寬）
        sr.setColor(throttle > 0 ? BG_ON : BG);
        sr.rect(gx - gw / 2, padY, gw, gh);
        sr.setColor(GAS);
        sr.rect(gx - gw / 2 + 8 * bu, 32 * bu, gw - 16 * bu, 10 * bu);
        for (int k = 0; k < 3; k++) sr.rect(gx - gw / 2 + 14 * bu, (58 + k * 26) * bu, gw - 28 * bu, 6 * bu);
        sr.setColor(brake > 0 ? BG_ON : BG);
        sr.rect(bx, padY, bw, bh);
        sr.setColor(BRK);
        sr.rect(bx + 8 * bu, 32 * bu, bw - 16 * bu, 10 * bu);
        for (int k = 0; k < 2; k++) sr.rect(bx + 16 * bu, (54 + k * 14) * bu, bw - 32 * bu, 6 * bu);
        // 重置
        sr.setColor(resetHeld ? BG_ON : BG);
        sr.circle(rx, ry, rr, 24);
        // 繞一圈的箭頭（↻）：用短線段組成圓弧，再加一個三角形箭頭
        sr.setColor(FG);
        float ar = rr * 0.52f, lw = 3.2f * u;
        int seg = 14;
        for (int k = 0; k < seg; k++) {
            float a0 = 60 + 260f * k / seg, a1 = 60 + 260f * (k + 1) / seg;
            sr.rectLine(rx + MathUtils.cosDeg(a0) * ar, ry + MathUtils.sinDeg(a0) * ar,
                    rx + MathUtils.cosDeg(a1) * ar, ry + MathUtils.sinDeg(a1) * ar, lw);
        }
        float ax = rx + MathUtils.cosDeg(60) * ar, ay = ry + MathUtils.sinDeg(60) * ar;
        sr.triangle(ax - 6 * u, ay + 5 * u, ax + 6 * u, ay + 2 * u, ax - 2 * u, ay - 7 * u);
    }

    private void circle(ShapeRenderer sr, float x, float y, float r, boolean on) {
        sr.setColor(on ? BG_ON : BG);
        sr.circle(x, y, r, 40);
    }
}
