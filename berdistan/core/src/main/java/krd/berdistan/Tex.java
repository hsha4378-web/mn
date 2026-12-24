package krd.berdistan;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** All pictures of the game, painted by code: one 32x32 layer per name. Colours are 0xAARRGGBB. */
public final class Tex {
    public static final int S = 32;
    private static final List<String> NAMES = new ArrayList<>();
    private static final java.util.HashMap<String, Integer> INDEX = new java.util.HashMap<>();

    public static synchronized int id(String name) {
        Integer i = INDEX.get(name);
        if (i == null) { i = NAMES.size(); NAMES.add(name); INDEX.put(name, i); }
        return i;
    }
    public static int count() { return NAMES.size(); }
    public static String name(int i) { return NAMES.get(i); }

    private final int[] p = new int[S * S];
    private final Random r;
    private final int seed;

    private Tex(String name) { seed = name.hashCode(); r = new Random(seed); }

    public static int[] paint(int layer) {
        Tex t = new Tex(NAMES.get(layer));
        t.draw(NAMES.get(layer));
        return t.p;
    }

    // ---------- helpers ----------
    static int mix(int a, int b, float t) {
        t = Math.max(0, Math.min(1, t));
        int o = 0;
        for (int s = 0; s < 32; s += 8) { int x = a >>> s & 255, y = b >>> s & 255; o |= ((int) (x + (y - x) * t + .5f) & 255) << s; }
        return o;
    }
    static int mul(int c, float f) {
        int rr = Math.min(255, (int) ((c >> 16 & 255) * f)), g = Math.min(255, (int) ((c >> 8 & 255) * f)), b = Math.min(255, (int) ((c & 255) * f));
        return c & 0xff000000 | rr << 16 | g << 8 | b;
    }
    private float hash(int x, int y, int k) {
        int h = seed + x * 374761393 + y * 668265263 + k * 1274126177;
        h = (h ^ h >>> 13) * 1274126177;
        return ((h ^ h >>> 16) & 0xffff) / 65535f;
    }
    /** Smooth noise that repeats at the tile border; n = cells across the tile. */
    private float noise(float x, float y, int n, int k) {
        x = x * n / S; y = y * n / S;
        int x0 = (int) Math.floor(x), y0 = (int) Math.floor(y);
        float fx = x - x0, fy = y - y0;
        fx = fx * fx * (3 - 2 * fx); fy = fy * fy * (3 - 2 * fy);
        int xa = Math.floorMod(x0, n), xb = (xa + 1) % n, ya = Math.floorMod(y0, n), yb = (ya + 1) % n;
        float a = hash(xa, ya, k), b = hash(xb, ya, k), c = hash(xa, yb, k), d = hash(xb, yb, k);
        return a + (b - a) * fx + (c - a) * fy + (a - b - c + d) * fx * fy;
    }
    private float fbm(float x, float y, int n, int k) { return noise(x, y, n, k) * .5f + noise(x, y, n * 2, k + 1) * .3f + noise(x, y, Math.min(32, n * 4), k + 2) * .2f; }
    private void set(int x, int y, int c) { if (x >= 0 && y >= 0 && x < S && y < S) p[y * S + x] = c; }
    private void wrap(int x, int y, int c) { p[Math.floorMod(y, S) * S + Math.floorMod(x, S)] = c; }
    private int get(int x, int y) { return x < 0 || y < 0 || x >= S || y >= S ? 0 : p[y * S + x]; }

    /** Mottled ground: goes from dark to light with noise plus fine grain. */
    private void ground(int dark, int light, int cells, float grain) {
        for (int y = 0; y < S; y++) for (int x = 0; x < S; x++) {
            float v = fbm(x, y, cells, 0);
            v = (v - .5f) * 1.7f + .5f + (r.nextFloat() - .5f) * grain;
            p[y * S + x] = mix(dark, light, v);
        }
    }
    private void rect(int x0, int y0, int w, int h, int c) { for (int y = y0; y < y0 + h; y++) for (int x = x0; x < x0 + w; x++) set(x, y, c); }
    private void grainRect(int x0, int y0, int w, int h, int c, float g) { for (int y = y0; y < y0 + h; y++) for (int x = x0; x < x0 + w; x++) set(x, y, mul(c, 1 + (r.nextFloat() - .5f) * g)); }
    private void disc(float cx, float cy, float rx, float ry, int c) {
        for (int y = 0; y < S; y++) for (int x = 0; x < S; x++) {
            float dx = (x + .5f - cx) / rx, dy = (y + .5f - cy) / ry, d = dx * dx + dy * dy;
            if (d <= 1) set(x, y, mul(c, 1.18f - .35f * d + (-dx - dy) * .12f));
        }
    }
    private void line(float x0, float y0, float x1, float y1, float w, int c) {
        float dx = x1 - x0, dy = y1 - y0, l2 = dx * dx + dy * dy;
        for (int y = 0; y < S; y++) for (int x = 0; x < S; x++) {
            float px = x + .5f - x0, py = y + .5f - y0, t = l2 == 0 ? 0 : Math.max(0, Math.min(1, (px * dx + py * dy) / l2));
            float ex = px - dx * t, ey = py - dy * t, d = (float) Math.sqrt(ex * ex + ey * ey);
            if (d <= w / 2) { float side = (ex + ey) / w; set(x, y, mul(c, 1 - side * .45f)); }
        }
    }
    private void poly(int c, float... v) {
        int n = v.length / 2;
        for (int y = 0; y < S; y++) for (int x = 0; x < S; x++) {
            boolean in = false;
            float px = x + .5f, py = y + .5f;
            for (int i = 0, j = n - 1; i < n; j = i++) {
                float xi = v[i * 2], yi = v[i * 2 + 1], xj = v[j * 2], yj = v[j * 2 + 1];
                if (yi > py != yj > py && px < (xj - xi) * (py - yi) / (yj - yi) + xi) in = !in;
            }
            if (in) set(x, y, mul(c, 1.12f - (x + y) / 64f * .3f));
        }
    }
    /** Dark rim round a drawn item so that it reads on any background. */
    private void outline() {
        int[] q = p.clone();
        for (int y = 0; y < S; y++) for (int x = 0; x < S; x++) if (q[y * S + x] >>> 24 == 0) {
            int c = 0;
            for (int k = 0; k < 4; k++) {
                int nx = x + (k == 0 ? 1 : k == 1 ? -1 : 0), ny = y + (k == 2 ? 1 : k == 3 ? -1 : 0);
                if (nx >= 0 && ny >= 0 && nx < S && ny < S && q[ny * S + nx] >>> 24 != 0) c = q[ny * S + nx];
            }
            if (c != 0) p[y * S + x] = mul(c, .32f) | 0xff000000;
        }
    }
    private void clear(int c) { java.util.Arrays.fill(p, c); }

    /** Rounded stones in mortar. */
    private void stones(int count, int mortar, int dark, int light) {
        float[] cx = new float[count], cy = new float[count], sh = new float[count];
        for (int i = 0; i < count; i++) { // spread the centres out
            float best = -1;
            for (int t = 0; t < 12; t++) {
                float x = r.nextFloat() * S, y = r.nextFloat() * S, m = 1e9f;
                for (int j = 0; j < i; j++) m = Math.min(m, tor(x, y, cx[j], cy[j]));
                if (m > best) { best = m; cx[i] = x; cy[i] = y; }
            }
            sh[i] = r.nextFloat();
        }
        for (int y = 0; y < S; y++) for (int x = 0; x < S; x++) {
            float a = 1e9f, b = 1e9f; int ai = 0;
            for (int i = 0; i < count; i++) { float d = (float) Math.sqrt(tor(x, y, cx[i], cy[i])); if (d < a) { b = a; a = d; ai = i; } else if (d < b) b = d; }
            float e = b - a;
            float dx = x - cx[ai], dy = y - cy[ai];
            if (dx > 16) dx -= 32; if (dx < -16) dx += 32; if (dy > 16) dy -= 32; if (dy < -16) dy += 32;
            int c = mix(dark, light, sh[ai] * .55f + .22f + fbm(x, y, 8, 3) * .35f - (dx + dy) * .035f);
            p[y * S + x] = e < 1.3f ? mul(mortar, .85f + r.nextFloat() * .25f) : e < 2.4f ? mul(c, .84f) : c;
        }
    }
    private static float tor(float x, float y, float a, float b) { float dx = Math.abs(x - a), dy = Math.abs(y - b); dx = Math.min(dx, S - dx); dy = Math.min(dy, S - dy); return dx * dx + dy * dy; }

    private void bricks(int bw, int bh, int mortar, int dark, int light) {
        for (int y = 0; y < S; y++) for (int x = 0; x < S; x++) {
            int row = y / bh, xx = x + (row % 2) * bw / 2, col = (xx % S) / bw, lx = xx % bw, ly = y % bh;
            if (lx == 0 || ly == 0) { p[y * S + x] = mul(mortar, .9f + r.nextFloat() * .2f); continue; }
            float v = hash(col, row, 9) * .5f + fbm(x, y, 8, 1) * .5f;
            int c = mix(dark, light, v);
            if (ly == 1 || lx == 1) c = mul(c, 1.13f); else if (ly == bh - 1 || lx == bw - 1) c = mul(c, .82f);
            p[y * S + x] = c;
        }
    }
    private void ore(int a, int b) {
        paintInto("stone");
        for (int i = 0; i < 7; i++) {
            float cx = 4 + r.nextFloat() * 24, cy = 4 + r.nextFloat() * 24, w = 2 + r.nextFloat() * 2.4f, h = 1.6f + r.nextFloat() * 2f;
            disc(cx + .8f, cy + .9f, w + .9f, h + .9f, 0xff4b4a4c);
            disc(cx, cy, w, h, mix(a, b, r.nextFloat()));
            set((int) (cx - w * .4f), (int) (cy - h * .4f), mul(b, 1.4f));
        }
    }
    private void paintInto(String n) { Tex t = new Tex(n); t.draw(n); System.arraycopy(t.p, 0, p, 0, p.length); }
    private void logSide(int dark, int light, boolean marks) {
        for (int y = 0; y < S; y++) for (int x = 0; x < S; x++) {
            float v = noise(x, y / 4f, 16, 1) * .65f + noise(x, y, 8, 2) * .35f;
            if (noise(x + noise(x, y, 4, 7) * 3, y / 5f, 8, 4) < .25f) v *= .4f;
            p[y * S + x] = mix(dark, light, v + (r.nextFloat() - .5f) * .12f);
        }
        if (marks) for (int i = 0; i < 8; i++) { int x = r.nextInt(S), y = r.nextInt(S), l = 3 + r.nextInt(6); for (int k = 0; k < l; k++) { wrap(x + k, y, 0xff3a3631); if (k > 0 && k < l - 1) wrap(x + k, y + 1, 0xff57524a); } }
    }
    private void logTop(int bark, int wood) {
        for (int y = 0; y < S; y++) for (int x = 0; x < S; x++) {
            float dx = x - 15.5f, dy = y - 15.5f, d = Math.max(Math.abs(dx), Math.abs(dy)) * .45f + (float) Math.sqrt(dx * dx + dy * dy) * .55f + noise(x, y, 4, 1) * 2.4f;
            p[y * S + x] = d > 15.2f ? mul(bark, .8f + r.nextFloat() * .4f) : mul(wood, 1.03f - (Math.sin(d * 1.9f) > .35 ? .17f : 0) + (r.nextFloat() - .5f) * .06f);
        }
    }
    private void planks(int c) {
        for (int y = 0; y < S; y++) for (int x = 0; x < S; x++) {
            int row = y / 8, ly = y % 8, seam = (row * 13 + 6) % 32;
            float g = noise(x / 3f, y + row * 7, 32, 2) * .22f + noise(x, y, 8, 5) * .12f + hash(row, 0, 4) * .14f;
            int q = mul(c, .82f + g);
            if (ly == 7 || x == seam) q = mul(c, .52f); else if (ly == 0) q = mul(q, 1.12f);
            if ((x == (seam + 2) % 32 || x == (seam + 30) % 32) && ly == 3) q = mul(c, .45f);
            p[y * S + x] = q;
        }
    }
    private void leaves(int dark, int light, boolean needles) {
        clear(0);
        for (int i = 0; i < (needles ? 210 : 135); i++) {
            int x = r.nextInt(S), y = r.nextInt(S);
            int c = mix(dark, light, i / (needles ? 210f : 135f) * .75f + r.nextFloat() * .25f);
            if (needles) { int s = r.nextBoolean() ? 1 : -1; for (int k = 0; k < 4; k++) wrap(x + k * s, y + k / 2, mul(c, 1.1f - k * .08f)); }
            else { wrap(x, y, c); wrap(x + 1, y, mul(c, 1.1f)); wrap(x, y + 1, mul(c, .85f)); wrap(x + 1, y + 1, c); if (r.nextBoolean()) wrap(x + 2, y + 1, mul(c, .8f)); else wrap(x - 1, y, mul(c, 1.15f)); }
        }
    }
    private void blades(int n, int c1, int c2, int minH, int maxH) {
        for (int i = 0; i < n; i++) {
            float x = 3 + r.nextFloat() * 26, h = minH + r.nextFloat() * (maxH - minH), lean = (r.nextFloat() - .5f) * 9;
            int c = mix(c1, c2, r.nextFloat());
            for (int k = 0; k < h; k++) { float t = k / h; int xx = (int) (x + lean * t * t); set(xx, 31 - k, mul(c, .65f + t * .55f)); if (t < .5f) set(xx + 1, 31 - k, mul(c, .55f + t * .5f)); }
        }
    }
    private void flower(int petal, int centre, int n, float size) {
        blades(6, 0xff3e6b2c, 0xff5e9440, 5, 11);
        for (int i = 0; i < n; i++) {
            float x = n == 1 ? 16 : 7 + i * 18f / (n - 1), y = 9 + r.nextInt(6);
            line(16 + (x - 16) * .3f, 31, x, y, 1.6f, 0xff4b8036);
            for (int k = 0; k < 6; k++) disc(x + (float) Math.cos(k * 1.05) * size, y + (float) Math.sin(k * 1.05) * size, size * .72f, size * .72f, mul(petal, .92f + (k & 1) * .12f));
            disc(x, y, size * .62f, size * .62f, centre);
        }
    }
    private void sapling(int leaf) { line(16, 31, 16, 12, 2.2f, 0xff6d4f33); for (int i = 0; i < 9; i++) disc(16 + (r.nextFloat() - .5f) * 15, 6 + r.nextFloat() * 13, 3.6f, 3, mix(mul(leaf, .7f), leaf, r.nextFloat())); }
    private void metal(int c) {
        for (int y = 0; y < S; y++) for (int x = 0; x < S; x++) {
            float v = .95f + noise(x, y / 4f, 8, 1) * .12f - (x + y - 31) * .004f;
            int e = Math.min(Math.min(x, y), Math.min(31 - x, 31 - y));
            if (e == 0) v = .55f; else if (e == 1 || e == 2) v *= x < y ? 1.2f : .85f; else if (e == 3) v *= .8f;
            p[y * S + x] = mul(c, v);
        }
        int[] q = {5, 26}; for (int a : q) for (int b : q) { rect(a - 1, b - 1, 2, 2, mul(c, 1.35f)); set(a, b, mul(c, .6f)); }
    }
    private void wool(int c) {
        for (int y = 0; y < S; y++) for (int x = 0; x < S; x++) {
            float v = .86f + noise(x, y, 8, 1) * .18f + (((x + y) & 3) == 0 ? -.09f : 0) + (((x - y) & 3) == 1 ? .06f : 0) + (r.nextFloat() - .5f) * .05f;
            p[y * S + x] = mul(c, v);
        }
    }
    private void kilim() {
        int red = 0xffa3262a, dark = 0xff2b2230, cream = 0xffeadfc3, gold = 0xffd99a2b, green = 0xff2f6b4f;
        for (int y = 0; y < S; y++) for (int x = 0; x < S; x++) {
            int mx = x < 16 ? x : 31 - x, my = y < 16 ? y : 31 - y, d = (15 - mx) + (15 - my) / 2 * 2;
            int c = red;
            if (my < 2) c = dark; else if (my == 2 || my == 5) c = cream; else if (my < 5) c = ((x / 2 + my) & 1) == 0 ? gold : green;
            else if (d < 4) c = gold; else if (d < 7) c = dark; else if (d < 9) c = cream; else if (d < 13) c = green; else if (d < 15) c = cream; else if (d > 20 && d < 23) c = gold;
            p[y * S + x] = mul(c, .9f + ((x + y) & 1) * .1f + (r.nextFloat() - .5f) * .08f);
        }
    }
    private void fur(int c, float contrast) { for (int y = 0; y < S; y++) for (int x = 0; x < S; x++) set(x, y, mul(c, 1 - contrast / 2 + noise(x, y / 2f, 16, 1) * contrast + (r.nextFloat() - .5f) * .07f)); }

    // ---------- the pictures ----------
    private static final int[] TIER_COL = {0xffa9793f, 0xff8b8d91, 0xffd9814a, 0xffd5dbe0, 0xff27b7b0};
    private static final String[] TIERS = {"wood", "stone", "copper", "iron", "turq"};

    private void draw(String n) {
        if (n.startsWith("i_")) { item(n.substring(2)); outline(); return; }
        if (n.startsWith("m_")) { skin(n.substring(2)); return; }
        if (n.startsWith("wool_")) {
            switch (n.substring(5)) { case "white": wool(0xfff0ece2); break; case "red": wool(0xffb5312f); break; case "yellow": wool(0xffe9b52f); break; case "green": wool(0xff4a8a45); break; case "blue": wool(0xff2f65a8); break; default: wool(0xff35323a); }
            return;
        }
        switch (n) {
            case "stone": ground(0xff6f7074, 0xffa1a09f, 4, .16f); for (int i = 0; i < 4; i++) { float x = r.nextInt(32), y = r.nextInt(32); for (int k = 0; k < 9; k++) { wrap((int) x, (int) y, 0xff66666b); wrap((int) x, (int) y + 1, 0xffaeadab); x += 1; y += r.nextFloat() - .4f; } } break;
            case "dirt": ground(0xff5f4531, 0xff94704e, 5, .35f); for (int i = 0; i < 9; i++) { int x = r.nextInt(32), y = r.nextInt(32); wrap(x, y, 0xffb09a80); wrap(x + 1, y, 0xff9a8468); wrap(x, y + 1, 0xff4d3727); } break;
            case "grass_top": ground(0xff8c8c8c, 0xffdedede, 6, .4f); for (int i = 0; i < 60; i++) { int x = r.nextInt(32), y = r.nextInt(32); wrap(x, y, 0xffe9e9e9); wrap(x, y + 1, 0xffb5b5b5); wrap(x, y + 2, 0xff858585); } break;
            // alpha 254 marks the pixels that take the biome's grass colour
            case "grass_side": { paintInto("dirt"); for (int x = 0; x < S; x++) { int h = 5 + (int) (noise(x, 0, 16, 5) * 7); for (int y = 0; y < h; y++) { int g = (int) (135 + noise(x, y, 16, 6) * 80 + (y == 0 ? 20 : 0) - (y == h - 1 ? 45 : 0)); set(x, y, 0xfe000000 | g << 16 | g << 8 | g); } set(x, h, mul(get(x, h), .7f)); } break; }
            case "snow_side": { paintInto("dirt"); for (int x = 0; x < S; x++) { int h = 7 + (int) (noise(x, 0, 8, 5) * 6); for (int y = 0; y < h; y++) set(x, y, mul(0xffdfe7f0, y == h - 1 ? .8f : .96f + noise(x, y, 8, 3) * .06f)); set(x, h, mul(get(x, h), .7f)); } break; }
            case "sand": ground(0xffcfb27a, 0xffecd9a6, 4, .3f); for (int y = 0; y < S; y++) for (int x = 0; x < S; x++) if (Math.sin((y + noise(x, y, 4, 8) * 7) * Math.PI / 4) > .8) p[y * S + x] = mul(p[y * S + x], .94f); break;
            case "gravel": stones(34, 0xff57534f, 0xff77716c, 0xffb3aca4); break;
            case "limestone": ground(0xffc2bba9, 0xffe9e3d3, 3, .1f); for (int y = 0; y < S; y++) for (int x = 0; x < S; x++) { int yy = (int) (y + noise(x, y, 4, 8) * 5); if (yy % 11 == 0) p[y * S + x] = mul(p[y * S + x], .8f); else if (yy % 11 == 1) p[y * S + x] = mul(p[y * S + x], 1.05f); } break;
            case "slate": for (int y = 0; y < S; y++) for (int x = 0; x < S; x++) { float v = noise(x / 3f, y + noise(x, y, 4, 2) * 3, 16, 1) * .7f + noise(x, y, 8, 3) * .3f; set(x, y, mix(0xff2f3340, 0xff5d6474, v)); } break;
            case "bedrock": stones(12, 0xff17161b, 0xff26242c, 0xff57535f); break;
            case "water": ground(0xff2a7fa5, 0xff5bb6cf, 4, .05f); break;
            case "lava": for (int y = 0; y < S; y++) for (int x = 0; x < S; x++) { float v = fbm(x + noise(x, y, 4, 9) * 8, y, 4, 1); set(x, y, v < .42f ? mix(0xff5a1408, 0xffc93a08, v / .42f) : mix(0xfff06a10, 0xffffe06a, (v - .42f) * 2.6f)); } break;
            case "snow": ground(0xffcbd6e4, 0xffe6edf5, 4, .10f); break;
            case "ice": ground(0xff8cc3e4, 0xffd3efff, 3, .04f); for (int i = 0; i < 5; i++) line(r.nextInt(32), r.nextInt(32), r.nextInt(32), r.nextInt(32), 1, 0xffecfaff); break;
            case "clay": ground(0xff8b6f5e, 0xffb7988a, 3, .08f); break;
            case "redearth": ground(0xff9a4a2c, 0xffcf7a49, 4, .2f); for (int y = 0; y < S; y++) for (int x = 0; x < S; x++) if ((y + (int) (noise(x, y, 4, 3) * 4)) % 10 < 2) p[y * S + x] = mul(p[y * S + x], .86f); break;
            case "log_oak": logSide(0xff3f2f22, 0xff8a6d4e, false); break;
            case "log_pop": logSide(0xff9f9d8d, 0xffd2cfbf, true); break;
            case "log_pine": logSide(0xff4a2a1c, 0xffa5623c, false); break;
            case "log_oak_top": logTop(0xff5a4430, 0xffc09865); break;
            case "log_pop_top": logTop(0xffb8b5a5, 0xffe5d3a4); break;
            case "log_pine_top": logTop(0xff6b3f2a, 0xffcf9660); break;
            case "plank_oak": planks(0xffb98d59); break;
            case "plank_pop": planks(0xffe3cf9f); break;
            case "plank_pine": planks(0xffa8623a); break;
            case "leaf_oak": leaves(0xff5a5a5a, 0xffdadada, false); break;
            case "leaf_pop": leaves(0xff7a7a6a, 0xfff2f2dc, false); break;
            case "leaf_pine": leaves(0xff3e4a48, 0xffa3b5ad, true); break;
            case "sap_oak": sapling(0xff5f9a3f); break;
            case "sap_pop": sapling(0xffa6c653); break;
            case "sap_pine": line(16, 31, 16, 5, 2, 0xff6b3f2a); for (int i = 0; i < 6; i++) poly(mix(0xff2f5c42, 0xff4b8258, i / 6f), 16, 3 + i * 4, 21 + i, 9 + i * 4, 11 - i, 9 + i * 4); break;
            case "pomegranate": for (int i = 0; i < 26; i++) disc(6 + r.nextFloat() * 20, 8 + r.nextFloat() * 18, 3.4f, 2.8f, mix(0xff2f6b2c, 0xff69a544, r.nextFloat())); line(16, 31, 16, 22, 2.4f, 0xff6d4f33); for (int i = 0; i < 4; i++) { float x = 8 + i * 5.3f, y = 12 + (i * 7 % 10); disc(x, y, 3.3f, 3.3f, 0xffc92d3a); set((int) x, (int) y - 4, 0xffe8a13c); set((int) x - 1, (int) y - 4, 0xffc92d3a); } break;
            case "ore_coal": ore(0xff17171b, 0xff34343c); break;
            case "ore_copper": ore(0xffc8683a, 0xff4fae8a); break;
            case "ore_iron": ore(0xffb58263, 0xffe0bd9c); break;
            case "ore_silver": ore(0xffbcc6d2, 0xffeef4fa); break;
            case "ore_gold": ore(0xffd99a1c, 0xffffdf5a); break;
            case "ore_turq": ore(0xff119a97, 0xff5fe6d8); break;
            case "crystal": for (int i = 0; i < 6; i++) { float x = 5 + i * 4.4f, h = 9 + r.nextFloat() * 17, l = (x - 16) * .45f; poly(mix(0xff5a7ff0, 0xffa8e8ff, r.nextFloat()), x - 2.6f, 32, x + l - 2.2f, 32 - h * .8f, x + l, 32 - h, x + l + 2.2f, 32 - h * .8f, x + 2.6f, 32); line(x - .8f, 31, x + l - .8f, 32 - h * .75f, 1, 0xffe6fbff); } break;
            case "bl_copper": metal(0xffd07a45); break;
            case "bl_iron": metal(0xffd3d8dc); break;
            case "bl_gold": metal(0xfff0c030); break;
            case "bl_turq": metal(0xff2cb8b0); break;
            case "cobble": stones(13, 0xff4c4b4e, 0xff74757a, 0xffb1b0ae); break;
            case "mossy": paintInto("cobble"); for (int y = 0; y < S; y++) for (int x = 0; x < S; x++) if (fbm(x, y, 4, 2) > .54f) p[y * S + x] = mix(p[y * S + x], mix(0xff3c5a26, 0xff7d9a42, r.nextFloat()), .75f); break;
            case "mudbrick": bricks(16, 8, 0xff8b6a49, 0xffb48a5e, 0xffd9b083); break;
            case "stonebrick": bricks(16, 16, 0xff55565b, 0xff82848a, 0xffaeadac); break;
            case "redbrick": bricks(8, 8, 0xffc5b8a5, 0xff8d3a29, 0xffbf6045); break;
            case "smooth": ground(0xffd3cdbd, 0xffe6e1d3, 3, .04f); for (int k = 0; k < S; k++) { set(k, 0, 0xffa59f90); set(0, k, 0xffa59f90); set(k, 31, 0xffb9b3a4); set(31, k, 0xffb9b3a4); set(k, 1, 0xfff3efe4); set(1, k, 0xfff3efe4); } break;
            case "glass": clear(0); for (int k = 0; k < S; k++) { set(k, 0, 0xffb7d8dc); set(0, k, 0xffb7d8dc); set(k, 31, 0xff84adb5); set(31, k, 0xff84adb5); } for (int k = 0; k < 8; k++) { set(5 + k, 13 - k, 0xffffffff); set(6 + k, 13 - k, 0xffe5f7fa); set(18 + k, 27 - k, 0xffffffff); } break;
            case "plaster": ground(0xffc9bca3, 0xffe3d9c4, 3, .1f); break;
            case "tile": for (int y = 0; y < S; y++) for (int x = 0; x < S; x++) { int lx = x % 16, ly = y % 16; float dx = lx - 7.5f, dy = ly - 7.5f, d = (float) Math.sqrt(dx * dx + dy * dy), a = (float) Math.atan2(dy, dx); float star = 4.2f + 1.7f * (float) Math.cos(a * 8); int c = lx == 0 || ly == 0 ? 0xffd9d6c4 : d < 1.8f ? 0xfff0b83a : d < star ? 0xfff1efe2 : Math.abs(dx) + Math.abs(dy) > 11.5f ? 0xff30b3b5 : 0xff1f4f9c; set(x, y, mul(c, .95f + noise(x, y, 8, 1) * .1f)); } break;
            case "hay": for (int y = 0; y < S; y++) for (int x = 0; x < S; x++) set(x, y, mix(0xffa37a22, 0xfff0ce5a, noise(x, y / 8f, 32, 1) * .8f + r.nextFloat() * .2f)); rect(0, 7, 32, 2, 0xff8d3a29); rect(0, 23, 32, 2, 0xff8d3a29); break;
            case "hay_top": for (int y = 0; y < S; y++) for (int x = 0; x < S; x++) set(x, y, mix(0xffa37a22, 0xfff0ce5a, r.nextFloat() * .6f + noise(x, y, 16, 1) * .4f)); break;
            case "kilim": kilim(); break;
            case "bench_top": planks(0xffc79a63); for (int k = 0; k < S; k++) { set(k, 0, 0xff5e3f22); set(k, 31, 0xff5e3f22); set(0, k, 0xff5e3f22); set(31, k, 0xff5e3f22); } line(7, 22, 20, 9, 2.4f, 0xff7a5532); poly(0xffbfc5ca, 17, 5, 22, 5, 26, 10, 22, 13, 18, 10); line(18, 25, 27, 21, 1.6f, 0xffd9814a); break;
            case "bench_side": planks(0xffb98d59); rect(0, 0, 32, 4, 0xff6d4a2a); rect(3, 4, 4, 28, 0xff8a6238); rect(25, 4, 4, 28, 0xff8a6238); rect(11, 10, 10, 8, 0xff7a5532); rect(12, 11, 8, 6, 0xffa87c4a); rect(15, 13, 2, 2, 0xff3a2a1a); break;
            case "oven_side": bricks(16, 8, 0xff7d5a40, 0xffa06b45, 0xffc58d62); break;
            case "oven_top": paintInto("oven_side"); disc(16, 16, 11, 11, 0xff6b4630); disc(16, 16, 8, 8, 0xff1e1512); break;
            case "oven_front": case "oven_front_on": paintInto("oven_side"); poly(0xff5d3f2b, 5, 31, 5, 16, 10, 9, 22, 9, 27, 16, 27, 31); poly(0xff1a1310, 8, 29, 8, 17, 12, 12, 20, 12, 24, 17, 24, 29);
                if (n.endsWith("on")) { for (int i = 0; i < 6; i++) { float x = 9.5f + i * 2.6f, h = 6 + r.nextInt(8); poly(0xfff07a18, x - 2, 29, x, 29 - h, x + 2, 29); poly(0xffffd65a, x - 1, 29, x, 29 - h * .55f, x + 1, 29); } } break;
            case "chest_top": planks(0xff9a5a30); for (int k = 0; k < S; k++) { set(k, 1, 0xffd9a441); set(k, 30, 0xffd9a441); set(1, k, 0xffd9a441); set(30, k, 0xffd9a441); } break;
            case "chest_side": case "chest_front": planks(0xff9a5a30); rect(0, 10, 32, 2, 0xff4a2a16); for (int k = 0; k < 4; k++) { rect(k * 10, 4, 2, 28, 0xffd9a441); } rect(0, 4, 32, 1, 0xffd9a441); rect(0, 30, 32, 2, 0xff5c3419); if (n.endsWith("front")) { disc(16, 13, 4.5f, 5, 0xfff0c040); rect(15, 12, 2, 4, 0xff3a2414); } break;
            case "torch": for (int y = 0; y < S; y++) for (int x = 0; x < S; x++) { int d = Math.abs(x * 2 - 31); set(x, y, y < 14 ? mix(0xfffff2a8, 0xfff58a1f, y / 14f) : mul(0xff8a6238, 1.2f - d * .01f)); } break;
            case "lantern": clear(0xffffd98a); for (int y = 0; y < S; y++) for (int x = 0; x < S; x++) { float d = (float) Math.hypot(x - 15.5, y - 20); set(x, y, mix(0xfffff6cf, 0xfff0a23c, d / 13)); } for (int k = 0; k < 4; k++) { rect(k * 8 + 7, 0, 2, 32, 0xff3d3a42); } rect(0, 11, 32, 3, 0xff3d3a42); rect(0, 28, 32, 4, 0xff3d3a42); rect(0, 0, 32, 3, 0xff56525c); break;
            case "bed_top": wool(0xffa3262a); rect(0, 0, 32, 9, 0xfff2ede0); for (int x = 0; x < S; x++) { set(x, 9, 0xffcfc7b5); if ((x / 2 & 1) == 0) { rect(x, 12, 1, 2, 0xffe9b52f); rect(x, 28, 1, 2, 0xffe9b52f); } } for (int k = 0; k < 6; k++) for (int j = -k; j <= k; j++) { set(16 + j, 15 + k, k == 5 || Math.abs(j) == k ? 0xffeadfc3 : 0xff2f6b4f); set(16 + j, 26 - k, Math.abs(j) == k ? 0xffeadfc3 : 0xff2f6b4f); } break;
            case "bed_side": wool(0xffa3262a); rect(0, 24, 32, 8, 0xff7a5532); rect(0, 16, 32, 2, 0xffe9b52f); break;
            case "door": planks(0xff9b6a3c); rect(0, 0, 32, 2, 0xff5b3b1f); rect(0, 30, 32, 2, 0xff5b3b1f); rect(0, 0, 3, 32, 0xff6d4a2a); rect(29, 0, 3, 32, 0xff6d4a2a); rect(3, 6, 26, 2, 0xff45484f); rect(3, 24, 26, 2, 0xff45484f); for (int k = 0; k < 4; k++) { set(6 + k * 6, 6, 0xffc9ced4); set(6 + k * 6, 24, 0xffc9ced4); } disc(25, 16, 2, 2, 0xffd9a441); break;
            case "irondoor": metal(0xffb9c1c8); rect(6, 14, 20, 3, 0xff7d868e); disc(25, 20, 2, 2, 0xffd9a441); break;
            case "ladder": clear(0); rect(4, 0, 4, 32, 0xff8a6238); rect(24, 0, 4, 32, 0xff8a6238); for (int k = 0; k < 4; k++) { rect(2, 3 + k * 8, 28, 3, 0xffb98d59); rect(2, 6 + k * 8, 28, 1, 0xff5e3f22); } break;
            case "keg": planks(0xff8c4a2c); for (int x = 0; x < S; x++) for (int y = 0; y < S; y++) p[y * S + x] = mul(p[y * S + x], 1.15f - Math.abs(x - 15.5f) * .025f); rect(0, 5, 32, 3, 0xff4b4d55); rect(0, 24, 32, 3, 0xff4b4d55); poly(0xfff0c030, 16, 10, 22, 20, 10, 20); rect(15, 13, 2, 4, 0xff30201a); set(15, 18, 0xff30201a); break;
            case "keg_top": planks(0xff8c4a2c); disc(16, 16, 4, 4, 0xff2a2320); line(16, 16, 23, 8, 1.6f, 0xffe5dcc5); break;
            case "wire": clear(0); line(16, 0, 16, 32, 4, 0xffd9814a); line(0, 16, 32, 16, 4, 0xffd9814a); disc(16, 16, 4, 4, 0xffe79a63); break;
            case "lever": for (int y = 0; y < S; y++) for (int x = 0; x < S; x++) set(x, y, mul(0xff9c7a55, .85f + r.nextFloat() * .25f)); break;
            case "lamp": case "lamp_on": { boolean on = n.endsWith("on"); for (int y = 0; y < S; y++) for (int x = 0; x < S; x++) { float d = (float) Math.hypot(x - 15.5, y - 15.5); set(x, y, on ? mix(0xffffffe6, 0xffffc257, d / 20) : mix(0xffa08a66, 0xff5d4f3e, d / 20)); } for (int k = 0; k < S; k++) { rect(k, 0, 1, 2, 0xffb5683c); rect(k, 30, 1, 2, 0xffb5683c); rect(0, k, 2, 1, 0xffb5683c); rect(30, k, 2, 1, 0xffb5683c); set(k, 15, 0xffb5683c); set(15, k, 0xffb5683c); } break; }
            case "tallgrass": blades(24, 0xff8f8f8f, 0xffe5e5e5, 10, 28); break;
            case "nergiz": flower(0xfffbf7ea, 0xfff2b51f, 3, 2.6f); break;
            case "poppy": flower(0xffd3261f, 0xff231a1c, 2, 3.4f); break;
            case "bluebell": flower(0xff5a7de0, 0xfff5e08a, 3, 2.4f); break;
            case "sage": blades(16, 0xff6f8f6a, 0xffa3bf95, 9, 24); for (int i = 0; i < 14; i++) set(5 + r.nextInt(22), 5 + r.nextInt(14), 0xffb79ad9); break;
            case "thistle": blades(10, 0xff7d8f5c, 0xffb4c088, 8, 18); line(16, 31, 16, 12, 2, 0xff8c9b62); disc(16, 9, 5, 5, 0xff9a4fa8); for (int k = 0; k < 9; k++) line(16, 9, 16 + (k - 4) * 2f, 1 + Math.abs(k - 4) * .7f, 1, 0xffd187dd); break;
            case "mushroom": line(12, 31, 12, 20, 4, 0xffe9dfc9); disc(12, 19, 8, 5.5f, 0xffc07a48); line(23, 31, 23, 26, 3, 0xffe9dfc9); disc(23, 25, 5, 3.6f, 0xffd28f5a); set(10, 17, 0xfff4e6cf); set(14, 18, 0xfff4e6cf); set(8, 19, 0xfff4e6cf); break;
            case "deadbush": for (int i = 0; i < 8; i++) { float x = 4 + r.nextFloat() * 24, y = 5 + r.nextFloat() * 14; line(16, 31, x, y, 1.3f, 0xff8a6a44); line((16 + x) / 2, (31 + y) / 2, x + (r.nextFloat() - .5f) * 12, y + 4, 1, 0xffa5855a); } break;
            case "reed": for (int i = 0; i < 6; i++) { float x = 5 + i * 4.4f; line(x, 32, x + (r.nextFloat() - .5f) * 3, 2 + r.nextInt(9), 2, mix(0xff7a9a45, 0xffb5c56a, r.nextFloat())); if (i % 2 == 0) line(x, 9, x, 3, 3.2f, 0xff7b4c2a); } break;
            case "farmland": ground(0xff3f2c1e, 0xff6f5238, 5, .3f); for (int y = 0; y < S; y++) for (int x = 0; x < S; x++) p[y * S + x] = mul(p[y * S + x], (y % 8) < 3 ? .68f : 1.1f); break;
            case "wheat0": blades(12, 0xff5f9a35, 0xff86bd4c, 5, 9); break;
            case "wheat1": blades(16, 0xff6fa53a, 0xff9ac653, 10, 17); break;
            case "wheat2": blades(18, 0xff9aa83e, 0xffc9c456, 15, 24); break;
            case "wheat3": blades(20, 0xffc7962c, 0xffeec55a, 20, 29); for (int i = 0; i < 7; i++) { float x = 3 + i * 4.3f, y = 4 + r.nextInt(5); disc(x, y + 3, 1.7f, 4, 0xfff0cc62); } break;
            case "white": clear(0xffffffff); break;
            case "soft": for (int y = 0; y < S; y++) for (int x = 0; x < S; x++) { float d = (float) Math.hypot(x - 15.5, y - 15.5) / 15; set(x, y, (int) (255 * Math.max(0, 1 - d * d)) << 24 | 0xffffff); } break;
            case "crack0": case "crack1": case "crack2": case "crack3": case "crack4": {
                clear(0); r.setSeed(77); int k = n.charAt(5) - '0';
                for (int i = 0; i < 9; i++) { float x = 16, y = 16, a = i * .7f + r.nextFloat(); int len = 5 + k * 3; for (int j = 0; j < 16; j++) { float na = a + (r.nextFloat() - .5f) * 1.5f; float nx = x + (float) Math.cos(na) * 1.4f, ny = y + (float) Math.sin(na) * 1.4f; if (j < len && i < 4 + k * 2) { set((int) nx, (int) ny, 0xe0100c0a); set((int) nx + 1, (int) ny, 0x70100c0a); } x = nx; y = ny; } }
                break; }
            default: throw new IllegalStateException("no picture for " + n);
        }
    }

    private void haft(float x0, float y0, float x1, float y1) { line(x0, y0, x1, y1, 3.2f, 0xff8a5f36); }
    private void ingot(int c) { poly(mul(c, .75f), 3, 24, 8, 14, 28, 14, 29, 22, 25, 26, 5, 27); poly(mul(c, 1.12f), 8, 14, 12, 9, 26, 9, 28, 14); poly(c, 5, 26, 8, 15, 27, 15, 28, 22, 24, 25); line(11, 11, 24, 11, 1.2f, mul(c, 1.4f)); }
    private void lump(int c, int c2) { for (int i = 0; i < 9; i++) disc(9 + r.nextFloat() * 14, 10 + r.nextFloat() * 13, 5.4f, 4.8f, mix(c, c2, r.nextFloat())); }
    private void bucket(int fill) { poly(0xffa9b1b8, 6, 10, 26, 10, 23, 28, 9, 28); line(7, 10, 16, 3, 1.4f, 0xff7a828a); line(25, 10, 16, 3, 1.4f, 0xff7a828a); disc(16, 10.5f, 10, 3.2f, 0xffd5dbe0); disc(16, 11, 8, 2.3f, fill == 0 ? 0xff4b5157 : fill); }

    private void item(String n) {
        clear(0);
        int u = n.lastIndexOf('_');
        if (u > 0) for (int t = 0; t < 5; t++) if (TIERS[t].equals(n.substring(u + 1))) {
            int c = TIER_COL[t], hi = mul(c, 1.25f);
            switch (n.substring(0, u)) {
                case "pick": haft(6, 27, 23, 9); line(9, 6, 17, 6, 3.4f, c); line(17, 6, 25, 14, 4, hi); line(25, 14, 26, 23, 3.2f, c); return;
                case "axe": haft(7, 28, 22, 8); poly(c, 14, 6, 21, 2, 29, 9, 29, 17, 23, 18, 20, 12); line(23, 17, 29, 14, 1.6f, hi); return;
                case "shovel": haft(6, 27, 20, 12); poly(c, 18, 7, 25, 3, 29, 7, 26, 14, 21, 15, 17, 11); line(20, 9, 25, 5, 1.6f, hi); return;
                case "sword": line(11, 21, 26, 5, 5, c); line(12, 19, 27, 3, 1.6f, hi); line(7, 17, 15, 25, 3.2f, 0xffc8953a); line(5, 27, 10, 22, 3.4f, 0xff6d3b28); disc(5, 27, 2.4f, 2.4f, 0xffd9a441); return;
                case "hoe": haft(7, 28, 22, 8); poly(c, 11, 6, 25, 4, 26, 9, 21, 10, 13, 11); return;
                default:
            }
        }
        switch (n) {
            case "stick": line(8, 26, 24, 6, 3.2f, 0xff93683c); break;
            case "coal": lump(0xff1d1d22, 0xff45454f); break;
            case "raw_copper": lump(0xffb4562c, 0xff5cb592); break;
            case "raw_iron": lump(0xffa07358, 0xffe5c6a8); break;
            case "raw_silver": lump(0xff98a4b2, 0xfff0f6fc); break;
            case "raw_gold": lump(0xffc78612, 0xffffe066); break;
            case "turquoise": poly(0xff1fa9a4, 16, 3, 26, 11, 23, 24, 14, 29, 6, 20, 7, 9); poly(0xff63e4d8, 16, 3, 19, 12, 12, 16, 7, 9); poly(0xff148782, 23, 24, 14, 29, 12, 16, 19, 12); line(8, 18, 14, 20, 1, 0xff3a3a30); break;
            case "ingot_copper": ingot(0xffd9814a); break;
            case "ingot_iron": ingot(0xffd0d6dc); break;
            case "ingot_silver": ingot(0xffe4edf6); break;
            case "ingot_gold": ingot(0xfff2bf30); break;
            case "string": for (int i = 0; i < 26; i++) { double a = i * .5; line(16 + (float) Math.cos(a) * (4 + i * .3f), 16 + (float) Math.sin(a) * (4 + i * .3f), 16 + (float) Math.cos(a + .5) * (4.3f + i * .3f), 16 + (float) Math.sin(a + .5) * (4.3f + i * .3f), 1.5f, 0xfff0ece0); } break;
            case "leather": poly(0xffa5673a, 6, 6, 13, 9, 19, 8, 26, 5, 24, 14, 27, 25, 18, 24, 9, 27, 8, 16); break;
            case "feather": line(7, 28, 25, 5, 1.4f, 0xffcfc7b5); for (int i = 0; i < 14; i++) { float x = 11 + i, y = 23 - i * 1.28f; line(x, y, x - 4, y - 2, 1.4f, i % 5 < 2 ? 0xff7d6a58 : 0xffe9e2d4); line(x, y, x + 4, y + 1, 1.4f, i % 5 < 2 ? 0xff6d5b4b : 0xffd6cdbb); } break;
            case "powder": for (int i = 0; i < 90; i++) { float a = r.nextFloat(); int y = 26 - (int) (a * 14); int w = (int) ((26 - y) * -.75f + 11); set(16 + (int) ((r.nextFloat() - .5f) * 2 * w), y, mix(0xff2d2c30, 0xff77757c, r.nextFloat())); } disc(16, 24, 10, 4, 0xff48464d); break;
            case "coin": disc(16, 16, 11, 11, 0xffd99a1c); disc(16, 16, 8.6f, 8.6f, 0xfff7ca45); for (int k = 0; k < 8; k++) line(16, 16, 16 + (float) Math.cos(k * .785) * 6.5f, 16 + (float) Math.sin(k * .785) * 6.5f, 1.3f, 0xffb87a10); disc(16, 16, 3, 3, 0xffffe58a); break;
            case "flint": poly(0xff4a4a52, 8, 22, 12, 8, 21, 4, 26, 14, 20, 27); poly(0xff7d7d88, 12, 8, 21, 4, 17, 15); break;
            case "bone": line(9, 23, 23, 9, 3.6f, 0xffeee8d8); disc(7, 22, 3, 3, 0xfff6f1e3); disc(10, 25, 3, 3, 0xfff6f1e3); disc(22, 7, 3, 3, 0xfff6f1e3); disc(25, 10, 3, 3, 0xfff6f1e3); break;
            case "seeds": for (int i = 0; i < 13; i++) disc(7 + r.nextFloat() * 18, 9 + r.nextFloat() * 15, 1.6f, 2.5f, mix(0xffb98a35, 0xffecc873, r.nextFloat())); break;
            case "wheat": for (int i = -1; i < 2; i++) { line(16, 29, 16 + i * 7, 9, 1.4f, 0xffc79a35); for (int k = 0; k < 6; k++) { disc(16 + i * (4.4f + k * .7f) - 1.6f, 15 - k * 2, 1.5f, 2, 0xfff0cc62); disc(16 + i * (4.4f + k * .7f) + 1.6f, 15 - k * 2, 1.5f, 2, 0xffd9ab3c); } } break;
            case "bread": disc(16, 16, 13, 9.5f, 0xffd7a35c); for (int i = 0; i < 12; i++) disc(6 + r.nextFloat() * 20, 10 + r.nextFloat() * 12, 1.7f, 1.3f, 0xff9a602c); break;
            case "pomeg": disc(16, 18, 10.5f, 10.5f, 0xffc4283a); poly(0xffd9502f, 12, 9, 11, 2, 14, 5, 16, 2, 18, 5, 21, 2, 20, 9); disc(20, 20, 5, 5, 0xff7d1226); for (int i = 0; i < 7; i++) disc(18 + r.nextFloat() * 5, 18 + r.nextFloat() * 5, 1.2f, 1.2f, 0xffff6c7a); break;
            case "acorn": disc(16, 19, 6, 9, 0xffc08a45); disc(16, 11, 8, 5, 0xff7a5532); line(16, 8, 18, 3, 1.8f, 0xff5e3f22); break;
            case "meat": disc(15, 16, 11, 8.5f, 0xffc9484a); disc(13, 15, 6, 4, 0xffe28182); disc(20, 18, 3.4f, 3, 0xfff2e6d8); break;
            case "kebab": line(3, 29, 29, 3, 1.5f, 0xffb9c1c8); for (int i = 0; i < 4; i++) { disc(9 + i * 4.8f, 23 - i * 4.8f, 4, 4, i == 2 ? 0xffd5452f : 0xff8b4a26); } break;
            case "fish": case "fish_cooked": { int c = n.equals("fish") ? 0xff7fa3b5 : 0xffc07d3c; poly(mul(c, .85f), 22, 16, 30, 9, 30, 23); disc(13, 16, 11, 6.5f, c); disc(12, 18.5f, 8, 3, mul(c, 1.3f)); set(6, 14, 0xff101014); set(7, 14, 0xff101014); line(12, 11, 18, 7, 2, mul(c, .8f)); break; }
            case "yogurt": poly(0xff2f65a8, 4, 14, 28, 14, 23, 27, 9, 27); disc(16, 14, 12, 4, 0xfffdfbf4); rect(8, 20, 16, 1, 0xffe9e4d4); break;
            case "stew": poly(0xff9a5a30, 4, 14, 28, 14, 23, 27, 9, 27); disc(16, 14, 12, 4, 0xffc98d4a); disc(12, 14, 3, 1.6f, 0xffe9dfc9); disc(19, 13.5f, 3, 1.5f, 0xffb87a48); set(16, 15, 0xff4a8a45); set(22, 14, 0xff4a8a45); break;
            case "naan": disc(15, 18, 12, 9, 0xffd7a35c); disc(17, 14, 8, 4.6f, 0xfffdfbf4); set(15, 13, 0xff4a8a45); set(19, 14, 0xff4a8a45); set(17, 15, 0xff4a8a45); break;
            case "bucket": bucket(0); break;
            case "bucket_water": bucket(0xff3a96c4); break;
            case "bucket_lava": bucket(0xfff58a1f); break;
            case "bucket_milk": bucket(0xfffbf8f0); break;
            case "shears": line(6, 6, 20, 20, 3, 0xffd5dbe0); line(26, 6, 12, 20, 3, 0xffbac2c9); disc(10, 24, 4.5f, 4.5f, 0xffb5312f); disc(22, 24, 4.5f, 4.5f, 0xffb5312f); disc(10, 24, 2, 2, 0xff5a1512); disc(22, 24, 2, 2, 0xff5a1512); break;
            case "bow": for (int i = 0; i < 20; i++) { double a = -.6 + i * .148; line(10 + (float) Math.cos(a - .8) * 15, 21 + (float) Math.sin(a - .8) * 15, 10 + (float) Math.cos(a - .66) * 15, 21 + (float) Math.sin(a - .66) * 15, 3, i > 7 && i < 12 ? 0xffa3262a : 0xff93683c); } line(13, 6, 25, 22, 1, 0xfff0ece0); break;
            case "arrow": line(6, 26, 25, 7, 1.8f, 0xffb98d59); poly(0xffc9ced4, 29, 3, 27, 12, 20, 5); line(5, 22, 9, 24, 2, 0xffb5312f); line(8, 29, 9, 24, 2, 0xffb5312f); break;
            case "lighter": line(8, 8, 8, 22, 3.4f, 0xffaeb6bd); line(8, 8, 17, 8, 3, 0xffaeb6bd); line(8, 22, 17, 22, 3, 0xffaeb6bd); poly(0xff4a4a52, 18, 24, 21, 14, 28, 17, 26, 27); set(18, 10, 0xffffd65a); set(20, 7, 0xfff58a1f); set(21, 11, 0xffffd65a); break;
            case "rod": line(5, 28, 25, 4, 2, 0xff93683c); line(25, 4, 27, 20, 1, 0xfff0ece0); line(27, 20, 24, 24, 1.4f, 0xffc9ced4); break;
            case "saddle": poly(0xff8a4a26, 4, 12, 10, 8, 22, 8, 28, 12, 26, 20, 6, 20); poly(0xffa3262a, 7, 13, 25, 13, 24, 18, 8, 18); line(9, 20, 9, 28, 1.6f, 0xffb9c1c8); line(23, 20, 23, 28, 1.6f, 0xffb9c1c8); break;
            case "raft": for (int i = 0; i < 5; i++) line(4 + i * 3.4f, 24 - i * 3.6f, 14 + i * 3.4f, 29 - i * 3.6f, 3.6f, mix(0xff8a6238, 0xffb98d59, i / 5f)); line(9, 25, 22, 10, 1.4f, 0xffe5dcc5); break;
            case "div_heart": disc(11, 12, 7, 7, 0xff4a4e63); disc(21, 12, 7, 7, 0xff4a4e63); poly(0xff3d4054, 5, 15, 27, 15, 16, 29); line(16, 8, 12, 17, 1.8f, 0xffff7a2a); line(12, 17, 19, 21, 1.8f, 0xffffb14a); line(19, 13, 24, 11, 1.5f, 0xffff7a2a); break;
            case "armor_leather": armor(0xffa5673a); break;
            case "armor_copper": armor(0xffd9814a); break;
            case "armor_iron": armor(0xffc9d0d6); break;
            case "armor_turq": armor(0xff27b7b0); break;
            default: throw new IllegalStateException("no icon for " + n);
        }
    }
    private void armor(int c) { poly(c, 4, 7, 11, 4, 14, 8, 18, 8, 21, 4, 28, 7, 27, 15, 23, 15, 23, 28, 9, 28, 9, 15, 5, 15); line(16, 9, 16, 27, 1.2f, mul(c, .7f)); line(10, 19, 22, 19, 2, mul(c, .6f)); disc(16, 19, 2, 2, 0xffd9a441); }

    /** Skins of animals, people and monsters; "f_" means the face side. */
    private void skin(String n) {
        switch (n) {
            case "sheep": wool(0xffece6d8); for (int i = 0; i < 40; i++) { int x = r.nextInt(32), y = r.nextInt(32); wrap(x, y, 0xffcfc7b5); wrap(x + 1, y, 0xffcfc7b5); wrap(x, y + 1, 0xffffffff); } break;
            case "sheared": fur(0xffd9b8a0, .15f); break;
            case "sheepface": fur(0xff3d332d, .3f); eyes(5, 12, 0xfff0d9a0); rect(12, 24, 8, 4, 0xff251e1b); break;
            case "goat": fur(0xff5a4335, .5f); break;
            case "goatface": fur(0xff6f5543, .3f); rect(12, 0, 8, 32, 0xffd9ccb8); eyes(4, 11, 0xffe3b54a); rect(12, 25, 8, 4, 0xff3a2a22); break;
            case "horn": for (int y = 0; y < S; y++) for (int x = 0; x < S; x++) set(x, y, mul(0xffb7a589, y % 6 < 2 ? .7f : 1)); break;
            case "horse": fur(0xff8b5230, .25f); break;
            case "horseface": fur(0xff8b5230, .2f); rect(13, 0, 6, 22, 0xfff0e8da); eyes(3, 10, 0xff2a1a12); rect(0, 24, 32, 8, 0xff4a2c1c); rect(8, 26, 3, 3, 0xff1c100a); rect(21, 26, 3, 3, 0xff1c100a); break;
            case "mane": fur(0xff2c1d16, .4f); break;
            case "kew": for (int y = 0; y < S; y++) for (int x = 0; x < S; x++) set(x, y, mul(0xff9b9a9d, .85f + noise(x, y, 16, 1) * .3f)); for (int x = 0; x < S; x += 6) { rect(x, 14, 2, 18, 0xff3a2a26); rect(x + 2, 14, 2, 18, 0xffe9dcc7); } break;
            case "kewface": fur(0xfff0e6d5, .1f); rect(0, 0, 32, 8, 0xff9b9a9d); rect(0, 8, 32, 5, 0xff241c1c); eyes(5, 9, 0xffd3261f); rect(0, 28, 32, 4, 0xff241c1c); break;
            case "beak": fur(0xffd8362a, .15f); break;
            case "dog": fur(0xffd8b987, .3f); break;
            case "dogface": fur(0xffd8b987, .2f); rect(6, 14, 20, 18, 0xff2f2623); eyes(6, 9, 0xff3a2414); rect(12, 15, 8, 5, 0xff0f0b0b); break;
            case "wolf": fur(0xff6c6f78, .55f); break;
            case "wolfface": fur(0xff7c7f88, .4f); eyes(5, 10, 0xffffc23a); rect(12, 17, 8, 5, 0xff17161a); for (int k = 0; k < 5; k++) { rect(7 + k * 4, 26, 2, 4, 0xfff4efe2); } break;
            case "scorpion": fur(0xff7a4a22, .35f); for (int y = 0; y < S; y += 8) rect(0, y, 32, 1, 0xff3a200e); break;
            case "scorpionface": fur(0xff7a4a22, .3f); eyes(8, 8, 0xffffe06a); eyes(4, 14, 0xffffe06a); break;
            case "shade": for (int y = 0; y < S; y++) for (int x = 0; x < S; x++) { float v = fbm(x, y, 4, 1); set(x, y, mix(0xff120c24, 0xff46308a, v * v * 1.5f)); } break;
            case "shadeface": skin("shade"); for (int k = 0; k < 2; k++) { disc(9 + k * 14, 13, 4.5f, 3, 0xff8af5ff); disc(9 + k * 14, 13, 2, 2, 0xffffffff); } for (int k = 0; k < 9; k++) rect(8 + k * 2, 23 + (k & 1) * 2, 2, 2, 0xff8af5ff); break;
            case "div": stones(9, 0xff24252f, 0xff3f4356, 0xff6b7189); break;
            case "divlava": stones(9, 0xffff7a1c, 0xff33364a, 0xff555a70); break;
            case "divface": stones(20, 0xff2c2e3a, 0xff4a4e63, 0xff6f758e); rect(3, 8, 11, 3, 0xff20212a); rect(18, 8, 11, 3, 0xff20212a); disc(9, 14, 4, 3, 0xffffb02a); disc(23, 14, 4, 3, 0xffffb02a); rect(6, 22, 20, 6, 0xff1a0f0c); for (int k = 0; k < 5; k++) poly(0xfff2e6c9, 7 + k * 4, 22, 10 + k * 4, 22, 8.5f + k * 4, 26); break;
            case "skin": fur(0xffd9a47c, .06f); break;
            case "manface": fur(0xffd9a47c, .06f); rect(0, 0, 32, 3, 0xff2a1d16); eyes(6, 11, 0xff3a2414); rect(5, 8, 8, 2, 0xff2a1d16); rect(19, 8, 8, 2, 0xff2a1d16); rect(14, 13, 4, 6, 0xffc78f68); rect(8, 20, 16, 3, 0xff2a1d16); rect(11, 24, 10, 2, 0xffa8604a); break;
            case "womanface": fur(0xffe0ae88, .05f); rect(0, 0, 32, 5, 0xff3a2418); rect(0, 0, 4, 32, 0xff3a2418); rect(28, 0, 4, 32, 0xff3a2418); eyes(7, 12, 0xff2f5a3a); rect(6, 9, 7, 1, 0xff2a1d16); rect(19, 9, 7, 1, 0xff2a1d16); rect(12, 23, 8, 2, 0xffc0392b); break;
            // the jamana, the chequered Kurdish head cloth
            case "jamana": for (int y = 0; y < S; y++) for (int x = 0; x < S; x++) set(x, y, mul(((x / 2 + y / 2) & 1) == 0 ? 0xfff2eee4 : 0xff25222a, .92f + noise(x, y, 8, 1) * .12f)); break;
            case "sharwal": fur(0xff6b5a41, .16f); for (int x = 0; x < S; x += 8) for (int y = 0; y < S; y++) set(x, y, 0xff54462f); break;
            case "sash": kilim(); break;
            case "dress": for (int y = 0; y < S; y++) for (int x = 0; x < S; x++) { int c = mix(0xff1f7a5a, 0xff33a57c, noise(x, y / 4f, 16, 1)); if ((x * 7 + y * 13) % 23 == 0) c = 0xffffe58a; set(x, y, c); } rect(0, 28, 32, 2, 0xfff2bf30); break;
            case "vest": fur(0xff2b2f45, .15f); rect(14, 0, 4, 32, 0xffe9e2d4); rect(12, 0, 2, 32, 0xffd9a441); rect(18, 0, 2, 32, 0xffd9a441); break;
            case "shoe": fur(0xffe9e2d4, .1f); rect(0, 26, 32, 6, 0xff3a2a22); break;
            default: throw new IllegalStateException("no skin for " + n);
        }
    }
    private void eyes(int x, int y, int c) { for (int k = 0; k < 2; k++) { int ex = k == 0 ? x : 32 - x - 6; rect(ex, y, 6, 4, 0xfff4efe6); rect(ex + (k == 0 ? 3 : 0), y, 3, 4, c); set(ex + (k == 0 ? 4 : 1), y + 1, 0xff0a0808); } }

    private Tex() { seed = 0; r = null; }
}
