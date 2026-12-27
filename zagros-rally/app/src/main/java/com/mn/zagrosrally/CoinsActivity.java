package com.mn.zagrosrally;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.webkit.JavascriptInterface;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import com.google.android.gms.auth.api.signin.GoogleSignIn;
import com.google.android.gms.auth.api.signin.GoogleSignInClient;
import com.google.android.gms.auth.api.signin.GoogleSignInOptions;
import com.google.android.gms.common.api.ApiException;

import java.io.ByteArrayInputStream;
import java.io.IOException;

/** The owner's small app for sending coins (./gradlew -Pcoins): one page, Google sign-in, nothing of the game. */
public class CoinsActivity extends Activity {
    private static final String HOST = "zagros-rally.invalid";
    private static final int SIGN = 10;
    private static final java.util.List<String> CLOUD = java.util.Arrays.asList(
            "identitytoolkit.googleapis.com", "securetoken.googleapis.com", "firestore.googleapis.com");
    private WebView web;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        web = new WebView(this);
        web.setBackgroundColor(0xFF0B0F15);
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setDomStorageEnabled(true);
        web.getSettings().setAllowFileAccess(false);
        web.getSettings().setAllowContentAccess(false);
        web.addJavascriptInterface(new Google(), "AndroidGoogle");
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
                return new WebResourceResponse(type, type.startsWith("text/") ? "utf-8" : null, getAssets().open("www" + path));
            } catch (IOException ignored) {
                // falls through to 404
            }
        }
        return new WebResourceResponse("text/plain", "utf-8", 404, "Not Found", null, new ByteArrayInputStream(new byte[0]));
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
        if (code != SIGN) return;
        try {
            google(GoogleSignIn.getSignedInAccountFromIntent(i).getResult(ApiException.class).getIdToken(), 0);
        } catch (ApiException e) {
            google(null, e.getStatusCode());
        }
    }
}
