package krd.berdistan;

/** Anything that moves: position is the middle of the feet. */
public abstract class Entity {
    public World world;
    public double x, y, z;
    public float vx, vy, vz, w = .6f, h = 1.8f, yaw, pitch;
    public boolean onGround, inWater, inLava, hitWall, dead;
    public float stepHeight = .55f, age;
    private static final float[] BOX = new float[60];

    public abstract void update(float dt);

    public double dist2(Entity e) { double a = e.x - x, b = e.y - y, c = e.z - z; return a * a + b * b + c * c; }

    /** Moves with collisions, one axis after the other. */
    protected void move(float dt) {
        double dx = vx * dt, dy = vy * dt, dz = vz * dt;
        int n = (int) Math.ceil(Math.max(Math.abs(dx), Math.max(Math.abs(dy), Math.abs(dz))) / .4);
        n = Math.max(1, Math.min(n, 40));
        dx /= n; dy /= n; dz /= n;
        boolean ground = false;
        hitWall = false;
        for (int i = 0; i < n; i++) {
            double my = clip(1, dy); y += my;
            if (my != dy) { if (dy < 0) ground = true; dy = 0; vy = 0; }
            double ox = x, oz = z, mx = clip(0, dx); x += mx;
            double mz = clip(2, dz); z += mz;
            if ((mx != dx || mz != dz) && (onGround || ground || inWater) && stepHeight > 0) { // step onto slabs and stairs
                double sx = x, sy = y, sz = z; x = ox; z = oz;
                double up = clip(1, stepHeight); y += up;
                double ax = clip(0, dx); x += ax; double az = clip(2, dz); z += az;
                double down = clip(1, -up); y += down;
                if (ax * ax + az * az <= mx * mx + mz * mz + 1e-6) { x = sx; y = sy; z = sz; } else { mx = ax; mz = az; }
            }
            if (mx != dx) { dx = 0; vx = 0; hitWall = true; }
            if (mz != dz) { dz = 0; vz = 0; hitWall = true; }
        }
        onGround = ground;
        int f = world.get(x, y + h * .35, z), g = world.get(x, y + .1, z);
        inWater = f == Blocks.WATER || g == Blocks.WATER; inLava = f == Blocks.LAVA || g == Blocks.LAVA;
    }

    /** How far the box can go along an axis before it touches something. */
    private double clip(int axis, double d) {
        if (d == 0) return 0;
        double r = w / 2, x0 = x - r, x1 = x + r, y0 = y, y1 = y + h, z0 = z - r, z1 = z + r;
        double ax0 = x0, ax1 = x1, ay0 = y0, ay1 = y1, az0 = z0, az1 = z1;
        if (axis == 0) { if (d < 0) ax0 += d; else ax1 += d; } else if (axis == 1) { if (d < 0) ay0 += d; else ay1 += d; } else if (d < 0) az0 += d; else az1 += d;
        final double e = 1e-7;
        for (int by = fl(ay0 - .5); by <= fl(ay1); by++) for (int bz = fl(az0); bz <= fl(az1); bz++) for (int bx = fl(ax0); bx <= fl(ax1); bx++) {
            int id = world.getSolid(bx, by, bz);
            if (!Blocks.solid(id)) continue;
            int n = world.boxes(bx, by, bz, id, BOX);
            for (int k = 0; k < n; k++) {
                int o = k * 6;
                double cx0 = bx + BOX[o] / 16, cy0 = by + BOX[o + 1] / 16, cz0 = bz + BOX[o + 2] / 16, cx1 = bx + BOX[o + 3] / 16, cy1 = by + (id == Blocks.FENCEB ? 1.4 : BOX[o + 4] / 16), cz1 = bz + BOX[o + 5] / 16;
                boolean ox = x1 > cx0 + e && x0 < cx1 - e, oy = y1 > cy0 + e && y0 < cy1 - e, oz = z1 > cz0 + e && z0 < cz1 - e;
                if (axis == 0 && oy && oz) { if (d > 0 && cx0 >= x1 - e) d = Math.min(d, Math.max(0, cx0 - x1)); else if (d < 0 && cx1 <= x0 + e) d = Math.max(d, Math.min(0, cx1 - x0)); }
                else if (axis == 1 && ox && oz) { if (d > 0 && cy0 >= y1 - e) d = Math.min(d, Math.max(0, cy0 - y1)); else if (d < 0 && cy1 <= y0 + e) d = Math.max(d, Math.min(0, cy1 - y0)); }
                else if (axis == 2 && ox && oy) { if (d > 0 && cz0 >= z1 - e) d = Math.min(d, Math.max(0, cz0 - z1)); else if (d < 0 && cz1 <= z0 + e) d = Math.max(d, Math.min(0, cz1 - z0)); }
            }
        }
        return d;
    }
    public static int fl(double v) { return (int) Math.floor(v); }

    /** Distance along a ray to this box, or -1. */
    public double hit(double ox, double oy, double oz, double dx, double dy, double dz, double grow) {
        double r = w / 2 + grow, t0 = 0, t1 = 1e9;
        double[] o = {ox, oy, oz}, d = {dx, dy, dz}, lo = {x - r, y - grow, z - r}, hi = {x + r, y + h + grow, z + r};
        for (int i = 0; i < 3; i++) {
            if (Math.abs(d[i]) < 1e-9) { if (o[i] < lo[i] || o[i] > hi[i]) return -1; continue; }
            double a = (lo[i] - o[i]) / d[i], b = (hi[i] - o[i]) / d[i];
            t0 = Math.max(t0, Math.min(a, b)); t1 = Math.min(t1, Math.max(a, b));
        }
        return t0 <= t1 ? t0 : -1;
    }
}
