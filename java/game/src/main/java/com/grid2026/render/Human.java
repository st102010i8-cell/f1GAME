package com.grid2026.render;

import com.grid2026.bridge.Three;
import java.util.ArrayList;
import java.util.List;

/**
 * 人（3.7 從 {@link Crew} 抽出來，車庫維修人員與頒獎典禮共用）：骨架（{@link Rig}）、姿勢（{@link Pose}）、
 * 走路姿勢、頭上戴的零件表（{@link Part}）與雙骨手臂 IK（{@link Ik}）。人站在原點、面向 +z，x = 他的左邊；單位公尺。
 */
final class Human {
    private Human() {
    }

    static final double UP = 0.28, LO = 0.27, SHX = 0.192, SHY = 0.412, PALM = 0.05; // 上臂、前臂（到手腕）、肩膀的位置、手腕到手掌中心

    private static double clamp(double v, double a, double b) {
        return v < a ? a : v > b ? b : v;
    }

    // ================= 姿勢：都是數字，兩個姿勢用線性內插混合；手是人自己座標裡的 IK 目標 =================
    static final class Pose {
        double h = 0.965, lean = 0.04, side, twist, hy, hp = 0.05, lh = 0.02, lk = 0.04, la = -0.02, rh = -0.03, rk = 0.05, ra = -0.02, lz = 0.05, rz = 0.05;
        /** 骨盆左右移動（公尺）與轉動：上半身的方向不受影響（twist 是上半身對人的方向）。 */
        double hx, pel;
        double[] L = {0.25, 0.86, 0.02}, R = {-0.25, 0.86, 0.02}, Lp = {1, -0.2, -0.6}, Rp = {-1, -0.2, -0.6};

        Pose mix(Pose a, Pose b, double k) {
            h = a.h + (b.h - a.h) * k;
            lean = a.lean + (b.lean - a.lean) * k;
            side = a.side + (b.side - a.side) * k;
            twist = a.twist + (b.twist - a.twist) * k;
            hy = a.hy + (b.hy - a.hy) * k;
            hp = a.hp + (b.hp - a.hp) * k;
            lh = a.lh + (b.lh - a.lh) * k;
            lk = a.lk + (b.lk - a.lk) * k;
            la = a.la + (b.la - a.la) * k;
            rh = a.rh + (b.rh - a.rh) * k;
            rk = a.rk + (b.rk - a.rk) * k;
            ra = a.ra + (b.ra - a.ra) * k;
            lz = a.lz + (b.lz - a.lz) * k;
            rz = a.rz + (b.rz - a.rz) * k;
            hx = a.hx + (b.hx - a.hx) * k;
            pel = a.pel + (b.pel - a.pel) * k;
            lerp3(L, a.L, b.L, k);
            lerp3(R, a.R, b.R, k);
            lerp3(Lp, a.Lp, b.Lp, k);
            lerp3(Rp, a.Rp, b.Rp, k);
            return this;
        }

        Pose copy(Pose a) {
            return mix(a, a, 0);
        }
    }

    static final Pose STAND = new Pose();

    static void lerp3(double[] o, double[] a, double[] b, double k) {
        o[0] = a[0] + (b[0] - a[0]) * k;
        o[1] = a[1] + (b[1] - a[1]) * k;
        o[2] = a[2] + (b[2] - a[2]) * k;
    }

    static void set3(double[] o, double x, double y, double z) {
        o[0] = x;
        o[1] = y;
        o[2] = z;
    }

    /** 步態相位 ph 的走路姿勢，擺幅乘上 amp（0 = 站著、1 = 完整步幅）。 */
    static Pose walkInto(Pose o, double ph, double amp) {
        Pose S = STAND;
        double s = Math.sin(ph) * amp, c = Math.cos(ph);
        o.copy(S);
        o.h = S.h + amp * (-0.01 + 0.014 * Math.cos(2 * ph));
        o.lean = S.lean + 0.04 * amp;
        o.hp = S.hp + 0.03 * amp;
        o.lh = -0.42 * s;
        o.rh = 0.42 * s;
        o.lk = S.lk + amp * (0.06 + 0.6 * Math.max(0, c));
        o.rk = S.rk + amp * (0.05 + 0.6 * Math.max(0, -c));
        o.la = S.la + 0.1 * s + 0.12 * amp;
        o.ra = S.ra - 0.1 * s + 0.12 * amp;
        // 骨盆跟著往前跨的腳轉、重心移到踩地的腳上；肩膀往反方向轉，頭保持朝前
        o.pel = -0.13 * s;
        o.twist = 0.11 * s;
        o.hy = -0.09 * s;
        o.hx = -0.018 * c * amp;
        o.side = 0.022 * c * amp;
        o.lz = 0.04 + 0.02 * c * amp;
        o.rz = 0.04 - 0.02 * c * amp;
        o.L[1] = S.L[1] + amp * 0.035 + 0.05 * Math.max(0, -s);
        o.R[1] = S.R[1] + amp * 0.035 + 0.05 * Math.max(0, s);
        o.L[2] = S.L[2] + (-0.21 * s + 0.03 * amp);
        o.R[2] = S.R[2] + (0.21 * s + 0.03 * amp);
        o.L[0] = S.L[0] - 0.01 * amp;
        o.R[0] = S.R[0] + 0.01 * amp;
        o.Lp[1] = S.Lp[1] + 0.2 * amp;
        o.Lp[2] = S.Lp[2] - 0.4 * amp;
        o.Rp[1] = S.Rp[1] + 0.2 * amp;
        o.Rp[2] = S.Rp[2] - 0.4 * amp;
        return o;
    }

    // ================= 骨架 =================
    static final class Rig {
        final Three.Obj3D root = Three.obj3d(), hips = Three.obj3d(), torso = Three.obj3d(), neck = Three.obj3d(), head = Three.obj3d();
        final Three.Obj3D shL = Three.obj3d(), elL = Three.obj3d(), hdL = Three.obj3d(), hpL = Three.obj3d(), knL = Three.obj3d(), ftL = Three.obj3d();
        final Three.Obj3D shR = Three.obj3d(), elR = Three.obj3d(), hdR = Three.obj3d(), hpR = Three.obj3d(), knR = Three.obj3d(), ftR = Three.obj3d();

        Rig() {
            root.add(hips);
            hips.add(torso);
            torso.add(neck);
            neck.add(head);
            torso.getPosition().setY(0.05);
            neck.getPosition().setY(0.52);
            arm(shL, elL, hdL, hpL, knL, ftL, 1);
            arm(shR, elR, hdR, hpR, knR, ftR, -1);
        }

        private void arm(Three.Obj3D sh, Three.Obj3D el, Three.Obj3D hd, Three.Obj3D hp, Three.Obj3D kn, Three.Obj3D ft, int s) {
            sh.getPosition().set(s * SHX, SHY, 0);
            el.getPosition().setY(-UP);
            hd.getPosition().setY(-LO);
            torso.add(sh);
            sh.add(el);
            el.add(hd);
            hp.getPosition().set(s * 0.1, 0, 0);
            kn.getPosition().setY(-0.44);
            ft.getPosition().setY(-0.44);
            hips.add(hp);
            hp.add(kn);
            kn.add(ft);
        }

        Three.Obj3D bone(String n) {
            switch (n) {
                case "head": return head;
                case "torso": return torso;
                case "hips": return hips;
                case "shL": return shL;
                case "elL": return elL;
                case "hdL": return hdL;
                case "hpL": return hpL;
                case "knL": return knL;
                case "ftL": return ftL;
                case "shR": return shR;
                case "elR": return elR;
                case "hdR": return hdR;
                case "hpR": return hpR;
                case "knR": return knR;
                default: return ftR;
            }
        }
    }

    /** 身體零件：[顏色, 骨頭, 位置, 縮放, x 轉角, 網格（{@link Body}；null = 圓角方塊）]。 */
    static final class Part {
        final String key, bone, shape;
        final double px, py, pz, sx, sy, sz, rx;

        Part(String shape, String key, String bone, double px, double py, double pz, double sx, double sy, double sz, double rx) {
            this.shape = shape;
            this.key = key;
            this.bone = bone;
            this.px = px;
            this.py = py;
            this.pz = pz;
            this.sx = sx;
            this.sy = sy;
            this.sz = sz;
            this.rx = rx;
        }
    }

    static final List<Part> HELM = new ArrayList<>(), CAP = new ArrayList<>(), PHONES = new ArrayList<>();

    static void p(List<Part> l, String shape, String key, String bone, double px, double py, double pz, double sx, double sy, double sz) {
        l.add(new Part(shape, key, bone, px, py, pz, sx, sy, sz, 0));
    }

    /** 腳尖自然往外的角度。 */
    static final double TOE = 0.13;
    /** 頭的中心在頭的關節前面多少：帽子、頭盔、耳機以頭的中心為準。 */
    private static final double HEAD_Z = 0.056;

    /** 直接用公尺做的網格（頭盔、帽子）。 */
    static void at(List<Part> l, String shape, String key, String bone) {
        p(l, shape, key, bone, 0, 0, HEAD_Z, 1, 1, 1);
    }

    static {
        at(HELM, "helmet", "dome", "head");
        at(HELM, "crest", "acc", "head");
        for (String n : new String[] {"cap", "brim"}) p(CAP, n, "cap".equals(n) ? "cap" : "acc", "head", 0, 0.03, HEAD_Z - 0.002, 0.93, 1, 0.975);
        for (int s = -1; s <= 1; s += 2) {
            p(PHONES, null, "phones", "head", s * 0.1, 0.132, HEAD_Z - 0.034, 0.044, 0.088, 0.078);
            p(PHONES, null, "phones", "head", s * 0.104, 0.215, HEAD_Z - 0.034, 0.022, 0.16, 0.03);
        }
        p(PHONES, null, "phones", "head", 0, 0.302, HEAD_Z - 0.034, 0.205, 0.022, 0.034);
        p(PHONES, null, "phones", "head", 0.075, 0.072, 0.14, 0.014, 0.014, 0.06); // 麥克風
    }

    /** 姿勢 → 骨架：手臂用雙骨 IK 伸到手的目標（每個使用的地方一個，暫存陣列不共用）。 */
    static final class Ik {
        // ---- 雙骨手臂 IK（在軀幹座標裡算） ----
        private final double[] tT = new double[3], tP = new double[3], q1 = new double[4], q2 = new double[4], q3 = new double[4];
        private final double[] Rm = new double[9];

        private double hx, pel;

        /** 姿勢套到骨架上，手臂用 IK，最後更新整副骨架的世界矩陣。 */
        void apply(Rig R, double x, double y, double z, double yaw, Pose P, double br) {
            R.root.getPosition().set(x, y, z);
            R.root.getRotation().setY(yaw);
            double hipY = P.h + 0.004 * br, lean = P.lean + 0.014 * br;
            hx = P.hx;
            pel = P.pel;
            R.hips.getPosition().set(hx, hipY, 0);
            R.hips.getRotation().setY(pel);
            R.torso.getRotation().set(lean, P.twist - pel, P.side, "YXZ");
            R.head.getRotation().set(P.hp, P.hy, 0, "YXZ");
            R.hpL.getRotation().set(P.lh, 0, P.lz, "XYZ");
            R.knL.getRotation().setX(P.lk);
            R.ftL.getRotation().set(P.la, TOE, 0, "XYZ");
            R.hpR.getRotation().set(P.rh, 0, -P.rz, "XYZ");
            R.knR.getRotation().setX(P.rk);
            R.ftR.getRotation().set(P.ra, -TOE, 0, "XYZ");
            double shY = SHY + 0.005 * br;
            // 人的座標 → 軀幹座標：p' = Rᵀ (p − (0, 臀部高 + 0.05, 0))，R 是軀幹的轉動（YXZ）
            double a = Math.cos(lean), b = Math.sin(lean), c = Math.cos(P.twist), d = Math.sin(P.twist), e = Math.cos(P.side), f = Math.sin(P.side);
            double ce = c * e, cf = c * f, de = d * e, df = d * f;
            // 欄（column）0、1、2
            Rm[0] = ce + df * b;
            Rm[1] = a * f;
            Rm[2] = cf * b - de;
            Rm[3] = de * b - cf;
            Rm[4] = a * e;
            Rm[5] = df + ce * b;
            Rm[6] = a * d;
            Rm[7] = -b;
            Rm[8] = a * c;
            double oy = hipY + 0.05;
            arm(R.shL, R.elL, P.L, P.Lp, SHX, shY, oy);
            arm(R.shR, R.elR, P.R, P.Rp, -SHX, shY, oy);
            R.root.updateMatrixWorld(true);
        }

        private void toTorso(double[] p, double oy, double[] out, boolean dir) {
            double x = dir ? p[0] : p[0] - hx, y = dir ? p[1] : p[1] - oy, z = p[2];
            out[0] = Rm[0] * x + Rm[1] * y + Rm[2] * z;
            out[1] = Rm[3] * x + Rm[4] * y + Rm[5] * z;
            out[2] = Rm[6] * x + Rm[7] * y + Rm[8] * z;
            if (dir) {
                double l = Math.sqrt(out[0] * out[0] + out[1] * out[1] + out[2] * out[2]);
                if (l > 0) {
                    out[0] /= l;
                    out[1] /= l;
                    out[2] /= l;
                }
            }
        }

        /**
         * 腿的雙骨 IK（3.7）：兩隻腳踩在 fl、fr = {x, 鞋底高度, z, 腳尖下壓, 腳的方向}（人自己的座標），hipY 是 {@link #apply} 用的臀部高度。
         * 鞋底保持水平（加上下壓的角度）、腳尖朝自己的方向，身體轉動時踩著的腳不會跟著轉；先呼叫 apply 再呼叫這個，最後自己更新世界矩陣。
         */
        void legs(Rig R, double hipY, double[] fl, double[] fr) {
            leg(R.hpL, R.knL, R.ftL, fl, 0.1, hipY, hx, pel);
            leg(R.hpR, R.knR, R.ftR, fr, -0.1, hipY, hx, pel);
            R.root.updateMatrixWorld(true);
        }

        private static void leg(Three.Obj3D hp, Three.Obj3D kn, Three.Obj3D ft, double[] f, double sx, double hipY, double hx, double pel) {
            double A = 0.44, sole = 0.095, cp = Math.cos(f[3]), sp = Math.sin(f[3]);
            // 腳踝：鞋底中心（腳踝前方 0.06）放在目標上，腳尖下壓時以腳尖為支點
            // 先換到骨盆的座標（骨盆可以左右移、轉動）
            double cy = Math.cos(pel), sy = Math.sin(pel), wx = f[0] - hx, wz = f[2] - 0.02 * sp;
            double dx = wx * cy - wz * sy - sx, dy = f[1] + sole * cp + 0.2 * sp - hipY, dz = wx * sy + wz * cy;
            double D = Math.sqrt(dx * dx + dy * dy + dz * dz), M = 2 * A - 0.002;
            if (D > M) {
                dx *= M / D;
                dy *= M / D;
                dz *= M / D;
                D = M;
            }
            double ck = clamp(D * D / (2 * A * A) - 1, -1, 1), k = Math.acos(ck), Y = A * (1 + ck), Z = A * Math.sin(k);
            double lz = Math.asin(clamp(dx / Y, -1, 1)), yc = Y * Math.cos(lz), a = Math.atan2(dz, dy) - Math.atan2(-Z, -yc);
            hp.getRotation().set(a, 0, lz, "XYZ");
            kn.getRotation().setX(k);
            // 腳踝：抵銷腿的轉動，鞋底水平、朝自己的方向：(Rx(a)·Rz(lz)·Rx(k))⁻¹ · Ry(方向)·Rx(下壓)
            quat(-k, 0, 0, qa);
            quat(0, 0, -lz, qb);
            mul(qa, qb, qc);
            quat(-a, 0, 0, qa);
            mul(qc, qa, qb);
            quat(0, f[4] - pel, 0, qa);
            mul(qb, qa, qc);
            quat(f[3], 0, 0, qa);
            mul(qc, qa, qb);
            ft.getQuaternion().set(qb[0], qb[1], qb[2], qb[3]);
        }

        private static final double[] qa = new double[4], qb = new double[4], qc = new double[4];

        /** 繞單一軸轉（三個角度只有一個不是 0）的四元數。 */
        private static void quat(double x, double y, double z, double[] o) {
            double t = (x + y + z) / 2, s = Math.sin(t);
            o[0] = x != 0 ? s : 0;
            o[1] = y != 0 ? s : 0;
            o[2] = z != 0 ? s : 0;
            o[3] = Math.cos(t);
        }

        private static void mul(double[] a, double[] b, double[] o) {
            o[0] = a[3] * b[0] + a[0] * b[3] + a[1] * b[2] - a[2] * b[1];
            o[1] = a[3] * b[1] - a[0] * b[2] + a[1] * b[3] + a[2] * b[0];
            o[2] = a[3] * b[2] + a[0] * b[1] - a[1] * b[0] + a[2] * b[3];
            o[3] = a[3] * b[3] - a[0] * b[0] - a[1] * b[1] - a[2] * b[2];
        }

        /** 從 (0, −1, 0) 轉到單位向量 (x, y, z) 的四元數（同 three.js 的 setFromUnitVectors）。 */
        static void fromDown(double x, double y, double z, double[] q) {
            double r = -y + 1, qx, qy, qz, qw;
            if (r < 2.220446049250313e-16) {
                qx = 0;
                qy = 0;
                qz = -1;
                qw = 0;
            } else {
                qx = -z;
                qy = 0;
                qz = x;
                qw = r;
            }
            double l = Math.sqrt(qx * qx + qy * qy + qz * qz + qw * qw);
            q[0] = qx / l;
            q[1] = qy / l;
            q[2] = qz / l;
            q[3] = qw / l;
        }

        /** 從單位向量 a 轉到 b 最短的四元數。 */
        private static void arc(double ax, double ay, double az, double bx, double by, double bz, double[] q) {
            double w = 1 + ax * bx + ay * by + az * bz, x = ay * bz - az * by, y = az * bx - ax * bz, z = ax * by - ay * bx;
            if (w < 1e-6) w = 1e-6;
            double l = Math.sqrt(x * x + y * y + z * z + w * w);
            q[0] = x / l;
            q[1] = y / l;
            q[2] = z / l;
            q[3] = w / l;
        }

        /** {@link #upper} 經過的方向（斜前外側，左手的）。 */
        private static final double VL = Math.sqrt(.99), VX = .7 / VL, VY = -.5 / VL, VZ = .5 / VL;
        private static final double[] qd = new double[4], qe = new double[4];

        /**
         * 上臂垂下來 → 方向 (x, y, z) 的轉動（4.0.0-alpha.79）：先轉到斜前外側，再轉過去。直接從垂下轉過去的話，手舉過頭時
         * 上臂會自己轉圈（方向剛好相反時沒有唯一的轉法），袖子就跟著扭。tools/people/rig.py 的綁定姿勢用同一個算法。
         */
        private static void upper(double x, double y, double z, boolean right, double[] q) {
            double vx = right ? -VX : VX;
            arc(0, -1, 0, vx, VY, VZ, qd);
            arc(vx, VY, VZ, x, y, z, qe);
            mul(qe, qd, q);
        }

        /** 前臂到目標點的長度：手腕（{@link #LO}），或手掌中心（+{@link #PALM}，握住東西時用）。 */
        double fore = LO;

        private void arm(Three.Obj3D sh, Three.Obj3D el, double[] t, double[] p, double sx, double sy, double oy) {
            double LO = fore;
            toTorso(t, oy, tT, false);
            toTorso(p, oy, tP, true);
            // 手舉高時肩膀跟著抬起來、往內收（肩胛骨轉動），伸得到的地方也比較高
            double ax0 = tT[0] - sx, ay0 = tT[1] - sy, az0 = tT[2], lift = clamp((ay0 / Math.max(0.05, Math.sqrt(ax0 * ax0 + ay0 * ay0 + az0 * az0)) + 0.1) / 1.1, 0, 1);
            lift *= lift * (3 - 2 * lift);
            sy += 0.098 * lift;
            sx *= 1 - 0.06 * lift;
            sh.getPosition().set(sx, sy, 0);
            double ux = tT[0] - sx, uy = tT[1] - sy, uz = tT[2], dd = Math.sqrt(ux * ux + uy * uy + uz * uz);
            if (dd > 0) {
                ux /= dd;
                uy /= dd;
                uz /= dd;
            }
            dd = clamp(dd, 0.08, UP + LO - 0.002);
            double ca = clamp((UP * UP + dd * dd - LO * LO) / (2 * UP * dd), -1, 1), sa = Math.sqrt(1 - ca * ca);
            double pd = tP[0] * ux + tP[1] * uy + tP[2] * uz;
            double wx = tP[0] - ux * pd, wy = tP[1] - uy * pd, wz = tP[2] - uz * pd;
            if (wx * wx + wy * wy + wz * wz < 1e-6) {
                wx = -ux * uz;
                wy = -uy * uz;
                wz = -1 - uz * uz;
            }
            double wl = Math.sqrt(wx * wx + wy * wy + wz * wz);
            wx /= wl;
            wy /= wl;
            wz /= wl;
            double ex = ux * ca + wx * sa, ey = uy * ca + wy * sa, ez = uz * ca + wz * sa; // 上臂方向
            upper(ex, ey, ez, sx < 0, q1);
            sh.getQuaternion().set(q1[0], q1[1], q1[2], q1[3]);
            // 前臂方向
            double fx = ux * dd - ex * UP, fy = uy * dd - ey * UP, fz = uz * dd - ez * UP, fl = Math.sqrt(fx * fx + fy * fy + fz * fz);
            if (fl > 0) {
                fx /= fl;
                fy /= fl;
                fz /= fl;
            }
            // 前臂從上臂的方向直接彎過去，手肘本身不扭轉；手肘 = 上臂的反轉 × 前臂
            arc(ex, ey, ez, fx, fy, fz, qa);
            mul(qa, q1, q2);
            double ax = -q1[0], ay = -q1[1], az = -q1[2], aw = q1[3], bx = q2[0], by = q2[1], bz = q2[2], bw = q2[3];
            q3[0] = ax * bw + aw * bx + ay * bz - az * by;
            q3[1] = ay * bw + aw * by + az * bx - ax * bz;
            q3[2] = az * bw + aw * bz + ax * by - ay * bx;
            q3[3] = aw * bw - ax * bx - ay * by - az * bz;
            el.getQuaternion().set(q3[0], q3[1], q3[2], q3[3]);
            Three.userData(el, "tw", 0);
        }
    }
}
