package com.grid2026.util;

/** 可增長的 int 陣列（取代 JS 的整數陣列 push）。 */
public final class IntList {
    private int[] a;
    private int n;

    public IntList() {
        this(8);
    }

    public IntList(int cap) {
        a = new int[Math.max(4, cap)];
    }

    public void add(int v) {
        if (n == a.length) {
            int[] b = new int[a.length * 2];
            System.arraycopy(a, 0, b, 0, n);
            a = b;
        }
        a[n++] = v;
    }

    public int get(int i) {
        return a[i];
    }

    public void add3(int x, int y, int z) {
        add(x);
        add(y);
        add(z);
    }

    public void set(int i, int v) {
        a[i] = v;
    }

    /** 內部陣列（長度可能大於 size）。 */
    public int[] raw() {
        return a;
    }

    public int size() {
        return n;
    }

    public void clear() {
        n = 0;
    }

    public int[] toArray() {
        int[] r = new int[n];
        System.arraycopy(a, 0, r, 0, n);
        return r;
    }
}
