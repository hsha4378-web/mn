package krd.berdistan;

/** An item lying on the ground. */
public final class Drop extends Entity {
    public final Stack s;
    public float wait = .5f;
    public Drop(World wo, double x, double y, double z, Stack s) {
        world = wo; this.x = x; this.y = y; this.z = z; this.s = s; w = .28f; h = .28f; stepHeight = 0;
        vx = (wo.rnd.nextFloat() - .5f) * 2.4f; vz = (wo.rnd.nextFloat() - .5f) * 2.4f; vy = 2.6f;
    }
    @Override public void update(float dt) {
        age += dt; wait -= dt;
        Player p = world.player;
        double dx = p.x - x, dy = p.y + .7 - y, dz = p.z - z, d = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (wait <= 0 && d < 2.2 && !p.isDead()) { // drawn to the player
            float f = 9 * dt / (float) Math.max(.3, d);
            x += dx * f; y += dy * f; z += dz * f;
            if (d < .9) { int left = Stack.add(p.inv, s.id, s.n, s.dmg); if (left < s.n) { world.host.sound("pop", x, y, z, .5f, .9f + world.rnd.nextFloat() * .4f); p.invChanged = true; } s.n = left; if (left == 0) { dead = true; return; } wait = 1; }
        }
        vy -= (inWater ? -3 : 22) * dt; if (inWater) vy = Math.min(vy, 1) * .96f;
        float k = (float) Math.pow(onGround ? .0008 : .3, dt); vx *= k; vz *= k;
        move(dt);
        if (inLava || age > 300 || y < -10) dead = true;
    }
}
