package com.mn.kurdcast.tv

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.mn.kurdcast.Prefs
import com.mn.kurdcast.R
import com.mn.kurdcast.common.Diag
import com.mn.kurdcast.common.Protocol
import com.mn.kurdcast.common.Subs
import com.mn.kurdcast.common.UrlUtil
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Everything the two players share: what is playing, subtitles from a file (with delay and style),
 * next/previous (queue → channel → episode), auto next episode, continue watching, the phone's commands.
 * The video engine itself (ExoPlayer or VLC) is in the subclass.
 */
abstract class BasePlayerActivity : AppCompatActivity(), RemoteScreen {
    override val screenKind = Protocol.SCREEN_PLAYER
    protected val h = Handler(Looper.getMainLooper())
    protected lateinit var prefs: Prefs
    protected lateinit var osd: TextView
    protected lateinit var info: TextView
    protected lateinit var subView: TextView

    /** The current item as an "open" command (url, title, mode, headers, ua, sub, page, ch). */
    protected var item = JSONObject()
    protected val url get() = item.optString("url")
    protected val title get() = item.optString("title")
    protected var headers = JSONObject()
    protected var lastError = ""

    private var cues: List<Subs.Cue> = emptyList()
    private var extSubOn = true
    protected var subDelay = 0L
    private var countdown = 0
    private val hideOsd = Runnable { osd.visibility = View.GONE }

    // ---- engine ----
    abstract val engineName: String
    abstract fun engineStart(startMs: Long)
    abstract fun engineRelease()
    abstract val position: Long
    abstract val duration: Long           // -1 when unknown
    /** The phone still makes this film: how far it can be played now; -1 when all of it is there. */
    open val ready: Long get() = -1
    abstract var playing: Boolean
    abstract val buffering: Boolean
    abstract val live: Boolean
    abstract fun seekTo(ms: Long)
    abstract var speed: Float
    abstract fun cycleAudio(): String
    abstract fun cycleEmbeddedSub(): String
    abstract fun audioName(): String
    abstract fun embeddedSubName(): String
    abstract fun cycleResize(): String
    /** Moves the video's own subtitles; false when the engine cannot. */
    abstract fun embeddedSubDelay(ms: Long): Boolean
    abstract fun controlsVisible(): Boolean
    /** Silence the film only (the phone plays its sound); the TV's volume is not touched. */
    abstract fun muteFilm(on: Boolean)
    protected var muted = false
    abstract fun showControls()
    abstract fun hideControls()
    open fun applyEngineSubStyle() {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        TvService.start(this)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    /** Subclasses call this after setContentView. */
    protected fun setupCommon() {
        osd = findViewById(R.id.osd)
        info = findViewById(R.id.info)
        subView = findViewById(R.id.sub_text)
        applySubStyle()
        immersive()
        load(intent)
        h.post(tick)
    }

    protected fun immersive() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        saveProgress()
        load(intent)
    }

    private fun load(i: Intent) {
        item = JSONObject()
        for (k in listOf("url", "title", "mode", "ua", "sub", "page", "referer")) item.put(k, i.getStringExtra(k).orEmpty())
        item.put("ch", i.getIntExtra("ch", -1))
        item.put("quality", i.getIntExtra("quality", 0))
        item.put("total", i.getLongExtra("total", 0))
        item.put("fromBrowser", i.getBooleanExtra("fromBrowser", false))
        if (item.optString("title").isBlank()) item.put("title", UrlUtil.titleOf(url))
        headers = try { JSONObject(i.getStringExtra("headers").orEmpty().ifBlank { "{}" }) } catch (e: Exception) { JSONObject() }
        item.optString("referer").takeIf { it.isNotBlank() }?.let { if (!headers.has("Referer")) headers.put("Referer", it) }
        item.put("headers", headers)
        lastError = ""
        countdown = 0
        info.text = channelPrefix() + title
        if (isChannel) showOsd(channelPrefix() + title, 3500)
        Diag.log(engineName, "open " + UrlUtil.host(url) + " " + UrlUtil.mediaKind(url))
        var start = i.getLongExtra("start", 0)
        if (start <= 0 && item.optInt("ch", -1) < 0) {
            start = prefs.resumeOf(url)
            if (start > 0) showOsd(getString(R.string.player_resume, UrlUtil.formatTime(start)), 3000)
        }
        loadExternalSub(item.optString("sub"))
        engineStart(start)
        muted = TvHub.filmMuted
        if (muted) muteFilm(true)
    }

    val isChannel get() = item.optInt("ch", -1) >= 0
    fun resumeLive() { if (!playing) playing = true }

    // ---- Live TV: number keys, channel list ----
    private var digits = ""
    private val digitRun = Runnable { commitDigits() }
    private fun commitDigits() {
        h.removeCallbacks(digitRun)
        val n = digits.toIntOrNull() ?: 0; digits = ""
        if (n in 1..Channels.list.size) TvHub.playChannel(n - 1) else showOsd(getString(R.string.live_no_such, n))
    }

    private fun channelList() {
        val list = Channels.list
        if (list.isEmpty()) return
        val names = list.mapIndexed { i, c -> "${i + 1}.  ${c.name}" }.toTypedArray()
        val cur = item.optInt("ch", -1)
        val d = androidx.appcompat.app.AlertDialog.Builder(this).setTitle(R.string.channels)
            .setSingleChoiceItems(names, cur) { dlg, w -> dlg.dismiss(); if (w != cur) TvHub.playChannel(w) }
            .create()
        d.show()
        if (cur >= 0) d.listView?.setSelection((cur - 3).coerceAtLeast(0))
    }

    private fun channelPrefix(): String {
        val ch = item.optInt("ch", -1)
        return if (ch >= 0) "📡 ${ch + 1}. " else ""
    }

    // ---- subtitles from a file ----
    private fun loadExternalSub(sub: String) {
        cues = emptyList(); subView.text = ""
        if (sub.isBlank()) return
        Thread {
            try {
                val c = URL(sub).openConnection() as HttpURLConnection
                c.connectTimeout = 10000; c.readTimeout = 15000
                c.setRequestProperty("User-Agent", item.optString("ua").ifBlank { Protocol.DESKTOP_UA })
                headers.optString("Referer").takeIf { it.isNotBlank() }?.let { c.setRequestProperty("Referer", it) }
                val parsed = Subs.parse(Subs.decode(c.inputStream.use { it.readBytes() }))
                h.post { cues = parsed; extSubOn = true; if (parsed.isNotEmpty()) showOsd("💬 " + getString(R.string.sub_loaded, parsed.size)) }
            } catch (e: Exception) {
                Diag.log("subs", "failed: ${e.javaClass.simpleName}")
            }
        }.start()
    }

    fun applySubStyle() {
        if (!::subView.isInitialized) return
        subView.setTextSize(TypedValue.COMPLEX_UNIT_SP, prefs.subSize.toFloat())
        subView.setTextColor(prefs.subColor)
        subView.setBackgroundColor(if (prefs.subBg) 0x99000000.toInt() else Color.TRANSPARENT)
        subView.setShadowLayer(if (prefs.subBg) 0f else 6f, 0f, 0f, Color.BLACK)
        applyEngineSubStyle()
    }

    private val tick = object : Runnable {
        override fun run() {
            if (cues.isNotEmpty() && extSubOn) {
                val t = Subs.at(cues, position - subDelay)
                if (subView.text.toString() != t) subView.text = t
                subView.visibility = if (t.isEmpty()) View.INVISIBLE else View.VISIBLE
            } else if (subView.visibility == View.VISIBLE) subView.visibility = View.INVISIBLE
            h.postDelayed(this, 120)
        }
    }

    private fun cycleSub(): String {
        if (cues.isNotEmpty()) {
            extSubOn = !extSubOn
            return if (extSubOn) getString(R.string.sub_external) else getString(R.string.player_sub_off)
        }
        return cycleEmbeddedSub()
    }

    private fun changeSubDelay(ms: Long) {
        subDelay = ms
        if (cues.isEmpty()) embeddedSubDelay(ms)
        showOsd("💬 " + getString(R.string.sub_delay, String.format(java.util.Locale.ROOT, "%+.1f", ms / 1000.0)))
    }

    // ---- next / previous ----
    /** ⏭: the queue first, then the next channel, then the next episode. */
    fun next(delta: Int = 1) {
        countdown = 0
        if (delta > 0 && TvHub.playNextInQueue()) return
        val ch = item.optInt("ch", -1)
        if (ch >= 0) { TvHub.playChannel(ch + delta); return }
        val page = item.optString("page")
        val pageNext = if (page.isNotBlank()) UrlUtil.nextEpisode(page, delta) else null
        if (pageNext != null) {
            // the film is inside a web page: open the next episode's page, it plays by itself when found
            saveProgress()
            startActivity(Intent(this, BrowserActivity::class.java).putExtra("url", pageNext).putExtra("autoplay", true))
            finish()
            return
        }
        val direct = UrlUtil.nextEpisode(url, delta)
        if (direct != null) {
            TvHub.open(JSONObject(item.toString()).put("url", direct).put("title", UrlUtil.titleOf(direct)).put("start", 0).put("mode", Protocol.MODE_PLAYER))
            return
        }
        showOsd(getString(R.string.no_next))
    }

    /** The video ended: play what comes next after a short countdown (Back cancels). */
    protected fun onEnded() {
        prefs.saveProgress(item, 0, 0)
        val hasNext = TvHub.queue.isNotEmpty() || item.optInt("ch", -1) >= 0 ||
            (prefs.autoNext && (UrlUtil.nextEpisode(item.optString("page")) != null || UrlUtil.episodeNumber(url) != null))
        if (!hasNext) return
        countdown = 10
        val step = object : Runnable {
            override fun run() {
                if (countdown <= 0) return
                showOsd(getString(R.string.next_in, countdown), 1500)
                countdown--
                if (countdown == 0) next() else h.postDelayed(this, 1000)
            }
        }
        h.post(step)
    }

    protected fun switchEngine(to: String, reason: String) {
        Diag.log(engineName, "switch to $to: $reason")
        val cls = if (to == "vlc") VlcPlayerActivity::class.java else PlayerActivity::class.java
        if (cls == javaClass) return
        val i = Intent(this, cls)
        for (k in listOf("url", "title", "mode", "ua", "sub", "page")) i.putExtra(k, item.optString(k))
        i.putExtra("quality", item.optInt("quality")).putExtra("total", item.optLong("total"))
        i.putExtra("ch", item.optInt("ch", -1)).putExtra("headers", headers.toString()).putExtra("start", position.coerceAtLeast(1)).putExtra("fromBrowser", item.optBoolean("fromBrowser"))
        startActivity(i)
        finish()
    }

    // ---- OSD ----
    /** The video cannot be played. Opened from the TV browser: go back to the web page after a moment. */
    protected fun failed(text: String) {
        showOsd(text, 15000)
        if (item.optBoolean("fromBrowser")) h.postDelayed({ if (!isFinishing) finish() }, 4000)
    }

    protected fun showOsd(text: String, ms: Long = 2000) {
        osd.text = text
        osd.visibility = View.VISIBLE
        h.removeCallbacks(hideOsd)
        h.postDelayed(hideOsd, ms)
    }

    /** No further than what the phone has made. */
    private fun reach(ms: Long) = ready.let { if (it >= 0 && ms > it) maxOf(it, position) else ms }

    protected fun seekRel(ms: Long) {
        val dur = duration
        val target = reach((position + ms).coerceAtLeast(0).let { if (dur > 0) it.coerceAtMost(dur) else it })
        seekTo(target)
        showOsd((if (ms >= 0) "⏩ +" else "⏪ −") + (Math.abs(ms) / 1000) + "s   " + UrlUtil.formatTime(target) + " / " + UrlUtil.formatTime(dur))
    }

    protected fun toggle() {
        playing = !playing
        showOsd(if (playing) "▶" else "⏸")
    }

    // ---- phone commands ----
    override fun onRemoteCommand(a: String, cmd: JSONObject): Boolean {
        when (a) {
            "media" -> when (cmd.optString("m")) {
                "toggle" -> toggle()
                "play" -> playing = true
                "pause" -> playing = false
                "stop" -> { saveProgress(); finish() }
                "seek" -> { val to = reach(cmd.optLong("v").coerceAtLeast(0)); seekTo(to); showOsd(UrlUtil.formatTime(to)) }
                "rel" -> seekRel(cmd.optLong("v"))
                "speed" -> { val s = cmd.optDouble("v", 1.0).toFloat().coerceIn(0.25f, 3f); speed = s; showOsd("${s}x") }
                "audio" -> showOsd("🔈 " + cycleAudio())
                "sub" -> showOsd("💬 " + cycleSub())
                "subfile" -> {
                    val u = cmd.optString("url")
                    if (u.isNotBlank()) { item.put("sub", u); loadExternalSub(u) }
                }
                "mute" -> { muted = cmd.optBoolean("v"); TvHub.filmMuted = muted; muteFilm(muted); showOsd(if (muted) "🎧 " + getString(R.string.listen_on_phone_osd) else "🔊") }
                "subdelay" -> changeSubDelay(if (cmd.has("set")) cmd.optLong("set") else subDelay + cmd.optLong("v"))
                "resize" -> showOsd(cycleResize())
                "next" -> next(1)
                "prev" -> next(-1)
                "engine" -> switchEngine(if (engineName == "vlc") "exo" else "vlc", "user")
                "info" -> showControls()
                "cancelnext" -> { countdown = 0; osd.visibility = View.GONE }
                else -> return false
            }
            "key" -> {
                val k = cmd.optString("k")
                if (countdown > 0 && (k == "back" || k == "ok")) { countdown = 0; osd.visibility = View.GONE; if (k == "ok") next(); return true }
                if (controlsVisible()) {
                    if (k == "back") { hideControls(); return true }
                    return false // the key moves the focus between the player buttons
                }
                when (k) {
                    "left" -> seekRel(-10_000)
                    "right" -> seekRel(10_000)
                    "ok" -> { toggle(); showControls() }
                    "up" -> if (item.optInt("ch", -1) >= 0) next(-1) else showControls()
                    "down" -> if (item.optInt("ch", -1) >= 0) next(1) else showControls()
                    "menu" -> showControls()
                    "back" -> { saveProgress(); finish() }
                    else -> return false
                }
            }
            else -> return false
        }
        return true
    }

    /** What the phone needs to play the same film's sound in sync. */
    fun listenInfo(o: JSONObject) {
        o.put("url", url).put("ua", item.optString("ua")).put("headers", headers)
        posInfo(o)
    }

    fun posInfo(o: JSONObject) {
        o.put("url", url).put("pos", position).put("playing", playing && !buffering).put("speed", speed.toDouble())
    }

    override fun fillStatus(o: JSONObject) {
        o.put("title", channelPrefix() + title).put("url", url).put("engine", engineName)
        o.put("playing", playing).put("buffering", buffering)
        o.put("pos", position).put("dur", duration).put("speed", speed.toDouble()).put("live", live)
        if (ready >= 0) o.put("ready", ready)
        o.put("audio", audioName())
        o.put("sub", if (cues.isNotEmpty()) (if (extSubOn) getString(R.string.sub_external) else "") else embeddedSubName())
        o.put("subDelay", subDelay).put("filmMuted", muted)
        o.put("hasNext", TvHub.queue.isNotEmpty() || item.optInt("ch", -1) >= 0 || UrlUtil.nextEpisode(item.optString("page").ifBlank { url }) != null)
        if (countdown > 0) o.put("countdown", countdown)
        if (lastError.isNotEmpty()) o.put("error", lastError)
    }

    /** The TV's own remote. */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (isChannel || digits.isNotEmpty()) {
            val d = ChannelKeys.digit(event.keyCode)
            if (d >= 0) {
                if (event.action == KeyEvent.ACTION_DOWN && digits.length < 4) {
                    digits += d
                    showOsd(getString(R.string.live_channel_n, digits), 2500)
                    h.removeCallbacks(digitRun); h.postDelayed(digitRun, 1800)
                }
                return true
            }
            if (event.action == KeyEvent.ACTION_DOWN && digits.isNotEmpty() &&
                (event.keyCode == KeyEvent.KEYCODE_DPAD_CENTER || event.keyCode == KeyEvent.KEYCODE_ENTER)) { commitDigits(); return true }
        }
        if (isChannel && event.action == KeyEvent.ACTION_DOWN) {
            when (event.keyCode) {
                KeyEvent.KEYCODE_LAST_CHANNEL -> { if (TvHub.previousChannel >= 0) TvHub.playChannel(TvHub.previousChannel); return true }
                KeyEvent.KEYCODE_GUIDE, KeyEvent.KEYCODE_MENU, KeyEvent.KEYCODE_TV -> { channelList(); return true }
                KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> if (!controlsVisible()) { channelList(); return true }
                KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> if (!controlsVisible() && live) { showOsd(channelPrefix() + title, 3000); return true }
            }
        }
        if (event.action == KeyEvent.ACTION_DOWN) {
            when (event.keyCode) {
                KeyEvent.KEYCODE_MEDIA_NEXT, KeyEvent.KEYCODE_CHANNEL_UP -> { next(1); return true }
                KeyEvent.KEYCODE_MEDIA_PREVIOUS, KeyEvent.KEYCODE_CHANNEL_DOWN -> { next(-1); return true }
                KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_MEDIA_PLAY, KeyEvent.KEYCODE_MEDIA_PAUSE -> {
                    if (event.keyCode == KeyEvent.KEYCODE_MEDIA_PLAY) playing = true
                    else if (event.keyCode == KeyEvent.KEYCODE_MEDIA_PAUSE) playing = false else toggle()
                    return true
                }
                KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> { seekRel(30_000); return true }
                KeyEvent.KEYCODE_MEDIA_REWIND -> { seekRel(-30_000); return true }
            }
            if (countdown > 0 && (event.keyCode == KeyEvent.KEYCODE_BACK || event.keyCode == KeyEvent.KEYCODE_DPAD_CENTER)) {
                val ok = event.keyCode == KeyEvent.KEYCODE_DPAD_CENTER
                countdown = 0; osd.visibility = View.GONE
                if (ok) next()
                return true
            }
            if (!controlsVisible()) {
                val ch = item.optInt("ch", -1) >= 0
                when (event.keyCode) {
                    KeyEvent.KEYCODE_DPAD_LEFT -> { seekRel(if (event.repeatCount > 3) -30_000 else -10_000); return true }
                    KeyEvent.KEYCODE_DPAD_RIGHT -> { seekRel(if (event.repeatCount > 3) 30_000 else 10_000); return true }
                    KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> { toggle(); showControls(); return true }
                    KeyEvent.KEYCODE_DPAD_UP -> if (ch) { next(1); return true }
                    KeyEvent.KEYCODE_DPAD_DOWN -> if (ch) { next(-1); return true }
                }
            }
            if (event.keyCode == KeyEvent.KEYCODE_BACK && controlsVisible()) { hideControls(); return true }
        }
        return super.dispatchKeyEvent(event)
    }

    protected fun saveProgress() {
        if (item.optInt("ch", -1) >= 0 || live) return
        prefs.saveProgress(item, position, duration)
    }

    private val autosave = object : Runnable {
        override fun run() {
            saveProgress()
            // the phone stopped listening without saying so (closed, left the Wi-Fi): bring the sound back
            if (muted && android.os.SystemClock.uptimeMillis() - TvHub.lastListenAt > 30_000) {
                muted = false; TvHub.filmMuted = false; muteFilm(false); showOsd("🔊")
            }
            h.postDelayed(this, 15_000)
        }
    }

    override fun onResume() { super.onResume(); TvHub.screen = this; immersive(); h.postDelayed(autosave, 15_000) }
    override fun onPause() {
        super.onPause()
        if (TvHub.screen === this) TvHub.screen = null
        h.removeCallbacks(autosave)
        saveProgress()
        if (!isInMultiWindowModeCompat()) playing = false
    }

    private fun isInMultiWindowModeCompat() = android.os.Build.VERSION.SDK_INT >= 24 && isInMultiWindowMode

    override fun onDestroy() {
        h.removeCallbacksAndMessages(null)
        engineRelease()
        super.onDestroy()
    }
}
