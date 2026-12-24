package krd.berdistan.desktop;

import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.PixmapIO;
import java.util.function.Consumer;
import krd.berdistan.*;

/** Takes pictures of the game for checking: Shots outDir scene [width height]. */
public final class Shots {
    public static void main(String[] a) {
        String out = a[0], scene = a[1]; int w = a.length > 2 ? Integer.parseInt(a[2]) : 1280, h = a.length > 3 ? Integer.parseInt(a[3]) : 592;
        Game g = new Game(DesktopLauncher.raster());
        new Lwjgl3Application(new ApplicationAdapter() {
            int frame, stage; long t0 = System.currentTimeMillis();
            @Override public void create() { g.create(); }
            @Override public void resize(int x, int y) { g.resize(x, y); }
            @Override public void dispose() { g.dispose(); }
            @Override public void render() {
                g.render(); if (g.screen == Game.Screen.LOADING) return;
                if (System.currentTimeMillis() - t0 > 55000) { System.out.println("time out " + scene + " jobs " + g.world.pendingJobs()); shot("late"); Gdx.app.exit(); return; }
                if (stage == 0) { if (scene.equals("menu")) { stage = 2; return; } if (scene.startsWith("ui") && !scene.equals("uiPAUSE") && !scene.equals("uiDEAD")) { g.screen = Game.Screen.valueOf(scene.substring(2)); stage = 2; return; } g.set.view = scene.startsWith("far") ? 10 : 7; g.set.quality = 2; g.set.scale = 100; g.open("test_" + scene, "تاقیکردنەوە", 77, scene.endsWith("C"), 1); stage = 1; return; }
                if (stage == 1) { if (!g.started()) return; Scenes.setup(scene, g); stage = 2; frame = 0; return; }
                if (g.world.pendingJobs() > 0 && frame < 5 || !g.world.readyAround(g.world.player.x, g.world.player.z, 4)) return;
                if (++frame < Scenes.wait(scene)) { Scenes.each(scene, g, frame); return; }
                shot(""); Gdx.app.exit();
            }
            void shot(String more) { Pixmap p = Pixmap.createFromFrameBuffer(0, 0, Gdx.graphics.getBackBufferWidth(), Gdx.graphics.getBackBufferHeight()); PixmapIO.writePNG(Gdx.files.absolute(out + "/" + scene + more + ".png"), p, 1, true); System.out.println(scene + " chunks " + g.renderer.drawnChunks + " quads " + g.renderer.drawnQuads + " mobs " + g.world.mobs.size()); }
        }, DesktopLauncher.config(w, h));
    }
}
