package com.mn.ipcamviewer

import com.mn.ipcamviewer.update.UpdateInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UpdateInfoTest {
    private val text = """
        # IP camera viewer
        code 4
        version 2.2.0
        apk-arm64-v8a https://github.com/o/r/releases/download/ipcam-v2.2.0/ipcam-arm64-v8a.apk
        apk-armeabi-v7a https://github.com/o/r/releases/download/ipcam-v2.2.0/ipcam-armeabi-v7a.apk
        apk https://github.com/o/r/releases/download/ipcam-v2.2.0/ipcam-universal.apk
        apk-x86_64 http://evil.example/app.apk
        notes Cameras open faster
        notes Snapshots at full size
    """.trimIndent()

    @Test fun parse() {
        val u = UpdateInfo.parse(text)!!
        assertEquals(4, u.code)
        assertEquals("2.2.0", u.version)
        assertEquals("Cameras open faster\nSnapshots at full size", u.notes)
        assertEquals(setOf("arm64-v8a", "armeabi-v7a", ""), u.apks.keys) // http / other hosts refused
    }

    @Test fun apkForPhone() {
        val u = UpdateInfo.parse(text)!!
        assert(u.apkFor(listOf("arm64-v8a", "armeabi-v7a"))!!.endsWith("arm64-v8a.apk"))
        assert(u.apkFor(listOf("armeabi-v7a"))!!.endsWith("armeabi-v7a.apk"))
        assert(u.apkFor(listOf("x86_64"))!!.endsWith("universal.apk"))
    }

    @Test fun broken() {
        assertNull(UpdateInfo.parse(""))
        assertNull(UpdateInfo.parse("code x\nversion 1\napk https://github.com/a"))
        assertNull(UpdateInfo.parse("code 3\nversion 1"))
        assertNull(UpdateInfo.parse("<html>404</html>"))
    }
}
