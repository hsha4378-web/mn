package com.mn.kurdcast.tv

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.KeyEvent
import android.view.WindowManager
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.mn.kurdcast.Prefs
import com.mn.kurdcast.R
import com.mn.kurdcast.common.Diag
import com.mn.kurdcast.common.Protocol
import com.mn.kurdcast.common.YouTube
import org.json.JSONObject

/**
 * YouTube's own TV page (youtube.com/tv), unchanged, for the TV remote. Started by a YouTube link from the
 * phone, or by the YouTube app's Cast button over DIAL: then the address carries the app's pairing code
 * and the page connects to the phone by itself.
 */
class YouTubeActivity : AppCompatActivity(), RemoteScreen {
    override val screenKind = Protocol.SCREEN_BROWSER
    private lateinit var web: WebView
    private lateinit var prefs: Prefs
    private val h = Handler(Looper.getMainLooper())
    private var target = ""
    private var ua = 0
    private var tried = 0
    private var loaded = false
    private var state = JSONObject()
    private var stateAt = 0L
    private var backDown = false

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        target = intent.getStringExtra("url") ?: YouTube.TV
        web = try { WebView(this) } catch (e: Exception) {
            Diag.log("youtube", "no WebView: $e"); fallback(); return
        }
        setContentView(web)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).hide(WindowInsetsCompat.Type.systemBars())
        web.setBackgroundColor(android.graphics.Color.BLACK)
        web.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            mediaPlaybackRequiresUserGesture = false
            useWideViewPort = true
            loadWithOverviewMode = true
            mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW // the page reports its screen to our server on localhost
        }
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(web, true)
        web.addJavascriptInterface(object {
            @android.webkit.JavascriptInterface fun exit() { h.post { finish() } } // "Exit YouTube"
        }, "KCTv")
        web.isFocusable = true
        web.isFocusableInTouchMode = true
        web.webViewClient = Client()
        web.webChromeClient = object : WebChromeClient() {
            override fun onCloseWindow(w: WebView) { finish() }
        }
        ua = prefs.sp.getInt("yt_ua", 0).coerceIn(0, AGENTS.size - 1)
        load()
        h.postDelayed(poll, 2000)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        target = intent.getStringExtra("url") ?: return
        tried = 0
        load()
    }

    private fun load() {
        loaded = false
        state = JSONObject()
        web.settings.userAgentString = AGENTS[ua]
        // the same page with only another #… would not load again
        if (web.url != null) web.loadUrl("about:blank")
        web.loadUrl(target)
        web.requestFocus()
    }

    /** YouTube did not give this "TV" its TV page: try the next TV name, then the YouTube app of the box. */
    private fun refused(url: String) {
        web.stopLoading()
        Diag.log("youtube", "TV page refused (agent $ua) → " + url.substringBefore('?').take(80))
        if (++tried >= AGENTS.size) { fallback(); return }
        ua = (ua + 1) % AGENTS.size
        h.post { if (!isFinishing) load() }
    }

    private fun fallback() {
        val id = YouTube.videoId(target)
        val i = Intent(Intent.ACTION_VIEW, Uri.parse(if (id != null) "https://www.youtube.com/watch?v=$id" else "https://www.youtube.com/"))
        val pkg = listOf("com.google.android.youtube.tv", "com.google.android.youtube").firstOrNull { packageManager.getLaunchIntentForPackage(it) != null || packageManager.getLeanbackLaunchIntentForPackage(it) != null }
        val ok = pkg != null && try { startActivity(i.setPackage(pkg)); true } catch (e: Exception) { false }
        if (!ok) Toast.makeText(this, R.string.err_youtube, Toast.LENGTH_LONG).show()
        finish()
    }

    private inner class Client : WebViewClient() {
        override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest): Boolean {
            val u = r.url.toString()
            if (!r.isForMainFrame) return false
            if (r.url.scheme != "https" && r.url.scheme != "http") return true
            if (YouTube.isYouTube(u) && !YouTube.isTvPage(u) && !loaded) { refused(u); return true }
            return false
        }

        override fun onPageFinished(v: WebView, url: String) {
            if (url == "about:blank") return
            if (YouTube.isYouTube(url)) {
                if (!YouTube.isTvPage(url)) { if (!loaded) refused(url); return }
                if (!loaded) { loaded = true; prefs.sp.edit().putInt("yt_ua", ua).apply(); Diag.log("youtube", "TV page ready (agent $ua)") }
            }
            v.evaluateJavascript("window.close=function(){KCTv.exit();}", null)
            v.requestFocus()
        }

        override fun onReceivedError(v: WebView, r: WebResourceRequest, e: WebResourceError) {
            if (r.isForMainFrame && Build.VERSION.SDK_INT >= 23) Diag.log("youtube", "page error: " + e.description)
        }

        override fun onRenderProcessGone(v: WebView, d: RenderProcessGoneDetail): Boolean {
            Diag.log("youtube", "the page's process ended (low memory?)")
            finish()
            return true
        }
    }

    // ---- what plays, for the phone ----
    private val poll = object : Runnable {
        override fun run() {
            if (loaded) web.evaluateJavascript(STATE_JS) { r ->
                try { state = JSONObject(org.json.JSONTokener(r).nextValue() as String); stateAt = SystemClock.uptimeMillis() } catch (e: Exception) { }
            }
            h.postDelayed(this, 1000)
        }
    }

    override fun fillStatus(o: JSONObject) {
        o.put("youtube", true).put("url", YouTube.TV).put("title", state.optString("n").ifBlank { "YouTube" })
        if (state.has("t") && SystemClock.uptimeMillis() - stateAt < 4000)
            o.put("playing", !state.optBoolean("p", true)).put("pos", state.optLong("t")).put("dur", state.optLong("d", -1)).put("speed", state.optDouble("r", 1.0))
    }

    private fun media(m: String, v: Any?) = web.evaluateJavascript("($MEDIA_JS)(${JSONObject.quote(m)},${(v as? Number) ?: 0})", null)

    private fun key(code: Int) {
        web.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
        web.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
    }

    /** YouTube's page knows Escape as "back"; it asks before it closes. */
    private fun back() { if (loaded) key(KeyEvent.KEYCODE_ESCAPE) else finish() }

    override fun onRemoteCommand(a: String, cmd: JSONObject): Boolean {
        when (a) {
            "media" -> {
                val m = cmd.optString("m")
                if (m == "stop") { finish(); return true }
                if (m !in setOf("toggle", "play", "pause", "rel", "seek", "speed", "next", "prev")) return false
                media(m, cmd.opt("v"))
            }
            "key" -> when (cmd.optString("k")) {
                "back" -> back()
                "up" -> key(KeyEvent.KEYCODE_DPAD_UP)
                "down" -> key(KeyEvent.KEYCODE_DPAD_DOWN)
                "left" -> key(KeyEvent.KEYCODE_DPAD_LEFT)
                "right" -> key(KeyEvent.KEYCODE_DPAD_RIGHT)
                "ok", "enter" -> key(KeyEvent.KEYCODE_ENTER)
                "backspace" -> key(KeyEvent.KEYCODE_DEL)
                else -> return false
            }
            "web" -> if (cmd.optString("w") == "reload") load() else return false
            else -> return false
        }
        return true
    }

    /** The TV's own remote: arrows go to the page as they are; a long Back leaves YouTube. */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val down = event.action == KeyEvent.ACTION_DOWN
        when (event.keyCode) {
            KeyEvent.KEYCODE_BACK -> {
                if (down) { if (event.repeatCount == 0) backDown = true else if (event.repeatCount > 10 && backDown) { backDown = false; finish() } }
                else if (backDown) { backDown = false; back() }
                return true
            }
            KeyEvent.KEYCODE_DPAD_CENTER -> {
                web.dispatchKeyEvent(KeyEvent(event.downTime, event.eventTime, event.action, KeyEvent.KEYCODE_ENTER, event.repeatCount))
                return true
            }
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_MEDIA_PLAY, KeyEvent.KEYCODE_MEDIA_PAUSE,
            KeyEvent.KEYCODE_MEDIA_FAST_FORWARD, KeyEvent.KEYCODE_MEDIA_REWIND, KeyEvent.KEYCODE_MEDIA_NEXT, KeyEvent.KEYCODE_MEDIA_PREVIOUS, KeyEvent.KEYCODE_MEDIA_STOP -> {
                if (down) when (event.keyCode) {
                    KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> media("toggle", 0)
                    KeyEvent.KEYCODE_MEDIA_PLAY -> media("play", 0)
                    KeyEvent.KEYCODE_MEDIA_PAUSE -> media("pause", 0)
                    KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> media("rel", 10000)
                    KeyEvent.KEYCODE_MEDIA_REWIND -> media("rel", -10000)
                    KeyEvent.KEYCODE_MEDIA_NEXT -> media("next", 0)
                    KeyEvent.KEYCODE_MEDIA_PREVIOUS -> media("prev", 0)
                    else -> finish()
                }
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onStart() { super.onStart(); alive = this }
    override fun onResume() { super.onResume(); if (::web.isInitialized) { web.onResume(); web.requestFocus() }; TvHub.screen = this }
    override fun onPause() {
        super.onPause()
        if (TvHub.screen === this) TvHub.screen = null
        if (::web.isInitialized) media("pause", 0)
        CookieManager.getInstance().flush()
    }

    /** Off the screen means closed, so the YouTube app never sends a video to a page nobody sees. */
    override fun onStop() {
        super.onStop()
        if (alive === this) { alive = null; dialData = emptyMap() }
        if (!isFinishing && !isChangingConfigurations) finish()
    }

    override fun onDestroy() {
        h.removeCallbacksAndMessages(null)
        if (::web.isInitialized) { (web.parent as? android.view.ViewGroup)?.removeView(web); web.destroy() }
        super.onDestroy()
    }

    companion object {
        @Volatile var alive: YouTubeActivity? = null
        /** What the page told our DIAL server about itself (its screen id). */
        @Volatile var dialData: Map<String, String> = emptyMap()

        /** YouTube shows its TV page only to TVs and consoles; the one that worked last is tried first. */
        val AGENTS = listOf(
            "Mozilla/5.0 (PS4; Leanback Shell) Gecko/20100101 Firefox/65.0 LeanbackShell/01.00.01.75 Sony PS4/ (PS4, , no, CH)",
            "Mozilla/5.0 (SMART-TV; Linux; Tizen 5.0) AppleWebKit/537.36 (KHTML, like Gecko) Version/5.0 TV Safari/537.36",
            "Mozilla/5.0 (Web0S; Linux/SmartTV) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/79.0.3945.79 Safari/537.36 WebAppManager",
        )

        private const val STATE_JS = """(function(){try{var v=document.querySelector('video'),p=document.querySelector('.html5-video-player'),n='';
try{n=p&&p.getVideoData?p.getVideoData().title||'':'';}catch(e){}
if(!v||!(v.currentSrc||v.src))return JSON.stringify({n:n});
return JSON.stringify({n:n,t:Math.round(v.currentTime*1000),d:isFinite(v.duration)?Math.round(v.duration*1000):-1,p:v.paused,r:v.playbackRate});}catch(e){return '{}';}})()"""

        private const val MEDIA_JS = """function(m,x){try{var v=document.querySelector('video'),p=document.querySelector('.html5-video-player');
if(m=='next'){if(p&&p.nextVideo)p.nextVideo();return;}
if(m=='prev'){if(p&&p.previousVideo)p.previousVideo();return;}
if(!v)return;
if(m=='toggle')m=v.paused?'play':'pause';
if(m=='play'){if(p&&p.playVideo)p.playVideo();else v.play();}
else if(m=='pause'){if(p&&p.pauseVideo)p.pauseVideo();else v.pause();}
else if(m=='rel'||m=='seek'){var t=Math.max(0,(m=='rel'?v.currentTime:0)+x/1000);if(p&&p.seekTo)p.seekTo(t,true);else v.currentTime=t;}
else if(m=='speed'){if(p&&p.setPlaybackRate)p.setPlaybackRate(x);else v.playbackRate=x;}
}catch(e){}}"""
    }
}
