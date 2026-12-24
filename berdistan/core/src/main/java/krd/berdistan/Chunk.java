package krd.berdistan;

/** A 16x128x16 column of the world. Index = (y*16+z)*16+x. */
public final class Chunk {
    public static final int H = 128;
    public final int cx, cz;
    public final byte[] blocks = new byte[16 * 16 * H], meta = new byte[16 * 16 * H];
    /** Biome of each column and its grass tint (0 dry .. 150 lush .. 255 cold). */
    public final byte[] biome = new byte[256], tint = new byte[256];
    /** High 4 bits sky light, low 4 bits block light; written by the mesher. */
    public volatile byte[] light;
    public volatile boolean ready;
    public boolean modified, dirty = true, meshing, urgent;

    // GPU side, owned by the renderer
    public int vao, vbo, nOpaque, nCutout, nWater, minY, maxY;
    public float appear;

    public Chunk(int cx, int cz) { this.cx = cx; this.cz = cz; }
    public static int idx(int x, int y, int z) { return (y << 4 | z) << 4 | x; }
    public static long key(int cx, int cz) { return (long) cx << 32 | cz & 0xffffffffL; }
}
