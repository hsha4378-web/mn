package krd.berdistan;

import java.util.ArrayList;
import java.util.List;

/** Items that are not blocks (ids from 256). A block's item has the block's own id. */
public final class Items {
    public static final int STICK = 256, COAL = 257, RAW_COPPER = 258, RAW_IRON = 259, RAW_SILVER = 260, RAW_GOLD = 261, TURQUOISE = 262,
            COPPER = 263, IRON = 264, SILVER = 265, GOLD = 266, STRING = 267, LEATHER = 268, FEATHER = 269, POWDER = 270, COIN = 271, FLINT = 272,
            SEEDS = 273, WHEAT = 274, BREAD = 275, POMEG = 276, ACORN = 277, MEAT = 278, KEBAB = 279, FISH = 280, FISH_COOKED = 281, YOGURT = 282, STEW = 283, NAAN_CHEESE = 284,
            BUCKET = 285, BUCKET_WATER = 286, BUCKET_LAVA = 287, BUCKET_MILK = 288, SHEARS = 289, BOW = 290, ARROW = 291, LIGHTER = 292, ROD = 293,
            SADDLE = 294, RAFT = 295, ARMOR_LEATHER = 296, ARMOR_COPPER = 297, ARMOR_IRON = 298, ARMOR_TURQ = 299, DIV_HEART = 300, BONE = 301, MAP = 302;
    public static final int TOOL0 = 320; // TOOL0 + tier*5 + kind

    public static final class Item {
        public int id, icon, max = 64, food, durability, tool = -1, tier = -1, armor;
        public float damage = 1, speed = 1;
        public String name;
    }

    private static final Item[] ALL = new Item[400];
    public static final List<Item> LIST = new ArrayList<>();
    private static final String[] TIER_NAME = {"دارین", "بەردین", "مسین", "ئاسنین", "پیرۆزەیی"}, KIND_NAME = {"پاچ", "تەور", "خاکەناز", "شمشێر", "مەڕ"};
    private static final int[] TIER_DUR = {70, 150, 230, 420, 1400};
    private static final float[] TIER_SPEED = {2, 3.4f, 5, 6.6f, 9};

    private static Item add(int id, String name, String icon) {
        Item i = new Item();
        i.id = id; i.name = name; i.icon = Tex.id("i_" + icon);
        ALL[id] = i;
        LIST.add(i);
        return i;
    }
    private static void food(int id, String name, String icon, int food) { add(id, name, icon).food = food; }
    private static Item tool(int id, String name, String icon, int dur) { Item i = add(id, name, icon); i.max = 1; i.durability = dur; return i; }

    static {
        add(STICK, "دار", "stick"); add(COAL, "خەڵووز", "coal");
        add(RAW_COPPER, "مسی خاو", "raw_copper"); add(RAW_IRON, "ئاسنی خاو", "raw_iron"); add(RAW_SILVER, "زیوی خاو", "raw_silver"); add(RAW_GOLD, "زێڕی خاو", "raw_gold");
        add(TURQUOISE, "پیرۆزە", "turquoise"); add(COPPER, "شیشی مس", "ingot_copper"); add(IRON, "شیشی ئاسن", "ingot_iron");
        add(SILVER, "شیشی زیو", "ingot_silver"); add(GOLD, "شیشی زێڕ", "ingot_gold");
        add(STRING, "دەزوو", "string"); add(LEATHER, "چەرم", "leather"); add(FEATHER, "پەڕ", "feather"); add(POWDER, "باروت", "powder");
        add(COIN, "لیرەی زێڕ", "coin"); add(FLINT, "بەردەستێ", "flint"); add(BONE, "ئێسک", "bone");
        add(SEEDS, "تۆوی گەنم", "seeds"); add(WHEAT, "گەنم", "wheat");
        food(BREAD, "نانی تەنوور", "bread", 6); food(POMEG, "هەنار", "pomeg", 4); food(ACORN, "بەری بەڕوو", "acorn", 2);
        food(MEAT, "گۆشتی خاو", "meat", 2); food(KEBAB, "کەباب", "kebab", 9); food(FISH, "ماسی", "fish", 2); food(FISH_COOKED, "ماسی برژاو", "fish_cooked", 7);
        food(YOGURT, "ماست", "yogurt", 5); food(STEW, "شۆربای قارچک", "stew", 8); food(NAAN_CHEESE, "نان و ماست", "naan", 11);
        add(BUCKET, "سەتڵ", "bucket").max = 16; add(BUCKET_WATER, "سەتڵی ئاو", "bucket_water").max = 1;
        add(BUCKET_LAVA, "سەتڵی گڕکان", "bucket_lava").max = 1; add(BUCKET_MILK, "سەتڵی شیر", "bucket_milk").max = 1;
        tool(SHEARS, "مقەست", "shears", 200); tool(BOW, "کەوان", "bow", 300); add(ARROW, "تیر", "arrow"); tool(LIGHTER, "ئەستێ", "lighter", 60); tool(ROD, "قولابی ماسی", "rod", 80);
        add(SADDLE, "زینی ئەسپ", "saddle").max = 1; add(RAFT, "کەڵەک", "raft").max = 1;
        int[] ar = {3, 5, 7, 9}, ad = {120, 200, 320, 800};
        String[] an = {"چەرمین", "مسین", "ئاسنین", "پیرۆزەیی"}, at = {"leather", "copper", "iron", "turq"};
        for (int i = 0; i < 4; i++) tool(ARMOR_LEATHER + i, "زرێی " + an[i], "armor_" + at[i], ad[i]).armor = ar[i];
        add(DIV_HEART, "دڵی دێو", "div_heart");
        String[] tt = {"wood", "stone", "copper", "iron", "turq"}, kt = {"pick", "axe", "shovel", "sword", "hoe"};
        for (int t = 0; t < 5; t++) for (int k = 0; k < 5; k++) {
            Item i = tool(TOOL0 + t * 5 + k, KIND_NAME[k] + "ی " + TIER_NAME[t], kt[k] + "_" + tt[t], TIER_DUR[t]);
            i.tool = k; i.tier = t; i.speed = TIER_SPEED[t];
            i.damage = k == Blocks.SWORD ? 4 + t * 1.5f : k == Blocks.AXE ? 3 + t : 2 + t * .5f;
        }
    }

    public static int toolId(int tier, int kind) { return TOOL0 + tier * 5 + kind; }
    public static Item get(int id) { return id >= 256 && id < ALL.length ? ALL[id] : null; }
    public static boolean exists(int id) { return id > 0 && (id < 256 ? Blocks.ALL[id] != null : get(id) != null); }
    public static String name(int id) { Item i = get(id); return i != null ? i.name : Blocks.get(id).name; }
    public static int max(int id) { Item i = get(id); return i == null ? 64 : i.max; }

    /** Seconds one piece burns in the oven, 0 if it does not burn. */
    public static int fuel(int id) {
        if (id == COAL) return 64;
        if (id == BUCKET_LAVA) return 400;
        if (id == STICK) return 4;
        if (id == Blocks.HAY) return 20;
        if (id > 0 && id < 256 && Blocks.get(id).sound == Blocks.S_WOOD && id != Blocks.KEG) return 12;
        return 0;
    }

    private Items() {}
}
