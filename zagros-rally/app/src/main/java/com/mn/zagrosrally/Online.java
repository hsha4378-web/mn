package com.mn.zagrosrally;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/**
 * Fetches update files from the internet, so that nobody has to hand them on. The place (one line, update-from.txt in the game's files, so that
 * an update can move it) holds latest.txt: "version", "base" (versionCode of the APK it is for), "size" and "file", the name of the zip beside it;
 * "apk" is the address of the whole app, for phones whose app is too old for the update.
 * Nothing here is trusted: Update.install() checks the signature of the zip before anything of it is used. Plain Java, so that it can be tested without a phone.
 */
final class Online {
    /** The only place an address may point to. */
    static final String HOME = "https://raw.githubusercontent.com/hsha4378-web/";
    /** The only place a whole app may come from. */
    static final String APPS = "https://github.com/hsha4378-web/";
    private static final long SIZE_MAX = 80_000_000L;

    /** What latest.txt says. */
    static final class News {
        String version = "";
        String file = "";
        String apk = "";
        int base;
        long size;
    }

    private Online() {
    }

    /** The address in a line of text, or null when it is none that may be used. */
    static String place(String line) {
        String s = line == null ? "" : line.trim();
        return s.startsWith(HOME) && s.endsWith("/") && s.matches("[A-Za-z0-9:/._-]+") && !s.contains("..") ? s : null;
    }

    /** An address of a whole app that may be opened, else "". */
    static String app(String s) {
        return s.startsWith(APPS) && s.endsWith(".apk") && s.matches("[A-Za-z0-9:/._-]+") && !s.contains("..") ? s : "";
    }

    static News read(String text) throws IOException {
        News n = new News();
        try {
            for (String l : text.split("\n")) {
                String[] p = l.trim().split(" ", 2);
                if (p.length < 2) continue;
                switch (p[0]) {
                    case "version": n.version = p[1]; break;
                    case "base": n.base = Integer.parseInt(p[1]); break;
                    case "size": n.size = Long.parseLong(p[1]); break;
                    case "file": n.file = p[1]; break;
                    case "apk": n.apk = app(p[1]); break;
                    default:
                }
            }
        } catch (NumberFormatException e) {
            throw new IOException("latest.txt");
        }
        if (!n.version.matches("[0-9]+(\\.[0-9]+){0,4}") || !n.file.isEmpty() && !n.file.matches("[A-Za-z0-9][A-Za-z0-9._-]*\\.zip")) throw new IOException("latest.txt");
        return n;
    }

    static News news(String place) throws IOException {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        get(place + "latest.txt", o, 4000);
        return read(new String(o.toByteArray(), StandardCharsets.UTF_8));
    }

    /** Brings the zip; "to" is there only when all of it has arrived. */
    static void fetch(String place, News n, File to) throws IOException {
        if (n.size <= 0 || n.size > SIZE_MAX) throw new IOException("size");
        File part = new File(to.getPath() + ".part");
        try {
            try (OutputStream o = new FileOutputStream(part)) {
                get(place + n.file, o, n.size);
            }
            if (part.length() != n.size || !part.renameTo(to)) throw new IOException("not whole");
        } finally {
            part.delete();
        }
    }

    /** How far a long download is; false stops it. */
    interface Going {
        boolean on(long now, long all);
    }

    /** Brings the whole app; "to" is there only when all of it has arrived. Who made it is checked by the phone when it is installed. */
    static void app(String url, File to, Going going) throws IOException {
        if (app(url).isEmpty()) throw new IOException("address");
        File part = new File(to.getPath() + ".part");
        HttpURLConnection c = null;
        try {
            for (int hop = 0; ; hop++) {
                c = (HttpURLConnection) new URL(url).openConnection();
                c.setConnectTimeout(15000);
                c.setReadTimeout(30000);
                c.setInstanceFollowRedirects(false);
                c.setUseCaches(false);
                int code = c.getResponseCode();
                if (code == 200) break;
                String next = c.getHeaderField("Location");
                c.disconnect();
                // GitHub hands the file out from its other host
                if (code / 100 != 3 || hop > 3 || next == null || !next.startsWith(HOME) && !next.startsWith(APPS)) throw new IOException("http " + code);
                url = next;
            }
            long all = c.getContentLengthLong(), sum = 0;
            if (all <= 0 || all > 300_000_000L) throw new IOException("size " + all);
            try (InputStream i = c.getInputStream(); OutputStream o = new FileOutputStream(part)) {
                byte[] b = new byte[65536];
                for (int n; (n = i.read(b)) > 0; ) {
                    o.write(b, 0, n);
                    sum += n;
                    if (!going.on(sum, all)) throw new IOException("stopped");
                }
            }
            if (sum != all || !part.renameTo(to)) throw new IOException("not whole");
        } finally {
            if (c != null) c.disconnect();
            part.delete();
        }
    }

    private static void get(String url, OutputStream o, long max) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(20000);
        c.setInstanceFollowRedirects(false);
        c.setUseCaches(false);
        try {
            if (c.getResponseCode() != 200) throw new IOException("http " + c.getResponseCode());
            try (InputStream i = c.getInputStream()) {
                byte[] b = new byte[16384];
                long sum = 0;
                for (int n; (n = i.read(b)) > 0; ) {
                    if ((sum += n) > max) throw new IOException("too long");
                    o.write(b, 0, n);
                }
            }
        } finally {
            c.disconnect();
        }
    }
}
