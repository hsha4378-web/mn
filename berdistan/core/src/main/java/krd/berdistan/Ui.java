package krd.berdistan;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.*;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import com.badlogic.gdx.math.Matrix4;
import java.util.*;

/** Flat drawing: rounded panels, Kurdish text and item icons. The screen is always 720 units high; y goes up. */
public final class Ui {
    /** Turns a line of text into white letters on nothing. Kurdish needs the platform's own text engine to join its letters. */
    public interface TextRaster { Pixmap draw(String text, int px); }

    public static final int CENTER = 0, LEFT = -1, RIGHT = 1;
    public float w = 1280, h = 720, k = 1;
    private final TextRaster raster; private final SpriteBatch batch; private final ShaderProgram shader;
    private final Texture round, ring, white, kilim; public Texture icons;
    private final Matrix4 proj = new Matrix4(); private final Color col = new Color();
    private static final int IC = 64, COLS = 16; private final Map<Integer, Integer> cell = new HashMap<>();
    private static final class Line { Texture t; float w, h; int used; }
    private final LinkedHashMap<String, Line> lines = new LinkedHashMap<>(64, .75f, true); private int frame;
    public float alpha = 1;

    public Ui(TextRaster r, int[][] pictures) {
        raster = r; shader = new ShaderProgram(Shaders.header() + Shaders.UI_VERT, Shaders.header() + Shaders.UI_FRAG); if (!shader.isCompiled()) throw new IllegalStateException(shader.getLog());
        batch = new SpriteBatch(1000, shader);
        round = disc(false); ring = disc(true); Pixmap p = new Pixmap(2, 2, Pixmap.Format.RGBA8888); p.setColor(1, 1, 1, 1); p.fill(); white = new Texture(p); p.dispose();
        kilim = new Texture(32, 32, Pixmap.Format.RGBA8888); Pixmap kp = pix(pictures[Tex.id("kilim")]); kilim.draw(kp, 0, 0); kp.dispose(); kilim.setWrap(Texture.TextureWrap.Repeat, Texture.TextureWrap.Repeat);
        icons = icons(pictures);
    }
    private static Pixmap pix(int[] p) { Pixmap o = new Pixmap(32, 32, Pixmap.Format.RGBA8888); o.setBlending(Pixmap.Blending.None); for (int i = 0; i < 1024; i++) o.drawPixel(i & 31, i >> 5, p[i] << 8 | p[i] >>> 24); return o; }
    private static Texture disc(boolean ring) {
        int s = 128; Pixmap p = new Pixmap(s, s, Pixmap.Format.RGBA8888); p.setBlending(Pixmap.Blending.None);
        for (int y = 0; y < s; y++) for (int x = 0; x < s; x++) { double d = Math.hypot(x - 63.5, y - 63.5), a = Math.max(0, Math.min(1, 63.5 - d)); if (ring) a *= Math.max(0, Math.min(1, d - 57)); p.drawPixel(x, y, 0xffffff00 | (int) (a * 255)); }
        Texture t = new Texture(p, true); t.setFilter(Texture.TextureFilter.MipMapLinearLinear, Texture.TextureFilter.Linear); p.dispose(); return t;
    }

    // ---------- icons: a small ray caster looks at every block from above ----------
    private Texture icons(int[][] pic) {
        List<Integer> ids = new ArrayList<>(); for (Blocks.Block b : Blocks.LIST) if (!b.hidden) ids.add(b.id); for (Items.Item i : Items.LIST) ids.add(i.id);
        Pixmap p = new Pixmap(IC * COLS, IC * COLS, Pixmap.Format.RGBA8888); p.setBlending(Pixmap.Blending.None);
        float[] bx = new float[60];
        for (int n = 0; n < ids.size(); n++) {
            int id = ids.get(n), ox = n % COLS * IC, oy = n / COLS * IC; cell.put(id, n);
            Blocks.Block b = id < 256 ? Blocks.get(id) : null;
            boolean flat = b == null || b.shape == Blocks.CROSS || b.shape == Blocks.LADDER || b.shape == Blocks.FLAT && id == Blocks.WIRE;
            if (flat) { int[] t = pic[b == null ? Items.get(id).icon : b.top]; for (int i = 0; i < 1024; i++) { int c = t[i]; if (b != null && b.tinted) c = tint(c); if (c >>> 24 > 100) for (int q = 0; q < 4; q++) p.drawPixel(ox + (i & 31) * 2 + (q & 1), oy + (i >> 5) * 2 + (q >> 1), c << 8 | 255); } continue; }
            int nb = Blocks.boxes(b, b.shape == Blocks.STAIRS ? 0 : 1, b.shape == Blocks.FENCE ? 3 : 0, bx); float zoom = b.shape == Blocks.TORCH ? 1.35f : b.shape == Blocks.LANTERN || b.shape == Blocks.LEVER ? 1.3f : 1;
            double[] d = {-.612, -.5, -.612}, r = {.7071, 0, -.7071}, u = {-.3536, .866, -.3536};
            for (int y = 0; y < IC; y++) for (int x = 0; x < IC; x++) {
                double a = (x + .5 - IC / 2f) / IC * 27.5 / zoom, c = (IC / 2f - y - .5) / IC * 27.5 / zoom, best = 1e9; int color = 0;
                double[] o = new double[3]; double[] mid = {8, b.shape == Blocks.SLAB || b.shape == Blocks.BED ? 5 : b.shape == Blocks.FLAT ? 2 : b.shape == Blocks.LANTERN || b.shape == Blocks.TORCH || b.shape == Blocks.LEVER ? 6 : 8, 8}; for (int i = 0; i < 3; i++) o[i] = mid[i] + r[i] * a + u[i] * c - d[i] * 40;
                for (int q = 0; q < nb; q++) {
                    double t0 = -1e9, t1 = 1e9; int f = 0;
                    for (int i = 0; i < 3; i++) { double hi = (bx[q * 6 + i + 3] - o[i]) / d[i], lo = (bx[q * 6 + i] - o[i]) / d[i]; if (hi > t0) { t0 = hi; f = i * 2 + 1; } t1 = Math.min(t1, lo); }
                    if (t0 > t1 || t0 >= best) continue;
                    float hx = (float) (o[0] + d[0] * t0), hy = (float) (o[1] + d[1] * t0), hz = (float) (o[2] + d[2] * t0);
                    int fr = f == 1 ? 1 : 2, tex = Mesher.face(b, fr, f); float tu = f == 1 ? 16 - hz : hx, tv = f == 3 ? hz : 16 - hy;
                    if (b.shape == Blocks.TORCH && f != 3) tv = tv * 16 / 11 - 7;
                    int c2 = pic[tex][Math.min(31, Math.max(0, (int) (tv * 2))) * 32 + Math.min(31, Math.max(0, (int) (tu * 2)))];
                    if (c2 >>> 24 < 100) continue;
                    if (b.shape == Blocks.LEAVES || id == Blocks.GRASS && f == 3) c2 = tint(c2); else if (id == Blocks.GRASS && c2 >>> 24 == 254) c2 = tint(c2);
                    best = t0; color = Tex.mul(c2, b.light > 9 ? 1.1f : f == 3 ? 1.08f : f == 5 ? .8f : .62f);
                }
                if (color != 0) p.drawPixel(ox + x, oy + y, color << 8 | 255);
            }
        }
        Texture t = new Texture(p, true); t.setFilter(Texture.TextureFilter.MipMapLinearLinear, Texture.TextureFilter.Linear); p.dispose(); return t;
    }
    private static int tint(int c) { return c & 0xff000000 | (c >> 16 & 255) * 0x70 / 255 * 0x10000 | (c >> 8 & 255) * 0xB4 / 255 * 0x100 | (c & 255) * 0x3E / 255; }

    // ---------- drawing ----------
    public void resize(int pw, int ph) { k = ph / 720f; w = pw / k; h = 720; for (Line l : lines.values()) l.t.dispose(); lines.clear(); }
    public void begin() { frame++; proj.setToOrtho2D(0, 0, w, h); batch.setProjectionMatrix(proj); batch.begin(); alpha = 1; }
    public void end() {
        batch.end();
        for (Iterator<Line> it = lines.values().iterator(); it.hasNext() && lines.size() > 260; ) { Line l = it.next(); if (l.used < frame - 2) { l.t.dispose(); it.remove(); } else break; }
    }
    private void color(int argb) { col.set((argb >> 16 & 255) / 255f, (argb >> 8 & 255) / 255f, (argb & 255) / 255f, (argb >>> 24) / 255f * alpha); batch.setColor(col); }
    public void fill(float x, float y, float ww, float hh, int c) { color(c); batch.draw(white, x, y, ww, hh); }
    public void rect(float x, float y, float ww, float hh, float r, int c) { color(c); nine(round, x, y, ww, hh, Math.min(r, Math.min(ww, hh) / 2)); }
    private void nine(Texture t, float x, float y, float ww, float hh, float r) {
        float[] xs = {x, x + r, x + ww - r, x + ww}, ys = {y, y + r, y + hh - r, y + hh}, us = {0, .5f, .5f, 1};
        for (int i = 0; i < 3; i++) for (int j = 0; j < 3; j++) if (xs[i + 1] > xs[i] && ys[j + 1] > ys[j]) batch.draw(t, xs[i], ys[j], xs[i + 1] - xs[i], ys[j + 1] - ys[j], us[i], us[j], us[i + 1], us[j + 1]);
    }
    public void circle(float x, float y, float r, int c) { color(c); batch.draw(round, x - r, y - r, r * 2, r * 2); }
    public void ring(float x, float y, float r, int c) { color(c); batch.draw(ring, x - r, y - r, r * 2, r * 2); }
    /** A panel with a gold rim. */
    public void panel(float x, float y, float ww, float hh) { rect(x - 2, y - 2, ww + 4, hh + 4, 20, 0xffb98a3a); rect(x, y, ww, hh, 18, 0xf21b2030); }
    /** The woven band under titles. */
    public void band(float x, float y, float ww, float hh) { color(0xffffffff); batch.draw(kilim, x, y, ww, hh, 0, .5f + .5f, ww / hh * .5f, .5f); }
    public void icon(int id, float x, float y, float s) { icon(id, x, y, s, 0xffffffff); }
    public void icon(int id, float x, float y, float s, int c) { Integer n = cell.get(id); if (n == null) return; color(c); float u = n % COLS / (float) COLS, v = n / COLS / (float) COLS, d = 1f / COLS; batch.draw(icons, x, y, s, s, u, v + d, u + d, v); }

    /** Western digits become Kurdish ones. */
    public static String ku(String s) { StringBuilder b = new StringBuilder(s.length()); for (int i = 0; i < s.length(); i++) { char c = s.charAt(i); b.append(c >= '0' && c <= '9' ? (char) (c - '0' + 0x660) : c); } return b.toString(); }
    public static String ku(long n) { return ku(Long.toString(n)); }
    private Line line(String s, float size) {
        int px = Math.max(8, Math.round(size * k)); String key = px + "|" + s; Line l = lines.get(key);
        if (l == null) { l = new Line(); Pixmap p = raster.draw(s, px); l.t = new Texture(p); l.t.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear); l.w = p.getWidth() / k; l.h = p.getHeight() / k; p.dispose(); lines.put(key, l); }
        l.used = frame; return l;
    }
    private static boolean plain(String s) { for (int i = 0; i < s.length(); i++) { char c = s.charAt(i); if (!(c >= 0x660 && c <= 0x669 || c >= '0' && c <= '9' || c == '-' || c == '/' || c == ':' || c == '.' || c == '×' || c == '%')) return false; } return s.length() > 0; }
    public float width(String s, float size) { if (!plain(s)) return line(s, size).w; float a = 0; for (int i = 0; i < s.length(); i++) a += line(s.substring(i, i + 1), size).w; return a; }
    /** y is the middle of the line. */
    public float text(String s, float x, float y, float size, int c, int align) {
        if (s.isEmpty()) return 0; float ww = width(s, size); x -= align == CENTER ? ww / 2 : align == RIGHT ? ww : 0;
        if (!plain(s)) { Line l = line(s, size); float a = Math.round(x * k) / k, b = Math.round((y - l.h / 2) * k) / k; color(c & 0xff000000 | 0); alphaDraw(l, a + 1.2f, b - 1.4f, .55f); color(c); batch.draw(l.t, a, b, l.w, l.h); return ww; }
        for (int i = 0; i < s.length(); i++) { Line l = line(s.substring(i, i + 1), size); float a = Math.round(x * k) / k, b = Math.round((y - l.h / 2) * k) / k; color(c & 0xff000000); alphaDraw(l, a + 1.2f, b - 1.4f, .7f); color(c); batch.draw(l.t, a, b, l.w, l.h); x += l.w; }
        return ww;
    }
    private void alphaDraw(Line l, float x, float y, float a) { Color q = batch.getColor(); batch.setColor(0, 0, 0, q.a * a); batch.draw(l.t, x, y, l.w, l.h); }
    /** Text broken into lines, right to left; returns the height used. */
    public float para(String s, float right, float top, float width, float size, int c) {
        float y = top; StringBuilder b = new StringBuilder();
        for (String word : s.split(" ")) { String next = b.length() == 0 ? word : b + " " + word; if (width(next, size) > width && b.length() > 0) { text(b.toString(), right, y - size * .75f, size, c, RIGHT); y -= size * 1.55f; b = new StringBuilder(word); } else b = new StringBuilder(next); }
        text(b.toString(), right, y - size * .75f, size, c, RIGHT); return top - y + size * 1.55f;
    }
    public void clip(float x, float y, float ww, float hh) { batch.flush(); Gdx.gl.glEnable(GL20.GL_SCISSOR_TEST); Gdx.gl.glScissor(Math.round(x * k), Math.round(y * k), Math.round(ww * k), Math.round(hh * k)); }
    public void unclip() { batch.flush(); Gdx.gl.glDisable(GL20.GL_SCISSOR_TEST); }
    public void dispose() { batch.dispose(); shader.dispose(); round.dispose(); ring.dispose(); white.dispose(); kilim.dispose(); icons.dispose(); for (Line l : lines.values()) l.t.dispose(); }
}
