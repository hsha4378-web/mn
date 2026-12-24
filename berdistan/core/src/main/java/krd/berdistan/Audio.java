package krd.berdistan;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.audio.Music;
import com.badlogic.gdx.audio.Sound;
import java.util.HashMap;
import java.util.Random;

/** Sounds in space, the background of day, night, caves and rain, and now and then a piece of music. */
public final class Audio {
    private static final String[] NAMES = {"pop", "click", "hurt", "thud", "eat", "splash", "fizz", "fuse", "boom", "thunder", "snap", "snip", "bow", "door", "chest", "hoof", "sheep", "goat", "horse", "dog", "wolf", "kew", "scorpion", "shade", "div", "win"};
    private static final String[] LOOPS = {"rain", "birds", "crickets", "cave"};
    private final HashMap<String, Sound> sounds = new HashMap<>();
    private final Music[] loops = new Music[LOOPS.length]; private final float[] vol = new float[LOOPS.length];
    private Music music; private float quiet = 6;
    private final Random rnd = new Random();
    public float soundVol = .9f, musicVol = .6f;
    private double ex, ey, ez; private float yaw;

    public Audio() {
        for (String n : NAMES) load(n);
        for (int i = 0; i < 6; i++) { load("dig" + i); load("hit" + i); load("step" + i); }
        for (int i = 0; i < LOOPS.length; i++) try { loops[i] = Gdx.audio.newMusic(Gdx.files.internal("sound/" + LOOPS[i] + ".ogg")); loops[i].setLooping(true); } catch (RuntimeException e) { Gdx.app.error("audio", LOOPS[i], e); }
    }
    private void load(String n) { try { sounds.put(n, Gdx.audio.newSound(Gdx.files.internal("sound/" + n + ".ogg"))); } catch (RuntimeException e) { Gdx.app.error("audio", n, e); } }

    public void ui(String n) { Sound s = sounds.get(n); if (s != null && soundVol > 0) s.play(.5f * soundVol); }
    public void play(String n, double x, double y, double z, float v, float pitch) {
        Sound s = sounds.get(n); if (s == null || soundVol <= 0) return;
        double dx = x - ex, dy = y - ey, dz = z - ez, d = Math.sqrt(dx * dx + dy * dy + dz * dz); float range = n.equals("thunder") ? 160 : n.equals("boom") ? 70 : 28;
        float g = v * soundVol * (float) Math.max(0, 1 - d / range); if (g < .01f) return;
        float pan = d < 1 ? 0 : (float) ((-dx * Math.cos(yaw) + dz * Math.sin(yaw)) / d) * .7f;
        s.play(Math.min(1, g), Math.max(.5f, Math.min(2, pitch)), pan);
    }
    /** w is null in the menu. */
    public void update(World w, float dt) {
        float[] want = new float[4];
        if (w != null) {
            Player p = w.player; ex = p.x; ey = p.y + 1.6; ez = p.z; yaw = p.yaw;
            float sky = w.skyLight(p.x, p.y + 1.6, p.z) / 15f, day = w.daylight(); boolean deep = p.y < 46 && sky < .2f;
            want[0] = w.rain * (.15f + .55f * sky); want[1] = sky * Math.max(0, day - .4f) * .5f * (1 - w.rain); want[2] = sky * Math.max(0, .5f - day) * .5f * (1 - w.rain); want[3] = deep ? .6f : 0;
        }
        for (int i = 0; i < 4; i++) if (loops[i] != null) {
            vol[i] += (want[i] - vol[i]) * Math.min(1, dt * 1.5f); boolean on = vol[i] * soundVol > .01f;
            if (on && !loops[i].isPlaying()) loops[i].play(); else if (!on && loops[i].isPlaying()) loops[i].pause();
            if (on) loops[i].setVolume(Math.min(1, vol[i] * soundVol));
        }
        if (music != null && !music.isPlaying()) { music.dispose(); music = null; quiet = 50 + rnd.nextInt(120); }
        if (music == null && musicVol > .01f && (quiet -= dt) <= 0) try { music = Gdx.audio.newMusic(Gdx.files.internal("sound/music" + (1 + rnd.nextInt(3)) + ".ogg")); music.play(); } catch (RuntimeException e) { quiet = 600; }
        if (music != null) music.setVolume(musicVol * .7f);
    }
    public void pause() { for (Music m : loops) if (m != null) m.pause(); if (music != null) music.pause(); }
    public void resume() { if (music != null) music.play(); }
    public void dispose() { for (Sound s : sounds.values()) s.dispose(); for (Music m : loops) if (m != null) m.dispose(); if (music != null) music.dispose(); }
}
