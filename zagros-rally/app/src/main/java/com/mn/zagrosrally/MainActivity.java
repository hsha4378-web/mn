package com.mn.zagrosrally;

import android.app.Activity;
import android.app.ActivityManager;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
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
import android.widget.Toast;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.security.PublicKey;
import java.security.cert.CertificateFactory;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Shows the bundled 3D game full screen. Everything is served from the APK or from an update which the game fetched by itself (Online). */
public class MainActivity extends Activity {
    private static final int SIGN = 10;
    private static final int MIC = 11;
    private android.webkit.PermissionRequest hearing;
    private static final String HOST = "zagros-rally.invalid";
    private WebView web;
    private static final int WHERE = 8;
    private static final int FILM = 9;
    private final Log log = new Log();
    private final Place place = new Place();
    private final Media media = new Media();
    private Update update;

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
        // an error of the app itself is written down as well
        Thread.UncaughtExceptionHandler was = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((t, e) -> {
            log.last("E 0 app stopped: " + android.util.Log.getStackTraceString(e).replace("\n", " ") + "\n");
            if (was != null) was.uncaughtException(t, e);
        });
        update = new Update(new File(getFilesDir(), "update"), appCode());
        log.add("I 0 === app opened " + new Date() + " " + log.device() + " | " + log.state() + "\n" + ends());
        // a newer app laid over this one brings its own files: an older update must not hide them
        String own = apkName();
        if (update.version() != null && own != null && Update.later(own, update.version())) update.clear();
        open();
    }

    private void open() {
        place.end();
        String was = update.version();
        if (update.starting()) {
            bad(was);
            log.add("E 0 update taken back: it did not start\n");
            say("نوێکردنەوەکە کاری نەکرد، یارییەکە گەڕایەوە بۆ وەشانی پێشوو");
        }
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
        web.setWebChromeClient(new android.webkit.WebChromeClient() {
            // the voice of the online game (js/net.js): the microphone, for the game's own page only
            @Override
            public void onPermissionRequest(android.webkit.PermissionRequest r) {
                boolean mine = HOST.equals(r.getOrigin().getHost());
                boolean audio = java.util.Arrays.asList(r.getResources()).contains(android.webkit.PermissionRequest.RESOURCE_AUDIO_CAPTURE);
                if (!mine || !audio) {
                    r.deny();
                } else if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                    r.grant(new String[]{android.webkit.PermissionRequest.RESOURCE_AUDIO_CAPTURE});
                } else {
                    if (hearing != null) hearing.deny();
                    hearing = r;
                    requestPermissions(new String[]{android.Manifest.permission.RECORD_AUDIO}, MIC);
                }
            }
        });
        web.addJavascriptInterface(log, "AndroidLog");
        web.addJavascriptInterface(new Updates(), "AndroidUpdate");
        web.addJavascriptInterface(place, "AndroidPlace");
        web.addJavascriptInterface(media, "AndroidMedia");
        web.addJavascriptInterface(new Google(), "AndroidGoogle");
        web.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageStarted(WebView v, String url, android.graphics.Bitmap icon) {
                // begun again and again without ever reaching the menu: only an update can help
                if (!menu && ++pages >= 3) {
                    stuck = true;
                    log.add("E 0 the menu was not reached " + (pages - 1) + " times\n");
                    online();
                }
            }

            @Override
            public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
                Uri u = r.getUrl();
                // the only places outside the game that it may talk to: Google sign-in and the coin book (js/cloud.js)
                if ("https".equals(u.getScheme()) && CLOUD.contains(u.getHost())) return null;
                return serve(u);
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                return true;
            }

            @Override
            public boolean onRenderProcessGone(WebView v, RenderProcessGoneDetail d) {
                // the system reclaimed the graphics process: start the game again instead of crashing
                log.add("E 0 graphics process gone, " + (d.didCrash() ? "crashed" : "taken by the system (memory)") + " | " + log.state() + "\n");
                log.show(0);
                v.destroy();
                open();
                return true;
            }
        });
        setContentView(web);
        web.loadUrl("https://" + HOST + "/index.html" + (getPackageName().endsWith(".mytown") ? "?pub" : "?full"));
        hideBars();
    }

    private static final java.util.List<String> CLOUD = java.util.Arrays.asList(
            "identitytoolkit.googleapis.com", "securetoken.googleapis.com", "firestore.googleapis.com");

    /** Sign-in with Google: the page gets the token Google made for it, nothing else. */
    private final class Google {
        @JavascriptInterface
        public void signIn(String clientId) {
            runOnUiThread(() -> {
                try {
                    com.google.android.gms.auth.api.signin.GoogleSignInClient c = com.google.android.gms.auth.api.signin.GoogleSignIn.getClient(MainActivity.this,
                            new com.google.android.gms.auth.api.signin.GoogleSignInOptions.Builder(com.google.android.gms.auth.api.signin.GoogleSignInOptions.DEFAULT_SIGN_IN)
                                    .requestIdToken(clientId).requestEmail().build());
                    // signed out first, so that the player is asked which account
                    c.signOut().addOnCompleteListener(t -> startActivityForResult(c.getSignInIntent(), SIGN));
                } catch (RuntimeException e) {
                    google(null, -1);
                }
            });
        }
    }

    private void google(String token, int code) {
        if (!isDestroyed()) web.evaluateJavascript("window.onGoogle&&window.onGoogle(" + (token == null ? "null" : org.json.JSONObject.quote(token)) + "," + code + ")", null);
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
                File f = update.find(path);
                return new WebResourceResponse(type, type.startsWith("text/") ? "utf-8" : null,
                        f != null ? new FileInputStream(f) : getAssets().open("www" + path));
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
        place.quiet();
        log.show(500);
        shown = false;
        super.onPause();
    }

    /** Out of sight: the film ends here, so that nothing but the game is on it. */
    @Override
    protected void onStop() {
        media.end();
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        media.end();
        if (Recorder.ear == media) Recorder.ear = null;
        super.onDestroy();
    }

    @Override
    protected void onResume() {
        super.onResume();
        web.onResume();
        place.go();
        web.evaluateJavascript("window.onAndroidResume&&window.onAndroidResume()", null);
        hideBars();
        shown = true;
        if (toInstall) hand();
        online();
    }

    private int appCode() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionCode;
        } catch (PackageManager.NameNotFoundException e) {
            return 0;
        }
    }

    private void say(String text) {
        Toast.makeText(this, text, Toast.LENGTH_LONG).show();
    }

    @Override
    @SuppressWarnings("deprecation") // the plain activity has no other way
    protected void onActivityResult(int code, int result, Intent i) {
        super.onActivityResult(code, result, i);
        if (code == FILM) media.answered(result, i);
        if (code == SIGN) {
            try {
                google(com.google.android.gms.auth.api.signin.GoogleSignIn.getSignedInAccountFromIntent(i)
                        .getResult(com.google.android.gms.common.api.ApiException.class).getIdToken(), 0);
            } catch (com.google.android.gms.common.api.ApiException e) {
                log.add("E 0 google sign-in " + e.getStatusCode() + "\n");
                google(null, e.getStatusCode());
            }
        }
    }

    /** The key this app is signed with: updates must carry the same signature. */
    @SuppressWarnings("deprecation")
    private PublicKey key() throws Exception {
        Signature[] s = Build.VERSION.SDK_INT >= 28
                ? getPackageManager().getPackageInfo(getPackageName(), PackageManager.GET_SIGNING_CERTIFICATES).signingInfo.getApkContentsSigners()
                : getPackageManager().getPackageInfo(getPackageName(), PackageManager.GET_SIGNATURES).signatures;
        return CertificateFactory.getInstance("X.509").generateCertificate(new ByteArrayInputStream(s[0].toByteArray())).getPublicKey();
    }

    private volatile boolean asking;
    private volatile boolean menu;
    private volatile boolean stuck;
    private int pages;

    /** Why the app ended the last times, as the phone remembers it. */
    private String ends() {
        if (Build.VERSION.SDK_INT < 30) return "";
        StringBuilder s = new StringBuilder();
        try {
            for (android.app.ApplicationExitInfo x : ((ActivityManager) getSystemService(Context.ACTIVITY_SERVICE)).getHistoricalProcessExitReasons(getPackageName(), 0, 4))
                s.append("I 0 ended ").append(new Date(x.getTimestamp())).append(" reason ").append(x.getReason()).append(" status ").append(x.getStatus())
                        .append(" memory ").append(x.getPss() / 1024).append(" MB ").append(x.getDescription()).append('\n');
        } catch (RuntimeException e) {
            // not told
        }
        return s.toString();
    }
    private long asked;
    private String told = "";
    /** An update from the internet that waits for a quiet moment. */
    private volatile File ready;
    /** The whole app has been fetched while the game was out of sight: installed when it is back. */
    private boolean toInstall;
    private boolean shown;
    private volatile String readyFor;

    /** This update did not work here: it is not fetched again. */
    private void bad(String version) {
        if (version != null) getSharedPreferences("update", MODE_PRIVATE).edit().putString("bad", version).apply();
    }

    private String apkName() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (PackageManager.NameNotFoundException e) {
            return null;
        }
    }

    private String now() {
        String v = update.version();
        if (v != null) return v;
        try {
            v = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (PackageManager.NameNotFoundException ignored) {
            // as if it were the first
        }
        return v == null ? "0" : v;
    }

    /** The line that says where updates are; an update may bring another one. */
    private String from() throws IOException {
        File f = update.find("/update-from.txt");
        try (InputStream i = f != null ? new FileInputStream(f) : getAssets().open("www/update-from.txt")) {
            byte[] b = new byte[300];
            int n = i.read(b);
            return Online.place(new String(b, 0, Math.max(0, n), StandardCharsets.UTF_8));
        }
    }

    /** This app is too old for the updates: the whole app has to be fetched anew. Only the public game has a place for that. */
    private void newer(String apk) {
        if (isDestroyed() || isFinishing()) return;
        if (apk.isEmpty() || !getPackageName().endsWith(".mytown")) {
            say("ئەپێکی نوێتر هەیە. APKـی نوێ لە خاوەنی یارییەکە وەربگرە");
            return;
        }
        ask("ئەپی نوێ هات", "یارییەکە خۆی دایدەبەزێنێت (نزیکەی ٨٠ مێگابایت)، پاشان تۆ تەنها دەست لە «دامەزراندن» بدە. کۆین و ماڵەکەت دەمێننەوە.", "نوێی بکەوە", () -> bring(apk));
    }

    private void ask(String title, String text, String yes, Runnable go) {
        new android.app.AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(title).setMessage(text)
                .setPositiveButton(yes, (d, w) -> go.run())
                .setNegativeButton("دواتر", null)
                .show();
    }

    /** The whole app, fetched by the game itself; the folder is open to the phone's installer only (res/xml/apk.xml). */
    private File whole() {
        return new File(new File(getCacheDir(), "apk"), "my-town.apk");
    }

    /** Is the file a later version of this very app, all of it? */
    private boolean later(File f) {
        PackageInfo p = f.isFile() ? getPackageManager().getPackageArchiveInfo(f.getPath(), 0) : null;
        return p != null && getPackageName().equals(p.packageName) && p.versionCode > appCode();
    }

    private void bring(String apk) {
        if (isDestroyed() || isFinishing()) return;
        android.widget.ProgressBar bar = new android.widget.ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(1000);
        int pad = Math.round(24 * getResources().getDisplayMetrics().density);
        bar.setPadding(pad, pad / 2, pad, pad / 2);
        java.util.concurrent.atomic.AtomicBoolean stop = new java.util.concurrent.atomic.AtomicBoolean();
        android.app.AlertDialog d = new android.app.AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("ئەپی نوێ دادەبەزێت…").setMessage(" ").setView(bar).setCancelable(false)
                .setNegativeButton("هەڵوەشاندنەوە", (x, w) -> stop.set(true)).show();
        new Thread(() -> {
            File f = whole();
            String bad = null;
            try {
                if (!later(f)) {
                    File up = f.getParentFile();
                    if (up == null || !up.isDirectory() && !up.mkdirs()) throw new IOException("no folder");
                    long[] shown = {0};
                    Online.app(apk, f, (now, all) -> {
                        long t = android.os.SystemClock.elapsedRealtime();
                        if (t - shown[0] > 200 || now == all) {
                            shown[0] = t;
                            runOnUiThread(() -> {
                                bar.setProgress((int) (now * 1000 / all));
                                d.setMessage(now / 1_000_000 + " / " + all / 1_000_000 + " MB");
                            });
                        }
                        return !stop.get() && !isDestroyed();
                    });
                    if (!later(f)) {
                        f.delete();
                        throw new IOException("not a later app");
                    }
                }
            } catch (Exception e) {
                bad = String.valueOf(e);
                log.add("I 0 app not fetched: " + e + "\n");
            }
            String no = bad;
            runOnUiThread(() -> {
                if (isDestroyed()) return;
                d.dismiss();
                if (stop.get()) return;
                if (no == null) {
                    toInstall = true;
                    if (shown) hand();
                } else ask("نەدابەزی", "ئینتەرنێت و شوێنی بەتاڵی مۆبایلەکەت بپشکنە و دووبارە هەوڵ بدە.", "دووبارە", () -> bring(apk));
            });
        }).start();
    }

    /** Opens the phone's own page "install?"; the phone asks there once whether this app may do so. */
    private void hand() {
        toInstall = false;
        try {
            Uri u = androidx.core.content.FileProvider.getUriForFile(this, getPackageName() + ".apk", whole());
            startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(u, "application/vnd.android.package-archive")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (RuntimeException e) {
            log.add("E 0 app not installed: " + e + "\n");
            say("دامەزراندنەکە نەکرایەوە");
        }
    }

    /** Asks at the start, and when the game comes back to the screen after half an hour, whether there is a newer update, and fetches it. */
    private void online() {
        long t = android.os.SystemClock.elapsedRealtime();
        if (!menu && !stuck || asking || ready != null || asked != 0 && t - asked < 1_800_000) return;
        asking = true;
        asked = t;
        new Thread(() -> {
            try {
                String at = from();
                if (at == null) return;
                Online.News n = Online.news(at);
                int app = appCode();
                if (n.base > app && !n.version.equals(told)) {
                    told = n.version;
                    runOnUiThread(() -> newer(n.apk));
                }
                if (n.base <= app) whole().delete(); // it has been installed
                if (n.base != app || n.file.isEmpty() || !Update.later(n.version, now())
                        || n.version.equals(getSharedPreferences("update", MODE_PRIVATE).getString("bad", ""))) return;
                // a big one waits for wifi
                if (n.size > 15_000_000 && ((android.net.ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE)).isActiveNetworkMetered()) {
                    log.add("I 0 update " + n.version + " waits for wifi\n");
                    return;
                }
                File f = new File(getCacheDir(), "net-" + n.version + ".zip");
                if (f.length() != n.size) Online.fetch(at, n, f);
                String in;
                try (InputStream i = new FileInputStream(f)) {
                    in = update.peek(i);
                }
                if (!n.version.equals(in)) {
                    f.delete();
                    throw new IOException("the zip is not " + n.version);
                }
                readyFor = n.version;
                ready = f;
                log.add("I 0 update " + n.version + " fetched\n");
                // the game says when; one that cannot answer is replaced at once
                runOnUiThread(() -> {
                    if (stuck) put();
                    else if (!isDestroyed()) web.evaluateJavascript("window.onUpdateReady?(onUpdateReady(),1):0", r -> {
                        if (!"1".equals(r)) put();
                    });
                });
            } catch (Exception e) {
                asked = Math.max(1, t - 1_500_000); // again in five minutes
                log.add("I 0 update not asked: " + e + "\n");
            } finally {
                asking = false;
            }
        }).start();
    }

    /** Puts the fetched update in place and starts the game anew. */
    private void put() {
        File f = ready;
        String v = readyFor;
        if (f == null) return;
        ready = null;
        log.io.execute(() -> {
            boolean done = false;
            try (InputStream in = new FileInputStream(f)) {
                update.install(in, key());
                done = true;
            } catch (Update.Refused e) {
                log.add("E 0 update refused: " + e.why + "\n");
                if (!"room".equals(e.why)) bad(v);
            } catch (Exception e) {
                log.add("E 0 update " + e + "\n");
            }
            f.delete();
            if (done) runOnUiThread(() -> {
                if (isDestroyed()) return;
                say("یارییەکە خۆی نوێ کردەوە بۆ وەشانی " + v);
                stuck = false;
                pages = 0;
                web.clearCache(true);
                web.destroy();
                open();
            });
        });
    }

    /** What the game can ask about updates. */
    private final class Updates {
        @JavascriptInterface
        public String version() {
            String v = update.version();
            if (v != null) return v;
            try {
                return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
            } catch (PackageManager.NameNotFoundException e) {
                return "";
            }
        }

        /** The menu is on the screen. */
        @JavascriptInterface
        public void works() {
            update.works();
            menu = true;
            stuck = false;
            log.show(0);
            runOnUiThread(MainActivity.this::online);
        }

        /** The update that was fetched may be put in place now. */
        @JavascriptInterface
        public void apply() {
            runOnUiThread(MainActivity.this::put);
        }
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] names, int[] given) {
        super.onRequestPermissionsResult(code, names, given);
        if (code == WHERE) place.answered();
        if (code == MIC && hearing != null) {
            if (given.length > 0 && given[0] == PackageManager.PERMISSION_GRANTED) hearing.grant(new String[]{android.webkit.PermissionRequest.RESOURCE_AUDIO_CAPTURE});
            else hearing.deny();
            hearing = null;
        }
    }

    /** Pictures and films of the game (js/media.js). Both land in the phone's gallery, folder "Drive Kurdistan". */
    private final class Media implements Recorder.Ear {
        private int side = 1080, rate = 14_000_000, hz;
        private boolean asking;

        /** 0 not on this phone, 1 pictures, 3 pictures and films. */
        @JavascriptInterface
        public int can() {
            return Build.VERSION.SDK_INT < 29 ? 0 : Recorder.can(MainActivity.this) ? 3 : 1;
        }

        private void tell(String js) {
            if (!isDestroyed()) web.evaluateJavascript(js, null);
        }

        /** A finished picture as JPEG in base64. */
        @JavascriptInterface
        public void photo(String jpeg) {
            if (Build.VERSION.SDK_INT < 29) return;
            log.io.execute(() -> {
                boolean good = false;
                Uri u = null;
                try {
                    byte[] b = android.util.Base64.decode(jpeg, android.util.Base64.DEFAULT);
                    ContentValues c = new ContentValues();
                    c.put(MediaStore.MediaColumns.DISPLAY_NAME, "Drive Kurdistan " + new SimpleDateFormat("yyyy-MM-dd HH.mm.ss.SSS", Locale.US).format(new Date()) + ".jpg");
                    c.put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg");
                    c.put(MediaStore.MediaColumns.RELATIVE_PATH, android.os.Environment.DIRECTORY_PICTURES + "/Drive Kurdistan");
                    c.put(MediaStore.MediaColumns.IS_PENDING, 1);
                    u = getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, c);
                    if (u == null) throw new IOException("no file");
                    try (OutputStream o = getContentResolver().openOutputStream(u)) {
                        if (o == null) throw new IOException("no stream");
                        o.write(b);
                    }
                    c.clear();
                    c.put(MediaStore.MediaColumns.IS_PENDING, 0);
                    getContentResolver().update(u, c, null, null);
                    good = true;
                } catch (Exception e) {
                    log.add("E 0 photo " + e + "\n");
                    if (u != null) getContentResolver().delete(u, null, null);
                }
                String js = "window.onShot&&window.onShot(" + good + ")";
                runOnUiThread(() -> tell(js));
            });
        }

        /** Starts a film: Android asks the player each time whether the screen may be filmed. */
        @JavascriptInterface
        public void film(int shortSide, int bits, int soundRate) {
            runOnUiThread(() -> {
                if (Build.VERSION.SDK_INT < 29 || asking || Recorder.now != null) return;
                asking = true;
                side = Math.max(480, Math.min(1440, shortSide));
                rate = Math.max(2_000_000, Math.min(40_000_000, bits));
                hz = soundRate;
                ask();
            });
        }

        @SuppressWarnings("deprecation") // the plain activity has no other way
        void ask() {
            if (!asking || Build.VERSION.SDK_INT < 29) return;
            try {
                android.media.projection.MediaProjectionManager m = getSystemService(android.media.projection.MediaProjectionManager.class);
                startActivityForResult(Build.VERSION.SDK_INT >= 34
                        ? m.createScreenCaptureIntent(android.media.projection.MediaProjectionConfig.createConfigForDefaultDisplay())
                        : m.createScreenCaptureIntent(), FILM);
            } catch (RuntimeException e) {
                asking = false;
                rec("err", null, "ask " + e);
            }
        }

        void answered(int result, Intent data) {
            asking = false;
            if (Build.VERSION.SDK_INT < 29) return;
            if (result != RESULT_OK || data == null) {
                rec("no", null, "");
                return;
            }
            Recorder.ear = this;
            try {
                Recorder.start(MainActivity.this, result, data, side, rate, hz);
            } catch (RuntimeException e) {
                rec("err", null, "start " + e);
            }
        }

        /** The clock of the film, in microseconds. */
        @JavascriptInterface
        public double clock() {
            return System.nanoTime() / 1000.0;
        }

        /** A piece of the game's own sound: when it was heard, 16 bit samples of two channels in base64. */
        @JavascriptInterface
        public void sound(double at, String pcm) {
            if (Build.VERSION.SDK_INT < 29) return;
            Recorder r = Recorder.now;
            if (r != null) r.sound((long) at, android.util.Base64.decode(pcm, android.util.Base64.DEFAULT));
        }

        @JavascriptInterface
        public void stop() {
            runOnUiThread(this::end);
        }

        void end() {
            if (Build.VERSION.SDK_INT >= 29 && Recorder.now != null) Recorder.now.finish();
        }

        @Override
        public void rec(String what, Uri film, String why) {
            if (!why.isEmpty()) log.add(("err".equals(what) || "log".equals(what) ? "E" : "I") + " 0 film " + what + " " + why.replace('\n', ' ') + "\n");
            if ("log".equals(what)) return;
            tell("window.onFilm&&window.onFilm('" + what + "')");
        }
    }

    /** Where the phone is (js/gps.js): only between the player's touch on the button and the end of the search. Never saved, never logged. */
    private final class Place implements LocationListener {
        private boolean wanted;
        private boolean asking;
        private boolean running;

        private boolean may() {
            return checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
        }

        private LocationManager man() {
            return (LocationManager) getSystemService(Context.LOCATION_SERVICE);
        }

        private void tell(String js) {
            if (!isDestroyed()) web.evaluateJavascript(js, null);
        }

        private void no(String why) {
            end();
            tell("window.onPlaceNo&&window.onPlaceNo('" + why + "')");
        }

        @JavascriptInterface
        public void start() {
            runOnUiThread(() -> {
                wanted = true;
                if (may()) go();
                else if (!asking) {
                    asking = true;
                    requestPermissions(new String[]{android.Manifest.permission.ACCESS_FINE_LOCATION, android.Manifest.permission.ACCESS_COARSE_LOCATION}, WHERE);
                }
            });
        }

        @JavascriptInterface
        public void stop() {
            runOnUiThread(this::end);
        }

        void answered() {
            asking = false;
            if (!wanted) return;
            if (!may()) {
                boolean rough = checkSelfPermission(android.Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
                no(rough ? "rough" : "deny");
                return;
            }
            tell("window.onPlaceNo&&window.onPlaceNo('wait')"); // the time for the question does not count
            go();
        }

        /** Listens to every source the phone has switched on. */
        void go() {
            if (!wanted || running || asking || !may()) return;
            LocationManager m = man();
            for (String p : new String[]{LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER, "fused"}) {
                try {
                    if (m.getAllProviders().contains(p) && m.isProviderEnabled(p)) {
                        m.requestLocationUpdates(p, 1000, 0, this, android.os.Looper.getMainLooper());
                        running = true;
                    }
                } catch (SecurityException | IllegalArgumentException e) {
                    log.add("E 0 place " + e.getClass().getSimpleName() + "\n");
                }
            }
            if (!running) no("off");
        }

        /** No listening while the game is not in front. */
        void quiet() {
            if (running) man().removeUpdates(this);
            running = false;
        }

        void end() {
            wanted = false;
            quiet();
        }

        @Override
        public void onLocationChanged(Location l) {
            long age = (android.os.SystemClock.elapsedRealtimeNanos() - l.getElapsedRealtimeNanos()) / 1_000_000;
            if (!wanted || age > 10_000 || !l.hasAccuracy()) return;
            tell(String.format(Locale.US, "window.onPlace&&window.onPlace(%.7f,%.7f,%.1f)", l.getLatitude(), l.getLongitude(), l.getAccuracy()));
        }

        // Android 10 and older call these; without them the game would stop there
        @Override
        public void onStatusChanged(String p, int s, Bundle b) {
        }

        @Override
        public void onProviderEnabled(String p) {
        }

        @Override
        public void onProviderDisabled(String p) {
        }
    }

    /** The game's log (js/log.js): one file inside the app, never larger than about 1 MB. It leaves the phone only through {@link #share}.
     *  Its last part also lies in the phone's folder Download/My Town, where the player can find it when the game does not open. */
    private final class Log {
        private static final int MAX = 1_000_000;
        private final ExecutorService io = Executors.newSingleThreadExecutor();

        private File file() {
            return new File(getFilesDir(), "log.txt");
        }

        private final android.os.Handler later = new android.os.Handler(android.os.Looper.getMainLooper());
        private final Runnable copy = () -> io.execute(this::copyOut);
        private long due;

        private String shownName() {
            return getPackageName().endsWith(".mytown") ? "my-town-log.txt" : "gerani-min-log.txt";
        }

        /** Renews the file in the phone's folder, in ms at the latest. */
        void show(long ms) {
            later.post(() -> {
                long t = android.os.SystemClock.uptimeMillis() + ms;
                if (due != 0 && due <= t) return;
                later.removeCallbacks(copy);
                due = t;
                later.postAtTime(copy, t);
            });
        }

        private void copyOut() {
            later.post(() -> due = 0);
            try {
                byte[] b = tail(400_000);
                if (Build.VERSION.SDK_INT < 29) {
                    File d = getExternalFilesDir(null);
                    if (d != null) try (FileOutputStream o = new FileOutputStream(new File(d, shownName()))) {
                        o.write(b);
                    }
                    return;
                }
                android.content.SharedPreferences p = getSharedPreferences("log", MODE_PRIVATE);
                String at = p.getString("uri", null);
                if (at != null && write(Uri.parse(at), b)) return;
                // the first time, or the player has deleted it
                ContentValues c = new ContentValues();
                c.put(MediaStore.MediaColumns.DISPLAY_NAME, shownName());
                c.put(MediaStore.MediaColumns.MIME_TYPE, "text/plain");
                c.put(MediaStore.MediaColumns.RELATIVE_PATH, "Download/My Town");
                Uri u = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, c);
                if (u != null && write(u, b)) p.edit().putString("uri", u.toString()).apply();
            } catch (IOException | RuntimeException e) {
                // no room or not allowed: the game goes on without it
            }
        }

        private boolean write(Uri u, byte[] b) {
            try (OutputStream o = getContentResolver().openOutputStream(u, "wt")) {
                if (o == null) return false;
                o.write(b);
                return true;
            } catch (IOException | RuntimeException e) {
                return false;
            }
        }

        /** Written at once, for an app that is about to end. */
        void last(String text) {
            try (FileOutputStream o = new FileOutputStream(file(), true)) {
                o.write(text.getBytes(StandardCharsets.UTF_8));
            } catch (IOException ignored) {
                // nothing more can be done
            }
        }

        @JavascriptInterface
        public void add(String text) {
            show(menu ? 30_000 : 1_000);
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
            return "app " + v + (update.version() == null ? "" : " update " + update.version()) + " | " + Build.MANUFACTURER + " " + Build.MODEL + " (" + Build.HARDWARE + ") android "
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
