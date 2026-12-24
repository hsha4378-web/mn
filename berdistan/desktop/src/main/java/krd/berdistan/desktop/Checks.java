package krd.berdistan.desktop;

import com.badlogic.gdx.files.FileHandle;
import java.nio.file.Files;
import java.util.*;
import krd.berdistan.*;
import krd.berdistan.Stack;
import static krd.berdistan.Blocks.*;

/** Checks the rules of the world without a window. Exits with 1 when something is wrong. */
public final class Checks implements Host {
    static int bad, good;
    static void ok(String what, boolean v) { if (v) good++; else { bad++; System.out.println("WRONG: " + what); } }
    final List<String> said = new ArrayList<>(); int station = -1;
    public void sound(String n, double x, double y, double z, float v, float p) { } public void burst(double x, double y, double z, int b, int c, float s) { } public void puff(double x, double y, double z, int r, int c, float s, float q) { }
    public void message(String t) { said.add(t); } public void openStation(int t, long p) { station = t; } public void shake(float a) { }

    static void drain(World w) { for (Mesher.Out o; (o = w.meshed.poll()) != null; ) { o.chunk.meshing = false; } }
    static void run(World w, float sec) { for (float t = 0; t < sec; t += .05f) { w.update(.05f); drain(w); } }
    static void settle(World w) throws Exception { for (int i = 0; i < 3000; i++) { w.menu(0); drain(w); if (w.pendingJobs() == 0 && w.readyAround(w.player.x, w.player.z, 2)) return; Thread.sleep(5); } ok("chunks load in time", false); }
    /** Clears a stone platform high in the air to test on. */
    static void floor(World w, int x, int y, int z) { for (int a = -9; a <= 9; a++) for (int b = -9; b <= 9; b++) { for (int k = 0; k < 9; k++) w.set(x + a, y + k, z + b, 0); w.set(x + a, y - 1, z + b, STONE); } }
    static void look(Player p, double x, double y, double z) { double dx = x - p.x, dy = y - p.y - p.eye(), dz = z - p.z; p.yaw = (float) Math.atan2(dx, dz); p.pitch = (float) Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)); }
    static void hold(Player p, int id, int n) { p.inv[p.sel] = n == 0 ? null : new Stack(id, n); }

    public static void main(String[] a) throws Exception {
        for (int i = 0; i < Tex.count(); i++) Tex.paint(i);
        Items.get(256); ok("all pictures fit", Tex.count() <= 256); for (int i = 0; i < Tex.count(); i++) Tex.paint(i);
        if (a.length > 1) { for (String n : a[1].split(",")) { java.awt.image.BufferedImage im = new java.awt.image.BufferedImage(32, 32, 2); im.setRGB(0, 0, 32, 32, Tex.paint(Tex.id(n)), 0, 32); javax.imageio.ImageIO.write(im, "png", new java.io.File(a[0], n + ".png")); } return; }
        if (a.length > 0) { for (int i = 0; i < 6; i++) { long q = WorldGen.goodSeed(new Random(i)); WorldGen g = new WorldGen(q); int[] z = g.spawn(); System.out.println(q + " biome " + g.biome(z[0], z[2], g.height(z[0], z[2])) + " " + Arrays.toString(z)); } return; }
        recipes(); land(); new Checks().play(); System.out.println(good + " good, " + bad + " wrong"); System.exit(bad == 0 ? 0 : 1);
    }
    /** Everything that can be made must be reachable from what the land gives. */
    static void recipes() {
        Set<Integer> have = new HashSet<>(Arrays.asList(LOG_OAK, LOG_POP, LOG_PINE, COBBLE, SAND, GRAVEL, CLAY, LIMESTONE, REDEARTH, MUSHROOM, SAGE, POPPY, NERGIZ, BLUEBELL, TALLGRASS, CRYSTAL, WOOL_WHITE, Items.COAL, Items.RAW_COPPER, Items.RAW_IRON, Items.RAW_SILVER, Items.RAW_GOLD, Items.TURQUOISE, Items.SEEDS, Items.WHEAT, Items.POMEG, Items.MEAT, Items.LEATHER, Items.FEATHER, Items.FISH, Items.STRING, Items.POWDER, Items.BONE, Items.BUCKET_MILK, Items.DIV_HEART));
        for (int k = 0; k < 12; k++) { for (int i : new ArrayList<>(have)) if (Recipes.smelt(i) != 0) have.add(Recipes.smelt(i)); for (Recipes.Recipe r : Recipes.ALL) { if (r.station == Recipes.TRADE) continue; boolean all = true; for (int i = 0; i < r.in.length; i += 2) { int want = r.in[i]; boolean any = false; for (int h : have) any |= Recipes.matches(want, h); all &= any; } if (all) have.add(r.out); } }
        for (Recipes.Recipe r : Recipes.ALL) { ok("recipe makes something real " + r.out, Items.exists(r.out)); if (r.station != Recipes.TRADE) ok("can be made: " + Items.name(r.out), have.contains(r.out)); for (int i = 0; i < r.in.length; i += 2) ok("ingredient of " + Items.name(r.out), r.in[i] < 0 || Items.exists(r.in[i])); }
        for (int t = 0; t < 4; t++) ok("tool tier " + t, Items.get(Items.toolId(t + 1, 0)).speed > Items.get(Items.toolId(t, 0)).speed);
    }
    static void land() throws Exception {
        int[] ore = new int[256]; int[] bio = new int[9]; int[] sites = new int[4]; long gen = 0, mesh = 0; int n = 0, far = 0; Mesher m = new Mesher();
        for (long seed : new long[]{1, 77}) {
            WorldGen g = new WorldGen(seed); Chunk[] c = new Chunk[36]; long t = System.nanoTime();
            for (int i = 0; i < 36; i++) { c[i] = new Chunk(i % 6, i / 6); g.generate(c[i]); } gen += System.nanoTime() - t;
            Chunk again = new Chunk(2, 3); g.generate(again); ok("the same seed gives the same land", Arrays.equals(again.blocks, c[20].blocks) && Arrays.equals(again.meta, c[20].meta));
            t = System.nanoTime(); for (int y = 1; y < 5; y++) for (int x = 1; x < 5; x++) { Chunk[] nb = new Chunk[9]; for (int q = 0; q < 9; q++) nb[q] = c[(y + q / 3 - 1) * 6 + x + q % 3 - 1]; m.run(nb); n++; } mesh += System.nanoTime() - t;
            for (Chunk k : c) for (byte b : k.blocks) ore[b & 255]++;
            for (int x = -40; x < 40; x++) for (int z = -40; z < 40; z++) { int h = g.height(x * 40, z * 40); bio[g.biome(x * 40, z * 40, h)]++; } for (int x = -8; x < 8; x++) for (int z = -8; z < 8; z++) sites[g.site(x, z).type]++;
            int[] s = g.spawn(); if (Math.hypot(s[0], s[2]) > 700) far++;
        }
        System.out.printf("generate %.1f ms, mesh %.1f ms a chunk%n", gen / 72e6, mesh / 1e6 / n); StringBuilder sb = new StringBuilder("ores a chunk:"); for (int i = ORE_COAL; i <= CRYSTAL; i++) { sb.append(' ').append(Blocks.get(i).name).append(' ').append(ore[i] / 72); ok("there is " + Blocks.get(i).name, ore[i] > 20); } System.out.println(sb);
        System.out.println("biomes " + Arrays.toString(bio) + " villages " + sites[1] + " castles " + sites[2] + " rooms " + sites[3]); for (int i = 0; i < 9; i++) ok("biome " + i, bio[i] > 60); for (int i = 1; i < 4; i++) ok("site " + i, sites[i] > 10); ok("a village near the start", far == 0);
    }
    void play() throws Exception {
        FileHandle dir = new FileHandle(Files.createTempDirectory("berd").toFile()); Save save = new Save(dir.child("w")); World w = new World(this, save, 77); Player p = w.player; w.view = 3; w.difficulty = 1; w.weatherLeft = 1e9f; w.time = World.DAY * .5;
        int[] s = w.gen.spawn(); int X = s[0], Y = 100, Z = s[2]; p.x = p.spawnX = X + .5; p.z = p.spawnZ = Z + .5; p.y = p.spawnY = Y; settle(w); floor(w, X, Y, Z); settle(w);
        // falling and walking
        p.y = Y + 2; p.settle(); run(w, 1); ok("lands on the floor " + p.y, Math.abs(p.y - Y) < .01 && p.onGround && p.hp == 20);
        p.y = Y + 8; p.settle(); run(w, 2); ok("a fall hurts " + p.hp, p.hp < 17 && p.hp > 10); p.hp = 20;
        p.yaw = 0; p.moveF = 1; double z0 = p.z; run(w, 1); ok("walks forward " + (p.z - z0), p.z - z0 > 3.5 && p.z - z0 < 5); p.moveF = 0; p.x = X + .5; p.z = Z + .5; run(w, .3f);
        w.set(X, Y, Z + 2, SLAB_STONE); p.moveF = 1; run(w, .55f); ok("steps on a slab " + p.y, p.y > Y + .45); p.moveF = 0; w.set(X, Y, Z + 2, 0); p.x = X + .5; p.z = Z + .5; p.y = Y; run(w, .3f);
        w.set(X, Y, Z + 2, STONE); w.set(X, Y + 1, Z + 2, STONE); p.moveF = 1; run(w, 1); ok("a wall stops " + (p.z - Z), p.z < Z + 1.71 && p.z > Z + 1.6); p.moveF = 0; p.x = X + .5; p.z = Z + .5;
        // digging needs the right tool
        look(p, X + .5, Y + .5, Z + 2); hold(p, 0, 0); p.breaking = true; run(w, 7); ok("stone by hand gives nothing", w.get(X, Y, Z + 2) == 0 && w.drops.isEmpty() && Stack.count(p.inv, COBBLE) == 0);
        w.set(X, Y, Z + 2, STONE); hold(p, Items.toolId(0, PICK), 1); run(w, 3); p.breaking = false; run(w, 2); p.z = Z + 1.6; run(w, 2); int got = Stack.count(p.inv, COBBLE); for (Drop d : w.drops) if (d.s.id == COBBLE) got += d.s.n; ok("a pickaxe gives the stone " + got, got >= 1); ok("the tool wears", p.inv[p.sel].dmg > 0); p.z = Z + .5; w.set(X, Y + 1, Z + 2, 0);
        // building
        floor(w, X, Y, Z); run(w, .2f);
        hold(p, PLANK_OAK, 3); look(p, X + .5, Y, Z + 2.5); run(w, .1f); p.use(); ok("places a block", w.get(X, Y, Z + 2) == PLANK_OAK && p.inv[p.sel].n == 2); look(p, X + .5, Y, Z + .6); run(w, .1f); p.use(); ok("not into oneself", w.get(X, Y, Z) == 0);
        w.set(X, Y, Z + 2, 0); hold(p, DOORB, 1); look(p, X + .5, Y, Z + 2.5); run(w, .1f); p.use(); ok("a door has two halves", w.get(X, Y, Z + 2) == DOORB && w.get(X, Y + 1, Z + 2) == DOORB); int m = w.meta(X, Y, Z + 2); look(p, X + .5, Y + .5, Z + 2.5); run(w, .1f); p.use(); ok("the door opens", (w.meta(X, Y, Z + 2) ^ m) == 4 && (w.meta(X, Y + 1, Z + 2) & 4) == (w.meta(X, Y, Z + 2) & 4)); w.breakBlock(X, Y + 1, Z + 2, true); ok("both halves go", w.get(X, Y, Z + 2) == 0 && w.get(X, Y + 1, Z + 2) == 0); w.drops.clear();
        // sand, water, fire
        w.set(X + 3, Y + 5, Z, SAND); w.set(X + 3, Y + 6, Z, 0); w.set(X + 3, Y + 4, Z, STONE); w.set(X + 3, Y + 4, Z, 0); ok("sand falls", w.get(X + 3, Y, Z) == SAND); w.set(X + 3, Y, Z, 0);
        w.set(X + 5, Y, Z + 5, WATER); run(w, 4); ok("water spreads", w.get(X + 3, Y, Z + 5) == WATER && w.meta(X + 3, Y, Z + 5) == 2); w.set(X + 5, Y, Z + 5, 0); run(w, 8); int wet = 0; for (int a = -9; a < 10; a++) for (int b = -9; b < 10; b++) if (w.get(X + a, Y, Z + b) == WATER) wet++; ok("water dries when the source goes " + wet, wet == 0);
        w.set(X + 5, Y, Z + 5, WATER); w.set(X + 5, Y, Z + 7, LAVA); run(w, 4); boolean rock = false; for (int a = -9; a < 10; a++) for (int b = -9; b < 10; b++) { int q = w.get(X + a, Y, Z + b); rock |= q == COBBLE || q == SLATE; } ok("water and lava make rock", rock); floor(w, X, Y, Z); run(w, 1);
        // circuits
        w.set(X - 4, Y, Z, LEVERB); for (int i = -3; i < 0; i++) w.set(X + i, Y, Z - 2, 0); w.set(X - 3, Y, Z, WIRE); w.set(X - 2, Y, Z, WIRE); w.set(X - 1, Y, Z, LAMP); w.set(X - 2, Y, Z + 1, WIRE); w.set(X - 2, Y, Z + 2, KEG); w.set(X - 4, Y, Z, LEVERB, 8); ok("the lever lights the lamp", w.get(X - 1, Y, Z) == LAMP_ON); w.set(X - 4, Y, Z, LEVERB); ok("and puts it out", w.get(X - 1, Y, Z) == LAMP); p.creative = true; run(w, 4); ok("the keg went off", w.get(X - 2, Y, Z + 2) == 0 && w.get(X - 2, Y - 1, Z + 2) == 0); p.creative = false; floor(w, X, Y, Z); w.drops.clear(); p.x = X + .5; p.y = Y; p.z = Z + .5; p.vx = p.vy = p.vz = 0; p.settle(); p.hp = p.food = 20; run(w, .5f);
        // farming
        w.set(X + 2, Y - 1, Z, GRASS); hold(p, Items.toolId(1, HOE), 1); look(p, X + 2.5, Y, Z + .5); run(w, .1f); p.use(); ok("the hoe makes a field", w.get(X + 2, Y - 1, Z) == FARMLAND); hold(p, Items.SEEDS, 1); run(w, .1f); p.use(); ok("seeds are sown", w.get(X + 2, Y, Z) == WHEATB); for (int i = 0; i < 3; i++) { hold(p, Items.BONE, 1); look(p, X + 2.5, Y + .3, Z + .5); run(w, .1f); p.use(); } ok("bone makes wheat grow", w.meta(X + 2, Y, Z) == 3); w.breakBlock(X + 2, Y, Z, true); int wheat = 0; for (Drop d : w.drops) if (d.s.id == Items.WHEAT) wheat++; ok("ripe wheat gives wheat", wheat > 0); w.drops.clear();
        w.set(X + 5, Y - 1, Z + 5, GRASS); w.set(X + 5, Y, Z + 5, SAP_OAK); ok("a sapling becomes a tree", w.growTree(X + 5, Y, Z + 5) && w.get(X + 5, Y, Z + 5) == LOG_OAK); floor(w, X, Y, Z);
        // oven and chest
        w.set(X + 2, Y, Z, OVEN); Tile t = w.tile(X + 2, Y, Z); t.slots[0] = new Stack(Items.RAW_IRON, 2); t.slots[1] = new Stack(Items.COAL, 1); run(w, 1); ok("the oven burns", w.get(X + 2, Y, Z) == OVEN_ON); run(w, 14); ok("the oven smelts", t.slots[2] != null && t.slots[2].id == Items.IRON && t.slots[2].n == 2);
        w.set(X - 2, Y, Z, CHESTB, 8); Tile c = w.tile(X - 2, Y, Z); int full = 0; for (Stack q : c.slots) if (q != null) full++; ok("treasure in the chest", full > 2);
        // creatures
        w.mobs.clear(); Mob sheep = new Mob(w, Mob.SHEEP, X + .5, Y, Z + 2.5), sheep2 = new Mob(w, Mob.SHEEP, X + 1.5, Y, Z + 3); w.mobs.add(sheep); w.mobs.add(sheep2); sheep.love = sheep2.love = 20; p.inv[p.sel] = null; run(w, 5); int lambs = 0; for (Mob q : w.mobs) if (q.baby > 0) lambs++; ok("sheep have a lamb " + lambs, lambs == 1);
        w.mobs.clear(); w.time = World.DAY * .02; floor(w, X, Y, Z); p.x = X + .5; p.y = Y; p.z = Z + .5; p.hp = 20; p.settle(); Mob wolf = new Mob(w, Mob.WOLF, X + .5, Y, Z + 5); w.mobs.add(wolf); run(w, 5); ok("a wolf bites " + p.hp, p.hp < 20); p.hp = 20; hold(p, Items.toolId(4, SWORD), 1); for (int i = 0; i < 200 && !wolf.dead; i++) { look(p, wolf.x, wolf.y + .5, wolf.z); run(w, .1f); p.breaking = true; p.hp = 20; } p.breaking = false; ok("the sword wins", wolf.dead);
        w.mobs.clear(); p.x = X + .5; p.y = Y; p.z = Z + .5; p.vx = p.vy = p.vz = 0; p.settle(); Mob horse = new Mob(w, Mob.HORSE, X + .5, Y, Z + 3); w.mobs.add(horse); hold(p, Items.SADDLE, 1); look(p, horse.x, horse.y + 1, horse.z); run(w, .05f); p.use(); ok("the saddle fits", horse.saddled); look(p, horse.x, horse.y + 1, horse.z); run(w, .05f); p.use(); ok("riding", p.riding == horse); p.yaw = 0; p.moveF = 1; double hz = horse.z; run(w, .6f); ok("the horse gallops", horse.z - hz > 2); p.moveF = 0; p.dismount(); ok("dismounts", p.riding == null); floor(w, X, Y, Z);
        // the bow
        w.mobs.clear(); p.x = X + .5; p.y = Y; p.z = Z - 5; p.vx = p.vz = 0; p.settle(); Mob g = new Mob(w, Mob.GOAT, X + .5, Y, Z + 4); w.mobs.add(g); hold(p, Items.BOW, 1); Stack.add(p.inv, Items.ARROW, 5, 0); look(p, g.x, g.y + 1, g.z); run(w, .05f); p.use(); run(w, 1); look(p, g.x, g.y + 1.1, g.z); p.release(); run(w, .6f); ok("the arrow hits", g.hp < g.maxHp || g.dead); ok("an arrow is used", Stack.count(p.inv, Items.ARROW) == 4);
        // sleep and hunger
        w.mobs.clear(); w.difficulty = 0; w.time = World.DAY * .95; p.z = Z + .5; w.set(X, Y, Z + 2, BEDB, 2); hold(p, 0, 0); look(p, X + .5, Y + .3, Z + 2.5); run(w, .1f); p.use(); ok("goes to bed", p.sleep > 0); run(w, 4); ok("wakes in the morning " + w.time / World.DAY, w.daylight() > .7f && Math.abs(w.time / World.DAY - 1.27) < .02); p.food = 5; hold(p, Items.BREAD, 2); look(p, X + 9, Y + 9, Z + 2); run(w, .1f); p.use(); ok("bread feeds", p.food == 11 && p.inv[p.sel].n == 1); w.difficulty = 1;
        // saved and loaded again
        w.set(X + 7, Y, Z + 7, BL_GOLD); horse.dead = false; horse.x = X; horse.y = Y; horse.z = Z; w.mobs.add(horse); p.x = X + .5; p.y = Y; p.z = Z + .5; int items = 0; for (Stack q : p.inv) if (q != null) items += q.n; save.saveWorld(w, "کوردستان"); w.close(); save.close(); ok("no save error", save.error == null);
        Save.Info in = Save.info(dir.child("w")); ok("the name is kept", in != null && in.name.equals("کوردستان") && in.seed == 77); Save sv = new Save(dir.child("w")); World v = new World(this, sv, 77); v.view = 3; ok("loads", sv.loadWorld(v)); settle(v); int items2 = 0; for (Stack q : v.player.inv) if (q != null) items2 += q.n; ok("the bag is kept", items == items2 && items > 0); ok("blocks are kept", v.get(X + 7, Y, Z + 7) == BL_GOLD); ok("chests are kept", v.tiles.size() == w.tiles.size()); ok("the horse is kept", v.mobs.size() == 1 && v.mobs.get(0).saddled); ok("time is kept", Math.abs(v.time - w.time) < .1);
        // a long run far away must not break anything
        v.player.creative = v.player.flying = true; v.player.moveF = 1; v.player.sprinting = true; v.player.y = 110; long t0 = System.nanoTime(); for (int i = 0; i < 1500; i++) { v.update(.05f); drain(v); v.removed.clear(); if (i % 5 == 0) Thread.sleep(4); } System.out.printf("1500 steps %.0f ms, chunks %d, mobs %d%n", (System.nanoTime() - t0) / 1e6, v.chunks.size(), v.mobs.size()); ok("old land is let go", v.chunks.size() < 160); v.close(); sv.close(); dir.deleteDirectory();
    }
}
