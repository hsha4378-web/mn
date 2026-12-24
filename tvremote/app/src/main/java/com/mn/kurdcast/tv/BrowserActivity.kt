package com.mn.kurdcast.tv

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.os.SystemClock
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.mn.kurdcast.Prefs
import com.mn.kurdcast.R
import com.mn.kurdcast.common.AdBlock
import com.mn.kurdcast.common.NavGuard
import com.mn.kurdcast.common.Diag
import com.mn.kurdcast.common.Protocol
import com.mn.kurdcast.common.Site
import com.mn.kurdcast.common.UrlUtil
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Web browser for film sites, made for a TV: mouse pointer (phone touchpad or D-pad), ad/popup blocking,
 * and a video finder that catches the real video links (m3u8/mp4) so they can play in the native player.
 */
class BrowserActivity : AppCompatActivity(), RemoteScreen {
    override val screenKind = Protocol.SCREEN_BROWSER
    private lateinit var root: FrameLayout
    private lateinit var web: WebView
    private lateinit var cursor: CursorView
    private lateinit var progress: ProgressBar
    private lateinit var osd: TextView
    private lateinit var prefs: Prefs
    private val h = Handler(Looper.getMainLooper())
    private var customView: View? = null
    private var customCallback: WebChromeClient.CustomViewCallback? = null

    @Volatile private var pageUrl = ""
    private var pageTitle = ""
    private var desktop = false
    private var cursorOn = true
    private var cx = 0f
    private var cy = 0f
    private var adBlock = true
    // ad protection: addresses the user opened are trusted for a few seconds (their redirects)
    private var trustedUntil = 0L
    private var homeBase = ""
    private var lastBlocked = ""
    private var lastBlockedAt = 0L

    data class Found(val url: String, val referer: String, val kind: String)
    private val found = CopyOnWriteArrayList<Found>()
    private val foundSubs = CopyOnWriteArrayList<String>()
    @Volatile private var episodes = JSONArray()

    // auto play: the film's video goes to the native player as soon as it is found
    private var explicitAutoUrl = ""
    private var autoArmed = false
    private var autoDone = false
    private var autoPage = ""
    private val autoRun = Runnable { tryAutoPlay() }

    // state of the page's <video> (reported by the injected script from any frame)
    @Volatile private var vTime = -1L
    @Volatile private var vDur = -1L
    @Volatile private var vPaused = true
    @Volatile private var vAt = 0L

    private val hideOsd = Runnable { osd.visibility = View.GONE }

    @SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            setContentView(R.layout.activity_browser)
        } catch (e: Exception) {
            // only blame WebView when it really is WebView (missing, or being updated)
            var c: Throwable? = e; var webView = false
            while (c != null) { if ((c.toString() + c.stackTrace.take(3).joinToString()).contains("webview", true)) webView = true; c = c.cause }
            Diag.log("browser", (if (webView) "no WebView: " else "page failed to open: ") + android.util.Log.getStackTraceString(e).take(1500))
            android.widget.Toast.makeText(this, if (webView) R.string.err_webview else R.string.err_browser, android.widget.Toast.LENGTH_LONG).show()
            finish()
            return
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        prefs = Prefs(this)
        adBlock = prefs.adBlock
        root = findViewById(R.id.root)
        web = findViewById(R.id.web)
        cursor = findViewById(R.id.cursor)
        progress = findViewById(R.id.progress)
        osd = findViewById(R.id.osd)
        TvService.start(this)

        val s = web.settings
        s.javaScriptEnabled = true
        s.domStorageEnabled = true
        s.databaseEnabled = true
        s.mediaPlaybackRequiresUserGesture = false
        s.mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
        s.useWideViewPort = true
        s.loadWithOverviewMode = true
        s.builtInZoomControls = true
        s.displayZoomControls = false
        s.setSupportMultipleWindows(true)
        s.javaScriptCanOpenWindowsAutomatically = false
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(web, true)
        web.addJavascriptInterface(Bridge(), "KCBridge")
        if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            try { WebViewCompat.addDocumentStartJavaScript(web, JS, setOf("*")) } catch (e: Exception) { }
        }
        web.webViewClient = Client()
        web.webChromeClient = Chrome()

        root.post { if (cx == 0f) { cx = root.width / 2f; cy = root.height / 2f; cursor.moveTo(cx, cy) } }
        handle(intent)
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); setIntent(intent); handle(intent) }

    private fun handle(i: Intent) {
        val url = i.getStringExtra("url") ?: return
        val ua = i.getStringExtra("ua").orEmpty()
        val site = TvHub.siteFor(url)
        desktop = site?.desktop == true
        web.settings.userAgentString = ua.ifBlank { if (desktop) Protocol.DESKTOP_UA else null }
        if (i.getBooleanExtra("autoplay", false)) explicitAutoUrl = url
        // a shared link to one video page of any site: play it, also after its redirects
        shareUntil = 0
        if (i.getStringExtra("mode") == Protocol.MODE_AUTO && site == null && !NavGuard.isHomePage(url)) {
            explicitAutoUrl = url; shareUntil = SystemClock.uptimeMillis() + 10_000
        }
        if (filled) { filled = false; cursorOn = true; cursor.visibility = View.VISIBLE }
        found.clear(); foundSubs.clear(); episodes = JSONArray()
        trustedUntil = SystemClock.uptimeMillis() + 8000
        homeBase = ""
        web.loadUrl(url)
    }

    // ---------- web clients ----------
    private inner class Client : WebViewClient() {
        override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
            pageUrl = url
            if (NavGuard.isHomeCandidate(url, SystemClock.uptimeMillis() < trustedUntil, homeBase, TvHub.sites)) homeBase = NavGuard.baseDomain(url)
            if (UrlUtil.host(url) != UrlUtil.host(lastFoundPage)) { found.clear(); foundSubs.clear(); lastFoundPage = url }
            episodes = JSONArray()
            if (url != autoPage) {
                autoPage = url
                autoDone = false
                // never on a site's home page: its trailers and ads are not the film
                autoArmed = url == explicitAutoUrl || (SystemClock.uptimeMillis() < shareUntil && !NavGuard.isHomePage(url)) || (TvHub.siteFor(url)?.autoPlay == true && !NavGuard.isHomePage(url))
                found.clear()
                h.removeCallbacks(fillRun); fillPending = false; filled = false
            }
            progress.visibility = View.VISIBLE
        }

        override fun onPageFinished(view: WebView, url: String) {
            progress.visibility = View.GONE
            pageTitle = view.title.orEmpty()
            view.evaluateJavascript(JS, null)
            learnSite(url)
            if (url.startsWith("http")) prefs.addHistory(url, pageTitle.ifBlank { UrlUtil.titleOf(url) }, Protocol.MODE_BROWSER, "tv_history", 30)
        }

        override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) { pageUrl = url }

        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
            val u = request.url.toString()
            val scheme = request.url.scheme.orEmpty()
            if (scheme != "http" && scheme != "https") return true // intent:, market:, …: ad tricks on TV
            if (adBlock && isAd(u)) return true
            if (request.isForMainFrame && UrlUtil.isDirectMedia(u)) { playNative(u, pageUrl); return true }
            if (!request.isForMainFrame || !adBlock) return false
            val now = SystemClock.uptimeMillis()
            val trusted = now < trustedUntil
            if (!NavGuard.allowTop(pageUrl, u, trusted, TvHub.sites)) {
                // pressed twice on the same link within 8 s: the user really wants it
                if (u == lastBlocked && now - lastBlockedAt < 8000 && request.hasGesture()) { trustedUntil = now + 8000; return false }
                lastBlocked = u; lastBlockedAt = now
                Diag.log("browser", "blocked page " + UrlUtil.host(u))
                showOsd(getString(R.string.browser_ad_blocked))
                return true
            }
            if (trusted || Site.isSearchPage(pageUrl)) trustedUntil = now + 4000
            return false
        }

        override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
            val u = request.url.toString()
            if (adBlock && isAd(u)) return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
            if (UrlUtil.isSniffableMedia(u)) addFound(u, request.requestHeaders?.get("Referer") ?: pageUrl)
            else if (isSubtitle(u)) addSub(u)
            return null
        }
    }

    private var lastFoundPage = ""

    private fun addFound(u: String, referer: String) {
        if (found.any { it.url == u } || (adBlock && isAd(u))) return
        found.add(Found(u, referer, UrlUtil.mediaKind(u)))
        while (found.size > 30) found.removeAt(0)
        Diag.log("browser", "found " + UrlUtil.mediaKind(u) + " on " + UrlUtil.host(u))
        h.post {
            TvHub.onChanged?.invoke()
            if (autoArmed && !autoDone && UrlUtil.mediaScore(u) > 0) {
                showOsd(getString(R.string.browser_autoplay))
                h.removeCallbacks(autoRun)
                h.postDelayed(autoRun, 1800) // wait a little: the master playlist often comes with others
            } else showOsd(getString(R.string.browser_found, found.size))
        }
    }

    private var shareUntil = 0L
    private var filled = false
    private var fillPending = false
    /** The site streams in pieces only its own player understands: play there, over the whole screen. */
    private val fillRun = Runnable {
        fillPending = false
        if (autoDone || isFinishing || !autoArmed || found.any { UrlUtil.mediaScore(it.url) > 0 }) return@Runnable
        autoDone = true; filled = true
        Diag.log("browser", "video fills the screen in the page")
        cursor.visibility = View.GONE; cursorOn = false
        js(JSONObject().put("m", "fill"))
    }
    /** A long video is in the page (short ones are ads). */
    private fun maybeFill(durMs: Long, live: Boolean) {
        if (!autoArmed || autoDone || fillPending || !(durMs > 60_000 || live)) return
        fillPending = true
        h.postDelayed(fillRun, 4000)
    }

    private fun tryAutoPlay() {
        if (autoDone || isFinishing) return
        val best = found.filter { UrlUtil.mediaScore(it.url) > 0 }.maxByOrNull { UrlUtil.mediaScore(it.url) } ?: return
        autoDone = true
        playNative(best.url, best.referer)
    }

    private fun isSubtitle(u: String): Boolean {
        val p = u.substringBefore('?').lowercase()
        return p.endsWith(".vtt") || p.endsWith(".srt")
    }

    private fun addSub(u: String) {
        if (u.startsWith("http") && u !in foundSubs) { foundSubs.add(u); Diag.log("browser", "subtitle found") }
    }

    /** Kurdish subtitles first, then the last one the page loaded. */
    private fun bestSub(): String {
        val k = foundSubs.lastOrNull { val l = it.lowercase(); l.contains("kur") || l.contains("ckb") || l.contains("sorani") || l.contains("/ku") || l.contains("_ku") }
        return k ?: foundSubs.lastOrNull().orEmpty()
    }

    private inner class Chrome : WebChromeClient() {
        override fun onProgressChanged(view: WebView, newProgress: Int) { progress.progress = newProgress }
        override fun onReceivedTitle(view: WebView, title: String?) { pageTitle = title.orEmpty() }

        override fun onShowCustomView(view: View, callback: CustomViewCallback) {
            customView?.let { onHideCustomView() }
            customView = view
            customCallback = callback
            root.addView(view, root.indexOfChild(cursor), FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            web.visibility = View.INVISIBLE
        }

        override fun onHideCustomView() {
            customView?.let { root.removeView(it) }
            customView = null
            customCallback?.onCustomViewHidden()
            customCallback = null
            web.visibility = View.VISIBLE
        }

        /** Popups: same site opens in this window, other sites (ads) are blocked. */
        override fun onCreateWindow(view: WebView, isDialog: Boolean, isUserGesture: Boolean, resultMsg: Message): Boolean {
            val temp = WebView(this@BrowserActivity)
            temp.webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest): Boolean {
                    openPopup(r.url.toString(), isUserGesture); v.destroy(); return true
                }
                override fun onPageStarted(v: WebView, url: String, favicon: Bitmap?) {
                    openPopup(url, isUserGesture); v.stopLoading(); v.destroy()
                }
            }
            (resultMsg.obj as WebView.WebViewTransport).webView = temp
            resultMsg.sendToTarget()
            return true
        }

        override fun getDefaultVideoPoster(): Bitmap = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
    }

    private fun openPopup(u: String, gesture: Boolean) {
        if (!u.startsWith("http")) return
        if (UrlUtil.isDirectMedia(u)) { playNative(u, pageUrl); return }
        if (NavGuard.allowPopup(pageUrl, u, TvHub.sites) || (!adBlock && gesture && !isAd(u))) web.loadUrl(u)
        else { Diag.log("browser", "blocked popup " + UrlUtil.host(u)); showOsd(getString(R.string.browser_popup_blocked)) }
    }

    private inner class Bridge {
        @JavascriptInterface fun report(json: String) {
            try {
                val o = JSONObject(json)
                val paused = o.optBoolean("p", true)
                // a playing video wins over paused ones in other frames
                if (!paused || vPaused || SystemClock.uptimeMillis() - vAt > 2500) {
                    vTime = o.optDouble("t", -1.0).toLong()
                    vDur = o.optDouble("d", -1.0).toLong()
                    vPaused = paused
                    vAt = SystemClock.uptimeMillis()
                }
                val d = o.optDouble("d", -1.0).toLong(); val live = d < 0 && !paused && o.optDouble("t") > 3000
                h.post { maybeFill(d, live) }
                val src = o.optString("s")
                if (src.startsWith("http") && UrlUtil.isSniffableMedia(src)) addFound(src, o.optString("f", pageUrl))
            } catch (e: Exception) { }
        }

        /** Links found in the page's HTML/scripts/players, subtitle tracks and the episode list. */
        @JavascriptInterface fun scan(json: String) {
            try {
                val a = JSONArray(json)
                for (i in 0 until a.length()) {
                    val o = a.getJSONObject(i)
                    val u = o.optString("u")
                    when (o.optString("k")) {
                        "url" -> if (u.startsWith("http")) { if (UrlUtil.isSniffableMedia(u)) addFound(u, o.optString("f", pageUrl)) else if (isSubtitle(u)) addSub(u) }
                        "sub" -> addSub(u)
                        "eps" -> episodes = o.optJSONArray("l") ?: JSONArray()
                    }
                }
            } catch (e: Exception) { }
        }
    }

    private fun isAd(u: String) = AdBlock.isAd(u)

    /** A site without an address was opened by a search: the first real page found becomes its address. */
    private fun learnSite(url: String) {
        val id = intent.getStringExtra("learnSite") ?: return
        if (!url.startsWith("http") || Site.isSearchPage(url)) return
        val base = url.substringBefore("://") + "://" + UrlUtil.host(url)
        TvHub.sites = TvHub.sites.map { if (it.id == id && it.url.isBlank()) it.copy(url = base) else it }
        prefs.saveSites(TvHub.sites)
        intent.removeExtra("learnSite")
        showOsd(getString(R.string.site_learned, UrlUtil.host(url)))
    }

    /** Next/previous episode: a "next" link on the page, else the episode number in the address. */
    private fun episode(delta: Int) {
        val byKeyword = if (UrlUtil.episodeNumber(pageUrl) != null) UrlUtil.nextEpisode(pageUrl, delta) else null
        if (byKeyword != null) { explicitAutoUrl = byKeyword; web.loadUrl(byKeyword); return }
        web.evaluateJavascript(NEXT_JS.replace("DELTA", delta.toString())) { r ->
            val href = r?.trim('"')?.replace("\\/", "/").orEmpty()
            val target = href.takeIf { it.startsWith("http") } ?: UrlUtil.nextEpisode(pageUrl, delta)
            if (target != null) { explicitAutoUrl = target; web.loadUrl(target) } else showOsd(getString(R.string.no_next))
        }
    }

    private fun playNative(u: String, referer: String, quality: Int = 0) {
        val headers = JSONObject()
        if (referer.isNotBlank()) {
            headers.put("Referer", referer)
            headers.put("Origin", referer.substringBefore("://") + "://" + UrlUtil.host(referer))
        }
        CookieManager.getInstance().getCookie(u)?.let { headers.put("Cookie", it) }
        Diag.log("browser", "play natively " + UrlUtil.mediaKind(u))
        TvHub.open(JSONObject().put("url", u).put("title", pageTitle.ifBlank { UrlUtil.titleOf(u) })
            .put("mode", Protocol.MODE_PLAYER).put("ua", web.settings.userAgentString)
            .put("headers", headers).put("page", pageUrl).put("sub", bestSub()).put("fromBrowser", true).put("quality", quality))
    }

    private fun showOsd(text: String) {
        osd.text = text
        osd.visibility = View.VISIBLE
        h.removeCallbacks(hideOsd)
        h.postDelayed(hideOsd, 2500)
    }

    // ---------- pointer ----------
    private fun moveCursor(dx: Float, dy: Float) {
        cursor.visibility = View.VISIBLE
        val w = root.width.toFloat(); val hh = root.height.toFloat()
        cx += dx; cy += dy
        // at the edges the page scrolls instead
        if (cy < 0) { scroll(cy * 2); cy = 0f }
        if (cy > hh - 1) { scroll((cy - hh) * 2); cy = hh - 1 }
        cx = cx.coerceIn(0f, w - 1)
        cursor.moveTo(cx, cy)
    }

    private fun touch(action: Int, x: Float, y: Float, down: Long, t: Long) {
        val e = MotionEvent.obtain(down, t, action, x, y, 0)
        e.source = android.view.InputDevice.SOURCE_TOUCHSCREEN
        root.dispatchTouchEvent(e)
        e.recycle()
    }

    private fun click(long: Boolean = false) {
        cursor.pulse()
        val now = SystemClock.uptimeMillis()
        touch(MotionEvent.ACTION_DOWN, cx, cy, now, now)
        if (long) h.postDelayed({ touch(MotionEvent.ACTION_UP, cx, cy, now, SystemClock.uptimeMillis()) }, 800)
        else touch(MotionEvent.ACTION_UP, cx, cy, now, now + 50)
    }

    /** Positive dy scrolls the page down. */
    private fun scroll(dy: Float) {
        if (customView != null) return
        web.scrollBy(0, dy.toInt())
        web.evaluateJavascript("(function(){var e=document.elementFromPoint(${cx / resources.displayMetrics.density},${cy / resources.displayMetrics.density});while(e&&e!==document.body){if(e.scrollHeight>e.clientHeight+5&&/(auto|scroll)/.test(getComputedStyle(e).overflowY)){e.scrollTop+=${dy / resources.displayMetrics.density};return;}e=e.parentElement;}})()", null)
    }

    private fun js(media: JSONObject) = web.evaluateJavascript("window.__kc&&window.__kc($media)", null)

    private fun typeText(t: String, enter: Boolean) {
        val q = JSONObject.quote(t)
        web.evaluateJavascript("""(function(t){var e=document.activeElement;if(!e)return 0;if(e.isContentEditable){document.execCommand('insertText',false,t);return 1;}if('value' in e){var a=e.selectionStart==null?e.value.length:e.selectionStart,b=e.selectionEnd==null?a:e.selectionEnd;e.value=e.value.slice(0,a)+t+e.value.slice(b);try{e.setSelectionRange(a+t.length,a+t.length);}catch(x){}e.dispatchEvent(new Event('input',{bubbles:true}));return 1;}return 0;})($q)""") {
            if (enter) key(KeyEvent.KEYCODE_ENTER)
        }
    }

    private fun key(code: Int) {
        web.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
        web.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
    }

    private fun goBack(): Boolean {
        if (customView != null) { (web.webChromeClient as Chrome).onHideCustomView(); return true }
        if (filled) {
            filled = false; cursorOn = true; cursor.visibility = View.VISIBLE
            js(JSONObject().put("m", "unfill")); return true
        }
        val list = web.copyBackForwardList()
        val step = NavGuard.backSteps(List(list.size) { list.getItemAtIndex(it)?.url.orEmpty() }, list.currentIndex, homeBase)
        if (step != null) { web.goBackOrForward(step); return true }
        if (web.canGoBack()) { web.goBack(); return true }
        finish(); return true
    }

    private fun setDesktop(on: Boolean) {
        desktop = on
        web.settings.userAgentString = if (on) Protocol.DESKTOP_UA else null
        web.reload()
        showOsd(getString(if (on) R.string.browser_desktop_on else R.string.browser_desktop_off))
    }

    // ---------- remote ----------
    override fun onRemoteCommand(a: String, cmd: JSONObject): Boolean {
        when (a) {
            "mouse" -> when (cmd.optString("m")) {
                "move" -> moveCursor(cmd.optDouble("dx").toFloat(), cmd.optDouble("dy").toFloat())
                "click" -> click()
                "long" -> click(true)
                "scroll" -> scroll(cmd.optDouble("dy").toFloat())
                "toggle" -> { cursorOn = !cursorOn; cursor.visibility = if (cursorOn) View.VISIBLE else View.GONE }
                else -> return false
            }
            "web" -> when (cmd.optString("w")) {
                "back" -> goBack()
                "forward" -> if (web.canGoForward()) web.goForward()
                "reload" -> web.reload()
                "stop" -> web.stopLoading()
                "desktop" -> setDesktop(!desktop)
                "zoomin" -> web.zoomIn()
                "zoomout" -> web.zoomOut()
                "top" -> web.scrollTo(0, 0)
                "play" -> {
                    val f = found.firstOrNull { it.url == cmd.optString("url") } ?: found.getOrNull(cmd.optInt("i", found.size - 1)) ?: return false
                    playNative(f.url, f.referer, cmd.optInt("quality"))
                }
                "fullscreen" -> if (filled || customView != null) goBack() else {
                    filled = true; cursorOn = false; cursor.visibility = View.GONE
                    js(JSONObject().put("m", "fill"))
                }
                "next" -> episode(1)
                "prev" -> episode(-1)
                "open" -> { val u = cmd.optString("url"); if (u.startsWith("http")) { explicitAutoUrl = if (cmd.optBoolean("autoplay")) u else explicitAutoUrl; web.loadUrl(u) } }
                "autoplay" -> { autoArmed = !autoArmed; autoDone = false; showOsd(getString(if (autoArmed) R.string.browser_autoplay_on else R.string.browser_autoplay_off)); if (autoArmed) tryAutoPlay() }
                else -> return false
            }
            "text" -> typeText(cmd.optString("t"), cmd.optBoolean("enter"))
            "media" -> {
                val m = cmd.optString("m")
                if (m == "stop") { finish(); return true }
                if (m == "next" || m == "prev") { episode(if (m == "next") 1 else -1); return true }
                if (m !in setOf("toggle", "play", "pause", "rel", "seek", "speed")) return false
                js(JSONObject().put("m", m).put("v", cmd.opt("v") ?: 0))
            }
            "key" -> {
                val k = cmd.optString("k")
                if (k == "back") return goBack()
                if (!cursorOn) return false
                val step = 60f * resources.displayMetrics.density
                when (k) {
                    "up" -> moveCursor(0f, -step)
                    "down" -> moveCursor(0f, step)
                    "left" -> moveCursor(-step, 0f)
                    "right" -> moveCursor(step, 0f)
                    "ok" -> click()
                    "menu" -> { cursorOn = false; cursor.visibility = View.GONE }
                    else -> return false
                }
            }
            else -> return false
        }
        return true
    }

    override fun fillStatus(o: JSONObject) {
        o.put("title", pageTitle).put("url", pageUrl)
        o.put("cursor", cursorOn).put("desktop", desktop).put("canBack", web.canGoBack())
        val fresh = SystemClock.uptimeMillis() - vAt < 3000
        if (fresh) {
            o.put("playing", !vPaused).put("pos", vTime).put("dur", vDur)
        }
        val arr = JSONArray()
        found.forEach { arr.put(JSONObject().put("url", it.url).put("kind", it.kind).put("referer", it.referer)) }
        o.put("media", arr)
        o.put("subs", foundSubs.size).put("autoplay", autoArmed)
        o.put("episodes", episodes)
        o.put("hasNext", true)
        TvHub.siteFor(pageUrl)?.let { o.put("site", it.name) }
    }

    // ---------- the TV's own remote ----------
    private var repeat = 0
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN) {
            when (event.keyCode) {
                KeyEvent.KEYCODE_BACK -> return goBack()
                KeyEvent.KEYCODE_MENU -> {
                    cursorOn = !cursorOn; cursor.visibility = if (cursorOn) View.VISIBLE else View.GONE
                    showOsd(getString(if (cursorOn) R.string.browser_cursor_on else R.string.browser_cursor_off)); return true
                }
            }
            if (cursorOn) {
                repeat = if (event.repeatCount == 0) 0 else repeat + 1
                val step = (18f + minOf(repeat, 20) * 4f) * resources.displayMetrics.density
                when (event.keyCode) {
                    KeyEvent.KEYCODE_DPAD_UP -> { moveCursor(0f, -step); return true }
                    KeyEvent.KEYCODE_DPAD_DOWN -> { moveCursor(0f, step); return true }
                    KeyEvent.KEYCODE_DPAD_LEFT -> { moveCursor(-step, 0f); return true }
                    KeyEvent.KEYCODE_DPAD_RIGHT -> { moveCursor(step, 0f); return true }
                    KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> { if (event.repeatCount == 0) click(); return true }
                }
            }
            when (event.keyCode) {
                KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> { js(JSONObject().put("m", "toggle")); return true }
                KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> { js(JSONObject().put("m", "rel").put("v", 10000)); return true }
                KeyEvent.KEYCODE_MEDIA_REWIND -> { js(JSONObject().put("m", "rel").put("v", -10000)); return true }
            }
        } else if (event.action == KeyEvent.ACTION_UP && (event.keyCode == KeyEvent.KEYCODE_BACK || event.keyCode == KeyEvent.KEYCODE_MENU ||
                (cursorOn && event.keyCode in setOf(KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER)))) {
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onResume() { super.onResume(); web.onResume(); TvHub.screen = this }
    override fun onPause() {
        super.onPause()
        if (TvHub.screen === this) TvHub.screen = null
        web.onPause()
        CookieManager.getInstance().flush()
    }

    override fun onDestroy() {
        h.removeCallbacksAndMessages(null)
        if (::web.isInitialized) web.destroy()
        super.onDestroy()
    }

    companion object {
        /** Runs in every frame: lets the phone control the page's <video> and reports its state. */
        const val JS = """(function(){
if(window.__kcInit)return;window.__kcInit=1;
function vids(){return Array.prototype.slice.call(document.querySelectorAll('video'));}
function best(){var v=vids(),b=null;for(var i=0;i<v.length;i++){var x=v[i];if(!b||(!x.paused&&b.paused)||((x.paused==b.paused)&&(x.duration||0)>(b.duration||0)))b=x;}return b;}
function apply(c){if(c.m=='unfill'){unfill();return;}var v=best();if(!v)return;try{
if(c.m=='toggle'){if(v.paused)v.play();else v.pause();}
else if(c.m=='play')v.play();else if(c.m=='pause')v.pause();
else if(c.m=='rel')v.currentTime=Math.max(0,v.currentTime+c.v/1000);
else if(c.m=='seek')v.currentTime=c.v/1000;
else if(c.m=='speed')v.playbackRate=c.v;
else if(c.m=='fill'){if(v.duration>60||!isFinite(v.duration)||vids().length==1){if(v.paused)v.play();fill(v);}}
}catch(e){}}
var saved=[];
function set(e,k,x){saved.push([e,k,e.style.getPropertyValue(k),e.style.getPropertyPriority(k)]);e.style.setProperty(k,x,'important');}
function fill(e){unfill();
for(var p=e.parentElement;p&&p!==document.documentElement;p=p.parentElement){set(p,'transform','none');set(p,'filter','none');set(p,'perspective','none');set(p,'contain','none');set(p,'will-change','auto');set(p,'clip-path','none');set(p,'overflow','visible');set(p,'z-index','2147483646');set(p,'opacity','1');}
var r={position:'fixed',top:'0',left:'0',right:'0',bottom:'0',width:'100vw',height:'100vh','max-width':'none','max-height':'none',margin:'0',transform:'none','object-fit':'contain',background:'#000','z-index':'2147483647'};for(var k in r)set(e,k,r[k]);
if(window.parent!==window)window.parent.postMessage({__kcUp:1},'*');}
function unfill(){for(var i=saved.length-1;i>=0;i--){var s=saved[i];if(s[2])s[0].style.setProperty(s[1],s[2],s[3]);else s[0].style.removeProperty(s[1]);}saved=[];}
function relay(c){for(var i=0;i<window.frames.length;i++){try{window.frames[i].postMessage({__kc:c},'*');}catch(e){}}}
window.__kc=function(c){apply(c);relay(c);};
window.addEventListener('message',function(e){if(e.data&&e.data.__kcUp){var fr=document.querySelectorAll('iframe');for(var i=0;i<fr.length;i++)if(fr[i].contentWindow===e.source)fill(fr[i]);return;}if(e.data&&e.data.__kc){apply(e.data.__kc);relay(e.data.__kc);}});
function scan(){if(!window.KCBridge)return;try{var out=[],i;
var tr=document.querySelectorAll('track[src]');for(i=0;i<tr.length;i++)out.push({k:'sub',u:tr[i].src});
var sr=document.querySelectorAll('video source[src]');for(i=0;i<sr.length;i++){var e=sr[i];out.push({k:'url',u:e.src,f:location.href,n:e.getAttribute('label')||e.getAttribute('title')||e.getAttribute('size')||e.getAttribute('res')||''});}
var html=document.documentElement.innerHTML;if(html.length<3000000){var re=/https?:(?:\\?\/){2}[^"'\s<>()]+?\.(?:m3u8|mp4|mkv|vtt|srt)(?:\?[^"'\s<>()]*)?/gi,m,n=0;while((m=re.exec(html))&&n<40){out.push({k:'url',u:m[0].replace(/\\\//g,'/'),f:location.href});n++;}}
try{if(window.jwplayer){var it=jwplayer().getPlaylistItem();if(it&&it.file)out.push({k:'url',u:it.file,f:location.href});if(it&&it.sources)for(i=0;i<it.sources.length;i++){var q=it.sources[i];if(q.file)out.push({k:'url',u:new URL(q.file,location.href).href,f:location.href,n:q.label||''});}if(it&&it.tracks)for(i=0;i<it.tracks.length;i++){var t=it.tracks[i];if(t.file&&(t.kind=='captions'||t.kind=='subtitles'))out.push({k:'sub',u:t.file});}}}catch(e){}
if(window.top===window){var eps=[],as=document.querySelectorAll('a[href]'),rx=/(episode|\bep\s*\d|ئەڵقە|ئەلقە|ئه‌ڵقه‌|الحلقة|حلقة|بەشی|part\s*\d|xelek)/i;for(i=0;i<as.length&&eps.length<300;i++){var a=as[i],tx=(a.textContent||'').trim().replace(/\s+/g,' ').slice(0,80);var hu=a.href;try{hu=decodeURIComponent(hu);}catch(x){}if((rx.test(tx)||rx.test(hu))&&a.href.indexOf('http')==0)eps.push({t:tx||a.href,u:a.href});}out.push({k:'eps',l:eps});}
KCBridge.scan(JSON.stringify(out));}catch(e){}}
setTimeout(scan,1500);setInterval(scan,5000);
setInterval(function(){var v=best();if(!v||!window.KCBridge)return;var s=v.currentSrc||v.src||'';
try{KCBridge.report(JSON.stringify({t:v.currentTime*1000,d:isFinite(v.duration)?v.duration*1000:-1,p:v.paused,s:s.indexOf('blob:')==0?'':s,f:location.href}));}catch(e){}},1000);
})();"""

        /** Finds the page's "next episode" link; DELTA is 1 or -1. */
        const val NEXT_JS = """(function(d){var rx=d>0?/(next|التالي|دواتر|داهاتوو|›|»)/i:/(prev|السابق|پێشوو|‹|«)/i;var as=document.querySelectorAll('a[href]');for(var i=0;i<as.length;i++){var a=as[i];var t=(a.textContent||'')+' '+(a.getAttribute('title')||'')+' '+(a.getAttribute('rel')||'')+' '+(a.className||'');if(rx.test(t)&&a.href.indexOf('http')==0&&a.href.split('#')[0]!=location.href.split('#')[0])return a.href;}return '';})(DELTA)"""
    }
}
