package krd.berdistan.desktop;

import krd.berdistan.*;

/** What each test picture shows. */
final class Scenes {
    static int wait(String s) { return s.startsWith("far") || s.startsWith("castle") || s.startsWith("mount") ? 70 : 30; }
    private static void fly(Player p) { p.creative = p.flying = true; }
    static void setup(String s, Game g) {
        World w = g.world; Player p = w.player; w.weatherLeft = 1e9f; w.time = World.DAY * .36; int[] sp = w.gen.spawn();
        if (s.startsWith("far")) { fly(p); p.y = sp[1] + 24; p.pitch = -.3f; p.yaw = 2.2f; }
        else if (s.startsWith("village")) { p.x = sp[0] - 5; p.z = sp[2] - 5; p.y += 3; fly(p); p.pitch = -.12f; p.yaw = -2.4f; }
        else if (s.startsWith("night")) { fly(p); p.y += 5; w.time = World.DAY * .97; p.pitch = .05f; p.yaw = 2.4f; }
        else if (s.startsWith("dusk")) { fly(p); p.y += 12; w.time = World.DAY * .765; p.pitch = -.02f; p.yaw = -1.6f; }
        else if (s.startsWith("rain")) { fly(p); p.y += 6; w.rain = w.rainGoal = 1; p.pitch = -.1f; p.yaw = 1; }
        else if (s.startsWith("zoo")) { p.creative = true; for (int a = -8; a <= 8; a++) for (int b = 1; b <= 16; b++) { int x = sp[0] + a, z = sp[2] + b, y = (int) p.y; for (int k = 0; k < 9; k++) w.set(x, y + k, z, 0); w.set(x, y - 1, z, Blocks.GRASS); } p.yaw = 0; p.pitch = -.12f; w.time = World.DAY * .4;
            int[] t = {0, 1, 2, 3, 4, 5, 6, 7, 9, 10, 11}; for (int i = 0; i < t.length; i++) { Mob m = new Mob(w, t[i], sp[0] - 5 + i % 6 * 2.1, p.y, sp[2] + (i < 6 ? 6 : 10)); m.yaw = 3.5f; m.saddled = t[i] == 2; w.mobs.add(m); } Mob d = new Mob(w, Mob.DIV, sp[0] + 6.5, p.y, sp[2] + 13.5); d.yaw = 3.6f; w.mobs.add(d); w.difficulty = 0; }
        else if (s.startsWith("self")) { g.renderer.thirdPerson = true; p.yaw = 2.4f; p.pitch = -.2f; p.armor = new krd.berdistan.Stack(Items.ARMOR_IRON, 1); give(p); p.sel = 5; }
        else if (s.startsWith("cave")) { p.creative = true; p.y = 22; for (int a = -7; a <= 7; a++) for (int b = -7; b <= 9; b++) for (int k = 0; k < 6; k++) w.set(sp[0] + a, 22 + k, sp[2] + b, Math.hypot(a, b) + k * .8 < 9 ? 0 : (a * 7 + b * 5 + k & 7) == 0 ? Blocks.ORE_TURQ + (a & 1) * -1 : Blocks.SLATE); p.yaw = .3f; p.pitch = -.1f; p.settle(); w.difficulty = 0; w.set(sp[0] + 3, 22, sp[2] + 6, Blocks.CRYSTAL); w.set(sp[0] + 4, 22, sp[2] + 5, Blocks.CRYSTAL); w.set(sp[0] - 2, 22, sp[2] + 5, Blocks.TORCHB); w.set(sp[0] - 5, 21, sp[2] + 6, Blocks.LAVA); p.sel = 0; give(p); p.sel = 7; }
        else if (s.startsWith("water")) { fly(p); out: for (int d = 20; d < 600; d += 8) for (int k = 0; k < 24; k++) { int x = sp[0] + (int) (Math.cos(k * .26) * d), z = sp[2] + (int) (Math.sin(k * .26) * d); if (w.gen.height(x, z) < 43 && w.gen.height(x + 9, z + 9) < 45) { p.x = x; p.z = z; p.y = 51; break out; } } p.yaw = 1.2f; p.pitch = s.contains("Under") ? .1f : -.16f; if (s.contains("Under")) { p.y = 45; } p.settle(); w.time = World.DAY * .68; }
        else if (s.startsWith("box")) { int x = sp[0], y = (int) p.y, z = sp[2] + 2; w.set(x, y, z, Blocks.OVEN); Tile t = w.tile(x, y, z); t.slots[0] = new krd.berdistan.Stack(Items.RAW_IRON, 9); t.slots[1] = new krd.berdistan.Stack(Items.COAL, 5); give(p); g.openStation(2, World.key(x, y, z)); }
        else if (s.startsWith("trade")) { give(p); krd.berdistan.Stack.add(p.inv, Items.COIN, 12, 0); g.openStation(3, 0); }
        else if (s.startsWith("ui")) g.screen = Game.Screen.valueOf(s.substring(2));
        else if (s.startsWith("bag")) { give(p); g.openBag(1, Game.Screen.BAG); }
        else if (s.startsWith("all")) { g.openBag(0, Game.Screen.BAG); }
        else if (s.startsWith("castle") || s.startsWith("mount")) {
            fly(p); int bx = 0, bz = 0, bh = 0; WorldGen.Site c = null; double bd = 1e18;
            for (int i = -9; i <= 9; i++) for (int j = -9; j <= 9; j++) { WorldGen.Site q = w.gen.site(i, j); double d = Math.hypot(q.x - p.x, q.z - p.z); if (q.type == WorldGen.CASTLE && d < bd) { bd = d; c = q; } }
            if (s.startsWith("castle")) { p.x = c.x - 27; p.z = c.z - 30; p.y = c.y + 19; p.yaw = .72f; p.pitch = -.34f; w.difficulty = 0; }
            else { for (int x = -1500; x < 1500; x += 20) for (int z = -1500; z < 1500; z += 20) { int h = w.gen.height(x, z); if (h > bh) { bh = h; bx = x; bz = z; } } p.x = bx - 70; p.z = bz - 70; p.y = bh - 6; p.yaw = .78f; p.pitch = -.22f; }
            p.settle();
        }
    }
    static void give(Player p) { int[] l = {Blocks.LOG_OAK, Blocks.COBBLE, Items.IRON, Items.COAL, Items.STICK, Items.toolId(3, 0), Items.toolId(4, 3), Blocks.TORCHB, Items.WHEAT, Items.KEBAB, Items.TURQUOISE, Blocks.WOOL_WHITE}; for (int i : l) krd.berdistan.Stack.add(p.inv, i, Math.min(20, Items.max(i)), 0); }
    static void each(String s, Game g, int frame) { }
}
