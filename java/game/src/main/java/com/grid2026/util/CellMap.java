package com.grid2026.util;

import java.util.HashMap;

/**
 * 平面方格索引：格子 (gx, gz) → 一串值（原 js/core.js 的 HASH／CAPH：以 "gx,gz" 字串為鍵的 Map）。
 *
 * <p>JS 版查詢時一律依固定的格子順序、再依放入的先後走訪，所以這裡用整數鍵，結果的走訪順序與 JS 版相同。
 * 鍵：兩個座標各取 16 位元（賽道不會超過 ±32768 格）。
 */
public final class CellMap<T> {
    private final HashMap<Integer, T> map = new HashMap<>();

    private static Integer key(int gx, int gz) {
        return ((gx & 0xffff) << 16) | (gz & 0xffff);
    }

    public T get(int gx, int gz) {
        return map.get(key(gx, gz));
    }

    public void put(int gx, int gz, T v) {
        map.put(key(gx, gz), v);
    }

    public int size() {
        return map.size();
    }
}
