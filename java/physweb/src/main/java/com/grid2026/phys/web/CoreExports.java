package com.grid2026.phys.web;

import com.grid2026.phys.ai.RacingLine;
import com.grid2026.phys.ai.World;
import com.grid2026.phys.car.CarCore;
import com.grid2026.phys.car.CarState;
import com.grid2026.phys.race.Events;
import com.grid2026.phys.race.Formation;
import com.grid2026.phys.race.Race;
import com.grid2026.phys.track.TrackData;
import com.grid2026.phys.util.JsMath;
import org.teavm.jso.JSBody;
import org.teavm.jso.JSByRef;
import org.teavm.jso.JSFunctor;
import org.teavm.jso.JSObject;

/**
 * 遊戲核心在網頁裡的入口（TeaVM 編譯後成為 js/core-java.js，由 js/corebridge.js 啟動與呼叫）。
 *
 * <p>啟動時（JS 呼叫 gridCoreMain()）在 window.GridJ 放上下列函式與共用陣列（Float64Array，與 Java 的 double[] 是同一塊記憶體，不需要複製）：
 * <ul>
 *   <li>{@code GridJ.names}／{@code GridJ.slot}：每台車資料的欄位順序與長度（{@link CarState#NAMES}）。</li>
 *   <li>{@code GridJ.alloc(n)} → {@code GridJ.buf}：n 台車的資料。比賽中這塊陣列就是車子的狀態本身：JS 每一步只寫入玩家的輸入與設定、讀回畫面要用的值。</li>
 *   <li>{@code GridJ.trackAlloc(n)} → {@code GridJ.tbuf}，JS 把賽道資料寫進去後呼叫 {@code GridJ.loadTrack()}。</li>
 *   <li>{@code GridJ.rh}：比賽的狀態與設定（見 {@link #RH_PHASE} 起的常數）；{@code GridJ.evq}：比賽事件（{@link Events}）。</li>
 *   <li>{@code GridJ.r(op, a, b)}：比賽流程（見 {@link #race}）；{@code GridJ.w(op, a, b, c)}：賽車線、速度曲線與賽車線顏色（見 {@link #world}）。
 *       輸入輸出的陣列放在 {@code GridJ.io}（{@code GridJ.ioAlloc(n)} 配置），賽車線顏色在 {@code GridJ.sev}。</li>
 * </ul>
 */
public final class CoreExports {
    private static final TrackData TRACK = new TrackData();
    private static final CarCore CORE = new CarCore(TRACK);
    private static double[] buf = new double[CarState.SLOT];
    private static double[] tbuf = new double[1];
    private static boolean trackReady;
    private static final World WORLD = new World(TRACK, CORE);
    private static final Race RACE = new Race(TRACK, CORE, WORLD);
    private static final double[] RH = new double[64];
    private static double[] io = new double[1];
    private static final double[] SEV = new double[RacingLine.RL_W];

    // ---- GridJ.rh：Java → JS（每次呼叫 GridJ.r 之後） ----
    public static final int RH_PHASE = 0, RH_PAUSED = 1, RH_RACET = 2, RH_SIMT = 3, RH_LIGHTST = 4, RH_LIGHTSON = 5, RH_GOT = 6, RH_ENDT = 7,
            RH_FORM_ON = 8, RH_FORM_T = 9, RH_FORM_ALLT = 10, RH_FORM_PARKT = 11, RH_FORM_WRONG = 12, RH_FORM_CUE = 13, RH_FORM_OTWARN = 14,
            RH_FASTEST_T = 15, RH_FASTEST_K = 16, RH_BESTSEC = 17, RH_PK = 20, RH_N = 21, RH_RAN = 22, RH_ZERO_CLUTCH = 23,
            RH_X0 = 24, RH_Y0 = 25, RH_Z0 = 26, RH_H0 = 27, RH_V0 = 28, RH_SPIN0 = 29, RH_STEER0 = 30, RH_OFF0 = 31, RH_BRK0 = 32, RH_FORM_MODE = 33;
    // ---- GridJ.rh：JS → Java（開始比賽前；有 * 的每一步都讀） ----
    public static final int RH_IN_RACE = 40, RH_IN_LAPS = 41, RH_IN_TTFLY = 42, RH_IN_FORM = 43, RH_IN_TUT = 44 /* * */, RH_IN_AUTOPIT = 45 /* * */,
            RH_IN_TTREC = 46 /* * */, RH_IN_OTDET = 47, RH_IN_GRIDLINE = 48, RH_IN_HW = 49, RH_IN_PITL0 = 50, RH_IN_PITL1 = 51, RH_IN_PITMID = 52,
            RH_IN_AIPHYS = 53, RH_IN_CLUTCH = 54 /* * */;

    @JSFunctor
    public interface IntFn extends JSObject {
        void call(int a);
    }

    @JSFunctor
    public interface VoidFn extends JSObject {
        void call();
    }

    @JSFunctor
    public interface QueryFn extends JSObject {
        double call(int op, double a, double b, double c);
    }

    @JSBody(params = {"names", "slot"}, script = "window.GridJ={names:names,slot:slot,ready:false};")
    private static native void init(String names, int slot);

    // TeaVM 只在參數宣告成函式介面本身時，才把 Java lambda 轉成 JavaScript 函式，所以每種介面各一個
    @JSBody(params = {"k", "f"}, script = "window.GridJ[k]=f;")
    private static native void put(String k, IntFn f);

    @JSBody(params = {"k", "f"}, script = "window.GridJ[k]=f;")
    private static native void put(String k, VoidFn f);

    @JSBody(params = {"k", "f"}, script = "window.GridJ[k]=f;")
    private static native void put(String k, QueryFn f);

    @JSBody(params = {"k", "a"}, script = "window.GridJ[k]=a;")
    private static native void expose(String k, @JSByRef double[] a);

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
        expose("buf", buf);
        expose("rh", RH);
        expose("io", io);
        expose("sev", SEV);
        expose("evq", RACE.ev.q);
        put("ioAlloc", (IntFn) n -> {
            io = new double[Math.max(1, n)];
            expose("io", io);
        });
        put("alloc", (IntFn) n -> {
            buf = new double[Math.max(1, n) * CarState.SLOT];
            expose("buf", buf);
        });
        put("trackAlloc", (IntFn) n -> {
            tbuf = new double[Math.max(1, n)];
            expose("tbuf", tbuf);
        });
        put("loadTrack", (VoidFn) () -> {
            TRACK.load(tbuf);
            trackReady = true;
            tbuf = new double[1];
            expose("tbuf", tbuf);
        });
        put("w", (QueryFn) CoreExports::world);
        put("r", (QueryFn) (op, a, b, c) -> race(op, a, b));
        ready();
    }

    // ================= 比賽流程 =================
    private static void readSettings() {
        Race r = RACE;
        r.modeRace = RH[RH_IN_RACE] != 0;
        r.tt = !r.modeRace;
        r.laps = (int) RH[RH_IN_LAPS];
        r.ttFly = RH[RH_IN_TTFLY] != 0;
        r.formMode = (int) RH[RH_IN_FORM];
        r.otdet = RH[RH_IN_OTDET];
        r.gridLine = RH[RH_IN_GRIDLINE];
        r.hw = RH[RH_IN_HW];
        r.pitL0 = RH[RH_IN_PITL0];
        r.pitL1 = RH[RH_IN_PITL1];
        r.pitMid = RH[RH_IN_PITMID];
        r.aiPhys = RH[RH_IN_AIPHYS] != 0;
        readLive();
    }

    private static void readLive() {
        Race r = RACE;
        r.tut = RH[RH_IN_TUT] != 0;
        r.autoPit = RH[RH_IN_AUTOPIT] != 0;
        r.ttRec = RH[RH_IN_TTREC];
        r.cin = RH[RH_IN_CLUTCH] != 0;
    }

    private static void writeHeader() {
        Race r = RACE;
        Formation f = r.form;
        RH[RH_PHASE] = r.phase;
        RH[RH_PAUSED] = r.paused ? 1 : 0;
        RH[RH_RACET] = r.raceT;
        RH[RH_SIMT] = r.simT;
        RH[RH_LIGHTST] = r.lightsT;
        RH[RH_LIGHTSON] = r.lightsOn;
        RH[RH_GOT] = r.goT;
        RH[RH_ENDT] = r.endTimer;
        RH[RH_FORM_ON] = f.on ? 1 : 0;
        RH[RH_FORM_T] = f.t;
        RH[RH_FORM_ALLT] = f.allT;
        RH[RH_FORM_PARKT] = f.parkT;
        RH[RH_FORM_WRONG] = f.wrong;
        RH[RH_FORM_CUE] = f.cue;
        RH[RH_FORM_OTWARN] = f.otWarn ? 1 : 0;
        RH[RH_FORM_MODE] = f.mode;
        RH[RH_FASTEST_T] = r.timing.fastestT;
        RH[RH_FASTEST_K] = r.timing.fastestK;
        for (int k = 0; k < 3; k++) RH[RH_BESTSEC + k] = r.timing.bestSec[k];
        RH[RH_PK] = r.pk;
        RH[RH_N] = r.n;
        RH[RH_RAN] = r.ran ? 1 : 0;
        RH[RH_ZERO_CLUTCH] = r.zeroClutch ? 1 : 0;
        RH[RH_X0] = r.x0;
        RH[RH_Y0] = r.y0;
        RH[RH_Z0] = r.z0;
        RH[RH_H0] = r.h0;
        RH[RH_V0] = r.v0;
        RH[RH_SPIN0] = r.spin0 ? 1 : 0;
        RH[RH_STEER0] = r.steer0;
        RH[RH_OFF0] = r.off0 ? 1 : 0;
        RH[RH_BRK0] = r.brk0;
        if (r.ev.grown) {
            r.ev.grown = false;
            expose("evq", r.ev.q);
        }
    }

    private static double[] ioAtLeast(int len) {
        if (io.length < len) {
            io = new double[len];
            expose("io", io);
        }
        return io;
    }

    /**
     * 比賽流程（GridJ.r）：
     * <ul>
     *   <li>0 發車格：io = [種子, 車數, 玩家位置, 難度, 正賽, 發車線, 半寬, 每台車 (車隊, 第幾台, 速度)…]，結果依順位寫回 io（每台 8 格，見
     *       {@link Race#grid}），回傳車數。之前要先傳入賽車線與速度曲線（{@code w(6)}）。</li>
     *   <li>1 開始：GridJ.buf 裡已放好 a 台車；設定在 GridJ.rh 的輸入欄位。</li>
     *   <li>2 一步（a = 時間步長）。3 暫停（a = 1）／繼續（a = 0）。4 退出（回到選單）。5 暖胎圈接手。</li>
     *   <li>6 目前名次與差距寫進 io（2n 格）。7 結算順序寫進 io（n 格）。8 教學：把玩家的車放到 s = a。9 卡住時回到賽道中央。</li>
     * </ul>
     * 每次呼叫後 GridJ.rh 的輸出欄位與 GridJ.evq 都是最新的。
     */
    private static double race(int op, double a, double b) {
        Race r = RACE;
        double ret = 0;
        switch (op) {
            case 0: {
                double[] in = slice(io, 0, io.length);
                int ne = (int) in[1];
                ioAtLeast(Math.max(in.length, 8 * ne));
                ret = r.grid(in, io);
                break;
            }
            case 1:
                if (!trackReady) return -1;
                readSettings();
                r.start(buf, (int) a);
                break;
            case 2:
                readLive();
                WORLD.buf = buf;
                r.step(a);
                break;
            case 3:
                r.ev.clear();
                r.pause(a != 0);
                break;
            case 4:
                r.quit();
                break;
            case 5:
                readLive();
                r.takeover();
                break;
            case 6:
                if (r.n == 0) break;
                WORLD.loadAll();
                r.timing.order(ioAtLeast(2 * r.n));
                break;
            case 7:
                if (r.n == 0) break;
                WORLD.loadAll();
                r.timing.results(ioAtLeast(r.n));
                WORLD.storeAll();
                break;
            case 8:
                r.ev.clear();
                r.place(a);
                break;
            case 9:
                r.ev.clear();
                r.reset();
                break;
            default:
                return Double.NaN;
        }
        writeHeader();
        return ret;
    }

    // ================= 賽車線、速度曲線 =================
    /**
     * <ul>
     *   <li>6 傳入賽車線與速度曲線：io = [N, 車隊數, LINE…, KS…, GR…, 各車隊速度曲線…]；</li>
     *   <li>7 計算賽車線：io = [PX, PZ, NX, NZ, HWA, K]（各 a 個），b = DS，結果寫進 io[0..a)；</li>
     *   <li>8 計算速度曲線：io = [KS, GR]（賽道需已載入），a = 抓地倍率、b = 動力倍率，結果寫進 io[0..N)；</li>
     *   <li>9 賽車線顏色：車隊 a 的速度曲線、車速 b、所在取樣點 c，抓地倍率在 io[0]，結果寫進 GridJ.sev。</li>
     * </ul>
     */
    private static double world(int op, double a, double b, double c) {
        switch (op) {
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
}
