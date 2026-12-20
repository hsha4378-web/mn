package com.mn.kurdcast.phone

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.os.Bundle
import android.view.View
import android.view.inputmethod.EditorInfo
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.EditText
import android.widget.ProgressBar
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.mn.kurdcast.Prefs
import com.mn.kurdcast.R
import com.mn.kurdcast.common.Protocol
import com.mn.kurdcast.common.UrlUtil
import com.mn.kurdcast.tv.BrowserActivity
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.util.concurrent.CopyOnWriteArrayList

/** Browse a film site on the phone; the app catches the real video link and plays it on the TV. */
class PhoneBrowserActivity : AppCompatActivity() {
    private lateinit var web: WebView
    private lateinit var address: EditText
    private lateinit var foundBtn: Button
    private lateinit var progress: ProgressBar
    private lateinit var prefs: Prefs
    private val found = CopyOnWriteArrayList<Pair<String, String>>() // url, referer
    @Volatile private var pageUrl = ""

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_phone_browser)
        TvClient.init(this)
        prefs = Prefs(this)
        web = findViewById(R.id.web)
        address = findViewById(R.id.address)
        foundBtn = findViewById(R.id.btn_found)
        progress = findViewById(R.id.progress)

        web.settings.apply {
            javaScriptEnabled = true; domStorageEnabled = true
            mediaPlaybackRequiresUserGesture = true
            setSupportMultipleWindows(true)
            javaScriptCanOpenWindowsAutomatically = false
            builtInZoomControls = true; displayZoomControls = false
        }
        CookieManager.getInstance().setAcceptThirdPartyCookies(web, true)
        web.addJavascriptInterface(object {
            @JavascriptInterface fun report(json: String) {
                val s = try { JSONObject(json).optString("s") } catch (e: Exception) { "" }
                if (s.startsWith("http") && UrlUtil.isSniffableMedia(s)) add(s, pageUrl)
            }
        }, "KCBridge")
        web.webViewClient = object : WebViewClient() {
            override fun onPageStarted(v: WebView, url: String, favicon: Bitmap?) {
                if (UrlUtil.host(url) != UrlUtil.host(pageUrl)) { found.clear(); updateFound() }
                pageUrl = url; address.setText(url); progress.visibility = View.VISIBLE
            }
            override fun onPageFinished(v: WebView, url: String) { progress.visibility = View.GONE; v.evaluateJavascript(BrowserActivity.JS, null) }
            override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest): Boolean {
                val s = r.url.scheme
                if (s != "http" && s != "https") return true
                if (isAd(r.url.toString())) return true
                if (r.isForMainFrame && UrlUtil.isDirectMedia(r.url.toString())) { add(r.url.toString(), pageUrl); showFound(); return true }
                return false
            }
            override fun shouldInterceptRequest(v: WebView, r: WebResourceRequest): WebResourceResponse? {
                val u = r.url.toString()
                if (isAd(u)) return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
                if (UrlUtil.isSniffableMedia(u)) add(u, r.requestHeaders?.get("Referer") ?: pageUrl)
                return null
            }
        }
        web.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(v: WebView, p: Int) { progress.progress = p }
            override fun onCreateWindow(v: WebView, d: Boolean, g: Boolean, m: android.os.Message): Boolean = false
        }

        address.setOnEditorActionListener { _, id, _ -> if (id == EditorInfo.IME_ACTION_GO) { go(); true } else false }
        findViewById<View>(R.id.btn_go).setOnClickListener { go() }
        findViewById<View>(R.id.btn_tv_page).setOnClickListener {
            if (pageUrl.isBlank()) return@setOnClickListener
            sendOpen(JSONObject().put("a", "open").put("url", pageUrl).put("mode", Protocol.MODE_BROWSER).put("title", web.title.orEmpty()))
        }
        foundBtn.setOnClickListener { showFound() }

        val start = intent.getStringExtra("url").orEmpty()
        if (start.isNotBlank()) { address.setText(start); go() } else address.requestFocus()
        updateFound()
    }

    private fun isAd(u: String): Boolean {
        val host = UrlUtil.host(u).lowercase()
        return BrowserActivity.AD_HOSTS.any { host == it || host.endsWith(".$it") }
    }

    private fun go() {
        val t = address.text.toString().trim()
        if (t.isEmpty()) return
        val u = if (t.contains('.') && !t.contains(' ')) UrlUtil.normalize(t) else "https://www.google.com/search?q=" + android.net.Uri.encode(t)
        web.loadUrl(u)
    }

    private fun add(u: String, referer: String) {
        if (found.any { it.first == u }) return
        found.add(u to referer)
        runOnUiThread { updateFound() }
    }

    private fun updateFound() {
        foundBtn.text = getString(R.string.pb_found, found.size)
        foundBtn.isEnabled = found.isNotEmpty()
    }

    private fun showFound() {
        if (found.isEmpty()) return
        val list = found.reversed()
        val names = list.map { UrlUtil.mediaKind(it.first) + " · " + UrlUtil.titleOf(it.first) + "\n" + it.first.take(90) }.toTypedArray()
        AlertDialog.Builder(this).setTitle(R.string.pb_send_title).setItems(names) { _, w ->
            val (u, ref) = list[w]
            val headers = JSONObject()
            if (ref.isNotBlank()) {
                headers.put("Referer", ref)
                headers.put("Origin", ref.substringBefore("://") + "://" + UrlUtil.host(ref))
            }
            CookieManager.getInstance().getCookie(u)?.let { headers.put("Cookie", it) }
            sendOpen(JSONObject().put("a", "open").put("url", u).put("mode", Protocol.MODE_PLAYER)
                .put("title", web.title.orEmpty().ifBlank { UrlUtil.titleOf(u) })
                .put("ua", web.settings.userAgentString).put("headers", headers))
        }.show()
    }

    private fun sendOpen(o: JSONObject) {
        TvClient.cmd(o) { r ->
            if (r.optBoolean("ok")) {
                prefs.addHistory(o.optString("url"), o.optString("title"), o.optString("mode"))
                Toast.makeText(this, getString(R.string.share_sent, TvClient.name ?: "TV"), Toast.LENGTH_SHORT).show()
            } else Toast.makeText(this, if (r.optString("err") == "background") getString(R.string.err_background) else getString(R.string.err_offline), Toast.LENGTH_LONG).show()
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() { if (web.canGoBack()) web.goBack() else @Suppress("DEPRECATION") super.onBackPressed() }

    override fun onDestroy() { web.destroy(); super.onDestroy() }
}
