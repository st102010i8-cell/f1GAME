package com.grid2026.track;

import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.utils.Disposable;
import com.grid2026.util.TexturePainter;

/**
 * 賽道用的程式產生貼圖：柏油、路緣石、草地、緩衝區、橡膠痕。
 *
 * <p>每一張的畫法都照原版 js/renderer.js 與 js/track-scene.js 的 canvasTex（尺寸、底色、雜訊數量、透明度）。</p>
 */
public final class TrackTextures implements Disposable {
    public Texture asphalt, kerb, ground, runoff, rubber;

    /** 產生全部貼圖的步驟數（載入進度用）。 */
    public static final int STEPS = 3;

    private final TrackTheme theme;

    public TrackTextures(TrackTheme theme) {
        this.theme = theme;
    }

    /** 分步驟產生（每步一張或幾張），讓載入畫面能更新。 */
    public void buildStep(int step) {
        switch (step) {
            case 0: {
                // texAsphalt：512×512，底色 #373b41，雜訊 0.2 × 52000，加 26 個 5% 透明的深淺色斑
                TexturePainter p = new TexturePainter(512, 512, 1001);
                p.noise(0x373b41, 0.2f, 52000);
                for (int k = 0; k < 26; k++) {
                    p.fillEllipse(p.random() * 512, p.random() * 512, 30 + p.random() * 70, 14 + p.random() * 30,
                            p.random() * 3, k % 2 == 1 ? 0x000000 : 0x9aa0a6, 0.05f);
                }
                asphalt = p.toTexture(true);
                break;
            }
            case 1: {
                // texKerb：64×16，白 #e8e8e8，左半紅 #d4282c（沿賽道每 3 m 一組紅白）
                TexturePainter k = new TexturePainter(64, 16, 1002);
                k.fill(0xe8e8e8);
                k.fillRect(0, 0, 32, 16, 0xd4282c, 1);
                kerb = k.toTexture(true);
                // texRubber：8×64 的黑色透明漸層（兩條輪胎痕）
                TexturePainter r = new TexturePainter(8, 64, 1003);
                r.verticalAlphaGradient(0x000000, new float[] {0f, 0f, 0.3f, 0.34f, 0.5f, 0.2f, 0.7f, 0.34f, 1f, 0f});
                rubber = r.toTexture(true);
                break;
            }
            default: {
                // 草地：256×256，主題底色，雜訊 0.18 × 12000，每 32 像素一條 7% 深淺相間的割草紋
                TexturePainter g = new TexturePainter(256, 256, 1004);
                g.noise(theme.ground, 0.18f, 12000);
                for (int i = 0; i < 256; i += 32) g.fillRect(i, 0, 32, 256, (i % 64) != 0 ? 0xffffff : 0x000000, 0.07f);
                ground = g.toTexture(true);
                // 緩衝區：256×256，主題 run 色，雜訊 0.09 × 9000
                TexturePainter q = new TexturePainter(256, 256, 1005);
                q.noise(theme.run, 0.09f, 9000);
                runoff = q.toTexture(true);
                break;
            }
        }
    }

    @Override
    public void dispose() {
        Texture[] all = {asphalt, kerb, ground, runoff, rubber};
        for (Texture t : all) if (t != null) t.dispose();
    }
}
