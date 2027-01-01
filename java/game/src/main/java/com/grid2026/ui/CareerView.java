package com.grid2026.ui;

import com.grid2026.bridge.Dom;
import com.grid2026.bridge.Js;
import com.grid2026.car.Team;
import com.grid2026.race.Options;
import com.grid2026.save.Career;
import com.grid2026.save.Season;
import com.grid2026.track.TrackDefs;
import com.grid2026.tyre.Tyres;
import com.grid2026.save.Settings;

import java.util.List;

/**
 * 生涯模式的畫面（4.0.0-alpha.40）：選車隊畫面的「生涯模式」按鈕，與生涯總部視窗（簽約、下一站、升級、比賽設定、歷年成績）。
 * 資料與計算在 {@link Career}；比賽、計分、結算沿用 {@link SeasonView}。
 * 生涯的比賽暫時換掉車隊、賽道與模式，離開比賽就還原，不會改到平常的選擇。
 */
public final class CareerView {
    private CareerView() {
    }

    static final String CSS = "#career{z-index:88}\n#career .res{max-width:860px;width:100%}\n#career h2{margin-bottom:2px}\n#career .crCols{display:grid;grid-template-columns:minmax(0,1fr) minmax(0,1fr);gap:6px 22px;align-items:start}\n"
            + "#career #crNext{margin:6px 0 0}\n#career h3{margin:12px 0 6px;font:700 14px var(--f-display);letter-spacing:.1em;color:var(--signal)}\n#career .crGain{margin:8px 0 0;padding:8px 12px;border:1px solid var(--signal);border-radius:8px;background:rgba(242,179,61,.12);font:600 14px/1.5 var(--f-body)}\n"
            + "#career [hidden]{display:none!important}\n#career .crSt{display:grid;grid-template-columns:repeat(4,minmax(0,1fr));gap:6px;margin-top:8px}\n#career .crSt div{padding:6px 8px;border:1px solid var(--rule);border-radius:8px;min-width:0}\n"
            + "#career .crSt span{display:block;font:500 11px var(--f-body);color:var(--dim)}\n#career .crSt b{font:700 17px var(--f-mono)}\n"
            + "#career .crUp{display:grid;grid-template-columns:minmax(0,1fr) 92px;gap:8px;align-items:center;padding:6px 0;border-bottom:1px solid var(--rule)}\n#career .crUp b{font:600 14px var(--f-body)}\n#career .crUp small{display:block;font:500 11.5px var(--f-body);color:var(--dim)}\n"
            + "#career .crPip{display:inline-flex;gap:3px;margin-left:8px;vertical-align:middle}\n#career .crPip i{width:12px;height:7px;border-radius:2px;background:rgba(255,255,255,.16)}\n#career .crPip i.on{background:var(--signal)}\n"
            + "#career .crUp button{min-height:40px;padding:4px 6px}\n#career button:disabled{opacity:.45;cursor:default}\n"
            + "#career .crTeam{display:flex;width:100%;gap:10px;align-items:center;text-align:left;margin:0 0 6px;padding:9px 12px;border:1px solid var(--rule);border-radius:8px;background:rgba(11,16,22,.6);color:var(--ink);font:600 14px/1.35 var(--f-body);cursor:pointer}\n"
            + "#career .crTeam[aria-pressed=\"true\"]{border-color:var(--signal);background:rgba(242,179,61,.14)}\n#career .crTeam small{display:block;font:500 11.5px var(--f-body);color:var(--dim)}\n#career .crTeam i{flex:none;width:10px;height:30px;border-radius:3px;box-shadow:0 0 0 1px rgba(255,255,255,.25)}\n"
            + "#career.crSigning .crCols{grid-template-columns:minmax(0,1fr)}\n@media (min-width:601px){#career.crSigning #crTeams{display:grid;grid-template-columns:minmax(0,1fr) minmax(0,1fr);gap:6px 10px}#career.crSigning .crTeam{margin:0}}\n#career .crHist{list-style:none;margin:0;padding:0;font:500 13px/1.5 var(--f-body)}\n#career .crHist li{display:flex;justify-content:space-between;gap:10px;padding:4px 0;border-bottom:1px solid var(--rule)}\n"
            + "#career .crBar{position:sticky;bottom:0;z-index:3;display:grid;grid-template-columns:minmax(0,1fr) minmax(0,2fr);gap:8px;margin-top:12px;padding:8px 0;background:#0f151d;box-shadow:0 12px 0 #0f151d,0 calc(12px + var(--sab)) 0 #0f151d}#career .seg button{padding-left:2px;padding-right:2px;letter-spacing:0;min-width:0}\n#career .crBar .btn{width:100%;min-width:0;margin:0}\n#career .crEnd{margin-top:14px}\n"
            + "#career .crDuel{display:grid;grid-template-columns:minmax(0,1fr) auto;gap:2px 14px;align-items:center;margin-top:8px;padding:9px 12px;border:1px solid var(--rule);border-left:4px solid var(--signal);border-radius:8px;background:rgba(11,16,22,.6)}\n#career .crDuel span{font:500 11px var(--f-body);color:var(--dim)}#career .crDuel b{display:block;font:700 15px/1.35 var(--f-body)}#career .crDuel small{display:block;font:500 11.5px/1.45 var(--f-body);color:var(--dim)}#career .crDuel .vs{text-align:center;white-space:nowrap}#career .crDuel .vs b{font:700 22px var(--f-mono)}\n.trow.rv .code{color:var(--signal)}.trow.rv .code::after{content:'敵';margin-left:3px;font-size:.8em}\n"
            + "body.compact #career .crSt b{font-size:15px}\nbody.compact #career .crSt div{padding:5px 6px}\n@media (max-width:600px){#career .crCols{grid-template-columns:minmax(0,1fr)}#career .crSt span{white-space:nowrap}}\n"
            + ".crHint{flex:none;display:flex;flex-wrap:wrap;align-items:center;justify-content:space-between;gap:2px 12px;padding:7px 12px;border:1px solid var(--signal);border-radius:8px;background:rgba(11,16,22,.78);color:var(--ink);font:500 12px/1.4 var(--f-body);text-align:left;cursor:pointer}.crHint b{color:var(--signal);font-size:13px}.crHint[hidden]{display:none}\n@media (max-height:480px){.crHint span{display:none}}\n"
            // 選車隊畫面的按鈕：電腦版在「下一步」那一欄，手機在「直接開始」上面
            + ".cta .crBtn.crBtn{order:0;grid-column:1 / -1;padding:7px 10px}.cta .crBtn.crBtn b{display:inline;margin-right:8px}\n.crBtn.qm{display:none}\nbody.mflow[data-mstep~=\"1\"] #menu .crBtn.qm:not([hidden]){bottom:calc(var(--navH) + 112px)}\n";

    static String html() {
        return "<div class=\"ov dim\" id=\"career\" hidden><div class=\"res card\"><div class=\"eyebrow\" id=\"crEye\">生涯模式</div><h2 id=\"crTitle\"></h2><p class=\"note\" id=\"crLede\"></p><p class=\"crGain\" id=\"crGain\" hidden></p>"
                + "<div class=\"crSt\" id=\"crSt\"></div><p class=\"note\" id=\"crNext\"></p><div class=\"crDuel\" id=\"crDuel\" hidden></div><div class=\"crCols\"><div><div id=\"crSign\"><h3 id=\"crSignT\"></h3><div id=\"crTeams\"></div>"
                + "<h3>這一季跑幾站</h3><div class=\"seg\" id=\"crSize\"><button type=\"button\" data-v=\"5\">5 站</button><button type=\"button\" data-v=\"10\">10 站</button><button type=\"button\" data-v=\"18\">18 站</button></div></div>"
                + "<div id=\"crUps\"><h3>升級賽車</h3><div id=\"crUpL\"></div><p class=\"note\" id=\"crUpN\"></p></div><div id=\"crNews\"><h3 id=\"crNewsT\"></h3><ul class=\"crHist\" id=\"crNewsL\"></ul></div></div>"
                + "<div><div id=\"crSet\"><h3>比賽設定</h3><div class=\"optl\">比賽長度</div><div class=\"seg\" id=\"crLen\"></div><p class=\"note\" id=\"crRule\" style=\"margin:4px 0 0\"></p><p class=\"note\" id=\"crStops\" style=\"margin:4px 0 0\"></p><div class=\"optl\">對手強度（越強獎金越多）</div><div class=\"seg\" id=\"crDiff\"></div>"
                + "<div class=\"optl\">起跑位置</div><div class=\"seg\" id=\"crStart\"></div><div class=\"optl\">起跑輪胎</div><div class=\"seg\" id=\"crTyre\"></div><div class=\"optl\" id=\"crPitL\"></div><div class=\"seg\" id=\"crPit\"></div><div id=\"crPit2Box\" hidden><div class=\"optl\">第 2 次進站換上</div><div class=\"seg\" id=\"crPit2\"></div></div><p class=\"note\" id=\"crTyN\" style=\"margin:4px 0 0\"></p><div id=\"crWxBox\"><div class=\"optl\">天氣（濕路面會滑，要用雨胎）</div><div class=\"seg\" id=\"crWx\"></div><p class=\"note\" id=\"crWxN\" style=\"margin:4px 0 0\"></p></div><div class=\"optl\">判罰的嚴謹程度</div><div class=\"seg\" id=\"crJudge\"></div><p class=\"note\" id=\"crJudgeN\" style=\"margin:4px 0 0\"></p></div>"
                + "<div id=\"crPast\"><h3>歷年成績</h3><ul class=\"crHist\" id=\"crHist\"></ul></div>"
                + "<div class=\"crEnd\" id=\"crEnd\"><button class=\"mini-btn\" id=\"crTable\" type=\"button\">積分榜與賽程</button> <button class=\"mini-btn\" id=\"crQuit\" type=\"button\">放棄這段生涯</button></div></div></div>"
                + "<div class=\"crBar\"><button class=\"btn ghost\" id=\"crClose\" type=\"button\">關閉</button><button class=\"btn\" id=\"crGo\" type=\"button\"></button></div></div></div>";
    }

    private static Dom.El side, main, hint;
    /** 剛離開生涯的比賽：回到車庫後打開總部。 */
    private static boolean back;
    /** 簽約畫面選到的車隊（-1 = 還沒選）、站數。 */
    private static int pick = -1, size = 5;
    private static double askT = -1e9;
    /** 生涯比賽前的選擇，離開時還原。 */
    private static int wasTeam, wasTrack, wasLaps;
    private static String wasMode;

    /** 總部裡的比賽設定直接按原本的選項：id、原本的 id。 */
    private static final String[][] SETS = {{"crDiff", "optDiff"}, {"crStart", "optStart"}, {"crTyre", "optTyre"}, {"crPit", "pauseTyre"}, {"crWx", "optWx"}, {"crJudge", "optJudge"}};

    // ================= 安裝 =================
    /** SeasonView、QuickStart、Menus 安裝之後。 */
    static void install() {
        Career.load();
        Dom.El next = Dom.byId("toTracks");
        side = button("qStart crBtn");
        next.getParentElement().insertBefore(side, Dom.query(".cta .qStart"));
        main = button("qStart qm crBtn");
        Dom.byId("mTeam").getParentElement().appendChild(main);
        hint = button("crHint"); // 選賽道畫面：提醒這裡不是生涯
        Dom.El trks = Dom.byId("trks");
        trks.getParentElement().insertBefore(hint, trks);
        for (String[] s : SETS) {
            Dom.El to = Dom.byId(s[0]), from = Dom.byId(s[1]);
            for (int i = 0; i < from.getChildElementCount(); i++) {
                Dom.El src = Dom.child(from, i), b = Dom.create("button");
                b.setAttribute("type", "button");
                b.setTextContent(src.getTextContent());
                Dom.on(b, "click", e -> {
                    src.click();
                    sets();
                }, false);
                to.appendChild(b);
            }
        }
        for (String t : Tyres.COMP) {
            Dom.El b = Dom.create("button");
            b.setAttribute("type", "button");
            Dom.on(b, "click", e -> {
                Settings.setU("pitTyre2", t);
                Settings.save();
                sets();
            }, false);
            Dom.byId("crPit2").appendChild(b);
        }
        for (int m : Career.MINUTES) {
            Dom.El b = Dom.create("button");
            b.setAttribute("type", "button");
            b.setAttribute("data-v", String.valueOf(m));
            b.setTextContent("約 " + m + " 分鐘");
            Dom.on(b, "click", e -> {
                Career.minutes(m);
                sets();
            }, false);
            Dom.byId("crLen").appendChild(b);
        }
        Dom.El sz = Dom.byId("crSize");
        for (int i = 0; i < sz.getChildElementCount(); i++) {
            Dom.El b = Dom.child(sz, i);
            Dom.on(b, "click", e -> {
                size = Integer.parseInt(b.getAttribute("data-v"));
                render();
            }, false);
        }
        Dom.on(Dom.byId("crClose"), "click", e -> close(), false);
        Dom.on(Dom.byId("crTable"), "click", e -> SeasonView.open(), false);
        Dom.on(Dom.byId("crQuit"), "click", e -> quit(), false);
        Dom.on(Dom.byId("crGo"), "click", e -> Flow.tap(e, CareerView::go), false);
        label();
    }

    private static Dom.El button(String cls) {
        Dom.El b = Dom.create("button");
        b.setAttribute("type", "button");
        b.setClassName(cls);
        Dom.on(b, "click", e -> Flow.tap(e, CareerView::open), false);
        return b;
    }

    /** 選車隊畫面按鈕上的字。 */
    private static void label() {
        String t = "<b>生涯模式</b>選一支車隊，開到世界冠軍", at = "";
        if (Career.exists()) {
            boolean was = Season.isCareer();
            Season.use(true);
            int pts = 0;
            for (Season.Row w : Season.drivers("")) if (w.me) pts = w.pts;
            at = Season.next() < 0 ? "第 " + Career.year + " 季結束 · 選車隊" : "第 " + (Season.raced() + 1) + " / " + Season.size() + " 站 · " + TrackDefs.ALL[Season.next()].zh;
            t = "<b>繼續生涯</b>" + at + (pts > 0 ? " · " + pts + " 分" : "");
            Season.use(was);
        }
        side.setInnerHTML(t);
        main.setInnerHTML(t);
        hint.setHidden(!Career.exists());
        hint.setInnerHTML("<span>在這裡選賽道是單場，不計入生涯</span><b>繼續生涯 · " + at + "</b>");
    }

    // ================= 開關 =================
    public static boolean isOpen() {
        return !Dom.byId("career").isHidden();
    }

    static void open() {
        Season.use(true);
        Career.ready();
        Menus.renderMode();
        Screens.renderPause(); // 進站換的胎：標出目前的選擇
        Menus.renderTod(); // 選賽道畫面還沒打開過時，原本的選項還沒標出目前的選擇
        pick = Career.exists() ? Career.team : -1;
        if (Season.size() > 0) size = Season.size();
        askT = -1e9;
        render();
        Dom.byId("career").setHidden(false);
        Dom.scrollTop(Dom.byId("career"), 0);
    }

    public static void close() {
        Dom.byId("career").setHidden(true);
        if (!Career.racing) release();
    }

    /** 換回錦標賽那一本，更新選單上的字。 */
    private static void release() {
        Season.use(false);
        label();
        Menus.renderMode();
    }

    /** 離開生涯的比賽（回車庫、選賽道）：還原原本選的車隊、賽道與模式。 */
    static void exit() {
        if (!Career.racing) return;
        Career.racing = false;
        back = true;
        Dom.byId("career").setHidden(true);
        Options.team = wasTeam;
        Options.track = wasTrack;
        Options.laps = wasLaps;
        Options.mode = wasMode;
        release();
    }

    /** 從生涯的比賽回到車庫：打開總部，接著跑下一站。 */
    static void reopen() {
        if (back) open();
        back = false;
    }

    /** 結算畫面的「下一站」：不經過總部，直接出賽。 */
    static void next() {
        if (!Flow.nav) go();
    }

    /** 沒有生涯，或這一季跑完了：要簽約。 */
    private static boolean signing() {
        return !Career.exists() || Season.next() < 0;
    }

    private static void go() {
        if (signing()) {
            if (pick < 0) return;
            Career.sign(pick, size);
            com.grid2026.save.Awards.career();
            render();
            Dom.scrollTop(Dom.byId("career"), 0);
            return;
        }
        if (!Career.racing) {
            wasTeam = Options.team;
            wasTrack = Options.track;
            wasLaps = Options.laps;
            wasMode = Options.mode;
            Career.racing = true;
        }
        SeasonView.leave();
        Options.team = Career.team;
        Options.track = Season.next();
        Options.laps = Career.laps(Options.track);
        Options.mode = "race";
        Career.gain = null;
        Dom.byId("career").setHidden(true);
        MobileFlow.mstep = 2;
        Game.startRace();
    }

    /** 結算畫面的名次旁邊：這一站有沒有贏過勁敵。 */
    static String verdict() {
        int b = Career.beat(Season.raced() - 1);
        return b == 0 ? "" : "<span class=\"ssV\">" + (b > 0 ? "贏過勁敵，聲望 +" + Career.duelRep() : "輸給勁敵") + "</span>";
    }

    /** 比賽一開始：提醒這一季的勁敵與目前的對戰成績。 */
    static void intro() {
        if (!Career.racing || Career.rivalSeat() < 0) return;
        int[] w = Career.duel();
        Hud.toast("勁敵 " + Career.name(Career.rival()) + "（" + Team.ALL[Career.rivalSeat() / 2].code + "）· 你 " + w[0] + " 勝 " + w[1] + " 敗", 5);
    }

    /** 總部的勁敵卡片與車手轉隊的消息。 */
    private static void rivals(boolean has, boolean sign) {
        int seat = has && !sign ? Career.rivalSeat() : -1;
        Dom.byId("crDuel").setHidden(seat < 0);
        if (seat >= 0) {
            int[] w = Career.duel();
            Dom.byId("crDuel").setInnerHTML("<div><span>這一季的勁敵</span><b>" + Career.name(Career.rival()) + "（" + Team.ALL[seat / 2].name + "）</b><small>每一站排在對方前面，聲望 +" + Career.duelRep() + "；整季贏比較多站，季末再 +" + Career.DUEL_SEASON + "。</small></div><div class=\"vs\"><span>你 : 對方</span><b>" + w[0] + " : " + w[1] + "</b></div>");
        }
        StringBuilder b = new StringBuilder();
        if (has) for (String s : Career.news(sign, pick)) b.append("<li><span>").append(Screens.esc(s)).append("</span></li>");
        Dom.byId("crNews").setHidden(b.length() == 0);
        Dom.byId("crNewsT").setTextContent(sign ? "下一季的車手轉隊" : "這一季的車手轉隊");
        Dom.byId("crNewsL").setInnerHTML(b.toString());
    }

    private static void quit() {
        if (Js.now() - askT > 6000) {
            askT = Js.now();
            Dom.byId("crQuit").setTextContent("再按一次：刪掉這段生涯");
            return;
        }
        Career.quit();
        pick = -1;
        askT = -1e9;
        render();
        Dom.scrollTop(Dom.byId("career"), 0);
    }

    // ================= 內容 =================
    private static void render() {
        boolean has = Career.exists(), sign = signing(), end = has && sign;
        int n = Season.size(), r = Season.raced();
        List<Season.Row> d = Season.drivers(Screens.playerName());
        int my = 0;
        while (my < d.size() && !d.get(my).me) my++;
        boolean ranked = my < d.size();
        Dom.byId("crEye").setTextContent(!has ? "生涯模式" : "生涯模式 · 第 " + Career.year + " 季" + (end ? "結束" : " · 第 " + (r + 1) + " / " + n + " 站"));
        Dom.byId("crTitle").setTextContent(!has ? "選擇你的第一支車隊" : end ? !ranked ? "這一季沒有名次" : my == 0 ? "世界冠軍！" : "這一季：第 " + (my + 1) + " 名" : TrackDefs.ALL[Season.next()].zh);
        Dom.byId("crLede").setTextContent(!has ? "六支車隊都可以選：後段車隊資源多、升級快又穩；強隊車快，但升級要等，還可能失敗。跑出好成績賺獎金、升級賽車、累積聲望，季末就能換到更強的車隊；拿到世界冠軍，每一隊都願意簽你。"
                : end && Career.champion() ? "你是世界冠軍，每一支車隊都願意簽你。電腦車手也會轉隊，每隊的強弱跟著變。"
                : end ? "選下一季的車隊。聲望越高，願意簽你的車隊越好；電腦車手也會轉隊，每隊的強弱跟著變。" : Team.ALL[Career.team].name + " 希望你這一站跑進前 " + Career.goal(Career.team) + " 名。");
        Dom.byId("crGain").setHidden(Career.gain == null);
        if (Career.gain != null) Dom.byId("crGain").setTextContent(Career.gain);
        Dom.byId("crSt").setHidden(!has);
        Dom.byId("crSt").setInnerHTML(stat("資金", Career.money + " 萬") + stat("聲望", String.valueOf(Career.rep)) + stat("車手排名", ranked ? "P" + (my + 1) : "—") + stat("積分", String.valueOf(ranked ? d.get(my).pts : 0)));
        Dom.El nx = Dom.byId("crNext");
        nx.setHidden(!has || end && Career.champion());
        if (has) {
            int t = Career.nextOffer();
            nx.setTextContent(t >= 0 ? "聲望再 +" + Career.repShort(t) + "，" + Team.ALL[t].name + "（車隊排名第 " + Team.ALL[t].rank + "）就願意在季末簽你。" : Team.ALL[Career.team].rank == 1 ? "你已經在最強的車隊。" : "更強的車隊都願意簽你了，季末可以換過去。");
        }
        rivals(has, sign);
        // 簽約
        Dom.byId("crSign").setHidden(!sign);
        Dom.byId("career").getClassList().toggle("crSigning", sign);
        if (sign) {
            Dom.byId("crSignT").setTextContent(has ? "選下一季的車隊" : "車隊（強的在前）");
            Dom.El box = Dom.byId("crTeams");
            box.setInnerHTML("");
            for (int t : Career.teams()) {
                boolean ok = Career.offered(t);
                Team tm = Team.ALL[t];
                Dom.El b = Dom.create("button");
                b.setAttribute("type", "button");
                b.setAttribute("id", "crT" + t);
                b.setClassName("crTeam");
                b.setAttribute("aria-pressed", String.valueOf(t == pick));
                b.setInnerHTML("<i style=\"background:" + tm.base + "\"></i><span>" + Screens.esc(tm.name) + (has && t == Career.team ? "（續約）" : "") + "<small>車隊排名第 " + tm.rank + " · 目標前 " + Career.goal(t) + " 名 · " + (ok ? Screens.esc(tm.tilt) : "聲望再 +" + Career.repShort(t) + " 才願意簽你") + "<br>" + Career.line(t, t == pick) + "<br>" + perk(t) + "</small></span>");
                Dom.setDisabled(b, !ok);
                Dom.on(b, "click", e -> {
                    pick = t;
                    render();
                }, false);
                box.appendChild(b);
            }
            Dom.El sz = Dom.byId("crSize");
            for (int i = 0; i < sz.getChildElementCount(); i++) Dom.child(sz, i).setAttribute("aria-pressed", String.valueOf(Dom.child(sz, i).getAttribute("data-v").equals(String.valueOf(size))));
        }
        // 升級
        Dom.byId("crUps").setHidden(sign);
        if (!sign) ups();
        Dom.byId("crSet").setHidden(sign);
        sets();
        // 歷年
        StringBuilder b = new StringBuilder();
        for (int i = Career.past.size() - 1; i >= 0; i--) {
            Career.Past p = Career.past.get(i);
            b.append("<li><span>第 ").append(i + 1).append(" 季 · ").append(Screens.esc(Team.ALL[p.team].name)).append("</span><b>").append(p.pos == 1 ? "冠軍" : p.pos < 1 ? "沒有名次" : "P" + p.pos).append(" · ").append(p.pts).append(" 分").append(p.wins > 0 ? " · " + p.wins + " 勝" : "").append(p.rival >= 0 ? "<small style=\"display:block;text-align:right;font-weight:500;color:var(--dim)\">勁敵 " + Career.name(p.rival) + " " + p.won + " 勝 " + p.lost + " 敗</small>" : "").append("</b></li>");
        }
        Dom.byId("crPast").setHidden(Career.past.isEmpty());
        Dom.byId("crHist").setInnerHTML(b.toString());
        Dom.byId("crEnd").setHidden(!has);
        Dom.byId("crQuit").setTextContent("放棄這段生涯");
        Dom.byId("crGo").setTextContent(sign ? pick < 0 ? "先選一支車隊" : has ? "簽約 · 開始第 " + (Career.year + 1) + " 季" : "簽約 · 開始生涯" : "出賽 · 第 " + (r + 1) + " 站");
        Dom.setDisabled(Dom.byId("crGo"), sign && pick < 0);
    }

    private static String stat(String k, String v) {
        return "<div><span>" + k + "</span><b>" + v + "</b></div>";
    }

    /** 這支車隊的資源與升級難度。 */
    private static String perk(int t) {
        int w = Career.waits(t), f = Career.fails(t);
        return "獎金 ×" + Standings.num(Career.fund(t)) + "，升級" + (w == 0 ? "馬上完成" : "要跑完 " + w + " 站才完成") + (f == 0 ? "、不會失敗" : "，" + f + "% 會失敗（退一半的錢）");
    }

    private static void ups() {
        Dom.byId("crUpN").setTextContent(perk(Career.team) + "。升級只在生涯的比賽有效，換車隊時每項會少一級。");
        Dom.El l = Dom.byId("crUpL");
        l.setInnerHTML("");
        for (int k = 0; k < Career.up.length; k++) {
            final int q = k;
            int c = Career.cost(k);
            StringBuilder pip = new StringBuilder();
            for (int i = 0; i < Career.MAX; i++) pip.append(i < Career.up[k] ? "<i class=\"on\"></i>" : "<i></i>");
            Dom.El row = Dom.create("div");
            row.setClassName("crUp");
            row.setInnerHTML("<div><b>" + Career.UP_NAME[k] + "</b><span class=\"crPip\" role=\"img\" aria-label=\"" + Career.up[k] + " / " + Career.MAX + " 級\">" + pip + "</span><small>" + Career.UP_NOTE[k] + "</small></div>");
            Dom.El b = Dom.create("button");
            b.setAttribute("type", "button");
            b.setAttribute("id", "crU" + k);
            b.setClassName("mini-btn");
            b.setTextContent(Career.wait[k] > 0 ? "還要 " + Career.wait[k] + " 站" : c < 0 ? "已滿級" : "升級 " + c + " 萬");
            Dom.setDisabled(b, c < 0 || c > Career.money || Career.wait[k] > 0);
            Dom.on(b, "click", e -> {
                if (Career.buy(q)) {
                    com.grid2026.save.Awards.career();
                    render();
                }
            }, false);
            row.appendChild(b);
            l.appendChild(row);
        }
    }

    /** 比賽設定的按鈕和原本的選項一致。 */
    private static void sets() {
        Dom.El len = Dom.byId("crLen");
        for (int i = 0; i < len.getChildElementCount(); i++) Dom.child(len, i).setAttribute("aria-pressed", String.valueOf(Dom.child(len, i).getAttribute("data-v").equals(String.valueOf(Career.minutes()))));
        int tk = Season.next(), stops = Career.stops(Season.raced());
        if (tk >= 0) {
            int laps = Career.laps(tk), hd = Tyres.hard(tk), wet = Options.wxLevel();
            StringBuilder b = new StringBuilder("大約跑幾圈後明顯變慢：");
            for (int i = wet > 0 ? Tyres.RAIN : 0; i < (wet > 0 ? Tyres.COMP.length : Tyres.RAIN); i++) {
                int tl = Career.tyreLaps(i, tk);
                b.append(i % 3 > 0 ? "、" : "").append(Tyres.NAME[i]).append(i < Tyres.RAIN ? "（" + Tyres.code(i, hd) + "）" : " ").append(tl >= laps ? "可跑完全程" : tl + " 圈");
            }
            Dom.byId("crTyN").setTextContent(b.append(wet > 0 ? "。路面是濕的，乾胎會打滑；" + Tyres.NAME[com.grid2026.car.Phy.bestComp(wet)] + "抓地力最好。" : "。C1 最硬、C5 最軟，每條賽道用其中三級。").toString());
            Dom.byId("crWxN").setTextContent(Options.mix() ? com.grid2026.race.Sky.forecast(tk, laps) + "。進站的輪胎由車隊照路面挑，比賽中也可以自己改。" : "");
            Dom.byId("crRule").setTextContent("這一站 " + laps + " 圈，" + (stops == 0 ? "不規定進站，可以一套輪胎跑完全程；想換胎也可以進站。" : "每台車都要進站換胎 " + stops + " 次，每少一次加罰 30 秒。"));
            for (String id : new String[] {"crTyre", "crPit", "crPit2"}) Menus.tyreLabels(id, hd);
        }
        StringBuilder q = new StringBuilder();
        for (int i = Season.raced(); i < Season.size() && i < Season.raced() + 5; i++)
            q.append(q.length() > 0 ? "、" : "").append(TrackDefs.ALL[Season.track(i)].zh).append(" ").append(Career.stops(i)).append(" 次");
        Dom.byId("crStops").setTextContent("接下來規定的進站次數：" + q);
        Dom.byId("crPitL").setTextContent((stops == 0 ? "想進站時換上" : stops == 1 ? "進站換上" : "第 1 次進站換上") + "（比賽中可在暫停選單改）");
        Dom.byId("crPit2Box").setHidden(stops < 2);
        Dom.byId("crWxBox").setHidden(Dom.byId("wxOpts").isHidden());
        Dom.byId("crJudgeN").setTextContent(Settings.judge().note);
        for (String[] s : SETS) {
            Dom.El to = Dom.byId(s[0]), from = Dom.byId(s[1]);
            for (int i = 0; i < from.getChildElementCount(); i++) Dom.child(to, i).setAttribute("aria-pressed", String.valueOf(Dom.child(from, i).getAttribute("aria-pressed")));
        }
        // 輪胎直接看設定：平常選的是計時賽時，原本的按鈕不會標出雨胎
        for (String[] s : new String[][] {{"crTyre", "tyre"}, {"crPit", "pitTyre"}, {"crPit2", "pitTyre2"}})
            for (int i = 0; i < Tyres.COMP.length; i++) Dom.child(Dom.byId(s[0]), i).setAttribute("aria-pressed", String.valueOf(Tyres.COMP[i].equals(Settings.u(s[1]))));
    }
}
