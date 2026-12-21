package com.grid2026.track;

/**
 * 全部 18 條賽道（原 js/core.js 的 TRACKS），依難度排列；順序就是選賽道畫面的順序。
 * 線形來自 bacinger/f1-circuits（MIT），投影成公尺（見 CREDITS.md）。
 */
public final class TrackDefs {
    private TrackDefs() {
    }

    public static final TrackDef[] ALL = {
        new TrackDef("park", 0.0, "Grid Park", "原創練習賽道", "虛構", 4.14, 12, 1, 8, 0.0, 30,
                17, "green", 0.0, 0.0, false, new TrackDef.Bank[]{},
                new TrackDef.Narrow[]{},
                "兩段長直道加一個髮夾彎，用來熟悉換檔、直道模式與電池管理。"),
        new TrackDef("at-1969", -1.0, "Red Bull Ring", "紅牛賽道", "奧地利 · 史匹堡", 4.318, 10, 1, 7.5, 0.0, 30,
                17, "green", 0.0, 0.0, false, new TrackDef.Bank[]{},
                new TrackDef.Narrow[]{},
                "只有 10 個彎，三段長直道接重煞彎，最容易上手的正式賽道。"),
        new TrackDef("it-1922", -1.0, "Monza", "蒙札", "義大利", 5.793, 11, 2, 7.5, 250.0, 28,
                16, "park", 0.0, 0.0, false, new TrackDef.Bank[]{},
                new TrackDef.Narrow[]{},
                "速度神殿。長直道接減速彎，重點是煞車點和直道模式的時機。"),
        new TrackDef("bh-2002", -1.0, "Bahrain", "巴林國際賽道", "巴林 · 薩基爾", 5.412, 15, 2, 7.5, 0.0, 30,
                18, "desert", 0.0, 0.0, false, new TrackDef.Bank[]{},
                new TrackDef.Narrow[]{},
                "多個重煞髮夾彎，出彎加速與電量回收決定圈速。"),
        new TrackDef("es-1991", -1.0, "Barcelona-Catalunya", "巴塞隆納－加泰隆尼亞", "西班牙 · 蒙梅洛", 4.657, 14, 2, 7.5, 0.0, 30,
                17, "park", 0.0, 0.0, false, new TrackDef.Bank[]{},
                new TrackDef.Narrow[]{},
                "經典測試賽道。超長起跑直道接 T1–T2，T3 高速長右彎最吃下壓力與左前胎，T9 Campsa 是坡頂盲彎，最後兩個右彎全油門衝回直道。"),
        new TrackDef("ca-1978", 1.0, "Gilles-Villeneuve", "吉爾·維倫紐夫賽道", "加拿大 · 蒙特婁", 4.361, 14, 3, 7.5, 0.0, 17,
                8, "park", 0.0, 0.0, false, new TrackDef.Bank[]{},
                new TrackDef.Narrow[]{},
                "島上的半永久賽道，牆很近，最後減速彎一碰就撞牆。"),
        // 3.4：發車格往前移 30 m（12 台車時最後兩排原本會落在 Club 彎的彎道裡；第一個彎仍在桿位前 360 m）
        new TrackDef("gb-1948", -1.0, "Silverstone", "銀石", "英國", 5.891, 18, 3, 7.5, 30.0, 30,
                17, "green", 0.0, 0.0, false, new TrackDef.Bank[]{},
                new TrackDef.Narrow[]{},
                "高速連續彎多，考驗下壓力設定與連續換向。"),
        new TrackDef("br-1940", 0.0, "Interlagos", "英特拉格斯", "巴西 · 聖保羅", 4.309, 15, 3, 7.5, 0.0, 22,
                13, "city", 0.0, 0.0, false, new TrackDef.Bank[]{},
                new TrackDef.Narrow[]{},
                "逆時針賽道，開場的 Senna S 是最好的超車點。"),
        new TrackDef("us-2012", 1.0, "Circuit of the Americas", "美洲賽道 COTA", "美國 · 奧斯汀", 5.513, 20, 3, 7.5, 0.0, 32,
                18, "prairie", 0.0, 0.0, false, new TrackDef.Bank[]{},
                new TrackDef.Narrow[]{},
                "逆時針。起跑後衝上約 20 公尺高、最陡超過 10% 的陡坡，坡頂就是 T1 左轉大髮夾；接著是一連串高速 S 彎，T11 髮夾彎後是超過 1 公里的背直道。"),
        new TrackDef("be-1925", -1.0, "Spa-Francorchamps", "斯帕", "比利時", 7.004, 19, 4, 7.5, 0.0, 28,
                16, "forest", 0.0, 0.0, false, new TrackDef.Bank[]{},
                new TrackDef.Narrow[]{},
                "7 公里，全年最長賽道。Kemmel 長直道和高速 Pouhon 左彎。"),
        new TrackDef("hu-1986", -1.0, "Hungaroring", "匈牙利賽道", "匈牙利 · 布達佩斯", 4.381, 14, 4, 7.5, 0.0, 24,
                14, "green", 0.0, 0.0, false, new TrackDef.Bank[]{},
                new TrackDef.Narrow[]{},
                "彎多直道少，幾乎沒有超車機會，排位就是一切。"),
        new TrackDef("nl-1948", -1.0, "Zandvoort", "贊德沃特", "荷蘭 · 贊德沃特", 4.259, 14, 4, 7, 0.0, 22,
                12, "dune", 450.0, 0.0, false, new TrackDef.Bank[]{new TrackDef.Bank(0.1994, 0.2322, 19, true), new TrackDef.Bank(0.8701, 0.9346, 18, true)},
                new TrackDef.Narrow[]{},
                "夾在海邊沙丘間、起伏不斷的老派賽道。T3 Hugenholtz 與最後一彎 Arie Luyendyk 是約 19 度與 18 度的高傾斜彎，傾斜越大越能用高速過彎；路窄、超車難。"),
        new TrackDef("jp-1962", -1.0, "Suzuka", "鈴鹿", "日本", 5.807, 18, 4, 7.5, 0.0, 22,
                13, "park", 0.0, 0.0, false, new TrackDef.Bank[]{},
                new TrackDef.Narrow[]{},
                "8 字形立體交叉，第一區的 S 字連續彎要一口氣串起來。"),
        new TrackDef("es-2026", -1.0, "Madring", "馬德里環賽道", "西班牙 · 馬德里", 5.474, 22, 4, 7.5, 0.0, 18,
                9, "city", 0.0, 0.0, false, new TrackDef.Bank[]{new TrackDef.Bank(0.41, 0.49, 13.5, false)},
                new TrackDef.Narrow[]{},
                "2026 年新加入的半街道賽道，穿過 IFEMA 展館區的連續技術彎，La Monumental 是路面帶傾斜角的長右彎，後段有連續重煞超車點。"),
        new TrackDef("az-2016", 1.0, "Baku City Circuit", "巴庫城市賽道", "亞塞拜然 · 巴庫", 6.003, 20, 4, 6.5, 0.0, 12,
                4, "city", 0.0, 0.0, false, new TrackDef.Bank[]{},
                new TrackDef.Narrow[]{new TrackDef.Narrow(0.424, 0.473, 5, 40, 1.2, true)},
                "逆時針街道賽。舊城區城堡旁的上坡彎道是全場最窄的一段（現實約 7.6 公尺，遊戲為了觸控操作放寬到約 10 公尺），兩側護牆緊貼路緣；之後是約 2.2 公里的全油門直道，尾流與直道模式決定超車。"),
        new TrackDef("sa-2021", 1.0, "Jeddah Corniche", "吉達濱海賽道", "沙烏地阿拉伯 · 吉達", 6.174, 27, 5, 7, 0.0, 12,
                4, "corniche", 0.0, 3.0, false, new TrackDef.Bank[]{new TrackDef.Bank(0.3703, 0.4178, 12, false)},
                new TrackDef.Narrow[]{},
                "全年最快的街道賽。27 個彎大多是全油門的高速盲彎，護牆緊貼路緣石，T13 是長長的大回轉（全場唯一有傾斜的彎，約 12°），最後的髮夾彎之後衝回起跑直道。"),
        new TrackDef("sg-2008", 1.0, "Marina Bay", "濱海灣賽道", "新加坡", 4.94, 19, 5, 6, 0.0, 9,
                3, "city", 0.0, 2.5, true, new TrackDef.Bank[]{},
                new TrackDef.Narrow[]{new TrackDef.Narrow(0.523, 0.539, 4.8, 0, 0, false)},
                "夜間街道賽。兩側都是護牆，19 個彎一個接一個，Anderson 橋一段特別窄；幾乎沒有能喘息的直道，專注力與體力是最大的敵人。"),
        new TrackDef("mc-1929", -1.0, "Monaco", "摩納哥", "摩納哥 · 蒙地卡羅", 3.337, 19, 5, 4.75, 0.0, 11.5,
                4, "city", 0.0, 0.0, false, new TrackDef.Bank[]{},
                new TrackDef.Narrow[]{},
                "狹窄街道、全年最慢的髮夾彎，兩側都是護欄，沒有犯錯空間。"),
    };

    /** 依代號找賽道，找不到傳回 -1。 */
    public static int indexOf(String id) {
        for (int i = 0; i < ALL.length; i++) if (ALL[i].id.equals(id)) return i;
        return -1;
    }
}
