package krd.berdistan;

import java.util.ArrayList;
import java.util.List;
import static krd.berdistan.Blocks.*;
import static krd.berdistan.Items.*;

/** What can be made by hand, at the work bench, in the oven, and by trading with villagers. */
public final class Recipes {
    /** Stands for any planks / any log / any wool in a recipe. */
    public static final int ANY_PLANK = -1, ANY_LOG = -2, ANY_WOOL = -3;
    public static final int HAND = 0, STATION_BENCH = 1, TRADE = 2;

    public static final class Recipe {
        public int out, count, station;
        public int[] in; // item, count, item, count ...
    }

    public static final List<Recipe> ALL = new ArrayList<>();

    private static void r(int st, int out, int n, int... in) {
        Recipe r = new Recipe();
        r.station = st; r.out = out; r.count = n; r.in = in;
        ALL.add(r);
    }

    static {
        r(HAND, PLANK_OAK, 4, LOG_OAK, 1); r(HAND, PLANK_POP, 4, LOG_POP, 1); r(HAND, PLANK_PINE, 4, LOG_PINE, 1);
        r(HAND, STICK, 4, ANY_PLANK, 2); r(HAND, BENCH, 1, ANY_PLANK, 4);
        r(HAND, TORCHB, 4, STICK, 1, COAL, 1);
        r(HAND, NAAN_CHEESE, 1, BREAD, 1, YOGURT, 1); r(HAND, YOGURT, 3, BUCKET_MILK, 1); r(HAND, STEW, 1, MUSHROOM, 2, SAGE, 1);
        r(HAND, HAY, 1, WHEAT, 9); r(HAND, WHEAT, 9, HAY, 1); r(HAND, STRING, 3, ANY_WOOL, 1); r(HAND, FLINT, 1, GRAVEL, 3);

        int[] mat = {ANY_PLANK, COBBLE, COPPER, IRON, TURQUOISE}, cost = {3, 3, 1, 2, 2};
        for (int t = 0; t < 5; t++) for (int k = 0; k < 5; k++) r(STATION_BENCH, toolId(t, k), 1, mat[t], cost[k], STICK, k == SWORD ? 1 : 2);
        int[] am = {LEATHER, COPPER, IRON, TURQUOISE};
        for (int i = 0; i < 4; i++) r(STATION_BENCH, ARMOR_LEATHER + i, 1, am[i], 8, STRING, 2);
        r(STATION_BENCH, OVEN, 1, COBBLE, 8); r(STATION_BENCH, CHESTB, 1, ANY_PLANK, 8); r(STATION_BENCH, BEDB, 1, ANY_WOOL, 3, ANY_PLANK, 3);
        r(STATION_BENCH, DOORB, 2, ANY_PLANK, 6); r(STATION_BENCH, IRONDOOR, 2, IRON, 6); r(STATION_BENCH, LADDERB, 6, STICK, 7); r(STATION_BENCH, FENCEB, 4, ANY_PLANK, 4, STICK, 2);
        r(STATION_BENCH, LANTERNB, 1, IRON, 1, TORCHB, 1, GLASS, 1); r(STATION_BENCH, BUCKET, 1, IRON, 3); r(STATION_BENCH, SHEARS, 1, IRON, 2);
        r(STATION_BENCH, BOW, 1, STICK, 3, STRING, 3); r(STATION_BENCH, ARROW, 6, STICK, 1, FLINT, 1, FEATHER, 1); r(STATION_BENCH, LIGHTER, 1, IRON, 1, FLINT, 1);
        r(STATION_BENCH, ROD, 1, STICK, 3, STRING, 2); r(STATION_BENCH, SADDLE, 1, LEATHER, 5, STRING, 2, IRON, 1); r(STATION_BENCH, RAFT, 1, ANY_LOG, 5, LEATHER, 1);
        r(STATION_BENCH, SLAB_WOOD, 6, ANY_PLANK, 3); r(STATION_BENCH, SLAB_STONE, 6, STONEBRICK, 3); r(STATION_BENCH, SLAB_BRICK, 6, MUDBRICK, 3);
        r(STATION_BENCH, STAIR_WOOD, 4, ANY_PLANK, 6); r(STATION_BENCH, STAIR_STONE, 4, STONEBRICK, 6); r(STATION_BENCH, STAIR_BRICK, 4, MUDBRICK, 6);
        r(STATION_BENCH, STONEBRICK, 4, STONE, 4); r(STATION_BENCH, SMOOTH, 4, LIMESTONE, 4); r(STATION_BENCH, MUDBRICK, 4, CLAY, 2, WHEAT, 1); r(STATION_BENCH, MUDBRICK, 2, CLAY, 2, SAND, 1);
        r(STATION_BENCH, PLASTER, 4, LIMESTONE, 2, SAND, 2); r(STATION_BENCH, TILE, 6, REDBRICK, 6, TURQUOISE, 1); r(STATION_BENCH, MOSSY, 1, COBBLE, 1, TALLGRASS, 1);
        r(STATION_BENCH, WOOL_RED, 2, WOOL_WHITE, 2, POPPY, 1); r(STATION_BENCH, WOOL_YELLOW, 2, WOOL_WHITE, 2, NERGIZ, 1); r(STATION_BENCH, WOOL_GREEN, 2, WOOL_WHITE, 2, SAGE, 1);
        r(STATION_BENCH, WOOL_BLUE, 2, WOOL_WHITE, 2, BLUEBELL, 1); r(STATION_BENCH, WOOL_BLACK, 2, WOOL_WHITE, 2, COAL, 1);
        r(STATION_BENCH, KILIM, 4, WOOL_RED, 1, WOOL_WHITE, 1, STRING, 2); r(STATION_BENCH, KILIM_BLOCK, 2, WOOL_RED, 1, WOOL_WHITE, 1);
        r(STATION_BENCH, KEG, 1, POWDER, 4, ANY_PLANK, 2); r(STATION_BENCH, WIRE, 8, COPPER, 1); r(STATION_BENCH, LEVERB, 1, STICK, 1, COBBLE, 1); r(STATION_BENCH, LAMP, 1, GLASS, 2, COPPER, 1, CRYSTAL, 1);
        r(STATION_BENCH, BL_COPPER, 1, COPPER, 9); r(STATION_BENCH, BL_IRON, 1, IRON, 9); r(STATION_BENCH, BL_GOLD, 1, GOLD, 9); r(STATION_BENCH, BL_TURQ, 1, TURQUOISE, 9);
        r(STATION_BENCH, COPPER, 9, BL_COPPER, 1); r(STATION_BENCH, IRON, 9, BL_IRON, 1); r(STATION_BENCH, GOLD, 9, BL_GOLD, 1); r(STATION_BENCH, TURQUOISE, 9, BL_TURQ, 1);
        r(STATION_BENCH, COIN, 4, GOLD, 1);

        r(TRADE, COIN, 1, WHEAT, 12); r(TRADE, COIN, 1, POMEG, 8); r(TRADE, COIN, 1, LEATHER, 4); r(TRADE, COIN, 2, SILVER, 1); r(TRADE, COIN, 1, WOOL_WHITE, 6); r(TRADE, COIN, 1, FISH, 5);
        r(TRADE, COIN, 24, DIV_HEART, 1);
        r(TRADE, BREAD, 5, COIN, 1); r(TRADE, KEBAB, 3, COIN, 1); r(TRADE, ARROW, 12, COIN, 1); r(TRADE, SAP_POP, 2, COIN, 1); r(TRADE, KILIM, 4, COIN, 1); r(TRADE, TILE, 8, COIN, 1);
        r(TRADE, SADDLE, 1, COIN, 6); r(TRADE, BUCKET, 1, COIN, 3); r(TRADE, LANTERNB, 2, COIN, 2); r(TRADE, TURQUOISE, 1, COIN, 9); r(TRADE, toolId(3, SWORD), 1, COIN, 8);
    }

    /** Result of cooking or smelting, 0 if the oven does nothing with it. */
    public static int smelt(int id) {
        switch (id) {
            case RAW_COPPER: case ORE_COPPER: return COPPER;
            case RAW_IRON: case ORE_IRON: return IRON;
            case RAW_SILVER: case ORE_SILVER: return SILVER;
            case RAW_GOLD: case ORE_GOLD: return GOLD;
            case SAND: return GLASS;
            case COBBLE: return STONE;
            case CLAY: return REDBRICK;
            case WHEAT: return BREAD;
            case MEAT: return KEBAB;
            case FISH: return FISH_COOKED;
            case LOG_OAK: case LOG_POP: case LOG_PINE: return COAL;
            default: return 0;
        }
    }

    public static boolean matches(int want, int id) {
        if (want >= 0) return want == id;
        if (want == ANY_PLANK) return id == PLANK_OAK || id == PLANK_POP || id == PLANK_PINE;
        if (want == ANY_LOG) return isLog(id);
        return id >= WOOL_WHITE && id <= WOOL_BLACK;
    }
    /** The item shown for an ingredient. */
    public static int show(int want) { return want >= 0 ? want : want == ANY_PLANK ? PLANK_OAK : want == ANY_LOG ? LOG_OAK : WOOL_WHITE; }

    private Recipes() {}
}
