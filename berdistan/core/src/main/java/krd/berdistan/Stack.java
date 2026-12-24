package krd.berdistan;

/** Some pieces of one item; dmg = wear of a tool. */
public final class Stack {
    public int id, n, dmg;
    public Stack(int id, int n) { this(id, n, 0); }
    public Stack(int id, int n, int dmg) { this.id = id; this.n = n; this.dmg = dmg; }
    public Stack copy() { return new Stack(id, n, dmg); }

    /** Puts s into the slots (first onto equal stacks); returns what did not fit. */
    public static int add(Stack[] slots, int id, int n, int dmg) {
        int max = Items.max(id);
        if (max > 1) for (Stack t : slots) if (n > 0 && t != null && t.id == id && t.n < max) { int k = Math.min(n, max - t.n); t.n += k; n -= k; }
        for (int i = 0; i < slots.length && n > 0; i++) if (slots[i] == null) { int k = Math.min(n, max); slots[i] = new Stack(id, k, dmg); n -= k; }
        return n;
    }
    public static int count(Stack[] slots, int want) { int c = 0; for (Stack s : slots) if (s != null && Recipes.matches(want, s.id)) c += s.n; return c; }
    public static void take(Stack[] slots, int want, int n) {
        for (int i = slots.length - 1; i >= 0 && n > 0; i--) { Stack s = slots[i]; if (s != null && Recipes.matches(want, s.id)) { int k = Math.min(n, s.n); s.n -= k; n -= k; if (s.n == 0) slots[i] = null; } }
    }
}
