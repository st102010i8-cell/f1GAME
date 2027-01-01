package com.grid2026.race;

/**
 * 比賽事件佇列：Java 只決定「發生了什麼」，文字、聲音、震動、畫面由 JS 處理（js/corebridge.js raceEvents）。
 *
 * <p>佇列是一個共用的 double[]（JS 端為 GridJ.evq）：q[0] = 事件數，之後每個事件 4 格：代碼、車號（在 cars 中的位置，-1 = 無）、
 * 兩個數值參數。每次比賽步驟或指令開始時清空，JS 在呼叫後依序處理，所以事件順序就是發生的順序。
 */
public final class Events {
    // ---- 流程 ----
    /** 進入新的比賽階段：a = 階段（{@link Race}.PH_*）。 */
    public static final int PHASE = 1;
    /** 紅燈亮了 a 盞（0 = 全部熄滅前重置）。 */
    public static final int LIGHTS = 2;
    /** 燈號熄滅，正賽開始。 */
    public static final int GO = 3;
    /** 暖胎圈結束、全部車回到發車格，紅燈即將亮起。 */
    public static final int FORM_END = 4;
    /** 玩家衝線（方格旗），a = 名次以外的資訊保留。 */
    public static final int FINISH = 5;
    /** 進入結算（結果已算好，見 Race.results）。 */
    public static final int RESULTS = 6;
    /** 玩家車物理事件旗標（CarCore.EV_*）：a = 旗標，放在這個位置讓提示的順序與原版相同。 */
    public static final int PEV = 7;
    /** 群眾音效：a = 0 開跑、1 衝線。 */
    public static final int CROWD = 8;
    /** 手機震動：a = 圖樣編號（JS 對照表）。 */
    public static final int BUZZ = 9;

    // ---- 計時 ----
    /** 個人最快圈：a = 圈速。 */
    public static final int LAP_PB = 20;
    /** 全場最快圈：a = 圈速。 */
    public static final int LAP_FASTEST = 21;
    /** 最後一圈。 */
    public static final int LAST_LAP = 22;
    /** OT 偵測點差距 1 秒內：a = 差距。 */
    public static final int OT_ON = 23;
    /** OT 偵測點差距超過 1 秒（失去資格）。 */
    public static final int OT_OFF = 24;
    /** 計時賽完成一圈：a = 圈速，b = 1 有效、0 無效（超出賽道界線，不列入排行榜與紀錄）。 */
    public static final int TT_LAP = 25;
    /** 計時賽賽道新紀錄：a = 圈速（JS 寫入 grid26.tt.*）。 */
    public static final int TT_RECORD = 26;

    // ---- 判罰 ----
    /** 判罰、警告或不追究（4.0.0-alpha.6；搶跑、界線、維修道超速都走這裡）：a = {@link Rules#recs} 的第幾筆。 */
    public static final int JUDGE = 40;
    /** 在界線外超車：請把位置還回去：a = 要還給哪一台車，b = 一共幾台。 */
    public static final int GIVE_ASK = 41;
    /** 不用再讓了：a = 1 已經讓回去，2 玩家已經放慢讓過、對方沒有超車，0 對方進站、完賽或停下來。 */
    public static final int GIVE_OK = 42;

    /** 安全車：a = {@code SafetyCar.E_*}，b = 哪一台車（-1 = 沒有）。 */
    public static final int SAFETY = 43;

    // ---- 自動進站 ----
    /** 自動進站開始。 */
    public static final int AP_START = 50;
    /** 玩家取消自動進站。 */
    public static final int AP_CANCEL = 51;
    /** 出站完成，交還控制。 */
    public static final int AP_DONE = 52;

    /** 還沒進站，前面就是維修道入口：a = 哪一側（賽道橫向，左正）。 */
    public static final int PIT_NEAR = 53;
    /** 手動限速器：a = 0 正要進維修道、還沒開限速器；1 出了維修道、限速器還開著。 */
    public static final int PIT_LIM = 55;
    /** 還沒進站，又跑完一圈：a = 還剩幾圈。 */
    public static final int PIT_DUE = 54;

    // ---- 暖胎圈 ----
    /** 暖胎圈開始：a = 0 自己跑、1 電腦帶跑。 */
    public static final int FORM_START = 60;
    /** 玩家已停妥（a = 1 時由電腦帶跑，不提示）。 */
    public static final int FORM_PARKED = 61;
    /** 回到起跑直道。 */
    public static final int FORM_APPROACH = 62;
    /** 超過 30 秒，交給電腦停車。 */
    public static final int FORM_AUTO_PARK = 63;
    /** 停太久，交給電腦帶跑。 */
    public static final int FORM_AUTO_LAP = 64;
    /** 不可超車警告：a = 1 第一次（震動）。 */
    public static final int FORM_NO_OT = 65;
    /** 已讓回原位。 */
    public static final int FORM_OT_OK = 66;
    /** 玩家接手。 */
    public static final int FORM_TAKEOVER = 67;
    /** 計時賽開始：a = 1 飛行圈、0 維修道出發。 */
    public static final int TT_START = 68;

    public double[] q = new double[1 + 4 * 64];

    public void clear() {
        q[0] = 0;
    }

    public void add(int code, int k, double a, double b) {
        int n = (int) q[0], o = 1 + n * 4;
        if (o + 4 > q.length) {
            double[] q2 = new double[q.length * 2];
            System.arraycopy(q, 0, q2, 0, q.length);
            q = q2;
            grown = true;
        }
        q[o] = code;
        q[o + 1] = k;
        q[o + 2] = a;
        q[o + 3] = b;
        q[0] = n + 1;
    }

    public void add(int code) {
        add(code, -1, 0, 0);
    }

    /** 陣列換了一塊（JS 要重新取得 GridJ.evq）。 */
    public boolean grown;
}
