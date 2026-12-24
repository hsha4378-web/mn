package krd.berdistan;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.GL30;
import com.badlogic.gdx.math.*;
import com.badlogic.gdx.math.collision.BoundingBox;
import com.badlogic.gdx.utils.BufferUtils;
import java.nio.*;
import java.util.*;

/** Draws the world: shadow map, sky, chunks, creatures, water, sparks, then the finishing pass. */
public final class Renderer {
    static final int SHADOW = 2048, MAXQ = 200000;
    private final Shaders chunkS, cutS, waterS, depthS, depthEnt, entS, skyS, brightS, blurS, postS;
    private final int texArray, ibo, emptyVao;
    private int shadowFbo, shadowTex;
    private int fbo, colorTex, depthRb, bw, bh; private final int[] bloomFbo = new int[2], bloomTex = new int[2];
    private final Batch3D ents, soft, hand;
    private final Matrix4 vp = new Matrix4(), inv = new Matrix4(), sm = new Matrix4(), tmp = new Matrix4(), proj = new Matrix4(), view = new Matrix4(), handVp = new Matrix4();
    private final Frustum frustum = new Frustum();
    private final Vector3 dir = new Vector3(), upv = new Vector3();
    private IntBuffer up = BufferUtils.newIntBuffer(1 << 18);
    private final List<Chunk> visible = new ArrayList<>();
    public double camX, camY, camZ;
    public float fov = 70, shake, time;
    public int quality = 2; // 0 low, 1 medium, 2 high
    public float scale = 1;
    public boolean bobbing = true, thirdPerson, hideHand;
    public int drawnChunks, drawnQuads;
    // light of the moment
    private final float[] sunDir = new float[3], lightDir = new float[3], moonDir = new float[3], zenith = new float[3], horizon = new float[3], glow = new float[3], sunCol = new float[3], amb = new float[3];
    private float night;
    private static final float RIPPLE = 256 * (float) Math.PI;

    /** Sparks and crumbs. */
    private static final class Bit { double x, y, z; float vx, vy, vz, life, max, size, u, v; int tex, rgb; boolean soft; }
    private final List<Bit> bits = new ArrayList<>();
    private final Random rnd = new Random();

    public Renderer(int[][] pictures) {
        GL30 gl = Gdx.gl30;
        chunkS = new Shaders(Shaders.CHUNK_VERT, Shaders.CHUNK_FRAG, ""); cutS = new Shaders(Shaders.CHUNK_VERT, Shaders.CHUNK_FRAG, "#define CUTOUT\n");
        waterS = new Shaders(Shaders.CHUNK_VERT, Shaders.WATER_FRAG, ""); depthS = new Shaders(Shaders.CHUNK_VERT, Shaders.DEPTH_FRAG, ""); depthEnt = new Shaders(Shaders.ENT_VERT, Shaders.DEPTH_FRAG, "");
        entS = new Shaders(Shaders.ENT_VERT, Shaders.ENT_FRAG, ""); skyS = new Shaders(Shaders.FULL_VERT, Shaders.SKY_FRAG, "");
        brightS = new Shaders(Shaders.FULL_VERT, Shaders.BRIGHT_FRAG, ""); blurS = new Shaders(Shaders.FULL_VERT, Shaders.BLUR_FRAG, ""); postS = new Shaders(Shaders.FULL_VERT, Shaders.POST_FRAG, "");
        int[] id = new int[1]; gl.glGenVertexArrays(1, id, 0); emptyVao = id[0];
        ibo = gl.glGenBuffer();
        IntBuffer ib = BufferUtils.newIntBuffer(MAXQ * 6);
        for (int i = 0; i < MAXQ; i++) { int v = i * 4; ib.put(v).put(v + 1).put(v + 2).put(v).put(v + 2).put(v + 3); }
        ib.flip(); gl.glBindVertexArray(0); gl.glBindBuffer(GL20.GL_ELEMENT_ARRAY_BUFFER, ibo); gl.glBufferData(GL20.GL_ELEMENT_ARRAY_BUFFER, MAXQ * 24, ib, GL20.GL_STATIC_DRAW); gl.glBindBuffer(GL20.GL_ELEMENT_ARRAY_BUFFER, 0);
        texArray = pictures(gl, pictures);
        ents = new Batch3D(ibo); soft = new Batch3D(ibo); hand = new Batch3D(ibo);
    }
    private static int pictures(GL30 gl, int[][] pic) {
        int t = gl.glGenTexture(); gl.glBindTexture(GL30.GL_TEXTURE_2D_ARRAY, t);
        for (int lod = 0, s = Tex.S; s > 0; lod++, s /= 2) {
            ByteBuffer b = BufferUtils.newByteBuffer(s * s * 4 * pic.length);
            for (int l = 0; l < pic.length; l++) {
                if (lod > 0) pic[l] = half(pic[l], s * 2);
                for (int c : pic[l]) b.put((byte) (c >> 16)).put((byte) (c >> 8)).put((byte) c).put((byte) (c >>> 24));
            }
            b.flip();
            gl.glTexImage3D(GL30.GL_TEXTURE_2D_ARRAY, lod, GL30.GL_RGBA8, s, s, pic.length, 0, GL20.GL_RGBA, GL20.GL_UNSIGNED_BYTE, b);
        }
        gl.glTexParameteri(GL30.GL_TEXTURE_2D_ARRAY, GL20.GL_TEXTURE_MIN_FILTER, GL20.GL_LINEAR_MIPMAP_LINEAR);
        gl.glTexParameteri(GL30.GL_TEXTURE_2D_ARRAY, GL20.GL_TEXTURE_MAG_FILTER, GL20.GL_NEAREST);
        gl.glTexParameteri(GL30.GL_TEXTURE_2D_ARRAY, GL20.GL_TEXTURE_WRAP_S, GL20.GL_REPEAT); gl.glTexParameteri(GL30.GL_TEXTURE_2D_ARRAY, GL20.GL_TEXTURE_WRAP_T, GL20.GL_REPEAT);
        return t;
    }
    /** Halves a picture; see-through pixels do not darken it, and leaves stay dense far away. */
    private static int[] half(int[] p, int s) {
        int h = s / 2; int[] o = new int[h * h];
        for (int y = 0; y < h; y++) for (int x = 0; x < h; x++) {
            int a = 0, r = 0, g = 0, b = 0;
            for (int k = 0; k < 4; k++) { int c = p[(y * 2 + (k >> 1)) * s + x * 2 + (k & 1)], q = c >>> 24; a += q; r += (c >> 16 & 255) * q; g += (c >> 8 & 255) * q; b += (c & 255) * q; }
            if (a == 0) continue;
            o[y * h + x] = Math.min(255, a / 4 * 5 / 4) << 24 | r / a << 16 | g / a << 8 | b / a;
        }
        return o;
    }

    // ---------- chunk meshes ----------
    public void upload(Mesher.Out o) {
        GL30 gl = Gdx.gl30; Chunk c = o.chunk;
        if (c.vao == 0) {
            int[] id = new int[1]; gl.glGenVertexArrays(1, id, 0); c.vao = id[0]; c.vbo = gl.glGenBuffer();
            gl.glBindVertexArray(c.vao); gl.glBindBuffer(GL20.GL_ARRAY_BUFFER, c.vbo); gl.glBindBuffer(GL20.GL_ELEMENT_ARRAY_BUFFER, ibo);
            // the three packed numbers go in as six 16-bit ones: some drivers spoil 32-bit whole-number attributes
            gl.glEnableVertexAttribArray(0); gl.glVertexAttribPointer(0, 4, GL20.GL_UNSIGNED_SHORT, false, 12, 0); gl.glEnableVertexAttribArray(1); gl.glVertexAttribPointer(1, 2, GL20.GL_UNSIGNED_SHORT, false, 12, 8); gl.glBindVertexArray(0);
        }
        if (up.capacity() < o.data.length) up = BufferUtils.newIntBuffer(o.data.length * 5 / 4);
        up.clear(); up.put(o.data).flip();
        gl.glBindBuffer(GL20.GL_ARRAY_BUFFER, c.vbo); gl.glBufferData(GL20.GL_ARRAY_BUFFER, o.data.length * 4, up, GL20.GL_STATIC_DRAW);
        c.nOpaque = o.opaque / 4; c.nCutout = o.cutout / 4; c.nWater = o.water / 4; c.minY = o.minY; c.maxY = o.maxY; c.meshing = false;
    }
    public void free(Chunk c) { if (c.vao != 0) { Gdx.gl30.glDeleteVertexArrays(1, new int[]{c.vao}, 0); Gdx.gl30.glDeleteBuffer(c.vbo); c.vao = c.vbo = 0; } }

    // ---------- sparks ----------
    public void burst(double x, double y, double z, int id, int n, float speed, int tint) {
        Blocks.Block b = Blocks.get(id); if (quality == 0) n /= 2;
        for (int i = 0; i < n && bits.size() < 700; i++) { Bit p = new Bit(); p.x = x + rnd.nextFloat() * .7 - .35; p.y = y + rnd.nextFloat() * .7 - .35; p.z = z + rnd.nextFloat() * .7 - .35; p.vx = (rnd.nextFloat() - .5f) * speed * 1.6f; p.vy = rnd.nextFloat() * speed * 1.3f; p.vz = (rnd.nextFloat() - .5f) * speed * 1.6f; p.max = p.life = .5f + rnd.nextFloat() * .6f; p.size = .05f + rnd.nextFloat() * .06f; p.tex = b.side; p.u = rnd.nextInt(7) / 8f; p.v = rnd.nextInt(7) / 8f; p.rgb = b.tinted ? tint : 0xffffff; if (id == Blocks.GRASS) { p.tex = b.bottom; p.rgb = 0xffffff; } bits.add(p); }
    }
    public void puff(double x, double y, double z, int rgb, int n, float speed, float size) {
        for (int i = 0; i < n && bits.size() < 900; i++) { Bit p = new Bit(); p.soft = true; p.x = x + (rnd.nextFloat() - .5) * .6; p.y = y + (rnd.nextFloat() - .5) * .6; p.z = z + (rnd.nextFloat() - .5) * .6; p.vx = (rnd.nextFloat() - .5f) * speed * 2; p.vy = rnd.nextFloat() * speed; p.vz = (rnd.nextFloat() - .5f) * speed * 2; p.max = p.life = .6f + rnd.nextFloat() * .8f; p.size = size * (.7f + rnd.nextFloat() * .7f); p.rgb = rgb; bits.add(p); }
    }
    public void animate(World w, float dt) {
        time += dt; shake = Math.max(0, shake - dt * 1.6f);
        for (Iterator<Bit> it = bits.iterator(); it.hasNext(); ) {
            Bit p = it.next(); p.life -= dt; if (p.life <= 0) { it.remove(); continue; }
            if (p.soft) { float k = (float) Math.pow(.15, dt); p.vx *= k; p.vy *= k; p.vz *= k; p.x += p.vx * dt; p.y += (p.vy + .3f) * dt; p.z += p.vz * dt; continue; }
            p.vy -= 17 * dt; double ny = p.y + p.vy * dt;
            if (Blocks.opaque(w.get(p.x, ny, p.z))) { p.vy = 0; p.vx *= .6f; p.vz *= .6f; } else p.y = ny;
            if (!Blocks.opaque(w.get(p.x + p.vx * dt, p.y, p.z + p.vz * dt))) { p.x += p.vx * dt; p.z += p.vz * dt; }
        }
    }

    // ---------- the frame ----------
    private static void mix(float[] o, float t, double ar, double ag, double ab, double br, double bg, double bb) { o[0] = (float) (ar + (br - ar) * t); o[1] = (float) (ag + (bg - ag) * t); o[2] = (float) (ab + (bb - ab) * t); }
    private static void lerp(float[] o, float t, double r, double g, double b) { o[0] += (r - o[0]) * t; o[1] += (g - o[1]) * t; o[2] += (b - o[2]) * t; }
    private static float sm(float a, float b, float v) { v = Math.max(0, Math.min(1, (v - a) / (b - a))); return v * v * (3 - 2 * v); }
    private void daylight(World w) {
        double a = w.time / World.DAY * Math.PI * 2 - Math.PI / 2; // 0 at sunrise
        float cx = (float) Math.cos(a), sy = (float) Math.sin(a), l = (float) Math.sqrt(1 + .1225);
        sunDir[0] = cx / l; sunDir[1] = sy / l; sunDir[2] = .35f / l; moonDir[0] = -cx / l; moonDir[1] = -sy / l; moonDir[2] = .35f / l;
        float day = sm(-.12f, .3f, sy), dusk = (1 - sm(.0f, .42f, Math.abs(sy - .04f))); night = 1 - sm(-.22f, .06f, sy);
        mix(zenith, day, .003, .005, .016, .085, .26, .68); mix(horizon, day, .010, .015, .034, .46, .66, .90);
        lerp(horizon, dusk * .75f, .85, .40, .20); lerp(zenith, dusk * .35f, .20, .17, .38);
        mix(glow, dusk, .25 * day, .2 * day, .12 * day, 1.35, .55, .18);
        mix(amb, day, .035, .05, .10, .44, .53, .68); lerp(amb, dusk * .45f, .50, .38, .40);
        boolean moon = sy < -.03f; float k = moon ? sm(.03f, .2f, -sy) : sm(-.02f, .16f, sy);
        System.arraycopy(moon ? moonDir : sunDir, 0, lightDir, 0, 3); if (lightDir[1] < .12f) { lightDir[1] = .12f; float n = (float) Math.sqrt(lightDir[0] * lightDir[0] + .0144 + lightDir[2] * lightDir[2]); for (int i = 0; i < 3; i++) lightDir[i] /= n; }
        if (moon) mix(sunCol, 0, .07 * k, .10 * k, .19 * k, 0, 0, 0); else mix(sunCol, sm(.02f, .4f, sy), 1.5 * k, .72 * k, .32 * k, 1.38, 1.19, .93);
        float r = w.rain, g = .22f * day + .012f;
        lerp(zenith, r * .85f, g * .75, g * .85, g); lerp(horizon, r * .85f, g * 1.3, g * 1.42, g * 1.6); lerp(amb, r * .5f, g * 1.7, g * 1.8, g * 2); for (int i = 0; i < 3; i++) sunCol[i] *= 1 - r * .92f;
        if (w.flash > 0) for (int i = 0; i < 3; i++) { amb[i] += w.flash * .8f; horizon[i] += w.flash * .4f; }
    }
    private void common(Shaders s, World w, boolean wet, boolean lava) {
        s.use().set("u_vp", vp).set("u_shadowMat", sm).set("u_tex", 0).set("u_shadow", 1).set("u_shadowOn", quality > 0 ? 1f : 0f).set("u_time", time % 1000).set("u_torch", .95f + .05f * (float) Math.sin(time * 7.3) * (float) Math.sin(time * 3.1))
                .set("u_sunDir", sunDir).set("u_sunDir2", lightDir).set("u_zenith", zenith).set("u_horizon", horizon).set("u_glow", glow).set("u_sunCol", sunCol).set("u_amb", amb).set("u_night", night).set("u_rain", w.rain)
                .set("u_camMod", (float) (camX % RIPPLE), (float) camY, (float) (camZ % RIPPLE));
        float far = w.view * 16 - 6;
        if (lava) s.set("u_fog", far, 1.4f, 1, 1).set("u_fogCol", .9f, .22f, .03f); else if (wet) { float k = amb[1] * 1.1f + .02f; s.set("u_fog", far, .075f, 1, 1).set("u_fogCol", .03f * k, .22f * k, .30f * k); }
        else s.set("u_fog", far, .0009f + w.rain * .006f, 1, 0).set("u_fogCol", 0f, 0f, 0f);
    }

    public void render(World w, float dt) {
        GL30 gl = Gdx.gl30; Player p = w.player;
        int sw = Gdx.graphics.getBackBufferWidth(), sh = Gdx.graphics.getBackBufferHeight();
        boolean post = quality > 0 || scale < 1; int rw = Math.max(16, Math.round(sw * scale)), rh = Math.max(16, Math.round(sh * scale));
        if (post) target(rw, rh);
        // camera
        camX = p.x; camY = p.y + p.eye(); camZ = p.z;
        float yaw = p.yaw, pitch = p.pitch, roll = 0;
        if (thirdPerson) { double d = 4.2; World.Hit h = w.ray(camX, camY, camZ, -p.lookX(), -p.lookY(), -p.lookZ(), 4.6, false); if (h != null) d = Math.max(.3, h.dist - .3); camX -= p.lookX() * d; camY -= p.lookY() * d; camZ -= p.lookZ() * d; }
        else if (bobbing && p.riding == null) { camY += Math.abs(Math.sin(p.walk)) * .055 * p.walkAmt; roll = (float) Math.sin(p.walk) * .35f * p.walkAmt; }
        if (p.hurtTime > 0) roll += p.hurtTime * 14;
        if (shake > 0) { yaw += (rnd.nextFloat() - .5f) * shake * .06f; pitch += (rnd.nextFloat() - .5f) * shake * .06f; }
        p.fov += ((p.sprinting ? 8 : 0) - p.fov - (p.bow > 0 ? p.bow * 12 : 0)) * Math.min(1, dt * 8);
        dir.set((float) (Math.sin(yaw) * Math.cos(pitch)), (float) Math.sin(pitch), (float) (Math.cos(yaw) * Math.cos(pitch)));
        upv.set((float) (-Math.sin(yaw) * Math.sin(pitch)), (float) Math.cos(pitch), (float) (-Math.cos(yaw) * Math.sin(pitch))).rotate(dir, roll);
        float far = Math.max(200, w.view * 16 * 1.5f + 100);
        proj.setToProjection(.06f, far, fov + p.fov, (float) sw / sh); view.setToLookAt(dir, upv); vp.set(proj).mul(view); inv.set(vp).inv(); frustum.update(inv);
        int eyeBlock = w.get(camX, camY - .02, camZ); boolean wet = eyeBlock == Blocks.WATER && !(camY - Math.floor(camY) > .9 && w.get(camX, camY + .5, camZ) != Blocks.WATER), lava = eyeBlock == Blocks.LAVA;

        daylight(w);
        ents.begin(); soft.begin();
        Models.draw(this, ents, w); things(w); sparks(w);
        gl.glActiveTexture(GL20.GL_TEXTURE0); gl.glBindTexture(GL30.GL_TEXTURE_2D_ARRAY, texArray);
        gl.glEnable(GL20.GL_DEPTH_TEST); gl.glDepthMask(true); gl.glDepthFunc(GL20.GL_LEQUAL); gl.glDisable(GL20.GL_BLEND); gl.glEnable(GL20.GL_CULL_FACE); gl.glDisable(GL20.GL_SCISSOR_TEST);
        ents.upload(); soft.upload();
        if (quality > 0) shadows(w);
        gl.glActiveTexture(GL20.GL_TEXTURE1); if (shadowTex == 0) makeShadow(); gl.glBindTexture(GL20.GL_TEXTURE_2D, shadowTex); gl.glActiveTexture(GL20.GL_TEXTURE0);

        gl.glBindFramebuffer(GL20.GL_FRAMEBUFFER, post ? fbo : screen()); gl.glViewport(0, 0, post ? rw : sw, post ? rh : sh);
        gl.glClearColor(0, 0, 0, 1); gl.glClear(GL20.GL_COLOR_BUFFER_BIT | GL20.GL_DEPTH_BUFFER_BIT);
        // chunks, near to far
        visible.clear(); drawnQuads = 0;
        for (Chunk c : w.chunks.values()) if (c.vao != 0 && c.maxY > 0) {
            float x = (float) (c.cx * 16 - camX), z = (float) (c.cz * 16 - camZ), y0 = (float) (c.minY - camY), y1 = (float) (c.maxY - camY);
            if (frustum.boundsInFrustum(x + 8, (y0 + y1) / 2, z + 8, 8.2f, (y1 - y0) / 2 + .2f, 8.2f)) { c.appear = (x + 8) * (x + 8) + (z + 8) * (z + 8); visible.add(c); }
        }
        visible.sort((a, b) -> Float.compare(a.appear, b.appear)); drawnChunks = visible.size();
        common(chunkS, w, wet, lava);
        for (Chunk c : visible) chunk(chunkS, c, 0, c.nOpaque);
        common(entS, w, wet, lava); entS.set("u_soft", 0f); ents.draw();
        common(cutS, w, wet, lava); gl.glDisable(GL20.GL_CULL_FACE);
        for (Chunk c : visible) chunk(cutS, c, c.nOpaque, c.nCutout);
        // sky behind everything
        common(skyS, w, wet, lava); skyS.set("u_inv", inv).set("u_moonDir", moonDir).set("u_cloudY", (float) (190 - camY)).set("u_dayT", (float) (w.time / World.DAY % 1)).set("u_camMod", (float) (camX % 100000), 0, (float) (camZ % 100000));
        gl.glDepthMask(false); full();
        gl.glEnable(GL20.GL_BLEND); gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        gl.glDepthMask(true); common(waterS, w, wet, lava);
        for (int i = visible.size() - 1; i >= 0; i--) { Chunk c = visible.get(i); chunk(waterS, c, c.nOpaque + c.nCutout, c.nWater); }
        gl.glDepthMask(false); common(entS, w, wet, lava); entS.set("u_soft", 1f); soft.draw();
        gl.glDepthMask(true); gl.glDisable(GL20.GL_BLEND); gl.glEnable(GL20.GL_CULL_FACE);
        if (!thirdPerson && !hideHand && !p.isDead()) hand(w, p, wet, lava, (float) sw / sh);
        gl.glDisable(GL20.GL_CULL_FACE); gl.glDisable(GL20.GL_DEPTH_TEST); gl.glDepthMask(false);
        if (post) finish(p, w, wet, sw, sh);
        gl.glDepthMask(true); gl.glBindVertexArray(0); gl.glUseProgram(0);
    }
    /** The window's own frame buffer (not 0 on every device). */
    private static int screen() { return 0; }
    private void full() { Gdx.gl30.glBindVertexArray(emptyVao); Gdx.gl30.glDrawArrays(GL20.GL_TRIANGLES, 0, 3); Gdx.gl30.glBindVertexArray(0); }
    private void chunk(Shaders s, Chunk c, int from, int n) {
        if (n <= 0) return;
        s.set("u_origin", (float) (c.cx * 16 - camX), (float) -camY, (float) (c.cz * 16 - camZ));
        Gdx.gl30.glBindVertexArray(c.vao); Gdx.gl30.glDrawElements(GL20.GL_TRIANGLES, n * 6, GL20.GL_UNSIGNED_INT, from * 24); drawnQuads += n;
    }

    // ---------- shadows ----------
    private void makeShadow() {
        GL30 gl = Gdx.gl30; shadowTex = gl.glGenTexture(); gl.glBindTexture(GL20.GL_TEXTURE_2D, shadowTex); int s = quality > 0 ? SHADOW : 4;
        gl.glTexImage2D(GL20.GL_TEXTURE_2D, 0, GL30.GL_DEPTH_COMPONENT24, s, s, 0, GL20.GL_DEPTH_COMPONENT, GL20.GL_UNSIGNED_INT, null);
        gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_MIN_FILTER, GL20.GL_LINEAR); gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_MAG_FILTER, GL20.GL_LINEAR);
        gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_WRAP_S, GL20.GL_CLAMP_TO_EDGE); gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_WRAP_T, GL20.GL_CLAMP_TO_EDGE);
        gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL30.GL_TEXTURE_COMPARE_MODE, GL30.GL_COMPARE_REF_TO_TEXTURE); gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL30.GL_TEXTURE_COMPARE_FUNC, GL20.GL_LEQUAL);
        shadowSize = s;
        if (s == 4) return;
        shadowFbo = gl.glGenFramebuffer(); gl.glBindFramebuffer(GL20.GL_FRAMEBUFFER, shadowFbo); gl.glFramebufferTexture2D(GL20.GL_FRAMEBUFFER, GL20.GL_DEPTH_ATTACHMENT, GL20.GL_TEXTURE_2D, shadowTex, 0);
        IntBuffer none = BufferUtils.newIntBuffer(1); none.put(GL20.GL_NONE).flip(); gl.glDrawBuffers(1, none); gl.glReadBuffer(GL20.GL_NONE);
    }
    private int shadowSize;
    private final Vector3 ld = new Vector3();
    private void shadows(World w) {
        GL30 gl = Gdx.gl30;
        if (shadowSize == 4) { gl.glDeleteTexture(shadowTex); shadowTex = 0; }
        if (shadowTex == 0) { gl.glActiveTexture(GL20.GL_TEXTURE1); makeShadow(); gl.glActiveTexture(GL20.GL_TEXTURE0); }
        // light space, snapped to whole texels of the world so that edges do not crawl
        float R = 60; ld.set(lightDir[0], lightDir[1], lightDir[2]);
        view.setToLookAt(new Vector3(-ld.x, -ld.y, -ld.z), Vector3.Z); float[] v = view.val; double texel = 2 * R / SHADOW;
        double cx = v[0] * camX + v[4] * camY + v[8] * camZ, cy = v[1] * camX + v[5] * camY + v[9] * camZ;
        float ox = (float) (cx - Math.floor(cx / texel) * texel), oy = (float) (cy - Math.floor(cy / texel) * texel);
        tmp.setToOrtho(-R - ox, R - ox, -R - oy, R - oy, -140, 140); sm.set(tmp).mul(view);
        gl.glBindFramebuffer(GL20.GL_FRAMEBUFFER, shadowFbo); gl.glViewport(0, 0, SHADOW, SHADOW); gl.glClear(GL20.GL_DEPTH_BUFFER_BIT);
        gl.glEnable(GL20.GL_POLYGON_OFFSET_FILL); gl.glPolygonOffset(1.6f, 3f); gl.glDisable(GL20.GL_CULL_FACE);
        depthS.use().set("u_vp", sm).set("u_shadowMat", sm).set("u_tex", 0).set("u_time", time % 1000).set("u_camMod", (float) (camX % RIPPLE), (float) camY, (float) (camZ % RIPPLE));
        for (Chunk c : w.chunks.values()) if (c.vao != 0) {
            double x = c.cx * 16 + 8 - camX, z = c.cz * 16 + 8 - camZ, y = Math.max(0, c.maxY) - camY; // skip what cannot reach the lit square
            double lx = v[0] * x + v[8] * z, ly = v[1] * x + v[9] * z; if (Math.abs(lx) > R + 14 + Math.abs(v[4]) * 70 || Math.abs(ly) > R + 14 + Math.abs(v[5]) * 70) continue;
            int q = drawnQuads; chunk(depthS, c, 0, c.nOpaque + c.nCutout); drawnQuads = q;
        }
        depthEnt.use().set("u_vp", sm).set("u_shadowMat", sm).set("u_tex", 0); ents.draw();
        gl.glDisable(GL20.GL_POLYGON_OFFSET_FILL); gl.glEnable(GL20.GL_CULL_FACE);
    }

    // ---------- finishing ----------
    private int tex(int w, int h) { GL30 gl = Gdx.gl30; int t = gl.glGenTexture(); gl.glBindTexture(GL20.GL_TEXTURE_2D, t); gl.glTexImage2D(GL20.GL_TEXTURE_2D, 0, GL30.GL_RGBA8, w, h, 0, GL20.GL_RGBA, GL20.GL_UNSIGNED_BYTE, null); gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_MIN_FILTER, GL20.GL_LINEAR); gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_MAG_FILTER, GL20.GL_LINEAR); gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_WRAP_S, GL20.GL_CLAMP_TO_EDGE); gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_WRAP_T, GL20.GL_CLAMP_TO_EDGE); return t; }
    private void dropTarget() { GL30 gl = Gdx.gl30; if (fbo == 0) return; gl.glDeleteFramebuffer(fbo); gl.glDeleteTexture(colorTex); gl.glDeleteRenderbuffer(depthRb); for (int i = 0; i < 2; i++) { gl.glDeleteFramebuffer(bloomFbo[i]); gl.glDeleteTexture(bloomTex[i]); } fbo = 0; }
    private void target(int w, int h) {
        if (fbo != 0 && bw == w && bh == h) return;
        dropTarget(); GL30 gl = Gdx.gl30; bw = w; bh = h; gl.glActiveTexture(GL20.GL_TEXTURE2);
        colorTex = tex(w, h); fbo = gl.glGenFramebuffer(); gl.glBindFramebuffer(GL20.GL_FRAMEBUFFER, fbo); gl.glFramebufferTexture2D(GL20.GL_FRAMEBUFFER, GL20.GL_COLOR_ATTACHMENT0, GL20.GL_TEXTURE_2D, colorTex, 0);
        depthRb = gl.glGenRenderbuffer(); gl.glBindRenderbuffer(GL20.GL_RENDERBUFFER, depthRb); gl.glRenderbufferStorage(GL20.GL_RENDERBUFFER, GL30.GL_DEPTH_COMPONENT24, w, h); gl.glFramebufferRenderbuffer(GL20.GL_FRAMEBUFFER, GL20.GL_DEPTH_ATTACHMENT, GL20.GL_RENDERBUFFER, depthRb);
        for (int i = 0; i < 2; i++) { bloomTex[i] = tex(Math.max(1, w / 4), Math.max(1, h / 4)); bloomFbo[i] = gl.glGenFramebuffer(); gl.glBindFramebuffer(GL20.GL_FRAMEBUFFER, bloomFbo[i]); gl.glFramebufferTexture2D(GL20.GL_FRAMEBUFFER, GL20.GL_COLOR_ATTACHMENT0, GL20.GL_TEXTURE_2D, bloomTex[i], 0); }
        int st = gl.glCheckFramebufferStatus(GL20.GL_FRAMEBUFFER); if (st != GL20.GL_FRAMEBUFFER_COMPLETE) throw new IllegalStateException("frame buffer " + st);
        gl.glActiveTexture(GL20.GL_TEXTURE0);
    }
    private void finish(Player p, World w, boolean wet, int sw, int sh) {
        GL30 gl = Gdx.gl30; gl.glActiveTexture(GL20.GL_TEXTURE2); boolean bloom = quality > 1;
        if (bloom) {
            gl.glViewport(0, 0, Math.max(1, bw / 4), Math.max(1, bh / 4));
            gl.glBindFramebuffer(GL20.GL_FRAMEBUFFER, bloomFbo[0]); gl.glBindTexture(GL20.GL_TEXTURE_2D, colorTex); brightS.use().set("u_src", 2).set("u_px", 1f / bw, 1f / bh); full();
            for (int i = 0; i < 4; i++) { gl.glBindFramebuffer(GL20.GL_FRAMEBUFFER, bloomFbo[1 - i % 2]); gl.glBindTexture(GL20.GL_TEXTURE_2D, bloomTex[i % 2]); float k = i < 2 ? 1 : 2.2f; blurS.use().set("u_src", 2).set("u_px", i % 2 == 0 ? 4f * k / bw : 0, i % 2 == 0 ? 0 : 4f * k / bh); full(); }
        }
        gl.glBindFramebuffer(GL20.GL_FRAMEBUFFER, screen()); gl.glViewport(0, 0, sw, sh);
        gl.glActiveTexture(GL20.GL_TEXTURE3); gl.glBindTexture(GL20.GL_TEXTURE_2D, bloom ? bloomTex[0] : 0); gl.glActiveTexture(GL20.GL_TEXTURE2); gl.glBindTexture(GL20.GL_TEXTURE_2D, colorTex);
        postS.use().set("u_src", 2).set("u_bloom", 3).set("u_bloomK", bloom ? .38f : 0f).set("u_time", time % 1000).set("u_wet", wet ? 1f : 0f);
        float low = !p.creative && p.hp < 6 ? (6 - p.hp) / 6 * (.35f + .1f * (float) Math.sin(time * 5)) : 0; float a = Math.max(low, p.hurtTime * 1.1f);
        if (p.poison > 0) postS.set("u_over", .25f, .5f, .1f, .5f); else postS.set("u_over", .6f, .03f, .02f, a);
        full(); gl.glActiveTexture(GL20.GL_TEXTURE0);
    }

    // ---------- items, arrows, crumbs, the hand ----------
    void lightAt(Batch3D b, World w, double x, double y, double z, float glowing) { b.light(w.skyLight(x, y, z) / 15f, w.blockLight(x, y, z) / 15f, glowing); }
    public int tintAt(World w, double x, double z) { Chunk c = w.chunk(Entity.fl(x) >> 4, Entity.fl(z) >> 4); float t = c == null ? .5f : (c.tint[(Entity.fl(z) & 15) << 4 | Entity.fl(x) & 15] & 255) / 255f; int dry = 0xB89F5E, lush = 0x679840, cold = 0x588664; return (t < .59f ? Tex.mix(dry, lush, t / .59f) : Tex.mix(lush, cold, (t - .59f) / .41f)) & 0xffffff; }
    private final Matrix4 m = new Matrix4();
    void item(Batch3D b, Matrix4 at, int id, int tint) { if (id >= 256) b.sprite(at, Items.get(id).icon, 0xffffff); else b.block(at, id, tint); }
    private void things(World w) {
        Player p = w.player;
        for (Drop d : w.drops) {
            ents.rgb(0xffffff, 1); lightAt(ents, w, d.x, d.y + .3, d.z, 0); int n = d.s.n > 32 ? 3 : d.s.n > 1 ? 2 : 1;
            for (int i = 0; i < n; i++) { m.setToTranslation((float) (d.x - camX) + i * .07f, (float) (d.y - camY) + .24f + i * .05f + (float) Math.sin(d.age * 2.4) * .05f, (float) (d.z - camZ) + i * .05f).rotateRad(Vector3.Y, d.age * 1.3f).scale(d.s.id < 256 ? .26f : .38f, d.s.id < 256 ? .26f : .38f, d.s.id < 256 ? .26f : .38f); item(ents, m, d.s.id, tintAt(w, d.x, d.z)); }
        }
        for (Shot s : w.shots) {
            ents.rgb(0xffffff, 1); lightAt(ents, w, s.x, s.y + .1, s.z, 0); m.setToTranslation((float) (s.x - camX), (float) (s.y - camY), (float) (s.z - camZ)).rotateRad(Vector3.Y, s.yaw).rotateRad(Vector3.X, -s.pitch);
            if (s.rock) { m.rotateRad(Vector3.X, s.age * 6).scale(.7f, .7f, .7f); ents.block(m, Blocks.SLATE, 0); } else { ents.box(m, -.5f, -.5f, -9, .5f, .5f, 4, STICK, STICK); ents.box(m, -1, -1, 3, 1, 1, 6, FLINT_T, FLINT_T); }
        }
        if (p.fishing >= 0) {
            ents.rgb(0xff5040, 1); lightAt(ents, w, p.bobX, p.bobY + .5, p.bobZ, 0); float dip = p.biting() ? -.22f + (float) Math.sin(time * 22) * .05f : (float) Math.sin(time * 2) * .03f;
            float bx = (float) (p.bobX - camX), by = (float) (p.bobY - camY) + dip, bz = (float) (p.bobZ - camZ);
            m.setToTranslation(bx, by, bz); ents.box(m, -1.5f, -1, -1.5f, 1.5f, 2, 1.5f, WHITE, WHITE); ents.rgb(0xf0f0f0, 1);
            float rx = (float) -Math.cos(p.yaw) * .35f + (float) p.lookX() * .8f, ry = (float) p.lookY() * .8f + .1f, rz = (float) Math.sin(p.yaw) * .35f + (float) p.lookZ() * .8f; if (!thirdPerson) seg(rx, ry, rz, bx, by + .1f, bz, .008f);
        }
        World.Hit t = p.target;
        if (t != null && !p.isDead() && !hideHand) {
            float[] bx = OUT; int n = w.boxes(t.x, t.y, t.z, t.id, bx); float x = (float) (t.x - camX), y = (float) (t.y - camY), z = (float) (t.z - camZ);
            ents.rgb(0x14100c, 1); ents.light(0, 0, 1);
            for (int k = 0; k < n; k++) { int o = k * 6; float e = .004f, x0 = x + bx[o] / 16 - e, y0 = y + bx[o + 1] / 16 - e, z0 = z + bx[o + 2] / 16 - e, x1 = x + bx[o + 3] / 16 + e, y1 = y + bx[o + 4] / 16 + e, z1 = z + bx[o + 5] / 16 + e, h = .0045f + (float) t.dist * .0012f;
                for (int i = 0; i < 4; i++) { float a = (i & 1) == 0 ? x0 : x1, b = (i & 2) == 0 ? y0 : y1, c = (i & 1) == 0 ? z0 : z1, d = (i & 2) == 0 ? z0 : z1; bar(x0, b, c, x1, b, c, h); bar(a, y0, d, a, y1, d, h); bar(a, b, z0, a, b, z1, h); } }
            if (p.digProgress > 0) { // cracks
                soft.rgb(0xffffff, .85f); soft.light(0, 0, 0); m.setToTranslation(x + .5f, y + .5f, z + .5f); int tex = CRACK[Math.min(4, (int) (p.digProgress * 5))];
                for (int k = 0; k < n; k++) { int o = k * 6; soft.box(m, bx[o] - 8.06f, bx[o + 1] - 8.06f, bx[o + 2] - 8.06f, bx[o + 3] - 7.94f, bx[o + 4] - 7.94f, bx[o + 5] - 7.94f, tex, tex); }
            }
        }
    }
    private static final float[] OUT = new float[60];
    private static final int STICK = Tex.id("log_oak"), FLINT_T = Tex.id("stone"), WHITE = Tex.id("white"), SOFT = Tex.id("soft"), SKIN = Tex.id("m_skin"), SLEEVE = Tex.id("m_vest");
    private static final int[] CRACK = {Tex.id("crack0"), Tex.id("crack1"), Tex.id("crack2"), Tex.id("crack3"), Tex.id("crack4")};
    private void bar(float x0, float y0, float z0, float x1, float y1, float z1, float h) { m.idt(); ents.box(m, (x0 - h) * 16, (y0 - h) * 16, (z0 - h) * 16, (x1 + h) * 16, (y1 + h) * 16, (z1 + h) * 16, WHITE, WHITE); }
    private void seg(float x0, float y0, float z0, float x1, float y1, float z1, float h) { for (int i = 0; i < 2; i++) { float a = i == 0 ? h : 0, b = i == 0 ? 0 : h; for (int k = 0; k < 2; k++) { float s = k == 0 ? 1 : -1; ents.vert(x0 - a * s, y0 - b * s, z0, 0, 0, WHITE, 0, 1, 0); ents.vert(x1 - a * s, y1 - b * s, z1, 0, 0, WHITE, 0, 1, 0); ents.vert(x1 + a * s, y1 + b * s, z1, 0, 0, WHITE, 0, 1, 0); ents.vert(x0 + a * s, y0 + b * s, z0, 0, 0, WHITE, 0, 1, 0); } } }

    private void sparks(World w) {
        float rx = (float) -Math.cos(w.player.yaw), rz = (float) Math.sin(w.player.yaw), ux = upv.x, uy = upv.y, uz = upv.z;
        for (Bit p : bits) {
            Batch3D b = p.soft ? soft : ents; float s = p.size, k = p.life / p.max; if (p.soft) s *= 1.4f - k * .6f; b.rgb(p.rgb, p.soft ? k * .85f : 1);
            boolean fire = p.soft && (p.rgb >> 16) > 240 && (p.rgb & 255) < 100; lightAt(b, w, p.x, p.y, p.z, fire ? 1 : 0);
            float x = (float) (p.x - camX), y = (float) (p.y - camY), z = (float) (p.z - camZ), u0 = p.soft ? 0 : p.u, v0 = p.soft ? 0 : p.v, d = p.soft ? 1 : .125f; int t = p.soft ? SOFT : p.tex;
            quad(b, x, y, z, rx * s, 0, rz * s, ux * s, uy * s, uz * s, u0, v0, d, t);
        }
        if (w.rain > .05f) { // rain and snow fall around the player only
            Random r = new Random(5); int n = (int) ((quality == 0 ? 160 : 420) * w.rain); Chunk c = w.chunk(Entity.fl(camX) >> 4, Entity.fl(camZ) >> 4); int bio = c == null ? 0 : c.biome[(Entity.fl(camZ) & 15) << 4 | Entity.fl(camX) & 15];
            boolean snow = bio == WorldGen.PEAK || bio == WorldGen.PINES || camY > 84, dry = bio == WorldGen.DESERT;
            if (!dry) for (int i = 0; i < n; i++) {
                double px = r.nextDouble() * 24, pz = r.nextDouble() * 24, sp = snow ? 1.6 : 17, py = r.nextDouble() * 18 - time * sp * (.9 + r.nextDouble() * .2);
                if (snow) { px += Math.sin(time + i) * .5; pz += Math.cos(time * .8 + i) * .5; }
                double x = camX - 12 + mod(px - camX, 24), y = camY - 7 + mod(py - camY, 18), z = camZ - 12 + mod(pz - camZ, 24);
                if (w.skyLight(x, y, z) < 15) continue;
                soft.rgb(snow ? 0xffffff : 0xa9c6da, snow ? .9f : .42f); soft.light(.9f, 0, snow ? .1f : .1f); float a = (float) (x - camX), b = (float) (y - camY), d = (float) (z - camZ);
                if (snow) quad(soft, a, b, d, rx * .05f, 0, rz * .05f, ux * .05f, uy * .05f, uz * .05f, 0, 0, 1, SOFT); else quad(soft, a, b, d, rx * .012f, 0, rz * .012f, 0, .38f, 0, 0, 0, 1, WHITE);
            }
        }
    }
    private static double mod(double a, double b) { double r = a % b; return r < 0 ? r + b : r; }
    private static void quad(Batch3D b, float x, float y, float z, float rx, float ry, float rz, float ux, float uy, float uz, float u, float v, float d, int t) {
        b.vert(x - rx - ux, y - ry - uy, z - rz - uz, u, v + d, t, 0, 1, 0); b.vert(x + rx - ux, y + ry - uy, z + rz - uz, u + d, v + d, t, 0, 1, 0); b.vert(x + rx + ux, y + ry + uy, z + rz + uz, u + d, v, t, 0, 1, 0); b.vert(x - rx + ux, y - ry + uy, z - rz + uz, u, v, t, 0, 1, 0);
    }
    private float handYaw, handPitch, equip; private int lastHeld = -1;
    private void hand(World w, Player p, boolean wet, boolean lava, float aspect) {
        GL30 gl = Gdx.gl30; gl.glClear(GL20.GL_DEPTH_BUFFER_BIT);
        int id = p.held(); if (id != lastHeld) { lastHeld = id; equip = 1; } equip = Math.max(0, equip - Gdx.graphics.getDeltaTime() * 5);
        handYaw += Mob.wrap(p.yaw - handYaw) * .35f; handPitch += (p.pitch - handPitch) * .35f;
        hand.begin(); hand.rgb(0xffffff, 1); lightAt(hand, w, camX, camY, camZ, 0);
        float sw = p.swing, s1 = (float) Math.sin(sw * sw * Math.PI), s2 = (float) Math.sin(Math.sqrt(sw) * Math.PI), bx = (float) Math.sin(p.walk) * .022f * p.walkAmt, by = -(float) Math.abs(Math.cos(p.walk)) * .022f * p.walkAmt;
        Matrix4 h = new Matrix4(); // eye space: x right, y up, -z forward
        h.translate(.50f + bx - s2 * .18f + Mob.wrap(p.yaw - handYaw) * .25f, -.47f + by + s2 * .10f - equip * .45f - (p.pitch - handPitch) * .25f, -.98f - s1 * .12f);
        if (p.bow > 0) h.translate(-.16f, .12f, .05f * p.bow);
        if (id == 0) { h.rotate(Vector3.Y, 18 + s2 * 34).rotate(Vector3.X, -66 - s2 * 26).rotate(Vector3.Z, 8); h.scale(.78f, .78f, .78f); hand.box(h, -1.9f, -12, -1.9f, 1.9f, 1.5f, 1.9f, SLEEVE, SLEEVE); hand.box(h, -1.6f, 1.4f, -1.6f, 1.6f, 5, 1.6f, SKIN, SKIN); }
        else if (id < 256 && Blocks.get(id).shape != Blocks.CROSS && Blocks.get(id).shape != Blocks.LADDER) { if (id == Blocks.TORCHB) { h.translate(0, .16f, 0); hand.light(0, 1, 1); } h.rotate(Vector3.Y, 38 + s2 * 30).rotate(Vector3.X, 6 - s2 * 40).scale(id == Blocks.TORCHB ? .62f : .36f, id == Blocks.TORCHB ? .62f : .36f, id == Blocks.TORCHB ? .62f : .36f); hand.block(h, id, tintAt(w, p.x, p.z)); }
        else { h.translate(.04f, .10f, .02f); h.rotate(Vector3.Y, -62 + s2 * 24).rotate(Vector3.Z, 14 - s2 * 62).rotate(Vector3.X, 4); if (p.bow > 0) h.rotate(Vector3.Z, 30); h.scale(.40f, .40f, .40f); item(hand, h, id, tintAt(w, p.x, p.z)); }
        hand.upload();
        proj.setToProjection(.03f, 10, 62, aspect); handVp.set(proj); // light still comes from the world, so turn the normals' light into eye space
        common(entS, w, false, false); float[] v = view.setToLookAt(dir, upv).val; float a = lightDir[0], b = lightDir[1], c = lightDir[2];
        entS.set("u_vp", handVp).set("u_soft", 0f).set("u_shadowOn", 0f).set("u_sunDir2", v[0] * a + v[4] * b + v[8] * c, v[1] * a + v[5] * b + v[9] * c, v[2] * a + v[6] * b + v[10] * c);
        if (quality > 0) { World.Hit sh = w.ray(p.x, camY, p.z, a, b, c, 24, false); if (sh != null) entS.set("u_sunCol", 0f, 0f, 0f); }
        hand.draw();
    }
    /** False after the phone threw the pictures away while the app slept. */
    public boolean alive() { return Gdx.gl.glIsTexture(texArray); }
    public void dispose() {
        GL30 gl = Gdx.gl30; for (Shaders s : new Shaders[]{chunkS, cutS, waterS, depthS, depthEnt, entS, skyS, brightS, blurS, postS}) s.dispose();
        dropTarget(); gl.glDeleteTexture(texArray); if (shadowTex != 0) gl.glDeleteTexture(shadowTex); if (shadowFbo != 0) gl.glDeleteFramebuffer(shadowFbo); gl.glDeleteBuffer(ibo); gl.glDeleteVertexArrays(1, new int[]{emptyVao}, 0); ents.dispose(); soft.dispose(); hand.dispose();
    }
}
