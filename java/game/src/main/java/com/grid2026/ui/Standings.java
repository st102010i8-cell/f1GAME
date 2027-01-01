package com.grid2026.ui;

import com.grid2026.bridge.Js;
import com.grid2026.car.Team;
import com.grid2026.race.Options;
import com.grid2026.race.RaceSession;
import com.grid2026.track.TrackDef;
import com.grid2026.track.TrackDefs;
import com.grid2026.util.Fmt;
import java.util.ArrayList;
import java.util.List;

/**
 * 一場正賽的正式成績（3.7）：進結算的那一刻算一次就固定下來，頒獎典禮、結算表、「重看頒獎」都用同一份，
 * 名次、時間（含罰時、沒完賽的推估）一定相同。計算在 {@link com.grid2026.race.Timing#results}。
 */
final class Standings {
    /** 一台車的成績。 */
    static final class Row {
        String name;
        Team team;
        int num, k, laps;
        boolean me, finished, fastest;
        double time, pen, best;
        /** 時間或差距（結算表與頒獎典禮字幕相同；沒完賽的推估成績加「*」）。 */
        String gap;
        /** 4.0.0-alpha.6：罰時的分類（「界線 1、抄捷徑 1」）與每一次的說明（含警告與不追究）。 */
        String penSum = "";
        final List<String> notes = new ArrayList<>();
        /** 4.0.0-alpha.122：同一份紀錄，分成欄位給「判罰」表用。 */
        final List<Pen> pens = new ArrayList<>();
        /** 4.0.0-alpha.108：用過的輪胎，依先後；退賽的車只到停下來的那一圈。 */
        final List<Stint> stints = new ArrayList<>();
        boolean out;
    }

    /** 一次判罰：第幾圈、在哪裡、原因、罰幾秒（0 = 只有警告，mild 寫是哪一種）。 */
    static final class Pen {
        int lap;
        String where, why, mild;
        double sec;
    }

    /** 一組輪胎：哪一種、從第幾圈用到第幾圈（1 起算，含頭尾）。 */
    static final class Stint {
        int comp, from, to;
    }

    /** 一次進站。 */
    static final class PitRow {
        Row car;
        int lap;
        double lane, stop;
    }

    final List<Row> rows = new ArrayList<>();
    /** 4.0.0-alpha.86：各車的進站，維修道裡花的時間短的在前。 */
    final List<PitRow> pits = new ArrayList<>();
    final TrackDef track;
    final int laps;
    /** 玩家的名次（0 起算；-1 = 沒有）。 */
    int me = -1;
    /** 玩家從第幾位起跑（0 = 不知道）。 */
    int grid;

    Standings(RaceSession S) {
        track = TrackDefs.ALL[Options.track];
        laps = Options.laps;
        List<RaceSession.Car> order = S.computeResults();
        int fk = S.race.timing.fastestK;
        for (int k = 0; k < order.size(); k++) {
            RaceSession.Car c = order.get(k);
            Row r = new Row();
            r.name = c.name;
            r.team = c.team;
            r.num = c.num;
            r.k = c.k;
            r.me = c == S.player;
            r.finished = c.st.finished;
            r.time = c.st.estT;
            r.pen = c.st.penalty;
            r.best = c.st.best;
            r.laps = (int) c.st.lapsDown;
            r.fastest = fk >= 0 && fk < S.cars.size() && S.cars.get(fk) == c;
            r.gap = (k == 0 ? Fmt.lap(r.time) : r.laps != 0 ? "+" + r.laps + " 圈" : "+" + Js.fixed(r.time - order.get(0).st.estT, 3) + "s") + (r.finished ? "" : "*");
            r.out = S.world.sc.out(S.cars.indexOf(c));
            if (r.out) r.gap = "退賽";
            if (r.me) {
                me = k;
                grid = c.st.gp + 1;
            }
            penalties(S, S.cars.indexOf(c), r, laps);
            stints(S, S.cars.indexOf(c), r);
            rows.add(r);
        }
        pits(S, order);
    }

    /** 每一組輪胎用了哪幾圈：進站那一圈算在舊胎上。還沒跑完的車和成績一樣，算到推估的完賽圈數。 */
    private void stints(RaceSession S, int k, Row r) {
        int end = r.out ? Math.min(laps, (int) S.cars.get(k).st.laps + 1) : laps - r.laps, from = 1, comp = S.race.rules.firstTyre(k);
        List<com.grid2026.race.Rules.Pit> all = new ArrayList<>(S.race.rules.pits);
        all.addAll(S.race.rules.openPits());
        for (com.grid2026.race.Rules.Pit p : all) {
            if (p.k != k) continue;
            add(r, comp, from, Math.min(p.lap, end));
            comp = p.comp;
            from = Math.max(from, p.lap + 1);
        }
        add(r, comp, from, end);
    }

    private static void add(Row r, int comp, int from, int to) {
        if (to < from) return;
        Stint t = new Stint();
        t.comp = comp;
        t.from = from;
        t.to = to;
        r.stints.add(t);
    }

    /** 收進站紀錄；同一台車進站兩次就是兩列。 */
    private void pits(RaceSession S, List<RaceSession.Car> order) {
        List<com.grid2026.race.Rules.Pit> all = new ArrayList<>(S.race.rules.pits), open = S.race.rules.openPits();
        all.addAll(open);
        for (com.grid2026.race.Rules.Pit p : all) {
            PitRow w = new PitRow();
            int i = order.indexOf(S.cars.get(p.k));
            if (i < 0) continue;
            w.car = rows.get(i);
            w.lap = p.lap;
            w.lane = open.contains(p) ? Double.POSITIVE_INFINITY : p.lane; // 還沒出站：全程不知道，排最後
            w.stop = p.stop;
            pits.add(w);
        }
        pits.sort((a, b) -> Double.compare(a.lane, b.lane));
    }

    private static final String[] KIND = {"搶跑", "維修道超速", "界線", "界線", "抄捷徑", "未讓回位置", "不追究", "計時賽", "未進站", "安全車期間超車"};

    /** 這台車的判罰明細。 */
    private static void penalties(RaceSession S, int k, Row r, int laps) {
        java.util.Map<String, Integer> n = new java.util.LinkedHashMap<>();
        for (com.grid2026.race.Rules.Rec e : S.race.rules.recs) {
            if (e.k != k) continue;
            if (e.sec > 0) n.merge(KIND[e.type], 1, (x, y) -> x + y);
            r.notes.add("第 " + e.lap + " 圈 · " + S.ruleText(e));
            Pen p = new Pen();
            p.lap = Math.min(e.lap, laps);
            p.where = S.ruleWhere(e);
            p.why = S.ruleWhy(e);
            p.mild = S.ruleMild(e);
            p.sec = e.sec;
            r.pens.add(p);
        }
        StringBuilder b = new StringBuilder();
        for (java.util.Map.Entry<String, Integer> e : n.entrySet()) b.append(b.length() > 0 ? "、" : "").append(e.getKey()).append(' ').append(e.getValue());
        r.penSum = b.toString();
    }

    /** 罰時的數字：整數不寫小數點。 */
    static String num(double v) {
        return v == Math.floor(v) ? String.valueOf((long) v) : String.valueOf(v);
    }
}
