package com.grid2026.render;

import com.grid2026.bridge.Three;
import com.grid2026.util.FloatList;
import com.grid2026.util.IntList;

/**
 * 造車用的網格工具（4.0）：曲面格點、旋轉體、翼片、支桿、管子、薄板都加進同一個網格，最後變成一個 Three.js 幾何。
 *
 * <p>座標：x 往車的左側、y 往上、X 從前輪軸往車尾（公尺）；寫進幾何時 z = {@link #FRONT} − X。
 * 每個頂點有法線、貼圖座標、顏色（線性）與光澤（0 霧面、1 烤漆、1.x–2 金屬）。
 * 每一片的正面方向自動判斷（朝外），所以全部都是單面材質。
 */
final class CarMesh {
    /** 前輪軸在車的座標裡的 z。 */
    static final double FRONT = 1.75;

    /** 曲面上的一點：u、v 是 0–1；寫入 o[0..2] = x、y、X；o[3..4] = 貼圖座標；o[5] = 明暗倍率（預設 1）。 */
    interface Surf {
        void at(double u, double v, double[] o);
    }

    /** 一個數字的函式。 */
    interface Fn {
        double at(double x);
    }

    private final FloatList pos = new FloatList(4096), nor = new FloatList(4096), uv = new FloatList(4096), col = new FloatList(4096), gl = new FloatList(2048);
    private final IntList idx = new IntList();
    private double cr = 1, cg = 1, cb = 1, gloss = 1;
    private double su, sv;
    private boolean solid;
    private final double[] o = new double[7];

    /** 接下來的面：顏色（0xRRGGBB，sRGB）與光澤；貼圖座標由曲面決定。 */
    CarMesh color(int hex, double g) {
        cr = lin((hex >> 16 & 255) / 255.0);
        cg = lin((hex >> 8 & 255) / 255.0);
        cb = lin((hex & 255) / 255.0);
        gloss = g;
        solid = false;
        return this;
    }

    /** 接下來的面：素色（不要碳纖維紋路；用紋路貼圖角落的純白）。 */
    CarMesh plain(int hex, double g) {
        color(hex, g);
        su = sv = 0.008;
        solid = true;
        return this;
    }

    /** 接下來的面全部用貼圖上的同一點（色票）。 */
    CarMesh swatch(double u, double v, double g) {
        cr = cg = cb = 1;
        gloss = g;
        su = u;
        sv = v;
        solid = true;
        return this;
    }

    private static double lin(double c) {
        return c <= 0.04045 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4);
    }

    /** 複製一份（同一個底，加不同的零件）。 */
    CarMesh copy() {
        CarMesh m = new CarMesh();
        copy(pos, m.pos);
        copy(nor, m.nor);
        copy(uv, m.uv);
        copy(col, m.col);
        copy(gl, m.gl);
        for (int i = 0; i < idx.size(); i++) m.idx.add(idx.get(i));
        return m;
    }

    private static void copy(FloatList a, FloatList b) {
        for (int i = 0; i < a.size(); i++) b.add(a.get(i));
    }

    int count() {
        return pos.size() / 3;
    }

    private void put(double x, double y, double X, double u, double v, double k) {
        pos.add3(x, y, FRONT - X);
        nor.add3(0, 0, 0);
        if (solid) uv.add2(su, sv);
        else uv.add2(u, v);
        col.add3(cr * k, cg * k, cb * k);
        gl.add(gloss * (k < 0.999 && gloss <= 1 ? Math.max(0.15, k) : 1));
    }

    /**
     * 曲面：u 方向 nu 段、v 方向 nv 段（us、vs 是取樣位置，null = 平均）。
     * loop：v = 0 與 v = 1 是同一條線（法線接起來）；out：1 朝外、-1 朝內（例如駕駛艙內壁）。
     */
    void grid(int nu, int nv, double[] us, double[] vs, boolean loop, int out, Surf f) {
        int b = count(), i0 = idx.size();
        if (us != null) nu = us.length - 1;
        if (vs != null) nv = vs.length - 1;
        double mx = 0, my = 0, mz = 0;
        for (int i = 0; i <= nu; i++)
            for (int j = 0; j <= nv; j++) {
                o[3] = o[4] = 0;
                o[5] = 1;
                f.at(us != null ? us[i] : (double) i / nu, vs != null ? vs[j] : (double) j / nv, o);
                put(o[0], o[1], o[2], o[3], o[4], o[5]);
                mx += o[0];
                my += o[1];
                mz += FRONT - o[2];
            }
        int m = (nu + 1) * (nv + 1);
        mx /= m;
        my /= m;
        mz /= m;
        // 正面方向：面的法線與「從中心往外」的方向一致的總和
        double s = 0;
        for (int i = 0; i < nu; i++)
            for (int j = 0; j < nv; j++) {
                int a = b + i * (nv + 1) + j, d = a + nv + 1;
                s += vol(a, d, a + 1, mx, my, mz) + vol(d, d + 1, a + 1, mx, my, mz);
            }
        boolean flip = s * out < 0;
        for (int i = 0; i < nu; i++)
            for (int j = 0; j < nv; j++) {
                int a = b + i * (nv + 1) + j, d = a + nv + 1;
                tri(a, d, a + 1, flip);
                tri(d, d + 1, a + 1, flip);
            }
        normals(b, i0);
        if (loop) for (int i = 0; i <= nu; i++) weld(b + i * (nv + 1), b + i * (nv + 1) + nv);
        unit(b);
    }

    /**
     * 同 {@link #grid}，但法線由曲面本身的切線算（中央差分），格點很粗時反光也平順，兩片相接的地方不會有接縫。
     * raw：算切線用的曲面（斷面參數由 f 寫在 o[6]；格點沿開口邊緣移動時用；null = 就是 f）。
     */
    void skin(int nu, int nv, double[] us, double[] vs, Surf f, Surf raw) {
        int b = count();
        grid(nu, nv, us, vs, false, 1, f);
        if (us != null) nu = us.length - 1;
        if (vs != null) nv = vs.length - 1;
        double e = 2e-3;
        double[] p = new double[7], q = new double[7];
        for (int i = 0; i <= nu; i++)
            for (int j = 0; j <= nv; j++) {
                double u = us != null ? us[i] : (double) i / nu, v = vs != null ? vs[j] : (double) j / nv;
                Surf g = f;
                if (raw != null) {
                    f.at(u, v, p);
                    v = p[6];
                    g = raw;
                }
                g.at(u + e, v, p);
                g.at(u - e, v, q);
                double ax = p[0] - q[0], ay = p[1] - q[1], az = q[2] - p[2];
                g.at(u, Math.min(1, v + e), p);
                g.at(u, Math.max(0, v - e), q);
                double bx = p[0] - q[0], by = p[1] - q[1], bz = q[2] - p[2];
                double x = ay * bz - az * by, y = az * bx - ax * bz, z = ax * by - ay * bx, l = Math.sqrt(x * x + y * y + z * z);
                if (!(l > 1e-10)) continue;
                int k = (b + i * (nv + 1) + j) * 3;
                double d = x * nor.get(k) + y * nor.get(k + 1) + z * nor.get(k + 2);
                if (Math.abs(d) < .5 * l) continue; // 縮成一點的地方：留面法線
                if (d < 0) l = -l;
                nor.set(k, x / l);
                nor.set(k + 1, y / l);
                nor.set(k + 2, z / l);
            }
    }

    /** 從第 v 個頂點起 n 個頂點的法線（縮成一點的地方）。 */
    void normals(int v, int n, double x, double y, double z) {
        for (int k = v * 3; k < (v + n) * 3; k += 3) {
            nor.set(k, x);
            nor.set(k + 1, y);
            nor.set(k + 2, z);
        }
    }

    /** 兩張曲面的接縫：從 a 起 na 個頂點的法線，改成 b 起 nb 個頂點連成的折線上最近一點的法線（離太遠的不動）。 */
    void matchNormals(int a, int na, int b, int nb, double max) {
        for (int i = a; i < a + na; i++) {
            double x = pos.get(i * 3), y = pos.get(i * 3 + 1), best = max * max, f = 0;
            int at = -1;
            for (int j = b; j + 1 < b + nb; j++) {
                double x0 = pos.get(j * 3), y0 = pos.get(j * 3 + 1), dx = pos.get(j * 3 + 3) - x0, dy = pos.get(j * 3 + 4) - y0, l = dx * dx + dy * dy;
                double s = l < 1e-12 ? 0 : Math.max(0, Math.min(1, ((x - x0) * dx + (y - y0) * dy) / l)), ex = x0 + dx * s - x, ey = y0 + dy * s - y, d = ex * ex + ey * ey;
                if (d < best) {
                    best = d;
                    at = j;
                    f = s;
                }
            }
            if (at < 0) continue;
            double nx = nor.get(at * 3) * (1 - f) + nor.get(at * 3 + 3) * f, ny = nor.get(at * 3 + 1) * (1 - f) + nor.get(at * 3 + 4) * f, nz = nor.get(at * 3 + 2) * (1 - f) + nor.get(at * 3 + 5) * f;
            double l = Math.sqrt(nx * nx + ny * ny + nz * nz);
            if (l < 1e-6) continue;
            nor.set(i * 3, nx / l);
            nor.set(i * 3 + 1, ny / l);
            nor.set(i * 3 + 2, nz / l);
        }
    }

    void grid(int nu, int nv, boolean loop, Surf f) {
        grid(nu, nv, null, null, loop, 1, f);
    }

    /** 貼片：正面朝向大約是 (ox, oy, oX)。 */
    void grid(int nu, int nv, Surf f, double ox, double oy, double oX) {
        int b = count(), i0 = idx.size();
        grid(nu, nv, false, f);
        face(b, i0, ox, oy, oX);
    }

    /** 圓角方塊（{@code |x|^(2/e) + |y|^(2/e) + |z|^(2/e) = 1}）從第 b 個頂點起的法線：直接用公式算，大平面上不會有稜面。 */
    void roundedNormals(int b, double cx, double cy, double cX, double rx, double ry, double rX, double e) {
        double p = 2 / e - 1;
        for (int v = b, n = count(); v < n; v++) {
            double x = (pos.get(v * 3) - cx) / rx, y = (pos.get(v * 3 + 1) - cy) / ry, z = (pos.get(v * 3 + 2) - (FRONT - cX)) / rX;
            double nx = Math.signum(x) * Math.pow(Math.abs(x), p) / rx, ny = Math.signum(y) * Math.pow(Math.abs(y), p) / ry, nz = Math.signum(z) * Math.pow(Math.abs(z), p) / rX, l = Math.sqrt(nx * nx + ny * ny + nz * nz);
            if (l < 1e-9) continue;
            nor.set(v * 3, nx / l);
            nor.set(v * 3 + 1, ny / l);
            nor.set(v * 3 + 2, nz / l);
        }
    }

    /** 圓盤形的貼片（輪胎側面的色環）：side 1 朝 +x、-1 朝 −x；頭尾的法線接起來。 */
    void disc(int nu, int nv, int side, Surf f) {
        int b = count(), i0 = idx.size();
        grid(nu, nv, false, f);
        face(b, i0, side, 0, 0);
        for (int v = b, n = count(); v < n; v++) {
            nor.set(v * 3, side);
            nor.set(v * 3 + 1, 0);
            nor.set(v * 3 + 2, 0);
        }
    }

    /** 從 b、i0 開始的面朝向車頭。 */
    void faceFront(int b, int i0) {
        face(b, i0, 0, 0, -1);
    }

    /** 法線總和與指定方向相反時，整片翻面。 */
    private void face(int b, int i0, double ox, double oy, double oX) {
        double s = 0;
        for (int v = b, n = count(); v < n; v++) s += nor.get(v * 3) * ox + nor.get(v * 3 + 1) * oy - nor.get(v * 3 + 2) * oX;
        if (s >= 0) return;
        for (int k = b * 3; k < nor.size(); k++) nor.set(k, -nor.get(k));
        for (int k = i0; k < idx.size(); k += 3) {
            int t = idx.get(k + 1);
            idx.set(k + 1, idx.get(k + 2));
            idx.set(k + 2, t);
        }
    }

    private double vol(int a, int b, int c, double mx, double my, double mz) {
        double ax = pos.get(a * 3), ay = pos.get(a * 3 + 1), az = pos.get(a * 3 + 2);
        double ux = pos.get(b * 3) - ax, uy = pos.get(b * 3 + 1) - ay, uz = pos.get(b * 3 + 2) - az, vx = pos.get(c * 3) - ax, vy = pos.get(c * 3 + 1) - ay, vz = pos.get(c * 3 + 2) - az;
        return (uy * vz - uz * vy) * (ax - mx) + (uz * vx - ux * vz) * (ay - my) + (ux * vy - uy * vx) * (az - mz);
    }

    private double area(int a, int b, int c) {
        double ax = pos.get(a * 3), ay = pos.get(a * 3 + 1), az = pos.get(a * 3 + 2);
        double ux = pos.get(b * 3) - ax, uy = pos.get(b * 3 + 1) - ay, uz = pos.get(b * 3 + 2) - az, vx = pos.get(c * 3) - ax, vy = pos.get(c * 3 + 1) - ay, vz = pos.get(c * 3 + 2) - az;
        double x = uy * vz - uz * vy, y = uz * vx - ux * vz, z = ux * vy - uy * vx;
        return x * x + y * y + z * z;
    }

    private void tri(int a, int b, int c, boolean flip) {
        if (area(a, b, c) < 1e-14) return; // 縮成一點的邊
        if (flip) idx.add3(a, c, b);
        else idx.add3(a, b, c);
    }

    /** 從 i0 開始的三角形把面法線（依面積加權）加到頂點。 */
    private void normals(int b, int i0) {
        for (int k = i0; k < idx.size(); k += 3) {
            int a = idx.get(k), p = idx.get(k + 1), q = idx.get(k + 2);
            double ax = pos.get(a * 3), ay = pos.get(a * 3 + 1), az = pos.get(a * 3 + 2);
            double ux = pos.get(p * 3) - ax, uy = pos.get(p * 3 + 1) - ay, uz = pos.get(p * 3 + 2) - az, vx = pos.get(q * 3) - ax, vy = pos.get(q * 3 + 1) - ay, vz = pos.get(q * 3 + 2) - az;
            double x = uy * vz - uz * vy, y = uz * vx - ux * vz, z = ux * vy - uy * vx;
            // 用面積的平方根加權：細長的小面不會把法線拉歪
            double l = Math.sqrt(Math.sqrt(x * x + y * y + z * z)) + 1e-12;
            for (int t = 0; t < 3; t++) {
                int v = idx.get(k + t);
                nor.set(v * 3, nor.get(v * 3) + x / l);
                nor.set(v * 3 + 1, nor.get(v * 3 + 1) + y / l);
                nor.set(v * 3 + 2, nor.get(v * 3 + 2) + z / l);
            }
        }
    }

    private void weld(int a, int b) {
        for (int k = 0; k < 3; k++) {
            double s = nor.get(a * 3 + k) + nor.get(b * 3 + k);
            nor.set(a * 3 + k, s);
            nor.set(b * 3 + k, s);
        }
    }

    private void unit(int b) {
        for (int v = b, n = count(); v < n; v++) {
            double x = nor.get(v * 3), y = nor.get(v * 3 + 1), z = nor.get(v * 3 + 2), l = Math.sqrt(x * x + y * y + z * z);
            if (l < 1e-12) {
                nor.set(v * 3 + 1, 1);
                continue;
            }
            nor.set(v * 3, x / l);
            nor.set(v * 3 + 1, y / l);
            nor.set(v * 3 + 2, z / l);
        }
    }

    /** 左右對稱的零件：把第 b 個頂點、第 i0 個索引之後的面鏡射一份到另一側；中線上的法線改成沒有左右分量。 */
    void mirror(int b, int i0) {
        int n = count(), ni = idx.size();
        for (int v = b; v < n; v++)
            if (Math.abs(pos.get(v * 3)) < 1e-5) {
                double y = nor.get(v * 3 + 1), z = nor.get(v * 3 + 2), l = Math.sqrt(y * y + z * z);
                if (l > 1e-6) {
                    nor.set(v * 3, 0);
                    nor.set(v * 3 + 1, y / l);
                    nor.set(v * 3 + 2, z / l);
                }
            }
        for (int v = b; v < n; v++) {
            pos.add3(-pos.get(v * 3), pos.get(v * 3 + 1), pos.get(v * 3 + 2));
            nor.add3(-nor.get(v * 3), nor.get(v * 3 + 1), nor.get(v * 3 + 2));
            uv.add2(uv.get(v * 2), uv.get(v * 2 + 1));
            col.add3(col.get(v * 3), col.get(v * 3 + 1), col.get(v * 3 + 2));
            gl.add(gl.get(v));
        }
        int d = n - b;
        for (int k = i0; k < ni; k += 3) idx.add3(idx.get(k) + d, idx.get(k + 2) + d, idx.get(k + 1) + d);
    }

    int indices() {
        return idx.size();
    }

    /** 蓋住一圈點（扇形）；pts = {x, y, X}，out 是大概朝外的方向。 */
    void cap(double[][] pts, double ox, double oy, double oX) {
        int b = count(), i0 = idx.size(), n = pts.length;
        double x = 0, y = 0, X = 0;
        for (double[] p : pts) {
            x += p[0] / n;
            y += p[1] / n;
            X += p[2] / n;
        }
        put(x, y, X, 0, 0, 1);
        for (double[] p : pts) put(p[0], p[1], p[2], 0, 0, 1);
        double nx = 0, ny = 0, nz = 0;
        for (int k = 0; k < n; k++) {
            double[] p = pts[k], q = pts[(k + 1) % n];
            double ux = p[0] - x, uy = p[1] - y, uz = X - p[2], vx = q[0] - x, vy = q[1] - y, vz = X - q[2];
            nx += uy * vz - uz * vy;
            ny += uz * vx - ux * vz;
            nz += ux * vy - uy * vx;
        }
        boolean flip = nx * ox + ny * oy - nz * oX < 0;
        for (int k = 0; k < n; k++) tri(b, b + 1 + k, b + 1 + (k + 1) % n, flip);
        normals(b, i0);
        unit(b);
    }

    /** 扁橢圓斷面的支桿（懸吊臂）：chord 沿車長方向、thick 是厚度。 */
    void strut(double ax, double ay, double aX, double bx, double by, double bX, double chord, double thick, int n) {
        double dx = bx - ax, dy = by - ay, dX = bX - aX, l = Math.sqrt(dx * dx + dy * dy + dX * dX);
        dx /= l;
        dy /= l;
        dX /= l;
        // 弦向：車長方向去掉沿桿的分量
        double cx = -dX * dx, cy = -dX * dy, cX = 1 - dX * dX, c = Math.sqrt(cx * cx + cy * cy + cX * cX);
        if (c < 1e-6) {
            cx = 1;
            cy = cX = 0;
            c = 1;
        }
        final double ex = cx / c, ey = cy / c, eX = cX / c, fx = dy * eX - dX * ey, fy = dX * ex - dx * eX, fX = dx * ey - dy * ex;
        grid(1, n, true, (u, v, q) -> {
            double a = v * 2 * Math.PI, p = Math.cos(a) * chord / 2, t = Math.sin(a) * thick / 2;
            q[0] = ax + (bx - ax) * u + ex * p + fx * t;
            q[1] = ay + (by - ay) * u + ey * p + fy * t;
            q[2] = aX + (bX - aX) * u + eX * p + fX * t;
            q[3] = v * chord * 2 * WEAVE;
            q[4] = u * 0.5 * WEAVE;
        });
    }

    /** 碳纖維貼圖的重複密度（每公尺幾個圖樣）。 */
    static final double WEAVE = 12;

    /** 沿路徑的管子：path = {x, y, X, 橫向半徑, 上下半徑}，斷面橢圓；兩端收成圓頭（round）。 */
    void tube(double[][] path, int segs, int n, boolean round) {
        int K = path.length;
        double lo = 1e9, hi = -1e9;
        for (double[] q0 : path) {
            lo = Math.min(lo, q0[0]);
            hi = Math.max(hi, q0[0]);
        }
        final boolean flat = hi - lo < 0.03;
        double[] p = new double[5], q = new double[5];
        double[] us = null;
        if (round) {
            us = new double[segs + 5];
            us[0] = 0;
            us[1] = 0.004;
            for (int i = 0; i <= segs; i++) us[2 + i] = 0.012 + 0.976 * i / segs;
            us[segs + 3] = 0.996;
            us[segs + 4] = 1;
        }
        grid(segs, n, us, null, true, 1, (u, v, r) -> {
            spline(path, u, p);
            double e = 0.004;
            spline(path, Math.min(1, u + e), q);
            double tx = q[0], ty = q[1], tX = q[2];
            spline(path, Math.max(0, u - e), q);
            tx -= q[0];
            ty -= q[1];
            tX -= q[2];
            double l = Math.sqrt(tx * tx + ty * ty + tX * tX) + 1e-12;
            tx /= l;
            ty /= l;
            tX /= l;
            // 上方向：y 去掉切線分量；路徑在前後方向的平面內時，左右軸固定，斷面不會扭轉
            double hx = -ty * tx, hy = 1 - ty * ty, hX = -ty * tX, h = Math.sqrt(hx * hx + hy * hy + hX * hX);
            if (flat) { // 上方向 = 左右軸 × 切線
                hx = 0;
                hy = tX;
                hX = -ty;
                h = Math.hypot(hy, hX) + 1e-12;
            }
            hx /= h;
            hy /= h;
            hX /= h;
            double sx = ty * hX - tX * hy, sy = tX * hx - tx * hX, sX = tx * hy - ty * hx;
            double k = 1;
            if (round) k = u < 0.004 ? 0 : u < 0.012 ? 0.72 : u > 0.996 ? 0 : u > 0.988 ? 0.72 : 1;
            double a = v * 2 * Math.PI, A = Math.cos(a) * p[3] * k, B = Math.sin(a) * p[4] * k;
            r[0] = p[0] + sx * A + hx * B;
            r[1] = p[1] + sy * A + hy * B;
            r[2] = p[2] + sX * A + hX * B;
            r[3] = v * 0.15 * WEAVE;
            r[4] = u * WEAVE;
        });
        if (K < 2) throw new IllegalArgumentException("tube");
    }

    /** 通過每個控制點的曲線（均勻 Catmull–Rom）；t 是 0–1。 */
    static void spline(double[][] p, double t, double[] out) {
        int n = p.length - 1;
        double f = t * n;
        int i = Math.min(n - 1, (int) Math.floor(f));
        double s = f - i;
        double[] a = p[Math.max(0, i - 1)], b = p[i], c = p[i + 1], d = p[Math.min(n, i + 2)];
        for (int k = 0; k < Math.min(out.length, b.length); k++) {
            double m0 = i == 0 ? c[k] - b[k] : (c[k] - a[k]) / 2, m1 = i == n - 1 ? c[k] - b[k] : (d[k] - b[k]) / 2, s2 = s * s, s3 = s2 * s;
            out[k] = (2 * s3 - 3 * s2 + 1) * b[k] + (s3 - 2 * s2 + s) * m0 + (3 * s2 - 2 * s3) * c[k] + (s3 - s2) * m1;
        }
    }

    /**
     * 翼片：u 沿翼展；sec 傳回這個位置的 {x, 前緣高, 前緣 X, 弦長, 角度（正 = 後緣往上）, 厚度比, 彎度比}。
     * 斷面是有厚度的翼型（圓前緣、薄後緣），兩端封起來。tex：貼圖範圍 {u0, v0, u1, v1}（null = 色票或碳纖維）。
     */
    void foil(int span, int around, CarFoil sec, double[] tex, boolean caps) {
        int h = Math.max(3, around / 2);
        double[] s = new double[7];
        double[] cs = new double[2 * h + 1];
        for (int k = 0; k <= 2 * h; k++) cs[k] = (double) k / (2 * h);
        grid(span, 0, null, cs, false, 1, (u, v, q) -> {
            sec.at(u, s);
            airfoil(v, s, q);
            if (tex != null) {
                double c = Math.abs(2 * v - 1);
                q[3] = tex[0] + (tex[2] - tex[0]) * u;
                q[4] = tex[1] + (tex[3] - tex[1]) * c;
            } else {
                q[3] = u * 2 * WEAVE;
                q[4] = v * s[3] * WEAVE;
            }
        });
        // 後緣（約 4 mm 厚）與兩端
        double[] b = new double[6];
        double[][] e0 = null;
        for (int i = 0; i <= span; i++) {
            sec.at((double) i / span, s);
            airfoil(0, s, b);
            double[] p = {b[0], b[1], b[2]};
            airfoil(1, s, b);
            double[][] e1 = {p, {b[0], b[1], b[2]}};
            if (e0 != null) {
                double ut = tex == null ? 0 : tex[0] + (tex[2] - tex[0]) * i / span;
                quad(new double[][] {e0[0], e1[0], e1[1], e0[1]}, 0, Math.sin(s[4]), Math.cos(s[4]), tex == null ? null : new double[] {ut, tex[3], ut, tex[3]});
            }
            e0 = e1;
        }
        if (!caps) return;
        for (int e = 0; e < 2; e++) {
            double[][] pts = new double[2 * h + 1][];
            sec.at(e, s);
            for (int k = 0; k <= 2 * h; k++) {
                airfoil(cs[k], s, b);
                pts[k] = new double[] {b[0], b[1], b[2]};
            }
            sec.at(0.5, s);
            double mid = s[0];
            cap(pts, pts[0][0] - mid, 0, 0);
        }
    }

    /** 翼型斷面：v 0 → 0.5 → 1 = 下表面後緣 → 前緣 → 上表面後緣。 */
    private static void airfoil(double v, double[] s, double[] q) {
        double c = Math.abs(2 * v - 1), x = c * c * (0.35 + 0.65 * c); // 前緣取樣比較密
        double th = s[5] * (1.4845 * Math.sqrt(x) - 0.63 * x - 1.758 * x * x + 1.4215 * x * x * x - 0.48 * x * x * x * x) * 1.0 + 0.0016 / s[3] * x;
        double cam = -s[6] * 4 * x * (1 - x) * (1 - 0.35 * x); // 倒翼：中間往下凹
        double yy = (cam + (v < 0.5 ? -th : th)) * s[3], xx = x * s[3];
        double ca = Math.cos(s[4]), sa = Math.sin(s[4]);
        q[0] = s[0];
        q[1] = s[1] + xx * sa + yy * ca;
        q[2] = s[2] + xx * ca - yy * sa;
    }

    /** 翼片在某個翼展位置的斷面。 */
    interface CarFoil {
        void at(double u, double[] s);
    }

    /**
     * 直立的薄板（端板、導流板）：X 從 x0 到 x1，上緣 top(X)、下緣 bot(X)，左右位置 side(X, y)，厚 th，邊緣圓角。
     * xs 是取樣位置（null = 平均），tex = {u0, v0, u1, v1, y0, y1}（貼圖依 X 與高度投影；null = 碳纖維）。
     */
    void plate(double x0, double x1, int nx, int ny, double[] xs, Fn top, Fn bot, Side side, double th, double[] tex) {
        int M = 2 * ny + 6, b0 = count();
        // 每一排用固定的高度（超出這一欄上下緣的夾在邊上），彎曲的板子不會因為上下緣傾斜而出現波紋
        double lo = 1e9, hi = -1e9;
        for (int i = 0, m = xs != null ? xs.length - 1 : nx; i <= m; i++) {
            double X = x0 + (x1 - x0) * (xs != null ? xs[i] : (double) i / m);
            lo = Math.min(lo, bot.at(X));
            hi = Math.max(hi, top.at(X));
        }
        final double y0 = lo, y1 = hi;
        double[] vs = new double[M + 1];
        for (int k = 0; k <= M; k++) vs[k] = k;
        grid(nx, 0, xs, vs, true, 1, (u, v, q) -> {
            double X = x0 + (x1 - x0) * u, t = top.at(X), b = bot.at(X);
            if (t < b + 0.002) t = b + 0.002;
            int k = (int) Math.round(v) % M;
            // 0..ny 外側由下往上、ny+1、ny+2 上緣圓角、ny+3..2ny+3 內側由上往下、最後兩點下緣圓角
            double y, e;
            double r = Math.min(th * 0.5, (t - b) * 0.45);
            if (k <= ny) {
                y = k == 0 ? b + r : k == ny ? t - r : Math.max(b + r, Math.min(t - r, y0 + (y1 - y0) * k / ny));
                e = 1;
            } else if (k == ny + 1) {
                y = t - r * 0.3;
                e = 0.7;
            } else if (k == ny + 2) {
                y = t - r * 0.3;
                e = -0.7;
            } else if (k <= 2 * ny + 3) {
                int j = 2 * ny + 3 - k;
                y = j == 0 ? b + r : j == ny ? t - r : Math.max(b + r, Math.min(t - r, y0 + (y1 - y0) * j / ny));
                e = -1;
            } else if (k == 2 * ny + 4) {
                y = b + r * 0.3;
                e = -0.7;
            } else {
                y = b + r * 0.3;
                e = 0.7;
            }
            double w = u < 1e-9 || u > 1 - 1e-9 ? 0.25 : 1; // 前後緣收薄
            q[0] = side.at(X, y) + e * th / 2 * w;
            q[1] = y;
            q[2] = X;
            if (tex != null) {
                q[3] = tex[0] + (tex[2] - tex[0]) * u;
                q[4] = tex[1] + (tex[3] - tex[1]) * (1 - (y - tex[4]) / (tex[5] - tex[4]));
            } else {
                q[3] = X * WEAVE;
                q[4] = y * WEAVE;
            }
        });
        int cols = xs != null ? xs.length : nx + 1;
        for (int i = 0; i < cols; i++)
            for (int k = 0; k <= 2 * ny + 3; k++) {
                if (k == ny + 1 || k == ny + 2) continue;
                int v = (b0 + i * (M + 1) + k) * 3;
                double y = pos.get(v + 1), X = FRONT - pos.get(v + 2), e = k <= ny ? 1 : -1, h = 2e-3;
                double sy = (side.at(X, y + h) - side.at(X, y - h)) / (2 * h), sX = (side.at(X + h, y) - side.at(X - h, y)) / (2 * h), l = Math.sqrt(1 + sy * sy + sX * sX) * e;
                nor.set(v, 1 / l);
                nor.set(v + 1, -sy / l);
                nor.set(v + 2, sX / l);
            }
        for (int e = 0; e < 2; e++) {
            double X = e == 0 ? x0 : x1, t = top.at(X), b = bot.at(X);
            if (t - b < 0.004) continue;
            double w = th / 2 * 0.25;
            cap(new double[][] {{side.at(X, b) - w, b, X}, {side.at(X, b) + w, b, X}, {side.at(X, t) + w, t, X}, {side.at(X, t) - w, t, X}}, 0, 0, e == 0 ? -1 : 1);
        }
    }

    /** 薄板的左右位置。 */
    interface Side {
        double at(double X, double y);
    }

    /** 旋轉體（軸沿左右方向）：prof = {半徑, 左右位置}，中心 (cx, cy, cX)；相同的點連放兩次就是硬邊。 */
    void lathe(double[][] prof, int segs, double cx, double cy, double cX, double shade) {
        int a = 0;
        for (int k = 1; k <= prof.length; k++) {
            boolean cut = k == prof.length || prof[k][0] == prof[k - 1][0] && prof[k][1] == prof[k - 1][1];
            if (!cut) continue;
            final int s = a, n = k - a - 1;
            if (n >= 1) {
                double[] vs = new double[n + 1];
                for (int i = 0; i <= n; i++) vs[i] = i;
                int b = count(), i0 = idx.size();
                double[] us = new double[segs + 1];
                for (int i = 0; i <= segs; i++) us[i] = i;
                lat(us, vs, prof, s, segs, cx, cy, cX, shade);
                if (idx.size() == i0 && count() == b) throw new IllegalStateException("lathe");
            }
            a = k;
        }
    }

    private void lat(double[] us, double[] vs, double[][] prof, int s, int segs, double cx, double cy, double cX, double shade) {
        int b = count(), i0 = idx.size(), nu = us.length - 1, nv = vs.length - 1;
        for (int i = 0; i <= nu; i++)
            for (int j = 0; j <= nv; j++) {
                double[] p = prof[s + j];
                double a = (double) i / segs * 2 * Math.PI;
                put(cx + p[1], cy + Math.sin(a) * p[0], cX + Math.cos(a) * p[0], p[0] * Math.cos(a) * WEAVE, p[0] * Math.sin(a) * WEAVE, shade * (p.length > 2 ? p[2] : 1));
            }
        // 正面：依輪廓的走向（半徑由外往內時，正面朝 +x）
        for (int i = 0; i < nu; i++)
            for (int j = 0; j < nv; j++) {
                int a = b + i * (nv + 1) + j, d = a + nv + 1;
                tri(a, d, a + 1, false);
                tri(d, d + 1, a + 1, false);
            }
        normals(b, i0);
        for (int j = 0; j <= nv; j++) weld(b + j, b + nu * (nv + 1) + j);
        unit(b);
    }

    /** 平面方塊（圓角由光澤遮掩，只給很小的零件）：中心、尺寸、繞左右軸的俯仰。 */
    void box(double cx, double cy, double cX, double sx, double sy, double sX, double pitch) {
        double ca = Math.cos(pitch), sa = Math.sin(pitch);
        int[][] f = {{0, 1}, {0, -1}, {1, 1}, {1, -1}, {2, 1}, {2, -1}};
        double[] h = {sx / 2, sy / 2, sX / 2};
        for (int[] a : f) {
            int i = a[0], j = (i + 1) % 3, k = (i + 2) % 3;
            double[][] pts = new double[4][];
            double[][] uvq = {{-1, -1}, {1, -1}, {1, 1}, {-1, 1}};
            for (int e = 0; e < 4; e++) {
                double[] p = new double[3];
                p[i] = a[1] * h[i];
                p[j] = uvq[e][0] * h[j];
                p[k] = uvq[e][1] * h[k];
                pts[e] = new double[] {cx + p[0], cy + p[1] * ca - p[2] * sa, cX + p[1] * sa + p[2] * ca};
            }
            double[] nn = new double[3];
            nn[i] = a[1];
            quad(pts, nn[0], nn[1] * ca - nn[2] * sa, nn[1] * sa + nn[2] * ca, null);
        }
    }

    /** 四邊形；tex = {u0, v0, u1, v1}（點依序是左下、右下、右上、左上）。 */
    void quad(double[][] p, double nx, double ny, double nX, double[] tex) {
        int b = count();
        double[][] t = tex == null ? null : new double[][] {{tex[0], tex[1]}, {tex[2], tex[1]}, {tex[2], tex[3]}, {tex[0], tex[3]}};
        for (int k = 0; k < 4; k++) {
            put(p[k][0], p[k][1], p[k][2], t == null ? 0 : t[k][0], t == null ? 0 : t[k][1], 1);
            nor.set((b + k) * 3, nx);
            nor.set((b + k) * 3 + 1, ny);
            nor.set((b + k) * 3 + 2, -nX);
        }
        double ux = p[1][0] - p[0][0], uy = p[1][1] - p[0][1], uz = p[0][2] - p[1][2], vx = p[2][0] - p[0][0], vy = p[2][1] - p[0][1], vz = p[0][2] - p[2][2];
        boolean flip = (uy * vz - uz * vy) * nx + (uz * vx - ux * vz) * ny - (ux * vy - uy * vx) * nX < 0;
        tri(b, b + 1, b + 2, flip);
        tri(b, b + 2, b + 3, flip);
    }

    /** 橢球（頭盔、小艙體）：中心與三個半徑；tex = 貼圖範圍（u 繞一圈、v 由上到下；null = 色票）。 */
    void ball(double cx, double cy, double cX, double rx, double ry, double rX, int nu, int nv, double[] tex) {
        grid(nv, nu, true, (u, v, q) -> {
            double a = u * Math.PI, b = v * 2 * Math.PI, s = Math.sin(a);
            q[0] = cx + rx * s * Math.sin(b);
            q[1] = cy + ry * Math.cos(a);
            q[2] = cX - rX * s * Math.cos(b);
            if (tex != null) {
                q[3] = tex[0] + (tex[2] - tex[0]) * v;
                q[4] = tex[1] + (tex[3] - tex[1]) * u;
            }
        });
    }

    Three.Geometry build() {
        return Three.carGeometry(pos.raw(), nor.raw(), uv.raw(), col.raw(), gl.raw(), count(), idx.raw(), idx.size());
    }
}
