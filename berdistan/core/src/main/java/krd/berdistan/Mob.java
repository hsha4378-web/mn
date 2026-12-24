package krd.berdistan;

import java.util.Random;

/** Animals, villagers, monsters and the raft. */
public final class Mob extends Entity {
    public static final int SHEEP = 0, GOAT = 1, HORSE = 2, KEW = 3, DOG = 4, WOLF = 5, SCORPION = 6, SHADE = 7, DIV = 8, MAN = 9, WOMAN = 10, RAFT = 11;
    public static final String[] NAME = {"مەڕ", "بزن", "ئەسپ", "کەو", "سەگی شوان", "گورگ", "دووپشک", "شەوە", "دێو", "گوندنشین", "گوندنشین", "کەڵەک"};
    private static final float[][] T = { // health, speed, width, height, damage
            {10, 1.5f, .9f, 1.25f, 0}, {10, 1.8f, .8f, 1.2f, 0}, {26, 2.2f, 1.2f, 1.6f, 0}, {4, 1.5f, .4f, .6f, 0}, {24, 3.2f, .7f, .9f, 4},
            {16, 3.5f, .7f, .95f, 3}, {14, 2.6f, 1, .6f, 3}, {18, 2.5f, .6f, 1.9f, 4}, {130, 2.4f, 1.6f, 3.4f, 9}, {20, 1.3f, .6f, 1.85f, 0}, {20, 1.3f, .6f, 1.85f, 0}, {8, 0, 1.4f, .4f, 0}};

    public final int type;
    public float hp, maxHp, hurtTime, walk, walkAmt, anger, cool, headYaw, baby, love, sheared, attackAnim, burnTime;
    public boolean tamed, saddled, sitting, ridden, persistent, angry;
    public long home; // the site it belongs to
    private float goalYaw, goalTime, fleeTime, voice, homeX, homeZ;
    private double farTime;
    private final Random r;

    public Mob(World wo, int type, double x, double y, double z) {
        world = wo; this.type = type; this.x = x; this.y = y; this.z = z;
        float[] t = T[type]; hp = maxHp = t[0]; w = t[2]; h = t[3];
        r = new Random(wo.rnd.nextLong()); yaw = goalYaw = r.nextFloat() * 6.28f; voice = 3 + r.nextFloat() * 15; homeX = (float) x; homeZ = (float) z;
        if (type == RAFT) persistent = true;
    }
    public boolean hostile() { return type == WOLF || type == SCORPION || type == SHADE || type == DIV; }
    public boolean villager() { return type == MAN || type == WOMAN; }
    public float scale() { return baby > 0 ? .55f : 1; }

    @Override public void update(float dt) {
        age += dt; hurtTime = Math.max(0, hurtTime - dt); cool -= dt; attackAnim = Math.max(0, attackAnim - dt * 3); fleeTime -= dt; love -= dt; sheared -= dt;
        if (baby > 0) baby -= dt;
        Player p = world.player;
        if (type == RAFT) { raft(dt); return; }
        double d2 = dist2(p);
        if (!persistent && !tamed) {
            if (d2 > 96 * 96) { dead = true; return; }
            if (d2 > 44 * 44 && home == 0) { farTime += dt; if (farTime > 25) { dead = true; return; } } else farTime = 0;
        }
        if (type == SHADE && world.daylight() > .55f && world.skyLight(x, y + 1.5, z) > 12) { burnTime += dt; if (burnTime > 1) { burnTime = 0; world.host.puff(x, y + 1, z, 0x8a6cff, 10, 1.5f, .25f); hurt(5, null, 0); } }
        if (inLava) { burnTime += dt; if (burnTime > .5f) { burnTime = 0; hurt(4, null, 0); } }
        if (ridden) { ride(dt, p); return; }

        float speed = 0, base = T[type][1];
        Entity target = null;
        if (hostile() && !p.creative && !p.isDead()) {
            double range = type == DIV ? 26 : 18;
            if (type == SCORPION && world.lightAt(x, y, z) > 9 && !angry) range = 3;
            if (type == WOLF && world.daylight() > .6f && !angry) range = 5;
            if (d2 < range * range || angry && d2 < 40 * 40) target = p;
        } else if (type == DOG && tamed && !sitting) target = p.foe != null && !p.foe.dead && p.foe.dist2(this) < 400 && p.foe != this ? p.foe : null;

        if (target != null) {
            double dx = target.x - x, dz = target.z - z, dist = Math.sqrt(dx * dx + dz * dz), reach = w / 2 + target.w / 2 + .55;
            goalYaw = (float) Math.atan2(dx, dz);
            boolean near = dist < reach && Math.abs(target.y - y) < h;
            speed = near ? 0 : base * 1.15f;
            if (near && cool <= 0) {
                cool = type == DIV ? 1.5f : 1; attackAnim = 1;
                float dmg = T[type][4] * world.damageScale(target);
                if (target instanceof Mob) ((Mob) target).hurt(dmg, this, 3); else { p.hurt(dmg, this); if (type == SCORPION) p.poison = 5; }
                if (type == DIV) { world.host.shake(.5f); world.host.sound("boom", x, y, z, .7f, 1.2f); }
            } else if (type == DIV && dist > 5 && cool <= 0 && world.sees(x, y + 2.8, z, target.x, target.y + 1.4, target.z)) {
                cool = 2.6f; attackAnim = 1;
                double ey = y + 3, dy = target.y + 1.2 - ey; float t = (float) (dist / 17);
                world.shots.add(new Shot(this, x + Math.sin(yaw), ey, z + Math.cos(yaw), (float) (dx / t), (float) (dy / t + 6.5 * t), (float) (dz / t), 6 * world.damageScale(target), true));
                world.host.sound("div", x, y, z, .8f, 1.1f);
            }
        } else if (fleeTime > 0) speed = base * 1.7f;
        else if (type == DOG && tamed && !sitting && d2 > 9) {
            goalYaw = (float) Math.atan2(p.x - x, p.z - z); speed = d2 > 60 ? 5.4f : base;
            if (d2 > 24 * 24 && p.onGround) { x = p.x; y = p.y + .1; z = p.z; }
        } else if (!hostile() && !villager() && d2 < 64 && likes(p.held())) { goalYaw = (float) Math.atan2(p.x - x, p.z - z); speed = d2 > 5 ? base : 0; }
        else if (love > 0) {
            Mob mate = null; for (Mob m : world.mobs) if (m != this && m.type == type && m.love > 0 && m.dist2(this) < 100) mate = m;
            if (mate != null) { goalYaw = (float) Math.atan2(mate.x - x, mate.z - z); speed = base; if (mate.dist2(this) < 2.4) { love = mate.love = 0; Mob b = new Mob(world, type, x, y, z); b.baby = 240; b.persistent = true; persistent = mate.persistent = true; world.born.add(b); world.host.puff(x, y + 1, z, 0xff6c8a, 12, 1.5f, .2f); } }
        } else if (!sitting) {
            goalTime -= dt;
            if (goalTime <= 0) {
                goalTime = 2 + r.nextFloat() * 5; walkGoal = r.nextInt(5) < 2;
                goalYaw = r.nextFloat() * 6.28f;
                double hx = homeX - x, hz = homeZ - z;
                if (villager() && (hx * hx + hz * hz > 120 || world.daylight() < .35f)) { goalYaw = (float) Math.atan2(hx, hz); walkGoal = hx * hx + hz * hz > 6; }
            }
            if (walkGoal) speed = base * .7f;
            if (villager() && d2 < 16) { goalYaw = (float) Math.atan2(p.x - x, p.z - z); speed = 0; }
        }
        // do not walk off cliffs or into lava when only strolling
        if (speed > 0 && target == null && fleeTime <= 0 && onGround) {
            double ax = x + Math.sin(goalYaw) * (w / 2 + .7), az = z + Math.cos(goalYaw) * (w / 2 + .7); int drop = 0;
            while (drop < 5 && !Blocks.solid(world.get(ax, y - .5 - drop, az)) && world.get(ax, y - .5 - drop, az) != Blocks.WATER) { if (world.get(ax, y - .5 - drop, az) == Blocks.LAVA) drop = 5; drop++; }
            if (drop > 3 || world.get(ax, y - .5, az) == Blocks.WATER && !inWater) { speed = 0; goalTime = Math.min(goalTime, .4f); }
        }
        float turn = wrap(goalYaw - yaw); yaw += Math.max(-6 * dt, Math.min(6 * dt, turn));
        headYaw = wrap(villager() || target != null ? (float) Math.atan2(p.x - x, p.z - z) - yaw : 0); headYaw = Math.max(-.9f, Math.min(.9f, d2 < 100 ? headYaw : 0));
        float accel = onGround || inWater || type == SHADE ? 9 : 2;
        vx += (Math.sin(yaw) * speed - vx) * Math.min(1, accel * dt); vz += (Math.cos(yaw) * speed - vz) * Math.min(1, accel * dt);
        gravity(dt);
        if (hitWall && speed > 0) { if (onGround) vy = 8.4f; else if (inWater) vy = 4; if (r.nextInt(30) == 0) goalTime = 0; }
        move(dt);
        animate(dt);
        voice -= dt;
        if (voice <= 0) { voice = 8 + r.nextFloat() * 18; String s = voiceName(); if (s != null && d2 < 900) world.host.sound(s, x, y, z, .55f, (baby > 0 ? 1.5f : 1) * (.9f + r.nextFloat() * .2f)); }
    }
    private boolean walkGoal;
    private String voiceName() { switch (type) { case SHEEP: return "sheep"; case GOAT: return "goat"; case HORSE: return "horse"; case KEW: return "kew"; case DOG: return "dog"; case WOLF: return "wolf"; case SHADE: return "shade"; case DIV: return "div"; case SCORPION: return "scorpion"; default: return null; } }
    private void gravity(float dt) {
        if (inWater || inLava) { vy += (vy < 1.6f ? 14 : -4) * dt; vy = Math.max(vy, -2); }
        else { vy -= 26 * dt; if (type == KEW || type == SHADE) vy = Math.max(vy, -2.4f); }
        if (y < -20) dead = true;
    }
    private void animate(float dt) { float s = (float) Math.sqrt(vx * vx + vz * vz); walk += s * dt * (type == KEW ? 9 : type == DIV ? 1.6f : 3.4f) / scale(); walkAmt += (Math.min(1, s / 2.4f) - walkAmt) * Math.min(1, dt * 9); }
    static float wrap(float a) { while (a > Math.PI) a -= 2 * Math.PI; while (a < -Math.PI) a += 2 * Math.PI; return a; }

    private void ride(float dt, Player p) {
        yaw += wrap(p.yaw - yaw) * Math.min(1, dt * 6); headYaw = 0;
        float f = p.moveF, s = p.moveS, sp = p.sprinting ? 10.5f : 7;
        float tx = (float) (Math.sin(p.yaw) * f - Math.cos(p.yaw) * s) * sp, tz = (float) (Math.cos(p.yaw) * f + Math.sin(p.yaw) * s) * sp;
        vx += (tx - vx) * Math.min(1, dt * 4); vz += (tz - vz) * Math.min(1, dt * 4);
        gravity(dt);
        stepHeight = 1.05f;
        if (p.jumpHeld && onGround) vy = 10.5f;
        move(dt); animate(dt);
        if (onGround && Math.abs(vx) + Math.abs(vz) > 2 && (int) (walk / 3.14f) != (int) ((walk - .2f) / 3.14f)) world.host.sound("hoof", x, y, z, .35f, .9f + r.nextFloat() * .2f);
    }
    private void raft(float dt) {
        Player p = world.player;
        boolean on = ridden;
        float tx = 0, tz = 0;
        if (on) { yaw += wrap(p.yaw - yaw) * Math.min(1, dt * 3); tx = (float) Math.sin(yaw) * p.moveF * 6.5f; tz = (float) Math.cos(yaw) * p.moveF * 6.5f; }
        boolean wet = world.get(x, y + .1, z) == Blocks.WATER, deep = world.get(x, y + .45, z) == Blocks.WATER;
        float k = wet ? 2 : 6; if (!wet) { tx *= .15f; tz *= .15f; }
        vx += (tx - vx) * Math.min(1, dt * k); vz += (tz - vz) * Math.min(1, dt * k);
        if (deep) vy += (2.2f - vy) * Math.min(1, dt * 6); else if (wet) vy *= Math.pow(.01, dt); else vy -= 20 * dt;
        move(dt);
    }

    public boolean likes(int item) {
        switch (type) { case SHEEP: case GOAT: case HORSE: return item == Items.WHEAT; case KEW: return item == Items.SEEDS; case DOG: return item == Items.MEAT || item == Items.BONE || item == Items.KEBAB; default: return false; }
    }

    public void hurt(float dmg, Entity by, float knock) {
        if (dead || hurtTime > .25f) return;
        hp -= dmg; hurtTime = .45f; fleeTime = 4; goalTime = 0; angry = true; sitting = false;
        if (by != null) {
            double dx = x - by.x, dz = z - by.z, d = Math.max(.1, Math.sqrt(dx * dx + dz * dz)), k = type == DIV ? .15 : 1;
            vx += dx / d * knock * k; vz += dz / d * knock * k; vy = Math.max(vy, (float) (4.4 * k)); goalYaw = (float) Math.atan2(dx, dz);
            if (by == world.player && type != RAFT) world.player.foe = this;
        }
        String v = voiceName(); world.host.sound(v == null ? "thud" : v, x, y, z, .8f, 1.25f);
        if (hp <= 0) die();
    }
    private void die() {
        dead = true;
        if (world.player.riding == this) world.player.dismount();
        world.host.puff(x, y + h / 2, z, type == SHADE ? 0x6c4bd0 : 0xd8d2c4, 16, 2, .3f);
        if (type == RAFT) { drop(Items.RAFT, 1); return; }
        if (baby > 0) return;
        switch (type) {
            case SHEEP: drop(Items.MEAT, 1 + r.nextInt(2)); if (sheared <= 0) drop(Blocks.WOOL_WHITE, 1); break;
            case GOAT: drop(Items.MEAT, 1 + r.nextInt(2)); drop(Items.LEATHER, r.nextInt(3)); break;
            case HORSE: drop(Items.LEATHER, 1 + r.nextInt(2)); if (saddled) drop(Items.SADDLE, 1); break;
            case KEW: drop(Items.FEATHER, 1 + r.nextInt(3)); drop(Items.MEAT, 1); break;
            case WOLF: drop(Items.BONE, 1 + r.nextInt(2)); drop(Items.LEATHER, r.nextInt(2)); break;
            case SCORPION: drop(Items.STRING, 1 + r.nextInt(3)); drop(Items.POWDER, r.nextInt(2)); break;
            case SHADE: drop(Items.POWDER, 1 + r.nextInt(3)); if (r.nextInt(5) == 0) drop(Blocks.CRYSTAL, 1); break;
            case DIV: drop(Items.DIV_HEART, 1); drop(Items.TURQUOISE, 3 + r.nextInt(4)); drop(Items.GOLD, 4); world.beaten.add(home); world.host.message("دێوی قەڵاکەت شکاند! دڵی دێوەکەت بەدەستهێنا"); world.host.sound("win", x, y, z, 1, 1); break;
            default:
        }
    }
    private void drop(int id, int n) { if (n > 0) world.drops.add(new Drop(world, x, y + .4, z, new Stack(id, n))); }
}
