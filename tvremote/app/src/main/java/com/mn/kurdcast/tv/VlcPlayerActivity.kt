package com.mn.kurdcast.tv

import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.ProgressBar
import android.widget.SeekBar
import android.widget.TextView
import com.mn.kurdcast.R
import com.mn.kurdcast.common.Diag
import com.mn.kurdcast.common.Protocol
import com.mn.kurdcast.common.UrlUtil
import org.videolan.libvlc.LibVLC
import org.videolan.libvlc.Media
import org.videolan.libvlc.MediaPlayer
import org.videolan.libvlc.util.VLCVideoLayout

/** VLC: plays nearly everything (DTS/AC3 sound, HEVC in software, AVI, odd MKVs, RTSP/RTMP). */
class VlcPlayerActivity : BasePlayerActivity() {
    override val engineName = "vlc"
    private var lib: LibVLC? = null
    private var mp: MediaPlayer? = null
    private lateinit var layout: VLCVideoLayout
    private lateinit var bar: View
    private lateinit var seek: SeekBar
    private lateinit var time: TextView
    private lateinit var spinner: ProgressBar
    @Volatile private var isBuffering = false
    @Volatile private var ended = false
    private var scale = 0
    private val scales = arrayOf(MediaPlayer.ScaleType.SURFACE_BEST_FIT, MediaPlayer.ScaleType.SURFACE_FIT_SCREEN, MediaPlayer.ScaleType.SURFACE_FILL)
    private val hideBar = Runnable { bar.visibility = View.GONE; info.visibility = View.GONE }
    private val update = object : Runnable {
        override fun run() {
            if (bar.visibility == View.VISIBLE) {
                val d = duration
                seek.max = (d / 1000).toInt().coerceAtLeast(1)
                seek.progress = (position / 1000).toInt()
                time.text = UrlUtil.formatTime(position) + " / " + UrlUtil.formatTime(d) + "   ·   VLC"
            }
            spinner.visibility = if (isBuffering && !ended) View.VISIBLE else View.GONE
            h.postDelayed(this, 500)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_player_vlc)
        layout = findViewById(R.id.vlc_layout)
        bar = findViewById(R.id.vlc_bar)
        seek = findViewById(R.id.vlc_seek)
        time = findViewById(R.id.vlc_time)
        spinner = findViewById(R.id.vlc_spinner)
        lib = LibVLC(this, arrayListOf("--network-caching=2000", "--http-reconnect", "--audio-time-stretch", "--avcodec-skiploopfilter=1", "--sub-text-scale=100"))
        mp = MediaPlayer(lib).also {
            it.attachViews(layout, null, true, false)
            it.setEventListener { e -> onEvent(e) }
        }
        setupCommon()
        h.post(update)
    }

    private fun onEvent(e: MediaPlayer.Event) {
        when (e.type) {
            MediaPlayer.Event.Buffering -> isBuffering = e.buffering < 100f
            MediaPlayer.Event.Playing -> { isBuffering = false; ended = false; TvHub.onChanged?.invoke() }
            MediaPlayer.Event.Paused -> TvHub.onChanged?.invoke()
            MediaPlayer.Event.EndReached -> { ended = true; onEnded() }
            MediaPlayer.Event.EncounteredError -> {
                lastError = "VLC"
                Diag.log("vlc", "error")
                failed(getString(R.string.player_error, "VLC"))
            }
        }
    }

    override fun engineStart(startMs: Long) {
        val p = mp ?: return
        ended = false
        lastError = ""
        val m = Media(lib, Uri.parse(url))
        m.addOption(":http-user-agent=" + item.optString("ua").ifBlank { Protocol.DESKTOP_UA })
        headers.optString("Referer").takeIf { it.isNotBlank() }?.let { m.addOption(":http-referrer=$it") }
        m.addOption(":network-caching=2000")
        item.optInt("quality").takeIf { it > 0 }?.let { m.addOption(":adaptive-maxheight=$it") }
        if (startMs > 0) m.addOption(":start-time=" + (startMs / 1000.0))
        m.setHWDecoderEnabled(true, false)
        p.media = m
        m.release()
        p.videoScale = scales[scale]
        p.play()
        if (muted) h.postDelayed({ muteFilm(true) }, 500) // VLC applies the volume once the audio output exists
    }

    override fun engineRelease() {
        mp?.let { it.stop(); it.detachViews(); it.release() }
        mp = null
        lib?.release(); lib = null
    }

    override val position get() = mp?.time ?: 0
    override val duration get() = mp?.length?.takeIf { it > 0 } ?: -1
    override var playing: Boolean
        get() = mp?.isPlaying ?: false
        set(v) {
            val p = mp ?: return
            if (v) { if (ended) { engineStart(0) } else p.play() } else if (p.isPlaying) p.pause()
        }
    override val buffering get() = isBuffering
    override val live get() = duration <= 0 && (mp?.isSeekable == false)
    override fun seekTo(ms: Long) { mp?.setTime(ms) }
    override var speed: Float
        get() = mp?.rate ?: 1f
        set(v) { mp?.rate = v }

    private fun cycleTrack(tracks: Array<MediaPlayer.TrackDescription>?, current: Int, set: (Int) -> Boolean): String {
        if (tracks == null || tracks.isEmpty()) return getString(R.string.player_one_track)
        val idx = tracks.indexOfFirst { it.id == current }
        val next = tracks[(idx + 1) % tracks.size]
        set(next.id)
        return next.name ?: "#${next.id}"
    }

    override fun cycleAudio(): String { val p = mp ?: return ""; return cycleTrack(p.audioTracks, p.audioTrack) { p.setAudioTrack(it) } }
    override fun cycleEmbeddedSub(): String {
        val p = mp ?: return ""
        val r = cycleTrack(p.spuTracks, p.spuTrack) { p.setSpuTrack(it) }
        return if (p.spuTrack == -1) getString(R.string.player_sub_off) else r
    }
    override fun audioName(): String { val p = mp ?: return ""; return p.audioTracks?.firstOrNull { it.id == p.audioTrack }?.name ?: "" }
    override fun embeddedSubName(): String { val p = mp ?: return ""; return if (p.spuTrack == -1) "" else p.spuTracks?.firstOrNull { it.id == p.spuTrack }?.name ?: "" }
    override fun cycleResize(): String {
        scale = (scale + 1) % scales.size
        mp?.videoScale = scales[scale]
        return getString(listOf(R.string.resize_fit, R.string.resize_zoom, R.string.resize_fill)[scale])
    }
    override fun embeddedSubDelay(ms: Long): Boolean = mp?.setSpuDelay(ms * 1000) ?: false
    /** Our bar has no buttons to move between, so keys always act directly. */
    override fun controlsVisible() = false
    override fun muteFilm(on: Boolean) { mp?.volume = if (on) 0 else 100 }
    override fun showControls() {
        bar.visibility = View.VISIBLE; info.visibility = View.VISIBLE
        h.removeCallbacks(hideBar); h.postDelayed(hideBar, 4000)
    }
    override fun hideControls() { h.removeCallbacks(hideBar); hideBar.run() }

    override fun onStop() { super.onStop(); mp?.let { if (it.isPlaying) it.pause() } }
}
