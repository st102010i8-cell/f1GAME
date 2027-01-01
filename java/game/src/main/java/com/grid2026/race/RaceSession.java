package com.grid2026.race;

import com.grid2026.ai.RacingLine;
import com.grid2026.ai.SafetyCar;
import com.grid2026.ai.World;
import com.grid2026.bridge.Js;
import com.grid2026.bridge.Storage;
import com.grid2026.car.CarCore;
import com.grid2026.car.CarState;
import com.grid2026.car.Phy;
import com.grid2026.car.Team;
import com.grid2026.energy.Ers;
import com.grid2026.render.CarModel;
import com.grid2026.render.PitCrew;
import com.grid2026.save.Awards;
import com.grid2026.save.Career;
import com.grid2026.save.GhostStore;
import com.grid2026.save.Leaderboard;
import com.grid2026.save.Medals;
import com.grid2026.save.Season;
import com.grid2026.save.Settings;
import com.grid2026.track.TrackData;
import com.grid2026.tyre.Tyres;
import com.grid2026.util.Fmt;
import com.grid2026.util.JsMath;
import com.grid2026.util.Rng;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 一場比賽（原 js/state.js spawnCars、js/corebridge.js、js/screens.js startRaceNow 的比賽部分）。
 *
 * <p>比賽本身（流程、物理、電腦車、計時、判罰）都在 {@link Race}；這個類別負責：
 * <ul>
 *   <li>建立核心物件（賽車線、曲率、坡度、每個車隊的速度曲線），排發車格，造車，把每台車的起始狀態寫進共用陣列
 *       （寫入方式與原版 packCar／packAI 完全相同，沒設定的欄位放 NaN）；</li>
 *   <li>每一步寫入玩家的輸入與設定、跑一步、記下上一步的位置（畫面內插用）；</li>
 *   <li>把比賽事件轉成無線電、提示、震動、紅燈、存檔（原 raceEvents，文字與原版相同）。</li>
 * </ul>
 */
public final class RaceSession {
    /** 畫面這一側要做的事（由 ui 套件實作）。 */
    public interface Ui {
        void radio(String msg, String key, double cool);

        void toast(String msg);

        /** 判罰（4.0.0-alpha.6）：完整原因，蓋過其他無線電與提示立刻顯示。 */
        void verdict(String msg); // 會唸出來：目前只有安全車出動、進站、綠旗

        /** 犯規與判罰：和 verdict 一樣馬上顯示，但不唸出來（玩家要求）。 */
        void foul(String msg);

        /** 紅燈亮 n 盞（畫面上的燈與門架上的燈）。 */
        void lamps(int n);

        /** 顯示或藏起畫面上的起跑燈。 */
        void startLights(boolean on);

        void buzz(int... pattern);

        /** 玩家的車碰撞（手把震動用）。 */
        void bump();

        /** 進入結算。 */
        void results();

        /** 暖胎圈的提示列要重畫。 */
        void formHud();

        /** 群眾聲："go" 或 "finish"。 */
        void crowd(String kind);
    }

    /** 一台車在畫面這一側的資料：模型、名字、上一步的位置（內插用）、畫出來的姿態。 */
    public static final class Car {
        public final Team team;
        public final int ti, num, k;
        public final String name, code;
        public final boolean me;
        public final CarModel model;
        /** Java 核心裡這台車的狀態（每一步更新）。 */
        public CarState st;
        /** 上一步的位置與姿態（原 c.px、c.py…；hasPrev = 已經跑過一步）。 */
        public double px, py, pz, ph, ppitch, proll;
        public boolean hasPrev;
        /** 畫出來的位置與姿態（原 c.r）。 */
        public double rx, ry, rz, rh, rpitch, rroll;
        public double wheelRot;
        /** 遠距離細節是否藏起來（-1 = 還沒決定）。 */
        public int lodFar = -1;
        public int lastPos;
        /** 3.5：電腦車的車身動態（畫面用）：上一格的速度、平滑後的縱向／側向加速度、車身俯仰與側傾、震動、晃動的時間。 */
        public double visV = Double.NaN, visA, visLat, visPitch, visRoll, visT, visSmoke, visB, visSpark, visBurst, visSpray, visDirt;
        /** 四個輪子的胎痕接到哪裡（{@code render.TyreMarks}）。 */
        public double[] visMark;
        /** 3.5.1：上一步「被推開還沒畫出來的位移」（內插用，見 World.fx 的 3、4）。 */
        public double pshX, pshZ;

        Car(Team team, int ti, int k, String name, String code, boolean me, CarModel model) {
            this.team = team;
            this.ti = ti;
            this.k = k;
            this.num = CarNumber.of(ti, k);
            this.name = name;
            this.code = code;
            this.me = me;
            this.model = model;
        }
    }

    /** 玩家的輸入（原 js/state.js 的 input，加上 xPress、shiftReq、otOn）。 */
    public static final class Input {
        public double tL, tR, clutchK, clutchT, thrK, brkK, left, right, ot, thrT, brkT, steerT;
        public boolean steerTOn;
        public double thr;
        public boolean xPress, otOn;
        public int shiftReq;

        public void clear() {
            thrK = brkK = left = right = ot = thrT = brkT = 0;
        }
    }

    public final TrackData T;
    public final CarCore core;
    public final World world;
    public final Race race;
    public final Ui ui;
    public final Input input = new Input();
    public final List<Car> cars = new ArrayList<>();
    public Car player;
    public double[] buf = new double[0];
    /** 整場的錄影（4.0.0-alpha.17，賽後重播用；計時賽與教學沒有）。 */
    public ReplayTape tape;
    /** 這場比賽的亂數種子。 */
    public double seed;
    /** 計時賽的賽道紀錄（傳給核心判定新紀錄）。 */
    public double ttRec = Double.NaN;
    /** 教學進行中。 */
    public boolean tut;
    /** 3.6：計時賽的幽靈車：正在追的那一圈（沒有是 null）、錄製中的、剛跑完還沒決定要不要存的。 */
    public Ghost ghost;
    /** 4.0.0-alpha.131：朋友的幽靈車（沒有是 null），以及這條賽道要不要追他。 */
    private Ghost friend;
    private boolean chaseFriend;
    private final Ghost.Recorder ghRec = new Ghost.Recorder();
    private Ghost lapDone;
    /** 4.0.0-alpha.11：遙測比較：剛跑完的一圈（還沒跑完是 null）、跑完那一刻的最快圈（沒有是 null）、那一圈算不算成績。 */
    public Ghost telLap, telRef;
    public boolean telValid;
    /** 結果（Timing.results 的順序）。 */
    public final List<Car> results = new ArrayList<>();
    private double offWarned = -99;
    private double[] io = new double[256];
    private final Map<String, Double> radioCool = new HashMap<>();

    private static final Map<String, Integer> F = new HashMap<>();

    static {
        String[] names = com.grid2026.util.Str.split(CarState.NAMES, ',');
        for (int i = 0; i < names.length; i++) F.put(names[i], i);
    }

    private static int f(String name) {
        Integer i = F.get(name);
        if (i == null) throw new IllegalStateException("core field missing: " + name);
        return i;
    }

    // 常用欄位的位置
    private static final int FX = f("x"), FZ = f("z"), FY = f("y"), FH = f("h"), FTHRK = f("thrK"), FTHRRAMP = f("thrRamp"), FTHRT = f("thrT"), FBRKK = f("brkK"),
            FBRKT = f("brkT"), FSTEERD = f("steerD"), FSTEERT = f("steerT"), FSTEERTON = f("steerTOn"), FUXPRESS = f("uXPress"), FUSHIFT = f("uShift"), FUOTON = f("uOtOn");

    /** 建立核心物件：賽道 T 已由 TrackBuilder 建好（含賽車線、曲率、坡度）；每個車隊的速度曲線在這裡算（原 PROFILES）。 */
    public RaceSession(TrackData T, Ui ui) {
        this.T = T;
        this.ui = ui;
        core = new CarCore(T);
        world = new World(T, core);
        race = new Race(T, core, world);
        world.line = T.line;
        world.ks = T.ks;
        world.gr = T.gr;
        world.prof = new double[Team.ALL.length][];
        profiles(1);
    }

    /** 每個車隊的速度曲線；grip = 路面的抓地倍率（濕路面小於 1）。 */
    private void profiles(double grip) {
        for (int t = 0; t < Team.ALL.length; t++) {
            double[] p = RacingLine.profile(T, T.ks, T.gr, Team.ALL[t].grip * grip, Team.ALL[t].power);
            for (int i = 0; i < p.length; i++) p[i] = JsMath.f32(p[i]);
            world.prof[t] = p;
        }
    }

    /** 這一場的路面多濕：0 乾、1 雨後濕地、2 下雨（4.0.0-alpha.96）；開賽時決定。 */
    public int wet;
    /** 路面的抓地倍率（用最適合的輪胎時）。 */
    public double wetK = 1;
    /** 成就用：安全車出動過；玩家在維修道裡用過自動限速（包含自動進站）。 */
    public boolean scOut, autoLim;
    /** 比賽中會變天時的天氣（4.0.0-alpha.110）；null = 整場一樣。 */
    public Sky sky;
    /** 下次進站換的胎（變天的比賽）：-1 = 車隊照路面挑，0–4 = 自己選的。 */
    public int pitPick = -1;
    /** 變天的無線電講到哪裡、玩家的輪胎不適合路面多久了、上次換算輪胎的濕度。 */
    private int skyTold;
    private double skyBad, skyW;

    /** 現在的路面抓地倍率（賽車線的煞車顏色用）；變天時用玩家車上那種胎。 */
    public double roadK() {
        return sky != null ? world.skyK(race.pk) : wetK;
    }

    /** 現在的路面濕度 0–2。 */
    public double wetNow() {
        return sky != null ? sky.wet(race.raceT) : wet;
    }

    /** 變天的比賽：進站會換上哪一種。車隊挑的是半分鐘後的路面抓地最好的；乾路面用設定裡選的乾胎。 */
    public int pitComp() {
        if (pitPick >= 0) return pitPick;
        int b = Phy.bestRoad(sky.wet(race.raceT + 30));
        if (b >= Tyres.RAIN) return b;
        int c = Tyres.index(Tyres.pick("pitTyre")), s = Tyres.index(Tyres.pick("tyre"));
        return c < Tyres.RAIN ? c : s < Tyres.RAIN ? s : 1;
    }

    /** 換下一個：車隊決定 → 軟 → 中 → 硬 → 半雨 → 全雨。 */
    public void cyclePit() {
        if (sky != null) pitPick = pitPick >= Tyres.COMP.length - 1 ? -1 : pitPick + 1;
    }

    /** 變天的比賽每一步：輪胎的抓地跟著路面變，雨要來、雨停、輪胎不適合時車隊會說。 */
    private void skyStep(double h) {
        com.grid2026.render.Weather.at(sky, race.raceT);
        double t = race.raceT, w = sky.wet(t);
        if (Math.abs(w - skyW) > .004) Phy.compounds(Tyres.hard(), skyW = w);
        if (race.phase != Race.PH_RACE || player.st.finished) return;
        if (skyTold == 0 && t > 4) {
            skyTold = 1;
            radio("天氣預報：" + Sky.change(Options.track, Options.laps), "sky", 1);
        }
        if (skyTold <= 1 && sky.on > 0 && t > sky.on - 45 && t > 6) {
            skyTold = 2;
            if (sky.on - t > 12) radio("雷達看到雨雲，大約 " + Math.round((sky.on - t) / 10) * 10 + " 秒後開始下雨", "sky", 1);
        }
        if (skyTold <= 2 && sky.on > 0 && t > sky.on + 2) {
            skyTold = 3;
            radio(sky.amount < 1 ? "開始飄小雨了，路面會慢慢變濕" : "開始下大雨了，路面會越來越滑", "sky", 1);
        }
        if (skyTold <= 3 && t > sky.off + 6) {
            skyTold = 4;
            skyBad = 0;
            radio("雨停了，路面慢慢變乾", "sky", 1);
        }
        // 只報「哪一種比較快」，要不要進站由玩家決定；同一種狀況只說一次
        int best = Phy.bestRoad(w), on = player.st.tyComp < Tyres.RAIN ? 1 : player.st.tyComp;
        if (best == on || t < 10) skyBad = 0;
        else if (skyBad >= 0 && (skyBad += h) > 5) {
            skyBad = -1;
            boolean late = race.laps - player.st.laps <= 1;
            radio(late ? "路面變了，但是只剩最後一圈，小心開完" : "以現在的路面，" + (best == 1 ? "乾胎" : Tyres.NAME[best]) + "比你的" + Tyres.NAME[(int) player.st.tyComp] + "快了，看你要不要進站", "skyTy" + best, 60);
        }
        if (skyBad < 0 && best != lastBest) skyBad = 0;
        lastBest = best;
    }

    private int lastBest = 1;

    /** 已經提醒過輪胎不適合這種路面。 */
    private boolean wetTold;

    /** 發車線的位置（原 gridLine：賽道真正的起跑線在計時線之後幾公尺）。 */
    public double gridLine() {
        double g = T.def != null ? T.def.grid : 0;
        return Double.isNaN(g) ? 0 : g;
    }

    private static double or(double v, double d) {
        return v == 0 || Double.isNaN(v) ? d : v;
    }

    private static double bb(boolean v) {
        return v ? 1 : 0;
    }

    /** 起步控制要自己踩離合器（原 clutchOn）。 */
    public boolean clutchOn() {
        return !"auto".equals(Settings.a("launch")) && !Options.solo() && !tut;
    }

    /** 自動起步：紅燈亮著時車會停住，先踩著油門也不會搶跑；燈滅後過一般人的反應時間才放開。 */
    private boolean autoHold() {
        return "auto".equals(Settings.a("launch")) && !race.tt && !tut && !race.form.on && race.raceT < AUTO_REACT;
    }

    private static final double AUTO_REACT = 0.2;

    // ================= 發車格與開始 =================
    /**
     * 新的一場比賽（原 spawnCars + startRaceNow 的比賽部分 + raceStart）：發車格由核心決定，造車，寫進共用陣列，開始。
     * pool 可以給預先造好的車（依 車隊×2+第幾台），沒有時這裡造。
     */
    public void start(Map<Integer, CarModel> pool, com.grid2026.bridge.Three.Obj3D scene) {
        PitCrew.dispose();
        for (Car c : cars) c.model.dispose();
        cars.clear();
        player = null;
        // 參賽名單：每個車隊兩台
        List<int[]> list = new ArrayList<>();
        // 3.4：出賽車數 10 台時，電腦車裡最慢的一隊（不是玩家的車隊，生涯也不是勁敵的車隊）不出賽；計時賽只有自己一台，不受影響
        int skipTeam = -1;
        if (Options.cars == 10 && !Options.tt()) {
            for (int ti = 0; ti < Team.ALL.length; ti++)
                if (ti != Options.team && !(Career.racing && ti * 2 <= Career.rivalSeat() && Career.rivalSeat() <= ti * 2 + 1) && (skipTeam < 0 || Team.ALL[ti].pace < Team.ALL[skipTeam].pace)) skipTeam = ti;
        }
        for (int ti = 0; ti < Team.ALL.length; ti++) {
            if (ti == skipTeam) continue;
            for (int k = 0; k < Team.ALL[ti].nums.length; k++) list.add(new int[] {ti, k});
        }
        {
            // 測試用（效能量測）：網址加 ?grid=20 時把參賽名單重複到 20 台（11–30 台）；平常不會用到
            String gq = Js.query("grid");
            double gn = gq == null || gq.isEmpty() ? Double.NaN : JsMath.parse(gq);
            if (gn > list.size() && gn <= 30) {
                int base = list.size();
                for (int i = 0; list.size() < (int) gn; i++) list.add(list.get(i % base).clone());
            }
        }
        int me = -1;
        for (int i = 0; i < list.size(); i++) if (list.get(i)[0] == Options.team && list.get(i)[1] == 0) {
            me = i;
            break;
        }
        String q = Options.seed != null ? Options.seed : Js.query("seed");
        double qn = q == null || q.isEmpty() ? Double.NaN : JsMath.parse(q);
        seed = Quali.on && !Double.isNaN(Quali.seed) ? Quali.seed : !Double.isNaN(qn) && !Double.isInfinite(qn) ? toUint32(qn) : Math.floor(Math.random() * 4294967296.0);
        Js.info("[race] seed " + (long) seed);
        ensureIo(Math.max(7 + 3 * list.size(), 8 * list.size()));
        io[0] = seed;
        io[1] = list.size();
        io[2] = me;
        io[3] = Options.diff;
        io[4] = Options.solo() ? 0 : 1;
        io[5] = gridLine();
        io[6] = T.hw;
        for (int i = 0; i < list.size(); i++) {
            io[7 + i * 3] = list.get(i)[0];
            io[8 + i * 3] = list.get(i)[1];
            // 電腦車跟著這條賽道的中性胎變快或變慢（玩家的車由輪胎計算）
            io[9 + i * 3] = (Team.ALL[list.get(i)[0]].pace + Career.pace(list.get(i)[0], list.get(i)[1])) * Math.sqrt(Phy.compGrip(1, tut ? 2 : Tyres.hard()));
        }
        race.startPos = Options.start;
        race.gridOrder = Quali.grid;
        race.ttBest = Leaderboard.record(T.def.id);
        double[] in = io.clone();
        int n = race.grid(in, io);
        // 排位用乾路面的速度（要和計時賽的最佳圈比），排好才換成這一場的路面
        wet = tut ? 0 : Options.wet();
        // 指定亂數種子的是效能實測：每次要一樣，不變天
        sky = !tut && !Options.solo() && Options.mix() && Options.seed == null ? new Sky(Options.track, Options.laps, seed) : null;
        pitPick = -1;
        skyTold = 0;
        skyBad = 0;
        skyW = wet;
        lastBest = Phy.bestRoad(wet);
        world.sky = sky;
        world.skyWear = Career.wear();
        com.grid2026.render.Weather.at(sky, 0);
        double wk = Phy.wetGrip(wet);
        if (wk != wetK) profiles(wetK = wk);
        if (Quali.on) qualiRivals(list, me);
        wetTold = scOut = autoLim = false;
        Tyres.rivals = Phy.bestComp(wet);
        com.grid2026.render.CameraRig.fxWorld = world; // 3.5：電腦車的車身動態（畫面）讀這場比賽的提示
        com.grid2026.render.CameraRig.fxTrack = T;
        buf = new double[Math.max(1, n) * CarState.SLOT];
        TrackData.At at = new TrackData.At();
        String pname = Settings.playerName();
        for (int gp = 0; gp < n; gp++) {
            int g = gp * 8, e = (int) io[g];
            int ti = list.get(e)[0], k = list.get(e)[1];
            Team t = Team.ALL[ti];
            boolean isMe = e == me;
            CarModel model = pool != null ? pool.remove(ti * 2 + k) : null;
            if (model == null) model = CarModel.make(t, CarNumber.of(ti, k), ti == list.get(me)[0]);
            scene.add(model.group);
            Car c = new Car(t, ti, k, isMe ? pname : Career.name(Career.driver(ti, k)), isMe ? pname : t.code, isMe, model);
            cars.add(c);
            if (isMe) player = c;
            double s0 = io[g + 1], d0 = io[g + 2];
            T.at(s0, d0, at);
            pack(gp, c, at, s0, d0, io[g + 3], io[g + 4], io[g + 5], io[g + 6], io[g + 7], gp);
        }
        input.clear();
        input.xPress = false;
        input.shiftReq = 0;
        input.otOn = false;
        radioCool.clear();
        offWarned = -99;
        // 比賽設定（原 raceStart 寫進 GridJ.rh 的部分）
        Race r = race;
        r.modeRace = !Options.solo();
        r.tt = !r.modeRace;
        r.quali = Quali.on;
        r.laps = Options.laps;
        r.mustPit = Career.racing && r.modeRace && T.hasPit ? Career.stops(Season.raced()) : 0;
        r.scMode = seedBench() || "off".equals(Options.sc) ? 0 : "always".equals(Options.sc) ? 2 : 1;
        r.judge = tut || seedBench() ? Judge.STD : Settings.judge();
        r.ttFly = r.quali || "fly".equals(Options.ttStart);
        r.formMode = "self".equals(Options.form) ? 1 : "auto".equals(Options.form) ? 2 : 0;
        if (r.modeRace && Js.query("podium") != null) r.formMode = 0; // 測試用（3.7）：?podium=N 不跑暖胎圈
        r.otdet = T.otdet;
        r.gridLine = gridLine();
        r.hw = T.hw;
        r.pitL0 = T.hasPit ? T.pitL0 : 0;
        r.pitL1 = T.hasPit ? T.pitL1 : 0;
        r.pitMid = T.hasPit ? T.pitMid : 0;
        r.aiPhys = "1".equals(Js.query("aiphys"));
        String rec = Options.tt() ? Storage.get(Leaderboard.ttKey()) : null;
        ttRec = rec == null ? Double.NaN : JsMath.parse(rec);
        Phy.compounds(tut ? 2 : Tyres.hard(), wet);
        pit2 = false;
        core.wearK = Options.solo() ? 0 : Career.wear(); // 4.0.0-alpha.84：計時賽的輪胎不磨耗（溫度照舊）
        core.absReset();
        lapAbs = false;
        liveIn();
        r.cin = false;
        r.start(buf, n);
        if (r.quali) {
            double s0 = Double.POSITIVE_INFINITY, s1 = s0, s2 = s0;
            for (Quali.Row w : Quali.rivals) {
                s0 = Math.min(s0, w.c1);
                s1 = Math.min(s1, w.c2 - w.c1);
                s2 = Math.min(s2, w.t - w.c2);
            }
            r.timing.rivalBest(Quali.pole(), s0, s1, s2);
        }
        ghRec.stop();
        lapDone = telLap = telRef = null;
        ghost = ghostMode() ? GhostStore.load(T) : null;
        if (ghost != null) ghost.prepare(T);
        loadFriend();
        events();
    }

    /** 排位賽：電腦車的成績（路面的速度曲線算好之後）。重跑時種子相同，成績也相同。 */
    private void qualiRivals(List<int[]> list, int me) {
        Quali.seed = seed;
        Quali.rivals.clear();
        double[] rs = new double[1];
        for (int e = 0; e < list.size(); e++) {
            int ti = list.get(e)[0], k = list.get(e)[1];
            if (e == me) {
                Quali.me(e, ti, k);
                continue;
            }
            rs[0] = Rng.seed(seed, 4000 + e);
            double q = (wet > 0 ? 1 : Quali.SOFT) * (1 + (Rng.next(rs, 0) * 2 - 1) * Quali.SPREAD);
            Quali.Row w = new Quali.Row();
            w.e = e;
            w.ti = ti;
            w.k = k;
            w.c1 = world.lapEst(ti, race.skills[e], T.tl / 3) * q;
            w.c2 = world.lapEst(ti, race.skills[e], T.tl * 2 / 3) * q;
            w.t = world.lapEst(ti, race.skills[e]) * q;
            Quali.rivals.add(w);
        }
    }

    // ================= 幽靈車（3.6） =================
    /** 這一場有幽靈車（計時賽，不是教學）。 */
    public boolean ghostMode() {
        return race.tt && !race.quali && !tut;
    }

    /** 讀朋友的幽靈車（比賽開始、或在排行榜換了要追誰）。 */
    public void loadFriend() {
        friend = ghostMode() ? com.grid2026.save.FriendStore.load(T) : null;
        if (friend != null) friend.prepare(T);
        chaseFriend = com.grid2026.save.FriendStore.chasing(T.def.id);
    }

    /** 正在追的那一圈：朋友的，或自己的最快圈（沒有是 null）。 */
    public Ghost chase() {
        return friend != null && chaseFriend ? friend : ghost;
    }

    /** 追朋友時：這一圈贏他幾秒、差幾秒（接在提示後面）。 */
    private String versus(double lap) {
        Ghost f = chase();
        if (f == null || !f.friend || Js.isFalse(Settings.assist(), "ghost")) return "";
        String d = Js.fixed(Math.abs(lap - f.lap), 3);
        return "0.000".equals(d) ? " · 和" + f.name + "平手" : lap < f.lap ? " · 贏過" + f.name + " " + d + " 秒" : " · 比" + f.name + "慢 " + d + " 秒";
    }

    /** 畫面這一刻的圈內時間（幽靈車跟玩家的圈同時開始）；還沒開始計時是 -1。 */
    public double ghostTime(double alpha) {
        if (!ghostMode() || player == null || player.st.laps < 0 || !(race.raceT > 0)) return -1;
        return race.raceT - player.st.lapStart - (1 - alpha) / 120;
    }

    /** 跟幽靈車的即時差距（秒，負的 = 領先）；沒有幽靈車或還沒開始計時是 NaN。 */
    public double ghostDelta() {
        double t = ghostTime(1);
        Ghost ghost = chase();
        if (ghost == null || t < 0) return Double.NaN;
        CarState p = player.st;
        double s = p.s;
        if (t < 5 && s > T.tl / 2) s -= T.tl;
        else if (t > ghost.lap * 0.5 && s < T.tl * 0.1) s += T.tl; // 快衝線時在線的附近
        return t - ghost.timeAt(s);
    }

    /** 每個物理步之後：過線開始錄、每秒 15 筆、衝線收好（只讀玩家車的狀態）。 */
    private void ghostStep(boolean line) {
        CarState p = player.st;
        if (line) {
            lapDone = p.laps >= 1 ? ghRec.end(p, p.lastLap) : null;
            if (lapDone != null) {
                telLap = lapDone;
                telRef = chase(); // 之後刷新最快圈也還是和刷新前的那一圈比
            }
            ghRec.begin(p);
        } else ghRec.step(p);
    }

    /** 有效圈跑完：需要時存成新的幽靈車（下一圈就追它）。傳回要接在提示後面的字。 */
    private String ghostKeep(double lap, double best) {
        Ghost g = lapDone;
        lapDone = null;
        if (g == null || !ghostMode()) return "";
        String me = Settings.playerName();
        if (!GhostStore.better(ghost, lap, best, me)) return "";
        boolean first = ghost == null;
        g.pb = Double.isNaN(best) || lap < best;
        g.team = Options.team;
        g.name = me;
        int ok = GhostStore.save(T, g);
        g.prepare(T);
        ghost = g;
        if (Js.isFalse(Settings.assist(), "ghost")) return "";
        if (ok > 0 && chase() != g) return ""; // 正在追朋友：提示留給和他的差距
        return ok == 0 ? " · 存檔空間不足，幽靈車沒有存到" : ok == 1 ? " · 存檔空間不足，幽靈車沒有存到油門與煞車" : first ? " · 已存成幽靈車" : " · 幽靈車已更新";
    }

    /** 效能實測每次要跑一樣的比賽：不要安全車。 */
    private static boolean seedBench() {
        return Options.seed != null || Js.query("podium") != null;
    }

    private static double toUint32(double v) {
        double m = v % 4294967296.0;
        if (m < 0) m += 4294967296.0;
        return Math.floor(m);
    }

    private void ensureIo(int len) {
        if (io.length < len) io = new double[len];
    }

    /** 一台車的起始狀態寫進共用陣列（原 packCar + packAI，與 spawnCars 給的初值相同）。 */
    private void pack(int slot, Car c, TrackData.At p, double s0, double d0, double laps, double react, double launchK, double skill, double rs, int gp) {
        double[] B = buf;
        int o = slot * CarState.SLOT;
        java.util.Arrays.fill(B, o, o + CarState.SLOT, 0);
        double nan = Double.NaN;
        // packCar
        B[o + FX] = p.x;
        B[o + FZ] = p.z;
        B[o + FY] = p.y;
        B[o + FH] = p.h;
        put(o, "v", 0);
        put(o, "yaw", 0);
        put(o, "steer", 0);
        put(o, "gear", 1);
        put(o, "shiftCut", 0);
        put(o, "rpm", 4000);
        put(o, "lrpm", 4000);
        put(o, "launchPend", 0);
        put(o, "lTr", 1);
        put(o, "lDist", 0);
        put(o, "lT", 0);
        put(o, "lPw", 1);
        put(o, "lSpin", 0);
        put(o, "idx", p.i);
        put(o, "s", T.wrapS(s0));
        put(o, "d", d0);
        put(o, "slope", nan);
        put(o, "offT", 0);
        put(o, "xmode", 0);
        put(o, "aero", 0);
        put(o, "otActive", 0);
        put(o, "otAvail", 0);
        put(o, "soc", Phy.BATT);
        put(o, "ersP", 0);
        put(o, "otBonus", nan);
        put(o, "bT", nan);
        put(o, "wallT", nan);
        put(o, "pside", nan);
        put(o, "inPit", 0);
        put(o, "pitT", nan);
        put(o, "pitDone", 0);
        put(o, "slide", nan);
        put(o, "pitch", nan);
        put(o, "roll", nan);
        put(o, "lift", nan);
        put(o, "wear", 0);
        if (c.me) {
            // 玩家：新胎（教學固定中性胎）
            put(o, "tyComp", tut ? 1 : Quali.on ? qualiTyre() : Tyres.index(Tyres.pick("tyre")));
            for (int w = 0; w < 4; w++) {
                put(o, "tyW" + w, 0);
                put(o, "tyT" + w, Tyres.T0);
            }
        } else {
            put(o, "tyComp", -1);
        }
        put(o, "tyWarned", 0);
        put(o, "teamGrip", c.me ? c.team.grip * Career.grip() : c.team.grip * wetK); // 電腦車沒有輪胎模型，濕路面直接算進抓地。生涯：玩家的車有升級
        put(o, "teamPower", c.me ? c.team.power * Career.power() : c.team.power);
        packSet(o, c);
        put(o, "ev", 0);
        // packAI
        put(o, "me", bb(c.me));
        put(o, "ti", c.ti);
        put(o, "gp", gp);
        put(o, "skill", skill);
        put(o, "react", react);
        put(o, "launchK", launchK);
        put(o, "col", d0);
        put(o, "colDone", 0);
        put(o, "lane", 0);
        put(o, "laneT", 0);
        put(o, "dT", nan);
        put(o, "phT", nan);
        put(o, "phD", nan);
        put(o, "phS", nan);
        put(o, "dv", 0);
        put(o, "dvel", 0);
        put(o, "pushT", nan);
        put(o, "laps", laps);
        put(o, "finished", 0);
        put(o, "finishT", 0);
        put(o, "fParked", 0);
        put(o, "gOn", 0);
        put(o, "fTarget", nan);
        put(o, "fGo", nan);
        put(o, "wvPh", nan);
        put(o, "wvA", nan);
        put(o, "fStuck", nan);
        put(o, "fa", 0);
        put(o, "faThr", nan);
        put(o, "rs", toUint32(rs));
    }

    /** 排位賽的輪胎：沒有另外選時用最快的（乾路面軟胎，濕路面依天氣的雨胎）。 */
    public int qualiTyre() {
        return Quali.tyre >= 0 ? Quali.tyre : wet > 0 ? Phy.bestComp(wet) : 0;
    }

    private void put(int o, String name, double v) {
        buf[o + f(name)] = v;
    }

    /** 車的設定（原 carSetupOf + packSet）：玩家 = 設定畫面的值，電腦車 = 固定值。 */
    private void packSet(int o, Car c) {
        if (!c.me) {
            put(o, "steerA", 1);
            put(o, "weight", 1);
            put(o, "dead", 10);
            put(o, "ramp", 0);
            put(o, "guard", 1);
            put(o, "aeroAuto", 1);
            put(o, "gearAuto", 1);
            put(o, "clutchOn", 0);
            put(o, "df", 0);
            put(o, "ratio", 1);
            put(o, "bias", 56);
            put(o, "charge", 2);
            put(o, "modeKW", 220);
            put(o, "pitTyre", -1);
            put(o, "boxS", 0);
            return;
        }
        double dead = Settings.an("dead");
        put(o, "steerA", or(Settings.an("steer"), 1));
        put(o, "weight", or(Settings.an("weight"), 1));
        put(o, "dead", Js.has(Settings.assist(), "dead") ? dead : 10);
        put(o, "ramp", bb(Settings.ab("ramp")));
        put(o, "guard", bb(!Js.isFalse(Settings.assist(), "guard")));
        put(o, "aeroAuto", bb(Settings.aeroAuto()));
        put(o, "gearAuto", bb("auto".equals(Settings.a("gearbox"))));
        put(o, "clutchOn", bb(clutchOn()));
        put(o, "df", or(Settings.un("df"), 0));
        put(o, "ratio", Ers.ratio(Settings.u("gearing")));
        put(o, "bias", or(Settings.un("bias"), 56));
        put(o, "charge", or(Settings.un("charge"), 2) * Career.charge());
        put(o, "modeKW", Ers.KW[ersMode()]);
        if (race.stops >= 1 && c.st.ap == 0) pit2 = true; // 第一次進站已經開出維修道
        String pt = Tyres.pick(pitKey());
        put(o, "pitTyre", sky != null ? pitComp() : pt != null && !pt.isEmpty() ? indexOfComp(pt) : -1);
        put(o, "boxS", T.hasPit ? T.pitBoxes[Options.team] : 0);
    }

    /** 已經進站一次，下一次換第二次選的輪胎。 */
    private boolean pit2;

    /** 下次進站換哪種胎的設定名稱：規定進站兩次的比賽，第二次另外選（alpha.87）。 */
    public String pitKey() {
        return pit2 && race.mustPit > 1 ? "pitTyre2" : "pitTyre";
    }

    private static int indexOfComp(String k) {
        for (int i = 0; i < Tyres.COMP.length; i++) if (Tyres.COMP[i].equals(k)) return i;
        return -1;
    }

    /** 目前的電能模式（0..3）。 */
    public static int ersMode() {
        double m = Settings.un("mode");
        return m >= 0 && m <= 3 ? (int) m : 2;
    }

    /** 4.0.0-alpha.5：剛跑完的這一圈防鎖死煞車有沒有介入過（計時賽成績的標籤）。 */
    private boolean lapAbs;

    /** 每一步都會讀的設定（原 raceLiveIn）。 */
    private void liveIn() {
        String ab = Settings.a("abs");
        core.absMode = "off".equals(ab) ? 0 : "on".equals(ab) ? 2 : 1;
        core.brkRampOn = !Js.isFalse(Settings.assist(), "brkRamp");
        race.tut = tut;
        race.autoPit = !Js.isFalse(Settings.assist(), "autoPit");
        core.pitMan = !tut && Settings.pitManual();
        if (!core.pitMan) core.limOn = false;
        race.ttRec = ttRec;
        race.cin = input.clutchK != 0 || input.clutchT != 0;
    }

    // ================= 一步 =================
    /** 一個固定時間步（原 simStep）：記下上一步的姿態、寫入輸入、跑一步、處理事件。 */
    public void step(double h) {
        if (player == null) return;
        if (sky != null) skyStep(h);
        else if (!wetTold && race.modeRace && race.raceT > 4 && race.phase == Race.PH_RACE) { // 起步的無線電講完再提醒
            wetTold = true;
            if (wet > 0 && player.st.tyComp < Tyres.RAIN) radio("路面是濕的，乾胎會打滑，進站換" + Tyres.NAME[Phy.bestComp(wet)], "wet", 99);
            else if (wet == 0 && player.st.tyComp >= Tyres.RAIN) radio("路面是乾的，雨胎磨得很快，進站換乾胎", "wet", 99);
        }
        for (int q = 0; q < cars.size(); q++) {
            Car c = cars.get(q);
            CarState s = c.st;
            c.px = s.x;
            c.py = s.y;
            c.pz = s.z;
            c.ph = s.h;
            c.pshX = world.fx(q, 3);
            c.pshZ = world.fx(q, 4);
            c.ppitch = nz(s.pitch);
            c.proll = nz(s.roll);
            c.hasPrev = true;
        }
        int o = 0;
        for (int k = 0; k < cars.size(); k++) if (cars.get(k) == player) o = k * CarState.SLOT;
        double[] B = buf;
        Input in = input;
        B[o + FTHRK] = in.thrK;
        B[o + FTHRRAMP] = in.thr;
        B[o + FTHRT] = in.thrT;
        B[o + FBRKK] = in.brkK;
        B[o + FBRKT] = in.brkT;
        if (autoHold()) {
            B[o + FTHRK] = B[o + FTHRRAMP] = B[o + FTHRT] = 0;
            B[o + FBRKK] = 1;
        }
        B[o + FSTEERD] = Math.max(in.left, in.tL) - Math.max(in.right, in.tR);
        B[o + FSTEERT] = in.steerT;
        B[o + FSTEERTON] = bb(in.steerTOn);
        B[o + FUXPRESS] = bb(in.xPress);
        B[o + FUSHIFT] = in.shiftReq;
        B[o + FUOTON] = bb(in.otOn);
        packSet(o, player);
        liveIn();
        world.buf = buf;
        if (player.st.inPit && !core.pitMan) autoLim = true;
        double laps0 = player.st.laps, done0 = player.st.nLaps;
        race.step(h);
        // 跑完一圈，或計時賽剛出發過線；掉頭開回線後再過一次的不算
        boolean line = player.st.nLaps > done0 || player.st.laps > laps0 && player.st.laps < 1;
        if (race.tt && !race.quali) ghostStep(line);
        if (line) { // 過線：這一圈的紀錄收好，重新開始記
            lapAbs = core.absLap;
            core.absLap = false;
        }
        if (race.ran) {
            in.xPress = false;
            in.shiftReq = 0;
        }
        in.otOn = B[o + FUOTON] != 0;
        in.thr = B[o + FTHRRAMP];
        if (race.zeroClutch) in.clutchK = in.clutchT = 0;
        if (!race.tt && !tut) {
            if (tape == null) tape = new ReplayTape(cars.size(), T.tl);
            tape.step(this, h);
        }
        events();
    }

    private static double nz(double v) {
        return Double.isNaN(v) ? 0 : v;
    }

    /** 核心的車狀態物件接到畫面這一側（start 之後、每次核心換了陣列之後）。 */
    private void bind() {
        for (int k = 0; k < cars.size() && k < world.cars.length; k++) cars.get(k).st = world.cars[k];
    }

    /** 重播結束：畫面這一側重新接回核心的車。 */
    public void rebind() {
        bind();
        for (Car c : cars) c.hasPrev = false;
        if (sky != null) com.grid2026.render.Weather.at(sky, race.raceT);
    }

    // ================= 指令 =================
    public void pause(boolean on) {
        race.ev.clear();
        race.pause(on);
    }

    public void quit() {
        race.quit();
        com.grid2026.render.Weather.at(null, 0);
        PitCrew.dispose();
        for (Car c : cars) c.model.dispose();
        cars.clear();
        player = null;
    }

    public void takeover() {
        if (player == null) return;
        liveIn();
        race.takeover();
        events();
    }

    /** 直接改玩家車的狀態（教學把車移到指定位置、點亮 OT 等）：先從核心讀出、改完寫回。 */
    public void editPlayer(java.util.function.Consumer<CarState> f) {
        if (player == null) return;
        world.loadAll();
        f.accept(player.st);
        world.storeAll();
    }

    public void reset() {
        if (player == null) return;
        race.ev.clear();
        race.reset();
    }

    /** 名次與與前車的差距（原 raceOrder）：out 前 n 格是車在 cars 中的位置，後 n 格是差距（NaN = 還沒有）。 */
    public double[] order() {
        int n = cars.size();
        ensureIo(2 * n);
        if (n == 0) return io;
        world.loadAll();
        race.timing.order(io);
        return io;
    }

    /** 結算順序（原 raceResults）。 */
    /** 測試用（3.7，?podium=N&pen=S）：比賽立刻結束，玩家衝線時第 rank 名、另外罰 pen 秒；3.5 秒後照正常流程結算。 */
    public void testFinish(int rank, double pen) {
        race.testFinish(rank, pen);
        events();
    }

    /** 測試用（4.0.0-alpha.6，截圖）：第 k 台車（-1 = 玩家）記一筆判罰。 */
    public void testRule(int k, int type, int o) {
        world.loadAll();
        race.ev.clear();
        race.rules.test(k < 0 ? cars.indexOf(player) : k, type, o);
        world.storeAll();
        events();
    }

    public List<Car> computeResults() {
        results.clear();
        int n = cars.size();
        if (n == 0) return results;
        ensureIo(n);
        world.loadAll();
        race.timing.results(io);
        world.storeAll();
        for (int k = 0; k < n; k++) results.add(cars.get((int) io[k]));
        return results;
    }

    // ================= 事件 =================
    /** 計時賽獎牌（4.0.0-alpha.34）：個人最快圈更新時，說拿到哪一面、下一面還差多少。 */
    private void medal(double t, double before) {
        if (before == before && before <= t) return; // before 是 NaN：第一次有成績
        double[] g = Medals.targets(T.def.id, T);
        if (g == null) return;
        int m = Medals.of(g, t), was = Medals.of(g, before);
        String next = m == Medals.GOLD ? "" : "再快 " + Js.fixed(Math.ceil((t - g[m + 1]) * 100 - 1e-6) / 100, 2) + " 秒就是" + Medals.NAME[m + 1];
        if (m > was) radio("拿到" + Medals.NAME[m] + "！" + next, "medal", 1);
        else if (!next.isEmpty()) radio(next, "medal", 1);
    }

    private void radio(String msg, String key, double cool) {
        if (tut) return;
        if (key != null) {
            Double t0 = radioCool.get(key);
            if (t0 != null && race.simT - t0 < cool) return;
            radioCool.put(key, race.simT);
        }
        ui.radio(msg, key, cool);
    }

    /** 有冷卻時間的無線電（給畫面這一側用，例如超車成功）。 */
    public void radioPublic(String msg, String key, double cool) {
        radio(msg, key, cool);
    }

    private String carName(int k) {
        return k >= 0 && k < cars.size() ? cars.get(k).name : "前車";
    }

    /** 一次判罰的說明，例如「第 4 彎出界，第 2 次警告」（無線電與結算明細共用；4.0.0-alpha.6）。 */
    public String ruleText(Rules.Rec e) {
        String at = e.corner > 0 ? "第 " + e.corner + " 彎" : "直道", pen = e.sec > 0 ? "，罰 " + num(e.sec) + " 秒" : "";
        String cnt = e.count < race.rules.lv().free ? "，第 " + e.count + " 次警告" : e.count == race.rules.lv().free ? "，第 " + e.count + " 次，黑白旗：再犯罰 " + num(race.rules.lv().pen) + " 秒" : "，第 " + e.count + " 次" + pen;
        switch (e.type) {
            case Rules.R_JUMP: return "搶跑：紅燈還亮著就離開停車位置" + pen;
            case Rules.R_PIT: return "維修道超速 " + Math.round(e.val) + " km/h" + pen;
            case Rules.R_LIMIT: return at + "出界" + cnt;
            case Rules.R_LONG: return at + "一直開在界線外" + cnt;
            case Rules.R_CUT: return at + "抄捷徑，省下 " + Math.round(e.val) + " 公尺" + pen;
            case Rules.R_GIVE: return at + "界線外超過 " + carName(e.other) + "，沒有讓回位置" + pen;
            case Rules.R_SC: return "安全車期間超過 " + carName(e.other) + "，沒有讓回位置" + pen;
            case Rules.R_STOP: return "規定進站 " + race.mustPit + " 次，只進站 " + race.stops + " 次" + pen;
            case Rules.R_TT: return e.val > 0 ? "在界線外過線，這一圈不計" : at + "出界，這一圈不計";
            default:
                return e.why == Rules.F_PUSH ? at + "被 " + carName(e.other) + " 推出賽道，不追究" : e.why == Rules.F_AVOID ? at + "閃避事故車，不追究" : at + "失控出界，已經損失時間，不追究";
        }
    }

    /** 結算「判罰」表的位置欄：第幾彎、直道，或不在賽道上發生的地方。 */
    public String ruleWhere(Rules.Rec e) {
        return e.type == Rules.R_JUMP ? "起跑" : e.type == Rules.R_PIT ? "維修道" : e.type == Rules.R_STOP ? "完賽" : e.corner > 0 ? "第 " + e.corner + " 彎" : "直道";
    }

    /** 結算「判罰」表的原因欄（圈、彎、罰秒另外有欄位，這裡不重複）。 */
    public String ruleWhy(Rules.Rec e) {
        switch (e.type) {
            case Rules.R_JUMP: return "搶跑";
            case Rules.R_PIT: return "超速，" + Math.round(e.val) + " km/h";
            case Rules.R_LIMIT: return "出界，第 " + e.count + " 次";
            case Rules.R_LONG: return "一直開在界線外，第 " + e.count + " 次";
            case Rules.R_CUT: return "抄捷徑，省下 " + Math.round(e.val) + " 公尺";
            case Rules.R_GIVE: return "沒有讓回 " + carName(e.other);
            case Rules.R_SC: return "安全車期間超過 " + carName(e.other);
            case Rules.R_STOP: return "規定進站 " + race.mustPit + " 次，只進站 " + race.stops + " 次";
            case Rules.R_TT: return "這一圈不計";
            default: return e.why == Rules.F_PUSH ? "被 " + carName(e.other) + " 推出賽道" : e.why == Rules.F_AVOID ? "閃避事故車" : "失控出界";
        }
    }

    /** 結算「判罰」表：沒有罰秒時寫什麼。 */
    public String ruleMild(Rules.Rec e) {
        return e.type == Rules.R_FREE ? "不追究" : e.type == Rules.R_TT ? "不計" : e.count == race.rules.lv().free ? "黑白旗" : "警告";
    }

    /** 判罰的無線電與提示；電腦車只報罰時。 */
    private void judge(Car c, Rules.Rec e) {
        String t = ruleText(e);
        if (c != player) {
            if (e.sec > 0 && c != null) radio(c.name + "：" + t, "ai" + e.k, 1);
            return;
        }
        if (e.type == Rules.R_FREE && e.why == Rules.F_PUSH) t = "被推出賽道，不追究（" + (e.corner > 0 ? "第 " + e.corner + " 彎" : "直道") + "，" + carName(e.other) + "）";
        if (!tut) ui.foul(t + (e.sec > 0 && e.total > e.sec ? "（累計 +" + num(e.total) + " 秒）" : "")); // 完整原因立刻顯示，不排隊
        if (e.type != Rules.R_FREE) ui.buzz(30);
    }

    /** 比賽事件 → 無線電、提示、震動、存檔（原 raceEvents，文字相同）。 */
    public void events() {
        bind();
        double[] Q = race.ev.q;
        int n = (int) Q[0];
        for (int i = 0; i < n; i++) {
            int o = 1 + i * 4, code = (int) Q[o], k = (int) Q[o + 1];
            double a = Q[o + 2], b = Q[o + 3];
            Car c = k >= 0 && k < cars.size() ? cars.get(k) : null;
            switch (code) {
                case Events.LIGHTS:
                    ui.lamps((int) a);
                    break;
                case Events.GO:
                    ui.lamps(0);
                    ui.startLights(false);
                    radio("燈號熄滅，衝！", "go", 99);
                    break;
                case Events.CROWD:
                    ui.crowd(a != 0 ? "finish" : "go");
                    break;
                case Events.FORM_END:
                    for (Car x : cars) x.lastPos = 0;
                    ui.lamps(0);
                    ui.startLights(true);
                    radio("全部就位 — 準備起跑", "form", 1);
                    ui.formHud();
                    break;
                case Events.FINISH:
                    radio("方格旗！比賽結束", "fin", 1);
                    break;
                case Events.RESULTS:
                    ui.results();
                    break;
                case Events.PEV:
                    playerEv((int) a);
                    break;
                case Events.BUZZ:
                    ui.buzz(20);
                    ui.bump();
                    break;
                case Events.LAP_PB:
                    radio("個人最快圈 " + Fmt.lap(a), "pb", 2);
                    break;
                case Events.LAP_FASTEST:
                    radio("全場最快圈！" + Fmt.lap(a), "fl", 2);
                    break;
                case Events.LAST_LAP:
                    radio("最後一圈，全力推進！", "final", 1);
                    break;
                case Events.PIT_DUE:
                    radio((a <= 1 ? "最後一圈" : "還剩 " + num(a) + " 圈") + "，還要進站 " + (race.mustPit - race.stops) + " 次，每少一次罰 " + num(Rules.STOP_PEN) + " 秒", "due", 1);
                    break;
                case Events.PIT_NEAR:
                    ui.toast("維修道入口在前面" + (a > 0 ? "左" : "右") + "側，要進站就往" + (a > 0 ? "左" : "右") + "靠");
                    break;
                case Events.PIT_LIM:
                    if (a == 0) {
                        ui.toast("維修道到了：煞到 80 km/h，打開限速器");
                        ui.buzz(30);
                    } else ui.toast("出維修道了，關掉限速器");
                    break;
                case Events.OT_ON:
                    radio("偵測點差距 " + Js.fixed(a, 2) + " 秒 — 接下來一圈 OT 解鎖 350 kW", "ot", 3);
                    break;
                case Events.OT_OFF:
                    radio("偵測點差距超過 1 秒，OT 回到 315 kW", "otx", 3);
                    break;
                case Events.TT_RECORD: {
                    if (race.quali) break; // 排位賽不進排行榜與賽道紀錄
                    String v = Js.fixed(a, 3);
                    Storage.set(Leaderboard.ttKey(), v);
                    Storage.set(Leaderboard.ttKey() + ".name", Settings.playerName());
                    ttRec = JsMath.parse(v);
                    radio("賽道新紀錄 " + Fmt.lap(a) + " · " + Settings.playerName(), "rec", 1);
                    break;
                }
                case Events.TT_LAP:
                    if (race.quali) {
                        Quali.lap(a, b != 0);
                        ui.toast(b != 0 ? "排位 " + Fmt.lap(a) + " · 第 " + Quali.place(a, 2) + " 位" : "超出賽道界線 · 這一圈不計（" + Fmt.lap(a) + "）");
                        race.endSoon(1.8);
                        break;
                    }
                    telValid = b != 0;
                    if (b != 0 && c != null) {
                        CarState s = c.st;
                        int comp = (int) s.tyComp;
                        double best = Leaderboard.bestOf(T.def.id, Settings.playerName()), ever = Leaderboard.bestEver(T.def.id, Settings.playerName());
                        String gh = ghostKeep(a, best) + versus(a);
                        int r = Leaderboard.add(a, new double[] {s.secT0, s.secT1, s.secT2}, comp >= 0 && comp < 3 ? Tyres.COMP[comp] : "M", lapAbs);
                        if (r == 0) ui.toast("NEW PB · " + Settings.playerName() + " · " + Fmt.lap(a) + gh);
                        else if (r > 0) ui.toast(Settings.playerName() + " · 這條賽道第 " + (r + 1) + " 快 · " + Fmt.lap(a) + gh);
                        else if (!gh.isEmpty()) ui.toast(Fmt.lap(a) + gh);
                        medal(a, ever);
                        Awards.times(T);
                        com.grid2026.save.Daily.lap(a, T);
                    } else {
                        lapDone = null; // 無效圈不會變成幽靈車
                        ui.toast("超出賽道界線 · 這一圈不計（" + Fmt.lap(a) + "）");
                    }
                    break;
                case Events.JUDGE:
                    judge(c, race.rules.recs.get((int) a));
                    break;
                case Events.GIVE_ASK:
                    if (c == player) {
                        ui.foul("界線外超車，請把位置還給 " + carName((int) a) + (b > 1 ? " 等 " + num(b) + " 台" : "") + "，" + num(race.rules.lv().give) + " 秒內讓回就不罰");
                        ui.buzz(30, 40, 30);
                    }
                    break;
                case Events.GIVE_OK:
                    if (c == player) {
                        ui.foul(a == 2 ? "已經放慢讓過了，對方沒有超車，不罰" : a != 0 ? "位置已經讓回去，不罰" : "對方已經離開，不用讓了");
                    }
                    break;
                case Events.SAFETY:
                    safety((int) a, (int) b);
                    break;
                case Events.AP_START:
                    radio("自動進站：交給車隊，保持雙手放鬆", "pit", 1);
                    ui.toast("自動進站中 · 踩油門或用力轉向可取消");
                    break;
                case Events.AP_CANCEL:
                    ui.toast("已取消自動進站，交還控制（維修道限速 80 km/h）");
                    radio("收到，取消進站，維修道限速照常", "pit", 1);
                    break;
                case Events.AP_DONE:
                    ui.toast("回到賽道，交還控制");
                    radio("出站完成，換你開了", "pit", 1);
                    break;
                case Events.TT_START:
                    radio(race.quali ? "排位賽，過線開始計時，全力跑一圈" : a != 0 ? "飛行圈，過線開始計時" : "出維修道後自由暖胎，過線開始計時", "tt", 1);
                    break;
                case Events.FORM_START:
                    radio(a != 0 ? "暖胎圈：電腦帶跑，踩油門、點一下畫面或按「接手」可以自己開" : "暖胎圈：跟著前車繞一圈，不可超車，回來停進自己的發車格", "form", 1);
                    break;
                case Events.FORM_PARKED:
                    if (a == 0) {
                        radio("已停妥，等其他車就位", "form", 1);
                        ui.buzz(25);
                    }
                    break;
                case Events.FORM_APPROACH:
                    radio("回到起跑直道，停進自己的發車格", "form", 1);
                    break;
                case Events.FORM_AUTO_PARK:
                    ui.toast("超過 30 秒，交給電腦停進發車格");
                    radio("電腦幫你停進發車格", "form", 1);
                    break;
                case Events.FORM_AUTO_LAP:
                    // 3.3.1：講清楚原因與怎麼接手
                    ui.toast("停太久，暫時交給電腦帶跑，踩油門可以接手");
                    radio("停太久，暫時交給電腦帶跑，踩油門可以接手", "form", 1);
                    ui.buzz(30, 40, 30);
                    break;
                case Events.FORM_NO_OT:
                    ui.toast("暖胎圈不可超車，請讓回原位");
                    if (a != 0) ui.buzz(30, 40, 30);
                    break;
                case Events.FORM_OT_OK:
                    ui.toast("已回到原位");
                    break;
                case Events.FORM_TAKEOVER:
                    ui.toast("已接手，換你開");
                    radio("換你開了：跟著前車，不可超車，回來停進自己的發車格", "form", 1);
                    ui.buzz(20);
                    ui.formHud();
                    break;
                default:
                    break;
            }
        }
        Q[0] = 0;
    }

    /** 安全車的無線電與提示。 */
    private void safety(int what, int o) {
        switch (what) {
            case SafetyCar.E_FAIL:
                radio(carName(o) + " 的車故障，正在靠邊停", "scf", 1);
                break;
            case SafetyCar.E_YELLOW:
                radio("黃旗：前面有車停在賽道上，小心通過", "scy", 1);
                break;
            case SafetyCar.E_OUT:
                scOut = true;
                ui.verdict("安全車出動！" + (o >= 0 ? carName(o) + " 停在賽道上，" : "有車停在賽道上，") + "全場減速，不可超車");
                if (player != null && !player.st.finished && race.pitDue()) radio("安全車期間進站損失的時間比較少，可以考慮進站", "scp", 1);
                ui.buzz(60, 40, 60);
                break;
            case SafetyCar.E_IN:
                ui.verdict("安全車這一圈進站，過起跑線後才能超車");
                break;
            case SafetyCar.E_GREEN:
                ui.verdict("綠旗！比賽重新開始，衝！");
                ui.buzz(30, 20, 60);
                break;
            case SafetyCar.E_ASK:
                ui.foul("安全車期間不可超車，請把位置還給 " + carName(o));
                ui.buzz(30, 40, 30);
                break;
            case SafetyCar.E_OK:
                ui.foul("位置已經讓回去，不罰");
                break;
            case SafetyCar.E_PASS:
                ui.foul("不可以超過安全車，請讓它回到前面");
                ui.buzz(30, 40, 30);
                break;
            default:
        }
    }

    /** JS 的 String(數字)：整數不帶小數點。 */
    private static String num(double v) {
        return v == Math.floor(v) && !Double.isInfinite(v) && Math.abs(v) < 1e15 ? String.valueOf((long) v) : String.valueOf(v);
    }

    /** 玩家車的物理事件（原 racePlayerEv；煙霧特效在 alpha.2 加入）。 */
    private void playerEv(int e) {
        if ((e & CarCore.EV_LAUNCH_OK) != 0) {
            Awards.unlock("launch", !tut && race.modeRace);
            ui.toast("完美起步！反應 " + Js.fixed(race.raceT, 2) + " 秒");
            ui.buzz(30, 20, 60);
        } else if ((e & CarCore.EV_LAUNCH_HI) != 0) ui.toast("轉速過高，後輪空轉");
        else if ((e & CarCore.EV_LAUNCH_LO) != 0) ui.toast("轉速過低，起步無力");
        if ((e & CarCore.EV_OFF) != 0 && race.simT - offWarned > 10) {
            offWarned = race.simT;
            radio("出界了，回到賽道上", "off", 10);
        }
        if ((e & CarCore.EV_X_FORM) != 0) ui.toast("暖胎圈不可使用直道模式");
        else if ((e & CarCore.EV_X_NOZONE) != 0) ui.toast("不在直道模式區");
        if ((e & CarCore.EV_XM_HINT) != 0) radio("直道模式區 — 展開前後翼", "xm", 25);
        if ((e & CarCore.EV_OT_EMPTY) != 0) ui.toast("電池用完，OT 關閉");
        if ((e & CarCore.EV_OT_CHANGE) != 0) ui.toast(Ers.otText(player != null && player.st.otAvail));
        if ((e & CarCore.EV_SHIFT_PROT) != 0) ui.toast("降檔保護：轉速過高");
        if ((e & CarCore.EV_SOC_LOW) != 0) radio("電量偏低 — 鬆油或重煞來回收能量", "soc", 30);
        if ((e & CarCore.EV_TYRE_WARN) != 0) {
            // 最後一圈才磨到：進站只會白白掉名次，叫玩家撐完；生涯規定的進站還沒跑完時照樣叫進站（少一次罰 30 秒）
            boolean last = player != null && race.laps > 1 && player.st.laps >= race.laps - 1 && !race.pitDue();
            radio(last ? "輪胎剩不到 " + Math.round(Tyres.LIFE_LOW * 100) + "%，最後一圈了，撐到終點"
                    : "Box, box：輪胎壽命剩不到 " + Math.round(Tyres.LIFE_LOW * 100) + "%，進站換新胎", "box", 99);
        }
        if ((e & CarCore.EV_PIT_TYRE) != 0 && player != null) {
            int comp = (int) player.st.tyComp;
            int ty = comp >= 0 && comp < Tyres.COMP.length ? comp : 1;
            ui.toast("換上新的" + Tyres.label(ty, Tyres.hard()));
            radio("新胎裝好了，出發！", "pit", 1);
        }
    }

    /** 計時賽在暫停選單換胎：玩家立刻換上一組新的（原 player.tyre=newTyres(k)；磨耗 0、四輪 80 °C）。 */
    public void newTyres(int comp) {
        if (player == null) return;
        int o = 0;
        for (int k = 0; k < cars.size(); k++) if (cars.get(k) == player) o = k * CarState.SLOT;
        put(o, "tyComp", comp);
        for (int w = 0; w < 4; w++) {
            put(o, "tyW" + w, 0);
            put(o, "tyT" + w, Tyres.T0);
        }
        put(o, "tyWarned", 0);
        put(o, "wear", 0);
        CarState st = player.st;
        st.tyComp = comp;
        st.tyW0 = st.tyW1 = st.tyW2 = st.tyW3 = 0;
        st.tyT0 = st.tyT1 = st.tyT2 = st.tyT3 = Tyres.T0;
        st.tyWarned = false;
        st.wear = 0;
    }

    /** 比賽中（發車格到衝線）。 */
    public boolean racing() {
        return race.phase >= Race.PH_GRID && race.phase <= Race.PH_FINISH;
    }

    /** 暖胎圈進行中。 */
    public boolean formOn() {
        return race.form.on;
    }
}
