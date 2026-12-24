package krd.berdistan;

import com.badlogic.gdx.Application;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Preferences;

/** The player's choices, kept between starts. */
public final class Settings {
    public int view, quality, scale, fov, sens, sound, music; public boolean bob, autoJump, info;
    private final Preferences p = Gdx.app.getPreferences("berdistan");
    public Settings() {
        boolean phone = Gdx.app.getType() == Application.ApplicationType.Android;
        view = p.getInteger("view", phone ? 7 : 9); quality = p.getInteger("quality", phone ? 1 : 2); scale = p.getInteger("scale", phone ? 80 : 100); fov = p.getInteger("fov", 70);
        sens = p.getInteger("sens", 50); sound = p.getInteger("sound", 90); music = p.getInteger("music", 60); bob = p.getBoolean("bob", true); autoJump = p.getBoolean("autoJump", true); info = p.getBoolean("info", false);
    }
    public void save() { p.putInteger("view", view); p.putInteger("quality", quality); p.putInteger("scale", scale); p.putInteger("fov", fov); p.putInteger("sens", sens); p.putInteger("sound", sound); p.putInteger("music", music); p.putBoolean("bob", bob); p.putBoolean("autoJump", autoJump); p.putBoolean("info", info); p.flush(); }
    public int goal(String world) { return p.getInteger("goal." + world, 0); }
    public void goal(String world, int g) { p.putInteger("goal." + world, g); p.flush(); }
    public void forget(String world) { p.remove("goal." + world); p.flush(); }
}
