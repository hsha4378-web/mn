package com.mn.kurdcast.tv

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import com.mn.kurdcast.R
import com.mn.kurdcast.common.Diag
import com.mn.kurdcast.common.Protocol
import com.mn.kurdcast.common.UrlUtil

/** ExoPlayer: HLS (m3u8), DASH, MP4, MKV, WebM… Hands over to VLC when the device cannot decode the file. */
@OptIn(UnstableApi::class)
class PlayerActivity : BasePlayerActivity() {
    override val engineName = "exo"
    private lateinit var view: PlayerView
    private var player: ExoPlayer? = null
    private var forceHls = false
    private var resize = 0
    private var audioChecked = false
    private val resizeModes = intArrayOf(AspectRatioFrameLayout.RESIZE_MODE_FIT, AspectRatioFrameLayout.RESIZE_MODE_ZOOM, AspectRatioFrameLayout.RESIZE_MODE_FILL)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_player)
        view = findViewById(R.id.player_view)
        view.setShowSubtitleButton(true)
        view.setControllerVisibilityListener(PlayerView.ControllerVisibilityListener { v -> info.visibility = v })
        setupCommon()
    }

    override fun engineStart(startMs: Long) {
        forceHls = false
        build(startMs)
        if (muted) muteFilm(true)
    }

    private fun build(startMs: Long) {
        player?.release()
        lastError = ""
        audioChecked = false
        val http = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(15000).setReadTimeoutMs(20000)
            .setUserAgent(item.optString("ua").ifBlank { Protocol.DESKTOP_UA })
        val map = HashMap<String, String>()
        headers.keys().forEach { k -> if (!k.equals("User-Agent", true)) map[k] = headers.optString(k) }
        http.setDefaultRequestProperties(map)
        // prefer the device's decoders, fall back to the software ones (old TV boxes)
        val renderers = DefaultRenderersFactory(this).setEnableDecoderFallback(true)
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER)
        val p = ExoPlayer.Builder(this, renderers)
            .setMediaSourceFactory(DefaultMediaSourceFactory(DefaultDataSource.Factory(this, http)))
            .setSeekBackIncrementMs(10_000).setSeekForwardIncrementMs(10_000)
            .build()
        // the quality chosen on the phone, from a stream that has several
        val lines = item.optInt("quality")
        if (lines > 0) p.trackSelectionParameters = p.trackSelectionParameters.buildUpon().setMaxVideoSize(Int.MAX_VALUE, lines).setMinVideoSize(0, lines - 8).build()
        player = p
        view.player = p
        view.resizeMode = resizeModes[resize]
        applyEngineSubStyle()
        val b = MediaItem.Builder().setUri(Uri.parse(url))
        if (forceHls) b.setMimeType(MimeTypes.APPLICATION_M3U8)
        else when (UrlUtil.mediaKind(url)) {
            "HLS" -> b.setMimeType(MimeTypes.APPLICATION_M3U8)
            "DASH" -> b.setMimeType(MimeTypes.APPLICATION_MPD)
        }
        p.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) = onError(error)
            override fun onPlaybackStateChanged(state: Int) { if (state == Player.STATE_ENDED) onEnded() }
            override fun onTracksChanged(tracks: Tracks) = checkTracks(tracks)
            override fun onIsPlayingChanged(isPlaying: Boolean) { TvHub.onChanged?.invoke() }
        })
        p.setMediaItem(b.build(), startMs.coerceAtLeast(0))
        p.prepare()
        p.playWhenReady = true
    }

    /** Sound (AC3/DTS/…) or picture (HEVC on old boxes) the device cannot play: VLC can. */
    private fun checkTracks(tracks: Tracks) {
        if (audioChecked || tracks.groups.isEmpty()) return
        audioChecked = true
        val audio = tracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO }
        val video = tracks.groups.filter { it.type == C.TRACK_TYPE_VIDEO }
        val noAudio = audio.isNotEmpty() && audio.none { g -> (0 until g.length).any { g.isTrackSupported(it) } }
        val noVideo = video.isNotEmpty() && video.none { g -> (0 until g.length).any { g.isTrackSupported(it) } }
        if ((noAudio || noVideo) && prefs.engine != "exo") {
            showOsd(getString(R.string.switch_vlc))
            switchEngine("vlc", if (noAudio) "audio codec" else "video codec")
        }
    }

    private fun onError(e: PlaybackException) {
        Diag.log("exo", "error ${e.errorCodeName}")
        val sourceProblem = e.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED ||
            e.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED
        if (sourceProblem && !forceHls && UrlUtil.mediaKind(url) != "HLS") {
            forceHls = true // links without an extension are often HLS
            build(0)
            return
        }
        val decoder = e.errorCode in listOf(
            PlaybackException.ERROR_CODE_DECODER_INIT_FAILED, PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED,
            PlaybackException.ERROR_CODE_DECODING_FAILED, PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
            PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES, PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED,
        )
        lastError = e.errorCodeName
        if ((decoder || sourceProblem) && prefs.engine != "exo") { switchEngine("vlc", e.errorCodeName); return }
        if (item.optString("mode") == Protocol.MODE_AUTO && (sourceProblem || e.errorCode == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS)) {
            // not a video: it is a web page
            startActivity(Intent(this, BrowserActivity::class.java).putExtra("url", url).putExtra("title", title))
            finish()
            return
        }
        failed(getString(R.string.player_error, e.errorCodeName))
    }

    override fun engineRelease() { player?.release(); player = null }
    override val position get() = player?.currentPosition ?: 0
    private val growing get() = item.optLong("total") > 0 && player?.isCurrentMediaItemDynamic == true
    override val ready get() = if (growing) ((player?.duration?.takeIf { it != C.TIME_UNSET } ?: 0) - 6000).coerceAtLeast(0) else -1
    override val duration get() = if (growing) item.optLong("total") else player?.duration?.takeIf { it != C.TIME_UNSET } ?: -1
    override var playing: Boolean
        get() = player?.let { it.playWhenReady && it.playbackState != Player.STATE_ENDED } ?: false
        set(v) { player?.let { if (v && it.playbackState == Player.STATE_ENDED) it.seekTo(0); it.playWhenReady = v } }
    override val buffering get() = player?.playbackState == Player.STATE_BUFFERING
    override val live get() = item.optLong("total") <= 0 && player?.isCurrentMediaItemLive ?: false
    override fun seekTo(ms: Long) { player?.seekTo(ms) }
    override var speed: Float
        get() = player?.playbackParameters?.speed ?: 1f
        set(v) { player?.setPlaybackSpeed(v) }

    private fun cycle(type: Int): String {
        val p = player ?: return ""
        val opts = ArrayList<Pair<Tracks.Group?, Int>>()
        for (g in p.currentTracks.groups) if (g.type == type) for (i in 0 until g.length) if (g.isTrackSupported(i)) opts.add(g to i)
        if (type == C.TRACK_TYPE_TEXT) opts.add(0, null to -1)
        if (opts.size <= 1 && type != C.TRACK_TYPE_TEXT) return getString(R.string.player_one_track)
        val off = p.trackSelectionParameters.disabledTrackTypes.contains(type)
        val cur = opts.indexOfFirst { (g, i) -> if (g == null) off || p.currentTracks.groups.none { it.type == type && it.isSelected } else !off && g.isTrackSelected(i) }
        val (g, i) = opts[(cur + 1) % opts.size]
        val b = p.trackSelectionParameters.buildUpon()
        if (g == null) { p.trackSelectionParameters = b.setTrackTypeDisabled(type, true).build(); return getString(R.string.player_sub_off) }
        p.trackSelectionParameters = b.setTrackTypeDisabled(type, false).setOverrideForType(TrackSelectionOverride(g.mediaTrackGroup, i)).build()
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

    override fun cycleAudio() = cycle(C.TRACK_TYPE_AUDIO)
    override fun cycleEmbeddedSub() = cycle(C.TRACK_TYPE_TEXT)
    override fun audioName() = trackName(C.TRACK_TYPE_AUDIO)
    override fun embeddedSubName() = trackName(C.TRACK_TYPE_TEXT)
    override fun cycleResize(): String {
        resize = (resize + 1) % resizeModes.size
        view.resizeMode = resizeModes[resize]
        return getString(listOf(R.string.resize_fit, R.string.resize_zoom, R.string.resize_fill)[resize])
    }
    override fun embeddedSubDelay(ms: Long) = false
    override fun controlsVisible() = view.isControllerFullyVisible
    override fun muteFilm(on: Boolean) { player?.volume = if (on) 0f else 1f }
    override fun showControls() = view.showController()
    override fun hideControls() = view.hideController()

    override fun applyEngineSubStyle() {
        val sv = view.subtitleView ?: return
        sv.setStyle(CaptionStyleCompat(prefs.subColor, if (prefs.subBg) 0x99000000.toInt() else 0, 0,
            if (prefs.subBg) CaptionStyleCompat.EDGE_TYPE_NONE else CaptionStyleCompat.EDGE_TYPE_OUTLINE, 0xFF000000.toInt(), null))
        sv.setFixedTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, prefs.subSize.toFloat())
    }
}
