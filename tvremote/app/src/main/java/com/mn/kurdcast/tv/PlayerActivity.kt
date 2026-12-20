package com.mn.kurdcast.tv

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.widget.TextView
import androidx.annotation.OptIn
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.mn.kurdcast.Prefs
import com.mn.kurdcast.R
import com.mn.kurdcast.common.Protocol
import com.mn.kurdcast.common.UrlUtil
import org.json.JSONObject

/** Native full-screen player for direct links: HLS (m3u8), DASH, MP4, MKV, WebM, … */
@OptIn(UnstableApi::class)
class PlayerActivity : AppCompatActivity(), RemoteScreen {
    override val screenKind = Protocol.SCREEN_PLAYER
    private lateinit var view: PlayerView
    private lateinit var osd: TextView
    private lateinit var info: TextView
    private var player: ExoPlayer? = null
    private val h = Handler(Looper.getMainLooper())
    private lateinit var prefs: Prefs

    private var url = ""
    private var title = ""
    private var mode = Protocol.MODE_AUTO
    private var headers = JSONObject()
    private var ua = ""
    private var sub = ""
    private var forceHls = false
    private var lastError = ""
    private var resize = 0
    private val resizeModes = intArrayOf(AspectRatioFrameLayout.RESIZE_MODE_FIT, AspectRatioFrameLayout.RESIZE_MODE_ZOOM, AspectRatioFrameLayout.RESIZE_MODE_FILL)
    private val hideOsd = Runnable { osd.visibility = View.GONE }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_player)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        prefs = Prefs(this)
        view = findViewById(R.id.player_view)
        osd = findViewById(R.id.osd)
        info = findViewById(R.id.info)
        view.setShowSubtitleButton(true)
        view.setControllerVisibilityListener(PlayerView.ControllerVisibilityListener { v -> info.visibility = v })
        immersive()
        TvService.start(this)
        load(intent)
    }

    private fun immersive() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        saveResume()
        load(intent)
    }

    private fun load(i: Intent) {
        url = i.getStringExtra("url").orEmpty()
        title = i.getStringExtra("title").orEmpty().ifBlank { UrlUtil.titleOf(url) }
        mode = i.getStringExtra("mode") ?: Protocol.MODE_AUTO
        ua = i.getStringExtra("ua").orEmpty()
        sub = i.getStringExtra("sub").orEmpty()
        headers = try { JSONObject(i.getStringExtra("headers").orEmpty().ifBlank { "{}" }) } catch (e: Exception) { JSONObject() }
        i.getStringExtra("referer")?.takeIf { it.isNotBlank() }?.let { if (!headers.has("Referer")) headers.put("Referer", it) }
        forceHls = false
        info.text = title
        var start = i.getLongExtra("start", 0)
        if (start <= 0) {
            start = prefs.resumeOf(url)
            if (start > 0) showOsd(getString(R.string.player_resume, UrlUtil.formatTime(start)))
        }
        build(start)
    }

    private fun build(startMs: Long) {
        player?.release()
        lastError = ""
        val http = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(15000).setReadTimeoutMs(20000)
            .setUserAgent(ua.ifBlank { Protocol.DESKTOP_UA })
        val map = HashMap<String, String>()
        headers.keys().forEach { k -> if (!k.equals("User-Agent", true)) map[k] = headers.optString(k) }
        http.setDefaultRequestProperties(map)
        val p = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(DefaultDataSource.Factory(this, http)))
            .setSeekBackIncrementMs(10_000).setSeekForwardIncrementMs(10_000)
            .build()
        player = p
        view.player = p
        view.resizeMode = resizeModes[resize]
        val b = MediaItem.Builder().setUri(Uri.parse(url))
        if (forceHls) b.setMimeType(MimeTypes.APPLICATION_M3U8)
        else when (UrlUtil.mediaKind(url)) {
            "HLS" -> b.setMimeType(MimeTypes.APPLICATION_M3U8)
            "DASH" -> b.setMimeType(MimeTypes.APPLICATION_MPD)
        }
        if (sub.isNotBlank()) {
            b.setSubtitleConfigurations(listOf(MediaItem.SubtitleConfiguration.Builder(Uri.parse(sub))
                .setMimeType(UrlUtil.subtitleMime(sub)).setSelectionFlags(C.SELECTION_FLAG_DEFAULT).setLanguage("ku").build()))
        }
        p.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) = onError(error)
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_ENDED) prefs.setResume(url, 0)
            }
        })
        p.setMediaItem(b.build(), startMs.coerceAtLeast(0))
        p.prepare()
        p.playWhenReady = true
    }

    private fun onError(e: PlaybackException) {
        val sourceProblem = e.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED ||
            e.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED
        if (sourceProblem && !forceHls && UrlUtil.mediaKind(url) != "HLS") {
            // links without an extension are often HLS
            forceHls = true
            build(0)
            return
        }
        lastError = e.errorCodeName
        if (mode == Protocol.MODE_AUTO && (sourceProblem || e.errorCode == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS)) {
            // not a video: it is a web page, open it in the browser
            startActivity(Intent(this, BrowserActivity::class.java).putExtra("url", url).putExtra("title", title))
            finish()
            return
        }
        showOsd(getString(R.string.player_error, e.errorCodeName), 15000)
    }

    private fun showOsd(text: String, ms: Long = 2000) {
        osd.text = text
        osd.visibility = View.VISIBLE
        h.removeCallbacks(hideOsd)
        h.postDelayed(hideOsd, ms)
    }

    private fun seekRel(ms: Long) {
        val p = player ?: return
        val dur = p.duration.takeIf { it != C.TIME_UNSET } ?: Long.MAX_VALUE
        p.seekTo((p.currentPosition + ms).coerceIn(0, dur))
        showOsd((if (ms >= 0) "⏩ +" else "⏪ −") + (Math.abs(ms) / 1000) + "s   " + UrlUtil.formatTime(p.currentPosition) + " / " + UrlUtil.formatTime(dur.takeIf { it != Long.MAX_VALUE } ?: -1))
    }

    private fun toggle() {
        val p = player ?: return
        if (p.playbackState == Player.STATE_ENDED) p.seekTo(0)
        p.playWhenReady = !p.playWhenReady
        showOsd(if (p.playWhenReady) "▶" else "⏸")
    }

    /** Next audio / subtitle track; subtitles also have "off". Returns the new track's name. */
    private fun cycleTrack(type: Int): String {
        val p = player ?: return ""
        val opts = ArrayList<Pair<androidx.media3.common.Tracks.Group?, Int>>()
        for (g in p.currentTracks.groups) if (g.type == type) for (i in 0 until g.length) if (g.isTrackSupported(i)) opts.add(g to i)
        if (type == C.TRACK_TYPE_TEXT) opts.add(0, null to -1)
        if (opts.size <= 1 && type != C.TRACK_TYPE_TEXT) return getString(R.string.player_one_track)
        val textOff = p.trackSelectionParameters.disabledTrackTypes.contains(C.TRACK_TYPE_TEXT)
        val cur = opts.indexOfFirst { (g, i) -> if (g == null) textOff || p.currentTracks.groups.none { it.type == C.TRACK_TYPE_TEXT && it.isSelected } else !textOff && g.isTrackSelected(i) }
        val (g, i) = opts[(cur + 1) % opts.size]
        val b = p.trackSelectionParameters.buildUpon()
        if (g == null) {
            b.setTrackTypeDisabled(type, true)
            p.trackSelectionParameters = b.build()
            return getString(R.string.player_sub_off)
        }
        b.setTrackTypeDisabled(type, false).setOverrideForType(TrackSelectionOverride(g.mediaTrackGroup, i))
        p.trackSelectionParameters = b.build()
        val f = g.getTrackFormat(i)
        return f.label ?: f.language ?: "#${opts.indexOf(g to i) + 1}"
    }

    private fun trackName(type: Int): String {
        val p = player ?: return ""
        if (type == C.TRACK_TYPE_TEXT && p.trackSelectionParameters.disabledTrackTypes.contains(type)) return ""
        for (g in p.currentTracks.groups) if (g.type == type) for (i in 0 until g.length) if (g.isTrackSelected(i)) {
            val f = g.getTrackFormat(i); return f.label ?: f.language ?: "✓"
        }
        return ""
    }

    // ---------- remote ----------
    override fun onRemoteCommand(a: String, cmd: JSONObject): Boolean {
        val p = player ?: return false
        when (a) {
            "media" -> when (cmd.optString("m")) {
                "toggle" -> toggle()
                "play" -> p.playWhenReady = true
                "pause" -> p.playWhenReady = false
                "stop" -> { prefs.setResume(url, p.currentPosition); finish() }
                "seek" -> { p.seekTo(cmd.optLong("v").coerceAtLeast(0)); showOsd(UrlUtil.formatTime(cmd.optLong("v"))) }
                "rel" -> seekRel(cmd.optLong("v"))
                "speed" -> { val s = cmd.optDouble("v", 1.0).toFloat().coerceIn(0.25f, 3f); p.setPlaybackSpeed(s); showOsd("${s}x") }
                "audio" -> showOsd("🔈 " + cycleTrack(C.TRACK_TYPE_AUDIO))
                "sub" -> showOsd("💬 " + cycleTrack(C.TRACK_TYPE_TEXT))
                "resize" -> { resize = (resize + 1) % resizeModes.size; view.resizeMode = resizeModes[resize]; showOsd(getString(listOf(R.string.resize_fit, R.string.resize_zoom, R.string.resize_fill)[resize])) }
                "info" -> view.showController()
                "restart" -> build(0)
                else -> return false
            }
            "key" -> {
                if (view.isControllerFullyVisible) {
                    if (cmd.optString("k") == "back") { view.hideController(); return true }
                    return false // let the key move the focus between the player buttons
                }
                when (cmd.optString("k")) {
                    "left" -> seekRel(-10_000)
                    "right" -> seekRel(10_000)
                    "ok" -> toggle()
                    "up", "down", "menu" -> view.showController()
                    "back" -> { saveResume(); finish() }
                    else -> return false
                }
            }
            else -> return false
        }
        return true
    }

    override fun fillStatus(o: JSONObject) {
        val p = player
        o.put("title", title).put("url", url)
        if (p == null) return
        o.put("playing", p.playWhenReady && p.playbackState != Player.STATE_ENDED)
        o.put("buffering", p.playbackState == Player.STATE_BUFFERING)
        o.put("pos", p.currentPosition)
        o.put("dur", if (p.duration == C.TIME_UNSET) -1 else p.duration)
        o.put("speed", p.playbackParameters.speed.toDouble())
        o.put("audio", trackName(C.TRACK_TYPE_AUDIO)).put("sub", trackName(C.TRACK_TYPE_TEXT))
        o.put("live", p.isCurrentMediaItemLive)
        if (lastError.isNotEmpty()) o.put("error", lastError)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        // TV remote: left/right seek and OK pauses while the controls are hidden
        if (event.action == KeyEvent.ACTION_DOWN && !view.isControllerFullyVisible) {
            when (event.keyCode) {
                KeyEvent.KEYCODE_DPAD_LEFT -> { seekRel(if (event.repeatCount > 3) -30_000 else -10_000); return true }
                KeyEvent.KEYCODE_DPAD_RIGHT -> { seekRel(if (event.repeatCount > 3) 30_000 else 10_000); return true }
                KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> { toggle(); view.showController(); return true }
            }
        }
        return super.dispatchKeyEvent(event)
    }

    private fun saveResume() {
        val p = player ?: return
        val d = p.duration
        if (d == C.TIME_UNSET || d < 120_000) return
        val pos = p.currentPosition
        prefs.setResume(url, if (pos > 30_000 && pos < d - 60_000) pos else 0)
    }

    override fun onResume() { super.onResume(); TvHub.screen = this; immersive() }
    override fun onPause() {
        super.onPause()
        if (TvHub.screen === this) TvHub.screen = null
        saveResume()
        if (Build.VERSION.SDK_INT < 24 || !isInMultiWindowMode) player?.playWhenReady = false
    }

    override fun onDestroy() {
        player?.release(); player = null
        h.removeCallbacksAndMessages(null)
        super.onDestroy()
    }
}
