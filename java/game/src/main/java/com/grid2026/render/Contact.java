package com.grid2026.render;

import com.grid2026.bridge.Canvas2D;
import com.grid2026.bridge.Params;
import com.grid2026.bridge.Three;
import com.grid2026.track.TrackData;
import com.grid2026.util.DoubleList;

/**
 * 接觸陰影（4.0.0-alpha.3）：牆腳、樹根、柱子與看台下緣的地面上一小圈漸淡的暗面，讓東西看起來是踩在地上的。
 * 牆腳是沿著護牆的兩條帶子，其他是一次畫完的圓形貼片；不隨太陽移動，所有畫質都有。車底的在 {@link CarModel}。
 */
final class Contact {
    private Contact() {
    }

    private static final DoubleList DISC = new DoubleList();
    private static Three.Texture edge, disc;

    /** 建場景時登記一個圓形的接地暗面（x、z、半徑）。 */
    static void add(double x, double z, double r) {
        if (!Look.on) return;
        DISC.add(x);
        DISC.add(z);
        DISC.add(r);
    }

    static void clear() {
        DISC.clear();
    }

    /** 場景的東西都放好之後：建立牆腳的帶子與圓形貼片。 */
    static void build(TrackData T) {
        if (!Look.on) {
            DISC.clear();
            return;
        }
        if (edge == null) {
            edge = Gfx.canvasTex(4, 64, (c, w, h) -> {
                Canvas2D.Gradient g = c.createLinearGradient(0, h, 0, 0);
                g.addColorStop(0, "rgba(0,0,0,.62)");
                g.addColorStop(.25, "rgba(0,0,0,.34)");
                g.addColorStop(.6, "rgba(0,0,0,.10)");
                g.addColorStop(1, "rgba(0,0,0,0)");
                c.clearRect(0, 0, w, h);
                c.setFillGradient(g);
                c.fillRect(0, 0, w, h);
            }, false);
            disc = Gfx.canvasTex(64, 64, (c, w, h) -> {
                Canvas2D.Gradient g = c.createRadialGradient(w / 2.0, h / 2.0, 0, w / 2.0, h / 2.0, w / 2.0);
                g.addColorStop(0, "rgba(0,0,0,.62)");
                g.addColorStop(.35, "rgba(0,0,0,.36)");
                g.addColorStop(.7, "rgba(0,0,0,.10)");
                g.addColorStop(1, "rgba(0,0,0,0)");
                c.clearRect(0, 0, w, h);
                c.setFillGradient(g);
                c.fillRect(0, 0, w, h);
            }, false);
            Gfx.keep(edge);
            Gfx.keep(disc);
        }
        Three.Material m = TrackScene.keep(Look.dark(Three.basic(Params.of().o("map", edge).b("transparent", true).b("depthWrite", false).i("side", Three.DOUBLE_SIDE).get())));
        double w = 1.5;
        TrackScene.add(TrackScene.ribbon(i -> T.wl[i] + .02, i -> T.wl[i] - Math.min(w, Math.max(.3, T.wl[i] - T.hwa[i] + .6)), .072, 10, i -> T.tgl[i] == 0, 0, 1), m);
        TrackScene.add(TrackScene.ribbon(i -> -T.wr[i] - .02, i -> -T.wr[i] + Math.min(w, Math.max(.3, T.wr[i] - T.hwa[i] + .6)), .072, 10, i -> T.tgr[i] == 0, 0, 1), m);
        int n = DISC.size() / 3;
        if (n > 0) {
            Three.Geometry g = Three.plane(2, 2);
            g.rotateX(-Math.PI / 2);
            TrackScene.geos.add(g);
            Three.Instanced im = Three.instanced(g, TrackScene.keep(Look.dark(Three.basic(Params.of().o("map", disc).b("transparent", true).b("depthWrite", false).get()))), n);
            Three.Obj3D o = Three.obj3d();
            for (int k = 0; k < n; k++) {
                double x = DISC.get(k * 3), z = DISC.get(k * 3 + 1), r = DISC.get(k * 3 + 2), y = TrackScene.meshGroundY(x, z);
                double e = Math.max(1, r * .6), gx = (TrackScene.meshGroundY(x + e, z) - TrackScene.meshGroundY(x - e, z)) / (2 * e), gz = (TrackScene.meshGroundY(x, z + e) - TrackScene.meshGroundY(x, z - e)) / (2 * e);
                o.getPosition().set(x, y + .06 + r * .02, z);
                o.getRotation().set(Math.atan(gz), 0, -Math.atan(gx), "XYZ");
                o.getScale().set(r, 1, r);
                o.updateMatrix();
                im.setMatrixAt(k, o.getMatrix());
            }
            im.setFrustumCulled(false);
            Three.userData(im, "keep", 1);
            Mirror.mark(im);
            TrackScene.group.add(im);
        }
        DISC.clear();
    }
}
