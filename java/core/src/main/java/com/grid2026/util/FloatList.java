package com.grid2026.util;

/**
 * 可增長的 float 陣列（避免 ArrayList&lt;Float&gt; 的裝箱開銷），產生網格時用來累積頂點。
 */
public final class FloatList {
    private float[] a;
    private int n;

    public FloatList(int capacity) {
        a = new float[Math.max(16, capacity)];
    }

    public void add(float v) {
        if (n == a.length) grow();
        a[n++] = v;
    }

    public void add(float x, float y, float z) {
        if (n + 3 > a.length) grow();
        a[n++] = x; a[n++] = y; a[n++] = z;
    }

    private void grow() {
        float[] b = new float[a.length * 2];
        System.arraycopy(a, 0, b, 0, n);
        a = b;
    }

    public int size() { return n; }
    public float get(int i) { return a[i]; }
    public void set(int i, float v) { a[i] = v; }
    public void clear() { n = 0; }

    public float[] toArray() {
        float[] b = new float[n];
        System.arraycopy(a, 0, b, 0, n);
        return b;
    }
}
