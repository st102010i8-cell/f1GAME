package com.grid2026.util;

/**
 * 可增長的 int 陣列，產生網格時用來累積三角形索引。
 */
public final class IntList {
    private int[] a;
    private int n;

    public IntList(int capacity) {
        a = new int[Math.max(16, capacity)];
    }

    public void add(int v) {
        if (n == a.length) {
            int[] b = new int[a.length * 2];
            System.arraycopy(a, 0, b, 0, n);
            a = b;
        }
        a[n++] = v;
    }

    public int size() { return n; }
    public int get(int i) { return a[i]; }
    public void clear() { n = 0; }
}
