package krd.berdistan;

import java.util.ArrayList;
import java.util.List;

/** The block table: every block's name, textures, shape and behaviour. */
public final class Blocks {
    public static final int CUBE = 0, CROSS = 1, LIQUID = 2, TORCH = 3, SLAB = 4, STAIRS = 5, FENCE = 6, DOOR = 7,
            LADDER = 8, BED = 9, FLAT = 10, CROP = 11, LEAVES = 12, CHEST = 13, LEVER = 14, FARM = 15, NONE = 16, LANTERN = 17;
    /** Tool kinds; the same numbers are used in Items. */
    public static final int T_NONE = -1, PICK = 0, AXE = 1, SHOVEL = 2, SWORD = 3, HOE = 4;
    /** Sound materials. */
    public static final int S_STONE = 0, S_WOOD = 1, S_GRASS = 2, S_SAND = 3, S_CLOTH = 4, S_GLASS = 5;

    public static final class Block {
        public int id, shape, tool = T_NONE, tier, light, sound, drop, dropCount = 1;
        public String name;
        public int top, bottom, side, front;      // texture layers
        public float hardness;
        public boolean solid = true, opaque = true, tinted, sways, replaceable, needsTool, flammable, hidden;

        Block shape(int s) { shape = s; if (s != CUBE) opaque = false; return this; }
        Block tool(int t) { tool = t; return this; }
        Block needs(int t, int minTier) { tool = t; tier = minTier; needsTool = true; return this; }
        Block light(int l) { light = l; return this; }
        Block sound(int s) { sound = s; return this; }
        Block drop(int d) { drop = d; return this; }
        Block drop(int d, int n) { drop = d; dropCount = n; return this; }
        Block pass() { solid = false; opaque = false; return this; }
        Block clear() { opaque = false; return this; }
        Block tint() { tinted = true; return this; }
        Block sway() { sways = true; return this; }
        Block replace() { replaceable = true; return this; }
        Block hide() { hidden = true; return this; }
        Block front(String t) { front = Tex.id(t); return this; }
    }

    public static final Block[] ALL = new Block[256];
    public static final List<Block> LIST = new ArrayList<>();

    private static Block add(int id, String name, float hard, String... tex) {
        Block b = new Block();
        b.id = id; b.name = name; b.hardness = hard; b.drop = id;
        b.top = tex.length > 0 ? Tex.id(tex[0]) : 0;
        b.side = tex.length > 1 ? Tex.id(tex[1]) : b.top;
        b.bottom = tex.length > 2 ? Tex.id(tex[2]) : b.top;
        b.front = b.side;
        ALL[id] = b;
        LIST.add(b);
        return b;
    }

    public static final int AIR = 0, STONE = 1, DIRT = 2, GRASS = 3, SAND = 4, GRAVEL = 5, LIMESTONE = 6, SLATE = 7, BEDROCK = 8,
            WATER = 9, LAVA = 10, SNOW = 11, SNOWGRASS = 12, ICE = 13, CLAY = 14, REDEARTH = 15,
            LOG_OAK = 16, LEAF_OAK = 17, PLANK_OAK = 18, SAP_OAK = 19, LOG_POP = 20, LEAF_POP = 21, PLANK_POP = 22, SAP_POP = 23,
            LOG_PINE = 24, LEAF_PINE = 25, PLANK_PINE = 26, SAP_PINE = 27, POMEGRANATE = 28,
            ORE_COAL = 30, ORE_COPPER = 31, ORE_IRON = 32, ORE_SILVER = 33, ORE_GOLD = 34, ORE_TURQ = 35, CRYSTAL = 36,
            BL_COPPER = 37, BL_IRON = 38, BL_GOLD = 39, BL_TURQ = 40,
            COBBLE = 45, MUDBRICK = 46, STONEBRICK = 47, SMOOTH = 48, GLASS = 49, PLASTER = 50, TILE = 51, HAY = 52, REDBRICK = 53, MOSSY = 54,
            WOOL_WHITE = 55, WOOL_RED = 56, WOOL_YELLOW = 57, WOOL_GREEN = 58, WOOL_BLUE = 59, WOOL_BLACK = 60, KILIM = 61, KILIM_BLOCK = 62,
            BENCH = 70, OVEN = 71, OVEN_ON = 72, CHESTB = 73, TORCHB = 74, LANTERNB = 75, BEDB = 76, DOORB = 77, LADDERB = 78, FENCEB = 79,
            SLAB_WOOD = 80, SLAB_STONE = 81, SLAB_BRICK = 82, STAIR_WOOD = 83, STAIR_STONE = 84, STAIR_BRICK = 85,
            KEG = 90, WIRE = 91, LEVERB = 92, LAMP = 93, LAMP_ON = 94, IRONDOOR = 95,
            TALLGRASS = 100, NERGIZ = 101, POPPY = 102, SAGE = 103, THISTLE = 104, MUSHROOM = 105, DEADBUSH = 106, WHEATB = 107, FARMLAND = 108, REED = 109, BLUEBELL = 110;

    static {
        add(AIR, "هەوا", 0).pass().replace().hide().shape = NONE;
        add(STONE, "بەرد", 1.5f, "stone").needs(PICK, 0).drop(COBBLE);
        add(DIRT, "خۆڵ", .5f, "dirt").tool(SHOVEL).sound(S_GRASS);
        add(GRASS, "چیمەن", .6f, "grass_top", "grass_side", "dirt").tool(SHOVEL).sound(S_GRASS).drop(DIRT).tint();
        add(SAND, "لم", .5f, "sand").tool(SHOVEL).sound(S_SAND);
        add(GRAVEL, "چەو", .6f, "gravel").tool(SHOVEL).sound(S_SAND);
        add(LIMESTONE, "بەردی کلس", 1.3f, "limestone").needs(PICK, 0);
        add(SLATE, "بەردە ڕەشە", 2.6f, "slate").needs(PICK, 0);
        add(BEDROCK, "بنەبەرد", -1, "bedrock").hide();
        add(WATER, "ئاو", -1, "water").shape(LIQUID).pass().replace().hide().sound(S_SAND);
        add(LAVA, "گڕکان", -1, "lava").shape(LIQUID).pass().replace().light(14).hide();
        add(SNOW, "بەفر", .3f, "snow").tool(SHOVEL).sound(S_CLOTH);
        add(SNOWGRASS, "چیمەنی بەفراوی", .6f, "snow", "snow_side", "dirt").tool(SHOVEL).sound(S_CLOTH).drop(DIRT);
        add(ICE, "سەهۆڵ", .5f, "ice").tool(PICK).sound(S_GLASS).drop(0);
        add(CLAY, "قوڕ", .6f, "clay").tool(SHOVEL).sound(S_GRASS);
        add(REDEARTH, "خاکی سوور", .7f, "redearth").tool(SHOVEL).sound(S_SAND);

        wood(LOG_OAK, "بەڕوو", "oak", SAP_OAK);
        wood(LOG_POP, "سپیندار", "pop", SAP_POP);
        wood(LOG_PINE, "کاژ", "pine", SAP_PINE);
        add(POMEGRANATE, "دەوەنی هەنار", .3f, "pomegranate").shape(CROSS).pass().sway().sound(S_GRASS);

        add(ORE_COAL, "کانزای خەڵووز", 2.2f, "ore_coal").needs(PICK, 0).drop(Items.COAL);
        add(ORE_COPPER, "کانزای مس", 2.4f, "ore_copper").needs(PICK, 1).drop(Items.RAW_COPPER, 2);
        add(ORE_IRON, "کانزای ئاسن", 2.8f, "ore_iron").needs(PICK, 1).drop(Items.RAW_IRON);
        add(ORE_SILVER, "کانزای زیو", 3f, "ore_silver").needs(PICK, 2).drop(Items.RAW_SILVER);
        add(ORE_GOLD, "کانزای زێڕ", 3f, "ore_gold").needs(PICK, 3).drop(Items.RAW_GOLD);
        add(ORE_TURQ, "کانزای پیرۆزە", 3.4f, "ore_turq").needs(PICK, 3).drop(Items.TURQUOISE);
        add(CRYSTAL, "کریستاڵی ئەشکەوت", .6f, "crystal").shape(CROSS).pass().light(11).sound(S_GLASS);
        add(BL_COPPER, "بلۆکی مس", 3, "bl_copper").needs(PICK, 1);
        add(BL_IRON, "بلۆکی ئاسن", 4, "bl_iron").needs(PICK, 1);
        add(BL_GOLD, "بلۆکی زێڕ", 3, "bl_gold").needs(PICK, 2);
        add(BL_TURQ, "بلۆکی پیرۆزە", 4, "bl_turq").needs(PICK, 3);

        add(COBBLE, "بەردەچن", 1.8f, "cobble").needs(PICK, 0);
        add(MUDBRICK, "خشتی قوڕ", 1.2f, "mudbrick").tool(PICK);
        add(STONEBRICK, "خشتی بەرد", 1.8f, "stonebrick").needs(PICK, 0);
        add(SMOOTH, "بەردی لووس", 1.8f, "smooth").needs(PICK, 0);
        add(GLASS, "شووشە", .3f, "glass").clear().sound(S_GLASS).drop(0);
        add(PLASTER, "دیواری گەچ", .9f, "plaster").tool(PICK);
        add(TILE, "کاشی شین", 1.4f, "tile").needs(PICK, 0);
        add(HAY, "باڵە کا", .5f, "hay_top", "hay").tool(AXE).sound(S_GRASS);
        add(REDBRICK, "خشتی سوور", 1.8f, "redbrick").needs(PICK, 0);
        add(MOSSY, "بەردی قەوزاوی", 1.8f, "mossy").needs(PICK, 0);
        String[] wn = {"سپی", "سوور", "زەرد", "سەوز", "شین", "ڕەش"}, wt = {"white", "red", "yellow", "green", "blue", "black"};
        for (int i = 0; i < 6; i++) add(WOOL_WHITE + i, "خوری " + wn[i], .7f, "wool_" + wt[i]).sound(S_CLOTH);
        add(KILIM, "بەڕە", .2f, "kilim").shape(FLAT).pass().sound(S_CLOTH);
        add(KILIM_BLOCK, "بلۆکی نەخشی کوردی", .8f, "kilim").sound(S_CLOTH);

        add(BENCH, "مێزی کار", 2, "bench_top", "bench_side", "plank_oak").tool(AXE).sound(S_WOOD);
        add(OVEN, "تەنوور", 2.5f, "oven_top", "oven_side", "oven_top").front("oven_front").needs(PICK, 0);
        add(OVEN_ON, "تەنوور", 2.5f, "oven_top", "oven_side", "oven_top").front("oven_front_on").needs(PICK, 0).drop(OVEN).light(13).hide();
        add(CHESTB, "سندووق", 2, "chest_top", "chest_side", "chest_top").front("chest_front").shape(CHEST).tool(AXE).sound(S_WOOD);
        add(TORCHB, "مەشخەڵ", .05f, "torch").shape(TORCH).pass().light(14).sound(S_WOOD);
        add(LANTERNB, "فانۆس", .4f, "lantern").shape(LANTERN).light(15).sound(S_GLASS);
        add(BEDB, "نوێن", .4f, "bed_top", "bed_side", "plank_oak").shape(BED).sound(S_CLOTH);
        add(DOORB, "دەرگای دار", 1.5f, "door").shape(DOOR).tool(AXE).sound(S_WOOD);
        add(LADDERB, "پەیژە", .4f, "ladder").shape(LADDER).pass().tool(AXE).sound(S_WOOD);
        add(FENCEB, "پەرژین", 1.4f, "plank_oak").shape(FENCE).tool(AXE).sound(S_WOOD);
        add(SLAB_WOOD, "نیوەبلۆکی دار", 1.4f, "plank_oak").shape(SLAB).tool(AXE).sound(S_WOOD);
        add(SLAB_STONE, "نیوەبلۆکی بەرد", 1.6f, "stonebrick").shape(SLAB).needs(PICK, 0);
        add(SLAB_BRICK, "نیوەبلۆکی قوڕ", 1.2f, "mudbrick").shape(SLAB).tool(PICK);
        add(STAIR_WOOD, "پلیکانەی دار", 1.4f, "plank_oak").shape(STAIRS).tool(AXE).sound(S_WOOD);
        add(STAIR_STONE, "پلیکانەی بەرد", 1.6f, "stonebrick").shape(STAIRS).needs(PICK, 0);
        add(STAIR_BRICK, "پلیکانەی قوڕ", 1.2f, "mudbrick").shape(STAIRS).tool(PICK);

        add(KEG, "بەرمیلی باروت", .3f, "keg_top", "keg", "keg_top").sound(S_WOOD);
        add(WIRE, "وایەری مس", .1f, "wire").shape(FLAT).pass().sound(S_SAND);
        add(LEVERB, "سویچ", .3f, "lever").shape(LEVER).pass().sound(S_WOOD);
        add(LAMP, "چرای کارەبا", .5f, "lamp").sound(S_GLASS);
        add(LAMP_ON, "چرای کارەبا", .5f, "lamp_on").sound(S_GLASS).light(15).drop(LAMP).hide();
        add(IRONDOOR, "دەرگای ئاسن", 3, "irondoor").shape(DOOR).needs(PICK, 1);

        plant(TALLGRASS, "گیا", "tallgrass").tint().replace().drop(0);
        plant(NERGIZ, "نێرگز", "nergiz");
        plant(POPPY, "گوڵاڵە سوورە", "poppy");
        plant(BLUEBELL, "گوڵی شین", "bluebell");
        plant(SAGE, "جاتره", "sage").name = "جاترە";
        plant(THISTLE, "کەنگر", "thistle");
        plant(MUSHROOM, "قارچک", "mushroom").light(3);
        plant(DEADBUSH, "دەوەنی وشک", "deadbush").replace().drop(Items.STICK);
        plant(REED, "قامیش", "reed");
        plant(WHEATB, "گەنم", "wheat0").shape(CROP).drop(Items.SEEDS).hide();
        add(FARMLAND, "زەوی کێڵراو", .6f, "farmland", "dirt", "dirt").shape(FARM).tool(SHOVEL).sound(S_GRASS).drop(DIRT).hide();
    }

    private static Block plant(int id, String name, String tex) {
        return add(id, name, 0.02f, tex).shape(CROSS).pass().sway().sound(S_GRASS);
    }

    /** Log, leaves, planks and sapling of one kind of tree, with ids in a row. */
    private static void wood(int id, String name, String t, int sapling) {
        add(id, "قەدی " + name, 1.8f, "log_" + t + "_top", "log_" + t).tool(AXE).sound(S_WOOD);
        add(id + 1, "گەڵای " + name, .25f, "leaf_" + t).shape(LEAVES).sound(S_GRASS).drop(0).tint().sway();
        add(id + 2, "تەختەی " + name, 1.6f, "plank_" + t).tool(AXE).sound(S_WOOD);
        plant(sapling, "نەمامی " + name, "sap_" + t);
    }

    public static Block get(int id) { Block b = ALL[id & 255]; return b == null ? ALL[0] : b; }
    public static boolean opaque(int id) { Block b = ALL[id & 255]; return b != null && b.opaque; }
    public static boolean solid(int id) { Block b = ALL[id & 255]; return b != null && b.solid; }
    public static boolean liquid(int id) { return id == WATER || id == LAVA; }
    public static boolean isLog(int id) { return id == LOG_OAK || id == LOG_POP || id == LOG_PINE; }
    public static boolean isLeaf(int id) { return id == LEAF_OAK || id == LEAF_POP || id == LEAF_PINE; }
    public static boolean soil(int id) { return id == DIRT || id == GRASS || id == SNOWGRASS || id == FARMLAND || id == REDEARTH || id == CLAY; }

    /**
     * Boxes (in 1/16 block: x0,y0,z0,x1,y1,z1) that make up a block. Used for drawing, collision and picking alike.
     * nb = same-shape connections for fences (bits -x,+x,-z,+z).
     */
    public static int boxes(Block b, int meta, int nb, float[] o) {
        int d = meta & 3;
        switch (b.shape) {
            case SLAB: return (meta & 4) != 0 ? box(o, 0, 0, 8, 0, 16, 16, 16) : box(o, 0, 0, 0, 0, 16, 8, 16);
            case STAIRS: {
                boolean up = (meta & 4) != 0;
                int n = up ? box(o, 0, 0, 8, 0, 16, 16, 16) : box(o, 0, 0, 0, 0, 16, 8, 16);
                int y0 = up ? 0 : 8, y1 = y0 + 8;
                if (d == 0) return box(o, n, 0, y0, 0, 16, y1, 8);
                if (d == 1) return box(o, n, 8, y0, 0, 16, y1, 16);
                if (d == 2) return box(o, n, 0, y0, 8, 16, y1, 16);
                return box(o, n, 0, y0, 0, 8, y1, 16);
            }
            case FENCE: {
                int n = box(o, 0, 6, 0, 6, 10, 16, 10);
                if ((nb & 1) != 0) { n = box(o, n, 0, 5, 7, 6, 8, 9); n = box(o, n, 0, 11, 7, 6, 14, 9); }
                if ((nb & 2) != 0) { n = box(o, n, 10, 5, 7, 16, 8, 9); n = box(o, n, 10, 11, 7, 16, 14, 9); }
                if ((nb & 4) != 0) { n = box(o, n, 7, 5, 0, 9, 8, 6); n = box(o, n, 7, 11, 0, 9, 14, 6); }
                if ((nb & 8) != 0) { n = box(o, n, 7, 5, 10, 9, 8, 16); n = box(o, n, 7, 11, 10, 9, 14, 16); }
                return n;
            }
            case DOOR: {
                if ((meta & 4) != 0) d = (d + 1) & 3; // open
                return wall(o, d, 3, 0);
            }
            case LADDER: return wall(o, d, 1, 0);
            case BED: return box(o, 0, 0, 0, 0, 16, 9, 16);
            case FLAT: return box(o, 0, 0, 0, 0, 16, 1, 16);
            case CHEST: return box(o, 0, 1, 0, 1, 15, 14, 15);
            case FARM: return box(o, 0, 0, 0, 0, 16, 15, 16);
            case TORCH: return box(o, 0, 7, 0, 7, 9, 11, 9);
            case LANTERN: { int n = box(o, 0, 4, 0, 4, 12, 10, 12); return box(o, n, 6, 10, 6, 10, 13, 10); }
            case LEVER: { int n = box(o, 0, 4, 0, 4, 12, 3, 12); return (meta & 8) != 0 ? box(o, n, 9, 3, 7, 11, 11, 9) : box(o, n, 5, 3, 7, 7, 11, 9); }
            case CROSS: case CROP: return box(o, 0, 3, 0, 3, 13, 13, 13);
            case NONE: return 0;
            default: return box(o, 0, 0, 0, 0, 16, 16, 16);
        }
    }

    /** A thin panel on the side the direction points to: 0=-z 1=+x 2=+z 3=-x. */
    private static int wall(float[] o, int d, int t, int n) {
        if (d == 0) return box(o, n, 0, 0, 0, 16, 16, t);
        if (d == 1) return box(o, n, 16 - t, 0, 0, 16, 16, 16);
        if (d == 2) return box(o, n, 0, 0, 16 - t, 16, 16, 16);
        return box(o, n, 0, 0, 0, t, 16, 16);
    }

    private static int box(float[] o, int n, float a, float b, float c, float d, float e, float f) {
        int i = n * 6;
        o[i] = a; o[i + 1] = b; o[i + 2] = c; o[i + 3] = d; o[i + 4] = e; o[i + 5] = f;
        return n + 1;
    }

    private Blocks() {}
}
