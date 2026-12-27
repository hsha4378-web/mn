package com.mn.kurdcast.phone

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.widget.Toast
import androidx.annotation.OptIn
import androidx.appcompat.app.AlertDialog
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.FrameDropEffect
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import com.mn.kurdcast.R
import com.mn.kurdcast.common.Diag
import com.mn.kurdcast.common.LiveMp4
import com.mn.kurdcast.common.Protocol
import com.mn.kurdcast.common.ShrinkPlan
import com.mn.kurdcast.common.UrlUtil
import com.mn.kurdcast.common.VideoInfo
import org.json.JSONObject
import java.io.File

/** Makes a lighter copy of a video of this phone, then sends it to the TV. One at a time, all calls on the main thread. */
@OptIn(UnstableApi::class)
object VideoShrink {
    enum class State { IDLE, WORKING, READY, ERROR }
    var state = State.IDLE; private set
    var pct = 0; private set
    val busy get() = state == State.WORKING
    /** The app's screen shows [text]. */
    var onChange: (() -> Unit)? = null

    private val h = Handler(Looper.getMainLooper())
    private var transformer: Transformer? = null
    private var started = 0L
    private var title = ""
    private var original = ""
    private var ready: File? = null
    private var part: File? = null
    private var live: LiveMp4? = null
    private var total = 0L
    /** The TV plays the copy already, while the rest is being made. */
    private var playing = false
    private var asking = false
    private var askAgain = 0L

    // ---------- choosing ----------
    /** Asks for the quality when a lighter one is possible, and sends. [original] sends the video as it is; [done] is called once the choice is made. */
    fun choose(act: androidx.appcompat.app.AppCompatActivity, uri: Uri, original: () -> Unit, done: () -> Unit) {
        val app = act.applicationContext
        TvClient.async {
            val v = look(app, uri)
            TvClient.ui {
                if (act.isFinishing || act.isDestroyed) return@ui
                val opts = v?.let { ShrinkPlan.options(it) }.orEmpty()
                if (v == null || opts.isEmpty()) { original(); return@ui }
                if (busy) { Toast.makeText(act, R.string.shrink_busy, Toast.LENGTH_LONG).show(); original(); return@ui }
                val best = ShrinkPlan.suggested(v)
                fun star(on: Boolean) = if (on) "  " + act.getString(R.string.q_best) else ""
                val names = listOf(act.getString(R.string.shrink_original, VideoList.qualityName(act, VideoInfo.tier(v.width, v.height)), VideoInfo.sizeText(v.size)) + star(best == null)) +
                    opts.map { "\u2066${it.lines}p\u2069 · " + act.getString(R.string.shrink_about, VideoInfo.sizeText(it.size)) + star(it === best) }
                AlertDialog.Builder(act).setTitle(R.string.shrink_title).setItems(names.toTypedArray()) { _, i ->
                    if (i == 0) original() else { start(app, uri, v, opts[i - 1]); done() }
                }.setOnCancelListener { done() }.show()
            }
        }
    }

    private fun look(ctx: Context, uri: Uri): ShrinkPlan.Video? {
        val r = MediaMetadataRetriever()
        return try {
            r.setDataSource(ctx, uri)
            fun n(k: Int) = r.extractMetadata(k)?.toLongOrNull() ?: 0
            val size = ctx.contentResolver.openFileDescriptor(uri, "r")?.use { it.statSize } ?: -1
            ShrinkPlan.Video(n(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH).toInt(), n(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT).toInt(),
                n(MediaMetadataRetriever.METADATA_KEY_DURATION), size).takeIf { size > 0 }
        } catch (e: Exception) { Diag.log("shrink", "look: $e"); null } finally { try { r.release() } catch (e: Exception) { } }
    }

    // ---------- working ----------
    private fun start(app: Context, uri: Uri, v: ShrinkPlan.Video, o: ShrinkPlan.Option) {
        val shared = FileServer.share(app, uri)
        if (shared == null) { Toast.makeText(app, R.string.err_no_wifi, Toast.LENGTH_LONG).show(); return }
        original = shared.first; title = shared.second.substringBeforeLast('.')
        val dir = File(app.externalCacheDir ?: app.cacheDir, "shrunk").apply { mkdirs() }
        val out = File(dir, Integer.toHexString((shared.second + v.size + "/" + v.durationMs).hashCode()) + "-${o.lines}.mp4")
        ready = out; total = v.durationMs; live = null; playing = false; asking = false; askAgain = 0
        if (out.exists() && out.length() > 0) { send(app); return } // made before
        val old = System.currentTimeMillis() - 24 * 3600_000L
        dir.listFiles()?.forEach { if (it.name.contains(".part") || it.lastModified() < old) it.delete() }
        if (dir.usableSpace < o.size + o.size / 4 + 200_000_000) { fail(app, R.string.shrink_space); return }

        val tmp = File(dir, out.name + ".part"); part = tmp
        // the picker's permission ends with its screen; our own server keeps the file open
        val source = "http://127.0.0.1:" + Protocol.FILE_PORT + "/" + shared.first.substringAfter("://").substringAfter('/')
        val item = EditedMediaItem.Builder(MediaItem.fromUri(source))
            .setEffects(Effects(emptyList(), listOf(FrameDropEffect.createDefaultFrameDropEffect(30f), Presentation.createForShortSide(o.lines)))).build()
        val film = Composition.Builder(EditedMediaItemSequence.Builder(item).build())
            .setHdrMode(Composition.HDR_MODE_TONE_MAP_HDR_TO_SDR_USING_OPEN_GL).build()
        val t = Transformer.Builder(app)
            .setVideoMimeType(MimeTypes.VIDEO_H264).setAudioMimeType(MimeTypes.AUDIO_AAC)
            .setEncoderFactory(DefaultEncoderFactory.Builder(app).setEnableFallback(true)
                .setRequestedVideoEncoderSettings(VideoEncoderSettings.Builder().setBitrate(o.videoBps).build()).build())
            .setMuxerFactory(LiveMuxer.Factory { m -> h.post { if (part === tmp) live = m } })
            .setMaxDelayBetweenMuxerSamplesMs(60_000)
            .addListener(object : Transformer.Listener {
                override fun onCompleted(c: Composition, r: ExportResult) {
                    Diag.log("shrink", "${o.lines}p done in ${(SystemClock.elapsedRealtime() - started) / 1000} s, ${tmp.length() / 1_000_000} MB")
                    transformer = null; part = null
                    // the finished list goes beside the film, for the next time
                    val list = live?.playlist()
                    try { if (list != null) side(out).writeText(list) } catch (e: Exception) { }
                    val kept = tmp.renameTo(out)
                    when {
                        playing -> set(app, State.IDLE)
                        asking -> { }           // its answer decides
                        kept -> send(app)
                        else -> fail(app, R.string.shrink_failed)
                    }
                }
                override fun onError(c: Composition, r: ExportResult, e: ExportException) {
                    Diag.log("shrink", "error ${e.errorCodeName}: ${e.cause}")
                    transformer = null
                    fail(app, R.string.shrink_failed)
                }
            }).build()
        transformer = t; pct = 0; started = SystemClock.elapsedRealtime()
        try { t.start(film, tmp.path) } catch (e: Exception) { Diag.log("shrink", "start: $e"); transformer = null; fail(app, R.string.shrink_failed); return }
        set(app, State.WORKING)
        h.postDelayed(object : Runnable {
            override fun run() {
                val x = transformer ?: return
                if (x !== t) return
                val p = ProgressHolder()
                if (x.getProgress(p) == Transformer.PROGRESS_STATE_AVAILABLE) pct = p.progress
                FileServer.keepAwake(app)
                val now = SystemClock.elapsedRealtime()
                val m = live
                if (m != null && !playing && !asking && now > askAgain && ShrinkPlan.canStart(m.readyMs, now - started, total)) begin(app, tmp, m)
                set(app, State.WORKING)
                h.postDelayed(this, 1500)
            }
        }, 1500)
    }

    private fun side(f: File) = File(f.path + ".m3u8")

    private fun open(url: String) = JSONObject().put("a", "open").put("url", url).put("title", title).put("mode", Protocol.MODE_PLAYER)

    /** The first minutes are ready: the TV begins, the rest is made meanwhile. */
    private fun begin(app: Context, f: File, m: LiveMp4) {
        val url = FileServer.shareParts(app, f) { m.playlist() } ?: return
        asking = true
        Diag.log("shrink", "TV begins with ${m.readyMs / 1000} s of ${total / 1000} s, after ${(SystemClock.elapsedRealtime() - started) / 1000} s")
        TvClient.cmd(open(url).put("total", total)) { a ->
            if (live !== m) return@cmd // stopped meanwhile
            asking = false
            playing = a.optBoolean("ok")
            if (playing) Toast.makeText(app, app.getString(R.string.file_playing, title), Toast.LENGTH_LONG).show()
            else askAgain = SystemClock.elapsedRealtime() + 20_000
            if (transformer != null) set(app, State.WORKING) else if (busy) { if (playing) set(app, State.IDLE) else send(app) }
        }
    }

    private fun send(app: Context) {
        val f = ready ?: return
        val list = side(f)
        f.setLastModified(System.currentTimeMillis()); list.setLastModified(System.currentTimeMillis())
        val text = try { if (list.exists()) list.readText() else null } catch (e: Exception) { null }
        val r = if (text != null) FileServer.shareParts(app, f) { text } else FileServer.share(app, Uri.fromFile(f), "$title.mp4")?.first
        if (r == null) { set(app, State.READY); return }
        val sent = f
        TvClient.cmd(open(r)) { a ->
            if (transformer != null || ready !== sent) return@cmd // another one began
            val ok = a.optBoolean("ok")
            set(app, if (ok) State.IDLE else State.READY)
            Toast.makeText(app, if (ok) app.getString(R.string.file_playing, title) else app.getString(R.string.shrink_ready), Toast.LENGTH_LONG).show()
        }
    }

    private fun fail(app: Context, why: Int) {
        drop()
        set(app, State.ERROR)
        Toast.makeText(app, why, Toast.LENGTH_LONG).show()
    }

    /** The TV can still play what it was offered: the open file stays readable, and its list gets an end. */
    private fun drop() {
        live?.end(); live = null; asking = false; playing = false
        part?.delete(); part = null; ready = null
    }

    fun cancel(app: Context) {
        try { transformer?.cancel() } catch (e: Exception) { }
        transformer = null; drop()
        set(app, State.IDLE)
    }

    private fun set(app: Context, s: State) {
        state = s
        FileShareService.refresh(app)
        onChange?.invoke()
    }

    /** A line for the app and the notification, or null. */
    fun text(ctx: Context): String? = when (state) {
        State.IDLE -> null
        State.WORKING -> {
            val left = ShrinkPlan.left(SystemClock.elapsedRealtime() - started, pct)
            ctx.getString(if (playing) R.string.shrink_playing else R.string.shrink_working, pct) + if (left >= 0) " · " + ctx.getString(R.string.shrink_left, "\u2066" + UrlUtil.formatTime(left) + "\u2069") else ""
        }
        State.READY -> ctx.getString(R.string.shrink_ready)
        State.ERROR -> ctx.getString(R.string.shrink_error)
    }

    /** The line was tapped: stop the work, try to send again, or send the video as it is. */
    fun tapped(act: androidx.appcompat.app.AppCompatActivity) {
        val app = act.applicationContext
        when (state) {
            State.WORKING -> AlertDialog.Builder(act).setMessage(if (playing) R.string.shrink_cancel_playing else R.string.shrink_cancel).setPositiveButton(R.string.yes) { _, _ -> if (busy) cancel(app) }
                .setNegativeButton(R.string.cancel, null).show()
            State.READY -> send(app)
            State.ERROR -> {
                set(app, State.IDLE)
                if (original.isNotEmpty()) TvClient.cmd(JSONObject().put("a", "open").put("url", original).put("title", title).put("mode", Protocol.MODE_PLAYER)) { a ->
                    Toast.makeText(app, if (a.optBoolean("ok")) app.getString(R.string.file_playing, title) else app.getString(R.string.err_offline), Toast.LENGTH_LONG).show()
                }
            }
            State.IDLE -> { }
        }
    }
}
