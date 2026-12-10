package com.grid2026.util;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.TextureData;
import com.badlogic.gdx.utils.BufferUtils;
import java.nio.ByteBuffer;
import java.util.Random;

/**
 * 用程式畫出貼圖（取代原版用 HTML canvas 畫的 canvasTex / noise）。
 *
 * <p>在 float 緩衝區裡做 alpha 混色（和 canvas 的 source-over 一樣），畫完再轉成 libGDX {@link Texture}。
 * 不讀任何圖檔，所以網頁版不需要額外下載貼圖。用固定亂數種子，每次產生的圖都一樣。</p>
 */
public final class TexturePainter {
    public final int w, h;
    private final float[] r, g, b, a;
    private final Random rnd;

    public TexturePainter(int w, int h, long seed) {
        this.w = w;
        this.h = h;
        r = new float[w * h];
        g = new float[w * h];
        b = new float[w * h];
        a = new float[w * h];
        rnd = new Random(seed);
    }

    public float random() {
        return rnd.nextFloat();
    }

    /** 整張填滿（不透明）。 */
    public void fill(int hex) {
        float cr = MathUtil.r(hex), cg = MathUtil.g(hex), cb = MathUtil.b(hex);
        for (int i = 0; i < w * h; i++) {
            r[i] = cr; g[i] = cg; b[i] = cb; a[i] = 1;
        }
    }

    /** 整張清成全透明。 */
    public void clear() {
        for (int i = 0; i < w * h; i++) {
            r[i] = 0; g[i] = 0; b[i] = 0; a[i] = 0;
        }
    }

    /** 混一個像素（source-over）。 */
    public void blend(int x, int y, float cr, float cg, float cb, float ca) {
        if (x < 0 || y < 0 || x >= w || y >= h || ca <= 0) return;
        int i = y * w + x;
        float oa = a[i], na = ca + oa * (1 - ca);
        if (na <= 0) return;
        r[i] = (cr * ca + r[i] * oa * (1 - ca)) / na;
        g[i] = (cg * ca + g[i] * oa * (1 - ca)) / na;
        b[i] = (cb * ca + b[i] * oa * (1 - ca)) / na;
        a[i] = na;
    }

    /** 填一個矩形（x、y 可為小數，取整）。 */
    public void fillRect(float x, float y, float rw, float rh, int hex, float alpha) {
        float cr = MathUtil.r(hex), cg = MathUtil.g(hex), cb = MathUtil.b(hex);
        int x0 = Math.round(x), y0 = Math.round(y), x1 = Math.round(x + rw), y1 = Math.round(y + rh);
        if (x1 == x0) x1++;
        if (y1 == y0) y1++;
        for (int yy = y0; yy < y1; yy++)
            for (int xx = x0; xx < x1; xx++) blend(xx, yy, cr, cg, cb, alpha);
    }

    /** 填一個旋轉的橢圓。 */
    public void fillEllipse(float cx, float cy, float rx, float ry, float rot, int hex, float alpha) {
        float cr = MathUtil.r(hex), cg = MathUtil.g(hex), cb = MathUtil.b(hex);
        float c = (float) Math.cos(rot), s = (float) Math.sin(rot);
        int m = (int) Math.ceil(Math.max(rx, ry));
        for (int yy = (int) cy - m; yy <= (int) cy + m; yy++) {
            for (int xx = (int) cx - m; xx <= (int) cx + m; xx++) {
                float dx = xx + 0.5f - cx, dy = yy + 0.5f - cy;
                float u = (dx * c + dy * s) / rx, v = (-dx * s + dy * c) / ry;
                if (u * u + v * v <= 1) blend(xx, yy, cr, cg, cb, alpha);
            }
        }
    }

    /**
     * 雜訊（原版 noise）：底色 base 上隨機撒 n 個 1～3 像素的小方塊，
     * 每塊是白色或黑色，透明度 = |亂數 - 0.5| × spread。
     */
    public void noise(int base, float spread, int n) {
        fill(base);
        for (int i = 0; i < n; i++) {
            float v = (random() - 0.5f) * spread;
            int col = v > 0 ? 0xffffff : 0x000000;
            fillRect(random() * w, random() * h, 1 + random() * 2, 1 + random() * 2, col, Math.abs(v));
        }
    }

    /** 垂直（沿 v 方向）的 alpha 漸層，stops = {位置, alpha, 位置, alpha, …}，顏色固定。 */
    public void verticalAlphaGradient(int hex, float[] stops) {
        float cr = MathUtil.r(hex), cg = MathUtil.g(hex), cb = MathUtil.b(hex);
        for (int y = 0; y < h; y++) {
            float t = (y + 0.5f) / h, al = stops[1];
            for (int k = 0; k + 3 < stops.length; k += 2) {
                if (t >= stops[k] && t <= stops[k + 2]) {
                    al = MathUtil.lerp(stops[k + 1], stops[k + 3], (t - stops[k]) / (stops[k + 2] - stops[k]));
                    break;
                }
            }
            if (t > stops[stops.length - 2]) al = stops[stops.length - 1];
            for (int x = 0; x < w; x++) {
                int i = y * w + x;
                r[i] = cr; g[i] = cg; b[i] = cb; a[i] = al;
            }
        }
    }

    /** 轉成 RGBA 位元組（每像素 4 bytes），直接給 GPU。 */
    public ByteBuffer toBytes() {
        ByteBuffer buf = BufferUtils.newByteBuffer(w * h * 4);
        for (int i = 0; i < w * h; i++) {
            buf.put((byte) Math.round(MathUtil.clamp(r[i], 0, 1) * 255));
            buf.put((byte) Math.round(MathUtil.clamp(g[i], 0, 1) * 255));
            buf.put((byte) Math.round(MathUtil.clamp(b[i], 0, 1) * 255));
            buf.put((byte) Math.round(MathUtil.clamp(a[i], 0, 1) * 255));
        }
        buf.flip();
        return buf;
    }

    /**
     * 轉成可重複貼的貼圖（有 mipmap 與非等向過濾，遠處的柏油路不會閃爍）。
     *
     * <p>不經過 Pixmap：網頁版的 Pixmap 背後是 HTML canvas，逐點 drawPixel 一張 512×512 要十幾秒；
     * 這裡把整張像素一次用 glTexImage2D 上傳，再由 GPU 產生 mipmap（尺寸都是 2 的次方）。</p>
     */
    public Texture toTexture(boolean repeat) {
        Texture t = new Texture(new RawData(w, h, toBytes()));
        t.setFilter(Texture.TextureFilter.MipMapLinearLinear, Texture.TextureFilter.Linear);
        if (repeat) t.setWrap(Texture.TextureWrap.Repeat, Texture.TextureWrap.Repeat);
        try {
            t.setAnisotropicFilter(8f);
        } catch (Throwable ignored) {
            // 部分瀏覽器沒有非等向過濾擴充，沒有也沒關係
        }
        return t;
    }

    /** 自訂的貼圖資料：上傳 RGBA 位元組並產生 mipmap。 */
    private static final class RawData implements TextureData {
        private final int w, h;
        private ByteBuffer data;

        RawData(int w, int h, ByteBuffer data) {
            this.w = w;
            this.h = h;
            this.data = data;
        }

        @Override public TextureDataType getType() { return TextureDataType.Custom; }
        @Override public boolean isPrepared() { return true; }
        @Override public void prepare() {}
        @Override public Pixmap consumePixmap() { throw new UnsupportedOperationException(); }
        @Override public boolean disposePixmap() { return false; }

        @Override
        public void consumeCustomData(int target) {
            Gdx.gl.glPixelStorei(GL20.GL_UNPACK_ALIGNMENT, 1);
            Gdx.gl.glTexImage2D(target, 0, GL20.GL_RGBA, w, h, 0, GL20.GL_RGBA, GL20.GL_UNSIGNED_BYTE, data);
            Gdx.gl.glGenerateMipmap(target);
            data = null; // 已在 GPU 上；網頁版不支援 context 遺失後重建，這裡也不保留
        }

        @Override public int getWidth() { return w; }
        @Override public int getHeight() { return h; }
        @Override public Pixmap.Format getFormat() { return Pixmap.Format.RGBA8888; }
        @Override public boolean useMipMaps() { return true; }
        @Override public boolean isManaged() { return false; }
    }
}
