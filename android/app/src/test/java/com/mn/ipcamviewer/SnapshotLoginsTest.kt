package com.mn.ipcamviewer

import com.mn.ipcamviewer.data.Login
import com.mn.ipcamviewer.data.Logins
import com.mn.ipcamviewer.player.StreamSnapshot
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SnapshotLoginsTest {
    private fun bytes(vararg v: Int) = ByteArray(v.size) { v[it].toByte() }

    /** a small JPEG: a header table that contains FF D9, picture data with FF 00 and a restart marker */
    private val jpeg = bytes(
        0xFF, 0xD8,
        0xFF, 0xDB, 0x00, 0x06, 0x00, 0xFF, 0xD9, 0x01,
        0xFF, 0xDA, 0x00, 0x04, 0x01, 0x02,
        0x11, 0xFF, 0x00, 0x22, 0xFF, 0xD0, 0x33,
        0xFF, 0xD9,
    )

    @Test fun jpegsInMultipart() {
        val head = "--b\r\nContent-Type: image/jpeg\r\nContent-Length: 25\r\n\r\n".toByteArray()
        val all = head + jpeg + "\r\n".toByteArray() + head + jpeg + head + jpeg.copyOf(12)
        val found = StreamSnapshot.jpegs(all)
        assertEquals(2, found.size) // the third one is still being written
        assertArrayEquals(jpeg, found[0])
        assertArrayEquals(jpeg, found[1])
        assertTrue(StreamSnapshot.jpegs(ByteArray(0)).isEmpty())
    }

    @Test fun loginsKeepNewestFirstOnce() {
        var l = emptyList<Login>()
        l = Logins.add(l, Login("admin", "a1"))
        l = Logins.add(l, Login("user", "b2"))
        l = Logins.add(l, Login("admin", "a1"))
        assertEquals(listOf(Login("admin", "a1"), Login("user", "b2")), l)
        assertEquals(l, Logins.add(l, Login("", "")))
        assertEquals(l, Logins.parse(Logins.format(l)))
        assertTrue(Logins.parse("not json").isEmpty())
        assertTrue(Logins.parse(null).isEmpty())
        assertFalse(Login("admin", "secret").label().contains("secret"))
    }
}
