package krd.berdistan.desktop;

import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3ApplicationConfiguration;
import com.badlogic.gdx.graphics.Pixmap;
import java.awt.*;
import java.awt.font.FontRenderContext;
import java.awt.font.TextLayout;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import krd.berdistan.Game;
import krd.berdistan.Ui;

/** Runs the game on a computer. W A S D and the mouse; press C to look around with the mouse. */
public final class DesktopLauncher {
    static Lwjgl3ApplicationConfiguration config(int w, int h) {
        Lwjgl3ApplicationConfiguration c = new Lwjgl3ApplicationConfiguration();
        c.setTitle("بەردستان"); c.setWindowedMode(w, h); c.setForegroundFPS(60); c.setOpenGLEmulation(Lwjgl3ApplicationConfiguration.GLEmulation.GL30, 3, 3); return c;
    }
    static Ui.TextRaster raster() {
        System.setProperty("java.awt.headless", "true");
        Font font;
        try (InputStream in = java.nio.file.Files.newInputStream(java.nio.file.Paths.get("font/font.ttf"))) { font = Font.createFont(Font.TRUETYPE_FONT, in); } catch (Exception e) { throw new IllegalStateException(e); }
        FontRenderContext frc = new FontRenderContext(null, true, true);
        return (s, px) -> {
            TextLayout l = new TextLayout(s, font.deriveFont(px * 1f), frc); int w = Math.max(1, (int) Math.ceil(l.getAdvance()) + 2), h = (int) (px * 1.6f);
            BufferedImage im = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB); Graphics2D g = im.createGraphics(); g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON); g.setColor(Color.WHITE); l.draw(g, 1, h * .5f + px * .33f); g.dispose();
            Pixmap p = new Pixmap(w, h, Pixmap.Format.RGBA8888); p.setBlending(Pixmap.Blending.None);
            for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) p.drawPixel(x, y, 0xffffff00 | im.getRGB(x, y) >>> 24); return p;
        };
    }
    public static void main(String[] a) { new Lwjgl3Application(new Game(raster()), config(1280, 720)); }
}
