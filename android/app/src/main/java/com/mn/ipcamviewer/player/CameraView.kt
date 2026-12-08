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
        setTextColor(Color.WHITE); gravity = Gravity.CENTER; setPadding(dp(12), dp(8), dp(12), dp(8))
        setBackgroundColor(Color.argb(150, 0, 0, 0)); setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
    }
    private val spinner = ProgressBar(context)

    // ------------------------------------------------------------------ AI (people / vehicles / plates)
    private var aiBoxes: List<Pair<com.mn.ipcamviewer.ai.Box, String>> = emptyList()
    private val ai by lazy {
        com.mn.ipcamviewer.ai.AiWatcher(context, { camera.id }, { camera.name },
            { w, h -> if (status == Status.LIVE) grabFrame(w, h) else null }, { videoWidth to videoHeight },
            { b -> aiBoxes = b; invalidate() })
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
    private val aiText = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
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

    /** Grid tiles play the camera's smaller sub stream (if known); full screen always plays the main stream. */
    var preferSubStream = false
    private val streamUrl: String
        get() = (if (preferSubStream && camera.subUrl.isNotEmpty() && !camera.recordOnMotion && !camera.aiEnabled) camera.subUrl else camera.url).trim()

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
        setTextColor(Color.WHITE); setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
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

    fun reconnect() {
        if (!running) return
        releasePlayer()
        connect()
    }

    private fun setStatus(s: Status, err: String = "") {
        status = s
        errorText = err
        main.post {
            updateOverlay()
            listener?.onStateChanged(this)
        }
    }

    private fun scheduleReconnect(reason: String) {
        if (!running || reconnectPending) return
        reconnectPending = true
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

    private fun connect() {
        val gen = ++generation
        reconnectPending = false
        setStatus(if (videoWidth == 0) Status.CONNECTING else Status.RECONNECTING, errorText)
        attemptStartedAt = System.currentTimeMillis()
        val url = streamUrl
        if (url.isEmpty()) { setStatus(Status.ERROR, "no URL"); return }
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
    private fun vlcUrl(): String {
        val url = streamUrl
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
        val vlc = App.libVLC(context)
        val p = MediaPlayer(vlc)
        player = p
        p.attachViews(videoLayout, null, false, true) // TextureView: allows full-resolution snapshots and zoom
        p.videoScale = MediaPlayer.ScaleType.SURFACE_BEST_FIT
        p.setEventListener { e -> if (gen == generation) onVlcEvent(e) }
        val m = Media(vlc, Uri.parse(vlcUrl()))
        m.setHWDecoderEnabled(camera.hwDecoding && !useSoftware, false)
        // 1 s buffer: smooth playback over Wi-Fi without losing parts of big 4K key frames
        m.addOption(":network-caching=1000")
        if (streamUrl.lowercase().startsWith("rtsp")) {
            // some cameras only work over UDP (or only over TCP): after a failed attempt the other one is tried
            val tcp = (camera.transport == "tcp") != flipTransport
            if (tcp) m.addOption(":rtsp-tcp")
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
        sdpAsked = false
        fps = 0f
        bitrateKbps = 0
        p.play()
        lastProgress = System.currentTimeMillis()
    }

    private fun markLive() {
        lastProgress = System.currentTimeMillis()
        if (status != Status.LIVE) {
            readTrackInfo()
            backoffMs = 1000
            failedAttempts = 0
            setStatus(Status.LIVE)
        }
    }

    private fun onVlcEvent(e: MediaPlayer.Event) {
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
            if (!snapshotMode && player != null && !reconnectPending) {
                media?.stats?.let { st ->
                    val decoded = max(st.decodedVideo, st.displayedPictures)
                    if (decoded > 0) statsWorking = true
                    if (lastDecoded >= 0 && decoded > lastDecoded) markLive()
                    // real frame rate and data rate, measured over the last second
                    val dt = now - lastStatsAt
                    if (lastDecoded >= 0 && lastRead >= 0 && dt in 500..5000) {
                        val f = (decoded - lastDecoded) * 1000f / dt
                        if (f > 0) fps = if (fps > 0) fps * 0.5f + f * 0.5f else f
                        val b = ((st.readBytes - lastRead).toLong() * 8 / dt).toInt()
                        if (b > 0) bitrateKbps = if (bitrateKbps > 0) (bitrateKbps + b) / 2 else b
                        updateOverlay()
                    }
                    lastStatsAt = now
                    if (videoWidth == 0 || codec.isEmpty()) readTrackInfo()
                    lastDecoded = decoded
                    lastRead = st.readBytes
                }
                if (status == Status.LIVE) checkBlack(now)
                if (status == Status.LIVE && videoWidth == 0 && !sdpAsked && now - attemptStartedAt > 4000) askSdp()
                if (reconnectPending) { main.postDelayed(this, 1000); return }
                if (status == Status.LIVE && now - lastProgress > FROZEN_TIMEOUT_MS) {
                    failAttempt(context.getString(R.string.stream_lost))
                } else if (status != Status.LIVE && now - attemptStartedAt > CONNECT_TIMEOUT_MS) {
                    failAttempt(context.getString(if (lastRead > 0) R.string.no_video_decoded else R.string.no_answer))
                }
            }
            main.postDelayed(this, 1000)
        }
    }

    private fun failAttempt(reason: String) {
        failedAttempts++
        // alternate RTSP over TCP / UDP after a failed attempt, and every second failure hardware / software decoding
        if (streamUrl.lowercase().startsWith("rtsp")) flipTransport = !flipTransport
        if (camera.hwDecoding && failedAttempts % 2 == 0) useSoftware = !useSoftware
        scheduleReconnect(reason)
    }

    /**
     * Pictures are decoded but the view stays pure black: on some phones the hardware decoder cannot draw
     * a stream (often H.265 / unusual sizes). Then the camera is played with software decoding.
     */
    private fun checkBlack(now: Long) {
        if (snapshotMode || useSoftware || !camera.hwDecoding || now - lastBlackCheck < 3000) return
        lastBlackCheck = now
        if (blackChecks < 0) return // a real picture was seen: stop checking
        val b = runCatching { grabFrame(32, 18) }.getOrNull() ?: return
        val px = IntArray(32 * 18)
        b.getPixels(px, 0, 32, 0, 0, 32, 18)
        val brightest = px.maxOf { c -> maxOf((c shr 16) and 0xff, (c shr 8) and 0xff, c and 0xff) }
        if (brightest > 10) { blackChecks = -1; return }
        if (++blackChecks >= 4) {
            useSoftware = true
            blackChecks = 0
            Log.w("CameraView", "${camera.name}: black picture with hardware decoding, switching to software")
            scheduleReconnect(context.getString(R.string.switching_software))
        }
    }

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
        codec = "JPEG"
        io.execute {
            var frames = 0
            var t0 = System.currentTimeMillis()
            var fails = 0
            while (running && gen == generation) {
                val started = System.currentTimeMillis()
                val bmp = try {
                    Http.request(streamUrl, camera.username, camera.password, timeoutMs = 8000).body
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

    /** Current frame at the camera's full resolution. */
    fun grabFrame(w: Int = videoWidth, h: Int = videoHeight): Bitmap? {
        if (snapshotMode) return lastBitmap
        val tv = textureView() ?: return null
        if (!tv.isAvailable) return null
        return if (w > 0 && h > 0) tv.getBitmap(w, h) else tv.bitmap
    }

    fun takeSnapshot() {
        val bmp = grabFrame()
        if (bmp == null) { listener?.onMessage(this, context.getString(R.string.no_frame)); return }
        val name = camera.name
        io.execute {
            val msg = try {
                context.getString(R.string.snapshot_saved, MediaSaver.saveSnapshot(context, bmp, name))
            } catch (e: Exception) { context.getString(R.string.error) + ": " + e.message }
            main.post { listener?.onMessage(this, msg) }
        }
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
            if (camera.motionEnabled && status == Status.LIVE) checkMotion()
            else if (motion || prevGray != null) { motion = false; prevGray = null; invalidate() }
            if (autoRecording && System.currentTimeMillis() - lastMotionAt > 10_000) stopRecording()
            main.postDelayed(this, 400)
        }
    }

    private fun checkMotion() {
        val small = (if (snapshotMode) lastBitmap?.let { Bitmap.createScaledBitmap(it, 64, 36, true) } else grabFrame(64, 36)) ?: return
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
            if (fps > 0) append("  %.0f fps".format(fps))
            if (codec.isNotEmpty()) append("  $codec")
        }
        infoLabel.text = info
        infoLabel.visibility = if (showOverlay && info.isNotEmpty()) VISIBLE else GONE
        recLabel.visibility = if (recording) VISIBLE else GONE
        spinner.visibility = if (status == Status.CONNECTING || status == Status.RECONNECTING) VISIBLE else GONE
        statusLabel.visibility = if (status == Status.ERROR || (status == Status.RECONNECTING && errorText.isNotEmpty())) VISIBLE else GONE
        statusLabel.text = when (status) {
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
            selectedBorder -> Color.rgb(60, 150, 255)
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
