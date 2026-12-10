package com.grid2026.phys.web;

import com.grid2026.phys.util.JsMath;

import com.grid2026.phys.ai.RacingLine;
import com.grid2026.phys.ai.World;
import com.grid2026.phys.car.CarCore;
import com.grid2026.phys.car.CarState;
import com.grid2026.phys.track.TrackData;
import org.teavm.jso.JSBody;
import org.teavm.jso.JSByRef;
import org.teavm.jso.JSFunctor;
import org.teavm.jso.JSObject;

/**
 * 物理核心在網頁裡的入口（TeaVM 編譯後成為 js/core-java.js）。
 *
 * <p>啟動時（JS 呼叫 gridCoreMain()）在 window.GridJ 放上下列函式與共用陣列：
 * <ul>
 *   <li>{@code GridJ.names}／{@code GridJ.slot}：每台車資料的欄位順序與長度（{@link CarState#NAMES}）。</li>
 *   <li>{@code GridJ.alloc(n)}：配置 n 台車的共用陣列，放在 {@code GridJ.buf}（Float64Array，與 Java 的 double[] 是同一塊記憶體，
 *       JS 寫入後 Java 直接讀，不需要複製）。</li>
 *   <li>{@code GridJ.trackAlloc(n)} → {@code GridJ.tbuf}，JS 把賽道資料寫進去後呼叫 {@code GridJ.loadTrack()}。</li>
 *   <li>{@code GridJ.controls(k)}：第 k 台車的操作處理；{@code GridJ.physics(k, n)}：第 k 台起連續 n 台車各走一步物理。</li>
 *   <li>{@code GridJ.query(op, a, b, c)}：賽道查詢（對照測試用），結果在回傳值與 {@code GridJ.qres}。</li>
 *   <li>第 3 階段（電腦車、碰撞、暖胎圈、賽車線）：{@code GridJ.wh} 是每一步的環境（見 {@link #header}），{@code GridJ.buf} 放全部的車；
 *       {@code GridJ.w(op, a, b, c)} 執行一項（見 {@link #world}）。車子越過計時點時 Java 呼叫 {@code GridJ.onTiming(k, prevS)}。
 *       賽車線、速度曲線與暖胎圈速度的輸入輸出放在 {@code GridJ.io}（{@code GridJ.ioAlloc(n)} 配置），賽車線顏色在 {@code GridJ.sev}。</li>
 * </ul>
 */
public final class CoreExports {
    private static final TrackData TRACK = new TrackData();
    private static final CarCore CORE = new CarCore(TRACK);
    private static final CarState CAR = new CarState();
    private static final TrackData.At AT = new TrackData.At();
    private static final TrackData.Pos POS = new TrackData.Pos();
    private static double[] buf = new double[CarState.SLOT];
    private static double[] tbuf = new double[1];
    private static final double[] QRES = new double[8];
    private static boolean trackReady;
    private static final World WORLD = new World(TRACK, CORE);
    private static final double[] WH = new double[16];
    private static double[] io = new double[1];
    private static final double[] SEV = new double[RacingLine.RL_W];

    @JSFunctor
    public interface IntFn extends JSObject {
        void call(int a);
    }

    @JSFunctor
    public interface Int2Fn extends JSObject {
        void call(int a, int b);
    }

    @JSFunctor
    public interface VoidFn extends JSObject {
        void call();
    }

    @JSFunctor
    public interface QueryFn extends JSObject {
        double call(int op, double a, double b, double c);
    }

    @JSBody(params = {"k", "p"}, script = "window.GridJ.onTiming(k,p);")
    private static native void jsTiming(int k, double p);

    @JSBody(params = {"names", "slot"}, script = "window.GridJ={names:names,slot:slot,ready:false};")
    private static native void init(String names, int slot);

    // TeaVM 只在參數宣告成函式介面本身時，才把 Java lambda 轉成 JavaScript 函式，所以每種介面各一個
    @JSBody(params = {"k", "f"}, script = "window.GridJ[k]=f;")
    private static native void put(String k, IntFn f);

    @JSBody(params = {"k", "f"}, script = "window.GridJ[k]=f;")
    private static native void put(String k, Int2Fn f);

    @JSBody(params = {"k", "f"}, script = "window.GridJ[k]=f;")
    private static native void put(String k, VoidFn f);

    @JSBody(params = {"k", "f"}, script = "window.GridJ[k]=f;")
    private static native void put(String k, QueryFn f);

    @JSBody(params = {"a"}, script = "window.GridJ.buf=a;")
    private static native void exposeBuf(@JSByRef double[] a);

    @JSBody(params = {"a"}, script = "window.GridJ.tbuf=a;")
    private static native void exposeTrack(@JSByRef double[] a);

    @JSBody(params = {"a"}, script = "window.GridJ.qres=a;")
    private static native void exposeQres(@JSByRef double[] a);

    @JSBody(params = {"a"}, script = "window.GridJ.wh=a;")
    private static native void exposeWh(@JSByRef double[] a);

    @JSBody(params = {"a"}, script = "window.GridJ.io=a;")
    private static native void exposeIo(@JSByRef double[] a);

    @JSBody(params = {"a"}, script = "window.GridJ.sev=a;")
    private static native void exposeSev(@JSByRef double[] a);

    @JSBody(script = "window.GridJ.ready=true;")
    private static native void ready();

    @JSBody(params = {"a", "b"}, script = "return Math.hypot(a, b);")
    private static native double jsHypot(double a, double b);

    @JSBody(params = {"x"}, script = "return Math.fround(x);")
    private static native double jsFround(double x);

    public static void main(String[] args) {
        JsMath.HYPOT = CoreExports::jsHypot;
        JsMath.F32 = CoreExports::jsFround;
        init(CarState.NAMES, CarState.SLOT);
        exposeBuf(buf);
        exposeQres(QRES);
        exposeWh(WH);
        exposeIo(io);
        exposeSev(SEV);
        WORLD.timing = (k, p) -> jsTiming(k, p);
        put("ioAlloc", (IntFn) n -> {
            io = new double[Math.max(1, n)];
            exposeIo(io);
        });
        put("w", (QueryFn) CoreExports::world);
        put("alloc", (IntFn) n -> {
            buf = new double[Math.max(1, n) * CarState.SLOT];
            exposeBuf(buf);
        });
        put("trackAlloc", (IntFn) n -> {
            tbuf = new double[Math.max(1, n)];
            exposeTrack(tbuf);
        });
        put("loadTrack", (VoidFn) () -> {
            TRACK.load(tbuf);
            trackReady = true;
            tbuf = new double[1];
            exposeTrack(tbuf);
        });
        put("controls", (IntFn) k -> {
            int o = k * CarState.SLOT;
            CAR.load(buf, o);
            CORE.controls(CAR);
            CAR.store(buf, o);
        });
        put("physics", (Int2Fn) (k, n) -> {
            if (!trackReady) return;
            for (int i = k; i < k + n; i++) {
                int o = i * CarState.SLOT;
                CAR.load(buf, o);
                CORE.physics(CAR);
                CAR.store(buf, o);
            }
        });
        put("query", (QueryFn) CoreExports::query);
        ready();
    }

    /**
     * 每一步的環境（JS 寫進 GridJ.wh）：0 車數、1 raceT、2 simT、3 第一彎 T1S、4 暖胎圈時間、5 OT 偵測點（-1 = 無）、6 正賽、
     * 7 比賽中（state === 'race'）、8 暖胎圈中、9 教學、10 電腦車走物理、11 世界事件（輸出）、12 時間步長。
     */
    private static double header() {
        WORLD.setCars(buf, (int) WH[0]);
        WORLD.raceT = WH[1];
        WORLD.simT = WH[2];
        WORLD.t1s = WH[3];
        WORLD.formT = WH[4];
        WORLD.otdet = WH[5];
        WORLD.modeRace = WH[6] != 0;
        WORLD.live = WH[7] != 0;
        WORLD.formOn = WH[8] != 0;
        WORLD.tut = WH[9] != 0;
        WORLD.aiPhys = WH[10] != 0;
        WORLD.ev = 0;
        WORLD.loadAll();
        return WH[12];
    }

    private static void done() {
        WORLD.storeAll();
        WH[11] = WORLD.ev;
    }

    /**
     * 第 3 階段的功能：
     * <ul>
     *   <li>0 碰撞預測（移動前）、1 全部電腦車走一步、2 碰撞處理（移動後）；</li>
     *   <li>3 第 a 台（玩家）在格內時由電腦處理（回傳 1 = 已處理）、4 第 a 台由電腦帶跑（結果在 uThr／uBrk／steer／faThr）；</li>
     *   <li>5 暖胎圈速度曲線（桿位車隊 a），結果也寫進 io[0..N)；</li>
     *   <li>6 傳入賽車線與速度曲線：io = [N, 車隊數, LINE…, KS…, GR…, 各車隊速度曲線…]；</li>
     *   <li>7 計算賽車線：io = [PX, PZ, NX, NZ, HWA, K]（各 a 個），b = DS，結果寫進 io[0..a)；</li>
     *   <li>8 計算速度曲線：io = [KS, GR]（賽道需已載入），a = 抓地倍率、b = 動力倍率，結果寫進 io[0..N)；</li>
     *   <li>9 賽車線顏色：車隊 a 的速度曲線、車速 b、所在取樣點 c，抓地倍率在 io[0]，結果寫進 GridJ.sev。</li>
     * </ul>
     */
    private static double world(int op, double a, double b, double c) {
        switch (op) {
            case 0: {
                double dt = header();
                WORLD.contactPredict(dt);
                done();
                return 0;
            }
            case 1: {
                double dt = header();
                WORLD.aiStep(dt);
                done();
                return 0;
            }
            case 2: {
                double dt = header();
                WORLD.contactResolve(dt);
                done();
                return 0;
            }
            case 3: {
                double dt = header();
                boolean r = WORLD.formPlayerHold((int) a, dt);
                done();
                return r ? 1 : 0;
            }
            case 4: {
                double dt = header();
                WORLD.formDrive((int) a, dt);
                done();
                return 0;
            }
            case 5: {
                WORLD.formInit((int) a);
                double[] f = WORLD.fp;
                if (io.length < f.length) {
                    io = new double[f.length];
                    exposeIo(io);
                }
                System.arraycopy(f, 0, io, 0, f.length);
                return f.length;
            }
            case 6: {
                int N = (int) io[0], T = (int) io[1], k = 2;
                WORLD.line = slice(io, k, N);
                k += N;
                WORLD.ks = slice(io, k, N);
                k += N;
                WORLD.gr = slice(io, k, N);
                k += N;
                WORLD.prof = new double[T][];
                for (int t = 0; t < T; t++) {
                    WORLD.prof[t] = slice(io, k, N);
                    k += N;
                }
                return k;
            }
            case 7: {
                int N = (int) a;
                double[] px = slice(io, 0, N), pz = slice(io, N, N), nx = slice(io, 2 * N, N), nz = slice(io, 3 * N, N), hwa = slice(io, 4 * N, N), kk = slice(io, 5 * N, N);
                double[] ln = RacingLine.line(N, b, px, pz, nx, nz, hwa, kk);
                System.arraycopy(ln, 0, io, 0, N);
                return N;
            }
            case 8: {
                if (!trackReady) return -1;
                int N = TRACK.n;
                double[] ks = slice(io, 0, N), gr = slice(io, N, N);
                double[] p = RacingLine.profile(TRACK, ks, gr, a, b);
                System.arraycopy(p, 0, io, 0, N);
                return N;
            }
            case 9: {
                double[] p = WORLD.prof[(int) a];
                RacingLine.severity(p, TRACK.n, TRACK.ds, b, (int) c, io[0], SEV);
                return 0;
            }
            default:
                return Double.NaN;
        }
    }

    private static double[] slice(double[] a, int from, int len) {
        double[] r = new double[len];
        System.arraycopy(a, from, r, 0, len);
        return r;
    }

    /** 賽道查詢：0 = groundY(s, d)、1 = groundAt(x, z, guess)、2 = trackPos(x, z, guess)、3 = at(s, d)、4 = lerpS(VK, s)、5 = hwAt(s)。 */
    private static double query(int op, double a, double b, double c) {
        switch (op) {
            case 0:
                return TRACK.groundY(a, b);
            case 1:
                return TRACK.groundAt(a, b, (int) c);
            case 2: {
                TrackData.Pos p = TRACK.trackPos(a, b, (int) c, POS);
                QRES[0] = p.s;
                QRES[1] = p.d;
                QRES[2] = p.i;
                QRES[3] = p.t;
                QRES[4] = p.tx;
                QRES[5] = p.tz;
                return p.s;
            }
            case 3: {
                TrackData.At p = TRACK.at(a, b, AT);
                QRES[0] = p.x;
                QRES[1] = p.z;
                QRES[2] = p.y;
                QRES[3] = p.h;
                QRES[4] = p.i;
                return p.y;
            }
            case 4:
                return TRACK.lerpS(TRACK.vk, a);
            case 5:
                return TRACK.hwAt(a);
            default:
                return Double.NaN;
        }
    }
}
