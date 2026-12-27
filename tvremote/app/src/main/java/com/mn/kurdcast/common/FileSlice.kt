package com.mn.kurdcast.common

import java.io.IOException
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.channels.FileChannel

/** [length] bytes of an open file from [start]. Many can read the same channel at once; closing one leaves the channel open. */
class FileSlice(private val ch: FileChannel, private val start: Long, private val length: Long, private val onRead: () -> Unit = {}) : InputStream() {
    private var done = 0L
    @Volatile private var closed = false

    override fun read(): Int { val b = ByteArray(1); return if (read(b, 0, 1) < 0) -1 else b[0].toInt() and 0xff }

    override fun read(b: ByteArray, off: Int, len: Int): Int {
        if (closed) throw IOException("closed")
        if (len == 0) return 0
        if (done >= length) return -1
        val n = ch.read(ByteBuffer.wrap(b, off, minOf(len.toLong(), length - done).toInt()), start + done)
        if (n > 0) { done += n; onRead() }
        return n
    }

    override fun available(): Int = (length - done).coerceIn(0, Int.MAX_VALUE.toLong()).toInt()
    override fun close() { closed = true }
}
