package com.mn.notes.data

import android.content.Context
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import java.io.File
import java.util.UUID

/** Voice recordings, stored privately in the app like the photos. */
object Audio {
    fun dir(c: Context) = File(c.filesDir, "audio").apply { mkdirs() }
    fun file(c: Context, name: String) = File(dir(c), name)

    fun durationMs(c: Context, name: String): Long = try {
        MediaMetadataRetriever().run {
            setDataSource(file(c, name).path)
            val d = extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLong() ?: 0L
            release(); d
        }
    } catch (e: Exception) { 0L }

    fun format(ms: Long): String {
        val s = ms / 1000
        return String.format(java.util.Locale.US, "%d:%02d", s / 60, s % 60)
    }

    // ---------- recording ----------
    private var recorder: MediaRecorder? = null
    private var recording: String? = null
    var recordStart = 0L
        private set
    val isRecording get() = recorder != null

    /** Starts recording; returns false if the microphone could not be used. */
    fun start(c: Context): Boolean {
        stop(c)
        val name = UUID.randomUUID().toString() + ".m4a"
        val r = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(c) else @Suppress("DEPRECATION") MediaRecorder()
        return try {
            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setAudioEncodingBitRate(96_000)
            r.setAudioSamplingRate(44_100)
            r.setOutputFile(file(c, name).path)
            r.prepare()
            r.start()
            recorder = r; recording = name; recordStart = System.currentTimeMillis()
            true
        } catch (e: Exception) {
            r.release(); file(c, name).delete(); false
        }
    }

    /** Stops recording; returns the file name, or null if nothing usable was recorded. */
    fun stop(c: Context): String? {
        val r = recorder ?: return null
        val name = recording
        recorder = null; recording = null
        val ok = try { r.stop(); true } catch (e: Exception) { false }
        r.release()
        if (name == null) return null
        if (!ok || file(c, name).length() == 0L) { file(c, name).delete(); return null }
        return name
    }

    // ---------- playing ----------
    private var player: MediaPlayer? = null
    var playing: String? = null
        private set
    private var onChange: (() -> Unit)? = null

    fun toggle(c: Context, name: String, changed: () -> Unit) {
        val wasThis = playing == name
        stopPlaying()
        if (wasThis) return
        try {
            player = MediaPlayer().apply {
                setDataSource(file(c, name).path)
                setOnCompletionListener { stopPlaying() }
                prepare()
                start()
            }
            playing = name
            onChange = changed
            changed()
        } catch (e: Exception) { stopPlaying() }
    }

    fun position(): Int = try { player?.currentPosition ?: 0 } catch (e: Exception) { 0 }

    fun stopPlaying() {
        player?.let { runCatching { it.stop() }; it.release() }
        player = null
        playing = null
        val cb = onChange
        onChange = null
        cb?.invoke()
    }
}
