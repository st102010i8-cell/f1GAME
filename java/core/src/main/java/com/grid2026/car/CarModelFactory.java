package com.grid2026.car;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.VertexAttributes;
import com.badlogic.gdx.graphics.g3d.Material;
import com.badlogic.gdx.graphics.g3d.Model;
import com.badlogic.gdx.graphics.g3d.attributes.ColorAttribute;
import com.badlogic.gdx.graphics.g3d.utils.MeshPartBuilder;
import com.badlogic.gdx.graphics.g3d.utils.ModelBuilder;
import com.badlogic.gdx.graphics.g3d.utils.shapebuilders.BoxShapeBuilder;
import com.badlogic.gdx.graphics.g3d.utils.shapebuilders.CylinderShapeBuilder;
import com.badlogic.gdx.graphics.g3d.utils.shapebuilders.SphereShapeBuilder;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Vector3;
import com.grid2026.util.MathUtil;

/**
 * 用程式組出一台簡化的 2026 年規格 F1 賽車（車身、鼻錐、側箱、引擎蓋、前後翼、防護圈 halo、四個輪胎）。
 *
 * <p>尺寸照原版 js/car-model.js 的比例：軸距 3.4 m、車寬約 1.9 m、輪胎半徑 0.36 m。
 * 原版是細緻的放樣曲面與塗裝貼圖，第 1 階段先用方塊與圓柱代替（之後的階段再移植原版模型）。
 * 顏色用 Halden Works 車隊（原版 TEAMS[0]）：底色 #1f5a3d、配色 #d1a64b。</p>
 *
 * <p>模型座標：+z = 車頭、+x = 左、+y = 上，原點在兩軸中點的地面上。四個輪胎是獨立節點
 * （wFL、wFR、wRL、wRR），{@link CarView} 每格更新它們的轉動與前輪轉向。</p>
 */
public final class CarModelFactory {
    private CarModelFactory() {}

    public static final int TEAM_BASE = 0x1f5a3d;
    public static final int TEAM_ACCENT = 0xd1a64b;

    /** 輪胎節點名稱。 */
    public static final String[] WHEELS = {"wFL", "wFR", "wRL", "wRR"};

    private static Material mat(String id, int hex, boolean srgb) {
        float r = MathUtil.r(hex), g = MathUtil.g(hex), b = MathUtil.b(hex);
        if (srgb) {
            r = MathUtil.srgbToLinear(r);
            g = MathUtil.srgbToLinear(g);
            b = MathUtil.srgbToLinear(b);
        }
        return new Material(id, ColorAttribute.createDiffuse(new Color(r, g, b, 1f)));
    }

    private static final long ATTR = VertexAttributes.Usage.Position | VertexAttributes.Usage.Normal;

    /** 在目前節點加一個方塊：中心 (x,y,z)、尺寸 (w,h,l)。 */
    private static void box(ModelBuilder mb, String id, Material m, float x, float y, float z, float w, float h, float l) {
        MeshPartBuilder b = mb.part(id, GL20.GL_TRIANGLES, ATTR, m);
        BoxShapeBuilder.build(b, x, y, z, w, h, l);
    }

    /** 加一個傾斜的方塊（繞 x 軸轉 rx 弧度）。 */
    private static void boxRot(ModelBuilder mb, String id, Material m, float x, float y, float z, float w, float h, float l, float rx) {
        MeshPartBuilder b = mb.part(id, GL20.GL_TRIANGLES, ATTR, m);
        Matrix4 t = new Matrix4().translate(x, y, z).rotateRad(Vector3.X, rx);
        b.setVertexTransform(t);
        BoxShapeBuilder.build(b, 0, 0, 0, w, h, l);
    }

    public static Model build() {
        Material base = mat("base", TEAM_BASE, true);
        Material acc = mat("accent", TEAM_ACCENT, true);
        Material carbon = mat("carbon", 0x1b1e23, false);
        Material tyre = mat("tyre", 0x0d0d0e, false);
        Material rim = mat("rim", 0x8a9099, false);
        Material helmet = mat("helmet", 0xf2c230, true);

        ModelBuilder mb = new ModelBuilder();
        mb.begin();

        mb.node().id = "body";
        // 底板與木板
        box(mb, "floor", carbon, 0, 0.07f, -0.1f, 1.45f, 0.05f, 4.3f);
        // 駕駛艙（單體殼）
        box(mb, "tub", base, 0, 0.36f, 0.55f, 0.72f, 0.5f, 2.1f);
        // 鼻錐：往前往下傾
        boxRot(mb, "nose", base, 0, 0.3f, 2.15f, 0.34f, 0.22f, 1.3f, 0.12f);
        // 側箱
        box(mb, "podL", base, 0.5f, 0.33f, -0.3f, 0.42f, 0.42f, 1.7f);
        box(mb, "podR", base, -0.5f, 0.33f, -0.3f, 0.42f, 0.42f, 1.7f);
        // 引擎蓋與鯊魚鰭
        box(mb, "cover", base, 0, 0.55f, -1.15f, 0.5f, 0.55f, 1.6f);
        box(mb, "fin", base, 0, 0.92f, -1.4f, 0.03f, 0.3f, 1.0f);
        // 配色條紋
        box(mb, "stripe", acc, 0, 0.615f, 0.55f, 0.2f, 0.02f, 2.1f);
        box(mb, "podStripeL", acc, 0.5f, 0.545f, -0.3f, 0.42f, 0.02f, 0.12f);
        box(mb, "podStripeR", acc, -0.5f, 0.545f, -0.3f, 0.42f, 0.02f, 0.12f);
        // 前翼（主翼 + 端板）
        box(mb, "fwing", acc, 0, 0.11f, 2.75f, 1.8f, 0.05f, 0.42f);
        box(mb, "fwFlap", carbon, 0, 0.17f, 2.62f, 1.6f, 0.04f, 0.2f);
        box(mb, "fwEndL", carbon, 0.9f, 0.16f, 2.72f, 0.03f, 0.18f, 0.5f);
        box(mb, "fwEndR", carbon, -0.9f, 0.16f, 2.72f, 0.03f, 0.18f, 0.5f);
        // 尾翼（主翼 + 襟翼 + 端板 + 支柱）
        box(mb, "rwing", base, 0, 0.88f, -2.35f, 1.0f, 0.05f, 0.36f);
        box(mb, "rwFlap", acc, 0, 0.98f, -2.45f, 1.0f, 0.04f, 0.22f);
        box(mb, "rwEndL", carbon, 0.5f, 0.82f, -2.38f, 0.03f, 0.42f, 0.55f);
        box(mb, "rwEndR", carbon, -0.5f, 0.82f, -2.38f, 0.03f, 0.42f, 0.55f);
        box(mb, "rwPylon", carbon, 0, 0.62f, -2.2f, 0.05f, 0.4f, 0.12f);
        // 防護圈 halo 與駕駛頭盔
        box(mb, "haloTop", carbon, 0, 0.84f, 0.45f, 0.06f, 0.05f, 0.8f);
        box(mb, "haloL", carbon, 0.25f, 0.72f, 0.2f, 0.05f, 0.24f, 0.05f);
        box(mb, "haloR", carbon, -0.25f, 0.72f, 0.2f, 0.05f, 0.24f, 0.05f);
        box(mb, "haloPost", carbon, 0, 0.72f, 0.85f, 0.05f, 0.24f, 0.05f);
        {
            MeshPartBuilder b = mb.part("helmet", GL20.GL_TRIANGLES, ATTR, helmet);
            b.setVertexTransform(new Matrix4().translate(0, 0.7f, 0.25f));
            SphereShapeBuilder.build(b, 0.27f, 0.27f, 0.3f, 12, 8);
        }
        // 懸吊臂（細桿）
        box(mb, "suspF", carbon, 0, 0.32f, 1.7f, 1.5f, 0.03f, 0.08f);
        box(mb, "suspR", carbon, 0, 0.32f, -1.7f, 1.5f, 0.03f, 0.08f);

        // 四個輪胎：位置與寬度照原版（前輪 z=1.75、x=±0.80、寬 0.30；後輪 z=-1.65、x=±0.76、寬 0.38）
        float[][] wp = {{0.80f, 1.75f, 0.30f}, {-0.80f, 1.75f, 0.30f}, {0.76f, -1.65f, 0.38f}, {-0.76f, -1.65f, 0.38f}};
        for (int k = 0; k < 4; k++) {
            com.badlogic.gdx.graphics.g3d.model.Node node = mb.node();
            node.id = WHEELS[k];
            node.translation.set(wp[k][0], Phy.WHEEL_R, wp[k][1]);
            float w = wp[k][2];
            MeshPartBuilder t = mb.part("tyre" + k, GL20.GL_TRIANGLES, ATTR, tyre);
            t.setVertexTransform(new Matrix4().rotateRad(Vector3.Z, MathUtil.PI / 2));
            CylinderShapeBuilder.build(t, Phy.WHEEL_R * 2, w, Phy.WHEEL_R * 2, 20);
            MeshPartBuilder r = mb.part("rim" + k, GL20.GL_TRIANGLES, ATTR, rim);
            r.setVertexTransform(new Matrix4().rotateRad(Vector3.Z, MathUtil.PI / 2));
            CylinderShapeBuilder.build(r, 0.42f, w + 0.01f, 0.42f, 12);
            // 輪圈上的一條標記，看得出輪胎在轉
            MeshPartBuilder s = mb.part("mark" + k, GL20.GL_TRIANGLES, ATTR, acc);
            BoxShapeBuilder.build(s, 0, 0.12f, 0, w + 0.02f, 0.08f, 0.05f);
        }
        return mb.end();
    }
}
