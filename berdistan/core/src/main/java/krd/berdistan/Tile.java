package krd.berdistan;

/** What a chest or an oven holds. Oven slots: 0 input, 1 fuel, 2 result. */
public final class Tile {
    public final boolean oven;
    public final Stack[] slots;
    public float burn, burnMax, cook;
    public static final float COOK_TIME = 7;

    public Tile(boolean oven) { this.oven = oven; slots = new Stack[oven ? 3 : 24]; }

    /** Returns true when the fire went on or out. */
    public boolean tick(float dt) {
        boolean was = burn > 0;
        if (burn > 0) burn = Math.max(0, burn - dt);
        int out = slots[0] == null ? 0 : Recipes.smelt(slots[0].id);
        boolean can = out != 0 && (slots[2] == null || slots[2].id == out && slots[2].n < Items.max(out));
        if (can && burn <= 0 && slots[1] != null && Items.fuel(slots[1].id) > 0) {
            burn = burnMax = Items.fuel(slots[1].id);
            if (slots[1].id == Items.BUCKET_LAVA) slots[1] = new Stack(Items.BUCKET, 1); else if (--slots[1].n == 0) slots[1] = null;
        }
        if (can && burn > 0) {
            cook += dt;
            if (cook >= COOK_TIME) { cook = 0; if (slots[2] == null) slots[2] = new Stack(out, 1); else slots[2].n++; if (--slots[0].n == 0) slots[0] = null; }
        } else cook = 0;
        return was != burn > 0;
    }
}
