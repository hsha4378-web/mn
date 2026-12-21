package com.htaphone.pos;

import android.Manifest;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothSocket;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.os.Build;
import android.util.Base64;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.MultiFormatWriter;
import com.google.zxing.common.BitMatrix;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.EnumMap;
import java.util.Map;
import java.util.UUID;

/** پرینتەری گەرمی ESC/POS بە بلووتووس (SPP) یان تۆڕ (پۆرتی 9100). پسوڵە وەک وێنە دەنێردرێت، بۆیە کوردی تەواو دەردەچێت. */
class Printer {

    private static final UUID SPP = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB");
    private static final int BAND = 128;
    private final MainActivity act;

    Printer(MainActivity a) {
        act = a;
    }

    private void withBt(Runnable r) {
        if (Build.VERSION.SDK_INT >= 31) act.withPerm(Manifest.permission.BLUETOOTH_CONNECT, "مۆڵەتی بلووتووس نەدرا", r);
        else r.run();
    }

    @SuppressWarnings("MissingPermission")
    void list() {
        withBt(() -> {
            JSONArray l = new JSONArray();
            BluetoothAdapter b = BluetoothAdapter.getDefaultAdapter();
            if (b == null) {
                act.js("onBt", l, "ئەم مۆبایلە بلووتووسی نییە");
                return;
            }
            if (!b.isEnabled()) {
                act.js("onBt", l, "بلووتووس داخراوە — هەڵیبکە و دووبارە ئێرە بکەرەوە");
                return;
            }
            try {
                for (BluetoothDevice d : b.getBondedDevices()) {
                    l.put(new JSONObject().put("n", d.getName() == null ? d.getAddress() : d.getName()).put("a", d.getAddress()));
                }
            } catch (Exception e) {
                act.js("onBt", l, String.valueOf(e.getMessage()));
                return;
            }
            act.js("onBt", l, null);
        });
    }

    void print(String type, String addr, String png, int copies, boolean cut) {
        Runnable job = () -> new Thread(() -> {
            try {
                byte[] d = MainActivity.dataBytes(png);
                byte[] page = escpos(BitmapFactory.decodeByteArray(d, 0, d.length), cut);
                if ("ip".equals(type)) net(addr, page, copies);
                else bt(addr, page, copies);
                act.js("onPrint", true, "");
            } catch (Exception e) {
                act.js("onPrint", false, "پەیوەندی بە پرینتەرەوە نەکرا. دڵنیابە هەڵکراوە و نزیکە.");
            }
        }).start();
        if ("ip".equals(type)) job.run();
        else withBt(job);
    }

    private void net(String addr, byte[] page, int copies) throws Exception {
        String[] p = addr.split(":");
        try (Socket s = new Socket()) {
            s.connect(new InetSocketAddress(p[0], p.length > 1 ? Integer.parseInt(p[1]) : 9100), 5000);
            for (int i = 0; i < copies; i++) s.getOutputStream().write(page);
            s.getOutputStream().flush();
        }
    }

    @SuppressWarnings("MissingPermission")
    private void bt(String addr, byte[] page, int copies) throws Exception {
        BluetoothDevice dev = BluetoothAdapter.getDefaultAdapter().getRemoteDevice(addr);
        BluetoothSocket s = dev.createRfcommSocketToServiceRecord(SPP);
        try {
            try {
                s.connect();
            } catch (Exception e) {   // هەندێک پرینتەری هەرزان تەنها بەم شێوەیە وەڵام دەدەنەوە
                s.close();
                s = dev.createInsecureRfcommSocketToServiceRecord(SPP);
                s.connect();
            }
            OutputStream o = s.getOutputStream();
            for (int c = 0; c < copies; c++) {
                for (int i = 0; i < page.length; i += 1024) {   // بەش بەش، بۆ ئەوەی بیرگەی پرینتەر پڕ نەبێت
                    o.write(page, i, Math.min(1024, page.length - i));
                    o.flush();
                    Thread.sleep(12);
                }
            }
            Thread.sleep(700);
        } finally {
            s.close();
        }
    }

    /** وێنە ← فەرمانی GS v 0 بە پارچەی 128 هێڵی، بە Floyd–Steinberg بۆ لۆگۆ */
    static byte[] escpos(Bitmap b, boolean cut) {
        int w = b.getWidth() / 8 * 8, h = b.getHeight(), bw = w / 8;
        int[] px = new int[w];
        float[] cur = new float[w + 2], nxt = new float[w + 2];
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        o.write(0x1B);
        o.write('@');
        for (int y0 = 0; y0 < h; y0 += BAND) {
            int n = Math.min(BAND, h - y0);
            o.write(0x1D);
            o.write('v');
            o.write('0');
            o.write(0);
            o.write(bw & 255);
            o.write(bw >> 8);
            o.write(n & 255);
            o.write(n >> 8);
            for (int y = y0; y < y0 + n; y++) {
                b.getPixels(px, 0, w, 0, y, w, 1);
                byte[] row = new byte[bw];
                for (int x = 0; x < w; x++) {
                    int c = px[x];
                    float g = (Color.red(c) * 299 + Color.green(c) * 587 + Color.blue(c) * 114) / 1000f + cur[x + 1];
                    boolean black = g < 128;
                    if (black) row[x >> 3] |= (byte) (0x80 >> (x & 7));
                    float e = g - (black ? 0 : 255);
                    cur[x + 2 > w + 1 ? w + 1 : x + 2] += e * 7 / 16;
                    nxt[x] += e * 3 / 16;
                    nxt[x + 1] += e * 5 / 16;
                    nxt[x + 2 > w + 1 ? w + 1 : x + 2] += e / 16;
                }
                float[] t = cur;
                cur = nxt;
                nxt = t;
                java.util.Arrays.fill(nxt, 0);
                o.write(row, 0, bw);
            }
        }
        o.write(0x1B);
        o.write('d');
        o.write(cut ? 4 : 2);
        if (cut) {
            o.write(0x1D);
            o.write('V');
            o.write(66);
            o.write(0);
        }
        return o.toByteArray();
    }

    /** QR یان Code128 وەک data URL؛ "" ئەگەر نەکرا */
    static String code(String text, boolean qr) {
        try {
            Map<EncodeHintType, Object> h = new EnumMap<>(EncodeHintType.class);
            h.put(EncodeHintType.MARGIN, qr ? 1 : 10);
            BitMatrix m = new MultiFormatWriter().encode(text, qr ? BarcodeFormat.QR_CODE : BarcodeFormat.CODE_128, qr ? 208 : 0, qr ? 208 : 88, h);
            int w = m.getWidth(), ht = m.getHeight();
            int[] px = new int[w * ht];
            for (int y = 0; y < ht; y++) for (int x = 0; x < w; x++) px[y * w + x] = m.get(x, y) ? Color.BLACK : Color.WHITE;
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            Bitmap.createBitmap(px, w, ht, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, o);
            return "data:image/png;base64," + Base64.encodeToString(o.toByteArray(), Base64.NO_WRAP);
        } catch (Exception e) {
            return "";
        }
    }
}
