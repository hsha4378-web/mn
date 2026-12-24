package krd.berdistan;

import com.badlogic.gdx.files.FileHandle;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.zip.*;

/** One world on disk: level.dat for the player and things, one packed file per chunk that was changed. */
public final class Save {
    private static final int VERSION = 1;
    public final FileHandle dir;
    private final ExecutorService io = Executors.newSingleThreadExecutor(r -> { Thread t = new Thread(r, "save"); t.setDaemon(true); return t; });
    /** Chunks on their way to disk, so that coming back quickly still finds them. */
    private final ConcurrentHashMap<Long, byte[]> pending = new ConcurrentHashMap<>();
    private final Set<Long> known = ConcurrentHashMap.newKeySet();
    public volatile String error;

    public Save(FileHandle dir) {
        this.dir = dir; dir.mkdirs();
        for (FileHandle f : dir.list(".chk")) { String[] p = f.nameWithoutExtension().split("_"); try { known.add(Chunk.key(Integer.parseInt(p[0]), Integer.parseInt(p[1]))); } catch (RuntimeException ignored) { } }
    }
    private FileHandle file(Chunk c) { return dir.child(c.cx + "_" + c.cz + ".chk"); }

    public void saveChunk(Chunk c) {
        c.modified = false;
        byte[] raw = new byte[c.blocks.length * 2];
        System.arraycopy(c.blocks, 0, raw, 0, c.blocks.length); System.arraycopy(c.meta, 0, raw, c.blocks.length, c.meta.length);
        long k = Chunk.key(c.cx, c.cz); pending.put(k, raw); known.add(k);
        FileHandle f = file(c);
        io.execute(() -> { try { ByteArrayOutputStream o = new ByteArrayOutputStream(); try (DeflaterOutputStream d = new DeflaterOutputStream(o, new Deflater(3))) { d.write(raw); } write(f, o.toByteArray()); } catch (Exception e) { error = e.toString(); } finally { pending.remove(k, raw); } });
    }
    /** Writes beside the old file first, so a crash never leaves half a file. */
    private static void write(FileHandle f, byte[] data) throws IOException {
        File t = f.file(), n = new File(t.getPath() + ".new");
        try (FileOutputStream o = new FileOutputStream(n)) { o.write(data); o.getFD().sync(); }
        if (!n.renameTo(t)) { if (t.exists() && !t.delete() || !n.renameTo(t)) throw new IOException("cannot write " + t.getName()); }
    }
    public boolean loadChunk(Chunk c, WorldGen gen) {
        long k = Chunk.key(c.cx, c.cz);
        if (!known.contains(k)) return false;
        try {
            byte[] raw = pending.get(k);
            if (raw == null) { raw = new byte[c.blocks.length * 2]; try (DataInputStream d = new DataInputStream(new InflaterInputStream(new BufferedInputStream(file(c).read())))) { d.readFully(raw); } }
            for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) gen.column(c, x, z);
            System.arraycopy(raw, 0, c.blocks, 0, c.blocks.length); System.arraycopy(raw, c.blocks.length, c.meta, 0, c.meta.length);
            return true;
        } catch (Exception e) { return false; }
    }

    private static void stack(DataOutputStream o, Stack s) throws IOException { o.writeShort(s == null ? 0 : s.id); if (s != null) { o.writeShort(s.n); o.writeShort(s.dmg); } }
    private static Stack stack(DataInputStream i) throws IOException { int id = i.readShort(); if (id == 0) return null; Stack s = new Stack(id, i.readShort(), i.readShort()); return Items.exists(id) ? s : null; }

    public static final class Info { public String name; public long seed, played; public boolean creative; public int difficulty; }
    public static Info info(FileHandle dir) {
        try (DataInputStream i = new DataInputStream(dir.child("level.dat").read())) { return head(i); } catch (Exception e) { return null; }
    }
    private static Info head(DataInputStream i) throws IOException { if (i.readInt() != VERSION) throw new IOException("version"); Info n = new Info(); n.name = i.readUTF(); n.seed = i.readLong(); n.played = i.readLong(); n.creative = i.readBoolean(); n.difficulty = i.readByte(); return n; }

    public void saveWorld(World w, String name) {
        for (Chunk c : w.chunks.values()) if (c.modified && c.ready) saveChunk(c);
        try {
            ByteArrayOutputStream bo = new ByteArrayOutputStream(); DataOutputStream o = new DataOutputStream(bo); Player p = w.player;
            o.writeInt(VERSION); o.writeUTF(name); o.writeLong(w.seed); o.writeLong(System.currentTimeMillis()); o.writeBoolean(p.creative); o.writeByte(w.difficulty);
            o.writeDouble(w.time); o.writeFloat(w.rain); o.writeFloat(w.rainGoal); o.writeFloat(w.weatherLeft);
            for (double d : new double[]{p.x, p.y, p.z, p.spawnX, p.spawnY, p.spawnZ}) o.writeDouble(d);
            o.writeFloat(p.yaw); o.writeFloat(p.pitch); o.writeFloat(p.hp); o.writeFloat(p.food); o.writeBoolean(p.flying); o.writeByte(p.sel);
            for (Stack s : p.inv) stack(o, s); stack(o, p.armor);
            o.writeInt(w.tiles.size());
            for (Map.Entry<Long, Tile> e : w.tiles.entrySet()) { Tile t = e.getValue(); o.writeLong(e.getKey()); o.writeBoolean(t.oven); o.writeFloat(t.burn); o.writeFloat(t.burnMax); o.writeFloat(t.cook); for (Stack s : t.slots) stack(o, s); }
            List<Mob> keep = new ArrayList<>(); for (Mob m : w.mobs) if ((m.persistent || m.tamed) && !m.dead) keep.add(m);
            o.writeInt(keep.size());
            for (Mob m : keep) { o.writeByte(m.type); o.writeDouble(m.x); o.writeDouble(m.y); o.writeDouble(m.z); o.writeFloat(m.hp); o.writeFloat(m.baby); o.writeByte((m.tamed ? 1 : 0) | (m.saddled ? 2 : 0) | (m.sitting ? 4 : 0) | (m.persistent ? 8 : 0)); }
            o.writeInt(w.beaten.size()); for (long b : w.beaten) o.writeLong(b);
            byte[] d = bo.toByteArray(); FileHandle f = dir.child("level.dat");
            io.execute(() -> { try { write(f, d); } catch (Exception e) { error = e.toString(); } });
        } catch (IOException e) { error = e.toString(); }
    }
    /** False when there is no such world yet. */
    public boolean loadWorld(World w) throws IOException {
        FileHandle f = dir.child("level.dat");
        if (!f.exists()) return false;
        try (DataInputStream i = new DataInputStream(new BufferedInputStream(f.read()))) {
            Info n = head(i); Player p = w.player; p.creative = n.creative; w.difficulty = n.difficulty;
            w.time = i.readDouble(); w.rain = i.readFloat(); w.rainGoal = i.readFloat(); w.weatherLeft = i.readFloat();
            p.x = i.readDouble(); p.y = i.readDouble(); p.z = i.readDouble(); p.spawnX = i.readDouble(); p.spawnY = i.readDouble(); p.spawnZ = i.readDouble();
            p.yaw = i.readFloat(); p.pitch = i.readFloat(); p.hp = i.readFloat(); p.food = i.readFloat(); p.flying = i.readBoolean(); p.sel = i.readByte();
            for (int k = 0; k < p.inv.length; k++) p.inv[k] = stack(i); p.armor = stack(i);
            for (int c = i.readInt(); c > 0; c--) { long k = i.readLong(); Tile t = new Tile(i.readBoolean()); t.burn = i.readFloat(); t.burnMax = i.readFloat(); t.cook = i.readFloat(); for (int s = 0; s < t.slots.length; s++) t.slots[s] = stack(i); w.tiles.put(k, t); }
            for (int c = i.readInt(); c > 0; c--) { Mob m = new Mob(w, i.readByte(), i.readDouble(), i.readDouble(), i.readDouble()); m.hp = i.readFloat(); m.baby = i.readFloat(); int b = i.readByte(); m.tamed = (b & 1) != 0; m.saddled = (b & 2) != 0; m.sitting = (b & 4) != 0; m.persistent = (b & 8) != 0; w.mobs.add(m); }
            for (int c = i.readInt(); c > 0; c--) w.beaten.add(i.readLong());
            p.settle();
        }
        return true;
    }
    /** Waits until everything is on disk. */
    public void close() { io.shutdown(); try { io.awaitTermination(8, TimeUnit.SECONDS); } catch (InterruptedException e) { Thread.currentThread().interrupt(); } }
}
