package com.grid2026.race;

import com.grid2026.car.CarState;
import com.grid2026.track.TrackData;
import java.util.ArrayList;
import java.util.List;

/**
 * 整場比賽的錄影（4.0.0-alpha.17）：每秒 15 格記下每台車的位置與動作，賽後重播用。只讀車的狀態，不影響物理。
 *
 * <p>一塊存 30 秒，最多 16 塊（8 分鐘，12 台車約 8 MB）；更長的比賽丟掉最早的一塊。暖胎圈不錄。
 */
public final class ReplayTape {
    public static final int HZ = 15;
    private static final int CH = 24, FR = HZ * 30, MAX = 30;
    private static final int X = 0, Y = 1, Z = 2, H = 3, V = 4, YAW = 5, STEER = 6, PITCH = 7, ROLL = 8, AERO = 9, BRK = 10, THR = 11, S = 12, D = 13, LAPS = 14, ERS = 15, RPM = 16,
            LOCK = 17, SLIDE = 18, GEAR = 19, PSIDE = 20, TYRE = 21, FLAGS = 22, PIT = 23;

    /** 每格最後：安全車的 x、y、z、車頭、車速、狀態（0 沒有、1 閃燈、2 關燈）。 */
    private static final int SC = 6;

    private final int nc, size;
    private final double tl;
    private final List<float[]> blocks = new ArrayList<>();
    private int n;
    private double acc = 1;
    private boolean done;

    ReplayTape(int cars, double trackLen) {
        nc = cars;
        tl = trackLen;
        size = 1 + cars * CH + SC;
    }

    /** 進結算：不再錄。 */
    public void stop() {
        done = true;
    }

    /** 每個物理步之後。 */
    void step(RaceSession R, double h) {
        if (done || R.formOn() || R.cars.size() != nc) return;
        acc += h;
        if (acc < 1.0 / HZ - 1e-6) return;
        acc = Math.max(0, Math.min(acc - 1.0 / HZ, 1.0 / HZ));
        if (n == MAX * FR) {
            blocks.remove(0);
            n -= FR;
        }
        if (n == blocks.size() * FR) blocks.add(new float[FR * size]);
        float[] b = blocks.get(n / FR);
        int o = n % FR * size;
        n++;
        b[o++] = (float) R.race.raceT;
        for (int k = 0; k < nc; k++, o += CH) {
            CarState s = R.cars.get(k).st;
            boolean ai = !R.cars.get(k).me;
            b[o + X] = (float) (s.x - (ai ? R.world.fx(k, 3) : 0));
            b[o + Y] = (float) s.y;
            b[o + Z] = (float) (s.z - (ai ? R.world.fx(k, 4) : 0));
            b[o + H] = (float) s.h;
            b[o + V] = f(s.v);
            b[o + YAW] = f(s.yaw);
            b[o + STEER] = f(s.steer);
            b[o + PITCH] = f(s.pitch);
            b[o + ROLL] = f(s.roll);
            b[o + AERO] = f(s.aero);
            b[o + BRK] = f(s.uBrk);
            b[o + THR] = f(s.uThr);
            b[o + S] = (float) s.s;
            b[o + D] = (float) s.d;
            b[o + LAPS] = (float) s.laps;
            b[o + ERS] = f(s.ersP);
            b[o + RPM] = f(s.rpm);
            b[o + LOCK] = ai ? (float) R.world.fx(k, 0) : 0;
            b[o + SLIDE] = ai ? (float) R.world.fx(k, 1) : 0;
            b[o + GEAR] = s.gear;
            b[o + PSIDE] = f(s.pside);
            b[o + TYRE] = s.tyComp;
            b[o + FLAGS] = (s.inPit ? 1 : 0) | (s.otActive ? 2 : 0) | (s.finished ? 4 : 0) | (s.pitDone ? 8 : 0);
            b[o + PIT] = f(s.pitT);
        }
        com.grid2026.ai.SafetyCar c = R.world.sc;
        if (c.shown) {
            b[o] = (float) c.car.x;
            b[o + 1] = (float) c.car.y;
            b[o + 2] = (float) c.car.z;
            b[o + 3] = (float) c.car.h;
            b[o + 4] = (float) c.car.v;
            b[o + 5] = c.phase == com.grid2026.ai.SafetyCar.OUT ? 1 : 2;
        }
    }

    private static float f(double v) {
        return Double.isNaN(v) ? 0 : (float) v;
    }

    /** 錄了幾秒。 */
    public double length() {
        return n < 2 ? 0 : (n - 1.0) / HZ;
    }

    private float at(int i, int k, int c) {
        return blocks.get(i / FR)[i % FR * size + 1 + k * CH + c];
    }

    /** 時間 t 的安全車：x、y、z、車頭、車速寫進 out，傳回狀態（0 沒有、1 閃燈、2 關燈）。 */
    public int safety(double t, double[] out) {
        double q = Math.max(0, Math.min(n - 1, t * HZ));
        int i = Math.max(0, Math.min(n - 2, (int) q));
        double u = Math.min(1, q - i);
        if (n < 2 || sc(i, 5) == 0) return 0;
        boolean ok = sc(i + 1, 5) != 0 && Math.abs(sc(i + 1, 0) - sc(i, 0)) + Math.abs(sc(i + 1, 2) - sc(i, 2)) < 15;
        for (int k = 0; k < 5; k++) {
            double a = sc(i, k), d = ok ? sc(i + 1, k) - a : 0;
            if (k == 3) d -= 2 * Math.PI * Math.floor(d / (2 * Math.PI) + .5);
            out[k] = a + d * u;
        }
        return (int) sc(i, 5);
    }

    private float sc(int i, int c) {
        return blocks.get(i / FR)[i % FR * size + size - SC + c];
    }

    /** 時間 t 的比賽時鐘（負的 = 還沒起跑）。 */
    public double raceT(double t) {
        int i = clampI((int) Math.floor(t * HZ));
        return blocks.get(i / FR)[i % FR * size];
    }

    private int clampI(int i) {
        return i < 0 ? 0 : i > n - 1 ? n - 1 : i;
    }

    /** 時間 t 的比賽時鐘，兩格之間內插（天氣用；4.0.0-alpha.110）。 */
    public double clock(double t) {
        double q = Math.max(0, Math.min(n - 1, t * HZ));
        int i = (int) q, j = Math.min(n - 1, i + 1);
        double a = blocks.get(i / FR)[i % FR * size];
        return a + (blocks.get(j / FR)[j % FR * size] - a) * (q - i);
    }

    /** 第 k 台車在時間 t 的狀態寫進 c（位置用平滑曲線接起來）；傳回鎖死秒數與甩尾角度寫在 fx 的 2k、2k+1。 */
    public void read(double t, int k, CarState c, TrackData T, double[] fx) {
        double q = Math.max(0, Math.min(n - 1, t * HZ));
        int i = Math.min(n - 2, (int) q), j = i + 1;
        double u = q - i;
        double jump = Math.abs(at(j, k, X) - at(i, k, X)) + Math.abs(at(j, k, Z) - at(i, k, Z));
        if (jump > 15) u = u < .5 ? 0 : 1; // 重置、移回發車格：不要滑過去
        int a = Math.max(0, i - 1), b = Math.min(n - 1, j + 1);
        boolean smooth = jump <= 15 && far(a, i, k) < 15 && far(j, b, k) < 15;
        c.x = smooth ? curve(a, i, j, b, k, X, u) : lin(i, j, k, X, u);
        c.y = smooth ? curve(a, i, j, b, k, Y, u) : lin(i, j, k, Y, u);
        c.z = smooth ? curve(a, i, j, b, k, Z, u) : lin(i, j, k, Z, u);
        double h0 = at(i, k, H), dh = (at(j, k, H) - h0) % (2 * Math.PI);
        if (dh > Math.PI) dh -= 2 * Math.PI;
        if (dh < -Math.PI) dh += 2 * Math.PI;
        c.h = h0 + dh * u;
        c.v = lin(i, j, k, V, u);
        c.yaw = lin(i, j, k, YAW, u);
        c.steer = lin(i, j, k, STEER, u);
        c.pitch = lin(i, j, k, PITCH, u);
        c.roll = lin(i, j, k, ROLL, u);
        c.aero = lin(i, j, k, AERO, u);
        c.uBrk = lin(i, j, k, BRK, u);
        c.uThr = lin(i, j, k, THR, u);
        c.ersP = lin(i, j, k, ERS, u);
        c.rpm = lin(i, j, k, RPM, u);
        c.d = lin(i, j, k, D, u);
        double s0 = at(i, k, S), ds = at(j, k, S) - s0;
        if (ds > tl / 2) ds -= tl;
        if (ds < -tl / 2) ds += tl;
        c.s = T.wrapS(s0 + ds * u);
        c.idx = (int) Math.floor(c.s / T.ds) % T.n;
        int m = u < .5 ? i : j;
        c.laps = at(m, k, LAPS);
        c.gear = (int) at(m, k, GEAR);
        c.pside = at(m, k, PSIDE);
        c.tyComp = (int) at(m, k, TYRE);
        c.pitT = at(i, k, PIT) > 0 && at(j, k, PIT) > 0 ? lin(i, j, k, PIT, u) : at(m, k, PIT); // 4.0.0-alpha.22：換胎動作
        c.pitDone = ((int) at(m, k, FLAGS) & 8) != 0;
        c.pitTyre = (int) at(Math.min(n - 1, m + 14 * HZ), k, TYRE); // 等一下會換上的配方
        int g = (int) at(m, k, FLAGS);
        c.inPit = (g & 1) != 0;
        c.otActive = (g & 2) != 0;
        c.finished = (g & 4) != 0;
        fx[k * 2] = at(m, k, LOCK);
        fx[k * 2 + 1] = lin(i, j, k, SLIDE, u);
    }

    private double far(int i, int j, int k) {
        return Math.abs(at(j, k, X) - at(i, k, X)) + Math.abs(at(j, k, Z) - at(i, k, Z));
    }

    private double lin(int i, int j, int k, int c, double u) {
        double a = at(i, k, c);
        return a + (at(j, k, c) - a) * u;
    }

    private double curve(int a, int i, int j, int b, int k, int c, double u) {
        double p0 = at(a, k, c), p1 = at(i, k, c), p2 = at(j, k, c), p3 = at(b, k, c);
        return p1 + .5 * u * (p2 - p0 + u * (2 * p0 - 5 * p1 + 4 * p2 - p3 + u * (3 * (p1 - p2) + p3 - p0)));
    }

    // ================= 名次與精彩時刻 =================
    /** 一個可以直接跳過去的時刻：開始播的時間、說明、主角。 */
    public static final class Mark {
        public final double t;
        public final String text;
        public final int k;

        Mark(double t, String text, int k) {
            this.t = Math.max(0, t);
            this.text = text;
            this.k = k;
        }
    }

    /** 第 i 格的順序（前面的車在前）：先比圈數，同一圈衝線的依衝線先後，其他依跑過的距離。 */
    private int[] order(int i, double[] fin) {
        double[] key = new double[nc];
        int[] o = new int[nc];
        for (int k = 0; k < nc; k++) {
            key[k] = i >= fin[k] ? at((int) fin[k], k, LAPS) * tl + 1 - finT[k] * 1e-6 : at(i, k, LAPS) * tl + at(i, k, S);
            int q = k;
            while (q > 0 && key[o[q - 1]] < key[k]) {
                o[q] = o[q - 1];
                q--;
            }
            o[q] = k;
        }
        return o;
    }

    private double[] fins, finT;

    /** 每台車衝線的那一格（沒有 = 無限大）；完賽時間記在 finT（衝線的先後用它排）。 */
    private double[] fins(List<RaceSession.Car> cars) {
        if (fins != null) return fins;
        double[] f = new double[nc];
        finT = new double[nc];
        for (int k = 0; k < nc; k++) {
            finT[k] = cars.get(k).st.finishT;
            f[k] = Double.POSITIVE_INFINITY;
            for (int i = 0; i < n; i++)
                if (((int) at(i, k, FLAGS) & 4) != 0) {
                    f[k] = i;
                    break;
                }
        }
        return fins = f;
    }

    /** 時間 t 的順序：車在 cars 裡的位置，領先的在前（還沒扣罰時）。 */
    public int[] order(double t, List<RaceSession.Car> cars) {
        return order(clampI((int) Math.round(t * HZ)), fins(cars));
    }

    private static int find(int[] o, int k) {
        for (int i = 0; i < o.length; i++) if (o[i] == k) return i;
        return -1;
    }

    /** 整場的精彩時刻：起跑、玩家每次超車與被超車、進站、換了領先者、衝線。 */
    public List<Mark> marks(List<RaceSession.Car> cars, int me) {
        List<Mark> out = new ArrayList<>();
        if (n < HZ) return out;
        double[] fin = fins(cars);
        int[] was = null, cand = null;
        int since = 0, lead = -1, leadC = -1, leadAt = 0;
        boolean pit = false;
        for (int i = 0; i < n; i += 3) {
            double rt = blocks.get(i / FR)[i % FR * size], t = (double) i / HZ;
            if (rt >= 0 && (i < 3 || blocks.get((i - 3) / FR)[(i - 3) % FR * size] < 0) && rt < 1) out.add(new Mark(t - 2, "起跑", me));
            boolean p = ((int) at(i, me, FLAGS) & 1) != 0 && rt > 5;
            if (p && !pit && i < fin[me]) out.add(new Mark(t - 2, "進站", me));
            pit = p;
            if (rt < 12) continue; // 起跑後的混戰只算一段
            int[] o = order(i, fin);
            if (was == null) {
                was = cand = o;
                lead = leadC = o[0];
            }
            int r = find(o, me), r0 = find(was, me);
            if (r != find(cand, me)) since = i;
            cand = o;
            if (r != r0 && i - since >= HZ * 2 && since < fin[me]) { // 新的名次維持兩秒才算
                StringBuilder who = new StringBuilder();
                int cnt = 0;
                for (int k = 0; k < nc; k++) {
                    if (k == me || find(was, k) < r0 == find(o, k) < r) continue;
                    if (cnt++ == 0) who.append(cars.get(k).name);
                }
                String w = who + (cnt > 1 ? " 等 " + cnt + " 台" : "");
                out.add(new Mark((double) since / HZ - 4, r < r0 ? "超越 " + w + "，升到 P" + (r + 1) : "被 " + w + " 超過，掉到 P" + (r + 1), me));
                was = o;
            } else if (r == r0) was = o;
            if (o[0] != leadC) {
                leadC = o[0];
                leadAt = i;
            }
            if (leadC != lead && i - leadAt >= HZ * 2) {
                if (leadC != me && lead != me && i < fin[leadC]) out.add(new Mark((double) leadAt / HZ - 4, cars.get(leadC).name + " 取得領先", leadC));
                lead = leadC;
            }
        }
        int win = -1;
        for (int k = 0; k < nc; k++) if (fin[k] < n && (win < 0 || finT[k] < finT[win])) win = k;
        if (win >= 0 && win != me) out.add(new Mark(fin[win] / HZ - 5, cars.get(win).name + " 率先衝線", win));
        if (fin[me] < n) out.add(new Mark(fin[me] / HZ - 5, "你衝線 · P" + (find(order(n - 1, fin), me) + 1), me));
        out.sort((a, b) -> Double.compare(a.t, b.t));
        return out;
    }
}
