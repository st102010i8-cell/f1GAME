package com.grid2026.ui;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.utils.Disposable;
import com.grid2026.util.Version;

/**
 * 遊戲內的載入畫面（桌面版看得到；網頁版上面另外蓋著 HTML 的載入畫面，可以顯示中文）。
 * 深色背景、標題「GRID 2026」、進度條與百分比、左下角版本號。
 */
public final class LoadingView implements Disposable {
    private final BitmapFont font = new BitmapFont();
    private final GlyphLayout gl = new GlyphLayout();

    public void draw(ShapeRenderer sr, SpriteBatch batch, float w, float h, float progress) {
        float u = Math.min(w, h) / 360f;
        sr.begin(ShapeRenderer.ShapeType.Filled);
        sr.setColor(0.043f, 0.055f, 0.075f, 1f);
        sr.rect(0, 0, w, h);
        float bw = Math.min(w * 0.6f, 320 * u), bh = 6 * u, bx = (w - bw) / 2, by = h * 0.42f;
        sr.setColor(0.16f, 0.19f, 0.23f, 1f);
        sr.rect(bx, by, bw, bh);
        sr.setColor(0.886f, 0.157f, 0.157f, 1f);
        sr.rect(bx, by, bw * Math.max(0, Math.min(1, progress)), bh);
        sr.end();
        batch.begin();
        font.getData().setScale(2.4f * u);
        font.setColor(Color.WHITE);
        gl.setText(font, "GRID 2026");
        font.draw(batch, "GRID 2026", (w - gl.width) / 2, by + 60 * u);
        font.getData().setScale(1.0f * u);
        font.setColor(0.7f, 0.75f, 0.8f, 1f);
        String pct = "LOADING  " + Math.round(progress * 100) + "%";
        gl.setText(font, pct);
        font.draw(batch, pct, (w - gl.width) / 2, by - 12 * u);
        font.getData().setScale(Math.max(1f, 0.8f * u));
        font.setColor(1f, 1f, 1f, 0.75f);
        font.draw(batch, Version.label(), 8 * u, 8 * u + font.getCapHeight());
        batch.end();
    }

    @Override
    public void dispose() {
        font.dispose();
    }
}
