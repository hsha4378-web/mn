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
import com.mn.kurdcast.common.Protocol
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

    data class Found(val url: String, val referer: String, val kind: String)
    private val found = CopyOnWriteArrayList<Found>()

    // state of the page's <video> (reported by the injected script from any frame)
    @Volatile private var vTime = -1L
    @Volatile private var vDur = -1L
    @Volatile private var vPaused = true
    @Volatile private var vAt = 0L

    private val hideOsd = Runnable { osd.visibility = View.GONE }

    @SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_browser)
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
        if (ua.isNotBlank()) web.settings.userAgentString = ua
        found.clear()
        web.loadUrl(url)
    }

    // ---------- web clients ----------
    private inner class Client : WebViewClient() {
        override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
            pageUrl = url
            if (UrlUtil.host(url) != UrlUtil.host(lastFoundPage)) { found.clear(); lastFoundPage = url }
            progress.visibility = View.VISIBLE
        }

        override fun onPageFinished(view: WebView, url: String) {
            progress.visibility = View.GONE
            pageTitle = view.title.orEmpty()
            view.evaluateJavascript(JS, null)
            if (url.startsWith("http")) prefs.addHistory(url, pageTitle.ifBlank { UrlUtil.titleOf(url) }, Protocol.MODE_BROWSER, "tv_history", 30)
        }

        override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) { pageUrl = url }

        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
            val u = request.url.toString()
            val scheme = request.url.scheme.orEmpty()
            if (scheme != "http" && scheme != "https") return true // intent:, market:, …: ad tricks on TV
            if (adBlock && isAd(u)) return true
            if (request.isForMainFrame && UrlUtil.isDirectMedia(u)) { playNative(u, pageUrl); return true }
            return false
        }

        override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
            val u = request.url.toString()
            if (adBlock && isAd(u)) return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
            if (UrlUtil.isSniffableMedia(u)) addFound(u, request.requestHeaders?.get("Referer") ?: pageUrl)
            return null
        }
    }

    private var lastFoundPage = ""

    private fun addFound(u: String, referer: String) {
        if (found.any { it.url == u }) return
        found.add(Found(u, referer, UrlUtil.mediaKind(u)))
        while (found.size > 30) found.removeAt(0)
        h.post { showOsd(getString(R.string.browser_found, found.size)) }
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
        val same = UrlUtil.host(u).removePrefix("www.").let { host -> UrlUtil.host(pageUrl).removePrefix("www.").let { host.endsWith(it) || it.endsWith(host) } }
        if (UrlUtil.isDirectMedia(u)) { playNative(u, pageUrl); return }
        if ((same || (!adBlock && gesture)) && !isAd(u)) web.loadUrl(u) else showOsd(getString(R.string.browser_popup_blocked))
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
                val src = o.optString("s")
                if (src.startsWith("http") && UrlUtil.isSniffableMedia(src)) addFound(src, o.optString("f", pageUrl))
            } catch (e: Exception) { }
        }
    }

    private fun isAd(u: String): Boolean {
        val host = UrlUtil.host(u).lowercase()
        return AD_HOSTS.any { host == it || host.endsWith(".$it") }
    }

    private fun playNative(u: String, referer: String) {
        val headers = JSONObject()
        if (referer.isNotBlank()) {
            headers.put("Referer", referer)
            headers.put("Origin", referer.substringBefore("://") + "://" + UrlUtil.host(referer))
        }
        CookieManager.getInstance().getCookie(u)?.let { headers.put("Cookie", it) }
        startActivity(Intent(this, PlayerActivity::class.java)
            .putExtra("url", u).putExtra("title", pageTitle.ifBlank { UrlUtil.titleOf(u) })
            .putExtra("mode", Protocol.MODE_PLAYER)
            .putExtra("ua", web.settings.userAgentString)
            .putExtra("headers", headers.toString()))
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
                    val f = found.getOrNull(cmd.optInt("i", found.size - 1)) ?: return false
                    playNative(f.url, f.referer)
                }
                "fullscreen" -> js(JSONObject().put("m", "fs"))
                else -> return false
            }
            "text" -> typeText(cmd.optString("t"), cmd.optBoolean("enter"))
            "media" -> {
                val m = cmd.optString("m")
                if (m == "stop") { finish(); return true }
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
        web.destroy()
        super.onDestroy()
    }

    companion object {
        val AD_HOSTS = listOf(
            "doubleclick.net", "googlesyndication.com", "googleadservices.com", "adservice.google.com", "pagead2.googlesyndication.com",
            "popads.net", "popcash.net", "propellerads.com", "propellerclick.com", "onclickads.net", "onclkds.com", "exoclick.com",
            "exosrv.com", "juicyads.com", "adsterra.com", "adsterratech.com", "highperformanceformat.com", "profitablecpmrate.com",
            "hilltopads.net", "clickadu.com", "adcash.com", "mgid.com", "taboola.com", "outbrain.com", "revcontent.com",
            "trafficjunky.net", "a-ads.com", "yllix.com", "admaven.com", "ad-maven.com", "monetag.com", "pushame.com",
            "realsrv.com", "tsyndicate.com", "adnxs.com", "rubiconproject.com", "pubmatic.com", "criteo.com", "zedo.com",
            "betterads.co", "dolohen.com", "acint.net", "galaksion.com", "richpush.co", "pushground.com", "evadav.com",
        )

        /** Runs in every frame: lets the phone control the page's <video> and reports its state. */
        const val JS = """(function(){
if(window.__kcInit)return;window.__kcInit=1;
function vids(){return Array.prototype.slice.call(document.querySelectorAll('video'));}
function best(){var v=vids(),b=null;for(var i=0;i<v.length;i++){var x=v[i];if(!b||(!x.paused&&b.paused)||((x.paused==b.paused)&&(x.duration||0)>(b.duration||0)))b=x;}return b;}
function apply(c){var v=best();if(!v)return;try{
if(c.m=='toggle'){if(v.paused)v.play();else v.pause();}
else if(c.m=='play')v.play();else if(c.m=='pause')v.pause();
else if(c.m=='rel')v.currentTime=Math.max(0,v.currentTime+c.v/1000);
else if(c.m=='seek')v.currentTime=c.v/1000;
else if(c.m=='speed')v.playbackRate=c.v;
else if(c.m=='fs'){var f=v.requestFullscreen||v.webkitRequestFullscreen||v.webkitEnterFullscreen;if(f)f.call(v);}
}catch(e){}}
function relay(c){for(var i=0;i<window.frames.length;i++){try{window.frames[i].postMessage({__kc:c},'*');}catch(e){}}}
window.__kc=function(c){apply(c);relay(c);};
window.addEventListener('message',function(e){if(e.data&&e.data.__kc){apply(e.data.__kc);relay(e.data.__kc);}});
setInterval(function(){var v=best();if(!v||!window.KCBridge)return;var s=v.currentSrc||v.src||'';
try{KCBridge.report(JSON.stringify({t:v.currentTime*1000,d:isFinite(v.duration)?v.duration*1000:-1,p:v.paused,s:s.indexOf('blob:')==0?'':s,f:location.href}));}catch(e){}},1000);
})();"""
    }
}
