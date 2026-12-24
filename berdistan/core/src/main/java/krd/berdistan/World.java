package krd.berdistan;

import java.util.*;
import java.util.concurrent.*;
import static krd.berdistan.Blocks.*;

/** The living world: chunks around the player, water, plants, copper circuits, weather and creatures. Main thread only, except the jobs it hands out. */
public final class World {
    public static final float DAY = 1200; // seconds
    public final Host host;
    public final WorldGen gen;
    public final long seed;
    public final Random rnd = new Random();
    public final HashMap<Long, Chunk> chunks = new HashMap<>();
    public final HashMap<Long, Tile> tiles = new HashMap<>();
    public final List<Mob> mobs = new ArrayList<>(), born = new ArrayList<>();
    public final List<Drop> drops = new ArrayList<>();
    public final List<Shot> shots = new ArrayList<>();
    public final Set<Long> beaten = new HashSet<>();
    public final Player player;
    public final Save save;
    public double time = DAY * .3; // 0 = midnight
    public float rain, rainGoal, weatherLeft = 420, flash;
    public int view = 8, difficulty = 1;
    public final ConcurrentLinkedQueue<Mesher.Out> meshed = new ConcurrentLinkedQueue<>();
    public final List<Chunk> removed = new ArrayList<>();

    private final ThreadPoolExecutor pool;
    private final ThreadLocal<Mesher> meshers = ThreadLocal.withInitial(Mesher::new);
    private final java.util.concurrent.atomic.AtomicInteger jobs = new java.util.concurrent.atomic.AtomicInteger();
    private final int threads;
    private final LinkedHashSet<Long> flow = new LinkedHashSet<>(), lavaFlow = new LinkedHashSet<>();
    private final Map<Long, Float> fuses = new HashMap<>();
    private int[] order = {}; private int orderView = -1;
    private float tickAcc, flowAcc, lavaAcc, spawnAcc;
    private Chunk last;
    public volatile Throwable failure;

    public World(Host host, Save save, long seed) {
        this.host = host; this.save = save; this.seed = seed;
        gen = new WorldGen(seed);
        threads = Math.max(1, Math.min(4, Runtime.getRuntime().availableProcessors() - 2));
        // urgent jobs (a block the player just changed) go first
        pool = new ThreadPoolExecutor(threads, threads, 1, TimeUnit.SECONDS, new PriorityBlockingQueue<>(), r -> { Thread t = new Thread(null, r, "chunks", 512 * 1024); t.setPriority(Thread.NORM_PRIORITY - 1); t.setDaemon(true); return t; });
        player = new Player(this);
    }
    private static final java.util.concurrent.atomic.AtomicLong SEQ = new java.util.concurrent.atomic.AtomicLong();
    private final class Job implements Runnable, Comparable<Job> {
        final Runnable r; final boolean urgent; final long n = SEQ.incrementAndGet();
        Job(Runnable r, boolean urgent) { this.r = r; this.urgent = urgent; }
        public void run() { try { r.run(); } catch (Throwable t) { failure = t; } finally { jobs.decrementAndGet(); } }
        public int compareTo(Job o) { return urgent != o.urgent ? urgent ? -1 : 1 : Long.compare(n, o.n); }
    }
    private void job(Runnable r, boolean urgent) { jobs.incrementAndGet(); pool.execute(new Job(r, urgent)); }
    public void close() { pool.shutdownNow(); try { pool.awaitTermination(2, TimeUnit.SECONDS); } catch (InterruptedException e) { Thread.currentThread().interrupt(); } }

    // ---------- blocks ----------
    public Chunk chunk(int cx, int cz) {
        Chunk l = last;
        if (l != null && l.cx == cx && l.cz == cz) return l;
        l = chunks.get(Chunk.key(cx, cz));
        if (l != null && l.ready) { last = l; return l; }
        return null;
    }
    public int get(int x, int y, int z) { if (y < 0 || y >= Chunk.H) return 0; Chunk c = chunk(x >> 4, z >> 4); return c == null ? 0 : c.blocks[Chunk.idx(x & 15, y, z & 15)] & 255; }
    /** Like get, but land that is not there yet counts as rock, so nobody falls through it. */
    public int getSolid(int x, int y, int z) { if (y < 0 || y >= Chunk.H) return 0; Chunk c = chunk(x >> 4, z >> 4); return c == null ? BEDROCK : c.blocks[Chunk.idx(x & 15, y, z & 15)] & 255; }
    public int get(double x, double y, double z) { return get(Entity.fl(x), Entity.fl(y), Entity.fl(z)); }
    public int meta(int x, int y, int z) { if (y < 0 || y >= Chunk.H) return 0; Chunk c = chunk(x >> 4, z >> 4); return c == null ? 0 : c.meta[Chunk.idx(x & 15, y, z & 15)] & 255; }
    public int boxes(int x, int y, int z, int id, float[] o) {
        int nb = 0;
        if (id == FENCEB) { if (Mesher.joins(get(x - 1, y, z))) nb |= 1; if (Mesher.joins(get(x + 1, y, z))) nb |= 2; if (Mesher.joins(get(x, y, z - 1))) nb |= 4; if (Mesher.joins(get(x, y, z + 1))) nb |= 8; }
        return Blocks.boxes(Blocks.get(id), meta(x, y, z), nb, o);
    }
    public static long key(int x, int y, int z) { return (long) (x & 0x3ffffff) << 34 | (long) (z & 0x3ffffff) << 8 | y; }
    public static int kx(long k) { return (int) (k >> 34 & 0x3ffffff) << 6 >> 6; }
    public static int kz(long k) { return (int) (k >> 8 & 0x3ffffff) << 6 >> 6; }
    public static int ky(long k) { return (int) (k & 255); }

    public void set(int x, int y, int z, int id) { set(x, y, z, id, 0); }
    public void set(int x, int y, int z, int id, int meta) {
        if (y < 0 || y >= Chunk.H) return;
        Chunk c = chunk(x >> 4, z >> 4);
        if (c == null) return;
        int i = Chunk.idx(x & 15, y, z & 15), old = c.blocks[i] & 255;
        if (old == id && (c.meta[i] & 255) == meta) return;
        c.blocks[i] = (byte) id; c.meta[i] = (byte) meta; c.modified = true;
        boolean lightChange = opaque(old) != opaque(id) || Blocks.get(old).light != Blocks.get(id).light || isLeaf(old) != isLeaf(id) || liquid(old) != liquid(id);
        int lx = x & 15, lz = z & 15;
        for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) {
            boolean edge = (a == 0 || a < 0 && lx == 0 || a > 0 && lx == 15) && (b == 0 || b < 0 && lz == 0 || b > 0 && lz == 15);
            if (!edge && !lightChange) continue;
            Chunk n = chunk(c.cx + a, c.cz + b);
            if (n != null) { n.dirty = true; if (edge) n.urgent = true; }
        }
        if (old != id) {
            boolean ovens = (old == OVEN || old == OVEN_ON) && (id == OVEN || id == OVEN_ON);
            if (!ovens) { Tile t = tiles.remove(key(x, y, z)); if (t != null) for (Stack s : t.slots) if (s != null) drop(x, y, z, s); }
        }
        touch(x, y, z); touch(x - 1, y, z); touch(x + 1, y, z); touch(x, y - 1, z); touch(x, y + 1, z); touch(x, y, z - 1); touch(x, y, z + 1);
        if (circuit(old) || circuit(id)) for (int[] o : AROUND) power(x + o[0], y + o[1], z + o[2]);
    }
    private static final int[][] AROUND = {{0, 0, 0}, {1, 0, 0}, {-1, 0, 0}, {0, 0, 1}, {0, 0, -1}, {0, 1, 0}, {0, -1, 0}};

    /** Something next to this block changed: water may flow, sand may fall, a flower may lose its ground. */
    private boolean still;
    /** A door is two blocks; neither may look for the other before both stand. */
    public void setDoor(int x, int y, int z, int id, int meta) { still = true; try { set(x, y, z, id, meta); set(x, y + 1, z, id, meta | 8); } finally { still = false; } power(x, y, z); }
    private void touch(int x, int y, int z) {
        if (still) return;
        int id = get(x, y, z);
        if (id == 0) return;
        if (id == WATER) flow.add(key(x, y, z)); else if (id == LAVA) lavaFlow.add(key(x, y, z));
        Block b = Blocks.get(id);
        int under = get(x, y - 1, z);
        if ((id == SAND || id == GRAVEL) && y > 0 && Blocks.get(under).replaceable) {
            int to = y - 1; while (to > 0 && Blocks.get(get(x, to - 1, z)).replaceable) to--;
            set(x, y, z, 0); set(x, to, z, id); host.sound("dig3", x, to, z, .5f, .8f);
        } else if ((b.shape == CROSS || b.shape == CROP || b.shape == FLAT || b.shape == TORCH || b.shape == LEVER) && !support(id, under)) breakBlock(x, y, z, true);
        else if (b.shape == DOOR) { boolean top = (meta(x, y, z) & 8) != 0; if (get(x, top ? y - 1 : y + 1, z) != id) { set(x, y, z, 0); } else if (!top && !solid(under)) breakBlock(x, y, z, true); }
        else if (id == FARMLAND && opaque(get(x, y + 1, z))) set(x, y, z, DIRT);
    }
    public boolean support(int id, int under) {
        if (id == WHEATB) return under == FARMLAND;
        if (id == CRYSTAL || id == MUSHROOM || Blocks.get(id).shape != CROSS) return solid(under) && !isLeaf(under);
        if (id == REED || id == DEADBUSH || id == THISTLE) return soil(under) || under == SAND || under == GRAVEL;
        return soil(under);
    }
    public void drop(double x, double y, double z, Stack s) { drops.add(new Drop(this, x + .5, y + .3, z + .5, s)); }

    /** Removes a block with its sound and crumbs; gives its item when asked. */
    public void breakBlock(int x, int y, int z, boolean item) {
        int id = get(x, y, z), m = meta(x, y, z);
        if (id == 0) return;
        Block b = Blocks.get(id);
        if (b.shape == DOOR && (m & 8) != 0) { y--; if (get(x, y, z) != id) return; }
        host.burst(x + .5, y + .5, z + .5, id, 22, 2.2f);
        host.sound("dig" + b.sound, x, y, z, .8f, .9f + rnd.nextFloat() * .2f);
        if (id == CHESTB && (m & 8) != 0) tile(x, y, z); // fill it first so that the treasure falls out
        set(x, y, z, 0);
        if (b.shape == DOOR && get(x, y + 1, z) == id) set(x, y + 1, z, 0);
        if (!item) return;
        if (isLeaf(id)) {
            if (rnd.nextInt(14) == 0) drop(x, y, z, new Stack(id + 2, 1));
            if (id == LEAF_OAK && rnd.nextInt(9) == 0) drop(x, y, z, new Stack(Items.ACORN, 1));
            if (rnd.nextInt(12) == 0) drop(x, y, z, new Stack(Items.STICK, 1));
        } else if (id == TALLGRASS) { if (rnd.nextInt(5) == 0) drop(x, y, z, new Stack(Items.SEEDS, 1)); }
        else if (id == WHEATB) { drop(x, y, z, new Stack(Items.SEEDS, m >= 3 ? 1 + rnd.nextInt(3) : 1)); if (m >= 3) drop(x, y, z, new Stack(Items.WHEAT, 1 + rnd.nextInt(2))); }
        else if (id == POMEGRANATE) { drop(x, y, z, new Stack(POMEGRANATE, 1)); drop(x, y, z, new Stack(Items.POMEG, 1 + rnd.nextInt(3))); }
        else if (id == GRAVEL && rnd.nextInt(6) == 0) drop(x, y, z, new Stack(Items.FLINT, 1));
        else if (b.drop != 0) drop(x, y, z, new Stack(b.drop, b.dropCount));
    }

    public Tile tile(int x, int y, int z) {
        int id = get(x, y, z); long k = key(x, y, z);
        Tile t = tiles.get(k);
        if (t == null && (id == CHESTB || id == OVEN || id == OVEN_ON)) {
            t = new Tile(id != CHESTB); tiles.put(k, t);
            int m = meta(x, y, z);
            if (id == CHESTB && (m & 8) != 0) { treasure(t, y, new Random(seed ^ k * 31)); set(x, y, z, id, m & 7); }
        }
        return t;
    }
    private static void treasure(Tile t, int y, Random r) {
        int[][] common = {{Items.BREAD, 4}, {Items.WHEAT, 8}, {Items.SEEDS, 6}, {Items.POMEG, 4}, {Items.COAL, 8}, {Items.STRING, 4}, {Items.ARROW, 10}, {Items.LEATHER, 4}, {Items.COIN, 4}, {TORCHB, 8}, {SAP_POP, 2}, {KILIM, 3}};
        int[][] rich = {{Items.IRON, 5}, {Items.COPPER, 7}, {Items.SILVER, 4}, {Items.GOLD, 3}, {Items.TURQUOISE, 2}, {Items.COIN, 12}, {Items.POWDER, 8}, {Items.SADDLE, 1}, {Items.toolId(3, SWORD), 1}, {Items.toolId(3, PICK), 1}, {Items.ARMOR_COPPER, 1}, {Items.BOW, 1}, {KEG, 3}};
        boolean good = y < 34 || r.nextInt(4) == 0;
        for (int i = 0; i < 6 + r.nextInt(4); i++) { int[][] l = good && r.nextInt(5) < 3 ? rich : common; int[] e = l[r.nextInt(l.length)]; t.slots[r.nextInt(24)] = new Stack(e[0], Math.min(Items.max(e[0]), 1 + r.nextInt(e[1]))); }
    }

    // ---------- light, rays ----------
    private int raw(double x, double y, double z) {
        int yy = Entity.fl(y); if (yy >= Chunk.H) return 0xf0; if (yy < 0) return 0;
        int xx = Entity.fl(x), zz = Entity.fl(z); Chunk c = chunk(xx >> 4, zz >> 4);
        byte[] l = c == null ? null : c.light; return l == null ? 0xf0 : l[Chunk.idx(xx & 15, yy, zz & 15)] & 255;
    }
    public int skyLight(double x, double y, double z) { return raw(x, y, z) >> 4; }
    public int blockLight(double x, double y, double z) { return raw(x, y, z) & 15; }
    public float lightAt(double x, double y, double z) { int l = raw(x, y, z); return Math.max(l & 15, (l >> 4) * daylight()); }
    /** Height of the sun, -1..1. */
    public float sun() { return (float) -Math.cos(time / DAY * Math.PI * 2); }
    /** 0 at night, 1 by day. */
    public float daylight() { return Math.max(.06f, Math.min(1, sun() * 3.2f + .45f)) * (1 - rain * .3f); }

    public static final class Hit { public int x, y, z, face, id; public double dist; }
    private static final float[] RB = new float[60];
    public Hit ray(double ox, double oy, double oz, double dx, double dy, double dz, double max, boolean liquids) {
        int x = Entity.fl(ox), y = Entity.fl(oy), z = Entity.fl(oz);
        int sx = dx > 0 ? 1 : -1, sy = dy > 0 ? 1 : -1, sz = dz > 0 ? 1 : -1;
        double tx = dx == 0 ? 1e9 : ((dx > 0 ? x + 1 - ox : ox - x) / Math.abs(dx)), ty = dy == 0 ? 1e9 : ((dy > 0 ? y + 1 - oy : oy - y) / Math.abs(dy)), tz = dz == 0 ? 1e9 : ((dz > 0 ? z + 1 - oz : oz - z) / Math.abs(dz));
        double t = 0;
        while (t <= max) {
            int id = get(x, y, z);
            if (id != 0 && (!liquid(id) || liquids && meta(x, y, z) == 0)) {
                int n = boxes(x, y, z, id, RB); double best = 1e9; int face = 0;
                for (int k = 0; k < n; k++) {
                    int o = k * 6; double t0 = -1e9, t1 = 1e9; int f = 0;
                    for (int a = 0; a < 3; a++) {
                        double p = a == 0 ? ox - x : a == 1 ? oy - y : oz - z, d = a == 0 ? dx : a == 1 ? dy : dz, lo = RB[o + a] / 16, hi = RB[o + a + 3] / 16;
                        if (Math.abs(d) < 1e-9) { if (p < lo || p > hi) t0 = 1e10; continue; }
                        double q = (lo - p) / d, r = (hi - p) / d; if (Math.min(q, r) > t0) { t0 = Math.min(q, r); f = a * 2 + (d > 0 ? 0 : 1); } t1 = Math.min(t1, Math.max(q, r));
                    }
                    if (t0 <= t1 && t1 >= 0 && t0 < best) { best = t0; face = f; }
                }
                if (best <= max) { Hit h = new Hit(); h.x = x; h.y = y; h.z = z; h.id = id; h.face = face; h.dist = Math.max(0, best); return h; }
            }
            if (tx < ty && tx < tz) { t = tx; tx += 1 / Math.abs(dx); x += sx; } else if (ty < tz) { t = ty; ty += 1 / Math.abs(dy); y += sy; } else { t = tz; tz += 1 / Math.abs(dz); z += sz; }
        }
        return null;
    }
    public boolean sees(double x, double y, double z, double a, double b, double c) { double dx = a - x, dy = b - y, dz = c - z, d = Math.sqrt(dx * dx + dy * dy + dz * dz); return ray(x, y, z, dx / d, dy / d, dz / d, d, false) == null; }
    public float damageScale(Entity target) { return target == player ? difficulty == 0 ? 0 : difficulty == 1 ? .7f : 1.2f : 1; }

    // ---------- the world's clockwork ----------
    /** Only brings land in, for the menu and while a world opens. */
    public void menu(float dt) { stream(); time += dt * .4; each(mobs, dt); }
    public void update(float dt) {
        stream();
        time += dt; flash = Math.max(0, flash - dt * 3);
        weatherLeft -= dt;
        if (weatherLeft <= 0) { rainGoal = rainGoal > 0 ? 0 : .6f + rnd.nextFloat() * .4f; weatherLeft = rainGoal > 0 ? 90 + rnd.nextInt(160) : 400 + rnd.nextInt(700); }
        rain += Math.max(-dt * .08f, Math.min(dt * .08f, rainGoal - rain));
        if (rain > .75f && rnd.nextFloat() < dt * .05f) { flash = 1; host.sound("thunder", player.x + rnd.nextInt(80) - 40, player.y + 30, player.z + rnd.nextInt(80) - 40, 1, .8f + rnd.nextFloat() * .4f); }

        player.update(dt);
        each(mobs, dt); each(drops, dt); each(shots, dt);
        mobs.addAll(born); born.clear();
        tickAcc += dt; int n = 0;
        while (tickAcc > .05f && n++ < 4) { tickAcc -= .05f; tick(); }
        if (tickAcc > .2f) tickAcc = 0;
        flowAcc += dt; if (flowAcc > .22f) { flowAcc = 0; runFlow(flow, WATER); }
        lavaAcc += dt; if (lavaAcc > 1.1f) { lavaAcc = 0; runFlow(lavaFlow, LAVA); }
        spawnAcc += dt; if (spawnAcc > .5f) { spawnAcc = 0; spawn(); }
        for (Map.Entry<Long, Tile> e : new ArrayList<>(tiles.entrySet())) if (e.getValue().oven && e.getValue().tick(dt)) {
            int x = kx(e.getKey()), y = ky(e.getKey()), z = kz(e.getKey()), id = get(x, y, z);
            if (id == OVEN || id == OVEN_ON) set(x, y, z, e.getValue().burn > 0 ? OVEN_ON : OVEN, meta(x, y, z));
        }
        if (!fuses.isEmpty()) for (Long k : new ArrayList<>(fuses.keySet())) {
            float f = fuses.get(k) - dt; int x = kx(k), y = ky(k), z = kz(k);
            if (get(x, y, z) != KEG) { fuses.remove(k); continue; }
            if (rnd.nextInt(3) == 0) host.puff(x + .5, y + 1.05, z + .5, 0xffb040, 1, 1, .12f);
            if (f <= 0) { fuses.remove(k); explode(x, y, z, 4.2f); } else fuses.put(k, f);
        }
    }
    private static void each(List<? extends Entity> l, float dt) { for (int i = 0; i < l.size(); i++) { Entity e = l.get(i); if (!e.dead) e.update(dt); } l.removeIf(e -> e.dead); }

    private void tick() {
        int pcx = Entity.fl(player.x) >> 4, pcz = Entity.fl(player.z) >> 4;
        for (int a = -4; a <= 4; a++) for (int b = -4; b <= 4; b++) {
            Chunk c = chunk(pcx + a, pcz + b);
            if (c == null) continue;
            for (int k = 0; k < 8; k++) { int i = rnd.nextInt(256 * Chunk.H), id = c.blocks[i] & 255; if (id != 0 && id != STONE) grow(c.cx * 16 + (i & 15), i >> 8, c.cz * 16 + (i >> 4 & 15), id); }
        }
    }
    private void grow(int x, int y, int z, int id) {
        switch (id) {
            case WHEATB: { int m = meta(x, y, z); if (m < 3 && lightAt(x, y, z) > 7 && rnd.nextInt((meta(x, y - 1, z) & 7) > 0 ? 1 : 4) == 0) set(x, y, z, WHEATB, m + 1); break; }
            case SAP_OAK: case SAP_POP: case SAP_PINE: if (rnd.nextInt(3) == 0) growTree(x, y, z); break;
            case GRASS: if (opaque(get(x, y + 1, z))) set(x, y, z, DIRT); else {
                int a = x + rnd.nextInt(3) - 1, b = y + rnd.nextInt(3) - 1, c = z + rnd.nextInt(3) - 1;
                if (get(a, b, c) == DIRT && !opaque(get(a, b + 1, c)) && get(a, b + 1, c) != WATER) set(a, b, c, GRASS); } break;
            case FARMLAND: { boolean wet = rain > .4f && skyLight(x, y + 1, z) == 15; for (int a = -4; a <= 4 && !wet; a++) for (int b = -4; b <= 4 && !wet; b++) wet = get(x + a, y, z + b) == WATER || get(x + a, y + 1, z + b) == WATER; int m = meta(x, y, z); if (wet) set(x, y, z, FARMLAND, 7); else if (m > 0) set(x, y, z, FARMLAND, m - 1); else if (get(x, y + 1, z) != WHEATB) set(x, y, z, DIRT); break; }
            case LEAF_OAK: case LEAF_POP: case LEAF_PINE: { if ((meta(x, y, z) & 1) != 0) break; for (int a = -4; a <= 4; a++) for (int b = -3; b <= 3; b++) for (int c = -4; c <= 4; c++) if (isLog(get(x + a, y + b, z + c))) return; breakBlock(x, y, z, true); break; }
            case POMEGRANATE: if (meta(x, y, z) == 1 && rnd.nextInt(2) == 0) set(x, y, z, POMEGRANATE, 0); break;
            default:
        }
    }
    public boolean growTree(int x, int y, int z) {
        int id = get(x, y, z), log = id - 3;
        List<int[]> t = WorldGen.treeCells(log, rnd);
        for (int[] c : t) if (c[3] == log) { int g = get(x + c[0], y + c[1], z + c[2]); if (g != 0 && g != id && !isLeaf(g) && !Blocks.get(g).replaceable || y + c[1] >= Chunk.H - 2) return false; }
        for (int[] c : t) { int g = get(x + c[0], y + c[1], z + c[2]); if (c[3] == log || g == 0 || Blocks.get(g).replaceable && !liquid(g)) set(x + c[0], y + c[1], z + c[2], c[3]); }
        return true;
    }

    private void runFlow(LinkedHashSet<Long> q, int id) {
        if (q.isEmpty()) return;
        List<Long> now = new ArrayList<>(q); q.clear();
        int n = 0;
        for (long k : now) { if (n++ > 500) { q.add(k); continue; } flowStep(kx(k), ky(k), kz(k), id); }
    }
    private void flowStep(int x, int y, int z, int id) {
        if (get(x, y, z) != id) return;
        int m = meta(x, y, z) & 7, step = id == WATER ? 1 : 2, other = id == WATER ? LAVA : WATER;
        for (int[] o : AROUND) if (get(x + o[0], y + o[1], z + o[2]) == other) { // fire meets water
            int lx = id == LAVA ? x : x + o[0], ly = id == LAVA ? y : y + o[1], lz = id == LAVA ? z : z + o[2];
            set(lx, ly, lz, meta(lx, ly, lz) == 0 ? SLATE : COBBLE); host.sound("fizz", lx, ly, lz, .6f, 1); host.puff(lx + .5, ly + 1, lz + .5, 0xe8e8e8, 8, 1, .3f);
            if (id == LAVA) return;
        }
        if (m > 0) { // flowing: must still be fed
            int best = 8;
            if (get(x, y + 1, z) == id) best = 0; else for (int d = 1; d < 5; d++) if (get(x + AROUND[d][0], y, z + AROUND[d][2]) == id && !(washes(get(x + AROUND[d][0], y - 1, z + AROUND[d][2])) || get(x + AROUND[d][0], y - 1, z + AROUND[d][2]) == id && (meta(x + AROUND[d][0], y, z + AROUND[d][2]) & 7) > 0)) best = Math.min(best, meta(x + AROUND[d][0], y, z + AROUND[d][2]) & 7);
            int want = best + step;
            if (want > 7) { set(x, y, z, 0); return; }
            if (want != m) { set(x, y, z, id, want); return; }
        }
        int under = get(x, y - 1, z);
        if (washes(under)) { wash(x, y - 1, z, id, step); return; }
        if (under == id) { if (m > 0) return; }
        if (m + step <= 7) for (int d = 1; d < 5; d++) {
            int a = x + AROUND[d][0], c = z + AROUND[d][2], g = get(a, y, c);
            if (chunk(a >> 4, c >> 4) == null) continue;
            if (washes(g)) wash(a, y, c, id, m + step); else if (g == id && (meta(a, y, c) & 7) > m + step) set(a, y, c, id, m + step);
        }
    }
    private static boolean washes(int id) { if (liquid(id)) return false; int s = Blocks.get(id).shape; return id == 0 || s == CROSS || s == CROP || s == FLAT || s == TORCH; }
    private void wash(int x, int y, int z, int id, int m) { if (y < 1) return; if (get(x, y, z) != 0) breakBlock(x, y, z, id == WATER); set(x, y, z, id, m); }

    // ---------- copper circuits ----------
    static boolean circuit(int id) { return id == WIRE || id == LEVERB || id == LAMP || id == LAMP_ON || id == IRONDOOR || id == KEG; }
    private boolean powering;
    /** Follows the wires from here; everything on the same net is live when one of its levers is on. */
    public void power(int x, int y, int z) {
        if (powering || !circuit(get(x, y, z))) return;
        powering = true;
        try {
            ArrayDeque<int[]> q = new ArrayDeque<>(); HashSet<Long> seen = new HashSet<>(); List<int[]> all = new ArrayList<>();
            boolean on = false;
            q.add(new int[]{x, y, z}); seen.add(key(x, y, z));
            while (!q.isEmpty() && all.size() < 1500) {
                int[] p = q.poll(); all.add(p);
                int id = get(p[0], p[1], p[2]);
                if (id == LEVERB && (meta(p[0], p[1], p[2]) & 8) != 0) on = true;
                for (int d = 1; d < 7; d++) for (int s = -1; s <= 1; s++) {
                    if (d > 4 && s != 0) continue;
                    int a = p[0] + AROUND[d][0], b = p[1] + AROUND[d][1] + s, c = p[2] + AROUND[d][2], n = get(a, b, c);
                    if (!circuit(n) || s != 0 && (n != WIRE || id != WIRE) || id != WIRE && n != WIRE && id != LEVERB && n != LEVERB) continue;
                    if (seen.add(key(a, b, c))) q.add(new int[]{a, b, c});
                }
            }
            for (int[] p : all) {
                int id = get(p[0], p[1], p[2]), m = meta(p[0], p[1], p[2]);
                if (id == LAMP || id == LAMP_ON) set(p[0], p[1], p[2], on ? LAMP_ON : LAMP);
                else if (id == KEG && on) light(p[0], p[1], p[2]);
                else if (id == IRONDOOR && (m & 4) != 0 != on) { set(p[0], p[1], p[2], id, m ^ 4); int o = (m & 8) != 0 ? -1 : 1; if (get(p[0], p[1] + o, p[2]) == id) set(p[0], p[1] + o, p[2], id, meta(p[0], p[1] + o, p[2]) & ~4 | (on ? 4 : 0)); host.sound("door", p[0], p[1], p[2], .7f, .8f); }
            }
        } finally { powering = false; }
    }
    public void light(int x, int y, int z) { if (!fuses.containsKey(key(x, y, z))) { fuses.put(key(x, y, z), 3f); host.sound("fuse", x, y, z, .8f, 1); } }
    public void explode(int x, int y, int z, float r) {
        set(x, y, z, 0);
        host.sound("boom", x, y, z, 1, .9f); host.puff(x + .5, y + .5, z + .5, 0xffa030, 40, 7, .5f); host.puff(x + .5, y + .5, z + .5, 0x605a55, 50, 5, .7f);
        int R = (int) Math.ceil(r);
        for (int a = -R; a <= R; a++) for (int b = -R; b <= R; b++) for (int c = -R; c <= R; c++) {
            double d = Math.sqrt(a * a + b * b + c * c); int id = get(x + a, y + b, z + c);
            if (id == 0 || id == BEDROCK || liquid(id)) continue;
            if (id == KEG) { fuses.put(key(x + a, y + b, z + c), .2f + rnd.nextFloat() * .3f); continue; }
            if (d + rnd.nextFloat() + Blocks.get(id).hardness * .35 > r + .8) continue;
            if (rnd.nextInt(3) == 0) { int drop = Blocks.get(id).drop; if (drop != 0) drop(x + a, y + b, z + c, new Stack(drop, 1)); }
            set(x + a, y + b, z + c, 0);
        }
        blast(player, x, y, z, r); for (Mob m : mobs) blast(m, x, y, z, r);
    }
    private void blast(Entity e, int x, int y, int z, float r) {
        double dx = e.x - x - .5, dy = e.y + .8 - y - .5, dz = e.z - z - .5, d = Math.sqrt(dx * dx + dy * dy + dz * dz); float f = (float) (1 - d / (r * 2));
        if (f <= 0) return;
        if (e instanceof Mob) ((Mob) e).hurt(f * 34, null, 0); else { player.hurt(f * 22, null); host.shake(f); }
        e.vx += dx / d * f * 14; e.vy += f * 8; e.vz += dz / d * f * 14;
    }

    // ---------- creatures appear ----------
    private void spawn() {
        int hostile = 0, tame = 0;
        for (Mob m : mobs) if (m.hostile()) hostile++; else if (!m.villager() && m.type != Mob.RAFT) tame++;
        for (int k = 0; k < 6; k++) {
            double a = rnd.nextDouble() * 6.283, d = 20 + rnd.nextDouble() * 26; int x = Entity.fl(player.x + Math.cos(a) * d), z = Entity.fl(player.z + Math.sin(a) * d);
            Chunk c = chunk(x >> 4, z >> 4); if (c == null || c.light == null) continue;
            int bio = c.biome[(z & 15) << 4 | x & 15];
            int y = Entity.fl(player.y) + rnd.nextInt(24) - 12;
            boolean surface = rnd.nextInt(3) > 0;
            if (surface) { y = Chunk.H - 2; while (y > 1 && !solid(get(x, y - 1, z)) && get(x, y - 1, z) != WATER) y--; }
            int g = get(x, y - 1, z);
            if (y < 2 || !solid(g) || isLeaf(g) || solid(get(x, y, z)) || liquid(get(x, y, z)) || solid(get(x, y + 1, z))) continue;
            float l = lightAt(x, y, z);
            if (hostile < (difficulty == 2 ? 16 : 10) && difficulty > 0 && l < 5 && blockLight(x, y, z) < 4) {
                int t = y < 44 && !surface ? rnd.nextInt(3) == 0 ? Mob.SHADE : Mob.SCORPION : bio == WorldGen.DESERT ? Mob.SCORPION : rnd.nextInt(5) < 3 ? Mob.SHADE : Mob.WOLF;
                int n = t == Mob.WOLF ? 2 : 1;
                for (int i = 0; i < n; i++) { mobs.add(new Mob(this, t, x + .5 + i * .6, y + .05, z + .5)); hostile++; }
            } else if (tame < 12 && surface && l > 8 && (g == GRASS || g == SNOWGRASS) && rnd.nextInt(5) == 0) {
                int q = rnd.nextInt(20), t = bio == WorldGen.ROCK || bio == WorldGen.PINES ? Mob.GOAT : q < 8 ? Mob.SHEEP : q < 11 ? Mob.GOAT : q < 16 ? Mob.KEW : q < 18 ? Mob.HORSE : Mob.DOG, n = t == Mob.DOG ? 1 : 2 + rnd.nextInt(3);
                for (int i = 0; i < n; i++) { mobs.add(new Mob(this, t, x + .5 + rnd.nextFloat() * .4, y + .05, z + .5 + rnd.nextFloat() * .4)); tame++; }
            }
        }
        int rx = Math.floorDiv(Entity.fl(player.x), WorldGen.REGION), rz = Math.floorDiv(Entity.fl(player.z), WorldGen.REGION);
        for (int i = -1; i <= 1; i++) for (int j = -1; j <= 1; j++) {
            WorldGen.Site s = gen.site(rx + i, rz + j);
            double dx = s.x - player.x, dz = s.z - player.z; long key = Chunk.key(rx + i, rz + j) ^ 0x5a5aL << 40 | 1;
            if (dx * dx + dz * dz > 60 * 60 || chunk(s.x >> 4, s.z >> 4) == null) continue;
            boolean there = false; for (Mob m : mobs) there |= m.home == key;
            if (there) continue;
            if (s.type == WorldGen.VILLAGE) {
                int[][] h = WorldGen.homes(s); boolean ok = true; for (int[] p : h) ok &= chunk(p[0] >> 4, p[2] >> 4) != null; if (!ok) continue;
                for (int k = 0; k < 8; k++) if (k != 3) { Mob m = new Mob(this, k % 2 == 0 ? Mob.MAN : Mob.WOMAN, h[k][0] + .5, h[k][1] + .1, h[k][2] + .5); m.home = key; mobs.add(m); }
            } else if (s.type == WorldGen.CASTLE && !beaten.contains(key) && difficulty > 0) { Mob m = new Mob(this, Mob.DIV, s.x + .5, s.y + 1.1, s.z + .5); m.home = key; mobs.add(m); }
        }
    }

    // ---------- chunks come and go ----------
    private void stream() {
        if (failure != null) throw new RuntimeException("chunk job failed", failure);
        if (orderView != view) {
            orderView = view; List<int[]> l = new ArrayList<>(); int r = view + 1;
            for (int a = -r; a <= r; a++) for (int b = -r; b <= r; b++) if (a * a + b * b <= (r + .5) * (r + .5)) l.add(new int[]{a, b});
            l.sort(Comparator.comparingInt(o -> o[0] * o[0] + o[1] * o[1])); order = new int[l.size() * 2];
            for (int i = 0; i < l.size(); i++) { order[i * 2] = l.get(i)[0]; order[i * 2 + 1] = l.get(i)[1]; }
        }
        int pcx = Entity.fl(player.x) >> 4, pcz = Entity.fl(player.z) >> 4;
        for (int i = 0; i < order.length; i += 2) {
            int cx = pcx + order[i], cz = pcz + order[i + 1]; long k = Chunk.key(cx, cz); Chunk c = chunks.get(k);
            boolean room = jobs.get() < threads * 2 + 1;
            if (c == null) {
                if (!room) continue;
                final Chunk n = new Chunk(cx, cz); chunks.put(k, n);
                job(() -> { if (!save.loadChunk(n, gen)) gen.generate(n); n.ready = true; }, false);
            } else if (c.dirty && !c.meshing && c.ready && (room || c.urgent)) {
                Chunk[] nb = new Chunk[9]; boolean ok = true;
                for (int q = 0; q < 9 && ok; q++) { nb[q] = chunk(cx + q % 3 - 1, cz + q / 3 - 1); ok = nb[q] != null; }
                if (!ok) continue;
                c.dirty = false; c.meshing = true; boolean u = c.urgent; c.urgent = false;
                job(() -> meshed.add(meshers.get().run(nb)), u);
            }
        }
        if (chunks.size() > order.length / 2 + 40) {
            int r = view + 3;
            for (Iterator<Chunk> it = chunks.values().iterator(); it.hasNext(); ) {
                Chunk c = it.next(); int a = c.cx - pcx, b = c.cz - pcz;
                if (a * a + b * b <= r * r || !c.ready || c.meshing) continue;
                if (c.modified) save.saveChunk(c);
                removed.add(c); it.remove(); if (last == c) last = null;
            }
        }
    }
    public boolean readyAround(double x, double z, int r) {
        int cx = Entity.fl(x) >> 4, cz = Entity.fl(z) >> 4;
        for (int a = -r; a <= r; a++) for (int b = -r; b <= r; b++) { Chunk c = chunk(cx + a, cz + b); if (c == null || c.light == null) return false; }
        return true;
    }
    public int pendingJobs() { return jobs.get(); }
}
