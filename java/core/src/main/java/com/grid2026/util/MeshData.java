package com.grid2026.util;

import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Mesh;
import com.badlogic.gdx.graphics.VertexAttribute;
import com.badlogic.gdx.graphics.VertexAttributes;
import com.badlogic.gdx.graphics.g3d.Material;
import com.badlogic.gdx.graphics.g3d.Model;
import com.badlogic.gdx.graphics.g3d.utils.ModelBuilder;

/**
 * 產生網格用的暫存區：累積頂點（位置、法線、貼圖座標）與三角形索引，最後轉成 libGDX 的 {@link Mesh}。
 *
 * <p>對應原版 Three.js 的 BufferGeometry + computeVertexNormals()。WebGL 1 的索引是 16 位元，
 * 所以一份網格最多 {@link #MAX_VERTS} 個頂點；超過時由呼叫端分成多份（見 {@link #isFull}）。</p>
 */
public final class MeshData {
    /** 每個頂點的 float 數：位置 3 + 法線 3 + 貼圖座標 2。 */
    public static final int STRIDE = 8;
    /** 一份網格的頂點上限（16 位元索引）。 */
    public static final int MAX_VERTS = 60000;

    private final FloatList v;
    private final IntList idx;

    public MeshData(int vertsHint) {
        v = new FloatList(vertsHint * STRIDE);
        idx = new IntList(vertsHint * 6);
    }

    /** 加一個頂點（法線先填 0，之後由 {@link #computeNormals} 算），回傳頂點編號。 */
    public int vertex(float x, float y, float z, float u, float uv) {
        int id = v.size() / STRIDE;
        v.add(x, y, z);
        v.add(0, 0, 0);
        v.add(u);
        v.add(uv);
        return id;
    }

    /** 加一個頂點並直接指定法線。 */
    public int vertex(float x, float y, float z, float nx, float ny, float nz, float u, float uv) {
        int id = v.size() / STRIDE;
        v.add(x, y, z);
        v.add(nx, ny, nz);
        v.add(u);
        v.add(uv);
        return id;
    }

    /** 加一個三角形（逆時針為正面）。 */
    public void tri(int a, int b, int c) {
        idx.add(a);
        idx.add(b);
        idx.add(c);
    }

    public int vertexCount() {
        return v.size() / STRIDE;
    }

    public int indexCount() {
        return idx.size();
    }

    public boolean isEmpty() {
        return idx.size() == 0;
    }

    /** 再加 extra 個頂點是否會超過上限。 */
    public boolean isFull(int extra) {
        return vertexCount() + extra > MAX_VERTS;
    }

    public float getY(int vert) {
        return v.get(vert * STRIDE + 1);
    }

    public void setY(int vert, float y) {
        v.set(vert * STRIDE + 1, y);
    }

    /** 以三角形面積加權平均出每個頂點的法線（同 Three.js computeVertexNormals）。 */
    public void computeNormals() {
        int nv = vertexCount();
        for (int i = 0; i < nv; i++) {
            v.set(i * STRIDE + 3, 0);
            v.set(i * STRIDE + 4, 0);
            v.set(i * STRIDE + 5, 0);
        }
        for (int k = 0; k < idx.size(); k += 3) {
            int a = idx.get(k), b = idx.get(k + 1), c = idx.get(k + 2);
            float ax = v.get(a * STRIDE), ay = v.get(a * STRIDE + 1), az = v.get(a * STRIDE + 2);
            float e1x = v.get(b * STRIDE) - ax, e1y = v.get(b * STRIDE + 1) - ay, e1z = v.get(b * STRIDE + 2) - az;
            float e2x = v.get(c * STRIDE) - ax, e2y = v.get(c * STRIDE + 1) - ay, e2z = v.get(c * STRIDE + 2) - az;
            float fx = e1y * e2z - e1z * e2y, fy = e1z * e2x - e1x * e2z, fz = e1x * e2y - e1y * e2x;
            int[] vs = {a, b, c};
            for (int q = 0; q < 3; q++) {
                int o = vs[q] * STRIDE + 3;
                v.set(o, v.get(o) + fx);
                v.set(o + 1, v.get(o + 1) + fy);
                v.set(o + 2, v.get(o + 2) + fz);
            }
        }
        for (int i = 0; i < nv; i++) {
            int o = i * STRIDE + 3;
            float x = v.get(o), y = v.get(o + 1), z = v.get(o + 2);
            float l = (float) Math.sqrt(x * x + y * y + z * z);
            if (l > 0) {
                v.set(o, x / l);
                v.set(o + 1, y / l);
                v.set(o + 2, z / l);
            } else {
                v.set(o + 1, 1);
            }
        }
    }

    /** 轉成 GPU 上的靜態網格。 */
    public Mesh toMesh() {
        int nv = vertexCount();
        Mesh m = new Mesh(true, nv, idx.size(), new VertexAttributes(
                new VertexAttribute(VertexAttributes.Usage.Position, 3, "a_position"),
                new VertexAttribute(VertexAttributes.Usage.Normal, 3, "a_normal"),
                new VertexAttribute(VertexAttributes.Usage.TextureCoordinates, 2, "a_texCoord0")));
        m.setVertices(v.toArray());
        short[] s = new short[idx.size()];
        for (int i = 0; i < s.length; i++) s[i] = (short) idx.get(i);
        m.setIndices(s);
        return m;
    }

    /** 加到 ModelBuilder 成為一個部件（Model 會負責釋放網格）。 */
    public void addTo(ModelBuilder mb, String id, Material mat) {
        if (isEmpty()) return;
        mb.part(id, toMesh(), GL20.GL_TRIANGLES, mat);
    }

    /** 單一網格直接做成 Model。 */
    public Model toModel(String id, Material mat) {
        ModelBuilder mb = new ModelBuilder();
        mb.begin();
        addTo(mb, id, mat);
        return mb.end();
    }
}
