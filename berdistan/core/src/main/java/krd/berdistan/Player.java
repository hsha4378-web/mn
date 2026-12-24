package krd.berdistan;

import static krd.berdistan.Blocks.*;

/** The player: moving, digging, building, fighting, eating. */
public final class Player extends Entity {
    public static final int HOTBAR = 8, SLOTS = 32;
    public final Stack[] inv = new Stack[SLOTS];
    public Stack armor;
    public int sel;
    public boolean creative, flying, sprinting, sneaking, jumpHeld, breaking, invChanged;
    public float moveF, moveS, hp = 20, food = 20, air = 12, hurtTime, swing, poison, walk, walkAmt, bow = -1, fishing = -1, eat, sleep, fov;
    public double spawnX, spawnY, spawnZ;
    public Mob riding, foe;
    public World.Hit target; public Mob aim;
    public float digProgress; private int dx, dy, dz; private float digCool, digSound, exhaustion, regen, starve, fallFrom, stepDist, burn;
    public double bobX, bobY, bobZ; // fishing float

    public Player(World w) { world = w; this.w = .6f; h = 1.8f; }
    public boolean isDead() { return hp <= 0; }
    public float eye() { return sneaking && riding == null ? 1.45f : 1.62f; }
    public int held() { return inv[sel] == null ? 0 : inv[sel].id; }
    public double lookX() { return Math.sin(yaw) * Math.cos(pitch); }
    public double lookY() { return Math.sin(pitch); }
    public double lookZ() { return Math.cos(yaw) * Math.cos(pitch); }

    @Override public void update(float dt) {
        age += dt; hurtTime = Math.max(0, hurtTime - dt); swing = Math.max(0, swing - dt * 3.6f); digCool -= dt;
        if (isDead()) { vx = vz = 0; return; }
        if (sleep > 0) { sleep -= dt; if (sleep <= 0) { double day = Math.floor(world.time / World.DAY); world.time = (day + (world.time / World.DAY - day > .5 ? 1 : 0)) * World.DAY + World.DAY * .27; world.rainGoal = 0; world.host.message("بەیانی باش!"); } return; }
        if (riding != null) {
            if (riding.dead) dismount(); else {
                riding.ridden = true; x = riding.x; z = riding.z; y = riding.y + (riding.type == Mob.RAFT ? .3 : 1.15) - .45; vx = vy = vz = 0; fallFrom = (float) y; onGround = true; inWater = false;
            }
        } else walk(dt);
        needs(dt);
        aimAt();
        dig(dt);
        if (fishing >= 0) fish(dt);
        if (foe != null && foe.dead) foe = null;
        int id = held();
        if (bow >= 0) { if (id != Items.BOW) bow = -1; else bow = Math.min(1, bow + dt * 1.1f); }
    }
    private void walk(float dt) {
        if (flying && !creative) flying = false;
        float len = (float) Math.sqrt(moveF * moveF + moveS * moveS), f = moveF, s = moveS; if (len > 1) { f /= len; s /= len; }
        if (moveF < .3f || food < 5 && !creative || sneaking) sprinting = false;
        float sp = flying ? sprinting ? 22 : 11 : sneaking ? 1.5f : sprinting ? 6.3f : 4.4f;
        int in = world.get(x, y + .4, z), feet = world.get(x, y + .1, z);
        boolean ladder = in == LADDERB || feet == LADDERB;
        if (inWater) sp *= .55f; if (inLava) sp *= .35f;
        float tx = (float) (Math.sin(yaw) * f - Math.cos(yaw) * s) * sp, tz = (float) (Math.cos(yaw) * f + Math.sin(yaw) * s) * sp;
        float k = flying ? 7 : inWater ? 6 : onGround ? world.get(x, y - .2, z) == ICE ? 1.6f : 14 : 3.4f;
        k = Math.min(1, k * dt);
        double ox = x, oy = y, oz = z;
        vx += (tx - vx) * k; vz += (tz - vz) * k;
        if (flying) { float ty = jumpHeld ? 9 : sneaking ? -9 : 0; vy += (ty - vy) * Math.min(1, 9 * dt); }
        else if (ladder) { vy = jumpHeld || hitWall && f > .2f ? 3 : sneaking ? 0 : Math.max(vy - 20 * dt, -2.6f); fallFrom = (float) y; }
        else if (inWater || inLava) { vy += ((jumpHeld ? 13 : -7) - vy * 2.2f) * dt; if (jumpHeld && hitWall) vy = 5.6f; fallFrom = (float) y; }
        else { vy = Math.max(vy - 26 * dt, -52); if (jumpHeld && onGround) { vy = 8.35f; exhaustion += sprinting ? .16f : .05f; onGround = false; } }
        boolean was = onGround, wet = inWater;
        if (sneaking && onGround && !flying) edge(dt);
        float vyb = vy;
        move(dt);
        if (inWater && !wet && vyb < -4) { world.host.sound("splash", x, y, z, .6f, 1); world.host.puff(x, y + .4, z, 0xbfe6f2, 14, 2.4f, .16f); }
        if (y < -30) hurt(50, null);
        if (!onGround) fallFrom = was ? (float) oy : Math.max(fallFrom, (float) y); else {
            float fall = fallFrom - (float) y; fallFrom = (float) y;
            if (!was && fall > 3.4f && !creative && !inWater) { hurt(fall - 3, null); world.host.sound("thud", x, y, z, .8f, .8f); }
            if (flying && !jumpHeld && sneaking) flying = false;
        }
        double md = Math.sqrt((x - ox) * (x - ox) + (z - oz) * (z - oz));
        walkAmt += ((onGround ? Math.min(1, (float) md / dt / 4.4f) : 0) - walkAmt) * Math.min(1, 10 * dt); walk += md * 2.2f;
        if (!creative) exhaustion += md * (sprinting ? .05f : inWater ? .02f : .006f);
        if (onGround || ladder) { stepDist += md; if (stepDist > (sprinting ? 2.4f : 1.9f)) { stepDist = 0; int g = world.get(x, y - .2, z); if (g != 0) world.host.sound("step" + Blocks.get(g).sound, x, y, z, sneaking ? .1f : .3f, .9f + world.rnd.nextFloat() * .2f); } }
    }
    /** Sneaking keeps the player from stepping off an edge. */
    private void edge(float dt) {
        for (int i = 0; i < 2; i++) {
            double nx = x + (i == 0 ? vx * dt : 0), nz = z + (i == 1 ? vz * dt : 0); boolean ok = false;
            for (int k = 0; k < 4; k++) ok |= solid(world.get(nx + (k & 1) * .5 - .25, y - .6, nz + (k >> 1) * .5 - .25));
            if (!ok) { if (i == 0) vx = 0; else vz = 0; }
        }
    }
    private void needs(float dt) {
        if (creative) { hp = 20; food = 20; air = 12; poison = 0; return; }
        exhaustion += dt * .004f;
        if (exhaustion > 4) { exhaustion -= 4; if (world.difficulty > 0) food = Math.max(0, food - 1); }
        regen += dt; if (regen > (food > 17 ? 2.5f : 5)) { regen = 0; if (hp < 20 && food > 13 || world.difficulty == 0) { hp = Math.min(20, hp + 1); exhaustion += .7f; } }
        if (food <= 0) { starve += dt; if (starve > 4) { starve = 0; if (hp > 1) hurtRaw(1); } }
        if (poison > 0) { float b = poison; poison -= dt; if ((int) b != (int) poison && hp > 1.5f) hurtRaw(1); }
        if (world.get(x, y + eye(), z) == WATER) { air -= dt; if (air < 0) { air = 1; hurtRaw(2); } } else air = Math.min(12, air + dt * 6);
        burn += dt; if (inLava && burn > .5f) { burn = 0; hurt(4, null); world.host.sound("fizz", x, y, z, .5f, 1.3f); }
        int head = world.get(x, y + eye(), z); if (opaque(head) && head != BEDROCK && burn > .5f && riding == null) { burn = 0; hurtRaw(1); }
    }
    private void hurtRaw(float d) { hp -= d; hurtTime = .4f; world.host.sound("hurt", x, y, z, .8f, 1); if (hp <= 0) die(); }
    public void hurt(float d, Entity by) {
        if (creative || isDead() || hurtTime > .1f && by != null || d <= 0) return;
        if (armor != null && by != null) { d *= 1 - Items.get(armor.id).armor * .065f; if (++armor.dmg >= Items.get(armor.id).durability) { armor = null; world.host.sound("snap", x, y, z, .8f, .8f); } }
        sleep = 0;
        if (by != null) { double ax = x - by.x, az = z - by.z, l = Math.max(.1, Math.sqrt(ax * ax + az * az)); vx += ax / l * 7; vz += az / l * 7; vy = Math.max(vy, 4.2f); if (by instanceof Mob) foe = (Mob) by; }
        world.host.shake(.25f); hurtRaw(d);
    }
    private void die() {
        hp = 0; dismount(); breaking = false; fishing = -1; bow = -1;
        for (int i = 0; i < SLOTS; i++) if (inv[i] != null) { world.drops.add(new Drop(world, x, y + .5, z, inv[i])); inv[i] = null; }
        if (armor != null) { world.drops.add(new Drop(world, x, y + .5, z, armor)); armor = null; }
    }
    public void respawn() { hp = 20; food = 20; air = 12; poison = 0; x = spawnX; y = spawnY; z = spawnZ; vx = vy = vz = 0; fallFrom = (float) y; foe = null; for (Mob m : world.mobs) m.angry = false; }
    public void settle() { fallFrom = (float) y; }

    // ---------- looking and digging ----------
    private void aimAt() {
        double ex = x, ey = y + eye(), ez = z, a = lookX(), b = lookY(), c = lookZ(), reach = creative ? 6 : 4.8;
        target = world.ray(ex, ey, ez, a, b, c, reach, held() == Items.BUCKET);
        double best = target == null ? Math.min(reach, 4) : Math.min(4, target.dist); aim = null;
        for (Mob m : world.mobs) if (m != riding) { double t = m.hit(ex, ey, ez, a, b, c, .08); if (t >= 0 && t < best) { best = t; aim = m; } }
        if (aim != null) target = null;
    }
    public float digTime(int id) {
        Block b = Blocks.get(id); if (b.hardness < 0) return -1;
        Items.Item t = Items.get(held()); float sp = 1; boolean right = !b.needsTool;
        if (t != null && t.tool == b.tool && b.tool != T_NONE) { sp = t.speed; right |= t.tier >= b.tier; }
        if (t != null && t.id == Items.SHEARS && (isLeaf(id) || b.sound == S_CLOTH)) sp = 5;
        if (inWater && !onGround) sp *= .4f;
        return b.hardness * (right ? 1.4f : 4) / sp;
    }
    private boolean canHarvest(int id) { Block b = Blocks.get(id); if (!b.needsTool) return true; Items.Item t = Items.get(held()); return t != null && t.tool == b.tool && t.tier >= b.tier; }
    private void dig(float dt) {
        if (!breaking || target == null) { digProgress = 0; if (breaking && aim != null && swing < .1f) attack(); return; }
        if (target.x != dx || target.y != dy || target.z != dz) { digProgress = 0; dx = target.x; dy = target.y; dz = target.z; }
        if (digCool > 0) return;
        if (swing < .25f) swing = 1;
        float t = digTime(target.id);
        if (t < 0) return;
        digSound -= dt; if (digSound <= 0) { digSound = .24f; world.host.sound("hit" + Blocks.get(target.id).sound, dx, dy, dz, .4f, .9f + world.rnd.nextFloat() * .2f); world.host.burst(ox(), oy(), oz(), target.id, 2, 1.2f); }
        digProgress += creative ? 1 : dt / Math.max(.03f, t);
        if (digProgress >= 1) {
            digProgress = 0; digCool = creative ? .22f : .1f;
            boolean item = !creative && canHarvest(target.id);
            if (held() == Items.SHEARS && isLeaf(target.id) && !creative) { world.drop(dx, dy, dz, new Stack(target.id, 1)); item = false; }
            float hard = Blocks.get(target.id).hardness;
            world.breakBlock(dx, dy, dz, item); exhaustion += .03f; if (hard > .1f) wear(1);
        }
    }
    private double ox() { return target.x + .5 + (target.face == 0 ? -.55 : target.face == 1 ? .55 : 0); }
    private double oy() { return target.y + .5 + (target.face == 2 ? -.55 : target.face == 3 ? .55 : 0); }
    private double oz() { return target.z + .5 + (target.face == 4 ? -.55 : target.face == 5 ? .55 : 0); }
    public void wear(int n) {
        Stack s = inv[sel]; if (creative || s == null) return; Items.Item i = Items.get(s.id); if (i == null || i.durability == 0) return;
        s.dmg += n; if (s.dmg >= i.durability) { inv[sel] = null; world.host.sound("snap", x, y, z, .8f, 1); }
    }
    public void attack() {
        swing = 1; if (aim == null) return;
        Items.Item i = Items.get(held()); float d = i == null ? 1 : i.damage;
        boolean crit = vy < -1 && !onGround; if (crit) { d *= 1.5f; world.host.puff(aim.x, aim.y + aim.h * .7, aim.z, 0xfff0a0, 8, 2, .12f); }
        if (aim.hurtTime <= .25f) { aim.hurt(creative ? d * 3 : d, this, sprinting ? 9 : 5.5f); world.host.sound("thud", aim.x, aim.y, aim.z, .7f, 1); wear(1); exhaustion += .1f; }
    }
    private void use1() { if (creative) return; Stack s = inv[sel]; if (s != null && --s.n <= 0) inv[sel] = null; }
    private void give(int id, int n) { int left = Stack.add(inv, id, n, 0); if (left > 0) world.drops.add(new Drop(world, x + lookX(), y + 1.2, z + lookZ(), new Stack(id, left))); }

    // ---------- using things ----------
    /** The "place / use" action. */
    public void use() {
        if (isDead() || sleep > 0) return;
        int id = held();
        if (aim != null && useMob(aim, id)) { swing = 1; return; }
        if (target != null && !sneaking && useBlock(target)) { swing = 1; return; }
        if (id == 0) return;
        Items.Item it = Items.get(id);
        if (it != null && useItem(it)) { swing = 1; return; }
        if (id < 256 && target != null) { if (place(id)) { use1(); swing = 1; } }
    }
    private boolean useMob(Mob m, int id) {
        World w = world;
        if (m.type == Mob.RAFT) { mount(m); return true; }
        if (m.villager()) { w.host.openStation(3, 0); return true; }
        if (m.type == Mob.HORSE && m.saddled) { mount(m); return true; }
        if (m.type == Mob.HORSE && id == Items.SADDLE && m.baby <= 0) { use1(); m.saddled = m.tamed = m.persistent = true; w.host.sound("horse", m.x, m.y, m.z, .8f, 1); w.host.message("ئەسپەکە ئێستا هی تۆیە. دەستی لێ بدە بۆ سواربوون"); return true; }
        if (m.type == Mob.DOG && m.tamed && !m.likes(id)) { m.sitting = !m.sitting; w.host.message(m.sitting ? "سەگەکە دانیشت" : "سەگەکە دوات دەکەوێت"); return true; }
        if (m.type == Mob.DOG && m.likes(id)) { use1(); m.hp = m.maxHp; if (!m.tamed) { m.tamed = m.persistent = true; w.host.message("سەگی شوان بوو بە هاوڕێت"); } w.host.puff(m.x, m.y + .8, m.z, 0xff6c8a, 8, 1.4f, .18f); w.host.sound("dog", m.x, m.y, m.z, .8f, 1.1f); return true; }
        if (m.type == Mob.SHEEP && id == Items.SHEARS && m.sheared <= 0 && m.baby <= 0) { m.sheared = 200; w.drops.add(new Drop(w, m.x, m.y + 1, m.z, new Stack(WOOL_WHITE, 2 + w.rnd.nextInt(2)))); wear(1); w.host.sound("snip", m.x, m.y, m.z, .8f, 1); return true; }
        if (m.type == Mob.GOAT && id == Items.BUCKET && m.baby <= 0) { use1(); give(Items.BUCKET_MILK, 1); w.host.sound("splash", m.x, m.y, m.z, .4f, 1.6f); return true; }
        if (m.likes(id) && m.love <= 0 && m.baby <= 0) { use1(); m.love = 25; m.persistent = true; w.host.puff(m.x, m.y + 1, m.z, 0xff6c8a, 6, 1.2f, .18f); w.host.sound("eat", m.x, m.y, m.z, .6f, 1.1f); return true; }
        return false;
    }
    public void mount(Mob m) { riding = m; m.ridden = true; flying = false; sneaking = false; world.host.message("دوگمەی دابەزین بکە بۆ دابەزین"); }
    public void dismount() {
        if (riding == null) return; Mob m = riding; riding = null; m.ridden = false;
        y = m.y + m.h + .05; settle();
        for (int i = 0; i < 8; i++) { double a = yaw + 1.57 + i * .785, nx = m.x + Math.sin(a) * 1.4, nz = m.z + Math.cos(a) * 1.4; if (!solid(world.get(nx, m.y + .5, nz)) && !solid(world.get(nx, m.y + 1.5, nz)) && solid(world.get(nx, m.y - .4, nz))) { x = nx; z = nz; y = m.y + .2; break; } }
    }
    private boolean useBlock(World.Hit t) {
        int m = world.meta(t.x, t.y, t.z);
        switch (t.id) {
            case DOORB: { boolean top = (m & 8) != 0; world.set(t.x, t.y, t.z, DOORB, m ^ 4); int o = top ? -1 : 1; if (world.get(t.x, t.y + o, t.z) == DOORB) world.set(t.x, t.y + o, t.z, DOORB, world.meta(t.x, t.y + o, t.z) ^ 4); world.host.sound("door", t.x, t.y, t.z, .7f, 1); return true; }
            case LEVERB: world.set(t.x, t.y, t.z, LEVERB, m ^ 8); world.host.sound("click", t.x, t.y, t.z, .7f, 1); return true;
            case BENCH: world.host.openStation(1, World.key(t.x, t.y, t.z)); return true;
            case OVEN: case OVEN_ON: case CHESTB: world.tile(t.x, t.y, t.z); world.host.openStation(2, World.key(t.x, t.y, t.z)); world.host.sound("chest", t.x, t.y, t.z, .6f, 1); return true;
            case BEDB:
                spawnX = t.x + .5; spawnY = t.y + .7; spawnZ = t.z + .5;
                if (world.daylight() > .5f) { world.host.message("شوێنی گەڕانەوەت دانرا. تەنها لە شەودا دەتوانیت بخەویت"); return true; }
                for (Mob e : world.mobs) if (e.hostile() && e.dist2(this) < 100) { world.host.message("ناتوانیت بخەویت، دوژمن نزیکە"); return true; }
                sleep = 3; return true;
            case KEG: if (held() == Items.LIGHTER) { world.light(t.x, t.y, t.z); wear(1); return true; } return false;
            case POMEGRANATE: if (held() == POMEGRANATE) return false; if (m == 0) { world.set(t.x, t.y, t.z, POMEGRANATE, 1); give(Items.POMEG, 1 + world.rnd.nextInt(2)); world.host.sound("pop", t.x, t.y, t.z, .6f, 1); } else world.host.message("هێشتا هەناری پێوە نییە"); return true;
            default: return false;
        }
    }
    private boolean useItem(Items.Item it) {
        World w = world; World.Hit t = target;
        if (it.food > 0) { if (food < 20 || creative) { food = Math.min(20, food + it.food); use1(); w.host.sound("eat", x, y, z, .8f, 1); return true; } w.host.message("تێریت"); return true; }
        if (it.tool == HOE && t != null && (t.id == GRASS || t.id == DIRT) && w.get(t.x, t.y + 1, t.z) == 0) { w.set(t.x, t.y, t.z, FARMLAND); w.host.sound("dig2", t.x, t.y, t.z, .7f, 1); wear(1); return true; }
        if (it.armor > 0) { Stack old = armor; armor = inv[sel]; inv[sel] = old; w.host.sound("click", x, y, z, .7f, .7f); return true; }
        int nx = 0, ny = 0, nz = 0; boolean free = false;
        if (t != null) { boolean rep = Blocks.get(t.id).replaceable; nx = t.x + (rep ? 0 : t.face == 0 ? -1 : t.face == 1 ? 1 : 0); ny = t.y + (rep ? 0 : t.face == 2 ? -1 : t.face == 3 ? 1 : 0); nz = t.z + (rep ? 0 : t.face == 4 ? -1 : t.face == 5 ? 1 : 0); free = Blocks.get(w.get(nx, ny, nz)).replaceable; }
        switch (it.id) {
            case Items.SEEDS: if (t != null && t.id == FARMLAND && w.get(t.x, t.y + 1, t.z) == 0) { w.set(t.x, t.y + 1, t.z, WHEATB); use1(); w.host.sound("dig2", t.x, t.y, t.z, .5f, 1.3f); return true; } return false;
            case Items.BUCKET: if (t != null && liquid(t.id)) { w.set(t.x, t.y, t.z, 0); use1(); give(t.id == WATER ? Items.BUCKET_WATER : Items.BUCKET_LAVA, 1); w.host.sound("splash", t.x, t.y, t.z, .7f, 1.2f); return true; } return false;
            case Items.BUCKET_WATER: case Items.BUCKET_LAVA: if (free) { w.set(nx, ny, nz, it.id == Items.BUCKET_WATER ? WATER : LAVA); if (!creative) inv[sel] = new Stack(Items.BUCKET, 1); w.host.sound("splash", nx, ny, nz, .7f, .9f); return true; } return false;
            case Items.BUCKET_MILK: food = Math.min(20, food + 2); poison = 0; if (!creative) inv[sel] = new Stack(Items.BUCKET, 1); w.host.sound("eat", x, y, z, .7f, 1.2f); return true;
            case Items.BONE: if (t != null) { // bone meal
                boolean ok = false;
                if (t.id == WHEATB && w.meta(t.x, t.y, t.z) < 3) { w.set(t.x, t.y, t.z, WHEATB, w.meta(t.x, t.y, t.z) + 1); ok = true; } else if (t.id == SAP_OAK || t.id == SAP_POP || t.id == SAP_PINE) ok = w.growTree(t.x, t.y, t.z); else if (t.id == POMEGRANATE) { w.set(t.x, t.y, t.z, POMEGRANATE, 0); ok = true; }
                if (ok) { use1(); w.host.puff(t.x + .5, t.y + .5, t.z + .5, 0x8ae060, 10, 1.2f, .12f); return true; } } return false;
            case Items.RAFT: { World.Hit q = w.ray(x, y + eye(), z, lookX(), lookY(), lookZ(), 5, true); if (q == null) return false; Mob m = new Mob(w, Mob.RAFT, q.x + .5, q.y + (liquid(q.id) ? .7 : 1), q.z + .5); m.yaw = yaw; w.mobs.add(m); use1(); w.host.sound("splash", m.x, m.y, m.z, .6f, .9f); return true; }
            case Items.BOW: if (creative || Stack.count(inv, Items.ARROW) > 0) { if (bow < 0) bow = 0; } else w.host.message("تیرت نییە"); return false;
            case Items.ROD: cast(); return true;
            case Items.LIGHTER: return false;
            default: return false;
        }
    }
    /** Letting go of the use button shoots the drawn bow. */
    public void release() {
        if (bow < 0) return; float p = bow; bow = -1;
        if (p < .15f || held() != Items.BOW) return;
        if (!creative) { if (Stack.count(inv, Items.ARROW) == 0) return; Stack.take(inv, Items.ARROW, 1); wear(1); }
        float v = 10 + 32 * p;
        world.shots.add(new Shot(this, x + lookX() * .4, y + eye() - .1, z + lookZ() * .4, (float) lookX() * v, (float) lookY() * v, (float) lookZ() * v, 2 + 7 * p, false));
        world.host.sound("bow", x, y, z, .8f, .8f + p * .4f);
    }
    private float bite;
    private void cast() {
        if (fishing >= 0) { boolean got = bite > 0; fishing = -1; if (got) { int q = world.rnd.nextInt(20); give(q < 16 ? Items.FISH : q < 18 ? Items.LEATHER : q < 19 ? Items.COIN : Items.TURQUOISE, 1); world.host.sound("splash", x, y, z, .7f, 1.2f); world.host.message(q < 16 ? "ماسییەکت گرت!" : "شتێکی تر هاتەوە سەر قولابەکەت"); wear(1); } return; }
        World.Hit q = world.ray(x, y + eye(), z, lookX(), lookY(), lookZ(), 14, true);
        if (q == null || q.id != WATER) { world.host.message("قولابەکە بەرەو ئاو بگرە"); return; }
        fishing = 3 + world.rnd.nextFloat() * 8; bite = 0; bobX = q.x + .5; bobY = q.y + .9; bobZ = q.z + .5; world.host.sound("splash", bobX, bobY, bobZ, .4f, 1.5f);
    }
    private void fish(float dt) {
        if (held() != Items.ROD || (bobX - x) * (bobX - x) + (bobZ - z) * (bobZ - z) > 400) { fishing = -1; return; }
        if (bite > 0) { bite -= dt; if (bite <= 0) { fishing = 3 + world.rnd.nextFloat() * 8; } return; }
        fishing -= dt; if (fishing <= 0) { fishing = 1; bite = 1.6f; world.host.sound("splash", bobX, bobY, bobZ, .8f, 1); world.host.puff(bobX, bobY, bobZ, 0xbfe6f2, 14, 1.8f, .14f); world.host.message("ماسی گرتی! ئێستا دایبگرە"); }
    }
    public boolean biting() { return bite > 0; }

    private boolean place(int id) {
        World w = world; World.Hit t = target; Block b = Blocks.get(id);
        boolean rep = Blocks.get(t.id).replaceable && !liquid(t.id);
        int m = 0, dir = Math.floorMod(Math.round(yaw / 1.5708f), 4); // 0 = looking +z, 1 = +x, 2 = -z, 3 = -x
        int look = dir == 0 ? 2 : dir == 1 ? 1 : dir == 2 ? 0 : 3, back = look + 2 & 3; // as 0=-z 1=+x 2=+z 3=-x
        double hy = y + eye() + lookY() * t.dist - t.y;
        if (b.shape == SLAB && t.id == id && ((w.meta(t.x, t.y, t.z) & 4) == 0 && t.face == 3 || (w.meta(t.x, t.y, t.z) & 4) != 0 && t.face == 2)) { int full = id == SLAB_WOOD ? PLANK_OAK : id == SLAB_STONE ? STONEBRICK : MUDBRICK; if (!free(t.x, t.y, t.z, full)) return false; w.set(t.x, t.y, t.z, full); w.host.sound("dig" + b.sound, t.x, t.y, t.z, .7f, 1); return true; }
        int px = t.x + (rep ? 0 : t.face == 0 ? -1 : t.face == 1 ? 1 : 0), py = t.y + (rep ? 0 : t.face == 2 ? -1 : t.face == 3 ? 1 : 0), pz = t.z + (rep ? 0 : t.face == 4 ? -1 : t.face == 5 ? 1 : 0);
        int there = w.get(px, py, pz);
        if (py < 1 || py >= Chunk.H || !Blocks.get(there).replaceable || w.chunk(px >> 4, pz >> 4) == null) return false;
        switch (b.shape) {
            case SLAB: case STAIRS: m = b.shape == STAIRS ? look : 0; if (t.face == 2 || t.face != 3 && !rep && hy > .5) m |= 4; break;
            case DOOR: if (!solid(w.get(px, py - 1, pz)) || !Blocks.get(w.get(px, py + 1, pz)).replaceable) return false; m = back; break;
            case CHEST: m = back; break;
            case BED: m = look; break;
            case LADDER: if (t.face == 2 || t.face == 3) return false; m = t.face == 0 ? 1 : t.face == 1 ? 3 : t.face == 4 ? 2 : 0; if (!solid(t.id)) return false; break;
            case LEAVES: m = 1; break; // placed leaves do not wither
            default: if (id == OVEN) m = back;
        }
        if ((b.shape == CROSS || b.shape == FLAT || b.shape == TORCH || b.shape == LEVER) && !w.support(id, w.get(px, py - 1, pz))) { w.host.message("پێویستی بە زەویی گونجاو هەیە"); return false; }
        if (b.solid && !free(px, py, pz, id)) return false;
        if (b.shape == DOOR) w.setDoor(px, py, pz, id, m); else w.set(px, py, pz, id, m);
        w.host.sound("dig" + b.sound, px, py, pz, .7f, .85f + w.rnd.nextFloat() * .15f);
        return true;
    }
    private boolean free(int bx, int by, int bz, int id) {
        if (hits(this, bx, by, bz)) return false;
        for (Mob m : world.mobs) if (hits(m, bx, by, bz)) return false;
        return true;
    }
    private static boolean hits(Entity e, int bx, int by, int bz) { double r = e.w / 2 - .01; return e.x + r > bx && e.x - r < bx + 1 && e.z + r > bz && e.z - r < bz + 1 && e.y + e.h > by && e.y + .01 < by + 1; }

    /** Blocks and items can be thrown out of the bag. */
    public void toss(Stack s) { Drop d = new Drop(world, x + lookX() * .6, y + 1.3, z + lookZ() * .6, s); d.vx = (float) lookX() * 5; d.vz = (float) lookZ() * 5; d.vy = 2; d.wait = 1.6f; world.drops.add(d); }
}
