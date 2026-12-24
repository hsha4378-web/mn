package krd.berdistan;

import java.util.Random;

/** Gradient noise in two and three dimensions, about -1..1. */
public final class Noise {
    private final int[] p = new int[512];

    public Noise(long seed) {
        Random r = new Random(seed);
        int[] a = new int[256];
        for (int i = 0; i < 256; i++) a[i] = i;
        for (int i = 255; i > 0; i--) { int j = r.nextInt(i + 1), t = a[i]; a[i] = a[j]; a[j] = t; }
        for (int i = 0; i < 512; i++) p[i] = a[i & 255];
    }
    private static int floor(double v) { int i = (int) v; return v < i ? i - 1 : i; }
    private static double fade(double t) { return t * t * t * (t * (t * 6 - 15) + 10); }
    private static double g(int h, double x, double y, double z) {
        h &= 15;
        double u = h < 8 ? x : y, v = h < 4 ? y : h == 12 || h == 14 ? x : z;
        return ((h & 1) == 0 ? u : -u) + ((h & 2) == 0 ? v : -v);
    }
    private static double lerp(double t, double a, double b) { return a + t * (b - a); }

    public double get(double x, double y, double z) {
        int xi = floor(x), yi = floor(y), zi = floor(z);
        x -= xi; y -= yi; z -= zi;
        int X = xi & 255, Y = yi & 255, Z = zi & 255;
        double u = fade(x), v = fade(y), w = fade(z);
        int A = p[X] + Y, AA = p[A] + Z, AB = p[A + 1] + Z, B = p[X + 1] + Y, BA = p[B] + Z, BB = p[B + 1] + Z;
        return lerp(w, lerp(v, lerp(u, g(p[AA], x, y, z), g(p[BA], x - 1, y, z)), lerp(u, g(p[AB], x, y - 1, z), g(p[BB], x - 1, y - 1, z))),
                lerp(v, lerp(u, g(p[AA + 1], x, y, z - 1), g(p[BA + 1], x - 1, y, z - 1)), lerp(u, g(p[AB + 1], x, y - 1, z - 1), g(p[BB + 1], x - 1, y - 1, z - 1))));
    }
    public double get(double x, double z) { return get(x, 7.31, z); }
    public double fbm(double x, double z, int oct) {
        double s = 0, a = 1, n = 0;
        for (int i = 0; i < oct; i++) { s += get(x, i * 13.7 + .5, z) * a; n += a; a *= .5; x *= 2.03; z *= 2.03; }
        return s / n * 1.5;
    }
    /** Sharp mountain ridges, 0..1. */
    public double ridge(double x, double z, int oct) {
        double s = 0, a = 1, n = 0, w = 1;
        for (int i = 0; i < oct; i++) { double v = 1 - Math.abs(get(x, i * 9.1 + .5, z)) * 1.6; v = Math.max(0, v); v *= v; s += v * a * w; n += a; w = Math.min(1, v * 1.4); a *= .5; x *= 2.1; z *= 2.1; }
        return s / n;
    }
}
