package com.htaphone.pos;

import android.Manifest;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Matrix;
import android.media.ExifInterface;
import android.media.MediaPlayer;
import android.media.MediaRecorder;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.SystemClock;
import android.print.PrintAttributes;
import android.print.PrintManager;
import android.provider.MediaStore;
import android.view.View;
import android.view.Window;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

import androidx.core.content.FileProvider;

import com.google.zxing.client.android.Intents;
import com.google.zxing.integration.android.IntentIntegrator;
import com.google.zxing.integration.android.IntentResult;

import android.util.AtomicFile;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.HashSet;
import java.util.Locale;
import java.util.Random;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * HtaPhone — سیستەمی دووکانی مۆبایل.
 * ئەپەکە فایلی assets/index.html لەناو WebView دەکاتەوە و پردێک (Android) دەدات بە JavaScript بۆ:
 * پاشەکەوتکردنی فایل، چاپ، کۆپی، واتسئاپ، وێنەگرتن بە کامیرا، تۆمارکردنی دەنگ،
 * سکانی بارکۆد، ناردنی وێنە، و باکئەپی تەواو (ZIP) لەگەڵ وێنە و دەنگەکان.
 *
 * وێنە و دەنگەکان لە files/media هەڵدەگیرێن (نەک لە localStorage)
 * و لە ڕێگەی https://htamedia.local/NAME پیشان دەدرێن.
 */
public class MainActivity extends Activity {

    private static final int REQ_FILE = 101;
    private static final int REQ_PERM = 102;
    private static final int REQ_CAM = 103;
    private static final int REQ_PICK = 104;
    private static final int REQ_ZIP = 105;

    static final String MEDIA_HOST = "htamedia.local";

    private WebView web;
    private File mediaDir;
    private ValueCallback<Uri[]> fileCallback;

    private Runnable permRun;
    private String permDenied;

    private String camCb, pickCb, scanCb;
    private File camFile;

    private MediaRecorder rec;
    private File recFile;
    private long recT0;

    private MediaPlayer player;
    private String playing;

    private Security sec;
    private Printer printer;
    private long awayAt;
    private boolean pageReady;
    private final ArrayList<String> jsQueue = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setBars("#ffc800", true);

        mediaDir = new File(getFilesDir(), "media");
        if (!mediaDir.exists()) mediaDir.mkdirs();

        sec = new Security(this);
        printer = new Printer(this);
        if (savedInstanceState != null) {
            // ئەندرۆید ئەپەکەی لە کاتی کامیرادا داخستووە: ناوی فایلەکە دەگەڕێنینەوە
            String c = savedInstanceState.getString("cam");
            if (c != null) camFile = new File(c);
            camCb = pickCb = "m";
        }

        if ((getApplicationInfo().flags & android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0)
            WebView.setWebContentsDebuggingEnabled(true);
        web = new WebView(this);
        web.setBackgroundColor(Color.parseColor("#ffc800"));
        setContentView(web);

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);          // localStorage — داتاکان لێرە هەڵدەگیرێن
        s.setDatabaseEnabled(true);
        s.setAllowFileAccess(true);
        s.setSupportMultipleWindows(false);
        s.setJavaScriptCanOpenWindowsAutomatically(true);
        s.setTextZoom(100);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE);

        web.addJavascriptInterface(new Bridge(), "Android");

        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return openExternal(request.getUrl().toString());
            }

            @SuppressWarnings("deprecation")
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, String url) {
                return openExternal(url);
            }

            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                Uri u = request.getUrl();
                if (u != null && MEDIA_HOST.equals(u.getHost())) return mediaResponse(u.getLastPathSegment());
                return super.shouldInterceptRequest(view, request);
            }
        });

        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback, FileChooserParams params) {
                if (fileCallback != null) fileCallback.onReceiveValue(null);
                fileCallback = callback;
                Intent i = new Intent(Intent.ACTION_GET_CONTENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType("*/*");
                try {
                    startActivityForResult(Intent.createChooser(i, "فایلی باکئەپ هەڵبژێرە"), REQ_FILE);
                } catch (Exception e) {
                    fileCallback = null;
                    return false;
                }
                return true;
            }
        });

        web.loadUrl("file:///android_asset/index.html");
    }

    /* ======================== یارمەتیدەرەکان ======================== */

    /** لینکەکانی دەرەوە (واتسئاپ، تەلەفۆن...) لە ئەپی خۆیاندا دەکرێنەوە */
    private boolean openExternal(String url) {
        if (url == null) return true;
        if (url.startsWith("file:") || url.startsWith("about:") || url.startsWith("data:") || url.startsWith("blob:")) {
            return false;
        }
        try {
            Intent i = url.startsWith("intent:")
                    ? Intent.parseUri(url, Intent.URI_INTENT_SCHEME)
                    : new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            startActivity(i);
        } catch (Exception e) {
            toast("ناتوانرێت ئەم لینکە بکرێتەوە");
        }
        return true;
    }

    private void setBars(String color, boolean light) {
        try {
            Window w = getWindow();
            int c = Color.parseColor(color);
            w.setStatusBarColor(c);
            // پێش ئەندرۆید 8 دوگمەکان هەمیشە سپین، بۆیە پاشبنەمای تاریکیان دەوێت
            w.setNavigationBarColor(light && Build.VERSION.SDK_INT < 26 ? 0xFF171612 : c);
            View d = w.getDecorView();
            int f = d.getSystemUiVisibility();
            f = light ? (f | View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR) : (f & ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
            if (Build.VERSION.SDK_INT >= 26)
                f = light ? (f | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR) : (f & ~View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
            d.setSystemUiVisibility(f);
        } catch (Exception ignored) {
        }
    }

    void toast(final String m) {
        runOnUiThread(() -> Toast.makeText(this, m, Toast.LENGTH_LONG).show());
    }

    /** بانگکردنی فەنکشنێکی JavaScript بە ئارگیومێنتی JSON */
    void js(final String fn, final Object... args) {
        final StringBuilder b = new StringBuilder("window.").append(fn).append("&&").append(fn).append("(");
        for (int i = 0; i < args.length; i++) {
            if (i > 0) b.append(',');
            Object a = args[i];
            if (a == null) b.append("null");
            else if (a instanceof String) b.append(JSONObject.quote((String) a));
            else b.append(a.toString());
        }
        b.append(")");
        runOnUiThread(() -> {
            if (pageReady) web.evaluateJavascript(b.toString(), null);
            else jsQueue.add(b.toString());
        });
    }

    File media() {
        return mediaDir;
    }

    /** ناوی فایلی پارێزراو (ڕێگری لە ../ و پیتی نامۆ) */
    static String safeName(String n) {
        if (n == null) return "";
        n = n.substring(n.lastIndexOf('/') + 1).replaceAll("[^A-Za-z0-9._-]", "");
        while (n.startsWith(".")) n = n.substring(1);
        return n;
    }

    private static String stamp() {
        return new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date())
                + "_" + (1000 + new Random().nextInt(9000));
    }

    private static String mimeOf(String name) {
        String l = name.toLowerCase(Locale.US);
        if (l.endsWith(".jpg") || l.endsWith(".jpeg")) return "image/jpeg";
        if (l.endsWith(".png")) return "image/png";
        if (l.endsWith(".m4a") || l.endsWith(".mp4")) return "audio/mp4";
        return "application/octet-stream";
    }

    private WebResourceResponse mediaResponse(String name) {
        try {
            File f = new File(mediaDir, safeName(name));
            if (f.isFile()) return new WebResourceResponse(mimeOf(f.getName()), null, new FileInputStream(f));
        } catch (Exception ignored) {
        }
        WebResourceResponse r = new WebResourceResponse("text/plain", "utf-8", new ByteArrayInputStream(new byte[0]));
        r.setStatusCodeAndReasonPhrase(404, "Not Found");
        return r;
    }

    private Uri shareUri(File f) {
        return FileProvider.getUriForFile(this, getPackageName() + ".files", f);
    }

    private static void copy(InputStream in, OutputStream out) throws Exception {
        byte[] buf = new byte[64 * 1024];
        int r;
        while ((r = in.read(buf)) > 0) out.write(buf, 0, r);
    }

    /* ======================== مۆڵەتەکان ======================== */

    /** ئەگەر مۆڵەت هەبوو ڕاستەوخۆ کار دەکات، ئەگەر نا داوای دەکات و دواتر کار دەکات */
    void withPerm(String perm, String denied, Runnable r) {
        if (checkSelfPermission(perm) == PackageManager.PERMISSION_GRANTED) {
            r.run();
            return;
        }
        permRun = r;
        permDenied = denied;
        requestPermissions(new String[]{perm}, REQ_PERM);
    }

    /** بۆ ئەندرۆیدی 9 و کۆنتر، نووسین لە Download مۆڵەتی پێویستە */
    private void withStorage(Runnable r) {
        if (Build.VERSION.SDK_INT >= 29) r.run();
        else withPerm(Manifest.permission.WRITE_EXTERNAL_STORAGE, "مۆڵەتی پاشەکەوتکردن نەدرا", r);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (requestCode != REQ_PERM) return;
        Runnable r = permRun;
        permRun = null;
        if (results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) {
            if (r != null) r.run();
        } else {
            toast(permDenied != null ? permDenied : "مۆڵەت نەدرا");
            js("onMediaErr");
        }
    }

    /* ======================== پاشەکەوتکردن لە Download ======================== */

    /** فایلێک لە Download/HtaPhone[/sub] دروست دەکات و OutputStream دەداتەوە */
    private OutputStream openDownload(String sub, String name, String mime, boolean replace) throws Exception {
        String rel = Environment.DIRECTORY_DOWNLOADS + "/HtaPhone" + (sub == null ? "" : "/" + sub);
        if (Build.VERSION.SDK_INT >= 29) {
            if (replace) {
                try {
                    getContentResolver().delete(MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                            MediaStore.MediaColumns.DISPLAY_NAME + "=? AND " + MediaStore.MediaColumns.RELATIVE_PATH + " LIKE ?",
                            new String[]{name, rel + "%"});
                } catch (Exception ignored) {
                }
            }
            ContentValues v = new ContentValues();
            v.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
            v.put(MediaStore.MediaColumns.MIME_TYPE, mime);
            v.put(MediaStore.MediaColumns.RELATIVE_PATH, rel);
            Uri uri = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
            if (uri == null) throw new Exception("insert failed");
            OutputStream os = getContentResolver().openOutputStream(uri);
            if (os == null) throw new Exception("stream failed");
            return os;
        }
        File dir = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                "HtaPhone" + (sub == null ? "" : "/" + sub));
        if (!dir.exists()) dir.mkdirs();
        return new FileOutputStream(new File(dir, name));
    }

    /** پاشەکەوتکردنی فایل (باکئەپ / Excel) لە فۆڵدەری Download/HtaPhone */
    private void saveFile(String name, String data, String mime) {
        withStorage(() -> {
            try (OutputStream os = openDownload(null, name, mime, false)) {
                os.write(data.getBytes(StandardCharsets.UTF_8));
                toast("پاشەکەوت کرا لە Download/HtaPhone\n" + name);
            } catch (Exception e) {
                toast("پاشەکەوت نەکرا: " + e.getMessage());
            }
        });
    }

    /** باکئەپی تەواو: data.json + هەموو وێنە و دەنگەکان لە یەک فایلی ZIP */
    private void exportZip(String name, String json) {
        withStorage(() -> new Thread(() -> {
            try {
                writeZip(openDownload(null, name, "application/zip", false), json);
                toast("باکئەپی تەواو پاشەکەوت کرا لە Download/HtaPhone\n" + name);
                js("onZipDone", true);
            } catch (Exception e) {
                toast("باکئەپ دروست نەکرا: " + e.getMessage());
                js("onZipDone", false);
            }
        }).start());
    }

    private void importZip(Uri uri) {
        new Thread(() -> {
            String json = null;
            int n = 0;
            File tmp = new File(getCacheDir(), "import");
            File[] left = tmp.listFiles();
            if (left != null) for (File f : left) f.delete();
            tmp.mkdirs();
            try (InputStream in = getContentResolver().openInputStream(uri);
                 ZipInputStream z = new ZipInputStream(in)) {
                ZipEntry en;
                while ((en = z.getNextEntry()) != null) {
                    if (en.isDirectory()) continue;
                    String nm = en.getName();
                    if (nm.equals("data.json")) {
                        ByteArrayOutputStream bo = new ByteArrayOutputStream();
                        copy(z, bo);
                        json = new String(bo.toByteArray(), StandardCharsets.UTF_8);
                    } else if (nm.startsWith("media/")) {
                        String sn = safeName(nm);
                        if (sn.isEmpty()) continue;
                        try (OutputStream o = new FileOutputStream(new File(tmp, sn))) {
                            copy(z, o);
                        }
                    }
                }
                if (json == null) throw new Exception("ئەمە باکئەپی HtaPhone نییە");
                new JSONObject(json).getJSONArray("items");
                File[] fs = tmp.listFiles();
                if (fs != null) for (File f : fs) if (f.renameTo(new File(mediaDir, f.getName()))) n++;
            } catch (Exception e) {
                toast("باکئەپەکە نەخوێندرایەوە: " + e.getMessage());
                return;
            }
            js("doImp", json);
        }).start();
    }

    private void writeZip(OutputStream out, String json) throws Exception {
        try (ZipOutputStream z = new ZipOutputStream(out)) {
            z.putNextEntry(new ZipEntry("data.json"));
            z.write(json.getBytes(StandardCharsets.UTF_8));
            z.closeEntry();
            File[] fs = mediaDir.listFiles();
            if (fs != null) for (File f : fs) {
                if (!f.isFile()) continue;
                z.putNextEntry(new ZipEntry("media/" + f.getName()));
                try (InputStream in = new FileInputStream(f)) {
                    copy(in, z);
                }
                z.closeEntry();
            }
        }
    }

    private File shareDir() {
        File d = new File(getCacheDir(), "share");
        d.mkdirs();
        return d;
    }

    /** باکئەپی تەواو ڕاستەوخۆ دەنێردرێت بۆ Drive / واتسئاپ / تێلێگرام */
    private void shareZip(String name, String json) {
        toast("باکئەپ ئامادە دەکرێت...");
        new Thread(() -> {
            try {
                File[] old = shareDir().listFiles();
                if (old != null) for (File f : old) f.delete();
                File f = new File(shareDir(), safeName(name));
                writeZip(new FileOutputStream(f), json);
                runOnUiThread(() -> {
                    send(java.util.Collections.singletonList(f), "application/zip", null, null);
                    js("onZipDone", true);
                });
            } catch (Exception e) {
                toast("باکئەپ دروست نەکرا: " + e.getMessage());
            }
        }).start();
    }

    /** باکئەپی خۆکاری ڕۆژانە: 7 فایل (یەک بۆ هەر ڕۆژێکی هەفتە) لە Download/HtaPhone/Auto */
    private void autoBackup(String json) {
        backupAs("htaphone-auto-" + Calendar.getInstance().get(Calendar.DAY_OF_WEEK) + ".json", json);
    }

    private void backupAs(String name, String json) {
        new Thread(() -> {
            byte[] b = json.getBytes(StandardCharsets.UTF_8);
            try {
                if (Build.VERSION.SDK_INT < 29
                        && checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
                    throw new Exception("no permission");
                }
                try (OutputStream os = openDownload("Auto", name, "application/json", true)) {
                    os.write(b);
                }
            } catch (Exception e) {
                // ئەگەر نەکرا، لانیکەم لەناو بیرگەی ئەپەکە هەڵیدەگرین
                try (OutputStream os = new FileOutputStream(new File(getFilesDir(), name))) {
                    os.write(b);
                } catch (Exception ignored) {
                }
            }
        }).start();
    }

    /** سڕینەوەی ئەو وێنە/دەنگانەی کە هیچ شوێنێک بەکاریان ناهێنێت (تەنها ئەوانەی کۆنترن لە 3 ڕۆژ) */
    private void cleanMedia(String usedJson) {
        new Thread(() -> {
            try {
                JSONArray a = new JSONArray(usedJson);
                Set<String> used = new HashSet<>();
                for (int i = 0; i < a.length(); i++) used.add(a.getString(i));
                long old = System.currentTimeMillis() - 3L * 86400000L;
                File[] fs = mediaDir.listFiles();
                if (fs != null) for (File f : fs) {
                    if (!used.contains(f.getName()) && f.lastModified() < old) f.delete();
                }
            } catch (Exception ignored) {
            }
        }).start();
    }

    /* ======================== وێنە ======================== */

    private void takePhoto(String cb) {
        withPerm(Manifest.permission.CAMERA, "مۆڵەتی کامیرا نەدرا", () -> {
            try {
                camFile = new File(getCacheDir(), "cam_" + stamp() + ".jpg");
                Intent i = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
                Uri u = shareUri(camFile);
                i.putExtra(MediaStore.EXTRA_OUTPUT, u);
                i.setClipData(ClipData.newRawUri("", u));
                i.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_READ_URI_PERMISSION);
                camCb = cb;
                startActivityForResult(i, REQ_CAM);
            } catch (ActivityNotFoundException e) {
                toast("ئەپی کامیرا نەدۆزرایەوە");
                js("onMediaErr");
            } catch (Exception e) {
                toast("کامیرا کار ناکات: " + e.getMessage());
                js("onMediaErr");
            }
        });
    }

    private void pickImage(String cb) {
        pickCb = cb;
        Intent i = new Intent(Intent.ACTION_GET_CONTENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("image/*");
        try {
            startActivityForResult(Intent.createChooser(i, "وێنە هەڵبژێرە"), REQ_PICK);
        } catch (Exception e) {
            toast("ناتوانرێت گالەری بکرێتەوە");
        }
    }

    /** وێنەکە بچووک دەکاتەوە (زۆرترین 1600px)، ڕاستی دەکاتەوە بەپێی EXIF و بە JPEG هەڵیدەگرێت */
    private String storeImage(File src) throws Exception {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(src.getAbsolutePath(), o);
        if (o.outWidth <= 0) throw new Exception("وێنەکە نەخوێندرایەوە");
        int max = 1600, ss = 1;
        while (Math.max(o.outWidth, o.outHeight) / (ss * 2) >= max) ss *= 2;
        BitmapFactory.Options o2 = new BitmapFactory.Options();
        o2.inSampleSize = ss;
        Bitmap b = BitmapFactory.decodeFile(src.getAbsolutePath(), o2);
        if (b == null) throw new Exception("وێنەکە نەخوێندرایەوە");

        int rot = 0;
        try {
            int or = new ExifInterface(src.getAbsolutePath())
                    .getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL);
            rot = or == ExifInterface.ORIENTATION_ROTATE_90 ? 90
                    : or == ExifInterface.ORIENTATION_ROTATE_180 ? 180
                    : or == ExifInterface.ORIENTATION_ROTATE_270 ? 270 : 0;
        } catch (Exception ignored) {
        }
        float sc = Math.min(1f, (float) max / Math.max(b.getWidth(), b.getHeight()));
        if (rot != 0 || sc < 1f) {
            Matrix m = new Matrix();
            m.postScale(sc, sc);
            m.postRotate(rot);
            Bitmap r = Bitmap.createBitmap(b, 0, 0, b.getWidth(), b.getHeight(), m, true);
            if (r != b) b.recycle();
            b = r;
        }
        String name = "IMG_" + stamp() + ".jpg";
        try (OutputStream os = new FileOutputStream(new File(mediaDir, name))) {
            b.compress(Bitmap.CompressFormat.JPEG, 82, os);
        }
        b.recycle();
        return name;
    }

    private void processImage(final File src, final String cb, final boolean deleteSrc) {
        new Thread(() -> {
            try {
                js("mediaCb", cb, storeImage(src));
            } catch (Throwable e) {
                toast("وێنە پاشەکەوت نەکرا: " + e.getMessage());
                js("onMediaErr");
            } finally {
                if (deleteSrc) src.delete();
            }
        }).start();
    }

    /* ======================== دەنگ ======================== */

    private void recStart() {
        withPerm(Manifest.permission.RECORD_AUDIO, "مۆڵەتی مایکرۆفۆن نەدرا", () -> {
            stopPlay();
            recRelease();
            try {
                recFile = new File(mediaDir, "AUD_" + stamp() + ".m4a");
                rec = Build.VERSION.SDK_INT >= 31 ? new MediaRecorder(this) : new MediaRecorder();
                rec.setAudioSource(MediaRecorder.AudioSource.MIC);
                rec.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
                rec.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
                rec.setAudioChannels(1);
                rec.setAudioSamplingRate(44100);
                rec.setAudioEncodingBitRate(64000);
                rec.setMaxDuration(10 * 60 * 1000);
                rec.setOnInfoListener((mr, what, extra) -> {
                    if (what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED) recStop();
                });
                rec.setOutputFile(recFile.getAbsolutePath());
                rec.prepare();
                rec.start();
                recT0 = SystemClock.elapsedRealtime();
                js("onRec", "start");
            } catch (Exception e) {
                recRelease();
                if (recFile != null) recFile.delete();
                toast("تۆمارکردن کار ناکات: " + e.getMessage());
                js("onRec", "err");
            }
        });
    }

    private void recStop() {
        if (rec == null) return;
        long dur = (SystemClock.elapsedRealtime() - recT0) / 1000;
        boolean ok = true;
        try {
            rec.stop();
        } catch (Exception e) {
            ok = false; // زۆر کورت بوو
        }
        recRelease();
        if (ok && recFile != null && recFile.length() > 0) {
            try {
                JSONObject o = new JSONObject();
                o.put("f", recFile.getName());
                o.put("dur", Math.max(1, dur));
                js("onRec", "done", o.toString());
            } catch (Exception ignored) {
            }
        } else {
            if (recFile != null) recFile.delete();
            toast("دەنگەکە زۆر کورت بوو");
            js("onRec", "err");
        }
    }

    private void recCancel() {
        if (rec == null) return;
        try {
            rec.stop();
        } catch (Exception ignored) {
        }
        recRelease();
        if (recFile != null) recFile.delete();
        js("onRec", "cancel");
    }

    private void recRelease() {
        if (rec != null) {
            try {
                rec.release();
            } catch (Exception ignored) {
            }
            rec = null;
        }
    }

    private void play(String name) {
        name = safeName(name);
        if (name.equals(playing)) {
            stopPlay();
            return;
        }
        stopPlay();
        File f = new File(mediaDir, name);
        if (!f.isFile()) {
            toast("فایلی دەنگ نەدۆزرایەوە");
            return;
        }
        try {
            player = new MediaPlayer();
            player.setDataSource(f.getAbsolutePath());
            player.setOnCompletionListener(mp -> stopPlay());
            player.prepare();
            player.start();
            playing = name;
            js("onPlay", name);
        } catch (Exception e) {
            stopPlay();
            toast("دەنگەکە لێنادرێت");
        }
    }

    private void stopPlay() {
        if (player != null) {
            try {
                player.release();
            } catch (Exception ignored) {
            }
            player = null;
        }
        if (playing != null) {
            playing = null;
            js("onPlay", "");
        }
    }

    /* ======================== ناردن (واتسئاپ ...) ======================== */

    private void share(String namesJson, String text, String phone) {
        try {
            ArrayList<File> fs = new ArrayList<>();
            boolean allImg = true;
            JSONArray a = new JSONArray(namesJson == null || namesJson.isEmpty() ? "[]" : namesJson);
            for (int i = 0; i < a.length(); i++) {
                File f = new File(mediaDir, safeName(a.getString(i)));
                if (!f.isFile()) continue;
                fs.add(f);
                if (!mimeOf(f.getName()).startsWith("image/")) allImg = false;
            }
            if (fs.isEmpty()) toast("وێنەکە نەدۆزرایەوە");
            else send(fs, allImg ? "image/jpeg" : "*/*", text, phone);
        } catch (Exception e) {
            toast("نەنێردرا: " + e.getMessage());
        }
    }

    /** پسوڵە وەک وێنە */
    private void shareImage(String dataUrl, String text, String phone) {
        try {
            File f = new File(shareDir(), "receipt_" + stamp() + ".jpg");
            try (OutputStream o = new FileOutputStream(f)) {
                o.write(dataBytes(dataUrl));
            }
            send(java.util.Collections.singletonList(f), "image/jpeg", text, phone);
        } catch (Exception e) {
            toast("نەنێردرا: " + e.getMessage());
        }
    }

    static byte[] dataBytes(String dataUrl) {
        return Base64.decode(dataUrl.substring(dataUrl.indexOf(',') + 1), Base64.DEFAULT);
    }

    private void send(java.util.List<File> files, String mime, String text, String phone) {
        ArrayList<Uri> uris = new ArrayList<>();
        for (File f : files) uris.add(shareUri(f));
        Intent i = new Intent(uris.size() == 1 ? Intent.ACTION_SEND : Intent.ACTION_SEND_MULTIPLE);
        i.setType(mime);
        if (uris.size() == 1) i.putExtra(Intent.EXTRA_STREAM, uris.get(0));
        else i.putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris);
        ClipData cd = ClipData.newRawUri("", uris.get(0));
        for (int k = 1; k < uris.size(); k++) cd.addItem(new ClipData.Item(uris.get(k)));
        i.setClipData(cd);
        if (text != null && !text.isEmpty()) i.putExtra(Intent.EXTRA_TEXT, text);
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        if (phone != null && !phone.isEmpty()) {
            // ڕاستەوخۆ بۆ چاتی کڕیار لە واتسئاپ
            for (String pkg : new String[]{"com.whatsapp", "com.whatsapp.w4b"}) {
                try {
                    startActivity(new Intent(i).setPackage(pkg).putExtra("jid", phone + "@s.whatsapp.net"));
                    return;
                } catch (ActivityNotFoundException ignored) {
                }
            }
        }
        startActivity(Intent.createChooser(i, "ناردن بە..."));
    }

    /* ======================== سکانی بارکۆد ======================== */

    private void scan(String cb) {
        withPerm(Manifest.permission.CAMERA, "مۆڵەتی کامیرا نەدرا", () -> {
            scanCb = cb;
            IntentIntegrator ii = new IntentIntegrator(this);
            ii.setDesiredBarcodeFormats(IntentIntegrator.ALL_CODE_TYPES);
            ii.setPrompt("بارکۆد / QR / IMEI بخە ناو چوارگۆشەکە\nدوگمەی بەرزکردنەوەی دەنگ = هەڵکردنی فلاش");
            ii.setBeepEnabled(true);
            ii.setOrientationLocked(false);
            ii.addExtra(Intents.Scan.SCAN_TYPE, Intents.Scan.MIXED_SCAN);
            ii.initiateScan();
        });
    }

    /* ======================== ئەنجامی چالاکییەکان ======================== */

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode == IntentIntegrator.REQUEST_CODE) {
            IntentResult r = IntentIntegrator.parseActivityResult(requestCode, resultCode, data);
            String cb = scanCb;
            scanCb = null;
            if (r != null && r.getContents() != null && cb != null) js("scanCb", cb, r.getContents().trim());
            return;
        }
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_FILE && fileCallback != null) {
            fileCallback.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(resultCode, data));
            fileCallback = null;
        } else if (requestCode == REQ_CAM) {
            if (resultCode == RESULT_OK && camFile != null && camFile.length() > 0) {
                processImage(camFile, camCb, true);
            } else {
                if (camFile != null) camFile.delete();
                js("onMediaErr");
            }
            camFile = null;
        } else if (requestCode == REQ_PICK) {
            if (resultCode != RESULT_OK || data == null || data.getData() == null) return;
            final Uri u = data.getData();
            final String cb = pickCb;
            new Thread(() -> {
                File tmp = new File(getCacheDir(), "pick_" + stamp());
                try (InputStream in = getContentResolver().openInputStream(u);
                     OutputStream out = new FileOutputStream(tmp)) {
                    copy(in, out);
                } catch (Exception e) {
                    toast("وێنەکە نەخوێندرایەوە");
                    tmp.delete();
                    return;
                }
                processImage(tmp, cb, true);
            }).start();
        } else if (requestCode == REQ_ZIP) {
            if (resultCode == RESULT_OK && data != null && data.getData() != null) importZip(data.getData());
        }
    }

    /** دوگمەی گەڕانەوە: سەرەتا پەنجەرە دادەخات، دواتر دەگەڕێتەوە بۆ سەرەکی، ئینجا ئەپەکە دادەخات */
    @Override
    public void onBackPressed() {
        web.evaluateJavascript("(window.appBack?appBack():false)", value -> {
            if (!"true".equals(value)) moveTaskToBack(true);
        });
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        if (camFile != null) out.putString("cam", camFile.getAbsolutePath());
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (rec != null) recStop();   // ئەگەر ئەپ دابخرێت، دەنگەکە ون نابێت
        stopPlay();
        web.onPause();
        awayAt = SystemClock.elapsedRealtime();
    }

    @Override
    protected void onResume() {
        super.onResume();
        web.onResume();
        if (awayAt > 0 && SystemClock.elapsedRealtime() - awayAt > 60_000) js("onAway");
    }

    @Override
    protected void onDestroy() {
        recRelease();
        stopPlay();
        super.onDestroy();
    }

    /* ======================== پردی JavaScript ======================== */

    /** ئەو فەنکشنانەی JavaScript بە window.Android بانگیان دەکات */
    private class Bridge {
        @JavascriptInterface
        public void saveFile(final String name, final String data, final String mime) {
            runOnUiThread(() -> MainActivity.this.saveFile(name, data, mime));
        }

        @JavascriptInterface
        public void print(final String title) {
            runOnUiThread(() -> {
                try {
                    PrintManager pm = (PrintManager) getSystemService(Context.PRINT_SERVICE);
                    pm.print(title, web.createPrintDocumentAdapter(title), new PrintAttributes.Builder().build());
                } catch (Exception e) {
                    toast("چاپ کار ناکات: " + e.getMessage());
                }
            });
        }

        @JavascriptInterface
        public void openUrl(final String url) {
            runOnUiThread(() -> openExternal(url));
        }

        @JavascriptInterface
        public void copy(final String text) {
            runOnUiThread(() -> {
                ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("HtaPhone", text));
            });
        }

        @JavascriptInterface
        public void statusBar(final String color, final boolean light) {
            runOnUiThread(() -> setBars(color, light));
        }

        /* --- وەشانی 5 --- */

        @JavascriptInterface
        public int version() {
            return 6;
        }

        @JavascriptInterface
        public void takePhoto(final String cb) {
            runOnUiThread(() -> MainActivity.this.takePhoto(cb));
        }

        @JavascriptInterface
        public void pickImage(final String cb) {
            runOnUiThread(() -> MainActivity.this.pickImage(cb));
        }

        @JavascriptInterface
        public void recStart() {
            runOnUiThread(MainActivity.this::recStart);
        }

        @JavascriptInterface
        public void recStop() {
            runOnUiThread(MainActivity.this::recStop);
        }

        @JavascriptInterface
        public void recCancel() {
            runOnUiThread(MainActivity.this::recCancel);
        }

        @JavascriptInterface
        public void play(final String name) {
            runOnUiThread(() -> MainActivity.this.play(name));
        }

        @JavascriptInterface
        public void stopPlay() {
            runOnUiThread(MainActivity.this::stopPlay);
        }

        @JavascriptInterface
        public void delMedia(final String name) {
            String n = safeName(name);
            if (!n.isEmpty()) new File(mediaDir, n).delete();
        }

        @JavascriptInterface
        public void share(final String namesJson, final String text, final String phone) {
            runOnUiThread(() -> MainActivity.this.share(namesJson, text, phone));
        }

        @JavascriptInterface
        public void scan(final String cb) {
            runOnUiThread(() -> MainActivity.this.scan(cb));
        }

        @JavascriptInterface
        public void exportZip(final String name, final String json) {
            runOnUiThread(() -> MainActivity.this.exportZip(name, json));
        }

        @JavascriptInterface
        public void importZip() {
            runOnUiThread(() -> {
                Intent i = new Intent(Intent.ACTION_GET_CONTENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType("*/*");
                try {
                    startActivityForResult(Intent.createChooser(i, "فایلی ZIP ی باکئەپ هەڵبژێرە"), REQ_ZIP);
                } catch (Exception e) {
                    toast("ناتوانرێت فایل هەڵبژێردرێت");
                }
            });
        }

        @JavascriptInterface
        public void autoBackup(final String json) {
            MainActivity.this.autoBackup(json);
        }

        /* --- وەشانی 6 --- */

        @JavascriptInterface
        public void ready() {
            runOnUiThread(() -> {
                pageReady = true;
                for (String q : jsQueue) web.evaluateJavascript(q, null);
                jsQueue.clear();
            });
        }

        @JavascriptInterface
        public String loadData() {
            try {
                return new String(new AtomicFile(new File(getFilesDir(), "data.json")).readFully(), StandardCharsets.UTF_8);
            } catch (Exception e) {
                return "";
            }
        }

        @JavascriptInterface
        public synchronized boolean saveData(final String json) {
            AtomicFile f = new AtomicFile(new File(getFilesDir(), "data.json"));
            FileOutputStream o = null;
            try {
                o = f.startWrite();
                o.write(json.getBytes(StandardCharsets.UTF_8));
                f.finishWrite(o);
                return true;
            } catch (Exception e) {
                if (o != null) f.failWrite(o);
                return false;
            }
        }

        @JavascriptInterface
        public void backupAs(final String name, final String json) {
            MainActivity.this.backupAs(safeName(name), json);
        }

        @JavascriptInterface
        public void shareZip(final String name, final String json) {
            runOnUiThread(() -> MainActivity.this.shareZip(name, json));
        }

        @JavascriptInterface
        public void shareImage(final String dataUrl, final String text, final String phone) {
            runOnUiThread(() -> MainActivity.this.shareImage(dataUrl, text, phone));
        }

        @JavascriptInterface
        public String qr(final String text) {
            return Printer.code(text, true);
        }

        @JavascriptInterface
        public String barcode(final String text) {
            return Printer.code(text, false);
        }

        @JavascriptInterface
        public void btList() {
            runOnUiThread(printer::list);
        }

        @JavascriptInterface
        public void printRaster(final String type, final String addr, final String png, final int copies, final boolean cut) {
            runOnUiThread(() -> printer.print(type, addr, png, copies, cut));
        }

        @JavascriptInterface
        public boolean pinHas(final String role) {
            return sec.has(role);
        }

        @JavascriptInterface
        public void pinSet(final String role, final String pin) {
            sec.set(role, pin);
        }

        @JavascriptInterface
        public String pinCheck(final String pin) {
            return sec.check(pin);
        }

        @JavascriptInterface
        public boolean bioReady() {
            return sec.bioReady();
        }

        @JavascriptInterface
        public void bio() {
            runOnUiThread(() -> sec.bio(ok -> js("onBio", ok)));
        }

        @JavascriptInterface
        public void askNotif() {
            if (Build.VERSION.SDK_INT >= 33) runOnUiThread(() -> withPerm(Manifest.permission.POST_NOTIFICATIONS,
                    "مۆڵەتی ئاگادارکردنەوە نەدرا", () -> { }));
        }

        @JavascriptInterface
        public void setReminders(final String json) {
            Reminder.store(MainActivity.this, json);
        }

        @JavascriptInterface
        public void cleanMedia(final String usedJson) {
            MainActivity.this.cleanMedia(usedJson);
        }
    }
}
