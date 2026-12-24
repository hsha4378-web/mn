package krd.berdistan;

/** An arrow, or a rock thrown by a div. */
public final class Shot extends Entity {
    public final Entity owner; public final boolean rock; final float damage;
    public boolean stuck;
    public Shot(Entity owner, double x, double y, double z, float vx, float vy, float vz, float damage, boolean rock) {
        world = owner.world; this.owner = owner; this.x = x; this.y = y; this.z = z; this.vx = vx; this.vy = vy; this.vz = vz; this.damage = damage; this.rock = rock;
        w = h = .1f;
    }
    @Override public void update(float dt) {
        age += dt;
        if (age > (stuck ? 40 : 12)) dead = true;
        if (stuck) { if (!rock && age > 1 && dist2(world.player) < 2.5) { if (Stack.add(world.player.inv, Items.ARROW, 1, 0) == 0) { dead = true; world.host.sound("pop", x, y, z, .5f, 1.2f); } } return; }
        vy -= (rock ? 13 : 9) * dt;
        float sp = (float) Math.sqrt(vx * vx + vy * vy + vz * vz);
        double len = sp * dt, dx = vx / sp, dy = vy / sp, dz = vz / sp;
        yaw = (float) Math.atan2(vx, vz); pitch = (float) Math.asin(dy);
        World.Hit hit = world.ray(x, y, z, dx, dy, dz, len, false);
        double best = hit == null ? len : hit.dist;
        Entity target = null;
        for (Mob m : world.mobs) if (m != owner && !m.dead) { double t = m.hit(x, y, z, dx, dy, dz, .15); if (t >= 0 && t < best) { best = t; target = m; } }
        if (owner != world.player && !world.player.isDead()) { double t = world.player.hit(x, y, z, dx, dy, dz, .1); if (t >= 0 && t < best) { best = t; target = world.player; } }
        x += dx * best; y += dy * best; z += dz * best;
        if (target != null) {
            if (target instanceof Mob) ((Mob) target).hurt(damage, owner, 5); else world.player.hurt(damage, owner);
            dead = true; if (rock) smash(); else world.host.sound("thud", x, y, z, .6f, 1.4f);
        } else if (hit != null) { if (rock) { dead = true; smash(); } else { stuck = true; age = 0; world.host.sound("thud", x, y, z, .5f, 1.6f); } }
    }
    private void smash() { world.host.burst(x, y, z, Blocks.SLATE, 18, 4); world.host.sound("boom", x, y, z, .4f, 1.6f); }
}
