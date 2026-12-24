package krd.berdistan;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.GL30;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.utils.BufferUtils;
import java.nio.IntBuffer;

/** Quads that change every frame: creatures, items, sparks. Positions are relative to the camera. */
public final class Batch3D {
    private static final int V = 9; // ints per vertex
    private int[] a = new int[V * 4 * 1024];
    private int n;
    private int vao, vbo;
    private IntBuffer up = BufferUtils.newIntBuffer(V * 4 * 1024);
    public int color = 0xffffffff, light = 0xff;

    public Batch3D(int ibo) {
        GL30 gl = Gdx.gl30; int[] id = new int[1];
        gl.glGenVertexArrays(1, id, 0); vao = id[0]; vbo = gl.glGenBuffer();
        gl.glBindVertexArray(vao); gl.glBindBuffer(GL20.GL_ARRAY_BUFFER, vbo); gl.glBindBuffer(GL20.GL_ELEMENT_ARRAY_BUFFER, ibo);
        gl.glEnableVertexAttribArray(0); gl.glVertexAttribPointer(0, 3, GL20.GL_FLOAT, false, V * 4, 0);
        gl.glEnableVertexAttribArray(1); gl.glVertexAttribPointer(1, 3, GL20.GL_FLOAT, false, V * 4, 12);
        for (int i = 0; i < 3; i++) { gl.glEnableVertexAttribArray(2 + i); gl.glVertexAttribPointer(2 + i, 4, GL20.GL_UNSIGNED_BYTE, true, V * 4, 24 + i * 4); }
        gl.glBindVertexArray(0);
    }
    public void begin() { n = 0; }
    public int quads() { return n / V / 4; }
    /** 0..1 light values and glow. */
    public void light(float sky, float block, float glow) { light = b(sky) | b(block) << 8 | b(glow) << 16; }
    public void rgb(int rgb, float alpha) { color = rgb >> 16 & 255 | rgb & 0xff00 | (rgb & 255) << 16 | b(alpha) << 24; }
    private static int b(float v) { return Math.max(0, Math.min(255, (int) (v * 255 + .5f))); }

    public void vert(float x, float y, float z, float u, float v, int layer, float nx, float ny, float nz) {
        if (n + V > a.length) a = java.util.Arrays.copyOf(a, a.length * 2);
        a[n++] = Float.floatToRawIntBits(x); a[n++] = Float.floatToRawIntBits(y); a[n++] = Float.floatToRawIntBits(z);
        a[n++] = Float.floatToRawIntBits(u); a[n++] = Float.floatToRawIntBits(v); a[n++] = Float.floatToRawIntBits(layer);
        a[n++] = color; a[n++] = light; a[n++] = b(nx * .5f + .5f) | b(ny * .5f + .5f) << 8 | b(nz * .5f + .5f) << 16;
    }
    private void vert(Matrix4 m, float x, float y, float z, float u, float v, int layer, float nx, float ny, float nz) {
        float[] q = m.val;
        vert(q[0] * x + q[4] * y + q[8] * z + q[12], q[1] * x + q[5] * y + q[9] * z + q[13], q[2] * x + q[6] * y + q[10] * z + q[14], u, v, layer,
                (q[0] * nx + q[4] * ny + q[8] * nz) * ns, (q[1] * nx + q[5] * ny + q[9] * nz) * ns, (q[2] * nx + q[6] * ny + q[10] * nz) * ns);
    }
    private float ns = 1;
    private void scaleOf(Matrix4 m) { float[] q = m.val; ns = 1 / (float) Math.max(1e-6, Math.sqrt(q[0] * q[0] + q[1] * q[1] + q[2] * q[2])); }

    private static final float[][] C = {{0, 0, 0, 0, 0, 1, 0, 1, 1, 0, 1, 0}, {1, 0, 1, 1, 0, 0, 1, 1, 0, 1, 1, 1}, {0, 0, 0, 1, 0, 0, 1, 0, 1, 0, 0, 1}, {0, 1, 1, 1, 1, 1, 1, 1, 0, 0, 1, 0}, {1, 0, 0, 0, 0, 0, 0, 1, 0, 1, 1, 0}, {0, 0, 1, 1, 0, 1, 1, 1, 1, 0, 1, 1}};
    private static final float[][] NN = {{-1, 0, 0}, {1, 0, 0}, {0, -1, 0}, {0, 1, 0}, {0, 0, -1}, {0, 0, 1}};
    private static final float[] U = {0, 1, 1, 0}, W = {1, 1, 0, 0};

    /** A box with whole pictures on its sides; front is the +z side. Coordinates in 1/16. */
    public void box(Matrix4 m, float x0, float y0, float z0, float x1, float y1, float z1, int tex, int front) {
        scaleOf(m);
        for (int f = 0; f < 6; f++) { float[] c = C[f], k = NN[f]; int t = f == 5 ? front : tex;
            float w = f < 2 ? z1 - z0 : x1 - x0, h = f == 2 || f == 3 ? z1 - z0 : y1 - y0, us = f == 5 && front != tex ? 1 : Math.min(1, w / 16), vs = f == 5 && front != tex ? 1 : Math.min(1, h / 16);
            for (int v = 0; v < 4; v++) vert(m, (c[v * 3] == 0 ? x0 : x1) / 16, (c[v * 3 + 1] == 0 ? y0 : y1) / 16, (c[v * 3 + 2] == 0 ? z0 : z1) / 16, U[v] * us, W[v] * vs, t, k[0], k[1], k[2]); }
    }
    private final float[] bx = new float[60];
    /** A block (or a flat picture for plants) centred on the origin of m, one unit wide. */
    public void block(Matrix4 m, int id, int tint) {
        Blocks.Block b = Blocks.get(id);
        if (b.shape == Blocks.CROSS || b.shape == Blocks.CROP || b.shape == Blocks.LADDER || b.shape == Blocks.TORCH && false) { sprite(m, b.top, b.tinted ? tint : 0xffffff); return; }
        scaleOf(m);
        int n = Blocks.boxes(b, b.shape == Blocks.STAIRS ? 2 : b.shape == Blocks.CHEST ? 2 : 0, 0, bx), keep = color;
        for (int k = 0; k < n; k++) for (int f = 0; f < 6; f++) {
            int o = k * 6, t = Mesher.face(b, 2, f); float[] c = C[f], q = NN[f];
            if (id == Blocks.GRASS && f == 3 || b.shape == Blocks.LEAVES) tintBy(tint);
            for (int v = 0; v < 4; v++) { float x = bx[o + (c[v * 3] == 0 ? 0 : 3)], y = bx[o + 1 + (c[v * 3 + 1] == 0 ? 0 : 3)], z = bx[o + 2 + (c[v * 3 + 2] == 0 ? 0 : 3)]; int uv = Mesher.uv(f, x, y, z); vert(m, x / 16 - .5f, y / 16 - .5f, z / 16 - .5f, (uv & 31) / 16f, (uv >> 5 & 31) / 16f, t, q[0], q[1], q[2]); }
            color = keep;
        }
    }
    private void tintBy(int rgb) { int c = color; color = c & 0xff000000 | (c & 255) * (rgb >> 16 & 255) / 255 | (c >> 8 & 255) * (rgb >> 8 & 255) / 255 << 8 | (c >> 16 & 255) * (rgb & 255) / 255 << 16; }
    /** A picture with some thickness, made of a few slices. */
    public void sprite(Matrix4 m, int tex, int tint) {
        scaleOf(m); int keep = color; if (tint != 0xffffff) tintBy(tint);
        int inner = color;
        for (int k = 0; k < 6; k++) { float z = (k - 2.5f) * .0125f; if (k > 0 && k < 5) color = shade(inner, .72f); else color = inner; float nz = k < 3 ? -1 : 1;
            if (k > 0) { vert(m, -.5f, -.5f, z, 0, 1, tex, 0, 0, nz); vert(m, .5f, -.5f, z, 1, 1, tex, 0, 0, nz); vert(m, .5f, .5f, z, 1, 0, tex, 0, 0, nz); vert(m, -.5f, .5f, z, 0, 0, tex, 0, 0, nz); }
            if (k < 5) { vert(m, .5f, -.5f, z, 1, 1, tex, 0, 0, nz); vert(m, -.5f, -.5f, z, 0, 1, tex, 0, 0, nz); vert(m, -.5f, .5f, z, 0, 0, tex, 0, 0, nz); vert(m, .5f, .5f, z, 1, 0, tex, 0, 0, nz); } }
        color = keep;
    }
    private static int shade(int c, float f) { return c & 0xff000000 | (int) ((c & 255) * f) | (int) ((c >> 8 & 255) * f) << 8 | (int) ((c >> 16 & 255) * f) << 16; }

    public void upload() {
        if (n == 0) return;
        if (up.capacity() < n) up = BufferUtils.newIntBuffer(a.length);
        up.clear(); up.put(a, 0, n); up.flip();
        Gdx.gl30.glBindBuffer(GL20.GL_ARRAY_BUFFER, vbo);
        Gdx.gl30.glBufferData(GL20.GL_ARRAY_BUFFER, n * 4, up, GL20.GL_STREAM_DRAW);
    }
    public void draw() { draw(0, quads()); }
    public void draw(int from, int count) {
        if (count <= 0) return;
        Gdx.gl30.glBindVertexArray(vao);
        Gdx.gl30.glDrawElements(GL20.GL_TRIANGLES, count * 6, GL20.GL_UNSIGNED_INT, from * 24);
        Gdx.gl30.glBindVertexArray(0);
    }
    public void dispose() { Gdx.gl30.glDeleteVertexArrays(1, new int[]{vao}, 0); Gdx.gl30.glDeleteBuffer(vbo); }
}
