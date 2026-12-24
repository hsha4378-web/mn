package krd.berdistan;

import static krd.berdistan.Blocks.*;

/**
 * Works out light and the visible faces of one chunk, looking at it and its 8 neighbours. One instance per worker thread.
 * Light is always computed from scratch inside the 48x48 window, so it can never go stale.
 */
public final class Mesher {
    private static final int W = 48, H = Chunk.H, YS = W * W;
    private final byte[] b = new byte[YS * H], m = new byte[YS * H], sky = new byte[YS * H], blk = new byte[YS * H];
    private final short[] top = new short[YS];
    private int[] queue = new int[1 << 16];
    private int qh, qt;
    private static final byte[] FILTER = new byte[256];
    static { for (int i = 0; i < 256; i++) FILTER[i] = (byte) (opaque(i) ? 16 : isLeaf(i) ? 1 : i == WATER || i == ICE ? 2 : i == LAVA ? 6 : 0); FILTER[ICE] = 16; }

    /** Three index-free quad lists, 3 ints per vertex (see Shaders.CHUNK_VERT for the packing). */
    public static final class Out { public Chunk chunk; public int[] data; public int opaque, cutout, water, minY, maxY; }

    private static final class Buf {
        int[] a = new int[1 << 15]; int n;
        void v(int p, int q, int r) { if (n + 3 > a.length) a = java.util.Arrays.copyOf(a, a.length * 2); a[n++] = p; a[n++] = q; a[n++] = r; }
    }
    private final Buf solid = new Buf(), cut = new Buf(), wat = new Buf();
    private final float[] bx = new float[60];
    private byte[] tint;

    private void push(int i) { queue[qt++] = i; if (qt == queue.length) qt = 0; if (qt == qh) { int[] q = new int[queue.length * 2]; int n = queue.length - qh; System.arraycopy(queue, qh, q, 0, n); System.arraycopy(queue, 0, q, n, qh); qt = queue.length; qh = 0; queue = q; } }

    /** nb = 3x3 chunks, row by row from (-1,-1). */
    public Out run(Chunk[] nb) {
        int max = 1;
        for (int k = 0; k < 9; k++) {
            Chunk c = nb[k]; int ox = k % 3 * 16, oz = k / 3 * 16;
            for (int y = 0; y < H; y++) for (int z = 0; z < 16; z++) {
                int s = Chunk.idx(0, y, z), d = (y * W + oz + z) * W + ox;
                System.arraycopy(c.blocks, s, b, d, 16); System.arraycopy(c.meta, s, m, d, 16);
            }
        }
        light();
        Chunk c = nb[4];
        tint = c.tint;
        byte[] li = new byte[256 * H];
        for (int y = 0; y < H; y++) for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) { int i = (y * W + z + 16) * W + x + 16; li[Chunk.idx(x, y, z)] = (byte) (sky[i] << 4 | blk[i]); }
        c.light = li;
        solid.n = cut.n = wat.n = 0;
        int lo = H, hi = 0;
        for (int y = 0; y < H; y++) for (int z = 16; z < 32; z++) { int i = (y * W + z) * W + 16; for (int x = 16; x < 32; x++, i++) if (b[i] != 0) { int before = solid.n + cut.n + wat.n; block(x, y, z, i); if (solid.n + cut.n + wat.n != before) { lo = Math.min(lo, y); hi = Math.max(hi, y + 1); } } }
        Out o = new Out();
        o.chunk = c; o.opaque = solid.n / 3; o.cutout = cut.n / 3; o.water = wat.n / 3; o.minY = Math.min(lo, hi); o.maxY = hi;
        o.data = new int[solid.n + cut.n + wat.n];
        System.arraycopy(solid.a, 0, o.data, 0, solid.n); System.arraycopy(cut.a, 0, o.data, solid.n, cut.n); System.arraycopy(wat.a, 0, o.data, solid.n + cut.n, wat.n);
        return o;
    }

    private void light() {
        java.util.Arrays.fill(sky, (byte) 0); java.util.Arrays.fill(blk, (byte) 0);
        qh = qt = 0;
        for (int i = 0; i < YS; i++) {
            int y = H - 1;
            while (y >= 0 && FILTER[b[y * YS + i] & 255] == 0) { sky[y * YS + i] = 15; y--; }
            top[i] = (short) (y + 1);
        }
        for (int z = 0; z < W; z++) for (int x = 0; x < W; x++) {
            int i = z * W + x, t = top[i], n = t;
            if (x > 0) n = Math.max(n, top[i - 1]); if (x < W - 1) n = Math.max(n, top[i + 1]); if (z > 0) n = Math.max(n, top[i - W]); if (z < W - 1) n = Math.max(n, top[i + W]);
            for (int y = t; y <= Math.min(n, H - 1); y++) push(y * YS + i);
        }
        spread(sky, true);
        qh = qt = 0;
        for (int i = 0; i < b.length; i++) if (b[i] != 0) { int l = get(b[i]).light; if (l > 0) { blk[i] = (byte) l; push(i); } }
        spread(blk, false);
    }
    private void spread(byte[] l, boolean isSky) {
        while (qh != qt) {
            int i = queue[qh++]; if (qh == queue.length) qh = 0;
            int v = l[i]; if (v <= 1) continue;
            int r = i % YS, x = r % W, z = r / W;
            if (x > 0) step(l, i - 1, v - 1); if (x < W - 1) step(l, i + 1, v - 1);
            if (z > 0) step(l, i - W, v - 1); if (z < W - 1) step(l, i + W, v - 1);
            if (i >= YS) step(l, i - YS, isSky && v == 15 ? 15 : v - 1);
            if (i < l.length - YS) step(l, i + YS, v - 1);
        }
    }
    private void step(byte[] l, int i, int v) { v -= FILTER[b[i] & 255]; if (v > l[i]) { l[i] = (byte) v; push(i); } }

    // ---------- faces ----------
    // normal: 0 -x, 1 +x, 2 -y, 3 +y, 4 -z, 5 +z, 6 plant
    private static final int[] OFF = {-1, 1, -YS, YS, -W, W};
    /** For each face the 4 corners (x,y,z as 0/1), counter-clockwise seen from outside. */
    private static final int[][] FACE = {
            {0, 0, 0, 0, 0, 1, 0, 1, 1, 0, 1, 0}, {1, 0, 1, 1, 0, 0, 1, 1, 0, 1, 1, 1},
            {0, 0, 0, 1, 0, 0, 1, 0, 1, 0, 0, 1}, {0, 1, 1, 1, 1, 1, 1, 1, 0, 0, 1, 0},
            {1, 0, 0, 0, 0, 0, 0, 1, 0, 1, 1, 0}, {0, 0, 1, 1, 0, 1, 1, 1, 1, 0, 1, 1}};
    public static final int SWAY = 1 << 21, TINT = 1 << 22, GREYTINT = 1 << 23, LIQ = 1 << 24, GLOW = 1 << 25;
    private final int[] vp = new int[4], vq = new int[4], vr = new int[4];

    private static int pos(float x, float y, float z) { return Math.round(x) | Math.round(y) << 9 | Math.round(z) << 21; }

    private void block(int x, int y, int z, int i) {
        int id = b[i] & 255; Block bl = get(id);
        int tv = tint[(z - 16) << 4 | x - 16] & 255;
        switch (bl.shape) {
            case CUBE: case LEAVES: {
                int fl = (bl.tinted && bl.shape == LEAVES ? TINT : 0) | (bl.sways ? SWAY : 0) | (bl.light > 9 ? GLOW : 0);
                Buf out = bl.opaque ? solid : cut;
                for (int f = 0; f < 6; f++) {
                    if (f == 2 && y == 0) continue;
                    int nid = f == 3 && y == H - 1 ? 0 : b[i + OFF[f]] & 255;
                    if (opaque(nid)) continue;
                    if (!bl.opaque && nid == id && (id == GLASS || (f & 1) == 0)) continue;
                    int tex = f == 3 ? bl.top : f == 2 ? bl.bottom : f >= 2 || true ? face(bl, m[i], f) : bl.side;
                    int ff = fl;
                    if (id == GRASS) ff |= f == 3 ? TINT : f != 2 ? GREYTINT : 0;
                    int tvv = id == LEAF_PINE ? 235 : id == LEAF_POP ? Math.min(tv, 105) : tv;
                    cube(out, x, y, z, i, f, tex, ff, tvv);
                }
                break;
            }
            case LIQUID: liquid(x, y, z, i, id, bl); break;
            case CROSS: case CROP: {
                int tex = bl.shape == CROP ? WHEAT_TEX[m[i] & 3] : bl.top, l = lightOf(i);
                float ox = 0, oz = 0;
                if (id != WHEATB) { int h = (x + 5) * 73 ^ (z + 3) * 151 ^ y * 37; ox = (h & 3) - 1.5f; oz = (h >> 2 & 3) - 1.5f; }
                float px = (x - 16) * 16, py = y * 16 - (id == WHEATB ? 1 : 0), pz = (z - 16) * 16;
                int fl = (bl.tinted ? TINT : 0) | (bl.sways ? SWAY : 0) | (bl.light > 9 ? GLOW : 0);
                float a = Math.max(0, 1 + ox), e = Math.min(16, 15 + ox), g = Math.max(0, 1 + oz), k = Math.min(16, 15 + oz);
                plane(px + a, pz + g, px + e, pz + k, py, tex, fl, l, tv); plane(px + a, pz + k, px + e, pz + g, py, tex, fl, l, tv);
                break;
            }
            default: {
                int nbits = 0;
                if (bl.shape == FENCE) { if (joins(b[i - 1])) nbits |= 1; if (joins(b[i + 1])) nbits |= 2; if (joins(b[i - W])) nbits |= 4; if (joins(b[i + W])) nbits |= 8; }
                int n = boxes(bl, m[i], nbits, bx), l = lightOf(i);
                Buf out = bl.shape == LADDER || bl.shape == FLAT ? cut : solid;
                for (int k = 0; k < n; k++) for (int f = 0; f < 6; f++) boxFace(out, bl, x, y, z, i, k * 6, f, l, tv);
            }
        }
    }
    private static final int[] WHEAT_TEX = {Tex.id("wheat0"), Tex.id("wheat1"), Tex.id("wheat2"), Tex.id("wheat3")};
    public static boolean joins(int id) { id &= 255; return id == FENCEB || opaque(id); }
    /** Which side picture a face shows; meta says where the front looks. */
    static int face(Block bl, int meta, int f) {
        if (f == 3) return bl.top; if (f == 2) return bl.bottom;
        int d = meta & 3, front = d == 0 ? 4 : d == 1 ? 1 : d == 2 ? 5 : 0;
        return f == front ? bl.front : bl.side;
    }
    private int lightOf(int i) { return sky[i] * 17 | blk[i] * 17 << 8 | 255 << 16; }

    private void plane(float x0, float z0, float x1, float z1, float y, int tex, int fl, int l, int tv) {
        int q = tex << 10 | 6 << 18 | fl;
        l |= tv << 24;
        cut.v(pos(x0, y, z0), 0 | 16 << 5 | q & ~SWAY, l); cut.v(pos(x1, y, z1), 16 | 16 << 5 | q & ~SWAY, l);
        cut.v(pos(x1, y + 16, z1), 16 | q, l); cut.v(pos(x0, y + 16, z0), q, l);
    }

    private void cube(Buf out, int x, int y, int z, int i, int f, int tex, int fl, int tv) {
        int front = i + OFF[f], ax = f >> 1;
        int[] fc = FACE[f];
        int s0 = 0, s2 = 0, s1 = 0, s3 = 0;
        for (int v = 0; v < 4; v++) {
            int cx = fc[v * 3], cy = fc[v * 3 + 1], cz = fc[v * 3 + 2];
            int d1, d2; boolean lim = false;
            if (ax == 0) { d1 = cy == 1 ? YS : -YS; d2 = cz == 1 ? W : -W; lim = cy == 1 ? y == H - 1 : y == 0; }
            else if (ax == 1) { d1 = cx == 1 ? 1 : -1; d2 = cz == 1 ? W : -W; }
            else { d1 = cy == 1 ? YS : -YS; d2 = cx == 1 ? 1 : -1; lim = cy == 1 ? y == H - 1 : y == 0; }
            int sk = 0, bk = 0, n = 0, occ = 0;
            if (front >= 0 && front < b.length) {
                sk += sky[front]; bk += blk[front]; n++;
                if (!lim) {
                    boolean o1 = opaque(b[front + d1]), o2 = opaque(b[front + d2]), o3 = opaque(b[front + d1 + d2]);
                    if (!o1) { sk += sky[front + d1]; bk += blk[front + d1]; n++; } if (!o2) { sk += sky[front + d2]; bk += blk[front + d2]; n++; }
                    if (!o3 && !(o1 && o2)) { sk += sky[front + d1 + d2]; bk += blk[front + d1 + d2]; n++; }
                    occ = o1 && o2 ? 3 : (o1 ? 1 : 0) + (o2 ? 1 : 0) + (o3 ? 1 : 0);
                }
            } else { sk = 15; n = 1; }
            int ao = 255 - occ * 48, sl = sk * 17 / n, sb = (fl & GLOW) != 0 ? 255 : bk * 17 / n;
            if (v == 0) s0 = ao + sl; else if (v == 1) s1 = ao + sl; else if (v == 2) s2 = ao + sl; else s3 = ao + sl;
            vp[v] = pos((x - 16 + cx) * 16, (y + cy) * 16, (z - 16 + cz) * 16);
            vq[v] = uv(f, cx * 16, cy * 16, cz * 16) | tex << 10 | f << 18 | fl;
            vr[v] = sl | sb << 8 | ao << 16 | tv << 24;
        }
        int r = s0 + s2 >= s1 + s3 ? 0 : 1; // split the quad along its brighter diagonal
        for (int k = 0; k < 4; k++) { int v = k + r & 3; out.v(vp[v], vq[v], vr[v]); }
    }
    /** Picture coordinates (0..16) for a corner given in 1/16 of the block. */
    static int uv(int f, float x, float y, float z) {
        float u, v;
        switch (f) { case 0: u = z; v = 16 - y; break; case 1: u = 16 - z; v = 16 - y; break; case 4: u = 16 - x; v = 16 - y; break; case 5: u = x; v = 16 - y; break; default: u = x; v = z; }
        return Math.round(u) | Math.round(v) << 5;
    }
    private void boxFace(Buf out, Block bl, int x, int y, int z, int i, int o, int f, int l, int tv) {
        float c = f == 0 ? bx[o] : f == 1 ? 16 - bx[o + 3] : f == 2 ? bx[o + 1] : f == 3 ? 16 - bx[o + 4] : f == 4 ? bx[o + 2] : 16 - bx[o + 5];
        if (c == 0) { if (f == 2 && y == 0 || f == 3 && y == H - 1) return; int n = b[i + OFF[f]] & 255; if (opaque(n)) return; }
        if (bl.shape == FLAT && f != 3) return;
        if (bl.shape == LADDER && f >> 1 == ((m[i] & 1) == 0 ? 0 : 2) || bl.shape == LADDER && f >> 1 == 1) return;
        int[] fc = FACE[f];
        int tex = face(bl, m[i], f), fl = bl.light > 9 ? GLOW : 0;
        if (bl.shape == BED && f == 3) { bed(out, x, y, z, m[i] & 3, bl.top, l | tv << 24); return; }
        for (int v = 0; v < 4; v++) {
            float cx = fc[v * 3] == 1 ? bx[o + 3] : bx[o], cy = fc[v * 3 + 1] == 1 ? bx[o + 4] : bx[o + 1], cz = fc[v * 3 + 2] == 1 ? bx[o + 5] : bx[o + 2];
            int t = uv(f, cx, cy, cz);
            if (bl.shape == LEVER && bx[o + 1] > 0) t = uv(f, cx, cy - 3, cz);
            if (bl.shape == TORCH && f != 3) t = (fc[v * 3 + (f < 2 ? 2 : 0)] == 1 ? 10 : 6) | (int) (16 - cy * 16 / 11) << 5;
            if (bl.shape == TORCH && f == 3) t = 7 + fc[v * 3] * 2 | 1 + fc[v * 3 + 2] * 2 << 5;
            out.v(pos((x - 16) * 16 + cx, y * 16 + cy, (z - 16) * 16 + cz), t | tex << 10 | f << 18 | fl, l | tv << 24);
        }
    }
    private void bed(Buf out, int x, int y, int z, int d, int tex, int l) {
        int[] fc = FACE[3];
        for (int v = 0; v < 4; v++) {
            int a = fc[v * 3], c = fc[v * 3 + 2], u, w; // the pillow points away from the door side
            if (d == 0) { u = a; w = 1 - c; } else if (d == 1) { u = c; w = a; } else if (d == 2) { u = a; w = c; } else { u = c; w = 1 - a; }
            out.v(pos((x - 16 + a) * 16, y * 16 + 9, (z - 16 + c) * 16), u * 16 | w * 16 << 5 | tex << 10 | 3 << 18, l);
        }
    }

    // ---------- liquids ----------
    /** Surface height in 1/16; meta 0 is a source, 1..7 flow weaker and weaker. */
    public static float level(int meta) { return 14 - (meta & 7) * 1.75f; }
    private float cell(int i, int id) {
        if ((b[i] & 255) != id) return opaque(b[i]) ? -1 : 0;
        return i + YS < b.length && (b[i + YS] & 255) == id ? 16 : level(m[i]);
    }
    private float corner(int i, int id, int dx, int dz) {
        float s = 0; int n = 0;
        for (int k = 0; k < 4; k++) { float h = cell(i + ((k & 1) == 0 ? 0 : dx) + ((k & 2) == 0 ? 0 : dz), id); if (h >= 16) return 16; if (h > 0) { s += h * 3; n += 3; } else if (h == 0) n++; }
        return s / Math.max(1, n);
    }
    private void liquid(int x, int y, int z, int i, int id, Block bl) {
        boolean above = y < H - 1 && (b[i + YS] & 255) == id;
        float h00 = above ? 16 : corner(i, id, -1, -W), h10 = above ? 16 : corner(i, id, 1, -W), h01 = above ? 16 : corner(i, id, -1, W), h11 = above ? 16 : corner(i, id, 1, W);
        Buf out = id == WATER ? wat : solid;
        int fl = LIQ | (id == LAVA ? GLOW : 0), l = lightOf(i);
        for (int f = 0; f < 6; f++) {
            if (f == 2 && y == 0) continue;
            int ni = i + OFF[f], n = ni >= 0 && ni < b.length ? b[ni] & 255 : 0;
            if (n == id || opaque(n) && f != 3 || f == 3 && above) continue;
            if (f != 3 && f != 2 && solid(n) && !opaque(n) && get(n).shape == CUBE) continue;
            int[] fc = FACE[f];
            int fl2 = f == 3 && y < H - 1 && ni < b.length ? sky[ni] * 17 | blk[ni] * 17 << 8 | 255 << 16 : l;
            // depth of water below the surface is packed where other blocks keep their tint
            int depth = 0; for (int k = i; k >= 0 && (b[k] & 255) == id && depth < 15; k -= YS) depth++;
            for (int v = 0; v < 4; v++) {
                int a = fc[v * 3], t = fc[v * 3 + 1], c = fc[v * 3 + 2];
                float hy = t == 0 ? 0 : a == 0 ? c == 0 ? h00 : h01 : c == 0 ? h10 : h11;
                out.v(pos((x - 16 + a) * 16, y * 16 + hy, (z - 16 + c) * 16), uv(f, a * 16, t * 16, c * 16) | bl.top << 10 | f << 18 | fl, fl2 | depth * 17 << 24);
            }
        }
    }
}
