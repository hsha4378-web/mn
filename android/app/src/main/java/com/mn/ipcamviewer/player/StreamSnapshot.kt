package com.mn.ipcamviewer.player

import android.content.Context
import android.net.Uri
import android.util.Log
import com.mn.ipcamviewer.App
import org.videolan.libvlc.Media
import org.videolan.libvlc.MediaPlayer
import java.io.File

/**
 * A picture straight from the camera's video, at the camera's own resolution (6 MP for a 6 MP camera).
 * The screen's picture is only as big as the phone's screen, so it is not used: a second, hidden
 * libVLC player opens the main stream, decodes it and writes the first frames as JPEG (quality 100)
 * into a file (checked with VLC 3: a 3072×2048 stream gives 3072×2048 pictures). No video is shown and no sound is played. Blocking: call off the UI thread.
 */
object StreamSnapshot {
    private const val TAG = "StreamSnapshot"

    /** JPEG bytes of one frame, or null when the stream gave no frame in [timeoutMs] */
    fun grab(ctx: Context, url: String, user: String, pass: String, tcp: Boolean, timeoutMs: Long = 15_000): ByteArray? {
        val dir = File(ctx.cacheDir, "snap").apply { mkdirs() }
        val out = File(dir, "frame_${System.nanoTime()}.jpgs")
        val vlc = App.libVLC(ctx)
        val p = MediaPlayer(vlc)
        val m = Media(vlc, Uri.parse(url))
        try {
            // frames are encoded by the CPU: hardware decoding would keep them inside the GPU
            m.setHWDecoderEnabled(false, false)
            m.addOption(":network-caching=500")
            m.addOption(":no-audio")
            m.addOption(":no-sout-audio")
            // libVLC's JPEG encoder (quality 100) + raw muxer: the file is the JPEG pictures one after another
            m.addOption(":sout=#transcode{vcodec=jpeg,venc=jpeg{quality=100},acodec=none}:std{access=file,mux=raw,dst=${out.absolutePath}}")
            if (url.lowercase().startsWith("rtsp")) {
                if (tcp) m.addOption(":rtsp-tcp")
                if (user.isNotEmpty()) {
                    m.addOption(":rtsp-user=$user")
                    m.addOption(":rtsp-pwd=$pass")
                }
                m.addOption(":rtsp-frame-buffer-size=8000000")
            }
            p.media = m
            p.play()
            val start = System.currentTimeMillis()
            var firstAt = 0L
            var best: ByteArray? = null
            while (System.currentTimeMillis() - start < timeoutMs) {
                Thread.sleep(150)
                val bytes = runCatching { out.readBytes() }.getOrNull() ?: continue
                val frames = jpegs(bytes)
                if (frames.isEmpty()) continue
                if (firstAt == 0L) firstAt = System.currentTimeMillis()
                best = frames.last()
                // the first frames after connecting can still be half drawn: take the 3rd one,
                // or the newest one a second after the first
                if (frames.size >= 3 || System.currentTimeMillis() - firstAt > 1000) break
            }
            return best
        } catch (e: Exception) {
            Log.w(TAG, "grab failed: ${e.javaClass.simpleName}")
            return null
        } finally {
            runCatching { p.stop() }
            runCatching { p.release() }
            runCatching { m.release() }
            out.delete()
        }
    }

    /** complete JPEG pictures in a file of JPEGs one after another (or multipart MJPEG); pure, unit tested */
    fun jpegs(b: ByteArray): List<ByteArray> {
        val res = ArrayList<ByteArray>()
        var i = 0
        while (i < b.size - 3) {
            if (b[i] == 0xFF.toByte() && b[i + 1] == 0xD8.toByte() && b[i + 2] == 0xFF.toByte()) {
                val end = jpegEnd(b, i)
                if (end < 0) break // still being written
                res += b.copyOfRange(i, end)
                i = end
            } else i++
        }
        return res
    }

    /** end (exclusive) of the JPEG that starts at [start], or -1 when it is not complete */
    private fun jpegEnd(b: ByteArray, start: Int): Int {
        fun u(k: Int) = b[k].toInt() and 0xFF
        var j = start + 2
        // header segments: FF xx + 2-byte length, until the picture data starts (SOS = FF DA)
        while (true) {
            if (j + 3 >= b.size) return -1
            if (u(j) != 0xFF) return -1
            val marker = u(j + 1)
            if (marker == 0xFF) { j++; continue } // fill byte
            if (marker == 0xD9) return j + 2
            val len = (u(j + 2) shl 8) or u(j + 3)
            j += 2 + len
            if (marker == 0xDA) break
        }
        // picture data: FF 00 is a data byte, FF D0..D7 are restart markers, anything else ends it
        while (j < b.size - 1) {
            if (u(j) == 0xFF) {
                val n = u(j + 1)
                if (n == 0xD9) return j + 2
                if (n == 0xFF) { j++; continue } // fill byte before a marker
                if (n != 0x00 && n !in 0xD0..0xD7) {
                    // a new segment (e.g. another scan of a progressive JPEG): skip its header
                    if (j + 3 >= b.size) return -1
                    j += 2 + ((u(j + 2) shl 8) or u(j + 3))
                    continue
                }
                j += 2
            } else j++
        }
        return -1
    }
}
