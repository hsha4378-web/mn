package com.mn.zagrosrally;

import android.app.Activity;
import android.app.ActivityManager;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.provider.MediaStore;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Shows the bundled 3D game full screen. Everything is served from the APK; nothing goes online. */
public class MainActivity extends Activity {
    private static final String HOST = "zagros-rally.invalid";
    private WebView web;
    private final Log log = new Log();

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (Build.VERSION.SDK_INT >= 28) {
            getWindow().getAttributes().layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        }
        if (Build.VERSION.SDK_INT >= 33) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(0, this::goBack);
        }
        open();
    }

    private void open() {
        web = new WebView(this);
        web.setBackgroundColor(0xFF0B0F15);
        web.setOverScrollMode(View.OVER_SCROLL_NEVER);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setTextZoom(100);
        web.addJavascriptInterface(log, "AndroidLog");
        web.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
                return serve(r.getUrl());
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                return true;
            }

            @Override
            public boolean onRenderProcessGone(WebView v, RenderProcessGoneDetail d) {
                // the system reclaimed the graphics process: start the game again instead of crashing
                log.add("E 0 graphics process gone, " + (d.didCrash() ? "crashed" : "taken by the system (memory)") + "\n");
                v.destroy();
                open();
                return true;
            }
        });
        setContentView(web);
        web.loadUrl("https://" + HOST + "/index.html");
        hideBars();
    }

    private WebResourceResponse serve(Uri u) {
        String path = u.getPath();
        if (HOST.equals(u.getHost()) && path != null && !path.contains("..")) {
            String type = path.endsWith(".html") ? "text/html"
                    : path.endsWith(".js") ? "text/javascript"
                    : path.endsWith(".ttf") ? "font/ttf"
                    : path.endsWith(".jpg") ? "image/jpeg"
                    : path.endsWith(".json") ? "application/json" : "application/octet-stream";
            try {
                return new WebResourceResponse(type, type.startsWith("text/") ? "utf-8" : null,
                        getAssets().open("www" + path));
            } catch (IOException ignored) {
                // falls through to 404
            }
        }
        return new WebResourceResponse("text/plain", "utf-8", 404, "Not Found", null,
                new ByteArrayInputStream(new byte[0]));
    }

    private void hideBars() {
        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
            WindowInsetsController c = getWindow().getInsetsController();
            if (c != null) {
                c.hide(WindowInsets.Type.systemBars());
                c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            }
        } else {
            getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                    | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        }
    }

    @Override
    public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (focused) hideBars();
    }

    private void goBack() {
        web.evaluateJavascript("!!(window.onAndroidBack&&window.onAndroidBack())",
                v -> { if (!"true".equals(v)) moveTaskToBack(true); });
    }

    @Override
    @SuppressWarnings({"deprecation", "GestureBackNavigation"}) // Android 12 and older only
    public void onBackPressed() {
        goBack();
    }

    @Override
    protected void onPause() {
        web.evaluateJavascript("window.onAndroidPause&&window.onAndroidPause()", null);
        web.onPause();
        super.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        web.onResume();
        web.evaluateJavascript("window.onAndroidResume&&window.onAndroidResume()", null);
        hideBars();
    }

    /** The game's log (js/log.js): one file inside the app, never larger than about 1 MB. It leaves the phone only through {@link #share}. */
    private final class Log {
        private static final int MAX = 1_000_000;
        private final ExecutorService io = Executors.newSingleThreadExecutor();

        private File file() {
            return new File(getFilesDir(), "log.txt");
        }

        @JavascriptInterface
        public void add(String text) {
            io.execute(() -> {
                try {
                    if (file().length() > MAX) {
                        byte[] end = tail(MAX / 2);
                        try (FileOutputStream o = new FileOutputStream(file())) {
                            o.write(end);
                        }
                    }
                    try (FileOutputStream o = new FileOutputStream(file(), true)) {
                        o.write(text.getBytes(StandardCharsets.UTF_8));
                    }
                } catch (IOException ignored) {
                    // no room: the game goes on without a log
                }
            });
        }

        /** The last part of the file, from the start of a line. */
        private byte[] tail(int max) throws IOException {
            try (RandomAccessFile f = new RandomAccessFile(file(), "r")) {
                long from = Math.max(0, f.length() - max);
                f.seek(from);
                if (from > 0) f.readLine();
                byte[] b = new byte[(int) (f.length() - f.getFilePointer())];
                f.readFully(b);
                return b;
            }
        }

        @JavascriptInterface
        public String device() {
            String v = "?";
            try {
                PackageInfo p = getPackageManager().getPackageInfo(getPackageName(), 0);
                v = p.versionName;
            } catch (Exception ignored) {
                // stays unknown
            }
            PackageInfo w = WebView.getCurrentWebViewPackage();
            return "app " + v + " | " + Build.MANUFACTURER + " " + Build.MODEL + " (" + Build.HARDWARE + ") android "
                    + Build.VERSION.RELEASE + " | webview " + (w == null ? "?" : w.versionName);
        }

        @JavascriptInterface
        public String state() {
            ActivityManager.MemoryInfo i = new ActivityManager.MemoryInfo();
            ((ActivityManager) getSystemService(Context.ACTIVITY_SERVICE)).getMemoryInfo(i);
            PowerManager p = (PowerManager) getSystemService(Context.POWER_SERVICE);
            return "memory free " + i.availMem / 1048576 + " of " + i.totalMem / 1048576 + " MB" + (i.lowMemory ? " LOW" : "")
                    + " | heat " + (Build.VERSION.SDK_INT >= 29 ? p.getCurrentThermalStatus() : -1)
                    + " | power saving " + p.isPowerSaveMode();
        }

        @JavascriptInterface
        public void share() {
            io.execute(() -> {
                try {
                    byte[] b = tail(MAX);
                    Intent s = new Intent(Intent.ACTION_SEND).setType("text/plain");
                    if (Build.VERSION.SDK_INT >= 29) {
                        // a copy in the phone's Download folder, so that it can also be attached later
                        ContentValues c = new ContentValues();
                        c.put(MediaStore.MediaColumns.DISPLAY_NAME, "drive-kurdistan-log-"
                                + new SimpleDateFormat("MMdd-HHmm", Locale.US).format(new Date()) + ".txt");
                        c.put(MediaStore.MediaColumns.MIME_TYPE, "text/plain");
                        Uri u = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, c);
                        if (u == null) throw new IOException("no file");
                        try (OutputStream o = getContentResolver().openOutputStream(u)) {
                            if (o == null) throw new IOException("no stream");
                            o.write(b);
                        }
                        s.putExtra(Intent.EXTRA_STREAM, u).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        s.setClipData(android.content.ClipData.newRawUri("", u));
                    } else {
                        int n = Math.min(b.length, 90_000);
                        s.putExtra(Intent.EXTRA_TEXT, new String(b, b.length - n, n, StandardCharsets.UTF_8));
                    }
                    runOnUiThread(() -> startActivity(Intent.createChooser(s, null)));
                } catch (Exception e) {
                    add("E 0 share " + e + "\n");
                }
            });
        }
    }
}
