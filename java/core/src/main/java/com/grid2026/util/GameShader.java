package com.grid2026.util;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Camera;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g3d.Renderable;
import com.badlogic.gdx.graphics.g3d.Shader;
import com.badlogic.gdx.graphics.g3d.attributes.BlendingAttribute;
import com.badlogic.gdx.graphics.g3d.attributes.ColorAttribute;
import com.badlogic.gdx.graphics.g3d.attributes.DepthTestAttribute;
import com.badlogic.gdx.graphics.g3d.attributes.IntAttribute;
import com.badlogic.gdx.graphics.g3d.attributes.TextureAttribute;
import com.badlogic.gdx.graphics.g3d.utils.RenderContext;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import com.badlogic.gdx.math.Matrix3;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.utils.GdxRuntimeException;

/**
 * 全遊戲共用的 3D 著色器（取代 libGDX 預設的 DefaultShader）。
 *
 * <p>為了讓畫面盡量接近原版（Three.js r128），這裡照原版的算法上色：</p>
 * <ul>
 *   <li>逐頂點 Lambert 光照：半球光（天空色／地面色）+ 太陽 + 補光，數值與原版 renderer.js 相同。</li>
 *   <li>貼圖是 sRGB，取樣後先轉成線性再乘光照，最後轉回 sRGB 輸出（原版 outputEncoding = sRGBEncoding）。</li>
 *   <li>霧在轉回 sRGB 之後才混合，線性霧（near～far），也和原版的計算順序一樣。</li>
 *   <li>雙面材質的背面用反向法線計算光照（同原版 DoubleSide 的 Lambert）。</li>
 *   <li>天空球（{@link ShadeAttribute#SKY}）：依高度在地平線色與天頂色之間 smoothstep 漸層。</li>
 * </ul>
 *
 * <p>只用 GLSL ES 1.00，WebGL 1（iPhone／iPad Safari）與桌面 OpenGL 都能跑。</p>
 */
public final class GameShader implements Shader {

    /** 場景光照與霧的參數（由賽道場景設定，所有物件共用）。 */
    public static final class Lighting {
        public final Vector3 hemiSky = new Vector3();
        public final Vector3 hemiGround = new Vector3();
        public final Vector3 sunDir = new Vector3(0, 1, 0);
        public final Vector3 sunColor = new Vector3();
        public final Vector3 fillDir = new Vector3(0, 1, 0);
        public final Vector3 fillColor = new Vector3();
        public final Vector3 fogColor = new Vector3(1, 1, 1);
        public float fogNear = 500, fogFar = 2800;
        public final Vector3 skyTop = new Vector3();
        public final Vector3 skyHorizon = new Vector3();

        /** 顏色 0xRRGGBB × 強度，存成線性值（原版 r128 直接把十六進位色當線性值用）。 */
        public static void setHex(Vector3 out, int hex, float intensity) {
            out.set(MathUtil.r(hex) * intensity, MathUtil.g(hex) * intensity, MathUtil.b(hex) * intensity);
        }
    }

    private static final String VERT = ""
            + "attribute vec3 a_position;\n"
            + "attribute vec3 a_normal;\n"
            + "attribute vec2 a_texCoord0;\n"
            + "uniform mat4 u_projViewTrans;\n"
            + "uniform mat4 u_worldTrans;\n"
            + "uniform mat3 u_normalMatrix;\n"
            + "uniform vec3 u_camPos;\n"
            + "uniform vec3 u_hemiSky;\n"
            + "uniform vec3 u_hemiGround;\n"
            + "uniform vec3 u_sunDir;\n"
            + "uniform vec3 u_sunCol;\n"
            + "uniform vec3 u_fillDir;\n"
            + "uniform vec3 u_fillCol;\n"
            + "uniform vec2 u_fog;\n"
            + "varying vec2 v_uv;\n"
            + "varying vec3 v_lightF;\n"
            + "varying vec3 v_lightB;\n"
            + "varying float v_fog;\n"
            + "varying vec3 v_local;\n"
            + "vec3 lightFor(vec3 n){\n"
            + "  return mix(u_hemiGround, u_hemiSky, 0.5 * n.y + 0.5)\n"
            + "       + u_sunCol * max(dot(n, u_sunDir), 0.0)\n"
            + "       + u_fillCol * max(dot(n, u_fillDir), 0.0);\n"
            + "}\n"
            + "void main(){\n"
            + "  vec4 wp = u_worldTrans * vec4(a_position, 1.0);\n"
            + "  vec3 n = normalize(u_normalMatrix * a_normal);\n"
            + "  v_lightF = lightFor(n);\n"
            + "  v_lightB = lightFor(-n);\n"
            + "  v_uv = a_texCoord0;\n"
            + "  v_local = a_position;\n"
            + "  v_fog = clamp((distance(wp.xyz, u_camPos) - u_fog.x) / (u_fog.y - u_fog.x), 0.0, 1.0);\n"
            + "  gl_Position = u_projViewTrans * wp;\n"
            + "}\n";

    private static final String FRAG = ""
            + "#ifdef GL_ES\n"
            + "precision mediump float;\n"
            + "#endif\n"
            + "uniform sampler2D u_tex;\n"
            + "uniform float u_useTex;\n"
            + "uniform vec4 u_diffuse;\n"
            + "uniform float u_mode;\n"
            + "uniform vec3 u_fogCol;\n"
            + "uniform vec3 u_skyTop;\n"
            + "uniform vec3 u_skyHor;\n"
            + "varying vec2 v_uv;\n"
            + "varying vec3 v_lightF;\n"
            + "varying vec3 v_lightB;\n"
            + "varying float v_fog;\n"
            + "varying vec3 v_local;\n"
            // sRGB ↔ 線性（與 Three.js 相同的分段公式）
            + "vec3 toLinear(vec3 c){ return mix(pow(c * 0.9478672986 + vec3(0.0521327014), vec3(2.4)), c * 0.0773993808, vec3(lessThanEqual(c, vec3(0.04045)))); }\n"
            + "vec3 toSRGB(vec3 c){ return mix(pow(c, vec3(0.41666)) * 1.055 - vec3(0.055), c * 12.92, vec3(lessThanEqual(c, vec3(0.0031308)))); }\n"
            + "void main(){\n"
            + "  if (u_mode > 1.5) {\n"
            + "    float h = normalize(v_local).y;\n"
            + "    gl_FragColor = vec4(mix(u_skyHor, u_skyTop, smoothstep(0.0, 0.45, h)), 1.0);\n"
            + "    return;\n"
            + "  }\n"
            + "  vec4 c = u_diffuse;\n"
            + "  if (u_useTex > 0.5) { vec4 t = texture2D(u_tex, v_uv); c *= vec4(toLinear(t.rgb), t.a); }\n"
            + "  vec3 light = gl_FrontFacing ? v_lightF : v_lightB;\n"
            + "  vec3 rgb = u_mode > 0.5 ? c.rgb : c.rgb * light;\n"
            + "  rgb = toSRGB(clamp(rgb, 0.0, 1.0));\n"
            + "  rgb = mix(rgb, u_fogCol, v_fog);\n"
            + "  gl_FragColor = vec4(rgb, c.a);\n"
            + "}\n";

    private ShaderProgram program;
    private Camera camera;
    private RenderContext context;
    private final Lighting lighting;
    private final Matrix3 normalMatrix = new Matrix3();

    public GameShader(Lighting lighting) {
        this.lighting = lighting;
    }

    @Override
    public void init() {
        ShaderProgram.pedantic = false;
        program = new ShaderProgram(VERT, FRAG);
        if (!program.isCompiled()) throw new GdxRuntimeException("GameShader: " + program.getLog());
    }

    @Override
    public int compareTo(Shader other) {
        return 0;
    }

    @Override
    public boolean canRender(Renderable instance) {
        return true;
    }

    @Override
    public void begin(Camera camera, RenderContext context) {
        this.camera = camera;
        this.context = context;
        program.bind();
        program.setUniformMatrix("u_projViewTrans", camera.combined);
        program.setUniformf("u_camPos", camera.position);
        Lighting L = lighting;
        program.setUniformf("u_hemiSky", L.hemiSky);
        program.setUniformf("u_hemiGround", L.hemiGround);
        program.setUniformf("u_sunDir", L.sunDir);
        program.setUniformf("u_sunCol", L.sunColor);
        program.setUniformf("u_fillDir", L.fillDir);
        program.setUniformf("u_fillCol", L.fillColor);
        program.setUniformf("u_fog", L.fogNear, L.fogFar);
        program.setUniformf("u_fogCol", L.fogColor);
        program.setUniformf("u_skyTop", L.skyTop);
        program.setUniformf("u_skyHor", L.skyHorizon);
        context.setDepthTest(GL20.GL_LEQUAL);
        context.setDepthMask(true);
    }

    @Override
    public void render(Renderable r) {
        program.setUniformMatrix("u_worldTrans", r.worldTransform);
        normalMatrix.set(r.worldTransform).inv().transpose();
        program.setUniformMatrix("u_normalMatrix", normalMatrix);

        ColorAttribute diff = (ColorAttribute) r.material.get(ColorAttribute.Diffuse);
        if (diff != null) program.setUniformf("u_diffuse", diff.color);
        else program.setUniformf("u_diffuse", 1f, 1f, 1f, 1f);

        TextureAttribute ta = (TextureAttribute) r.material.get(TextureAttribute.Diffuse);
        if (ta != null) {
            Texture tex = (Texture) ta.textureDescription.texture;
            int unit = context.textureBinder.bind(tex);
            program.setUniformi("u_tex", unit);
            program.setUniformf("u_useTex", 1f);
        } else {
            program.setUniformf("u_useTex", 0f);
        }

        ShadeAttribute sa = (ShadeAttribute) r.material.get(ShadeAttribute.TYPE);
        int mode = sa == null ? ShadeAttribute.LIT : sa.mode;
        program.setUniformf("u_mode", mode);

        BlendingAttribute ba = (BlendingAttribute) r.material.get(BlendingAttribute.Type);
        if (ba != null && ba.blended) {
            context.setBlending(true, ba.sourceFunction, ba.destFunction);
        } else {
            context.setBlending(false, GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        }

        DepthTestAttribute da = (DepthTestAttribute) r.material.get(DepthTestAttribute.Type);
        if (da != null) {
            context.setDepthTest(da.depthFunc, da.depthRangeNear, da.depthRangeFar);
            context.setDepthMask(da.depthMask);
        } else {
            context.setDepthTest(GL20.GL_LEQUAL);
            context.setDepthMask(mode != ShadeAttribute.SKY);
        }

        IntAttribute cull = (IntAttribute) r.material.get(IntAttribute.CullFace);
        context.setCullFace(cull != null ? cull.value : GL20.GL_BACK);

        r.meshPart.render(program);
    }

    @Override
    public void end() {
    }

    @Override
    public void dispose() {
        if (program != null) program.dispose();
        program = null;
    }

    /** 給 ModelBatch 用的 ShaderProvider：所有物件都用同一個 GameShader。 */
    public static final class Provider implements com.badlogic.gdx.graphics.g3d.utils.ShaderProvider {
        private final GameShader shader;

        public Provider(Lighting lighting) {
            shader = new GameShader(lighting);
            shader.init();
        }

        @Override
        public Shader getShader(Renderable renderable) {
            return shader;
        }

        @Override
        public void dispose() {
            shader.dispose();
        }
    }

    /** 除錯用：記錄 GL 錯誤。 */
    static void checkGl(String where) {
        int e = Gdx.gl.glGetError();
        if (e != 0) Gdx.app.error("GameShader", where + " GL error " + e);
    }
}
