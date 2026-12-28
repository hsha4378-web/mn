package com.mn.ipcamviewer

import com.mn.ipcamviewer.diag.LogBook
import com.mn.ipcamviewer.net.NetLog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class LogBookTest {
    @Test fun readablePartsOfTombstone() {
        val b = byteArrayOf(1, 2) + "SIGSEGV".toByteArray() + byteArrayOf(0, 7) + "libvlc.so".toByteArray() + byteArrayOf(0) + "ab".toByteArray()
        assertEquals("SIGSEGV\nlibvlc.so\n", LogBook.readable(b))
    }

    @Test fun passwordsMasked() {
        val m = NetLog.mask("option :rtsp-pwd=Secret1 url rtsp://admin:Secret1@1.2.3.4/x user=a&password=Secret1&channel=1")
        assertFalse(m.contains("Secret1"))
    }
}
