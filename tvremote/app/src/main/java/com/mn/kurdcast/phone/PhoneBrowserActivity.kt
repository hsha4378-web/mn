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
import com.mn.kurdcast.common.NavGuard
import com.mn.kurdcast.common.Protocol
import com.mn.kurdcast.common.Site
import com.google.android.material.snackbar.Snackbar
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
    private val subs = CopyOnWriteArrayList<String>()
    @Volatile private var pageUrl = ""
    /** Until this time, redirects of an address the user typed or picked are allowed anywhere. */
    @Volatile private var trustedUntil = 0L
    /** The site the user is on: Back returns here when an ad got in. */
    @Volatile private var homeBase = ""
    private var lastBlockNote = 0L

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
            @JavascriptInterface fun scan(json: String) {
                try {
                    val a = org.json.JSONArray(json)
                    for (i in 0 until a.length()) {
                        val o = a.getJSONObject(i); val u = o.optString("u")
                        when (o.optString("k")) {
                            "url" -> if (UrlUtil.isSniffableMedia(u)) add(u, o.optString("f", pageUrl)) else if (isSub(u)) addSub(u)
                            "sub" -> addSub(u)
                        }
                    }
                } catch (e: Exception) { }
            }
        }, "KCBridge")
        web.webViewClient = object : WebViewClient() {
            override fun onPageStarted(v: WebView, url: String, favicon: Bitmap?) {
                if (UrlUtil.host(url) != UrlUtil.host(pageUrl)) { found.clear(); updateFound() }
                if (NavGuard.isHomeCandidate(url, System.currentTimeMillis() < trustedUntil, homeBase, prefs.sites())) homeBase = NavGuard.baseDomain(url)
                pageUrl = url; address.setText(url); progress.visibility = View.VISIBLE
            }
            override fun onPageFinished(v: WebView, url: String) { progress.visibility = View.GONE; v.evaluateJavascript(BrowserActivity.JS, null); learnSite(url) }
            override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest): Boolean {
                val s = r.url.scheme
                val u = r.url.toString()
                if (s != "http" && s != "https") { if (r.isForMainFrame) blocked(null); return true } // intent:, market:… ads
                if (r.isForMainFrame && UrlUtil.isDirectMedia(u)) { add(u, pageUrl); showFound(); return true }
                if (!r.isForMainFrame) return isAd(u)
                val trusted = System.currentTimeMillis() < trustedUntil
                if (!NavGuard.allowTop(pageUrl, u, trusted, prefs.sites())) { blocked(u); return true }
                if (trusted || Site.isSearchPage(pageUrl)) trustedUntil = System.currentTimeMillis() + 4000 // its redirects
                return false
            }
            override fun shouldInterceptRequest(v: WebView, r: WebResourceRequest): WebResourceResponse? {
                val u = r.url.toString()
                if (isAd(u)) return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
                if (UrlUtil.isSniffableMedia(u)) add(u, r.requestHeaders?.get("Referer") ?: pageUrl)
                else if (isSub(u)) addSub(u)
                return null
            }
        }
        web.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(v: WebView, p: Int) { progress.progress = p }
            /** window.open / target=_blank: the site's own pages open here, ads are dropped. */
            override fun onCreateWindow(v: WebView, d: Boolean, g: Boolean, m: android.os.Message): Boolean {
                val temp = WebView(this@PhoneBrowserActivity)
                var done = false
                fun take(u: String) {
                    if (done) return
                    done = true
                    temp.stopLoading()
                    web.post { temp.destroy() }
                    when {
                        UrlUtil.isDirectMedia(u) -> { add(u, pageUrl); showFound() }
                        NavGuard.allowPopup(pageUrl, u, prefs.sites()) -> web.loadUrl(u)
                        else -> blocked(u)
                    }
                }
                temp.webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(w: WebView, r: WebResourceRequest): Boolean { take(r.url.toString()); return true }
                    override fun onPageStarted(w: WebView, url: String, favicon: Bitmap?) { take(url) }
                }
                (m.obj as WebView.WebViewTransport).webView = temp
                m.sendToTarget()
                return true
            }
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

    private fun isAd(u: String): Boolean = com.mn.kurdcast.common.AdBlock.isAd(u)

    private fun isSub(u: String) = u.substringBefore('?').lowercase().let { it.endsWith(".vtt") || it.endsWith(".srt") }
    private fun addSub(u: String) { if (u.startsWith("http") && u !in subs) subs.add(u) }

    /** A Kurdish site without an address: the first real page after the search becomes its address. */
    private fun learnSite(url: String) {
        val id = intent.getStringExtra("learnSite") ?: return
        if (!url.startsWith("http") || Site.isSearchPage(url)) return
        val base = url.substringBefore("://") + "://" + UrlUtil.host(url)
        val list = prefs.sites().map { if (it.id == id && it.url.isBlank()) it.copy(url = base) else it }
        prefs.saveSites(list)
        intent.removeExtra("learnSite")
        Toast.makeText(this, getString(R.string.site_learned, UrlUtil.host(url)), Toast.LENGTH_LONG).show()
        TvClient.cmd(JSONObject().put("a", "sites_set").put("list", org.json.JSONArray(com.mn.kurdcast.common.Site.toJson(list))))
    }

    private fun go() {
        val t = address.text.toString().trim()
        if (t.isEmpty()) return
        val u = if (t.contains('.') && !t.contains(' ')) UrlUtil.normalize(t) else "https://www.google.com/search?q=" + android.net.Uri.encode(t)
        trustedUntil = System.currentTimeMillis() + 8000
        homeBase = ""
        web.loadUrl(u)
    }

    /** An ad tried to take the page or open a window: say so, and let the user open it if it was real. */
    private fun blocked(u: String?) {
        com.mn.kurdcast.common.Diag.log("phone-browser", "blocked " + (u?.let { UrlUtil.host(it) } ?: "app link"))
        val now = System.currentTimeMillis()
        if (now - lastBlockNote < 1500) return
        lastBlockNote = now
        runOnUiThread {
            val bar = Snackbar.make(web, R.string.pb_ad_blocked, Snackbar.LENGTH_LONG)
            if (u != null) bar.setAction(R.string.pb_open_anyway) { trustedUntil = System.currentTimeMillis() + 8000; web.loadUrl(u) }
            bar.show()
        }
    }

    /** Back skips ad pages and redirect loops and returns to the film site. */
    private fun smartBack(): Boolean {
        val list = web.copyBackForwardList()
        val urls = List(list.size) { list.getItemAtIndex(it)?.url.orEmpty() }
        val step = NavGuard.backSteps(urls, list.currentIndex, homeBase)
        if (step != null) { web.goBackOrForward(step); return true }
        return if (web.canGoBack()) { web.goBack(); true } else false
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
        val list = found.sortedByDescending { UrlUtil.mediaScore(it.first) }
        val names = list.map { UrlUtil.mediaKind(it.first) + " · " + UrlUtil.titleOf(it.first) + "\n" + it.first.take(90) }.toTypedArray()
        AlertDialog.Builder(this).setTitle(R.string.pb_send_title).setItems(names) { _, w ->
            val (u, ref) = list[w]
            val sub = subs.lastOrNull { val l = it.lowercase(); l.contains("kur") || l.contains("ckb") || l.contains("/ku") } ?: subs.lastOrNull().orEmpty()
            val headers = JSONObject()
            if (ref.isNotBlank()) {
                headers.put("Referer", ref)
                headers.put("Origin", ref.substringBefore("://") + "://" + UrlUtil.host(ref))
            }
            CookieManager.getInstance().getCookie(u)?.let { headers.put("Cookie", it) }
            sendOpen(JSONObject().put("a", "open").put("url", u).put("mode", Protocol.MODE_PLAYER)
                .put("title", web.title.orEmpty().ifBlank { UrlUtil.titleOf(u) })
                .put("ua", web.settings.userAgentString).put("headers", headers).put("page", pageUrl).put("sub", sub))
        }.show()
    }

    private fun sendOpen(o: JSONObject) {
        TvClient.cmd(o) { r ->
            if (r.optBoolean("ok")) {
                prefs.addHistory(o.optString("url"), o.optString("title"), o.optString("mode"))
                Toast.makeText(this, getString(R.string.share_sent, TvClient.name ?: "TV"), Toast.LENGTH_SHORT).show()
            } else Toast.makeText(this, when (r.optString("err")) { "background" -> getString(R.string.err_background); "notshown" -> getString(R.string.err_notshown); else -> getString(R.string.err_offline) }, Toast.LENGTH_LONG).show()
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() { if (!smartBack()) @Suppress("DEPRECATION") super.onBackPressed() }

    override fun onDestroy() { web.destroy(); super.onDestroy() }
}
