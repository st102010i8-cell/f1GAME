package com.grid2026.race;

import com.badlogic.gdx.graphics.g3d.Model;
import com.badlogic.gdx.graphics.g3d.ModelInstance;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.Disposable;
import com.grid2026.track.Track;
import com.grid2026.track.TrackMeshBuilder;
import com.grid2026.track.TrackTextures;
import com.grid2026.track.TrackTheme;
import com.grid2026.util.GameShader;
import com.grid2026.util.MathUtil;

/**
 * 一條賽道的 3D 場景：賽道網格、天空球，以及場景光照與霧。
 *
 * <p>光照數值照原版 js/renderer.js：</p>
 * <ul>
 *   <li>半球光：天空 0xdfe9f2、地面 0x3b4a2c，強度 0.85</li>
 *   <li>太陽：0xfff1dc × 1.15，從 (-400, 600, 300) 方向照下</li>
 *   <li>補光：0xcfe0ff × 0.45，從 (300, 250, -400)</li>
 *   <li>霧：主題霧色，near = max(500, 半徑 × 0.6)、far = 半徑 × 2 + 2400（原版 track-scene.js）</li>
 * </ul>
 */
public final class TrackScene implements Disposable {
    public final Track track;
    public final TrackTextures textures;
    public final TrackMeshBuilder builder;
    public final GameShader.Lighting lighting = new GameShader.Lighting();
    public final Array<ModelInstance> instances = new Array<>();
    private final Array<Model> models = new Array<>();
    public ModelInstance sky;

    public TrackScene(Track track) {
        this.track = track;
        this.textures = new TrackTextures(track.def.theme);
        this.builder = new TrackMeshBuilder(track, textures);
        TrackTheme th = track.def.theme;
        GameShader.Lighting.setHex(lighting.hemiSky, 0xdfe9f2, 0.85f);
        GameShader.Lighting.setHex(lighting.hemiGround, 0x3b4a2c, 0.85f);
        GameShader.Lighting.setHex(lighting.sunColor, 0xfff1dc, 1.15f);
        lighting.sunDir.set(-400, 600, 300).nor();
        GameShader.Lighting.setHex(lighting.fillColor, 0xcfe0ff, 0.45f);
        lighting.fillDir.set(300, 250, -400).nor();
        lighting.fogColor.set(MathUtil.r(th.fog), MathUtil.g(th.fog), MathUtil.b(th.fog));
        lighting.skyTop.set(th.skyTop[0], th.skyTop[1], th.skyTop[2]);
        lighting.skyHorizon.set(th.skyHorizon[0], th.skyHorizon[1], th.skyHorizon[2]);
    }

    /** 網格都產生完之後呼叫：建立 ModelInstance，設定霧的距離。 */
    public void finish() {
        for (Model m : builder.models) {
            models.add(m);
            instances.add(new ModelInstance(m));
        }
        if (builder.skyModel != null) {
            models.add(builder.skyModel);
            sky = new ModelInstance(builder.skyModel);
            sky.transform.setToTranslation(track.cx, track.havg, track.cz);
        }
        lighting.fogNear = Math.max(500, track.radius * 0.6f);
        lighting.fogFar = track.radius * 2 + 2400;
    }

    @Override
    public void dispose() {
        for (Model m : models) m.dispose();
        models.clear();
        instances.clear();
        textures.dispose();
    }
}
