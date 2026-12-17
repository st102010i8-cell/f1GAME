package com.grid2026.util;

/** 可增長的 double 陣列（取代 JS 的數字陣列 push；不用 ArrayList&lt;Double&gt;，避免每個數字都包成物件）。 */
public final class DoubleList {
    private double[] a;
    private int n;

    public DoubleList() {
        this(16);
    }

    public DoubleList(int cap) {
        a = new double[Math.max(4, cap)];
    }

    public void add(double v) {
        if (n == a.length) {
            double[] b = new double[a.length * 2];
            System.arraycopy(a, 0, b, 0, n);
            a = b;
        }
        a[n++] = v;
    }

    public double get(int i) {
        return a[i];
    }

    public void set(int i, double v) {
        a[i] = v;
    }

    public int size() {
        return n;
    }

    public void clear() {
        n = 0;
    }

    /** 內部陣列（長度可能大於 size，讀到 size 為止）。 */
    public double[] raw() {
        return a;
    }

    public double[] toArray() {
        double[] r = new double[n];
        System.arraycopy(a, 0, r, 0, n);
        return r;
    }
}
