package krd.berdistan;

import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Vector3;

/** Bodies of all creatures, built from boxes. Front is +z, sizes in 1/16 block. */
final class Models {
    private static int t(String n) { return Tex.id("m_" + n); }
    private static final int SHEEP = t("sheep"), SHEARED = t("sheared"), SHEEPF = t("sheepface"), GOAT = t("goat"), GOATF = t("goatface"), HORN = t("horn"), HORSE = t("horse"), HORSEF = t("horseface"), MANE = t("mane"),
            KEW = t("kew"), KEWF = t("kewface"), BEAK = t("beak"), DOG = t("dog"), DOGF = t("dogface"), WOLF = t("wolf"), WOLFF = t("wolfface"), SCORP = t("scorpion"), SCORPF = t("scorpionface"), SHADE = t("shade"), SHADEF = t("shadeface"),
            DIV = t("div"), DIVL = t("divlava"), DIVF = t("divface"), SKIN = t("skin"), MANF = t("manface"), WOMF = t("womanface"), JAM = t("jamana"), SHAR = t("sharwal"), SASH = t("sash"), DRESS = t("dress"), VEST = t("vest"), SHOE = t("shoe"),
            LOG = Tex.id("log_oak"), ROPE = Tex.id("plank_pop"), RED = Tex.id("wool_red"), LEATHER = Tex.id("keg");
    private static final Matrix4 B = new Matrix4(), P = new Matrix4();
    private static Batch3D b;

    /** Starts a part that turns about a joint (in 1/16). */
    private static Matrix4 at(float x, float y, float z, float rx, float ry, float rz) { P.set(B).translate(x / 16, y / 16, z / 16); if (ry != 0) P.rotateRad(Vector3.Y, ry); if (rx != 0) P.rotateRad(Vector3.X, rx); if (rz != 0) P.rotateRad(Vector3.Z, rz); return P; }
    private static void box(float x, float y, float z, float w, float h, float d, int tex, int front) { b.box(P, x - w / 2, y, z - d / 2, x + w / 2, y + h, z + d / 2, tex, front); }
    private static void legs(float x, float z, float top, float w, float swing, int tex, int foot) {
        for (int i = 0; i < 4; i++) { float s = ((i & 1) == 0) == (i < 2) ? swing : -swing; at((i & 1) == 0 ? -x : x, top, i < 2 ? z : -z, s, 0, 0); box(0, -top, 0, w, top, w, tex, tex); if (foot >= 0) box(0, -top, 0, w + .3f, top * .22f, w + .3f, foot, foot); }
    }

    static void draw(Renderer r, Batch3D batch, World w) {
        b = batch;
        for (Mob m : w.mobs) if (m.dist2(w.player) < 90 * 90) {
            float d = (float) ((m.x - r.camX) * (m.x - r.camX) + (m.z - r.camZ) * (m.z - r.camZ)); if (d > 9 && !ahead(w.player, m, r)) continue;
            b.rgb(m.hurtTime > .2f ? 0xff7a6a : 0xffffff, 1); r.lightAt(b, w, m.x, m.y + m.h * .6, m.z, m.type == Mob.SHADE ? .16f : 0);
            B.setToTranslation((float) (m.x - r.camX), (float) (m.y - r.camY), (float) (m.z - r.camZ)).rotateRad(Vector3.Y, m.yaw).scale(m.scale(), m.scale(), m.scale()); creature(m, r);
        }
        Player p = w.player;
        if (r.thirdPerson) {
            b.rgb(p.hurtTime > .2f ? 0xff7a6a : 0xffffff, 1); r.lightAt(b, w, p.x, p.y + 1, p.z, 0); B.setToTranslation((float) (p.x - r.camX), (float) (p.y - r.camY), (float) (p.z - r.camZ)).rotateRad(Vector3.Y, p.yaw);
            person(false, (float) Math.sin(p.walk) * .75f * p.walkAmt, -p.pitch, 0, p.swing, p.riding != null, p.armor == null ? -1 : p.armor.id - Items.ARMOR_LEATHER);
            if (p.held() != 0) { at(-6, 23, 0, p.swing > 0 ? -(float) Math.sin(p.swing * 3.14) * 1.4f : -(float) Math.sin(p.walk) * .75f * p.walkAmt - .3f, 0, 0).translate(0, -.72f, .22f).rotate(Vector3.Y, 90).rotate(Vector3.Z, 20).scale(p.held() < 256 ? .3f : .55f, p.held() < 256 ? .3f : .55f, p.held() < 256 ? .3f : .55f); r.item(b, P, p.held(), r.tintAt(w, p.x, p.z)); }
        }
    }
    private static boolean ahead(Player p, Mob m, Renderer r) { double dx = m.x - r.camX, dz = m.z - r.camZ, f = dx * Math.sin(p.yaw) + dz * Math.cos(p.yaw); return f > -4 || Math.abs(p.pitch) > .8f; }

    private static void person(boolean woman, float swing, float headX, float headY, float hit, boolean sits, int armor) {
        int[] plate = {LEATHER, Tex.id("bl_copper"), Tex.id("bl_iron"), Tex.id("bl_turq")};
        float leg = sits ? -1.4f : swing;
        for (int i = 0; i < 2; i++) { at(i == 0 ? -2.1f : 2.1f, 12, 0, i == 0 ? leg : sits ? leg : -leg, 0, sits ? i == 0 ? -.3f : .3f : 0); if (!woman) box(0, -10, 0, 4.6f, 10, 5, SHAR, SHAR); else box(0, -10, 0, 4, 10, 4, DRESS, DRESS); box(0, -12, .6f, 4, 2.4f, 5.4f, SHOE, SHOE); }
        at(0, 12, 0, 0, 0, 0);
        if (woman) { box(0, -9, 0, 9.6f, 10, 6.4f, DRESS, DRESS); box(0, 0, 0, 8, 12, 4.4f, DRESS, DRESS); box(0, 1, 0, 8.4f, 2, 4.8f, SASH, SASH); }
        else { box(0, 0, 0, 8.2f, 12, 4.4f, VEST, VEST); box(0, -.4f, 0, 9, 3.6f, 5.2f, SASH, SASH); }
        if (armor >= 0) box(0, 3, 0, 9, 9, 5.4f, plate[armor], plate[armor]);
        for (int i = 0; i < 2; i++) { float a = i == 0 ? -swing : swing; if (i == 0 && hit > 0) a = -(float) Math.sin(hit * 3.14) * 1.4f; at(i == 0 ? -6 : 6, 23, 0, a, 0, i == 0 ? -.06f : .06f); box(0, -7, 0, 3.8f, 8, 4, woman ? DRESS : VEST, woman ? DRESS : VEST); box(0, -11, 0, 3.2f, 4.2f, 3.4f, SKIN, SKIN); }
        at(0, 24, 0, headX, headY, 0); box(0, 0, 0, 7.4f, 7.6f, 7.4f, SKIN, woman ? WOMF : MANF);
        if (woman) { box(0, 5, -.4f, 8.2f, 3.4f, 8, RED, RED); box(0, -4, -3.8f, 7.6f, 10, 1.4f, RED, RED); } else { box(0, 5.6f, 0, 8.6f, 3, 8.6f, JAM, JAM); box(.6f, 7.8f, -.3f, 6.6f, 2, 6.6f, JAM, JAM); box(3.6f, 1.6f, -3, 1.6f, 5, 2.2f, JAM, JAM); }
    }

    private static void creature(Mob m, Renderer r) {
        float sw = (float) Math.sin(m.walk) * .7f * m.walkAmt, hy = m.headYaw, hit = m.attackAnim;
        switch (m.type) {
            case Mob.SHEEP: { int wool = m.sheared > 0 ? SHEARED : SHEEP; float f = m.sheared > 0 ? 0 : 1.4f; legs(3.2f, 5, 8, 3, sw, SHEEPF, -1); at(0, 8, 0, 0, 0, 0); box(0, -1 - f / 2, 0, 9 + f * 2, 9 + f, 15 + f, wool, wool); at(0, 15, 8, m.sheared > 0 || m.walkAmt > .1f ? 0 : .35f, hy, 0); box(0, -3, 2, 5.4f, 6.4f, 6.4f, SHEEP, SHEEP); P.translate(0, 0, .001f); box(0, -3.4f, 4, 4.6f, 5.6f, 5, SHEEPF, SHEEPF); box(-3.6f, 0, 1.6f, 3, 1.4f, 1.6f, SHEEPF, SHEEPF); box(3.6f, 0, 1.6f, 3, 1.4f, 1.6f, SHEEPF, SHEEPF); at(0, 14, -8, .5f, 0, 0); box(0, -5, 0, 3, 6, 2.4f, wool, wool); break; }
            case Mob.GOAT: { legs(2.6f, 5, 8, 2.4f, sw, GOAT, HORN); at(0, 8, 0, 0, 0, 0); box(0, -.6f, 0, 7.6f, 8, 14, GOAT, GOAT); at(0, 14, 6, -.5f, hy, 0); box(0, -1, 1, 3.6f, 7, 4, GOAT, GOAT); at(0, 18, 8, 0, hy, 0); box(0, -1, 1.5f, 4.4f, 5, 7, GOAT, GOATF); box(0, -4, 4, 1.4f, 3.4f, 1.4f, MANE, MANE); box(-3, 2, 0, 2.6f, 1.2f, 1.6f, GOAT, GOAT); box(3, 2, 0, 2.6f, 1.2f, 1.6f, GOAT, GOAT); at(-1.3f, 22, 8, -.8f, hy, .18f); box(0, 0, 0, 1.4f, 7, 1.8f, HORN, HORN); at(1.3f, 22, 8, -.8f, hy, -.18f); box(0, 0, 0, 1.4f, 7, 1.8f, HORN, HORN); break; }
            case Mob.HORSE: { legs(3.4f, 8, 13, 3.2f, sw, HORSE, MANE); at(0, 13, 0, 0, 0, 0); box(0, -1, 0, 10, 10, 22, HORSE, HORSE); if (m.saddled) { box(0, 8.2f, 0, 11, 1.4f, 9, SASH, SASH); box(0, 9.4f, 0, 7, 1.4f, 7, LEATHER, LEATHER); box(0, 10.6f, -3, 7, 2, 1.4f, LEATHER, LEATHER); }
                at(0, 20, 9, .55f, hy * .6f, 0); box(0, -2, 0, 5, 13, 6.4f, HORSE, HORSE); box(0, -1, -3.6f, 1.6f, 14, 2, MANE, MANE); at(0, 30, 15, .35f, hy, 0); box(0, -2, 2, 5, 6, 11, HORSE, HORSEF); box(-1.6f, 4, -2, 1.4f, 3, 1.4f, HORSE, HORSE); box(1.6f, 4, -2, 1.4f, 3, 1.4f, HORSE, HORSE); at(0, 21, -11, .35f + sw * .1f, 0, 0); box(0, -11, 0, 2.6f, 12, 2.6f, MANE, MANE); break; }
            case Mob.KEW: { float fl = m.onGround ? 0 : (float) Math.sin(m.age * 30) * .9f; for (int i = 0; i < 2; i++) { at(i == 0 ? -1.2f : 1.2f, 3, 0, i == 0 ? sw : -sw, 0, 0); box(0, -3, 0, .8f, 3, .8f, BEAK, BEAK); box(0, -3, .6f, 1.4f, .5f, 2, BEAK, BEAK); } at(0, 3, 0, -.1f, 0, 0); box(0, 0, 0, 4.4f, 4.4f, 7, KEW, KEW); at(0, 5, -3.6f, .4f, 0, 0); box(0, 0, -1.4f, 2.8f, 1.2f, 3, KEW, KEW); at(-2.3f, 6.6f, 0, 0, 0, -.1f - Math.abs(fl)); box(-.3f, -3.4f, 0, .8f, 3.6f, 5.4f, KEW, KEW); at(2.3f, 6.6f, 0, 0, 0, .1f + Math.abs(fl)); box(.3f, -3.4f, 0, .8f, 3.6f, 5.4f, KEW, KEW); at(0, 7, 3, 0, hy, 0); box(0, -1, .4f, 2.8f, 4, 2.8f, KEW, KEWF); box(0, 1, 2.4f, 1, .9f, 1.6f, BEAK, BEAK); break; }
            case Mob.DOG: case Mob.WOLF: { boolean d = m.type == Mob.DOG; int f = d ? DOG : WOLF, ff = d ? DOGF : WOLFF; float sit = m.sitting ? .55f : 0; if (m.sitting) { B.translate(0, -.16f, 0); at(0, 7, 0, 0, 0, 0); } legs(2.2f, 4.6f, 7, 2.4f, sw, f, -1); at(0, 7, 0, -sit * .6f, 0, 0); box(0, -.6f, 0, 6.4f, 6, 12, f, f); box(0, 0, 4, 7.6f, 7, 6, f, f); at(0, 12, 7.4f, hit > 0 ? -.4f * hit : 0, hy, 0); box(0, -2, 1, 6, 5.6f, 5, f, ff); box(0, -1.8f, 4.6f, 3, 2.6f, 3.4f, d ? MANE : f, MANE); at(-2, 15.4f, 8, 0, hy, .15f); box(0, 0, 0, 1.8f, 2.6f, 1.2f, d ? MANE : f, f); at(2, 15.4f, 8, 0, hy, -.15f); box(0, 0, 0, 1.8f, 2.6f, 1.2f, d ? MANE : f, f);
                if (m.tamed) { at(0, 10.4f, 6.8f, .2f, 0, 0); box(0, 0, 0, 6.8f, 1.4f, 4, SASH, SASH); } at(0, 11, -5.8f, d ? -2.4f : -.9f, (float) Math.sin(m.age * (m.tamed ? 12 : 3)) * .35f, 0); box(0, 0, 0, 1.9f, 7, 1.9f, f, f); break; }
            case Mob.SCORPION: { for (int i = 0; i < 8; i++) { float s = i < 4 ? -1 : 1, k = i % 4; at(s * 4, 4, 4.5f - k * 3, 0, (float) Math.sin(m.walk * 2 + k * 1.6f + (i < 4 ? 0 : 3)) * .35f * m.walkAmt, s * -.55f); box(s * 3, -.6f, 0, 7, 1.1f, 1.1f, SCORP, SCORP); } at(0, 2.6f, 0, 0, 0, 0); box(0, 0, 1, 8, 3.6f, 10, SCORP, SCORP); box(0, .3f, 7, 6.4f, 3, 3.4f, SCORP, SCORPF);
                for (int i = 0; i < 2; i++) { float s = i == 0 ? -1 : 1; at(s * 3.6f, 4, 7, 0, s * (.5f - hit * .5f), 0); box(0, -.8f, 3, 1.6f, 1.6f, 6, SCORP, SCORP); box(s * .8f, -1.4f, 7.6f, 3.6f, 2.6f, 4.6f, SCORP, SCORP); }
                at(0, 5, -4, -.4f, 0, 0); Matrix4 q = P; for (int i = 0; i < 5; i++) { box(0, -1.2f, -2, 3 - i * .3f, 2.4f, 4.4f, SCORP, SCORP); q.translate(0, .02f, -4 / 16f).rotateRad(Vector3.X, .62f + hit * .12f); } box(0, -.8f, -1.6f, 1.2f, 1.4f, 4, MANE, MANE); break; }
            case Mob.SHADE: { float bob = (float) Math.sin(m.age * 2.2f) * 1.4f; B.translate(0, bob / 16 + .12f, 0); at(0, 0, 0, 0, 0, 0); for (int i = 0; i < 3; i++) box((float) Math.sin(m.age * 1.7f + i * 2) * (2 - i * .8f), i * 5, (float) Math.cos(m.age * 1.3f + i * 2) * (1.6f - i * .7f), 4 + i * 2.2f, 6, 3 + i * 1.3f, SHADE, SHADE); box(0, 14, 0, 9.4f, 9, 5.6f, SHADE, SHADE);
                for (int i = 0; i < 2; i++) { at(i == 0 ? -6 : 6, 22, 0, -.6f - hit * 1.2f + (float) Math.sin(m.age * 2 + i) * .14f, 0, i == 0 ? -.2f : .2f); box(0, -13, 0, 2.6f, 14, 2.6f, SHADE, SHADE); } b.light(.6f, .6f, .55f); at(0, 23, 0, 0, hy, 0); box(0, 0, 0, 7, 7, 7, SHADE, SHADEF); at(0, 29, -1, -.4f, hy, 0); box(0, 0, 0, 5, 5, 5, SHADE, SHADE); break; }
            case Mob.DIV: { sw *= .8f; for (int i = 0; i < 2; i++) { at(i == 0 ? -5.6f : 5.6f, 18, 0, i == 0 ? sw : -sw, 0, 0); box(0, -18, 0, 8.6f, 19, 9, DIV, DIV); box(0, -18, 1.4f, 9.6f, 4.4f, 12, DIV, DIV); } at(0, 18, 0, .06f, 0, 0); box(0, -1, 0, 19, 8, 11, DIV, DIV); box(0, 6, 0, 24, 17, 14, DIV, DIVL); box(0, 0, 0, 20, 4, 12, LEATHER, LEATHER);
                for (int i = 0; i < 2; i++) { at(i == 0 ? -15.6f : 15.6f, 39, 0, (i == 0 ? -sw : sw) - (hit > 0 ? (float) Math.sin(hit * 3.14) * 2.3f : 0), 0, i == 0 ? -.12f : .12f); box(0, -12, 0, 8, 15, 9, DIV, DIV); box(0, -26, .6f, 9.6f, 15, 10.6f, DIV, DIVL); }
                at(0, 41, 3, .1f, hy, 0); box(0, 0, 1, 12, 11, 11, DIV, DIVF); for (int i = 0; i < 2; i++) { float s = i == 0 ? -1 : 1; at(s * 6, 49, 4, 0, hy, s * -.9f); box(0, 0, 0, 3.4f, 6, 3.4f, HORN, HORN); P.translate(0, 5.4f / 16, 0).rotateRad(Vector3.Z, s * .9f); box(0, 0, 0, 2.4f, 6, 2.4f, HORN, HORN); } break; }
            case Mob.MAN: case Mob.WOMAN: person(m.type == Mob.WOMAN, sw, 0, hy, 0, false, -1); break;
            case Mob.RAFT: at(0, 0, 0, 0, 0, 0); for (int i = 0; i < 5; i++) box(-8.8f + i * 4.4f, 1, 0, 4.2f, 4.2f, 30 - (i & 1) * 3, LOG, LOG); box(0, 5, -9, 22, 1.2f, 2, ROPE, ROPE); box(0, 5, 9, 22, 1.2f, 2, ROPE, ROPE); break;
            default:
        }
    }
}
