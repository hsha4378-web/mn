package com.mn.kurdcast.phone

import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.mn.kurdcast.App
import com.mn.kurdcast.Prefs
import com.mn.kurdcast.R
import com.mn.kurdcast.common.Diag
import com.mn.kurdcast.common.Protocol
import com.mn.kurdcast.common.UrlUtil
import org.json.JSONObject
import org.videolan.libvlc.LibVLC
import org.videolan.libvlc.Media
import org.videolan.libvlc.MediaPlayer
import kotlin.math.abs

/**
 * "Listen on the phone": the phone plays the sound of the film that is on the TV, in step with the TV
 * (for headphones at night). The film on the TV is silenced while it runs.
 */
class ListenService : Service() {
    companion object {
        @Volatile var running = false; private set
        /** Called on the main thread with a short state text, or null when it stopped. */
        var onState: ((String?) -> Unit)? = null
        @Volatile var state = ""; private set

        fun start(ctx: Context) = ContextCompat.startForegroundService(ctx, Intent(ctx, ListenService::class.java))
        fun stop(ctx: Context) = ctx.startService(Intent(ctx, ListenService::class.java).setAction("stop"))
        fun setTvMuted(ctx: Context, on: Boolean) = ctx.startService(Intent(ctx, ListenService::class.java).setAction("tvmute").putExtra("on", on))
    }

    /** One way of playing the sound: ExoPlayer first, VLC when the phone cannot decode the audio (AC3, DTS…). */
    private interface Engine {
        val pos: Long
        val ready: Boolean
        var playing: Boolean
        fun seek(ms: Long)
        fun rate(r: Float)
        fun release()
    }

    private val h = Handler(Looper.getMainLooper())
    private lateinit var prefs: Prefs
    private var engine: Engine? = null
    private var info = JSONObject()
    private var url = ""
    private var misses = 0
    private var cooldownUntil = 0L
    private var usingVlc = false
    private var tvMuted = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        prefs = Prefs(this)
        TvClient.init(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            "stop" -> { finishListening(); return START_NOT_STICKY }
            "tvmute" -> { muteTv(intent.getBooleanExtra("on", true)); notifyState(state); return START_NOT_STICKY }
        }
        startForegroundNow()
        if (!running) {
            running = true
            TvClient.hold = true
            TvClient.connect()
            setState(getString(R.string.listen_connecting))
            begin()
        }
        return START_NOT_STICKY
    }

    private fun startForegroundNow() {
        ServiceCompat.startForeground(this, 3, notification(state.ifBlank { getString(R.string.listen_connecting) }),
            if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK else 0)
    }

    private fun notification(text: String) = NotificationCompat.Builder(this, App.CHANNEL)
        .setSmallIcon(R.drawable.ic_cast)
        .setContentTitle(getString(R.string.listen_title))
        .setContentText(text)
        .setOngoing(true)
        .setOnlyAlertOnce(true)
        .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
        .setContentIntent(PendingIntent.getActivity(this, 0, Intent(this, RemoteActivity::class.java), PendingIntent.FLAG_IMMUTABLE))
        .addAction(0, getString(if (tvMuted) R.string.listen_tv_sound_on else R.string.listen_tv_sound_off),
            PendingIntent.getService(this, 5, Intent(this, ListenService::class.java).setAction("tvmute").putExtra("on", !tvMuted),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        .addAction(0, getString(R.string.stop), PendingIntent.getService(this, 4, Intent(this, ListenService::class.java).setAction("stop"), PendingIntent.FLAG_IMMUTABLE))
        .build()

    private fun setState(s: String) { state = s; notifyState(s) }

    private fun notifyState(s: String) {
        try { androidx.core.app.NotificationManagerCompat.from(this).notify(3, notification(s)) } catch (e: SecurityException) { }
        onState?.invoke(s)
    }

    /** Asks the TV what is playing and starts the same film here. */
    private fun begin() {
        TvClient.cmd(JSONObject().put("a", "listen")) { r ->
            if (!running) return@cmd
            if (!r.optBoolean("ok")) {
                setState(getString(if (r.optString("err") == "screen") R.string.listen_no_film else R.string.err_offline))
                misses++
                if (misses > 40) finishListening() else h.postDelayed({ if (running) begin() }, 3000)
                return@cmd
            }
            misses = 0
            info = r
            url = r.optString("url")
            usingVlc = false
            load(r.optLong("pos"))
            if (prefs.listenMuteTv) muteTv(true)
            h.removeCallbacks(tick)
            h.postDelayed(tick, 1500)
        }
    }

    private fun headers(): Map<String, String> {
        val o = info.optJSONObject("headers") ?: return emptyMap()
        return o.keys().asSequence().associateWith { o.optString(it) }.filterValues { it.isNotBlank() }
    }

    private fun ua() = info.optString("ua").ifBlank { Protocol.DESKTOP_UA }

    private fun load(startMs: Long) {
        engine?.release()
        engine = null
        Diag.log("listen", (if (usingVlc) "vlc " else "exo ") + UrlUtil.host(url))
        engine = try { if (usingVlc) VlcEngine(startMs) else ExoEngine(startMs) } catch (e: Throwable) {
            Diag.log("listen", "engine failed: $e"); null
        }
        cooldownUntil = SystemClock.elapsedRealtime() + 2500
        setState(getString(R.string.listen_playing))
    }

    private fun failed(why: String) {
        Diag.log("listen", "error: $why")
        if (!usingVlc) { usingVlc = true; load(engine?.pos ?: info.optLong("pos")) }
        else setState(getString(R.string.listen_error, why))
    }

    /** Keeps the phone's sound in step with the TV picture. */
    private val tick = object : Runnable {
        override fun run() {
            if (!running) return
            val t0 = SystemClock.elapsedRealtime()
            TvClient.cmd(JSONObject().put("a", "pos")) { r -> if (running) sync(r, SystemClock.elapsedRealtime() - t0) }
            h.postDelayed(this, 1500)
        }
    }

    private fun sync(r: JSONObject, rtt: Long) {
        val e = engine ?: return
        if (!r.optBoolean("ok")) {
            if (r.optString("err") == "screen") { e.playing = false; setState(getString(R.string.listen_no_film)) }
            if (++misses > 40) finishListening() // two minutes without a film on the TV
            return
        }
        misses = 0
        if (r.optString("url") != url) { h.removeCallbacks(tick); begin(); return } // a new film on the TV
        val tvPlaying = r.optBoolean("playing")
        val speed = r.optDouble("speed", 1.0).toFloat()
        val target = r.optLong("pos") + (if (tvPlaying) (rtt / 2 * speed).toLong() else 0L) + prefs.listenOffset
        if (!tvPlaying) {
            e.playing = false
            if (abs(e.pos - target) > 400) e.seek(target)
            return
        }
        if (!e.playing) e.playing = true
        if (!e.ready || SystemClock.elapsedRealtime() < cooldownUntil) return
        val drift = e.pos - target
        when {
            abs(drift) > 2500 -> { e.seek(target + 400); e.rate(speed); cooldownUntil = SystemClock.elapsedRealtime() + 3000 }
            rtt > 500 -> {} // a slow answer is not exact enough for fine steps
            abs(drift) > 60 -> e.rate(speed * (1f - (drift / 2500f).coerceIn(-0.08f, 0.08f)))
            else -> e.rate(speed)
        }
    }

    private fun muteTv(on: Boolean) {
        tvMuted = on
        TvClient.cmd(JSONObject().put("a", "media").put("m", "mute").put("v", on))
    }

    private fun finishListening() {
        h.removeCallbacksAndMessages(null)
        if (running && tvMuted) muteTv(false)
        running = false
        engine?.release(); engine = null
        TvClient.hold = false
        state = ""
        onState?.invoke(null)
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        if (running) finishListening()
        super.onDestroy()
    }

    // ---------- engines ----------
    private inner class ExoEngine(startMs: Long) : Engine {
        private val p: ExoPlayer

        init {
            val http = DefaultHttpDataSource.Factory().setAllowCrossProtocolRedirects(true)
                .setConnectTimeoutMs(15000).setReadTimeoutMs(20000).setUserAgent(ua())
                .setDefaultRequestProperties(headers())
            p = ExoPlayer.Builder(this@ListenService)
                .setMediaSourceFactory(DefaultMediaSourceFactory(this@ListenService).setDataSourceFactory(http))
                .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(), true)
                .setWakeMode(C.WAKE_MODE_NETWORK)
                .build()
            p.trackSelectionParameters = p.trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, true).build()
            p.addListener(object : Player.Listener {
                override fun onPlayerError(error: PlaybackException) = failed(error.errorCodeName)
            })
            val b = MediaItem.Builder().setUri(Uri.parse(url))
            if (UrlUtil.mediaKind(url) == "HLS") b.setMimeType(MimeTypes.APPLICATION_M3U8)
            p.setMediaItem(b.build(), startMs.coerceAtLeast(0))
            p.prepare()
            p.playWhenReady = true
        }

        override val pos get() = p.currentPosition
        override val ready get() = p.playbackState == Player.STATE_READY
        override var playing: Boolean
            get() = p.playWhenReady
            set(v) { p.playWhenReady = v }
        override fun seek(ms: Long) = p.seekTo(ms.coerceAtLeast(0))
        override fun rate(r: Float) { if (abs(p.playbackParameters.speed - r) > 0.004f) p.playbackParameters = PlaybackParameters(r) }
        override fun release() = p.release()
    }

    private inner class VlcEngine(startMs: Long) : Engine {
        private val lib = LibVLC(this@ListenService, arrayListOf("--no-video", "--network-caching=1500", "--audio-time-stretch"))
        private val mp = MediaPlayer(lib)
        private var buffering = true

        init {
            mp.setEventListener { ev ->
                when (ev.type) {
                    MediaPlayer.Event.Buffering -> buffering = ev.buffering < 100f
                    MediaPlayer.Event.Playing -> buffering = false
                    MediaPlayer.Event.EncounteredError -> h.post { failed("VLC") }
                }
            }
            val m = Media(lib, Uri.parse(url))
            m.addOption(":no-video")
            m.addOption(":http-user-agent=" + ua())
            headers()["Referer"]?.let { m.addOption(":http-referrer=$it") }
            if (startMs > 0) m.addOption(":start-time=" + (startMs / 1000.0))
            mp.media = m
            m.release()
            mp.play()
        }

        override val pos get() = mp.time
        override val ready get() = !buffering && mp.isPlaying
        override var playing: Boolean
            get() = mp.isPlaying
            set(v) { if (v && !mp.isPlaying) mp.play() else if (!v && mp.isPlaying) mp.pause() }
        override fun seek(ms: Long) { mp.time = ms.coerceAtLeast(0) }
        override fun rate(r: Float) { if (abs(mp.rate - r) > 0.004f) mp.rate = r }
        override fun release() { mp.stop(); mp.release(); lib.release() }
    }
}
