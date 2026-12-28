package com.mn.ipcamviewer.player

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.util.TypedValue
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import com.mn.ipcamviewer.App
import com.mn.ipcamviewer.R
import com.mn.ipcamviewer.net.RtspProbe
import com.mn.ipcamviewer.data.Camera
import com.mn.ipcamviewer.net.Http
import org.videolan.libvlc.Media
import org.videolan.libvlc.MediaPlayer
import org.videolan.libvlc.util.VLCVideoLayout
import java.io.File
import java.net.URI
import java.net.URLEncoder
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Shows one camera at its native resolution.
 * - RTSP / RTMP / HLS / HTTP MJPEG / HTTP video: libVLC (hardware H.264/H.265 decoding)
 * - HTTP JPEG snapshot cameras: polled as fast as the camera answers
 * Auto-reconnect, lossless recording (stream copy), PNG snapshots, motion detection, pinch zoom.
 */
class CameraView(context: Context) : FrameLayout(context) {

    enum class Status { IDLE, CONNECTING, LIVE, RECONNECTING, ERROR }

    interface Listener {
        fun onStateChanged(view: CameraView) {}
        fun onMessage(view: CameraView, text: String) {}
        fun onMotion(view: CameraView) {}
    }

    lateinit var camera: Camera
        private set
    var listener: Listener? = null
    var status = Status.IDLE
        private set
    var errorText = ""
        private set
    var videoWidth = 0
        private set
    var videoHeight = 0
        private set
    var fps = 0f
    /** measured data rate of the stream, kbit/s (0 = unknown) */
    var bitrateKbps = 0
        private set
    var codec = ""
        private set

    /** size/codec from the camera's SDP, used only when the player does not report them */
    fun setStreamInfoFallback(w: Int, h: Int, c: String) {
        if (videoWidth == 0 && w > 0) { videoWidth = w; videoHeight = h }
        if (codec.isEmpty()) codec = c
        updateOverlay()
    }
    var recording = false
        private set
    var motion = false
        private set
    var zoomEnabled = false
    var muted = true
        set(v) { field = v; player?.setVolume(if (v) 0 else 100) }
    var showOverlay = true
        set(v) { field = v; updateOverlay() }
    var selectedBorder = false
        set(v) { field = v; invalidate() }

    private val main = Handler(Looper.getMainLooper())
    private val io get() = RELEASER // shared pool: idle threads end by themselves
    private val content = FrameLayout(context)
    private val videoLayout = VLCVideoLayout(context)
    private val imageView = ImageView(context).apply { scaleType = ImageView.ScaleType.FIT_CENTER; visibility = GONE }
    private val nameLabel = label(Gravity.TOP or Gravity.START)
    private val infoLabel = label(Gravity.TOP or Gravity.END)
    private val recLabel = label(Gravity.BOTTOM or Gravity.START).apply { setTextColor(Color.rgb(255, 80, 80)); text = "● REC" }
    private val statusLabel = TextView(context).apply {
        setTextColor(0xFFDDE5F0.toInt()); gravity = Gravity.CENTER; setPadding(dp(12), dp(8), dp(12), dp(8))
        setBackgroundColor(Color.argb(150, 0, 0, 0)); setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        maxLines = 7; ellipsize = android.text.TextUtils.TruncateAt.END
    }
    private val spinner = ProgressBar(context)

    // ------------------------------------------------------------------ AI (people / vehicles / plates)
    private var aiBoxes: List<Pair<com.mn.ipcamviewer.ai.Box, String>> = emptyList()
    private val ai by lazy {
        com.mn.ipcamviewer.ai.AiWatcher(context, { camera.id }, { camera.name },
            { w, h -> if (status == Status.LIVE) grabFrame(w, h) else null }, { videoWidth to videoHeight },
            { b -> aiBoxes = b; invalidate() }, { camera.zones })
    }
    private val aiTick = object : Runnable {
        override fun run() {
            if (!running) return
            if (camera.aiEnabled && status == Status.LIVE) ai.tick()
            else if (aiBoxes.isNotEmpty()) { aiBoxes = emptyList(); invalidate() }
            main.postDelayed(this, 1000)
        }
    }
    private val aiPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val aiText = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFDDE5F0.toInt() }
    private val aiTextBg = Paint().apply { color = Color.argb(160, 0, 0, 0) }

    private var player: MediaPlayer? = null
    private var snapshotMode = false
    @Volatile private var running = false
    private var generation = 0
    private var backoffMs = 1000L
    private var lastProgress = 0L
    private var lastBitmap: Bitmap? = null
    private var autoRecording = false
    private var lastMotionAt = 0L
    private var prevGray: IntArray? = null
    private var pendingRecordName: String? = null
    private var media: Media? = null
    private var attemptStartedAt = 0L
    private var lastDecoded = -1
    private var lastRead = -1
    private var lastStatsAt = 0L
    private var failedAttempts = 0
    private var flipTransport = false
    /** hardware decoding gave no picture on this phone: decode in software (sticky for this view) */
    private var useSoftware = false
    /** libVLC statistics work: "live" is decided by really decoded pictures, not by events */
    private var statsWorking = false
    private var blackChecks = 0
    private var lastBlackCheck = 0L
    private var sdpAsked = false
    private var recordingStarted = false
    private var reconnectPending = false
    /** last libVLC statistics, kept for the diagnostics screen */
    @Volatile var lastStats: org.videolan.libvlc.interfaces.IMedia.Stats? = null
        private set
    /** black picture even with software decoding: explanation shown on the tile */
    private var blackNote = ""
    /** a real (not black) picture was seen since the player started */
    private var sawPicture = false
    private val diagLog = ArrayDeque<String>()
    /** the player's own error lines for this camera (from libVLC's log) and their meaning */
    var vlcLines: List<String> = emptyList()
        private set
    private var vlcWhy = ""
    /** the camera was asked once (RTSP DESCRIBE) why it refuses: asking again would count as more failed logins */
    private var rtspAsked = false
    /** what the camera itself answered (more exact than libVLC's generic "SETUP failed") */
    @Volatile private var cameraWhy = ""
    /** Hikvision: RTSP gave no picture, so the device's own picture endpoint (ISAPI) is shown instead */
    private var hikFallback = false
    private var hikTried = false
    private var snapshotUrl = ""
    /** Hikvision: the channel's settings as the device reports them (for the diagnostics) */
    var hikReport = ""
        private set
    /** user/password refused: no automatic retries (Hikvision locks the account after a few failures) */
    private var authBlocked = false
    var decoderInUse = ""
        private set
    var transportInUse = ""
        private set
    var attempts = 0
        private set

    /** one timestamped line in this camera's diagnostics log (kept small) */
    fun diag(msg: String) {
        val t = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.US).format(java.util.Date())
        synchronized(diagLog) {
            diagLog.addLast("$t  $msg")
            while (diagLog.size > 40) diagLog.removeFirst()
        }
    }
    fun diagLines(): List<String> = synchronized(diagLog) { diagLog.toList() }

    /** Grid tiles play the camera's smaller sub stream (if known); full screen always plays the main stream. */
    var preferSubStream = false
    val streamUrl: String
        get() {
            val c = com.mn.ipcamviewer.net.Endpoint.effective(camera)
            return (if (preferSubStream && c.subUrl.isNotEmpty() && !c.recordOnMotion && !c.aiEnabled) c.subUrl else c.url).trim()
        }

    companion object {
        /** libVLC stop()/release() can block for seconds on a dead stream: never run them on the UI thread. */
        private val RELEASER = Executors.newCachedThreadPool()

        /**
         * Connections still being closed, per camera / DVR address. A DVR or NVR accepts only a few streams
         * at a time: a new stream waits until the old ones of the same device are really closed.
         */
        private val closing = java.util.concurrent.ConcurrentHashMap<String, java.util.concurrent.atomic.AtomicInteger>()
        /** last stream start per device: starts are spread out so a DVR is not flooded with 16 requests at once */
        private val lastStart = HashMap<String, Long>()
        private const val START_GAP_MS = 350L
        private const val MAX_WAIT_FOR_CLOSE_MS = 6000L

        /** cameras whose login was refused, with those exact credentials (kept across views and screens) */
        private val refusedLogins: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()
        fun hostOf(url: String): String = runCatching { java.net.URI(url.trim()).host }.getOrNull() ?: ""
        private const val CONNECT_TIMEOUT_MS = 20_000L
        private const val FROZEN_TIMEOUT_MS = 12_000L
    }

    init {
        setBackgroundColor(Color.BLACK)
        setWillNotDraw(false)
        clipChildren = true
        content.addView(videoLayout, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        content.addView(imageView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(content, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(nameLabel, corner(Gravity.TOP or Gravity.START))
        addView(infoLabel, corner(Gravity.TOP or Gravity.END))
        addView(recLabel, corner(Gravity.BOTTOM or Gravity.START))
        addView(statusLabel, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.CENTER))
        addView(spinner, LayoutParams(dp(36), dp(36), Gravity.CENTER))
        // technical text (1920×1080 25 fps) must stay left-to-right in RTL languages
        infoLabel.textDirection = TEXT_DIRECTION_LTR
        recLabel.visibility = GONE
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun label(g: Int) = TextView(context).apply {
        setTextColor(0xFFDDE5F0.toInt()); setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
        setBackgroundColor(Color.argb(140, 0, 0, 0)); setPadding(dp(6), dp(2), dp(6), dp(2))
        gravity = g
    }

    private fun corner(g: Int) = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, g).apply { setMargins(dp(4), dp(4), dp(4), dp(4)) }

    fun bind(cam: Camera) {
        camera = cam
        nameLabel.text = cam.name
        updateOverlay()
    }

    // ------------------------------------------------------------------ lifecycle
    fun start() {
        if (running) return
        running = true
        backoffMs = 1000
        failedAttempts = 0
        flipTransport = false
        connect()
        main.postDelayed(watchdog, 1000)
        main.postDelayed(motionTick, 500)
        main.postDelayed(aiTick, 1500)
    }

    fun stop() {
        running = false
        reconnectPending = false
        generation++
        main.removeCallbacksAndMessages(null)
        if (aiBoxes.isNotEmpty()) { aiBoxes = emptyList(); invalidate() }
        if (recording) stopRecording()
        releasePlayer()
        setStatus(Status.IDLE)
    }

    fun release() {
        stop()
    }

    private fun loginKey() = "${camera.id}|${camera.username}|${camera.password.hashCode()}|$streamUrl"

    fun reconnect() {
        if (!running) return
        refusedLogins.remove(loginKey())
        authBlocked = false
        cameraWhy = ""
        rtspAsked = false
        hikFallback = false
        hikTried = false
        snapshotUrl = ""
        releasePlayer()
        connect()
    }

    private fun setStatus(s: Status, err: String = "") {
        status = s
        errorText = err
        main.post {
            updateOverlay()
            listener?.onStateChanged(this)
            if (::camera.isInitialized) com.mn.ipcamviewer.alert.Alerts.cameraState(
                context, camera.id, camera.name,
                live = s == Status.LIVE,
                down = s == Status.RECONNECTING || s == Status.ERROR,
                stopped = s == Status.IDLE,
            )
        }
    }

    private fun scheduleReconnect(reason: String) {
        if (!running || reconnectPending || authBlocked) return
        reconnectPending = true
        com.mn.ipcamviewer.net.Endpoint.forget(camera.id) // check again which address answers
        val gen = generation
        setStatus(Status.RECONNECTING, reason)
        main.postDelayed({
            if (running && gen == generation) {
                releasePlayer()
                connect()
            }
        }, backoffMs + kotlin.random.Random.nextLong(0, 1000)) // random part: cameras of one DVR do not all retry at once
        backoffMs = min(backoffMs * 2, 15000)
    }

    /** first decides between the inside and the outside address (when the camera has both) */
    private fun connect() {
        if (com.mn.ipcamviewer.net.Endpoint.stale(camera)) {
            val gen = ++generation
            setStatus(if (videoWidth == 0) Status.CONNECTING else Status.RECONNECTING, errorText)
            val cam = camera
            io.execute {
                val remote = com.mn.ipcamviewer.net.Endpoint.refresh(cam)
                main.post {
                    if (!running || gen != generation) return@post
                    diag(if (remote) "inside address does not answer: using the outside address ${cam.remoteHost}" else "inside address answers")
                    connectNow()
                }
            }
            return
        }
        connectNow()
    }

    private fun connectNow() {
        val gen = ++generation
        reconnectPending = false
        setStatus(if (videoWidth == 0) Status.CONNECTING else Status.RECONNECTING, errorText)
        attemptStartedAt = System.currentTimeMillis()
        val url = streamUrl
        if (url.isEmpty()) { setStatus(Status.ERROR, "no URL"); diag("no URL"); return }
        if (loginKey() in refusedLogins) {
            authBlocked = true
            setStatus(Status.ERROR, context.getString(R.string.vlc_auth) + "\n" + context.getString(R.string.auth_fix_hint))
            return
        }
        attempts++
        diag("connect #$attempts ${maskUrl(url)}")
        if (hikFallback && snapshotUrl.isNotEmpty()) { startSnapshotMode(gen); return }
        val low = url.lowercase()
        val isHttp = low.startsWith("http://") || low.startsWith("https://")
        val looksVideo = Regex("\\.(m3u8|ts|flv|mp4|mkv|mpd)(\\?|$)").containsMatchIn(low)
        if (isHttp && !looksVideo) {
            // find out if this is a single-JPEG camera (needs polling) or a stream (VLC handles it)
            io.execute {
                val type = try {
                    val r = Http.request(url, camera.username, camera.password, readBody = false, timeoutMs = 6000)
                    if (r.code == 401) "auth" else r.contentType.lowercase()
                } catch (e: Exception) { "error:${e.javaClass.simpleName}" }
                main.post {
                    if (!running || gen != generation) return@post
                    diag("HTTP check: ${if (type == "auth") "401 wrong user/password" else type}")
                    when {
                        type == "auth" -> setStatus(Status.ERROR, context.getString(R.string.auth_failed)).also { scheduleReconnect(errorText) }
                        type.startsWith("error:") -> scheduleReconnect(type.removePrefix("error:"))
                        type.startsWith("image/") -> startSnapshotMode(gen)
                        else -> startVlc(gen)
                    }
                }
            }
        } else {
            startWhenDeviceReady(gen, System.currentTimeMillis())
        }
    }

    /** Waits until earlier streams of the same device are closed, and keeps a small gap between starts. */
    private fun startWhenDeviceReady(gen: Int, since: Long) {
        if (!running || gen != generation) return
        val host = hostOf(streamUrl)
        val now = System.currentTimeMillis()
        if ((closing[host]?.get() ?: 0) > 0 && now - since < MAX_WAIT_FOR_CLOSE_MS) {
            main.postDelayed({ startWhenDeviceReady(gen, since) }, 200)
            return
        }
        val slot = maxOf(now, (lastStart[host] ?: 0L) + START_GAP_MS)
        lastStart[host] = slot
        attemptStartedAt = slot
        if (slot <= now) startVlc(gen)
        else main.postDelayed({ if (running && gen == generation) startVlc(gen) }, slot - now)
    }

    // ------------------------------------------------------------------ libVLC
    private fun vlcUrl(url: String = streamUrl): String {
        val low = url.lowercase()
        if (camera.username.isEmpty() || low.startsWith("rtsp") || url.contains('@')) return url
        // HTTP: credentials in the URL (VLC handles Basic and Digest)
        return try {
            val u = URI(url)
            val enc = { s: String -> URLEncoder.encode(s, "UTF-8").replace("+", "%20") }
            val auth = enc(camera.username) + if (camera.password.isNotEmpty()) ":" + enc(camera.password) else ""
            "${u.scheme}://$auth@${u.rawAuthority}${u.rawPath ?: ""}${u.rawQuery?.let { "?$it" } ?: ""}"
        } catch (e: Exception) { url }
    }

    private fun startVlc(gen: Int) {
        snapshotMode = false
        imageView.visibility = GONE
        videoLayout.visibility = VISIBLE
        val vlc = try { App.libVLC(context) } catch (e: Exception) {
            // the video library did not load: shown on the camera, the app stays open
            diag("libVLC failed: ${e.message}")
            setStatus(Status.ERROR, context.getString(R.string.vlc_failed) + "\n" + (App.vlcError ?: e.message ?: ""))
            return
        }
        val p = MediaPlayer(vlc)
        player = p
        p.attachViews(videoLayout, null, false, true) // TextureView: allows full-resolution snapshots and zoom
        p.videoScale = MediaPlayer.ScaleType.SURFACE_BEST_FIT
        p.setEventListener { e -> if (gen == generation) onVlcEvent(e) }
        decoderInUse = if (camera.hwDecoding && !useSoftware) "hardware (GPU)" else "software"
        val m = Media(vlc, Uri.parse(vlcUrl()))
        m.setHWDecoderEnabled(camera.hwDecoding && !useSoftware, false)
        // 1 s buffer: smooth playback over Wi-Fi without losing parts of big 4K key frames
        m.addOption(":network-caching=1000")
        if (streamUrl.lowercase().startsWith("rtsp")) {
            // some cameras only work over UDP (or only over TCP): after a failed attempt the other one is tried
            val tcp = (camera.transport == "tcp") != flipTransport
            if (tcp) m.addOption(":rtsp-tcp")
            transportInUse = if (tcp) "TCP" else "UDP"
            if (camera.username.isNotEmpty()) {
                m.addOption(":rtsp-user=${camera.username}")
                m.addOption(":rtsp-pwd=${camera.password}")
            }
            m.addOption(":rtsp-frame-buffer-size=8000000") // big I-frames of 4K/8MP cameras
        }
        p.media = m
        media = m // kept to read decoding statistics; released together with the player
        p.setVolume(if (muted) 0 else 100)
        lastDecoded = -1
        lastRead = -1
        statsWorking = false
        blackChecks = 0
        sawPicture = false
        blackNote = ""
        sdpAsked = false
        fps = 0f
        bitrateKbps = 0
        if (!streamUrl.lowercase().startsWith("rtsp")) transportInUse = "HTTP"
        diag("start player: decoder=$decoderInUse transport=$transportInUse")
        p.play()
        lastProgress = System.currentTimeMillis()
    }

    private fun markLive() {
        lastProgress = System.currentTimeMillis()
        if (status != Status.LIVE) {
            readTrackInfo()
            backoffMs = 1000
            failedAttempts = 0
            diag("pictures decoded: LIVE")
            vlcWhy = ""
            setStatus(Status.LIVE)
        }
    }

    private fun onVlcEvent(e: MediaPlayer.Event) {
        when (e.type) {
            MediaPlayer.Event.Playing -> diag("VLC: playing")
            MediaPlayer.Event.Vout -> diag("VLC: video outputs=${e.voutCount}")
            MediaPlayer.Event.EncounteredError -> diag("VLC: ERROR (stream could not be opened or decoded)")
            MediaPlayer.Event.EndReached -> diag("VLC: stream ended (camera closed the connection)")
        }
        when (e.type) {
            MediaPlayer.Event.Playing, MediaPlayer.Event.ESSelected -> readTrackInfo()
            // a video output exists = pictures are being shown
            // only when libVLC gives no statistics: events alone do not prove that pictures are shown
            MediaPlayer.Event.Vout -> if (e.voutCount > 0 && !statsWorking) markLive()
            MediaPlayer.Event.TimeChanged -> if (!statsWorking) markLive()
            MediaPlayer.Event.EncounteredError -> failAttempt(context.getString(R.string.cannot_open))
            MediaPlayer.Event.EndReached -> failAttempt(context.getString(R.string.stream_lost))
            MediaPlayer.Event.RecordChanged -> onRecordChanged(e.recording, e.recordPath)
        }
    }

    private fun readTrackInfo() {
        val p = player ?: return
        val t = p.currentVideoTrack
        if (t != null && t.width > 0) {
            videoWidth = t.width
            videoHeight = t.height
        } else {
            // hardware decoding often reports the size later, or only in the media's track list
            val m = media
            if (m != null) for (i in 0 until m.trackCount) {
                val mt = m.getTrack(i) as? org.videolan.libvlc.interfaces.IMedia.VideoTrack ?: continue
                if (mt.width > 0) { videoWidth = mt.width; videoHeight = mt.height; break }
            }
        }
        if (t == null) { main.post { updateOverlay() }; return }
        // the measured rate (watchdog) is more truthful than the declared one; use declared only until measured
        if (t.frameRateDen > 0 && fps == 0f) fps = t.frameRateNum.toFloat() / t.frameRateDen
        // libVLC names codecs like "H264 - MPEG-4 AVC (part 10)": keep the short name
        codec = (t.codec ?: "").uppercase().substringBefore(" - ").trim().let { if (it == "HEVC") "H265" else it }
        main.post { updateOverlay() }
    }

    /**
     * Every second: reads libVLC's decoding statistics. Decoded pictures = live (hides the spinner even
     * when VLC sends no events). No new pictures for too long = reconnect, so the view never spins forever.
     */
    private val watchdog = object : Runnable {
        override fun run() {
            if (!running) return
            val now = System.currentTimeMillis()
            if (!snapshotMode && player != null && !reconnectPending && !authBlocked) {
                media?.stats?.let { st ->
                    lastStats = st
                    val decoded = max(st.decodedVideo, st.displayedPictures)
                    if (decoded > 0) statsWorking = true
                    if (lastDecoded >= 0 && decoded > lastDecoded) markLive()
                    // real frame rate and data rate, measured over the last second
                    val dt = now - lastStatsAt
                    if (lastDecoded >= 0 && lastRead >= 0 && dt in 500..5000) {
                        val f = (decoded - lastDecoded) * 1000f / dt
                        if (f > 0) fps = if (fps > 0) fps * 0.5f + f * 0.5f else f
                        val b = ((bytesIn(st) - lastRead).toLong() * 8 / dt).toInt()
                        if (b > 0) bitrateKbps = if (bitrateKbps > 0) (bitrateKbps + b) / 2 else b
                        updateOverlay()
                    }
                    lastStatsAt = now
                    if (videoWidth == 0 || codec.isEmpty()) readTrackInfo()
                    lastDecoded = decoded
                    lastRead = bytesIn(st)
                }
                // a check of the picture must never close the app: an error is only logged
                if (status == Status.LIVE) runCatching { checkBlack(now) }.onFailure { Log.w("CameraView", "black check", it) }
                else if (status != Status.LIVE && now - attemptStartedAt > 8000 && errorText.isEmpty()) {
                    // still no picture: show the reason while waiting
                    errorText = diagnosis(); updateOverlay()
                }
                if (status == Status.LIVE && videoWidth == 0 && !sdpAsked && now - attemptStartedAt > 4000) askSdp()
                if (reconnectPending) { main.postDelayed(this, 1000); return }
                if (status == Status.LIVE && now - lastProgress > FROZEN_TIMEOUT_MS) {
                    failAttempt(context.getString(R.string.stream_lost))
                } else if (status != Status.LIVE && now - attemptStartedAt > CONNECT_TIMEOUT_MS) {
                    failAttempt(diagnosis())
                }
            }
            main.postDelayed(this, 1000)
        }
    }

    private fun failAttempt(reason: String) {
        if (authBlocked) return
        failedAttempts++
        diag("failed: $reason")
        readVlcReason()
        // alternate RTSP over TCP / UDP after a failed attempt, and every second failure hardware / software decoding
        if (streamUrl.lowercase().startsWith("rtsp")) flipTransport = !flipTransport
        if (camera.hwDecoding && failedAttempts % 2 == 0) useSoftware = !useSoftware
        // data arrives but is never decoded (encrypted / unsupported): Hikvision can still give pictures
        if (failedAttempts >= 4 && lastRead > 0 && lastDecoded <= 0) tryHikPicture()
        scheduleReconnect(vlcWhy.ifEmpty { reason })
    }

    /**
     * Pictures are decoded but the view stays pure black: on some phones the hardware decoder cannot draw
     * a stream (often H.265 / unusual sizes). Then the camera is played with software decoding.
     */
    private fun checkBlack(now: Long) {
        if (snapshotMode || now - lastBlackCheck < 3000) return
        lastBlackCheck = now
        val b = runCatching { exactFrame(32, 18) }.getOrNull() ?: return
        val px = IntArray(32 * 18)
        b.getPixels(px, 0, 32, 0, 0, 32, 18)
        val brightest = px.maxOf { c -> maxOf((c shr 16) and 0xff, (c shr 8) and 0xff, c and 0xff) }
        if (brightest > 10) {
            if (blackChecks != -1 || blackNote.isNotEmpty()) diag("picture OK (brightness $brightest)")
            blackChecks = -1; sawPicture = true
            if (blackNote.isNotEmpty()) { blackNote = ""; updateOverlay() }
            return
        }
        if (blackChecks < 0) blackChecks = 0
        blackChecks++
        if (blackChecks == 1) diag("picture is black (brightness $brightest), decoder=$decoderInUse")
        // only when no picture was ever shown: a camera that became dark (night) keeps its decoder
        if (camera.hwDecoding && !useSoftware && !sawPicture && blackChecks >= 4) {
            useSoftware = true
            blackChecks = 0
            diag("black with hardware decoding: switching to software")
            Log.w("CameraView", "${camera.name}: black picture with hardware decoding, switching to software")
            scheduleReconnect(context.getString(R.string.switching_software))
        } else if (blackChecks >= 3 && blackNote.isEmpty() && (!camera.hwDecoding || useSoftware || sawPicture)) {
            blackNote = diagnosis()
            diag("still black: $blackNote")
            updateOverlay()
            tryHikPicture()
        }
    }

    /**
     * Hikvision (camera, NVR or DVR): when the RTSP video stays black or cannot be decoded, read the
     * channel's settings over ISAPI (codec, H.265+, stream encryption) and show the device's own JPEG
     * pictures instead, so the channel is never just black.
     */
    private fun tryHikPicture() {
        if (hikTried) return
        val id = com.mn.ipcamviewer.net.Hikvision.channelId(streamUrl) ?: return
        hikTried = true
        val host = hostOf(streamUrl)
        val ports = listOf(camera.onvifPort, 80, 8080).filter { it > 0 }.distinct()
        val user = camera.username
        val pass = camera.password
        diag("Hikvision: asking the device (ISAPI) about channel $id")
        io.execute {
            var pic: String? = null
            var bmp: Bitmap? = null
            var report: com.mn.ipcamviewer.net.Hikvision.Report? = null
            for (port in ports) {
                val url = com.mn.ipcamviewer.net.Hikvision.pictureUrl(host, port, id)
                val r = runCatching { Http.request(url, user, pass, timeoutMs = 8000) }.getOrNull() ?: continue
                if (r.code == 401) break // wrong login: do not try more ports (lockout)
                val b = r.body?.takeIf { r.code in 200..299 }?.let { BitmapFactory.decodeByteArray(it, 0, it.size) } ?: continue
                pic = url; bmp = b
                report = runCatching { com.mn.ipcamviewer.net.Hikvision.streamReport(host, port, user, pass, id) }.getOrNull()
                break
            }
            main.post {
                if (!running) return@post
                report?.let { hikReport = it.text; it.text.lines().forEach { l -> diag("ISAPI $l") } }
                val p = pic
                val b = bmp
                if (p == null || b == null) { diag("Hikvision picture endpoint: not available"); return@post }
                val hints = buildList {
                    if (report?.encrypted == true) add(context.getString(R.string.hik_encrypted))
                    if (report?.smartCodec == true) add(context.getString(R.string.hik_smart_codec, report.codec))
                }
                if (brightness(b) <= 10) {
                    // the device itself gives a black picture: nothing wrong in the app or the stream
                    diag("Hikvision picture is black too")
                    blackNote = (listOf(context.getString(R.string.hik_device_black)) + hints).joinToString("\n")
                    updateOverlay()
                    return@post
                }
                diag("RTSP black but the device's picture is fine: showing ISAPI pictures")
                releasePlayer()
                val g = ++generation
                reconnectPending = false
                hikFallback = true
                snapshotUrl = p
                blackNote = ""
                startSnapshotMode(g)
                listener?.onMessage(this, (listOf(context.getString(R.string.hik_fallback)) + hints).joinToString("\n"))
            }
        }
    }

    private fun brightness(b: Bitmap): Int {
        val s = Bitmap.createScaledBitmap(b, 32, 18, true)
        val px = IntArray(32 * 18)
        s.getPixels(px, 0, 32, 0, 0, 32, 18)
        return px.maxOf { c -> maxOf((c shr 16) and 0xff, (c shr 8) and 0xff, c and 0xff) }
    }

    /** reads libVLC's error lines for this camera and shows their meaning on the tile */
    private fun readVlcReason() {
        val url = streamUrl
        val askCamera = !rtspAsked && url.lowercase().startsWith("rtsp")
        if (askCamera) rtspAsked = true
        val gen = generation
        io.execute {
            val lines = VlcLog.linesFor(url)
            var why = VlcLog.explain(context, lines, url)
            var refusedLogin = why == context.getString(R.string.vlc_auth)
            // libVLC does not log the camera's answer code: ask the camera itself, once
            if (askCamera && (why == null || why == context.getString(R.string.vlc_setup))) {
                val d = runCatching { RtspProbe.describe(url, camera.username, camera.password, 5000) }.getOrNull()
                val st = d?.status ?: -1
                if (st != -1) main.post { diag("camera answered RTSP $st") }
                when (st) {
                    401, 403 -> { why = context.getString(R.string.vlc_auth); refusedLogin = true }
                    404, 454 -> why = context.getString(R.string.vlc_not_found)
                    453, 503 -> why = context.getString(R.string.vlc_too_many)
                    -1, 200 -> {}
                    else -> why = context.getString(R.string.rtsp_answer, st.toString())
                }
                if (st != -1 && st != 200) cameraWhy = why ?: ""
            } else if (cameraWhy.isNotEmpty() && (why == null || why == context.getString(R.string.vlc_setup))) {
                why = cameraWhy
            }
            main.post {
                if (refusedLogin && running) {
                    // stop retrying: every retry with a wrong password brings a Hikvision lockout closer
                    authBlocked = true
                    refusedLogins.add(loginKey())
                    generation++
                    releasePlayer()
                    reconnectPending = false
                    vlcWhy = why ?: ""
                    diag("login refused: automatic retries stopped (use Reconnect after fixing the password)")
                    setStatus(Status.ERROR, context.getString(R.string.vlc_auth) + "\n" + context.getString(R.string.auth_fix_hint))
                    return@post
                }
                if (authBlocked) return@post
                if (gen != generation && status == Status.LIVE) return@post
                if (!running) return@post
                if (lines.isNotEmpty()) vlcLines = lines
                if (why != null) {
                    if (why != vlcWhy) diag("reason: $why")
                    vlcWhy = why
                    if (status != Status.LIVE) { errorText = why; updateOverlay() }
                }
            }
        }
    }

    /** bytes received: libVLC counts RTSP data only at the demuxer (its input counter stays 0) */
    private fun bytesIn(st: org.videolan.libvlc.interfaces.IMedia.Stats) = max(st.readBytes, st.demuxReadBytes)

    /** The most likely reason why no picture is shown, from libVLC's counters (in the user's language). */
    fun diagnosis(): String {
        val st = lastStats
        val read = st?.let { bytesIn(it) } ?: 0
        val decoded = st?.let { max(it.decodedVideo, it.displayedPictures) } ?: 0
        val shown = st?.displayedPictures ?: 0
        val corrupted = st?.demuxCorrupted ?: 0
        val kb = read / 1024
        return when {
            status == Status.LIVE && blackChecks > 0 && sawPicture -> context.getString(R.string.diag_became_dark)
            status == Status.LIVE && blackChecks > 0 -> context.getString(R.string.diag_black_picture, decoderInUse)
            read <= 0 -> vlcWhy.ifEmpty { context.getString(R.string.diag_no_data) }
            decoded <= 0 && corrupted > 0 -> context.getString(R.string.diag_corrupt, kb, corrupted)
            decoded <= 0 -> context.getString(R.string.diag_not_decoded, kb, codec.ifEmpty { "?" })
            shown <= 0 -> context.getString(R.string.diag_not_displayed, decoded, decoderInUse)
            else -> context.getString(R.string.diag_stalled)
        }
    }

    /** full report for the diagnostics screen (password hidden) */
    fun diagnosticsReport(): String = buildString {
        val st = lastStats
        appendLine("${camera.name}")
        appendLine("URL: ${maskUrl(streamUrl)}")
        appendLine("Status: $status ${errorText.take(200)}")
        appendLine("Diagnosis: ${diagnosis()}")
        appendLine("Video: ${if (videoWidth > 0) "${videoWidth}x$videoHeight" else "?"} ${codec.ifEmpty { "?" }} ${"%.1f".format(java.util.Locale.US, fps)} fps ${bitrateKbps} kbps")
        appendLine("Decoder: $decoderInUse (HW allowed in settings: ${camera.hwDecoding}), transport: $transportInUse, attempts: $attempts")
        if (st != null) appendLine("Stats: read=${st.readBytes}B demux=${st.demuxReadBytes}B corrupted=${st.demuxCorrupted} discontinuity=${st.demuxDiscontinuity} decoded=${st.decodedVideo} displayed=${st.displayedPictures} lost=${st.lostPictures}")
        else appendLine("Stats: none")
        appendLine("Device: ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}, Android ${android.os.Build.VERSION.RELEASE}")
        appendLine()
        appendLine("--- log ---")
        diagLines().forEach { appendLine(it) }
        if (hikReport.isNotEmpty()) {
            appendLine()
            appendLine("--- Hikvision (ISAPI) ---")
            appendLine(hikReport)
            if (hikFallback) appendLine("showing: ${maskUrl(snapshotUrl)}")
        }
        if (vlcLines.isNotEmpty()) {
            appendLine()
            appendLine("--- VLC (this camera) ---")
            vlcLines.forEach { appendLine(it) }
        }
    }

    private fun maskUrl(u: String): String = com.mn.ipcamviewer.net.NetLog.mask(u.replace(Regex("(://[^:/@]+):[^@/]*@"), "$1:***@"))

    /** the player did not report the picture size: read it from the camera's stream description (SDP) */
    private fun askSdp() {
        sdpAsked = true
        val url = streamUrl
        if (!url.lowercase().startsWith("rtsp")) return
        val gen = generation
        io.execute {
            val info = runCatching { RtspProbe.check(url, camera.username, camera.password) }.getOrNull()
            if (info != null && info.width > 0) main.post { if (gen == generation) setStreamInfoFallback(info.width, info.height, info.codec) }
        }
    }

    private fun releasePlayer() {
        val p = player ?: return
        val m = media
        player = null
        media = null
        val hadRecording = recordingStarted
        recordingStarted = false
        p.setEventListener(null)
        try { p.detachViews() } catch (_: Throwable) {}
        val host = hostOf(streamUrl)
        val counter = closing.getOrPut(host) { java.util.concurrent.atomic.AtomicInteger() }
        counter.incrementAndGet()
        RELEASER.execute {
            try { p.stop() } catch (_: Throwable) {}
            try { p.release() } catch (_: Throwable) {}
            try { m?.release() } catch (_: Throwable) {}
            counter.decrementAndGet()
            // the recording-finished event is not delivered any more: publish the file here
            if (hadRecording) main.post { publishRecordings() }
        }
    }

    // ------------------------------------------------------------------ snapshot (JPEG) cameras
    private fun startSnapshotMode(gen: Int) {
        snapshotMode = true
        videoLayout.visibility = GONE
        imageView.visibility = VISIBLE
        codec = if (hikFallback) "JPEG (ISAPI)" else "JPEG"
        io.execute {
            var frames = 0
            var t0 = System.currentTimeMillis()
            var fails = 0
            while (running && gen == generation) {
                val started = System.currentTimeMillis()
                val bmp = try {
                    Http.request(snapshotUrl.ifEmpty { streamUrl }, camera.username, camera.password, timeoutMs = 8000).body
                        ?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
                } catch (e: Exception) { null }
                if (bmp == null) {
                    if (++fails >= 3) { main.post { if (gen == generation) scheduleReconnect(context.getString(R.string.stream_lost)) }; return@execute }
                    continue
                }
                fails = 0
                frames++
                val now = System.currentTimeMillis()
                if (now - t0 >= 1000) { fps = frames * 1000f / (now - t0); frames = 0; t0 = now }
                main.post {
                    if (gen != generation) return@post
                    lastBitmap = bmp
                    imageView.setImageBitmap(bmp)
                    videoWidth = bmp.width
                    videoHeight = bmp.height
                    lastProgress = now
                    if (status != Status.LIVE) { backoffMs = 1000; setStatus(Status.LIVE) } else updateOverlay()
                }
                val wait = 40 - (System.currentTimeMillis() - started)
                if (wait > 0) Thread.sleep(wait)
            }
        }
    }

    // ------------------------------------------------------------------ snapshot / record
    private fun textureView(v: View = videoLayout): TextureView? {
        if (v is TextureView) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) textureView(v.getChildAt(i))?.let { return it }
        return null
    }

    /**
     * The current frame at exactly [w]×[h] pixels (for brightness / motion checks). [grabFrame] keeps the
     * video's own shape, so its picture can be smaller than asked (e.g. 32×19 of a 5:3 camera, 30×18 of a 4:3 one):
     * reading w×h pixels from that crashed the app.
     */
    private fun exactFrame(w: Int, h: Int): Bitmap? {
        val b = grabFrame(w, h) ?: return null
        return if (b.width == w && b.height == h) b else Bitmap.createScaledBitmap(b, w, h, true)
    }

    /**
     * Current frame, in the video's own shape (never stretched). The player draws the video into the
     * on-screen picture with black bars around it, so only the video's area is cut out. [w] is the width
     * wanted: a smaller picture is made for the AI; asking for the full width gives every pixel the
     * screen has (the screen's picture can be smaller than the camera's).
     */
    fun grabFrame(w: Int = videoWidth, h: Int = videoHeight): Bitmap? {
        if (snapshotMode) return lastBitmap
        val tv = textureView() ?: return null
        if (!tv.isAvailable) return null
        val vw = videoWidth
        val vh = videoHeight
        if (vw <= 0 || vh <= 0 || tv.width <= 0 || tv.height <= 0) return if (w > 0 && h > 0) tv.getBitmap(w, h) else tv.bitmap
        // the player's picture has the shape of the video view, which can be the whole player area with
        // the video in the middle (black bars above and below in portrait)
        val aw = tv.width
        val ah = tv.height
        val areas = listOf(aw to ah)
        val big = FrameMath.fitRect(aw, ah, vw, vh)
        // read the picture only as big as needed: the video's part becomes about w pixels wide
        val scale = if (w > 0 && w < big[2]) w.toFloat() / big[2] else 1f
        val bw = maxOf(1, (aw * scale).toInt())
        val bh = maxOf(1, (ah * scale).toInt())
        val pic = tv.getBitmap(bw, bh) ?: return null
        for ((cw, ch) in areas) {
            val r = FrameMath.fitRect(cw, ch, vw, vh)
            val x = (r[0].toFloat() / cw * bw).toInt().coerceIn(0, bw - 1)
            val y = (r[1].toFloat() / ch * bh).toInt().coerceIn(0, bh - 1)
            val rw = (r[2].toFloat() / cw * bw).toInt().coerceIn(1, bw - x)
            val rh = (r[3].toFloat() / ch * bh).toInt().coerceIn(1, bh - y)
            if (rw >= bw - 2 && rh >= bh - 2) continue
            // cut out the video only where the parts around it really are black bars
            if (FrameMath.barsAreBlack(bw, bh, x, y, rw, rh) { px, py -> pic.getPixel(px, py) })
                return Bitmap.createBitmap(pic, x, y, rw, rh)
        }
        return pic
    }

    private val snapping = java.util.concurrent.atomic.AtomicBoolean(false)

    /**
     * Snapshot at the camera's real resolution, taken from the video itself (not the screen):
     * 1) one frame of the camera's main stream, decoded and saved as JPEG at full size;
     * 2) Hikvision cameras / NVRs / DVRs: the device's own picture;
     * 3) when both fail (e.g. a camera that allows one connection only): the frame on screen.
     */
    fun takeSnapshot() {
        if (!snapping.compareAndSet(false, true)) return
        val screen = grabFrame()
        val name = camera.name
        val mainUrl = camera.url.ifEmpty { streamUrl }
        val grabUrl = vlcUrl(mainUrl)
        val id = com.mn.ipcamviewer.net.Hikvision.channelId(mainUrl)
        val host = hostOf(mainUrl)
        val ports = listOf(camera.onvifPort, 80, 8080).filter { it > 0 }.distinct()
        val user = camera.username
        val pass = camera.password
        val tcp = if (transportInUse == "TCP" || transportInUse == "UDP") transportInUse == "TCP" else camera.transport == "tcp"
        val fromStream = !snapshotMode && mainUrl.isNotEmpty()
        if (screen == null && id == null && !fromStream) {
            snapping.set(false)
            listener?.onMessage(this, context.getString(R.string.no_frame)); return
        }
        if (fromStream) listener?.onMessage(this, context.getString(R.string.snapshot_taking))
        io.execute {
            try {
                // 1) straight from the camera's video
                var jpeg: ByteArray? = if (fromStream) StreamSnapshot.grab(context, grabUrl, user, pass, tcp) else null
                var size = jpeg?.let { jpegSize(it) }
                // 2) Hikvision: the device's own full-size picture
                if (jpeg == null && id != null && host.isNotEmpty() && !snapshotMode) for (port in ports) {
                    val r = runCatching { Http.request(com.mn.ipcamviewer.net.Hikvision.pictureUrl(host, port, id), user, pass, timeoutMs = 6000) }.getOrNull() ?: continue
                    if (r.code == 401) break // wrong login: do not try more ports (lockout)
                    val body = r.body?.takeIf { r.code in 200..299 && it.size > 100 && it[0] == 0xFF.toByte() && it[1] == 0xD8.toByte() } ?: continue
                    val s = jpegSize(body)
                    if (s != null && (screen == null || s.first * s.second > screen.width * screen.height)) { jpeg = body; size = s }
                    break
                }
                val msg = try {
                    when {
                        jpeg != null -> context.getString(R.string.snapshot_saved, MediaSaver.saveJpeg(context, jpeg, name)) +
                            (size?.let { " (${it.first}×${it.second})" } ?: "")
                        // 3) the picture on screen
                        screen != null -> context.getString(R.string.snapshot_saved, MediaSaver.saveSnapshot(context, screen, name)) +
                            " (${screen.width}×${screen.height}) · " + context.getString(R.string.snapshot_screen_only)
                        else -> context.getString(R.string.no_frame)
                    }
                } catch (e: Exception) { context.getString(R.string.error) + ": " + e.message }
                main.post { listener?.onMessage(this, msg) }
            } finally {
                snapping.set(false)
            }
        }
    }

    private fun jpegSize(b: ByteArray): Pair<Int, Int>? {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(b, 0, b.size, o)
        return if (o.outWidth > 0 && o.outHeight > 0) o.outWidth to o.outHeight else null
    }

    val canRecord get() = !snapshotMode && player != null && status == Status.LIVE

    fun startRecording(auto: Boolean = false): Boolean {
        val p = player ?: return false
        if (recording || snapshotMode) return false
        val dir = File(MediaSaver.recordingTempDir(context), camera.id).apply { mkdirs() }
        // libVLC copies the camera's own H.264/H.265 stream: no re-encoding, 100% original quality
        if (!p.record(dir.absolutePath)) {
            listener?.onMessage(this, context.getString(R.string.record_failed))
            return false
        }
        recording = true
        recordingStarted = true
        autoRecording = auto
        pendingRecordName = camera.name
        main.post { updateOverlay(); listener?.onStateChanged(this) }
        listener?.onMessage(this, context.getString(R.string.record_started))
        return true
    }

    fun stopRecording() {
        if (!recording) return
        player?.record(null)
        recording = false
        autoRecording = false
        main.post { updateOverlay(); listener?.onStateChanged(this) }
    }

    private fun onRecordChanged(isRecording: Boolean, path: String?) {
        if (isRecording) return
        publishRecordings()
    }

    /** Moves finished recordings of this camera into the gallery (also after the player was closed). */
    private fun publishRecordings() {
        val appCtx = context.applicationContext
        val dir = File(MediaSaver.recordingTempDir(appCtx), camera.id)
        val name = pendingRecordName ?: camera.name
        val l = listener
        RELEASER.execute {
            val msgs = synchronized(MediaSaver) {
                (dir.listFiles() ?: emptyArray()).filter { it.isFile }.map { f ->
                    try {
                        if (f.length() > 0) appCtx.getString(R.string.record_saved, MediaSaver.publishRecording(appCtx, f, name))
                        else { f.delete(); appCtx.getString(R.string.record_failed) }
                    } catch (e: Exception) { appCtx.getString(R.string.error) + ": " + e.message }
                }
            }
            if (l != null) main.post { msgs.forEach { l.onMessage(this, it) } }
        }
    }

    // ------------------------------------------------------------------ motion detection
    private val motionTick = object : Runnable {
        override fun run() {
            if (!running) return
            if (camera.motionEnabled && status == Status.LIVE) runCatching { checkMotion() }.onFailure { Log.w("CameraView", "motion check", it) }
            else if (motion || prevGray != null) { motion = false; prevGray = null; invalidate() }
            if (autoRecording && System.currentTimeMillis() - lastMotionAt > 10_000) stopRecording()
            main.postDelayed(this, 400)
        }
    }

    private fun checkMotion() {
        val small = (if (snapshotMode) lastBitmap?.let { Bitmap.createScaledBitmap(it, 64, 36, true) } else exactFrame(64, 36)) ?: return
        val px = IntArray(64 * 36)
        small.getPixels(px, 0, 64, 0, 0, 64, 36)
        val gray = IntArray(px.size) { val c = px[it]; ((c shr 16 and 0xff) * 3 + (c shr 8 and 0xff) * 6 + (c and 0xff)) / 10 }
        val prev = prevGray
        prevGray = gray
        if (prev == null) return
        var changed = 0
        for (i in gray.indices) if (abs(gray[i] - prev[i]) > 25) changed++
        val s = camera.motionSensitivity.coerceIn(1, 100)
        val threshold = 0.002 + 0.08 * ((100 - s) / 99.0).let { it * it }
        val moving = changed.toDouble() / gray.size >= threshold
        val now = System.currentTimeMillis()
        if (moving) {
            if (!motion) listener?.onMotion(this)
            lastMotionAt = now
            if (camera.recordOnMotion && !recording) startRecording(auto = true)
        }
        val newMotion = moving || now - lastMotionAt < 1500
        if (newMotion != motion) { motion = newMotion; invalidate() }
    }

    // ------------------------------------------------------------------ overlay & border
    private fun updateOverlay() {
        if (!::camera.isInitialized) return
        nameLabel.text = camera.name
        nameLabel.visibility = if (showOverlay) VISIBLE else GONE
        val info = buildString {
            if (videoWidth > 0) append("${videoWidth}×$videoHeight")
            if (fps > 0) append("  %.0f fps".format(java.util.Locale.US, fps))
            if (codec.isNotEmpty()) append("  $codec")
        }
        infoLabel.text = info
        infoLabel.visibility = if (showOverlay && info.isNotEmpty()) VISIBLE else GONE
        recLabel.visibility = if (recording) VISIBLE else GONE
        val waiting = status == Status.CONNECTING || status == Status.RECONNECTING
        spinner.visibility = if (waiting && errorText.isEmpty()) VISIBLE else GONE
        val showStatus = status == Status.ERROR || (status != Status.LIVE && errorText.isNotEmpty()) || (status == Status.LIVE && blackNote.isNotEmpty())
        statusLabel.visibility = if (showStatus) VISIBLE else GONE
        statusLabel.text = when (status) {
            Status.LIVE -> blackNote
            Status.CONNECTING -> errorText
            Status.ERROR -> context.getString(R.string.error) + if (errorText.isNotEmpty()) "\n$errorText" else ""
            Status.RECONNECTING -> context.getString(R.string.reconnecting) + if (errorText.isNotEmpty()) "\n$errorText" else ""
            else -> ""
        }
    }

    /** AI boxes over the picture: the video is fitted in the view keeping its aspect, then zoomed/panned */
    private fun drawAiBoxes(canvas: Canvas) {
        if (aiBoxes.isEmpty() || videoWidth <= 0 || videoHeight <= 0 || width == 0) return
        val va = videoWidth.toFloat() / videoHeight
        val fw: Float
        val fh: Float
        if (width.toFloat() / height > va) { fh = height.toFloat(); fw = fh * va } else { fw = width.toFloat(); fh = fw / va }
        val cx = width / 2f
        val cy = height / 2f
        fun x(v: Float) = cx + ((cx - fw / 2 + v * fw) - cx) * zoom + content.translationX
        fun y(v: Float) = cy + ((cy - fh / 2 + v * fh) - cy) * zoom + content.translationY
        val d = resources.displayMetrics.density
        aiPaint.strokeWidth = 2 * d
        aiText.textSize = 11 * d
        for ((b, label) in aiBoxes) {
            aiPaint.color = if (label.startsWith("person")) Color.rgb(255, 200, 0) else Color.rgb(0, 220, 255)
            val r = RectF(x(b.l), y(b.t), x(b.r), y(b.b))
            canvas.drawRect(r, aiPaint)
            val tw = aiText.measureText(label) + 8 * d
            val th = aiText.textSize + 4 * d
            val ty = if (r.top - th >= 0) r.top - th else r.top
            canvas.drawRect(r.left, ty, r.left + tw, ty + th, aiTextBg)
            canvas.drawText(label, r.left + 4 * d, ty + aiText.textSize, aiText)
        }
    }

    private val borderPaint = Paint().apply { style = Paint.Style.STROKE; strokeWidth = 3 * resources.displayMetrics.density }

    override fun dispatchDraw(canvas: Canvas) {
        super.dispatchDraw(canvas)
        drawAiBoxes(canvas)
        val color = when {
            motion && camera.motionEnabled -> Color.rgb(255, 50, 50)
            selectedBorder -> Color.rgb(0, 200, 240)
            else -> return
        }
        borderPaint.color = color
        val h = borderPaint.strokeWidth / 2
        canvas.drawRect(RectF(h, h, width - h, height - h), borderPaint)
    }

    // ------------------------------------------------------------------ pinch zoom & pan
    private var zoom = 1f
    private val scaleDetector = ScaleGestureDetector(context, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScale(d: ScaleGestureDetector): Boolean {
            val newZoom = (zoom * d.scaleFactor).coerceIn(1f, 10f)
            val f = newZoom / zoom
            // keep the point under the fingers fixed
            content.translationX = (content.translationX - (d.focusX - width / 2f)) * f + (d.focusX - width / 2f)
            content.translationY = (content.translationY - (d.focusY - height / 2f)) * f + (d.focusY - height / 2f)
            zoom = newZoom
            applyZoom()
            return true
        }
    })
    private val gestureDetector = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
        override fun onScroll(e1: MotionEvent?, e2: MotionEvent, dx: Float, dy: Float): Boolean {
            if (zoom <= 1f) return false
            content.translationX -= dx
            content.translationY -= dy
            applyZoom()
            return true
        }

        override fun onSingleTapConfirmed(e: MotionEvent): Boolean = performClick()

        override fun onDoubleTap(e: MotionEvent): Boolean {
            if (zoom > 1f) resetZoom() else {
                zoom = 3f
                content.translationX = (width / 2f - e.x) * 2f
                content.translationY = (height / 2f - e.y) * 2f
                applyZoom()
            }
            return true
        }
    })

    private fun applyZoom() {
        content.scaleX = zoom
        content.scaleY = zoom
        val maxX = width * (zoom - 1) / 2
        val maxY = height * (zoom - 1) / 2
        content.translationX = content.translationX.coerceIn(-maxX, maxX)
        content.translationY = content.translationY.coerceIn(-maxY, maxY)
        infoLabel.text = infoLabel.text.toString().substringBefore("  🔍") + if (zoom > 1.01f) "  🔍%.1fx".format(zoom) else ""
    }

    fun resetZoom() {
        zoom = 1f
        content.translationX = 0f
        content.translationY = 0f
        applyZoom()
        updateOverlay()
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean = zoomEnabled

    override fun onTouchEvent(ev: MotionEvent): Boolean {
        if (!zoomEnabled) return super.onTouchEvent(ev)
        scaleDetector.onTouchEvent(ev)
        gestureDetector.onTouchEvent(ev)
        return true
    }

    override fun performClick(): Boolean = super.performClick()

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        player?.updateVideoSurfaces()
    }

}
