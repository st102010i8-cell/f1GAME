package com.grid2026.ui;

import com.grid2026.bridge.Dom;
import com.grid2026.bridge.Js;
import com.grid2026.bridge.Storage;
import com.grid2026.input.TouchEdit;
import com.grid2026.race.Options;

/**
 * 手機版的分步流程（原 js/mobileflow.js）：窄或矮的畫面（body.compact）把選單分成四頁、下面一條固定的按鈕列——
 * 0 車手名稱 · 1 車隊 + 3D 車 + 引擎聲 · 2 賽道（調校捷徑、最佳單圈）· 3 排行榜 → 開始（只有計時賽有這一頁；正賽從第 2 頁開始）。
 * 回來的玩家直接從第 1 頁開始。桌機與平板的排版不受影響：沒有 body.compact 時這裡什麼都不做。
 * 另外：拖曳畫面空白的地方轉動車庫裡的車。
 */
public final class MobileFlow {
    private MobileFlow() {
    }

    /** 回來的玩家（已經存過車隊、賽道或名稱）直接從車隊那一步開始。 */
    public static int mstep = Storage.get("grid26.team") != null || Storage.get("grid26.track") != null || Storage.get("grid26.name") != null ? 1 : 0;
    /** 拖曳轉動的車庫車子角度、上次拖曳的時間（原 menuYaw、menuDragT）。 */
    public static double yaw, dragT = -1e9;
    /** 換頁過場中兩頁都套用（"1 2"；原 FL.mstepAttr）。 */
    private static String attrOverride;
    private static boolean sigDirty = true;

    static void stepAttr(String v) {
        attrOverride = v;
        sigDirty = true;
    }

    /** 下一格一定重畫按鈕列（原 mflowSig = ''）。 */
    static void dirty() {
        sigDirty = true;
    }

    static boolean on() {
        return Dom.body().getClassList().contains("compact") && ("menu".equals(Game.state) || "tracks".equals(Game.state)) && !TouchEdit.on;
    }

    /** 上面有視窗（教學詢問、設定、全螢幕說明、不是自己那一頁的排行榜）時藏起按鈕列，不會有第二個主按鈕和視窗搶。 */
    static boolean modal() {
        return SettingsView.isOpen() || !Dom.byId("fsHelp").isHidden() || !Dom.byId("tutAsk").isHidden() || (LbView.isOpen() && mstep != 3) || SeasonView.isOpen() || CareerView.isOpen() || AwardView.isOpen() || DailyView.isOpen();
    }

    private static final String[][] EYE = {{"#menu .topbar .eyebrow", "步驟 1 / 4 · 車手與車號", "步驟 2 / 4 · 選擇車隊"}, {"#trackScreen .topbar .eyebrow", "步驟 3 / 4 · 選擇賽道"},
            {"#lb .eyebrow", "步驟 4 / 4 · 計時賽排行榜"}};

    private static void eyebrows(boolean on) {
        for (String[] e : EYE) {
            Dom.El el = Dom.query(e[0]);
            if (el == null) continue;
            if (Dom.data(el, "orig") == null) Dom.data(el, "orig", el.getTextContent());
            String orig = Dom.data(el, "orig");
            String t = !on ? orig : e[0].startsWith("#menu") ? e[mstep == 0 ? 1 : 2] : e[0].startsWith("#lb") && mstep != 3 ? orig : e[1];
            if (!t.equals(el.getTextContent())) el.setTextContent(t);
        }
    }

    private static Boolean lOn, lModal;
    private static int lStep = -9;
    private static String lGo, lAttr;

    /** 每格檢查，但不建東西：四個條件之一變了才重畫按鈕列（原 mflowTick）。 */
    static void tick() {
        boolean on = on(), modal = on && modal();
        int step = on ? mstep : -1;
        String go = Dom.byId("go").getTextContent(), attr = on ? (attrOverride != null ? attrOverride : String.valueOf(mstep)) : "";
        if (!sigDirty && lOn != null && lOn == on && lModal == modal && lStep == step && go.equals(lGo) && attr.equals(lAttr)) return;
        sigDirty = false;
        lOn = on;
        lModal = modal;
        lStep = step;
        lGo = go;
        lAttr = attr;
        Dom.El b = Dom.body();
        b.getClassList().toggle("mflow", on);
        b.getClassList().toggle("mmodal", modal);
        if (!attr.equals(Dom.data(b, "mstep"))) Dom.data(b, "mstep", attr);
        Dom.byId("mNav").setHidden(!(on && !modal));
        eyebrows(on);
        Garage.frostReset();
        if (!on) return;
        String[][] L = {{"", "下一步 · 選車隊"}, {"上一步", "下一步 · 選賽道"}, {"上一步 · 車隊", Options.tt() ? "下一步 · 排行榜" : go}, {"上一步 · 賽道", go}};
        String[] l = mstep >= 0 && mstep < 4 ? L[mstep] : new String[] {"", ""};
        Dom.El prev = Dom.byId("mPrev");
        prev.setTextContent(l[0]);
        prev.getStyle().setProperty("visibility", l[0].isEmpty() ? "hidden" : "visible");
        Dom.byId("mNext").setTextContent(l[1]);
        Dom.El dots = Dom.byId("mDots");
        for (int k = 0; k < dots.getChildElementCount(); k++) Dom.child(dots, k).getClassList().toggle("on", k == mstep);
        // 每一頁都從最上面開始
        Dom.El ov = mstep < 2 ? Dom.byId("menu") : mstep == 2 ? Dom.byId("trackScreen") : Dom.byId("lb");
        if (ov != null) Dom.scrollTop(ov, 0);
    }

    static void install() {
        Dom.on(Dom.byId("mNext"), "click", e -> Flow.tap(e, () -> {
            if (mstep == 0) {
                Dom.byId("pName").blur();
                Dom.byId("pNum").blur();
                Game.flowStep(1);
            } else if (mstep == 1) Game.toTracks();
            else if (mstep == 2) {
                if (Options.tt()) Screens.openLB(); // 排行榜那一頁只有計時賽有
                else Game.startRace();
            } else if (mstep == 3) {
                Dom.byId("lb").setHidden(true);
                mstep = 2;
                Game.startRace();
            }
        }), false);
        Dom.on(Dom.byId("mPrev"), "click", e -> Flow.tap(e, () -> {
            if (mstep == 1) Game.flowStep(0);
            else if (mstep == 2) Game.toTeams(true);
            else if (mstep == 3) {
                Dom.byId("lb").setHidden(true);
                mstep = 2;
            }
        }), false);
        // 拖曳畫面空白的地方轉動預覽的車（選單在那裡讓觸控穿過去）
        Dom.El cv = Dom.byId("gl"), mv = Dom.byId("menu");
        Dom.on(cv, "pointerdown", e -> {
            if ("menu".equals(Game.state)) dragStart(cv, e);
        }, false);
        // 寬畫面：兩欄選單中間空的那一條（選單本身，不是卡片）也能轉車
        Dom.on(mv, "pointerdown", e -> {
            if ("menu".equals(Game.state) && !Dom.body().getClassList().contains("compact") && (Js.same(e.getTarget(), mv) || Dom.hasClass(e.getTarget(), "menuSheet"))) dragStart(mv, e);
        }, false);
        for (Dom.El el : new Dom.El[] {cv, mv}) {
            Dom.on(el, "pointermove", e -> {
                if (Double.isNaN(px)) return;
                yaw += (e.getClientX() - px) * 0.009;
                px = e.getClientX();
                dragT = Js.now();
            }, false);
            Dom.on(el, "pointerup pointercancel lostpointercapture", e -> px = Double.NaN, false);
        }
        // 按住催油門：放開的各種情況
        Dom.on(Dom.window(), "blur pagehide", e -> revUp(), false);
        Dom.on(Dom.document(), "visibilitychange", e -> {
            if (Dom.pageHidden()) revUp();
        }, false);
        Dom.onCapture(Dom.window(), "pointerup", e -> revUp(), true);
    }

    private static double px = Double.NaN;

    private static void dragStart(Dom.El el, Dom.Ev e) {
        px = e.getClientX();
        dragT = Js.now();
        Dom.capturePointer(el, e.getPointerId());
    }

    private static void revUp() {
        com.grid2026.audio.Engine.revHold = false;
        Dom.byId("revBtn").getClassList().remove("on");
    }
}
