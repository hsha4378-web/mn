package com.mn.zagrosrally;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.security.PublicKey;
import java.security.Signature;
import java.util.HashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Newer files of the game, taken from an update file (tools/update.py) and kept beside the ones in the APK.
 * An update is a zip: update.txt (version, base, and one line with SHA-256, size and path per file), update.sig (its signature
 * with the key of the app) and files. The list names everything that changed since the APK "base", and a newer APK makes it void.
 * A file on the list that is not in the zip is taken over from the update before, so that a zip can hold only what is new; when it
 * is not there either, the zip is refused ("prev"). Plain Java, so that it can be tested without a phone.
 */
final class Update {
    /** Why a file was refused. */
    static final class Refused extends Exception {
        final String why;

        Refused(String why) {
            super(why);
            this.why = why;
        }
    }

    private static final int TEXT_MAX = 2_000_000;
    private static final long FILE_MAX = 80_000_000L;
    private static final int TRIES = 2;
    private final File dir;
    private final File cur;
    /** The update before, until the new one has reached the menu. */
    private final File old;
    private final int app;
    private volatile String version;

    Update(File dir, int app) {
        this.dir = dir;
        this.app = app;
        cur = new File(dir, "cur");
        old = new File(dir, "old");
        version = read();
    }

    /** The version now in use from an update, or null. */
    String version() {
        return version;
    }

    /** The newer copy of a file ("/js/main.js"), or null when the one in the APK counts. */
    File find(String path) {
        if (version == null || path.contains("..")) return null;
        File f = new File(cur, "www" + path);
        return f.isFile() ? f : null;
    }

    /** Called before the game is loaded. An update that did not reach the menu twice is taken away and the one before comes back: true then. */
    boolean starting() {
        if (version == null || new File(cur, "ok").exists()) return false;
        File t = new File(cur, "tries");
        if (t.length() >= TRIES) {
            version = null;
            delete(cur);
            if (old.isDirectory() && old.renameTo(cur)) version = read();
            return true;
        }
        try (FileOutputStream o = new FileOutputStream(t, true)) {
            o.write('x');
        } catch (IOException ignored) {
            // without a count it is simply tried again
        }
        return false;
    }

    /** The menu is there: this update works. */
    void works() {
        if (version == null) return;
        try (FileOutputStream o = new FileOutputStream(new File(cur, "ok"))) {
            o.write('1');
            delete(old);
        } catch (IOException ignored) {
            // asked again at the next start
        }
    }

    void clear() {
        version = null;
        delete(cur);
        delete(old);
    }

    private String read() {
        File f = new File(cur, "update.txt");
        if (!f.isFile()) {
            // stopped between the two renames of install()
            if (cur.exists() || !old.isDirectory() || !old.renameTo(cur)) return null;
        }
        try {
            Map<String, String> h = head(new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8));
            if (Integer.toString(app).equals(h.get("base"))) return h.get("version");
        } catch (IOException ignored) {
            // unreadable: as if there were none
        }
        delete(cur);
        delete(old);
        return null;
    }

    private static Map<String, String> head(String text) {
        Map<String, String> h = new HashMap<>();
        for (String l : text.split("\n")) {
            String[] p = l.split(" ", 2);
            if (p.length == 2 && (p[0].equals("version") || p[0].equals("base"))) h.put(p[0], p[1].trim());
        }
        return h;
    }

    /** True when a is a later version than b ("5.10.0" after "5.9.2"). */
    static boolean later(String a, String b) {
        if (!a.matches("[0-9]{1,6}(\\.[0-9]{1,6}){0,4}")) return false;
        String[] p = a.split("\\."), q = b.replaceAll("[^0-9.]", "").split("\\.");
        for (int i = 0; i < Math.max(p.length, q.length); i++) {
            int x = i < p.length ? Integer.parseInt(p[i]) : 0, y = i < q.length && !q[i].isEmpty() ? Integer.parseInt(q[i]) : 0;
            if (x != y) return x > y;
        }
        return false;
    }

    /** What an update file says about itself, when it is made for this app: its version, else null. Nothing is trusted yet. */
    String peek(InputStream in) {
        try (ZipInputStream z = new ZipInputStream(in)) {
            Map<String, String> h = head(new String(entry(z, "update.txt"), StandardCharsets.UTF_8));
            return Integer.toString(app).equals(h.get("base")) ? h.get("version") : null;
        } catch (IOException | Refused | RuntimeException e) {
            return null;
        }
    }

    /** The latest update file in a folder and the folders right inside it that is later than "now"; null if there is none. */
    File newest(File folder, String now, java.util.Set<String> refused) {
        File best = null;
        String v = now;
        java.util.List<File> all = new java.util.ArrayList<>();
        File[] top = folder.listFiles();
        if (top != null) for (File f : top) {
            all.add(f);
            File[] in = f.isDirectory() ? f.listFiles() : null;
            if (in != null) java.util.Collections.addAll(all, in);
        }
        for (File f : all) {
            String n = f.getName();
            if (!n.startsWith("drive-kurdistan-update") || !n.endsWith(".zip") || !f.isFile() || refused.contains(mark(f))) continue;
            try (InputStream in = new FileInputStream(f)) {
                String w = peek(in);
                if (w != null && later(w, v)) {
                    v = w;
                    best = f;
                }
            } catch (IOException ignored) {
                // not readable: as if it were not there
            }
        }
        return best;
    }

    /** One state of a file; a download that has gone on has another. */
    static String mark(File f) {
        return f.getPath() + '|' + f.length() + '|' + f.lastModified();
    }

    /** Checks the file and puts it in place; nothing changes unless all of it is right. Returns the version. */
    synchronized String install(InputStream in, PublicKey key) throws Refused {
        File fresh = new File(dir, "new");
        delete(fresh);
        try (ZipInputStream z = new ZipInputStream(in)) {
            byte[] text = entry(z, "update.txt");
            byte[] sig = entry(z, "update.sig");
            Signature s = Signature.getInstance("SHA256withRSA");
            s.initVerify(key);
            s.update(text);
            if (!s.verify(sig)) throw new Refused("sign");
            String t = new String(text, StandardCharsets.UTF_8);
            Map<String, String> h = head(t);
            if (h.get("version") == null) throw new Refused("file");
            if (!Integer.toString(app).equals(h.get("base"))) throw new Refused("base");
            Map<String, String[]> want = new HashMap<>();
            for (String l : t.split("\n")) {
                String[] p = l.split(" ");
                if (p.length == 4 && p[0].equals("file")) {
                    if (!p[3].matches("[A-Za-z0-9_./-]+") || p[3].contains("..") || p[3].startsWith("/")) throw new Refused("file");
                    want.put("www/" + p[3], p);
                }
            }
            for (ZipEntry e; (e = z.getNextEntry()) != null; ) {
                String[] p = want.remove(e.getName());
                if (p == null) throw new Refused("file");
                long size = Long.parseLong(p[2]);
                if (size > FILE_MAX) throw new Refused("file");
                if (!copy(z, new File(fresh, e.getName()), p)) throw new Refused("file");
            }
            for (Map.Entry<String, String[]> w : want.entrySet()) {
                File f = new File(cur, w.getKey());
                if (version == null || !f.isFile()) throw new Refused("prev");
                try (InputStream i = new FileInputStream(f)) {
                    if (!copy(i, new File(fresh, w.getKey()), w.getValue())) throw new Refused("prev");
                }
            }
            if (!fresh.isDirectory() && !fresh.mkdirs()) throw new Refused("room");
            try (OutputStream o = new FileOutputStream(new File(fresh, "update.txt"))) {
                o.write(text);
            }
            delete(old);
            if (cur.exists() && !cur.renameTo(old)) throw new Refused("room");
            if (!fresh.renameTo(cur)) {
                version = null;
                if (old.isDirectory() && old.renameTo(cur)) version = read();
                throw new Refused("room");
            }
            version = read();
            return version;
        } catch (Refused r) {
            delete(fresh);
            throw r;
        } catch (IOException | java.security.GeneralSecurityException | RuntimeException e) {
            delete(fresh);
            throw new Refused("file");
        }
    }

    /** Writes a file of the list; false when it is not the one the list means. */
    private static boolean copy(InputStream in, File f, String[] p) throws IOException, java.security.GeneralSecurityException, Refused {
        long size = Long.parseLong(p[2]);
        File up = f.getParentFile();
        if (up == null || !up.isDirectory() && !up.mkdirs()) throw new Refused("room");
        MessageDigest d = MessageDigest.getInstance("SHA-256");
        long n = 0;
        try (OutputStream o = new FileOutputStream(f)) {
            byte[] b = new byte[65536];
            for (int k; (k = in.read(b)) > 0; ) {
                if ((n += k) > size) return false;
                d.update(b, 0, k);
                o.write(b, 0, k);
            }
        }
        return n == size && hex(d.digest()).equals(p[1]);
    }

    private static byte[] entry(ZipInputStream z, String name) throws IOException, Refused {
        ZipEntry e = z.getNextEntry();
        if (e == null || !name.equals(e.getName())) throw new Refused("file");
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        byte[] b = new byte[8192];
        for (int k; (k = z.read(b)) > 0; ) {
            o.write(b, 0, k);
            if (o.size() > TEXT_MAX) throw new Refused("file");
        }
        return o.toByteArray();
    }

    private static String hex(byte[] b) {
        StringBuilder s = new StringBuilder();
        for (byte v : b) s.append(Character.forDigit(v >> 4 & 15, 16)).append(Character.forDigit(v & 15, 16));
        return s.toString();
    }

    private static void delete(File f) {
        File[] l = f.listFiles();
        if (l != null) for (File c : l) delete(c);
        //noinspection ResultOfMethodCallIgnored
        f.delete();
    }
}
