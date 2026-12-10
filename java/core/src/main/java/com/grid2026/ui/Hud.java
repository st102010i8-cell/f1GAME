package com.grid2026.ui;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.utils.Disposable;
import com.grid2026.car.Car;
import com.grid2026.util.Version;

/**
 * 抬頭顯示（HUD）：左下角版本號、下方中央車速與檔位、轉速條，以及觸控按鈕。
 *
 * <p>第 1 階段只用 libGDX 內建的英數字型（不必下載中文字型），所以畫面上只有數字與英文。
 * 版面單位 u = 短邊 / 360，手機、平板、桌面的比例都一樣。</p>
 */
public final class Hud implements Disposable {
    private final BitmapFont font;
    private final GlyphLayout gl = new GlyphLayout();
    private float w, h, u;
    private static final Color RPM_HI = new Color(1f, 0.25f, 0.2f, 1f);
    private static final Color RPM_OK = new Color(0.2f, 0.9f, 0.45f, 1f);
    private static final Color REV = new Color(1f, 0.6f, 0.2f, 1f);

    public Hud() {
        font = new BitmapFont();
        font.getRegion().getTexture().setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
        font.setUseIntegerPositions(false);
    }

    public void layout(float width, float height) {
        w = width;
        h = height;
        u = Math.min(width, height) / 360f;
    }

    /** 觸控按鈕下排的空隙（左轉向鍵右緣 ~ 煞車左緣）；沒有觸控時為整個寬度。 */
    private float gapL = 0, gapR = Float.MAX_VALUE;

    /** 由遊戲主類別在 layout 後告訴 HUD 觸控按鈕佔掉哪些位置。 */
    public void setTouchGap(float left, float right) {
        gapL = left;
        gapR = right;
    }

    /**
     * 面板底邊的 y：平常在畫面下方中央；若顯示觸控按鈕而且中間的空隙放不下面板
     * （例如手機直拿、iPad 按鈕較大），就移到畫面上方，避免蓋住按鈕。
     */
    private float panelY(boolean touchVisible) {
        float pw = 120 * u, m = 8 * u;
        boolean fits = w / 2 - pw / 2 >= gapL + m && w / 2 + pw / 2 <= gapR - m;
        return touchVisible && !fits ? h - 50 * u - 70 * u : 14 * u;
    }

    /** 背景面板與轉速條（ShapeRenderer 已 begin(Filled)）。 */

    public void drawShapes(ShapeRenderer sr, Car car, boolean touchVisible) {
        float cx = w / 2, by = panelY(touchVisible);
        float pw = 120 * u, ph = 50 * u;
        sr.setColor(0.04f, 0.06f, 0.09f, 0.55f);
        sr.rect(cx - pw / 2, by, pw, ph);
        // 轉速條：4000 → 12000 rpm
        float f = Math.max(0, Math.min(1, (car.rpm - 4000) / 8000f));
        sr.setColor(0.25f, 0.28f, 0.32f, 0.9f);
        sr.rect(cx - pw / 2 + 6 * u, by + ph - 8 * u, pw - 12 * u, 4 * u);
        sr.setColor(f > 0.92f ? RPM_HI : RPM_OK);
        sr.rect(cx - pw / 2 + 6 * u, by + ph - 8 * u, (pw - 12 * u) * f, 4 * u);
    }

    /** 文字（SpriteBatch 已 begin）。 */
    public void drawText(SpriteBatch batch, Car car, boolean touchVisible) {
        float cx = w / 2, by = panelY(touchVisible);
        int kmh = Math.round(Math.abs(car.v) * 3.6f);
        font.setColor(Color.WHITE);
        font.getData().setScale(2.0f * u);
        String sp = Integer.toString(kmh);
        gl.setText(font, sp);
        font.draw(batch, sp, cx - 14 * u - gl.width, by + 36 * u);
        font.getData().setScale(0.85f * u);
        font.setColor(0.75f, 0.8f, 0.86f, 1f);
        font.draw(batch, "km/h", cx - 10 * u, by + 18 * u);
        font.getData().setScale(1.5f * u);
        font.setColor(car.v < -0.1f ? REV : Color.WHITE);
        font.draw(batch, car.v < -0.1f ? "R" : Integer.toString(car.gear), cx + 30 * u, by + 36 * u);
        // 左下角版本號
        font.getData().setScale(Math.max(1f, 0.8f * u));
        font.setColor(1f, 1f, 1f, 0.75f);
        font.draw(batch, Version.label(), 8 * u, 8 * u + font.getCapHeight());
    }

    @Override
    public void dispose() {
        font.dispose();
    }
}
