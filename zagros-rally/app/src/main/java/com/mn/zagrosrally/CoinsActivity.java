package com.mn.zagrosrally;

import android.app.Activity;
import android.content.ContentValues;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.MediaStore;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import com.google.android.gms.auth.api.signin.GoogleSignIn;
import com.google.android.gms.auth.api.signin.GoogleSignInClient;
import com.google.android.gms.auth.api.signin.GoogleSignInOptions;
import com.google.android.gms.common.api.ApiException;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.security.PublicKey;
import java.security.cert.CertificateFactory;

/** The owner's control app (./gradlew -Pcoins): players, coins and reports. One page, Google sign-in, nothing of the game. It updates itself like the game (Online, Update; tools/publish.py control). */
public class CoinsActivity extends Activity {
    private static final String HOST = "zagros-rally.invalid";
    private static final int SIGN = 10, PICK = 11;
    private static final java.util.List<String> CLOUD = java.util.Arrays.asList(
            "identitytoolkit.googleapis.com", "securetoken.googleapis.com", "firestore.googleapis.com");
    private WebView web;
    private Update update;
    private volatile boolean asking;
    private long asked;
    /** What the search for an update is doing, for the page: look, get, new (nothing newer), net, bad, in. */
    private volatile String state = "";
    private volatile File coming;
    private volatile long whole;
    private ValueCallback<Uri[]> picking;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        update = new Update(new File(getFilesDir(), "update"), appCode());
        String was = update.version();
        if (update.starting()) bad(was);
        web = new WebView(this);
        web.setBackgroundColor(0xFF0B0F15);
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setDomStorageEnabled(true);
        web.getSettings().setAllowFileAccess(false);
        web.getSettings().setAllowContentAccess(true);
        web.addJavascriptInterface(new Google(), "AndroidGoogle");
        web.addJavascriptInterface(new Share(), "AndroidShare");
        web.addJavascriptInterface(new Updates(), "AndroidUpdate");
        web.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
                Uri u = r.getUrl();
                if ("https".equals(u.getScheme()) && CLOUD.contains(u.getHost())) return null;
                return serve(u);
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                return !HOST.equals(r.getUrl().getHost());
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            /** The model of a car, a house or a person (js/add.js). Any kind of file: phones do not know what a GLB is. */
            @Override
            @SuppressWarnings("deprecation")
            public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams p) {
                if (picking != null) picking.onReceiveValue(null);
                picking = cb;
                try {
                    startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), PICK);
                } catch (android.content.ActivityNotFoundException e) {
                    picking = null;
                    return false;
                }
                return true;
            }
        });
        setContentView(web);
        web.loadUrl("https://" + HOST + "/index.html");
    }

    /** Closes an open sheet first. */
    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        web.evaluateJavascript("window.onBack?onBack():false", r -> {
            if (!"true".equals(r)) super.onBackPressed();
        });
    }

    private WebResourceResponse serve(Uri u) {
        String path = u.getPath();
        if (HOST.equals(u.getHost()) && path != null && !path.contains("..")) {
            String type = path.endsWith(".html") ? "text/html" : path.endsWith(".js") ? "text/javascript"
                    : path.endsWith(".ttf") ? "font/ttf" : path.endsWith(".json") ? "application/json" : "application/octet-stream";
            try {
                return new WebResourceResponse(type, type.startsWith("text/") ? "utf-8" : null, file(path));
            } catch (IOException ignored) {
                // falls through to 404
            }
        }
        return new WebResourceResponse("text/plain", "utf-8", 404, "Not Found", null, new ByteArrayInputStream(new byte[0]));
    }

    /** A file of the page: from an update, else from the APK. */
    private InputStream file(String path) throws IOException {
        File f = update.find(path);
        return f != null ? new FileInputStream(f) : getAssets().open("www" + path);
    }

    @Override
    protected void onResume() {
        super.onResume();
        web.onResume();
        online();
    }

    private int appCode() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionCode;
        } catch (PackageManager.NameNotFoundException e) {
            return 0;
        }
    }

    /** This update did not work here: it is not fetched again. */
    private void bad(String version) {
        if (version != null) getSharedPreferences("update", MODE_PRIVATE).edit().putString("bad", version).apply();
    }

    private String now() throws PackageManager.NameNotFoundException {
        String v = update.version();
        return v != null ? v : getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
    }

    @SuppressWarnings("deprecation")
    private PublicKey key() throws Exception {
        Signature[] s = Build.VERSION.SDK_INT >= 28
                ? getPackageManager().getPackageInfo(getPackageName(), PackageManager.GET_SIGNING_CERTIFICATES).signingInfo.getApkContentsSigners()
                : getPackageManager().getPackageInfo(getPackageName(), PackageManager.GET_SIGNATURES).signatures;
        return CertificateFactory.getInstance("X.509").generateCertificate(new ByteArrayInputStream(s[0].toByteArray())).getPublicKey();
    }

    /** Looks for a newer page at the start and then every half an hour; the page opens itself anew when nothing is being written. */
    private void online() {
        long t = android.os.SystemClock.elapsedRealtime();
        if (asking || asked != 0 && t - asked < 1_800_000) return;
        asking = true;
        asked = t;
        state = "look";
        new Thread(() -> {
            try {
                String at;
                try (InputStream i = file("/update-from.txt")) {
                    byte[] b = new byte[300];
                    int n = i.read(b);
                    at = Online.place(new String(b, 0, Math.max(0, n), StandardCharsets.UTF_8));
                }
                if (at == null) {
                    state = "net";
                    return;
                }
                Online.News n = Online.news(at);
                state = "new";
                if (n.base != appCode() || n.file.isEmpty() || !Update.later(n.version, now())
                        || n.version.equals(getSharedPreferences("update", MODE_PRIVATE).getString("bad", ""))) return;
                File f = new File(getCacheDir(), "net-" + n.version + ".zip");
                try {
                    whole = n.size;
                    coming = new File(f.getPath() + ".part");
                    state = "get";
                    Online.fetch(at, n, f);
                    try (InputStream i = new FileInputStream(f)) {
                        update.install(i, key());
                    }
                    state = "in";
                } catch (Update.Refused e) {
                    state = "bad";
                    if (!"room".equals(e.why)) bad(n.version);
                    return;
                } finally {
                    f.delete();
                }
                runOnUiThread(() -> {
                    if (isDestroyed()) return;
                    web.clearCache(true);
                    web.evaluateJavascript("window.onUpdated&&onUpdated()", null);
                });
            } catch (Exception e) {
                asked = Math.max(1, t - 1_500_000); // again in five minutes
                state = "net";
            } finally {
                asking = false;
            }
        }).start();
    }

    private final class Updates {
        /** The page is there: this version of it works. */
        @JavascriptInterface
        public void works() {
            update.works();
        }

        /** What the search is doing now, with the part that has come in per cent: "get 40". */
        @JavascriptInterface
        public String state() {
            File f = coming;
            return "get".equals(state) && f != null && whole > 0 ? "get " + Math.min(100, f.length() * 100 / whole) : state;
        }

        /** Searches at once; also one that was refused here before is tried again. */
        @JavascriptInterface
        public void look() {
            runOnUiThread(() -> {
                if (asking) return;
                asked = 0;
                bad("");
                online();
            });
        }
    }

    private final class Share {
        /** Hands a text on as a file, with a copy in the phone's Download folder. */
        @JavascriptInterface
        public void text(String name, String text) {
            if (!name.matches("[a-z0-9-]+\\.txt")) return;
            new Thread(() -> {
                try {
                    Intent s = new Intent(Intent.ACTION_SEND).setType("text/plain");
                    if (Build.VERSION.SDK_INT >= 29) {
                        ContentValues c = new ContentValues();
                        c.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
                        c.put(MediaStore.MediaColumns.MIME_TYPE, "text/plain");
                        Uri u = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, c);
                        if (u == null) throw new IOException("no file");
                        try (OutputStream o = getContentResolver().openOutputStream(u)) {
                            if (o == null) throw new IOException("no stream");
                            o.write(text.getBytes(StandardCharsets.UTF_8));
                        }
                        s.putExtra(Intent.EXTRA_STREAM, u).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        s.setClipData(android.content.ClipData.newRawUri("", u));
                    } else {
                        s.putExtra(Intent.EXTRA_TEXT, text.substring(Math.max(0, text.length() - 90_000)));
                    }
                    runOnUiThread(() -> startActivity(Intent.createChooser(s, null)));
                } catch (Exception e) {
                    runOnUiThread(() -> android.widget.Toast.makeText(CoinsActivity.this, "فایلەکە دروست نەکرا", android.widget.Toast.LENGTH_LONG).show());
                }
            }).start();
        }
    }

    private final class Google {
        @JavascriptInterface
        public void signIn(String clientId) {
            runOnUiThread(() -> {
                try {
                    GoogleSignInClient c = GoogleSignIn.getClient(CoinsActivity.this,
                            new GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN).requestIdToken(clientId).requestEmail().build());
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

    @Override
    @SuppressWarnings("deprecation")
    protected void onActivityResult(int code, int result, Intent i) {
        super.onActivityResult(code, result, i);
        if (code == PICK && picking != null) {
            picking.onReceiveValue(result == RESULT_OK && i != null && i.getData() != null ? new Uri[]{i.getData()} : null);
            picking = null;
        }
        if (code != SIGN) return;
        try {
            google(GoogleSignIn.getSignedInAccountFromIntent(i).getResult(ApiException.class).getIdToken(), 0);
        } catch (ApiException e) {
            google(null, e.getStatusCode());
        }
    }
}
