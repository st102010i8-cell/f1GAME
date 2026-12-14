package com.grid2026.util;

/** 可增長的 float 陣列（頂點座標、貼圖座標；給 Three.js 的 Float32Array 用）。 */
public final class FloatList {
    private float[] a;
    private int n;

    public FloatList() {
        this(64);
    }

    public FloatList(int cap) {
        a = new float[Math.max(4, cap)];
    }

    private void grow(int need) {
        if (n + need <= a.length) return;
        int cap = a.length * 2;
        while (cap < n + need) cap *= 2;
        float[] b = new float[cap];
        System.arraycopy(a, 0, b, 0, n);
        a = b;
    }

    public void add(double v) {
        grow(1);
        a[n++] = (float) v;
    }

    public void add2(double x, double y) {
        grow(2);
        a[n++] = (float) x;
        a[n++] = (float) y;
    }

    public void add3(double x, double y, double z) {
        grow(3);
        a[n++] = (float) x;
        a[n++] = (float) y;
        a[n++] = (float) z;
    }

    public float get(int i) {
        return a[i];
    }

    public void set(int i, double v) {
        a[i] = (float) v;
    }

    public int size() {
        return n;
    }

    /** 內部陣列（長度可能大於 size）。 */
    public float[] raw() {
        return a;
    }
}
