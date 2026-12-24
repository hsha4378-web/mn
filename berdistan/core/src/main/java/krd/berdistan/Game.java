package krd.berdistan;

import com.badlogic.gdx.*;
import com.badlogic.gdx.files.FileHandle;
import java.util.*;
import static krd.berdistan.Blocks.*;
import static krd.berdistan.Items.*;

/** The program: screens, touch controls, and everything around a world. */
public final class Game extends ApplicationAdapter implements InputProcessor, Host {
    public enum Screen { LOADING, MENU, WORLDS, CREATE, SETTINGS, HELP, PLAY, PAUSE, BAG, BOX, TRADE, DEAD }
    public Screen screen = Screen.LOADING; private Screen back = Screen.MENU;
    private final Ui.TextRaster raster;
    public Ui ui; public Renderer renderer; public World world; public Audio audio; public Settings set;
    private Save save; private String worldName = "", worldDir = ""; private boolean demo, entering, fresh; private float enterTime, autosave;
    private int[][] pictures; private int painted;
    private static final int GOLD = 0xffe9b84a, CREAM = 0xfff6efe0, DIM = 0xffa7abb8, TEAL = 0xff2aa79f, RED = 0xffc0392b, DARK = 0xd9252b3d;

    public Game(Ui.TextRaster r) { raster = r; }

    @Override public void create() {
        set = new Settings(); Gdx.input.setInputProcessor(this); Gdx.input.setCatchKey(Input.Keys.BACK, true);
        // reading a constant of each class makes sure every picture has its number before painting starts
        Blocks.get(0); Items.get(256); try { Class.forName("krd.berdistan.Models"); Class.forName("krd.berdistan.Renderer"); Class.forName("krd.berdistan.Mesher"); } catch (ClassNotFoundException e) { throw new IllegalStateException(e); }
        pictures = new int[Tex.count()][];
    }
    /** Paints a few pictures per frame, so that the phone never thinks the app hangs. */
    private void load() {
        long end = System.nanoTime() + 40_000_000L;
        while (painted < pictures.length && System.nanoTime() < end) { pictures[painted] = Tex.paint(painted); painted++; }
        Gdx.gl.glClearColor(.07f, .08f, .13f, 1); Gdx.gl.glClear(com.badlogic.gdx.graphics.GL20.GL_COLOR_BUFFER_BIT);
        if (painted < pictures.length) return;
        ui = new Ui(raster, pictures); ui.resize(Gdx.graphics.getBackBufferWidth(), Gdx.graphics.getBackBufferHeight());
        renderer = new Renderer(pictures); pictures = null; audio = new Audio(); apply(); menu();
    }
    private boolean woke;
    /** Some phones forget everything on the graphics chip while the app is in the background; then it is all sent again. */
    private void rebuild() {
        pictures = new int[Tex.count()][]; for (int i = 0; i < pictures.length; i++) pictures[i] = Tex.paint(i);
        ui = new Ui(raster, pictures); ui.resize(Gdx.graphics.getBackBufferWidth(), Gdx.graphics.getBackBufferHeight()); boolean hide = renderer.hideHand, third = renderer.thirdPerson;
        renderer = new Renderer(pictures); renderer.hideHand = hide; renderer.thirdPerson = third; pictures = null; apply();
        if (world != null) { for (Chunk c : world.chunks.values()) { c.vao = c.vbo = 0; c.dirty = true; } world.removed.clear(); }
    }
    private void apply() { renderer.quality = set.quality; renderer.scale = set.scale / 100f; renderer.fov = set.fov; renderer.bobbing = set.bob; audio.soundVol = set.sound / 100f; audio.musicVol = set.music / 100f; if (world != null) world.view = demo ? Math.min(6, set.view) : set.view; }

    // ---------- worlds ----------
    private FileHandle saves() { return Gdx.files.local("saves"); }
    private void leave() { if (world == null) return; if (!demo) { store(); } world.close(); save.close(); for (Chunk c : world.chunks.values()) renderer.free(c); for (Chunk c : world.removed) renderer.free(c); world = null; save = null; }
    private void store() { if (world != null && !demo && !entering) save.saveWorld(world, worldName); }
    /** The living picture behind the menu. */
    public void menu() {
        leave(); demo = true; entering = true; enterTime = 0; FileHandle d = Gdx.files.local("saves/.menu"); if (d.exists()) d.deleteDirectory();
        save = new Save(d); world = new World(this, save, 6137546356583794141L); world.player.creative = true; world.player.flying = true; world.difficulty = 0; world.time = World.DAY * .73;
        int[] s = world.gen.spawn(); world.player.x = s[0] - 5; world.player.z = s[2] - 5; world.player.y = s[1] + 9; world.weatherLeft = 1e9f; apply(); screen = Screen.MENU; renderer.hideHand = true; renderer.thirdPerson = false;
    }
    public void open(String dir, String name, long seed, boolean creative, int difficulty) {
        leave(); demo = false; worldDir = dir; save = new Save(saves().child(dir)); Save.Info inf = Save.info(save.dir); if (inf != null) { seed = inf.seed; name = inf.name; } worldName = name;
        world = new World(this, save, seed); Player p = world.player; p.creative = creative; world.difficulty = difficulty; fresh = true;
        try { fresh = !save.loadWorld(world); } catch (java.io.IOException e) { world.close(); save.close(); world = null; save = null; menu(); toast("فایلی ئەم جیهانە تێکچووە"); return; }
        if (fresh) { int[] s = world.gen.spawn(); p.x = p.spawnX = s[0] + .5; p.y = p.spawnY = s[1]; p.z = p.spawnZ = s[2] + .5; p.yaw = .8f; if (!creative) { Stack.add(p.inv, BREAD, 3, 0); Stack.add(p.inv, TORCHB, 4, 0); } }
        goal = set.goal(dir); entering = true; enterTime = 0; autosave = 0; renderer.hideHand = false; renderer.thirdPerson = false; apply(); screen = Screen.PLAY; toasts.clear(); clearTouch();
    }

    // ---------- the frame ----------
    @Override public void render() {
        try {
            float dt = Math.min(.1f, Gdx.graphics.getDeltaTime());
            if (woke) { woke = false; if (renderer != null && !renderer.alive()) rebuild(); }
            if (screen == Screen.LOADING) { load(); return; }
            frame(dt);
        } catch (RuntimeException | OutOfMemoryError e) { // keep what the player built, whatever happens
            Gdx.app.error("berdistan", "crash", e); if (world != null && !demo && save != null) { try { save.saveWorld(world, worldName); save.close(); } catch (RuntimeException ignored) { } } throw e;
        }
    }
    public void frame(float dt) {
        Player p = world.player; for (Mesher.Out o; (o = world.meshed.poll()) != null; ) { if (world.chunks.get(Chunk.key(o.chunk.cx, o.chunk.cz)) == o.chunk) renderer.upload(o); else o.chunk.meshing = false; }
        for (Chunk c : world.removed) renderer.free(c); world.removed.clear();
        if (demo) { p.yaw += dt * .035f; p.pitch = -.16f; world.menu(dt); if (world.readyAround(p.x, p.z, 2)) entering = false; }
        else if (entering) {
            world.menu(0); enterTime += dt;
            if (world.readyAround(p.x, p.z, 1) && (world.readyAround(p.x, p.z, 3) || enterTime > 12)) {
                entering = false;
                if (fresh) { int x = Entity.fl(p.x), z = Entity.fl(p.z), y = Chunk.H - 2; while (y > 1 && !solid(world.get(x, y, z))) y--; p.y = p.spawnY = y + 1.02; p.settle(); toast("بەخێربێیت بۆ بەردستان"); }
            }
        } else if (screen != Screen.PAUSE && !(screen == Screen.SETTINGS || screen == Screen.HELP)) {
            controls(dt); world.update(dt); goals();
            if (p.isDead() && screen != Screen.DEAD) { screen = Screen.DEAD; clearTouch(); }
            autosave += dt; if (autosave > 45) { autosave = 0; store(); }
            if (save.error != null) { toast("پاشەکەوتکردن سەرکەوتوو نەبوو. شوێنی خاڵی کەمە"); save.error = null; }
        }
        renderer.animate(world, screen == Screen.PAUSE ? 0 : dt); renderer.render(world, dt);
        audio.update(demo || entering ? null : world, dt);
        ui.begin(); draw(dt); ui.end();
        tapped = false; scroll = 0; typed = 0;
    }

    // ---------- touch ----------
    private static final class Finger { float x, y, sx, sy, moved, time; int role; } // role: 0 none, 1 stick, 2 look, 3 dig, 4 use, 5 jump, 6 button, 7 down
    private final Finger[] fingers = new Finger[12];
    private boolean tapped; private float tapX, tapY, scroll, dragScroll; private int typed; private boolean digHeld, longDig;
    private float stickX, stickY, stickDX, stickDY;
    private float ux(int x) { return x * (Gdx.graphics.getBackBufferWidth() / (float) Math.max(1, Gdx.graphics.getWidth())) / ui.k; } private float uy(int y) { return 720 - y * (Gdx.graphics.getBackBufferHeight() / (float) Math.max(1, Gdx.graphics.getHeight())) / ui.k; }
    private void clearTouch() { Arrays.fill(fingers, null); digHeld = longDig = false; stickDX = stickDY = 0; if (world != null) { world.player.breaking = false; world.player.moveF = world.player.moveS = 0; world.player.jumpHeld = false; world.player.bow = -1; } }
    private boolean playing() { return screen == Screen.PLAY && !entering && world != null && !demo; }
    private static final float BIG = 58, MID = 42;
    private float[] button(int r) { float w = ui.w; switch (r) { case 3: return new float[]{w - 250, 118, BIG}; case 4: return new float[]{w - 112, 226, BIG}; case 5: return new float[]{w - 104, 92, BIG}; case 7: return new float[]{w - 232, 248, MID}; default: return null; } }

    @Override public boolean touchDown(int sx, int sy, int id, int b) {
        if (ui == null || id >= fingers.length) return true; Finger f = new Finger(); f.x = f.sx = ux(sx); f.y = f.sy = uy(sy); fingers[id] = f; dragScroll = 0;
        if (!playing()) return true;
        if (mouseLook) { if (b == Input.Buttons.LEFT) { f.role = 3; digHeld = true; } else { f.role = 4; use(); } return true; }
        if (hudHit(f.x, f.y) != 0) { f.role = 6; return true; }
        for (int r : new int[]{3, 4, 5, 7}) { float[] c = button(r); if (Math.hypot(f.x - c[0], f.y - c[1]) < c[2] + 8) { f.role = r; if (r == 3) digHeld = true; else if (r == 4) use(); else if (r == 7) { if (world.player.riding != null) world.player.dismount(); else world.player.sneaking = !world.player.sneaking; } else jump(); return true; } }
        if (f.x < ui.w * .38f && f.y < 470) { f.role = 1; stickX = f.x; stickY = f.y; } else f.role = 2;
        return true;
    }
    private float lastJump = -9, clock;
    private void jump() { Player p = world.player; if (p.creative && clock - lastJump < .3f && p.riding == null) { p.flying = !p.flying; p.vy = 0; } lastJump = clock; }
    private void use() { world.player.use(); }
    @Override public boolean touchDragged(int sx, int sy, int id) {
        if (ui == null || id >= fingers.length || fingers[id] == null) return true; Finger f = fingers[id]; float nx = ux(sx), ny = uy(sy), dx = nx - f.x, dy = ny - f.y; f.x = nx; f.y = ny; f.moved += Math.abs(dx) + Math.abs(dy);
        if (!playing()) { scroll += dy; dragScroll += Math.abs(dy); return true; }
        if (mouseLook) return true;
        if (f.role == 1) stick(f); else if (f.role >= 2 && f.role != 6) look(dx, dy);
        return true;
    }
    private void stick(Finger f) {
        float dx = f.x - stickX, dy = f.y - stickY, d = (float) Math.hypot(dx, dy), R = 82; if (d > R) { stickX += dx * (1 - R / d); stickY += dy * (1 - R / d); dx *= R / d; dy *= R / d; }
        stickDX = dx / R; stickDY = dy / R; if (Math.hypot(dx, dy) < 8) stickDX = stickDY = 0;
    }
    private void look(float dx, float dy) { Player p = world.player; float s = (.0016f + set.sens / 100f * .0062f) * (p.bow > 0 ? .6f : 1); p.yaw = Mob.wrap(p.yaw - dx * s); p.pitch = Math.max(-1.55f, Math.min(1.55f, p.pitch + dy * s)); }
    @Override public boolean touchUp(int sx, int sy, int id, int b) {
        if (ui == null || id >= fingers.length || fingers[id] == null) return true; Finger f = fingers[id]; fingers[id] = null; float x = ux(sx), y = uy(sy);
        if (f.role == 1) { stickDX = stickDY = 0; world.player.sprinting = false; } if (f.role == 3) digHeld = false; if (f.role == 4 && world != null) world.player.release();
        if (f.role == 2) { if (longDig) longDig = false; else if (f.time < .28f && f.moved < 16 && playing()) { Player p = world.player; if (p.aim != null && !friendly(p.aim)) p.attack(); else { use(); p.release(); } } }
        if (f.moved < 22 && (f.role == 0 || f.role == 6)) { tapped = true; tapX = x; tapY = y; if (f.role == 6 && playing()) hudTap(hudHit(x, y)); }
        return true;
    }
    @Override public boolean touchCancelled(int x, int y, int id, int b) { if (id < fingers.length && fingers[id] != null) { int r = fingers[id].role; fingers[id] = null; if (r == 1) stickDX = stickDY = 0; if (r == 3) digHeld = false; longDig = false; if (world != null) world.player.bow = -1; } return true; }
    private boolean friendly(Mob m) { int h = world.player.held(); return m.villager() || m.type == Mob.RAFT || m.tamed || m.likes(h) || m.type == Mob.SHEEP && h == SHEARS || m.type == Mob.GOAT && h == BUCKET || m.type == Mob.HORSE && h == SADDLE; }

    // keyboard and mouse, for computers and for testing
    public boolean mouseLook; private float mx = Float.NaN, my;
    @Override public boolean mouseMoved(int x, int y) { if (mouseLook && playing()) { if (!Float.isNaN(mx)) look((x - mx) * .8f, -(y - my) * .8f); mx = x; my = y; } return true; }
    @Override public boolean scrolled(float a, float b) { if (playing()) world.player.sel = Math.floorMod(world.player.sel + (b > 0 ? 1 : -1), Player.HOTBAR); else scroll += b * 40; return true; }
    @Override public boolean keyTyped(char c) { return false; }
    @Override public boolean keyUp(int k) { return true; }
    @Override public boolean keyDown(int k) {
        if (k == Input.Keys.BACK || k == Input.Keys.ESCAPE) { goBack(); return true; }
        if (playing()) { Player p = world.player; if (k >= Input.Keys.NUM_1 && k <= Input.Keys.NUM_8) p.sel = k - Input.Keys.NUM_1; if (k == Input.Keys.E) openBag(0, Screen.BAG); if (k == Input.Keys.SPACE) jump(); if (k == Input.Keys.F5) renderer.thirdPerson ^= true; if (k == Input.Keys.X) p.dismount(); if (k == Input.Keys.C) { mouseLook ^= true; Gdx.input.setCursorCatched(mouseLook); mx = Float.NaN; } }
        else if (k == Input.Keys.E && (screen == Screen.BAG || screen == Screen.BOX || screen == Screen.TRADE)) closeBag();
        return true;
    }
    private void goBack() {
        switch (screen) {
            case PLAY: if (!entering) { screen = Screen.PAUSE; clearTouch(); store(); } break; case PAUSE: screen = Screen.PLAY; break; case BAG: case BOX: case TRADE: closeBag(); break;
            case SETTINGS: set.save(); case HELP: screen = back; break; case CREATE: screen = Screen.WORLDS; break; case WORLDS: screen = Screen.MENU; confirm = null; break; case MENU: Gdx.app.exit(); break; default:
        }
    }
    private void controls(float dt) {
        clock += dt; Player p = world.player; if (screen != Screen.PLAY) { p.moveF = p.moveS = 0; p.jumpHeld = p.breaking = false; return; }
        float f = stickDY, s = stickDX; boolean jump = false; for (Finger g : fingers) if (g != null) { g.time += dt; if (g.role == 5) jump = true; if (g.role == 2 && !longDig && g.time > .32f && g.moved < 14) longDig = true; }
        if (Gdx.app.getType() == Application.ApplicationType.Desktop) { Input in = Gdx.input; if (in.isKeyPressed(Input.Keys.W)) f = 1; if (in.isKeyPressed(Input.Keys.S)) f = -1; if (in.isKeyPressed(Input.Keys.A)) s = -1; if (in.isKeyPressed(Input.Keys.D)) s = 1; jump |= in.isKeyPressed(Input.Keys.SPACE); if (in.isKeyPressed(Input.Keys.CONTROL_LEFT)) p.sprinting = true; if (mouseLook) p.sneaking = in.isKeyPressed(Input.Keys.SHIFT_LEFT); }
        if (testMove != null) { f = testMove[0]; s = testMove[1]; jump |= testMove[2] > 0; }
        p.moveF = f; p.moveS = s; if (stickDY > .93f) p.sprinting = true;
        if (set.autoJump && p.hitWall && p.onGround && !p.sneaking && f * f + s * s > .25f && p.riding == null) { double a = p.yaw - Math.atan2(s, f), ax = p.x + Math.sin(a) * .75, az = p.z + Math.cos(a) * .75; if (solid(world.get(ax, p.y + .5, az)) && !solid(world.get(ax, p.y + 1.3, az)) && !solid(world.get(ax, p.y + 2.2, az)) && world.get(ax, p.y + .5, az) != FENCEB) jump = true; }
        p.jumpHeld = jump; p.breaking = digHeld || longDig || testDig;
    }
    /** True once the player can move. */
    public boolean started() { return world != null && !entering; }
    public float[] testMove; public boolean testDig;

    // ---------- Host ----------
    @Override public void sound(String n, double x, double y, double z, float v, float p) { if (!demo) audio.play(n, x, y, z, v, p); }
    @Override public void burst(double x, double y, double z, int id, int n, float s) { renderer.burst(x, y, z, id, n, s, renderer.tintAt(world, x, z)); }
    @Override public void puff(double x, double y, double z, int rgb, int n, float s, float size) { renderer.puff(x, y, z, rgb, n, s, size); }
    @Override public void message(String t) { toast(t); }
    @Override public void shake(float a) { renderer.shake = Math.max(renderer.shake, a); if (a >= .25f && Gdx.app.getType() == Application.ApplicationType.Android) Gdx.input.vibrate((int) (40 + a * 80)); }
    @Override public void openStation(int type, long pos) { if (type == 3) { openBag(2, Screen.TRADE); } else if (type == 2) { boxPos = pos; openBag(0, Screen.BOX); } else openBag(1, Screen.BAG); }

    private static final class Toast { String s; float t; } private final List<Toast> toasts = new ArrayList<>();
    private void toast(String s) { for (Toast t : toasts) if (t.s.equals(s)) { t.t = Math.max(t.t, 2.5f); return; } Toast t = new Toast(); t.s = s; t.t = 3.6f; toasts.add(t); if (toasts.size() > 3) toasts.remove(0); }

    // ---------- goals ----------
    private int goal; private float goalCheck;
    private static final String[] GOALS = {"دار ببڕە: پەنجە لەسەر قەدی دارێک ڕابگرە", "لە جانتاکەدا مێزی کار دروست بکە", "لەسەر مێزی کار پاچێکی دارین دروست بکە", "بەرد هەڵبکەنە و پاچی بەردین دروست بکە", "تەنوورێک دروست بکە", "کانزای مس بدۆزەرەوە و لە تەنووردا بیتوێنەرەوە", "کانزای ئاسن بتوێنەرەوە بۆ شیشی ئاسن", "نوێنێک دروست بکە و لە شەودا بخەوە", "لە قووڵایی زەوی پیرۆزە بدۆزەرەوە", "قەڵایەک بدۆزەرەوە و دێوەکە ببەزێنە"};
    private void goals() {
        goalCheck += Gdx.graphics.getDeltaTime(); if (world.player.creative || goal >= GOALS.length || goalCheck < .5f) return; goalCheck = 0; Stack[] v = world.player.inv; boolean ok;
        switch (goal) { case 0: ok = Stack.count(v, Recipes.ANY_LOG) > 0; break; case 1: ok = Stack.count(v, BENCH) > 0; break; case 2: ok = Stack.count(v, toolId(0, PICK)) > 0; break; case 3: ok = Stack.count(v, toolId(1, PICK)) > 0; break; case 4: ok = Stack.count(v, OVEN) > 0; break; case 5: ok = Stack.count(v, COPPER) > 0; break; case 6: ok = Stack.count(v, IRON) > 0; break; case 7: ok = world.player.sleep > 0; break; case 8: ok = Stack.count(v, TURQUOISE) > 0; break; default: ok = Stack.count(v, DIV_HEART) > 0; }
        if (ok) { goal++; set.goal(worldDir, goal); audio.ui("win"); toast(goal >= GOALS.length ? "هەموو ئامانجەکانت تەواو کرد! تۆ پاڵەوانی بەردستانیت" : "ئامانج تەواو بوو!"); }
    }

    // ---------- widgets ----------
    private boolean hit(float x, float y, float w, float h) { if (tapped && tapX >= x && tapX <= x + w && tapY >= y && tapY <= y + h) { tapped = false; return true; } return false; }
    private boolean held(float x, float y, float w, float h) { for (Finger f : fingers) if (f != null && f.x >= x && f.x <= x + w && f.y >= y && f.y <= y + h) return true; return false; }
    private boolean btn(String s, float x, float y, float w, float h, int c) {
        boolean d = held(x, y, w, h); ui.rect(x, y - 4, w, h, 14, 0x90000000); float o = d ? -3 : 0; ui.rect(x, y + o, w, h, 14, c); ui.rect(x + 3, y + h * .5f + o, w - 6, h * .5f - 3, 12, 0x16ffffff);
        ui.text(s, x + w / 2, y + h / 2 + o, Math.min(28, h * .46f), CREAM, Ui.CENTER); boolean r = hit(x, y - 6, w, h + 10); if (r) audio.ui("click"); return r;
    }
    private void title(String s) { ui.text(s, ui.w / 2, 668, 42, GOLD, Ui.CENTER); ui.band(ui.w / 2 - 160, 628, 320, 10); }
    private boolean close() { boolean r = btn("گەڕانەوە", 28, 640, 150, 54, DARK); return r; }

    private void draw(float dt) {
        switch (screen) {
            case MENU: drawMenu(); break; case WORLDS: ui.fill(0, 0, ui.w, 720, 0x90101522); drawWorlds(); break; case CREATE: ui.fill(0, 0, ui.w, 720, 0x90101522); drawCreate(); break;
            case SETTINGS: ui.fill(0, 0, ui.w, 720, 0xa0101522); drawSettings(); break; case HELP: ui.fill(0, 0, ui.w, 720, 0xb0101522); drawHelp(); break;
            default:
                if (entering) { drawEntering(); break; } if (screen == Screen.PLAY || screen == Screen.DEAD) drawHud(dt);
                if (screen == Screen.PAUSE) drawPause(); else if (screen == Screen.BAG || screen == Screen.BOX || screen == Screen.TRADE) drawBag(); else if (screen == Screen.DEAD) drawDead();
        }
        float y = 600; for (Iterator<Toast> it = toasts.iterator(); it.hasNext(); ) { Toast t = it.next(); t.t -= dt; if (t.t <= 0) { it.remove(); continue; } ui.alpha = Math.min(1, t.t * 2); float w = ui.width(t.s, 24) + 48; ui.rect(ui.w / 2 - w / 2, y - 22, w, 44, 22, 0xc8141926); ui.text(t.s, ui.w / 2, y, 24, CREAM, Ui.CENTER); ui.alpha = 1; y -= 52; }
        if (tapped && screen != Screen.PLAY) dragScroll = 0;
    }
    private void drawMenu() {
        float c = ui.w / 2; if (entering) ui.fill(0, 0, ui.w, 720, 0xff12151f);
        ui.text("بەردستان", c, 560, 124, 0xff2a1a10, Ui.CENTER); ui.text("بەردستان", c, 566, 124, GOLD, Ui.CENTER); ui.band(c - 230, 478, 460, 14); ui.text("جیهانێکی بلۆکی لە چیاکانی کوردستان", c, 448, 27, CREAM, Ui.CENTER);
        if (btn("یاری بکە", c - 190, 330, 380, 76, TEAL)) { screen = Screen.WORLDS; page = 0; infos = null; } if (btn("ڕێکخستن", c - 190, 248, 184, 62, DARK)) { back = Screen.MENU; screen = Screen.SETTINGS; } if (btn("فێربوون", c + 6, 248, 184, 62, DARK)) { back = Screen.MENU; screen = Screen.HELP; } if (btn("دەرچوون", c - 190, 170, 380, 58, DARK)) Gdx.app.exit();
        ui.text(Ui.ku("وەشانی 1.0"), ui.w - 24, 26, 18, 0xb0ffffff, Ui.RIGHT);
    }
    private List<Object[]> infos; private String confirm;
    private void drawWorlds() {
        title("جیهانەکانت"); if (close()) { goBack(); return; }
        if (infos == null) { infos = new ArrayList<>(); if (saves().exists()) for (FileHandle f : saves().list()) if (f.isDirectory() && !f.name().startsWith(".")) { Save.Info i = Save.info(f); if (i != null) infos.add(new Object[]{f, i}); } infos.sort((a, b) -> Long.compare(((Save.Info) b[1]).played, ((Save.Info) a[1]).played)); off = 0; }
        float w = Math.min(860, ui.w - 80), x = ui.w / 2 - w / 2, top = 600, bot = 118; off = Math.max(0, Math.min(Math.max(0, infos.size() * 100 - (top - bot)), off + scroll));
        ui.clip(0, bot, ui.w, top - bot); float y = top - 92 + off;
        for (Object[] o : infos) { FileHandle f = (FileHandle) o[0]; Save.Info i = (Save.Info) o[1]; if (y > bot - 90 && y < top) {
            ui.rect(x, y, w, 88, 16, 0xd9252b3d); ui.icon(i.creative ? KILIM_BLOCK : GRASS, x + w - 84, y + 12, 64); ui.text(i.name, x + w - 100, y + 57, 30, CREAM, Ui.RIGHT); ui.text(i.creative ? "ئازاد" : "مانەوە: " + DIFF[Math.min(2, i.difficulty)], x + w - 100, y + 25, 20, DIM, Ui.RIGHT);
            boolean in = tapY > bot && tapY < top; boolean sure = f.name().equals(confirm);
            if (btn(sure ? "دڵنیایت؟" : "سڕینەوە", x + 16, y + 18, 130, 52, sure ? RED : 0xff3a4055) && in) { if (sure) { f.deleteDirectory(); set.forget(f.name()); infos = null; confirm = null; ui.unclip(); return; } confirm = f.name(); }
            if (btn("بچۆ ژوورەوە", x + 160, y + 18, 190, 52, TEAL) && in) { ui.unclip(); confirm = null; open(f.name(), i.name, i.seed, i.creative, i.difficulty); return; } } y -= 100; }
        ui.unclip(); if (infos.isEmpty()) ui.text("هێشتا هیچ جیهانێکت نییە", ui.w / 2, 380, 30, DIM, Ui.CENTER);
        if (btn("جیهانی نوێ", ui.w / 2 - 190, 30, 380, 70, 0xffb5762a)) { screen = Screen.CREATE; newName = Ui.ku("جیهانی " + (infos.size() + 1)); newSeed = ""; }
    }
    private static final String[] DIFF = {"ئارام", "ئاسایی", "قورس"}; private String newName = "", newSeed = ""; private boolean newCreative; private int newDiff = 1;
    private void drawCreate() {
        title("جیهانی نوێ"); if (close()) { goBack(); return; } float w = 720, x = ui.w / 2 - w / 2;
        ui.panel(x, 130, w, 480); ui.text("ناو", x + w - 30, 560, 26, DIM, Ui.RIGHT); if (btn(newName, x + 30, 534, w - 180, 54, 0xff3a4055)) ask("ناوی جیهان", newName, s -> { if (!s.trim().isEmpty()) newName = s.trim().substring(0, Math.min(24, s.trim().length())); });
        ui.text("تۆو", x + w - 30, 488, 26, DIM, Ui.RIGHT); if (btn(newSeed.isEmpty() ? "هەڕەمەکی" : newSeed, x + 30, 462, w - 180, 54, 0xff3a4055)) ask("تۆوی جیهان", newSeed, s -> newSeed = s.trim().substring(0, Math.min(24, s.trim().length())));
        if (btn("مانەوە", x + w / 2 + 8, 372, w / 2 - 38, 66, newCreative ? 0xff3a4055 : TEAL)) newCreative = false; if (btn("ئازاد", x + 30, 372, w / 2 - 38, 66, newCreative ? TEAL : 0xff3a4055)) newCreative = true;
        ui.text(newCreative ? "هەموو بلۆکەکان بێ سنوور، فڕین و بێ مردن" : "کەرەستە کۆبکەرەوە، بخۆ، شەڕ بکە و بمێنەرەوە", ui.w / 2, 340, 23, CREAM, Ui.CENTER);
        for (int i = 0; i < 3; i++) if (btn(DIFF[i], x + w - 30 - (i + 1) * 220 + 8, 240, 204, 60, newDiff == i ? 0xffb5762a : 0xff3a4055)) newDiff = i;
        ui.text(newDiff == 0 ? "هیچ دوژمنێک نییە" : newDiff == 1 ? "لە شەودا دوژمن دەردەکەون" : "دوژمنی زیاتر و بەهێزتر", ui.w / 2, 206, 22, DIM, Ui.CENTER);
        if (btn("دەست پێبکە", ui.w / 2 - 190, 34, 380, 74, TEAL)) { long s; if (newSeed.isEmpty()) s = WorldGen.goodSeed(new Random()); else try { s = Long.parseLong(newSeed); } catch (NumberFormatException e) { s = newSeed.hashCode() * 7919L; } open("w" + System.currentTimeMillis(), newName, s, newCreative, newDiff); }
    }
    private interface Got { void got(String s); }
    private void ask(String title, String old, Got g) { Gdx.input.getTextInput(new Input.TextInputListener() { @Override public void input(String s) { Gdx.app.postRunnable(() -> g.got(s)); } @Override public void canceled() { } }, title, old, ""); }
    private void drawSettings() {
        title("ڕێکخستن"); if (close()) { goBack(); return; } float w = Math.min(1160, ui.w - 60), x = ui.w / 2 - w / 2, cw = w / 2 - 10; int[] v = {set.view, set.quality, set.scale, set.fov, set.sens, set.sound, set.music};
        String[] n = {"دووری بینین", "کوالیتی گرافیک", "ڕوونی وێنە", "فراوانی بینین", "خێرایی سووڕان", "دەنگ", "مۆسیقا"}; int[] lo = {3, 0, 50, 55, 10, 0, 0}, hi = {14, 2, 100, 100, 100, 100, 100}, st = {1, 1, 10, 5, 10, 10, 10}; String[] q = {"نزم", "مامناوەند", "بەرز"};
        for (int i = 0; i < 7; i++) { float a = x + (i % 2 == 0 ? cw + 20 : 0), y = 520 - i / 2 * 98; ui.rect(a, y, cw, 84, 16, DARK); ui.text(n[i], a + cw - 20, y + 42, 26, CREAM, Ui.RIGHT); if (btn("+", a + 214, y + 14, 60, 56, 0xff3a4055)) v[i] = Math.min(hi[i], v[i] + st[i]); if (btn("-", a + 14, y + 14, 60, 56, 0xff3a4055)) v[i] = Math.max(lo[i], v[i] - st[i]); ui.text(i == 1 ? q[v[i]] : Ui.ku(v[i]), a + 144, y + 42, 25, GOLD, Ui.CENTER); }
        set.view = v[0]; set.quality = v[1]; set.scale = v[2]; set.fov = v[3]; set.sens = v[4]; set.sound = v[5]; set.music = v[6];
        if (toggle("بازدانی خۆکار", set.autoJump, x, 520 - 3 * 98, cw)) set.autoJump ^= true; if (toggle("جووڵەی سەر لە ڕۆیشتندا", set.bob, x + cw + 20, 520 - 4 * 98, cw)) set.bob ^= true; if (toggle("پیشاندانی FPS و شوێن", set.info, x, 520 - 4 * 98, cw)) set.info ^= true;
        ui.text("ئەگەر یارییەکە خاو بوو، کوالیتی و دووری بینین کەم بکەرەوە", ui.w / 2, 90, 22, DIM, Ui.CENTER); apply();
    }
    private boolean toggle(String s, boolean on, float x, float y, float w) { ui.rect(x, y, w, 84, 16, DARK); ui.text(s, x + w - 20, y + 42, 26, CREAM, Ui.RIGHT); ui.rect(x + 20, y + 22, 84, 40, 20, on ? TEAL : 0xff3a4055); ui.circle(x + (on ? 84 : 40), y + 42, 16, CREAM); boolean r = hit(x, y, w, 84); if (r) audio.ui("click"); return r; }
    private void drawHelp() {
        title("فێربوون"); if (close()) { goBack(); return; } String[] l = {"ڕۆیشتن: پەنجەت لە لای چەپی شاشە دابنێ و ڕایبکێشە. تا کۆتایی ڕایبکێشیت ڕادەکەیت.", "سەیرکردن: لە لای ڕاست پەنجەت بخشێنە.", "هەڵکەندن و لێدان: دوگمەی پاچ ڕابگرە، یان پەنجەت لەسەر شاشە ڕابگرە.", "دانان و بەکارهێنان: دوگمەی دەست دابگرە، یان بە خێرایی دەست لە شاشە بدە.", "دروستکردن: جانتاکە بکەرەوە. بۆ شتی زیاتر مێزی کار دابنێ و دەستی لێ بدە.", "کانزا لە تەنووردا دەتوێتەوە و گۆشتیش تێیدا دەبرژێت. خەڵووز وەک سووتەمەنی دابنێ.", "گیانەوەر: گەنم بدە بە مەڕ و بزن و ئەسپ، ئێسک بدە بە سەگ. زین لە ئەسپ ببەستە و سواری ببە.", "لە شەودا شەوە و گورگ دەردەکەون. مەشخەڵ دابنێ، چونکە لە ڕووناکیدا نایەن.", "کارەبا: سویچ بە وایەری مس ببەستەوە بە چرا، دەرگای ئاسن یان بەرمیلی باروت."};
        float y = 606, w = Math.min(1080, ui.w - 80); for (String s : l) { ui.circle(ui.w / 2 + w / 2 - 6, y - 18, 6, GOLD); y -= ui.para(s, ui.w / 2 + w / 2 - 26, y, w - 40, 24, CREAM) + 12; }
    }
    private void drawEntering() { ui.fill(0, 0, ui.w, 720, 0xff12151f); ui.text(fresh ? "جیهانەکەت دروست دەبێت" : "جیهانەکەت دەکرێتەوە", ui.w / 2, 390, 38, GOLD, Ui.CENTER); ui.band(ui.w / 2 - 180, 338, 360, 12); int n = 0; for (int a = -2; a <= 2; a++) for (int b = -2; b <= 2; b++) { Chunk c = world.chunk((Entity.fl(world.player.x) >> 4) + a, (Entity.fl(world.player.z) >> 4) + b); if (c != null && c.light != null) n++; } ui.rect(ui.w / 2 - 180, 300, 360, 14, 7, 0xff2a3044); if (n > 0) ui.rect(ui.w / 2 - 180, 300, Math.max(14, 360 * n / 25f), 14, 7, TEAL); }
    private void drawPause() {
        ui.fill(0, 0, ui.w, 720, 0x99101522); float c = ui.w / 2; ui.text(worldName, c, 600, 46, GOLD, Ui.CENTER); ui.band(c - 160, 556, 320, 10);
        if (btn("بەردەوامبوون", c - 200, 450, 400, 74, TEAL)) screen = Screen.PLAY; if (btn("ڕێکخستن", c - 200, 364, 400, 64, DARK)) { back = Screen.PAUSE; screen = Screen.SETTINGS; } if (btn("فێربوون", c - 200, 286, 400, 64, DARK)) { back = Screen.PAUSE; screen = Screen.HELP; } if (btn("پاشەکەوت و دەرچوون", c - 200, 208, 400, 64, 0xffb5762a)) { menu(); toasts.clear(); }
    }
    private void drawDead() { ui.fill(0, 0, ui.w, 720, 0xa0400c0c); ui.text("مردیت", ui.w / 2, 470, 90, CREAM, Ui.CENTER); ui.text("کەلوپەلەکانت لەو شوێنەیە کە لێی مردیت", ui.w / 2, 390, 26, CREAM, Ui.CENTER); if (btn("گەڕانەوە بۆ ژیان", ui.w / 2 - 200, 270, 400, 76, TEAL)) { world.player.respawn(); entering = true; enterTime = 0; fresh = false; screen = Screen.PLAY; toasts.clear(); } if (btn("مینیوی سەرەکی", ui.w / 2 - 200, 184, 400, 62, DARK)) { world.player.respawn(); menu(); } }

    // ---------- in play ----------
    private static final float SL = 68; private float hotX() { return ui.w / 2 - SL * Player.HOTBAR / 2 - 38; }
    /** 1..8 hotbar slots, 9 bag, 10 pause, 11 camera. */
    private int hudHit(float x, float y) { float hx = hotX(); if (y < 84 && x > hx && x < hx + SL * 8 + 78) return x < hx + SL * 8 ? 1 + (int) ((x - hx) / SL) : 9; if (y > 636) { if (x < 96) return 10; if (x < 180) return 11; } return 0; }
    private void hudTap(int b) { Player p = world.player; tapped = false; if (b >= 1 && b <= 8) p.sel = b - 1; else if (b == 9) openBag(0, Screen.BAG); else if (b == 10) goBack(); else if (b == 11) renderer.thirdPerson ^= true; }
    private void slot(Stack s, float x, float y, float z, boolean sel) {
        if (sel) ui.rect(x - 3, y - 3, z + 6, z + 6, 15, GOLD); ui.rect(x, y, z, z, 12, sel ? 0xff34405c : 0xc0303850); if (s == null) return; ui.icon(s.id, x + z * .11f, y + z * .11f, z * .78f);
        if (s.n > 1) ui.text(Ui.ku(s.n), x + z - 6, y + 14, z * .29f, CREAM, Ui.RIGHT); Items.Item i = Items.get(s.id); if (i != null && i.durability > 0 && s.dmg > 0) { float k = 1 - s.dmg / (float) i.durability; ui.rect(x + 8, y + 5, z - 16, 5, 2, 0xff101010); ui.rect(x + 8, y + 5, Math.max(5, (z - 16) * k), 5, 2, k > .5f ? 0xff5ac45a : k > .2f ? GOLD : 0xffe0523a); }
    }
    private void bar(float x, float y, float w, float v, int c, int icon, boolean right) { ui.rect(x, y, w, 20, 10, 0xb0141926); float k = Math.max(0, Math.min(1, v)); if (k > 0) { float bw = Math.max(16, (w - 4) * k); ui.rect(right ? x + w - 2 - bw : x + 2, y + 2, bw, 16, 8, c); ui.rect(right ? x + w - bw + 2 : x + 6, y + 10, Math.max(4, bw - 8), 5, 2, 0x38ffffff); } ui.icon(icon, right ? x + w - 16 : x - 18, y - 9, 36); }
    private int heldId; private float popup;
    private void drawHud(float dt) {
        Player p = world.player; float hx = hotX(), c = ui.w / 2;
        if (p.sleep > 0) ui.fill(0, 0, ui.w, 720, (int) (Math.min(1, (3 - p.sleep) / 2) * 235) << 24);
        if (!renderer.thirdPerson && screen == Screen.PLAY) { int a = p.aim != null ? 0xffff7a5a : 0xd8ffffff; ui.circle(c, 360, 3.4f, 0x90000000); ui.circle(c, 360, 2.4f, a); if (p.aim != null) ui.ring(c, 360, 14, a); if (p.bow >= 0) { ui.rect(c - 40, 322, 80, 8, 4, 0x90000000); ui.rect(c - 40, 322, Math.max(8, 80 * p.bow), 8, 4, GOLD); } if (p.digProgress > 0 && !p.creative) { ui.rect(c - 36, 336, 72, 7, 3, 0x90000000); ui.rect(c - 36, 336, Math.max(7, 72 * Math.min(1, p.digProgress)), 7, 3, CREAM); } }
        ui.rect(hx - 8, 6, SL * 8 + 90, 78, 18, 0xa0121622); for (int i = 0; i < 8; i++) slot(p.inv[i], hx + i * SL + 3, 13, SL - 6, p.sel == i);
        ui.rect(hx + SL * 8 + 8, 13, 66, 62, 12, 0xffb5762a); for (int i = 0; i < 3; i++) ui.circle(hx + SL * 8 + 25 + i * 16, 44, 5, CREAM);
        if (!p.creative) { float bw = SL * 4 - 34; bar(hx + 14, 96, bw, p.hp / 20, p.poison > 0 ? 0xff6aa336 : 0xffcf2f3c, POMEG, false); bar(hx + SL * 8 + 76 - bw - 14, 96, bw, p.food / 20, 0xffe0a53a, BREAD, true); if (p.air < 11.9f) bar(c - 90, 126, 180, p.air / 12, 0xff3a96d4, BUCKET_WATER, false); if (p.armor != null) { ui.icon(p.armor.id, hx - 52, 20, 42); } }
        int id = p.held(); if (id != heldId) { heldId = id; popup = 2; } popup -= dt; if (popup > 0 && id != 0) { ui.alpha = Math.min(1, popup * 2); ui.text(Items.name(id), c, p.air < 11.9f ? 166 : 142, 25, CREAM, Ui.CENTER); ui.alpha = 1; }
        // top row
        ui.rect(20, 644, 62, 56, 16, 0xb0141926); ui.rect(39, 658, 8, 28, 3, CREAM); ui.rect(55, 658, 8, 28, 3, CREAM); ui.rect(100, 644, 62, 56, 16, 0xb0141926); ui.circle(131, 678, 8, CREAM); ui.rect(119, 652, 24, 16, 7, CREAM);
        float dx = ui.w - 60; ui.circle(dx, 666, 34, 0xb0141926); double a = world.time / World.DAY * Math.PI * 2 - Math.PI / 2; boolean day = world.sun() > -.05; ui.circle(dx + (float) Math.cos(day ? a : a + Math.PI) * -22, 660 + (float) Math.abs(Math.sin(a)) * 22, 9, day ? 0xffffd25a : 0xffd5e0f5); ui.rect(dx - 26, 654, 52, 3, 1, 0x90ffffff);
        Chunk ch = world.chunk(Entity.fl(p.x) >> 4, Entity.fl(p.z) >> 4); if (ch != null) ui.text(WorldGen.BIOME_NAME[ch.biome[(Entity.fl(p.z) & 15) << 4 | Entity.fl(p.x) & 15]], ui.w - 106, 680, 23, CREAM, Ui.RIGHT); ui.text(Ui.ku("ڕۆژی " + (1 + (int) (world.time / World.DAY))), ui.w - 106, 652, 18, 0xffcfd3de, Ui.RIGHT);
        if (!p.creative && goal < GOALS.length && screen == Screen.PLAY) { String g = GOALS[goal]; float w = ui.width(g, 21) + 74; float gx = Math.max(180, c - w / 2); ui.rect(gx, 652, w, 44, 22, 0xa0141926); ui.circle(gx + w - 24, 674, 9, GOLD); ui.circle(gx + w - 24, 674, 4, 0xff141926); ui.text(g, gx + w - 44, 674, 21, CREAM, Ui.RIGHT); }
        if (set.info) { ui.text(Gdx.graphics.getFramesPerSecond() + " / " + renderer.drawnChunks, 24, 620, 18, 0xffb8f0c0, Ui.LEFT); ui.text(Entity.fl(p.x) + " : " + Entity.fl(p.y) + " : " + Entity.fl(p.z), 24, 596, 18, 0xffd8dce8, Ui.LEFT); }
        for (Mob m : world.mobs) if (m.type == Mob.DIV && m.angry && m.dist2(p) < 1600) { ui.text("دێوی قەڵا", c, 606, 28, 0xffffb070, Ui.CENTER); ui.rect(c - 220, 570, 440, 18, 9, 0xc0141926); ui.rect(c - 218, 572, Math.max(14, 436 * m.hp / m.maxHp), 14, 7, 0xffe0622a); break; }
        if (mouseLook || screen != Screen.PLAY) return;
        // stick and buttons
        boolean on = false; for (Finger f : fingers) on |= f != null && f.role == 1; float sx = on ? stickX : 150, sy = on ? stickY : 160; ui.circle(sx, sy, 92, on ? 0x50141926 : 0x38141926); ui.ring(sx, sy, 92, on ? 0x90ffffff : 0x50ffffff); ui.circle(sx + stickDX * 60, sy + stickDY * 60, 38, on ? 0xc8f6efe0 : 0x70f6efe0);
        round(3, digHeld, toolIcon(p)); round(4, false, -1); round(5, p.jumpHeld, -2); round(7, p.sneaking, p.riding != null ? -4 : -3);
    }
    private int toolIcon(Player p) { return p.aim != null ? toolId(3, SWORD) : toolId(3, PICK); }
    private void round(int r, boolean on, int icon) {
        float[] b = button(r); ui.circle(b[0], b[1], b[2], on ? 0xa0b5762a : 0x70141926); ui.ring(b[0], b[1], b[2], 0x80ffffff); float x = b[0], y = b[1];
        if (icon > 0) ui.icon(icon, x - 32, y - 32, 64, 0xf0ffffff); else if (icon == -1) { int id = world.player.held(); if (id != 0) ui.icon(id, x - 28, y - 28, 56, 0xf0ffffff); else { ui.rect(x - 15, y - 22, 30, 28, 9, CREAM); for (int i = 0; i < 4; i++) ui.rect(x - 15 + i * 7.8f, y, 6.4f, 24 - Math.abs(i - 1.5f) * 4, 3, CREAM); } }
        else arrow(x, y, icon == -2 ? 1 : -1, icon == -4);
    }
    private void arrow(float x, float y, int d, boolean bar) { for (int i = 0; i < 14; i++) { float w = (14 - i) * 2.4f; ui.fill(x - w / 2, y + d * (2 + i * 1.5f) - 1, w, 2, CREAM); } ui.rect(x - 6, d > 0 ? y - 20 : y - 4, 12, 24, 3, CREAM); if (bar) ui.rect(x - 20, y + 22, 40, 5, 2, CREAM); }

    // ---------- bag, making things, boxes, trade ----------
    private long boxPos; private int station, pick = -1, page; private Recipes.Recipe chosen; private float off; private List<Recipes.Recipe> list = new ArrayList<>(); private int tab;
    public void openBag(int st, Screen s) { clearTouch(); station = st; screen = s; pick = -1; chosen = null; off = 0; sort(); if (mouseLook) { mouseLook = false; Gdx.input.setCursorCatched(false); } }
    private void closeBag() { if (screen == Screen.BOX) audio.ui("chest"); screen = Screen.PLAY; clearTouch(); }
    private boolean can(Recipes.Recipe r) { for (int i = 0; i < r.in.length; i += 2) if (Stack.count(world.player.inv, r.in[i]) < r.in[i + 1]) return false; return true; }
    /** What can be made now comes first, then what is only partly there. */
    private void sort() { list.clear(); List<Recipes.Recipe> part = new ArrayList<>(), rest = new ArrayList<>(); for (Recipes.Recipe r : Recipes.ALL) { if (station == 2 ? r.station != Recipes.TRADE : r.station > station) continue; if (can(r)) list.add(r); else { boolean any = false; for (int i = 0; i < r.in.length; i += 2) any |= Stack.count(world.player.inv, r.in[i]) > 0; (any ? part : rest).add(r); } } list.addAll(part); list.addAll(rest); }

    private void drawBag() {
        ui.fill(0, 0, ui.w, 720, 0x88101522); Player p = world.player; float W = Math.min(1230, ui.w - 40), x = ui.w / 2 - W / 2, z = Math.min(66, (W * .5f - 40) / 8), lw = z * 8 + 32, rx = x + lw + 16, rw = W - lw - 16;
        if (btn("داخستن", x, 652, 140, 50, DARK)) { closeBag(); return; }
        ui.text(screen == Screen.TRADE ? "بازرگانی گوندنشین" : screen == Screen.BOX ? "" : station == 1 ? "مێزی کار" : "جانتا", ui.w / 2, 678, 34, GOLD, Ui.CENTER);
        ui.panel(x, 40, lw, 590); float gx = x + 16; if (p.invChanged) { p.invChanged = false; if (screen != Screen.BOX) sort(); }
        ui.text("کەلوپەلەکانت", x + lw - 20, 600, 24, DIM, Ui.RIGHT);
        for (int i = 0; i < Player.SLOTS; i++) { int row = i / 8; float sx = gx + i % 8 * z, sy = i < 8 ? 212 : 212 + 18 + (4 - row) * z; slot(p.inv[i], sx + 2, sy + 2, z - 4, pick == i || i < 8 && pick < 0 && i == p.sel); if (hit(sx, sy, z, z)) tapSlot(i); }
        ui.text("دەستی خێرا", x + lw - 20, 194, 18, DIM, Ui.RIGHT);
        // the worn armour, and what to do with the chosen piece
        ui.text("زرێ", gx + 32, 154, 19, DIM, Ui.CENTER); slot(p.armor, gx, 66, 66, false); if (hit(gx, 66, 66, 66)) { if (pick >= 0 && p.inv[pick] != null && Items.get(p.inv[pick].id) != null && Items.get(p.inv[pick].id).armor > 0) { Stack t = p.armor; p.armor = p.inv[pick]; p.inv[pick] = t; pick = -1; audio.ui("click"); } else if (p.armor != null && Stack.add(p.inv, p.armor.id, 1, p.armor.dmg) == 0) { p.armor = null; audio.ui("click"); } }
        Stack ps = pick >= 0 ? p.inv[pick] : null; if (ps != null) { ui.text(Items.name(ps.id), x + lw - 20, 154, 24, CREAM, Ui.RIGHT); float bw = (lw - 130) / 2;
            if (btn("نیوەکردن", gx + 86, 70, bw - 8, 54, 0xff3a4055) && ps.n > 1) { for (int i = Player.SLOTS - 1; i >= 0; i--) if (p.inv[i] == null) { int h = ps.n / 2; p.inv[i] = new Stack(ps.id, h, ps.dmg); ps.n -= h; break; } } if (btn("فڕێدان", gx + 86 + bw, 70, bw - 8, 54, RED)) { p.toss(ps); p.inv[pick] = null; pick = -1; sort(); } }
        ui.panel(rx, 40, rw, 590);
        if (screen == Screen.BOX) drawBox(rx, rw); else if (p.creative && screen == Screen.BAG) drawAll(rx, rw); else drawMake(rx, rw);
    }
    private void tapSlot(int i) {
        Player p = world.player; audio.ui("click");
        if (screen == Screen.BOX) { Tile t = world.tiles.get(boxPos); Stack s = p.inv[i]; if (t == null || s == null) return;
            if (!t.oven) { s.n = Stack.add(t.slots, s.id, s.n, s.dmg); if (s.n == 0) p.inv[i] = null; }
            else { int k = Recipes.smelt(s.id) != 0 && !(isLog(s.id) && t.slots[0] != null && t.slots[0].id != s.id) ? 0 : Items.fuel(s.id) > 0 ? 1 : -1; if (k < 0) { toast("ئەمە لە تەنووردا بەکارنایەت"); return; } if (t.slots[k] != null && t.slots[k].id != s.id && k == 0 && Items.fuel(s.id) > 0) k = 1; if (t.slots[k] == null) { t.slots[k] = s; p.inv[i] = null; } else if (t.slots[k].id == s.id) { int m = Math.min(s.n, Items.max(s.id) - t.slots[k].n); t.slots[k].n += m; s.n -= m; if (s.n == 0) p.inv[i] = null; } else { Stack o = t.slots[k]; t.slots[k] = s; p.inv[i] = o; } }
            return; }
        if (pick < 0) { if (p.inv[i] != null) pick = i; return; } if (pick == i) { pick = -1; return; }
        Stack a = p.inv[pick], b = p.inv[i]; if (a != null && b != null && a.id == b.id && Items.max(a.id) > 1) { int m = Math.min(a.n, Items.max(a.id) - b.n); b.n += m; a.n -= m; if (a.n == 0) p.inv[pick] = null; } else { p.inv[pick] = b; p.inv[i] = a; } pick = -1;
    }
    private void drawBox(float x, float w) {
        Tile t = world.tiles.get(boxPos); if (t == null) { closeBag(); return; } Player p = world.player; float z = Math.min(74, (w - 40) / 6);
        ui.text(t.oven ? "تەنوور" : "سندووق", x + w / 2, 594, 32, GOLD, Ui.CENTER);
        if (!t.oven) { float gx = x + w / 2 - z * 3; for (int i = 0; i < 24; i++) { float sx = gx + i % 6 * z, sy = 560 - z - i / 6 * z; slot(t.slots[i], sx + 2, sy + 2, z - 4, false); if (hit(sx, sy, z, z) && t.slots[i] != null) take(t, i); } if (btn("هەمووی ببە", x + w / 2 - 130, 90, 260, 60, TEAL)) for (int i = 0; i < 24; i++) if (t.slots[i] != null) take(t, i); ui.text("دەست لە شتێک بدە بۆ گواستنەوەی", x + w / 2, 190, 21, DIM, Ui.CENTER); return; }
        float cx = x + w / 2; float[][] at = {{cx - 190, 420}, {cx - 190, 230}, {cx + 100, 325}}; String[] n = {"بۆ برژاندن", "سووتەمەنی", "ئەنجام"};
        for (int i = 0; i < 3; i++) { ui.text(n[i], at[i][0] + 45, at[i][1] + 108, 21, DIM, Ui.CENTER); slot(t.slots[i], at[i][0], at[i][1], 90, i == 2 && t.slots[2] != null); if (hit(at[i][0], at[i][1], 90, 90) && t.slots[i] != null) take(t, i); }
        ui.rect(cx - 74, 360, 150, 20, 10, 0xff2a3044); if (t.cook > 0) ui.rect(cx - 74, 360, Math.max(20, 150 * t.cook / Tile.COOK_TIME), 20, 10, GOLD); ui.rect(cx - 190, 348, 90, 12, 6, 0xff2a3044); if (t.burn > 0) ui.rect(cx - 190, 348, Math.max(12, 90 * t.burn / Math.max(1, t.burnMax)), 12, 6, 0xfff07a2a);
        ui.text("کانزا یان خواردن لە جانتاکەوە هەڵبژێرە", cx, 130, 21, DIM, Ui.CENTER); ui.text("خەڵووز یان دار وەک سووتەمەنی دابنێ", cx, 98, 21, DIM, Ui.CENTER);
    }
    private void take(Tile t, int i) { Stack s = t.slots[i]; s.n = Stack.add(world.player.inv, s.id, s.n, s.dmg); if (s.n == 0) t.slots[i] = null; else toast("جانتاکەت پڕە"); audio.ui("pop"); }
    private static final String[] TABS = {"خاک", "بینا", "کەرەستە", "ئامێر"};
    private static List<Integer> tabItems(int t) { List<Integer> o = new ArrayList<>(); for (Blocks.Block b : Blocks.LIST) if (!b.hidden) { boolean nature = b.id < COBBLE && !(b.id == PLANK_OAK || b.id == PLANK_POP || b.id == PLANK_PINE || b.id >= BL_COPPER && b.id <= BL_TURQ) || b.id >= 100; if (t == (nature ? 0 : 1)) o.add(b.id); } for (Items.Item i : Items.LIST) if (t == (i.max == 1 || i.id == ARROW || i.id == BUCKET ? 3 : 2)) o.add(i.id); return o; }
    private void drawAll(float x, float w) {
        float tw = (w - 32) / 4; for (int i = 0; i < 4; i++) if (btn(TABS[i], x + w - 16 - (i + 1) * tw + 4, 566, tw - 8, 50, tab == i ? 0xffb5762a : 0xff3a4055)) { tab = i; off = 0; }
        List<Integer> l = tabItems(tab); int n = Math.max(5, (int) ((w - 32) / 74)); float z = (w - 32) / n; float top = 552, bot = 56, all = (l.size() + n - 1) / n * z; off = Math.max(0, Math.min(Math.max(0, all - (top - bot)), off + scroll)); ui.clip(x, bot, w, top - bot);
        for (int i = 0; i < l.size(); i++) { float sx = x + 16 + (n - 1 - i % n) * z, sy = top - z - i / n * z + off; if (sy < bot - z || sy > top) continue; int id = l.get(i); slot(new Stack(id, 1), sx + 2, sy + 2, z - 4, false); if (tapY > bot && tapY < top && hit(sx, sy, z, z)) { Player p = world.player; audio.ui("pop"); int to = pick >= 0 ? pick : -1; if (to < 0) for (int k = 0; k < 8 && to < 0; k++) if (p.inv[k] == null) to = k; if (to < 0) to = p.sel; p.inv[to] = new Stack(id, Items.max(id)); if (to < 8) p.sel = to; pick = -1; toast(Items.name(id)); } }
        ui.unclip();
    }
    private void drawMake(float x, float w) {
        ui.text(station == 2 ? "ئاڵوگۆڕ بە لیرە" : station == 1 ? "دروستکردن" : "دروستکردن بە دەست", x + w - 20, 600, 26, GOLD, Ui.RIGHT); int n = Math.max(5, (int) ((w - 32) / 72)); float z = (w - 32) / n, top = 574, bot = 246, all = (list.size() + n - 1) / n * z; off = Math.max(0, Math.min(Math.max(0, all - (top - bot)), off + scroll));
        ui.clip(x, bot, w, top - bot);
        for (int i = 0; i < list.size(); i++) { Recipes.Recipe r = list.get(i); float sx = x + 16 + (n - 1 - i % n) * z, sy = top - z - i / n * z + off; if (sy < bot - z || sy > top) continue; boolean ok = can(r); if (chosen == r) ui.rect(sx - 1, sy - 1, z + 2, z + 2, 15, GOLD); ui.rect(sx + 2, sy + 2, z - 4, z - 4, 12, ok ? 0xff2c4a4e : 0xc01d2333); ui.icon(r.out, sx + z * .13f, sy + z * .13f, z * .74f, ok ? 0xffffffff : 0x66ffffff); if (r.count > 1) ui.text(Ui.ku(r.count), sx + z - 8, sy + 15, 19, ok ? CREAM : DIM, Ui.RIGHT); if (tapY > bot && tapY < top && hit(sx, sy, z, z)) { chosen = r; audio.ui("click"); } }
        ui.unclip(); ui.fill(x + 16, 240, w - 32, 2, 0x40ffffff);
        if (chosen == null) { ui.text("شتێک هەڵبژێرە بۆ دروستکردن", x + w / 2, 160, 24, DIM, Ui.CENTER); if (station == 0) ui.text("بۆ شتی زیاتر مێزی کار دابنێ", x + w / 2, 122, 20, DIM, Ui.CENTER); return; }
        ui.text(Items.name(chosen.out), x + w - 24, 212, 28, CREAM, Ui.RIGHT); float sx = x + w - 24;
        for (int i = 0; i < chosen.in.length; i += 2) { int have = world.player.creative ? 999 : Stack.count(world.player.inv, chosen.in[i]), need = chosen.in[i + 1]; sx -= 62; ui.icon(Recipes.show(chosen.in[i]), sx, 124, 56); String t = Ui.ku(Math.min(99, have) + "/" + need); ui.text(t, sx + 28, 112, 20, have >= need ? 0xff8ae08a : 0xffff8a70, Ui.CENTER); sx -= 22; }
        boolean ok = can(chosen); if (btn(station == 2 ? "بیگۆڕەوە" : "دروستی بکە", x + 20, 60, 200, 64, ok ? TEAL : 0xff3a4055)) make(1); if (chosen.count * 4 <= 64 && Items.max(chosen.out) > 1 && btn("هەمووی", x + 20, 138, 200, 52, ok ? 0xffb5762a : 0xff3a4055)) make(64);
    }
    private void make(int times) {
        Player p = world.player; int n = 0; while (n < times && can(chosen)) { for (int i = 0; i < chosen.in.length; i += 2) Stack.take(p.inv, chosen.in[i], chosen.in[i + 1]); if (chosen.in[0] == BUCKET_MILK) Stack.add(p.inv, BUCKET, 1, 0); int left = Stack.add(p.inv, chosen.out, chosen.count, 0); n++; if (left > 0) { p.toss(new Stack(chosen.out, left)); break; } }
        if (n > 0) { audio.ui("dig1"); toast(Items.name(chosen.out) + (n * chosen.count > 1 ? " ×" + Ui.ku(n * chosen.count) : "")); } else toast("کەرەستەی پێویستت نییە"); sort();
    }

    // ---------- life of the app ----------
    @Override public void resize(int w, int h) { if (ui != null && w > 0 && h > 0) ui.resize(Gdx.graphics.getBackBufferWidth(), Gdx.graphics.getBackBufferHeight()); }
    @Override public void pause() { if (playing()) { screen = Screen.PAUSE; clearTouch(); } if (world != null) store(); if (set != null) set.save(); if (audio != null) audio.pause(); }
    @Override public void resume() { woke = true; if (audio != null) audio.resume(); }
    @Override public void dispose() { if (world != null) leave(); if (renderer != null) renderer.dispose(); if (ui != null) ui.dispose(); if (audio != null) audio.dispose(); }
}
