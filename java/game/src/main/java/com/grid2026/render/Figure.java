package com.grid2026.render;

import com.grid2026.bridge.Js;
import com.grid2026.bridge.People;
import com.grid2026.bridge.Three;
import java.util.ArrayList;
import java.util.List;
import org.teavm.jso.JSObject;

/**
 * 一個人的模型（4.0.0-alpha.69）：骨架（{@link Human.Rig}）加上跟著它變形的衣服與皮膚（{@link People}）。
 * 車庫人員、頒獎台上的人各一個；頭盔、帽子、耳機是另外掛在頭上的零件（{@link Body}）。
 */
final class Figure {
    final Human.Rig rig;
    /** 左右手握起來的程度（0 自然張開、1 握拳、負的 = 手指伸直）。 */
    double gripL, gripR;
    private final JSObject bones;
    private final Three.Obj3D parent;
    private final boolean shadow;
    private final List<JSObject> own = new ArrayList<>();
    private Three.Geometry cloth;

    Figure(Human.Rig rig, Three.Obj3D parent, boolean shadow) {
        this.rig = rig;
        this.parent = parent;
        this.shadow = shadow;
        bones = People.skeleton(joints(rig));
        own.add(bones);
    }

    private static JSObject joints(Human.Rig r) {
        JSObject a = Js.arr();
        for (Three.Obj3D o : new Three.Obj3D[] {r.hips, r.torso, r.head, r.shL, r.elL, r.hdL, r.hpL, r.knL, r.ftL, r.shR, r.elR, r.hdR, r.hpR, r.knR, r.ftR}) Js.push(a, o);
        return a;
    }

    /**
     * 穿上衣服與皮膚。
     *
     * @param set   suit（賽車服）或 formal（西裝）
     * @param lod   {@link People#NEAR}、{@link People#LOW}
     * @param parts 皮膚要畫的部位（neck、face、eyes、hair、hands、shoes）
     */
    Figure dress(String set, int lod, int lv, String parts, int face, JSObject palette) {
        cloth = People.geo(set, lod, "suit", 0);
        add(cloth, People.material(set, palette, lv, false), shadow);
        add(People.geo("skin", lod, parts, face), People.material("skin", palette, lv, false), shadow);
        return this;
    }

    /** 同上，材質由外面給（一隊的人共用，外面釋放）。 */
    Figure dress(String set, int lod, String parts, int face, Three.Material suit, Three.Material skin) {
        cloth = People.geo(set, lod, "suit", 0);
        add(cloth, suit, shadow);
        add(People.geo("skin", lod, parts, face), skin, shadow);
        own.remove(suit);
        own.remove(skin);
        return this;
    }

    private void add(Three.Geometry g, Three.Material m, boolean cast) {
        Three.Mesh o = People.mesh(g, m, bones);
        o.setCastShadow(cast);
        o.setReceiveShadow(cast);
        parent.add(o);
        own.add(m);
    }

    /** 印在衣服上的圖案（車號），邊長 w、中心在綁定姿勢的 (x, y)；mat 要能蒙皮。 */
    void print(Three.Material mat, double x, double y, double w, boolean back) {
        Three.Geometry g = People.decal(cloth, x, y, w, back);
        own.add(g);
        add(g, mat, false);
    }

    /** 骨架的世界矩陣更新之後呼叫。 */
    void update() {
        People.pose(bones, gripL, gripR);
    }

    /** 現在的姿勢烤成固定的網格（觀眾用）。 */
    static Three.Geometry bake(Human.Rig rig, String set, int lod, String parts, int face, double grip) {
        JSObject b = People.skeleton(joints(rig));
        People.pose(b, grip, grip);
        Three.Geometry g = People.bake(People.geo(set, lod, parts, face), b);
        People.free(b);
        return g;
    }

    /** 要跟著場景一起釋放的東西。 */
    List<JSObject> owned() {
        return own;
    }
}
