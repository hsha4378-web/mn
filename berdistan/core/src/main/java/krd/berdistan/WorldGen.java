package krd.berdistan;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;
import static krd.berdistan.Blocks.*;

/** Makes the land from the seed: mountains, gorges, caves, ores, trees, villages and castles. Safe to use from many threads. */
public final class WorldGen {
    public static final int SEA = 48, MEADOW = 0, OAKS = 1, PINES = 2, STEPPE = 3, DESERT = 4, PEAK = 5, ROCK = 6, SHORE = 7, ORCHARD = 8;
    public static final String[] BIOME_NAME = {"مێرگ", "دارستانی بەڕوو", "دارستانی کاژ", "دەشت", "گەرمیان", "لووتکەی بەفراوی", "شاخ", "کەناری ئاو", "باخی سپیندار"};
    static final int REGION = 160;
    public static final int VILLAGE = 1, CASTLE = 2, DUNGEON = 3;

    public static final class Site { public int type, x, y, z; public long seed; int[] houseY; }

    private final long seed;
    private final Noise n1, n2, n3, n4;
    private final ConcurrentHashMap<Long, Site> sites = new ConcurrentHashMap<>();

    public WorldGen(long seed) {
        this.seed = seed;
        n1 = new Noise(seed); n2 = new Noise(seed ^ 0x51ab3L); n3 = new Noise(seed * 31 + 7); n4 = new Noise(seed * 17 + 99);
    }
    private static double smooth(double a, double b, double v) { v = Math.max(0, Math.min(1, (v - a) / (b - a))); return v * v * (3 - 2 * v); }
    private Random rnd(int x, int z, int salt) { return new Random(seed ^ x * 341873128712L ^ z * 132897987541L ^ salt * 9176561L); }

    public int height(int x, int z) {
        double c = n1.fbm(x / 520.0, z / 520.0, 3), mm = smooth(.02, .5, n2.fbm(x / 640.0 + 100, z / 640.0, 2));
        double h = 55 + c * 11 + n3.fbm(x / 105.0, z / 105.0, 3) * (3.5 + mm * 7);
        if (mm > 0) h += mm * (n4.ridge(x / 250.0, z / 250.0, 4) * 62 + n2.get(x / 23.0, z / 23.0) * 5 * mm);
        double rv = Math.abs(n1.get(x / 400.0 + 50, z / 400.0 - 9) + n3.get(x / 70.0, z / 70.0) * .035);
        double k = smooth(.018, .1 + mm * .02, rv);
        h = 42 + (h - 42) * k;
        return (int) Math.max(8, Math.min(120, h));
    }
    private double temp(int x, int z, int h) { return n2.fbm(x / 800.0 + 300, z / 800.0 + 40, 2) * .55 + .52 - Math.max(0, h - 62) * .0085; }
    private double humid(int x, int z) { return n4.fbm(x / 620.0 - 70, z / 620.0 + 210, 2) * .6 + .5; }

    public int biome(int x, int z, int h) {
        double t = temp(x, z, h), w = humid(x, z);
        if (h <= SEA + 1) return SHORE;
        if (h > 96 || h > 82 && t < .3) return PEAK;
        if (h > 80) return ROCK;
        if (t < .3) return PINES;
        if (t > .66) return w < .55 ? DESERT : STEPPE;
        if (w > .62) return OAKS;
        if (w > .5) return ORCHARD;
        return w > .32 ? MEADOW : STEPPE;
    }

    private void column(Chunk c, int x, int z, int h, int bio, double t, double w) {
        c.biome[z << 4 | x] = (byte) bio;
        double tint = t < .36 ? 165 + (.36 - t) * 500 : 150 * smooth(.12, .7, w - Math.max(0, t - .55) * .9);
        c.tint[z << 4 | x] = (byte) (int) Math.max(0, Math.min(255, tint));
    }
    /** Biome and grass colour only, for chunks that come from disk. */
    void column(Chunk c, int x, int z) { int wx = c.cx * 16 + x, wz = c.cz * 16 + z, h = height(wx, wz); column(c, x, z, h, biome(wx, wz, h), temp(wx, wz, h), humid(wx, wz)); }

    public void generate(Chunk c) {
        int bx = c.cx * 16, bz = c.cz * 16;
        int[] hs = new int[18 * 18];
        for (int z = 0; z < 18; z++) for (int x = 0; x < 18; x++) hs[z * 18 + x] = height(bx + x - 1, bz + z - 1);
        double[][] cave = lattice(bx, bz);
        byte[] b = c.blocks;
        for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
            int wx = bx + x, wz = bz + z, hi = (z + 1) * 18 + x + 1, h = hs[hi], bio = biome(wx, wz, h);
            double t = temp(wx, wz, h), w = humid(wx, wz);
            column(c, x, z, h, bio, t, w);
            int slope = Math.max(Math.abs(hs[hi - 1] - hs[hi + 1]), Math.abs(hs[hi - 18] - hs[hi + 18]));
            boolean cliff = slope >= (bio == PEAK ? 3 + (n3.get(wx / 9.0, wz / 9.0) > .1 ? 1 : 0) : 5) && h > SEA + 1;
            double band = n3.get(wx / 40.0, wz / 40.0) * 7;
            for (int y = 0; y <= Math.max(h, SEA); y++) {
                int id;
                if (y == 0) id = BEDROCK;
                else if (y > h) id = y == SEA && t < .24 ? ICE : WATER;
                else {
                    int depth = h - y;
                    double v = y + band;
                    int rock = v < 24 ? SLATE : v > 68 && Math.floorMod((int) v, 23) > 5 ? LIMESTONE : STONE;
                    if (cliff || depth > 3 + (wx * 7 + wz * 13 & 1)) id = bio == DESERT && depth < 9 && !cliff ? REDEARTH : cliff && bio == DESERT ? REDEARTH : rock;
                    else if (bio == DESERT) id = n4.get(wx / 60.0, wz / 60.0) > .12 ? REDEARTH : SAND;
                    else if (bio == SHORE) id = h < SEA - 4 ? (n3.get(wx / 20.0, wz / 20.0) > .1 ? CLAY : GRAVEL) : n3.get(wx / 34.0, wz / 34.0) > .2 ? GRAVEL : SAND;
                    else if (bio == PEAK) id = depth < 2 ? SNOW : rock;
                    else if (bio == ROCK) id = depth == 0 && n3.get(wx / 14.0, wz / 14.0) > -.1 ? GRASS : depth < 2 ? DIRT : rock;
                    else if (depth == 0) id = bio == PINES && t < .24 ? SNOWGRASS : GRASS;
                    else id = DIRT;
                    if (y > 1 && !(h <= SEA + 1 && depth < 7) && carved(cave, x, y, z)) id = y <= 9 ? LAVA : AIR;
                }
                b[Chunk.idx(x, y, z)] = (byte) id;
            }
        }
        ores(c);
        Setter s = new Setter(c);
        List<Site> near = new ArrayList<>();
        int rx = Math.floorDiv(bx, REGION), rz = Math.floorDiv(bz, REGION);
        for (int i = -1; i <= 1; i++) for (int j = -1; j <= 1; j++) {
            Site st = site(rx + i, rz + j);
            if (st.type != 0 && st.x > bx - 60 && st.x < bx + 76 && st.z > bz - 60 && st.z < bz + 76) near.add(st);
        }
        for (int i = -1; i <= 1; i++) for (int j = -1; j <= 1; j++) trees(s, c.cx + i, c.cz + j, near);
        plants(c, near);
        for (Site st : near) build(s, st);
        // plants must not float where a structure or cave took the ground
        for (int y = 2; y < Chunk.H; y++) for (int i = 0; i < 256; i++) {
            int id = b[y << 8 | i] & 255;
            if (id >= 100 && id != FARMLAND || id == SAP_OAK || id == POMEGRANATE) { int under = b[y - 1 << 8 | i] & 255; if (!solid(under) || isLeaf(under)) b[y << 8 | i] = 0; }
        }
    }

    // ---------- caves ----------
    private double[][] lattice(int bx, int bz) {
        double[][] r = new double[3][5 * 5 * 33];
        for (int y = 0; y < 33; y++) for (int z = 0; z < 5; z++) for (int x = 0; x < 5; x++) {
            int i = (y * 5 + z) * 5 + x;
            double wx = bx + x * 4, wy = y * 4, wz = bz + z * 4;
            r[0][i] = n1.get(wx / 44, wy / 30, wz / 44);
            r[1][i] = n2.get(wx / 44 + 31, wy / 30, wz / 44);
            r[2][i] = wy < 52 ? n3.get(wx / 52, wy / 26, wz / 52) : 0;
        }
        return r;
    }
    private static double sample(double[] a, int x, int y, int z) {
        int xi = x >> 2, yi = y >> 2, zi = z >> 2, i = (yi * 5 + zi) * 5 + xi;
        double fx = (x & 3) / 4.0, fy = (y & 3) / 4.0, fz = (z & 3) / 4.0;
        double p = a[i] + (a[i + 1] - a[i]) * fx, q = a[i + 5] + (a[i + 6] - a[i + 5]) * fx, r = a[i + 25] + (a[i + 26] - a[i + 25]) * fx, s = a[i + 30] + (a[i + 31] - a[i + 30]) * fx;
        p += (q - p) * fz; r += (s - r) * fz;
        return p + (r - p) * fy;
    }
    private static boolean carved(double[][] l, int x, int y, int z) {
        double a = sample(l[0], x, y, z), b = sample(l[1], x, y, z);
        if (a * a + b * b < .0085 + Math.max(0, 40 - y) * .00012) return true;
        return y < 44 && sample(l[2], x, y, z) > .42 + Math.max(0, y - 30) * .012;
    }

    private void ores(Chunk c) {
        Random r = rnd(c.cx, c.cz, 1);
        vein(c, r, DIRT, 5, 30, 90, 26); vein(c, r, GRAVEL, 4, 6, 80, 24);
        vein(c, r, ORE_COAL, 13, 8, 112, 11); vein(c, r, ORE_COPPER, 9, 10, 88, 8); vein(c, r, ORE_IRON, 9, 5, 62, 7);
        vein(c, r, ORE_SILVER, 4, 5, 38, 6); vein(c, r, ORE_GOLD, 3, 4, 28, 6); vein(c, r, ORE_TURQ, 2, 3, 19, 4);
        for (int i = 0; i < 26; i++) { // glowing crystals on deep cave floors
            int x = r.nextInt(16), z = r.nextInt(16), y = 10 + r.nextInt(26), k = Chunk.idx(x, y, z);
            if (c.blocks[k] == 0 && rock(c.blocks[k - 256] & 255)) c.blocks[k] = (byte) CRYSTAL;
        }
    }
    private static boolean rock(int id) { return id == STONE || id == SLATE || id == LIMESTONE; }
    private static void vein(Chunk c, Random r, int id, int tries, int y0, int y1, int size) {
        for (int i = 0; i < tries; i++) {
            int x = r.nextInt(16), y = y0 + r.nextInt(y1 - y0), z = r.nextInt(16);
            for (int k = 0; k < size; k++) {
                if (x >= 0 && z >= 0 && x < 16 && z < 16 && y > 1 && y < Chunk.H) { int j = Chunk.idx(x, y, z); if (rock(c.blocks[j] & 255)) c.blocks[j] = (byte) id; }
                switch (r.nextInt(6)) { case 0: x++; break; case 1: x--; break; case 2: y++; break; case 3: y--; break; case 4: z++; break; default: z--; }
            }
        }
    }

    // ---------- plants ----------
    /** Writes into one chunk only, with world coordinates. */
    private static final class Setter {
        final Chunk c; final int bx, bz;
        Setter(Chunk c) { this.c = c; bx = c.cx * 16; bz = c.cz * 16; }
        void set(int x, int y, int z, int id) { set(x, y, z, id, 0); }
        void set(int x, int y, int z, int id, int meta) {
            x -= bx; z -= bz;
            if (x < 0 || z < 0 || x > 15 || z > 15 || y < 1 || y >= Chunk.H) return;
            int i = Chunk.idx(x, y, z);
            c.blocks[i] = (byte) id; c.meta[i] = (byte) meta;
        }
        int get(int x, int y, int z) {
            x -= bx; z -= bz;
            return x < 0 || z < 0 || x > 15 || z > 15 || y < 0 || y >= Chunk.H ? -1 : c.blocks[Chunk.idx(x, y, z)] & 255;
        }
        void leaf(int x, int y, int z, int id) { int g = get(x, y, z); if (g >= 0 && (g == 0 || g >= 100)) set(x, y, z, id); }
    }
    private static boolean blocked(List<Site> sites, int x, int z) {
        for (Site s : sites) { int r = s.type == VILLAGE ? 30 : s.type == CASTLE ? 19 : 0; if (Math.abs(x - s.x) <= r && Math.abs(z - s.z) <= r) return true; }
        return false;
    }
    private void trees(Setter s, int cx, int cz, List<Site> near) {
        Random r = rnd(cx, cz, 2);
        int mx = cx * 16 + 8, mz = cz * 16 + 8, bio = biome(mx, mz, height(mx, mz));
        int n = bio == OAKS ? 7 : bio == PINES ? 7 : bio == ORCHARD ? 4 : bio == ROCK ? 2 : r.nextInt(bio == MEADOW ? 3 : 8) == 0 ? 1 : 0;
        for (int i = 0; i < n; i++) {
            int x = cx * 16 + r.nextInt(16), z = cz * 16 + r.nextInt(16);
            long ts = r.nextLong();
            if (x < s.bx - 5 || z < s.bz - 5 || x > s.bx + 20 || z > s.bz + 20) continue;
            int h = height(x, z), b = biome(x, z, h);
            if (h <= SEA + 1 || b == DESERT || b == PEAK || b == SHORE || blocked(near, x, z)) continue;
            if (Math.abs(height(x + 1, z) - height(x - 1, z)) >= 4 || Math.abs(height(x, z + 1) - height(x, z - 1)) >= 4) continue;
            int kind = b == PINES || b == ROCK ? LOG_PINE : b == ORCHARD ? (ts & 3) == 0 ? LOG_OAK : LOG_POP : (ts & 15) == 0 ? LOG_POP : LOG_OAK;
            tree(s, x, h + 1, z, kind, new Random(ts));
        }
    }
    private static void tree(Setter s, int x, int y, int z, int kind, Random r) {
        List<int[]> cells = treeCells(kind, r);
        int g = s.get(x, y - 1, z);
        if (g == AIR || g == WATER) return;
        for (int[] c : cells) if (c[3] == kind) s.set(x + c[0], y + c[1], z + c[2], kind); else s.leaf(x + c[0], y + c[1], z + c[2], c[3]);
        if (g == GRASS || g == SNOWGRASS) s.set(x, y - 1, z, DIRT);
    }
    /** Shape of a tree as {dx, dy, dz, block}; trunk first. Also used when a sapling grows. */
    public static List<int[]> treeCells(int kind, Random r) {
        List<int[]> o = new ArrayList<>();
        int leaf = kind + 1;
        if (kind == LOG_POP) {
            int h = 9 + r.nextInt(5);
            for (int i = 0; i < h; i++) o.add(new int[]{0, i, 0, kind});
            for (int i = 2; i <= h + 2; i++) { int w = i > h || i == 2 ? 0 : 1; for (int a = -w; a <= w; a++) for (int b = -w; b <= w; b++) if ((a != 0 || b != 0 || i >= h) && (Math.abs(a) + Math.abs(b) < 2 || r.nextInt(3) > 0 && i < h - 1)) o.add(new int[]{a, i, b, leaf}); }
        } else if (kind == LOG_PINE) {
            int h = 7 + r.nextInt(5);
            for (int i = 0; i < h; i++) o.add(new int[]{0, i, 0, kind});
            int w = 0;
            for (int i = h + 1; i >= 2; i--) {
                int k = i > h - 1 ? 0 : (h - i) % 2 == 0 ? Math.min(3, 1 + (h - i) / 3) : Math.max(1, Math.min(3, (h - i) / 3));
                for (int a = -k; a <= k; a++) for (int b = -k; b <= k; b++) if (a * a + b * b <= k * k + (k > 1 ? 0 : 0) + .5 && (a != 0 || b != 0 || i >= h)) o.add(new int[]{a, i, b, leaf});
            }
        } else {
            int h = 4 + r.nextInt(3);
            for (int i = 0; i < h; i++) o.add(new int[]{0, i, 0, kind});
            int bx = r.nextInt(3) - 1, bz = r.nextInt(3) - 1;
            double rx = 2.6 + r.nextDouble() * .9;
            if (bx != 0 || bz != 0) o.add(new int[]{bx, h - 1, bz, kind});
            for (int a = -4; a <= 4; a++) for (int b = -4; b <= 4; b++) for (int i = -2; i <= 3; i++) {
                double d = (a - bx * .4) * (a - bx * .4) + (b - bz * .4) * (b - bz * .4) + i * i * 1.7;
                if (d < rx * rx - r.nextDouble() * 1.8 && !(a == 0 && b == 0 && i < 0)) o.add(new int[]{a, h + i, b, leaf});
            }
        }
        return o;
    }
    private void plants(Chunk c, List<Site> near) {
        Random r = rnd(c.cx, c.cz, 3);
        int bx = c.cx * 16, bz = c.cz * 16;
        for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
            int bio = c.biome[z << 4 | x], y = Chunk.H - 2;
            while (y > 1 && c.blocks[Chunk.idx(x, y, z)] == 0) y--;
            int g = c.blocks[Chunk.idx(x, y, z)] & 255, q = r.nextInt(1000), id = 0;
            boolean patch = n3.get((bx + x) / 13.0 + 7, (bz + z) / 13.0) > .28;
            if (g == GRASS) {
                switch (bio) {
                    case MEADOW: id = q < 300 ? TALLGRASS : patch && q < 480 ? ((bx + x) / 24 + (bz + z) / 24 & 1) == 0 ? NERGIZ : POPPY : q > 988 ? BLUEBELL : q > 980 ? SAGE : 0; break;
                    case OAKS: id = q < 180 ? TALLGRASS : q > 990 ? MUSHROOM : q > 984 ? BLUEBELL : 0; break;
                    case ORCHARD: id = q < 220 ? TALLGRASS : q > 975 ? POMEGRANATE : patch && q > 900 ? NERGIZ : 0; break;
                    case STEPPE: id = q < 140 ? TALLGRASS : q > 988 ? THISTLE : q > 976 ? SAGE : 0; break;
                    case PINES: id = q < 60 ? TALLGRASS : q > 992 ? MUSHROOM : 0; break;
                    default: id = q < 70 ? TALLGRASS : q > 992 ? THISTLE : 0;
                }
            } else if (bio == DESERT && (g == SAND || g == REDEARTH)) id = q < 12 ? DEADBUSH : q > 994 ? THISTLE : 0;
            else if (bio == SHORE && y == SEA && (g == SAND || g == GRAVEL)) id = patch && q < 500 ? REED : 0;
            if (id != 0 && y + 1 < Chunk.H) c.blocks[Chunk.idx(x, y + 1, z)] = (byte) id;
        }
    }

    // ---------- villages, castles, hidden rooms ----------
    public Site site(int rx, int rz) {
        long k = Chunk.key(rx, rz);
        Site s = sites.get(k);
        if (s != null) return s;
        s = new Site();
        Random r = rnd(rx, rz, 4);
        s.x = rx * REGION + 40 + r.nextInt(REGION - 80); s.z = rz * REGION + 40 + r.nextInt(REGION - 80);
        s.y = height(s.x, s.z); s.seed = r.nextLong();
        int lo = s.y, hi = s.y;
        for (int i = 0; i < 8; i++) { int h = height(s.x + (int) (Math.cos(i * .785) * 18), s.z + (int) (Math.sin(i * .785) * 18)); lo = Math.min(lo, h); hi = Math.max(hi, h); }
        int q = r.nextInt(100);
        if (lo > SEA + 1 && hi - lo <= 7 && s.y < 84 && q < 72) s.type = VILLAGE;
        else if (lo > SEA && hi - lo <= 22 && q < 62) { s.type = CASTLE; s.y = Math.min(108, (lo + hi) / 2 + 1); }
        else { s.type = DUNGEON; s.y = 14 + r.nextInt(16); }
        if (s.type == VILLAGE) { s.houseY = new int[8]; for (int i = 0; i < 8; i++) { int[] p = housePos(s, i); s.houseY[i] = height(p[0], p[1]); } }
        sites.put(k, s);
        return s;
    }
    /** Centre of house i and the direction its door faces. */
    private static int[] housePos(Site s, int i) {
        int[][] at = {{-9, -18, 2}, {5, -20, 2}, {18, -9, 3}, {20, 6, 3}, {9, 18, 0}, {-6, 20, 0}, {-19, 8, 1}, {-20, -7, 1}};
        return new int[]{s.x + at[i][0], s.z + at[i][1], at[i][2]};
    }
    /** Places where villagers live, as {x, y, z}. */
    public static int[][] homes(Site s) {
        int[][] o = new int[8][];
        for (int i = 0; i < 8; i++) { int[] p = housePos(s, i); o[i] = new int[]{p[0], s.houseY[i] + 1, p[1]}; }
        return o;
    }
    private void build(Setter s, Site st) {
        Random r = new Random(st.seed);
        if (st.type == VILLAGE) {
            for (int i = 0; i < 8; i++) { int[] p = housePos(st, i); long hs = r.nextLong(); if (i == 3) field(s, p[0], p[1]); else house(s, p[0], st.houseY[i], p[1], p[2], new Random(hs), i); }
            for (int a = -3; a <= 3; a++) for (int b = -3; b <= 3; b++) { // the square with its spring
                int d = Math.max(Math.abs(a), Math.abs(b)), y = st.y;
                for (int k = 1; k < 7; k++) s.set(st.x + a, y + k, st.z + b, AIR);
                for (int k = 0; k < 5; k++) s.set(st.x + a, y - k, st.z + b, COBBLE);
                if (d == 1 && (a | b) != 0) s.set(st.x + a, y + 1, st.z + b, a == 0 || b == 0 ? SLAB_STONE : TILE);
                if (d == 0) s.set(st.x, y, st.z, WATER);
                if (d == 3 && Math.abs(a) == 3 && Math.abs(b) == 3) { s.set(st.x + a, y + 1, st.z + b, FENCEB); s.set(st.x + a, y + 2, st.z + b, FENCEB); s.set(st.x + a, y + 3, st.z + b, LANTERNB); }
            }
            for (int i = 0; i < 8; i++) { // gravel paths from the square to each house
                int[] p = housePos(st, i);
                for (int k = 4; k < 22; k++) for (int w = 0; w < 2; w++) {
                    int x = st.x + (p[0] - st.x) * k / 24 + (Math.abs(p[0] - st.x) < Math.abs(p[1] - st.z) ? w : 0), z = st.z + (p[1] - st.z) * k / 24 + (Math.abs(p[0] - st.x) < Math.abs(p[1] - st.z) ? 0 : w);
                    int h = height(x, z);
                    if (s.get(x, h, z) == GRASS || s.get(x, h, z) == SNOWGRASS) { s.set(x, h, z, GRAVEL); int up = s.get(x, h + 1, z); if (up >= 100) s.set(x, h + 1, z, AIR); }
                }
            }
        } else if (st.type == CASTLE) castle(s, st, r);
        else room(s, st, r);
    }
    /** A stone and mud-brick mountain house with a flat beamed roof. */
    private static void house(Setter s, int cx, int y, int cz, int dir, Random r, int idx) {
        int w = 3 + r.nextInt(2), d = 3, wall = r.nextInt(3) == 0 ? PLASTER : r.nextBoolean() ? MUDBRICK : COBBLE, h = 4, beam = r.nextBoolean() ? LOG_OAK : LOG_POP;
        int plank = beam + 2;
        for (int a = -w - 1; a <= w + 1; a++) for (int b = -d - 1; b <= d + 1; b++) {
            boolean in = Math.abs(a) <= w && Math.abs(b) <= d, edge = in && (Math.abs(a) == w || Math.abs(b) == d), corner = Math.abs(a) == w && Math.abs(b) == d;
            for (int k = 1; k <= h + 6; k++) put(s, cx, y + k, cz, a, b, dir, AIR, 0);
            if (in) for (int k = 0; k < 7; k++) put(s, cx, y - k, cz, a, b, dir, k == 0 && !edge ? plank : COBBLE, 0);
            if (edge) for (int k = 1; k <= h; k++) {
                int id = corner ? beam : k == 1 ? COBBLE : wall;
                if (k == 2 || k == 3) { if (Math.abs(b) == d && Math.abs(a) == 2 || Math.abs(a) == w && b == 0) id = GLASS; }
                put(s, cx, y + k, cz, a, b, dir, id, 0);
            }
            if (in) put(s, cx, y + h + 1, cz, a, b, dir, edge ? beam : plank, 0);
            if (in && !corner && edge) put(s, cx, y + h + 2, cz, a, b, dir, wall == PLASTER ? SLAB_STONE : SLAB_BRICK, 0);
        }
        // the door is on the local -b side
        put(s, cx, y + 1, cz, 0, -d, dir, DOORB, dir & 3); put(s, cx, y + 2, cz, 0, -d, dir, DOORB, dir & 3 | 8);
        put(s, cx, y, cz, 0, -d - 1, dir, COBBLE, 0);
        put(s, cx, y + 3, cz, 1, -d - 1, dir, LANTERNB, 0); put(s, cx, y + 2, cz, 1, -d - 1, dir, FENCEB, 0); put(s, cx, y + 1, cz, 1, -d - 1, dir, FENCEB, 0);
        put(s, cx, y + 1, cz, -w + 1, d - 1, dir, BEDB, dir); put(s, cx, y + 1, cz, w - 1, d - 1, dir, CHESTB, dir & 3 | 8);
        put(s, cx, y + 1, cz, w - 1, -d + 1, dir, idx % 2 == 0 ? OVEN : BENCH, dir & 3);
        for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) put(s, cx, y + 1, cz, a, b, dir, KILIM, 0);
        put(s, cx, y + 1, cz, 0, d - 1, dir, LANTERNB, 0);
        if (r.nextInt(3) == 0) { put(s, cx, y + h + 2, cz, 1, 1, dir, HAY, 0); put(s, cx, y + h + 2, cz, 2, 1, dir, HAY, 0); }
    }
    private static void put(Setter s, int cx, int y, int cz, int a, int b, int dir, int id, int meta) {
        int x, z; // rotates the house so that local -b points to dir (0=-z 1=+x 2=+z 3=-x)
        if (dir == 0) { x = a; z = b; } else if (dir == 1) { x = -b; z = a; } else if (dir == 2) { x = -a; z = -b; } else { x = b; z = -a; }
        s.set(cx + x, y, cz + z, id, meta);
    }
    private void field(Setter s, int cx, int cz) {
        for (int a = -5; a <= 5; a++) for (int b = -5; b <= 5; b++) {
            int x = cx + a, z = cz + b, h = height(x, z);
            boolean edge = Math.abs(a) == 5 || Math.abs(b) == 5;
            for (int k = 1; k < 4; k++) s.set(x, h + k, z, AIR);
            if (edge) { if (!(b == 0 && a == -5)) s.set(x, h + 1, z, FENCEB); }
            else if (a == 0) s.set(x, h, z, Math.abs(b) > 3 ? DIRT : b % 3 == 0 ? WATER : FARMLAND, 7);
            else { s.set(x, h, z, FARMLAND, 7); s.set(x, h + 1, z, WHEATB, 1 + (a * 7 + b * 3 & 3) % 3 + (a > 2 ? 0 : 0)); }
        }
    }
    private static void castle(Setter s, Site st, Random r) {
        int R = 14, y = st.y;
        for (int a = -R - 1; a <= R + 1; a++) for (int b = -R - 1; b <= R + 1; b++) {
            int m = Math.max(Math.abs(a), Math.abs(b)), n = Math.min(Math.abs(a), Math.abs(b));
            boolean tower = Math.abs(a) >= R - 3 && Math.abs(b) >= R - 3, keep = m <= 5;
            int hash = Math.floorMod(a * 7919 + b * 104729 + (int) st.seed, 100);
            if (m > R && !tower) continue;
            int x = st.x + a, z = st.z + b;
            for (int k = 1; k < 22; k++) s.set(x, y + k, z, AIR);
            for (int k = 0; k < 20 && y - k > 1; k++) { int g = s.get(x, y - k, z); if (k > 3 && g > 0 && Blocks.opaque(g)) break; s.set(x, y - k, z, k == 0 ? hash < 35 ? MOSSY : hash < 70 ? COBBLE : STONEBRICK : COBBLE); }
            int top = tower ? 13 : m == R ? 8 : 0;
            if (tower) { boolean shell = Math.abs(a) == R + 1 || Math.abs(b) == R + 1 || Math.abs(a) == R - 3 || Math.abs(b) == R - 3; if (!shell) { s.set(x, y + 9, z, PLANK_OAK); top = 0; } }
            if (top > 0) {
                if (hash < 12) top -= 1 + hash % 4; // broken places
                for (int k = 1; k <= top; k++) { boolean gate = !tower && b == -R && Math.abs(a) <= 2 && k < 6; boolean dr = tower && k < 3 && n == R - 3 && m == R - 1; if (!gate && !dr) s.set(x, y + k, z, Math.floorMod(hash * 31 + k * 17, 100) < 22 ? MOSSY : STONEBRICK); }
                if ((a + b & 1) == 0 && hash >= 12) s.set(x, y + top + 1, z, STONEBRICK);
            }
            if (keep) {
                boolean wall = m == 5, door = b == -5 && Math.abs(a) <= 1;
                for (int k = 1; k <= 7; k++) if (wall && !(door && k < 4)) s.set(x, y + k, z, k == 4 && a % 2 == 0 && !door ? TILE : LIMESTONE);
                s.set(x, y, z, m < 5 ? SMOOTH : STONEBRICK);
                if (hash > 14) s.set(x, y + 8, z, wall ? STONEBRICK : SMOOTH);
                if (m == 4 && n == 4) for (int k = 1; k < 8; k++) s.set(x, y + k, z, REDBRICK);
                if (m <= 3 && n <= 1 && b > -4 && Math.abs(a) <= 1) s.set(x, y + 1, z, KILIM);
            }
        }
        s.set(st.x, y + 1, st.z + 4, CHESTB, 8); s.set(st.x - 1, y + 1, st.z + 4, BL_GOLD); s.set(st.x + 1, y + 1, st.z + 4, BL_COPPER);
        s.set(st.x - 3, y + 1, st.z + 3, LANTERNB); s.set(st.x + 3, y + 1, st.z + 3, LANTERNB);
        s.set(st.x + 12, y + 1, st.z + 12, CHESTB, 8); s.set(st.x + 12, y + 10, st.z - 12, CHESTB, 8);
        for (int k = 1; k < 10; k++) s.set(st.x + 11 + 2, y + k, st.z - 12, LADDERB, 1);
    }
    private static void room(Setter s, Site st, Random r) {
        for (int a = -5; a <= 5; a++) for (int b = -5; b <= 5; b++) for (int k = 0; k <= 6; k++) {
            boolean wall = Math.abs(a) == 5 || Math.abs(b) == 5 || k == 0 || k == 6;
            s.set(st.x + a, st.y + k, st.z + b, wall ? (a * 5 + b * 3 + k * 7 & 3) == 0 ? MOSSY : COBBLE : Math.abs(a) == 3 && Math.abs(b) == 3 ? STONEBRICK : AIR);
        }
        s.set(st.x, st.y + 1, st.z, CHESTB, 8); s.set(st.x + 4, st.y + 1, st.z - 4, CHESTB, 8);
        for (int k = 1; k < 4; k++) s.set(st.x - 5, st.y + k, st.z, AIR);
    }

    /** Green land with mountains in sight makes the best beginning. */
    public static long goodSeed(Random r) {
        long best = r.nextLong(); int points = -1;
        for (int i = 0; i < 24 && points < 5; i++) {
            long s = i == 0 ? best : r.nextLong(); WorldGen g = new WorldGen(s); int[] p = g.spawn(); int h = g.height(p[0], p[2]), b = g.biome(p[0], p[2], h), top = 0; boolean water = false;
            for (int k = 0; k < 16; k++) for (int d = 40; d <= 120; d += 40) { int q = g.height(p[0] + (int) (Math.cos(k * .3927) * d), p[2] + (int) (Math.sin(k * .3927) * d)); top = Math.max(top, q); water |= q < SEA; }
            int v = (b == MEADOW || b == ORCHARD ? 3 : b == OAKS ? 2 : 0) + (top > 92 ? 1 : 0) + (water ? 1 : 0); if (v > points) { points = v; best = s; }
        }
        return best;
    }
    /** A dry place beside the village nearest to the middle of the world. */
    public int[] spawn() {
        Site best = null; double bd = 1e18;
        for (int i = -4; i <= 4; i++) for (int j = -4; j <= 4; j++) { Site s = site(i, j); double d = (double) s.x * s.x + (double) s.z * s.z; if (s.type == VILLAGE && d < bd) { bd = d; best = s; } }
        if (best != null) return new int[]{best.x + 5, best.y + 2, best.z + 5};
        for (int r = 0; r < 4000; r += 16) { int h = height(r, 0); if (h > SEA + 1 && h < 85) return new int[]{r, h + 2, 0}; }
        return new int[]{0, 100, 0};
    }
}
