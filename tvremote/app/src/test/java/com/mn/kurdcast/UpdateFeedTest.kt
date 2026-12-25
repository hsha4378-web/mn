package com.mn.kurdcast

import com.mn.kurdcast.common.UpdateFeed
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.io.IOException

class UpdateFeedTest {
    private val sha = "a".repeat(64)
    private fun feed(url: String = "https://x/a.apk", s: String = sha) = """{"ver":11,"name":"2.8","apks":{"armeabi-v7a":{"url":"$url","size":5,"sha256":"$s"},"arm64-v8a":{"url":"https://x/b.apk","size":6,"sha256":"$s"}}}"""

    @Test fun reads() {
        val f = UpdateFeed.parse(feed())!!
        assertEquals(11, f.ver); assertEquals("2.8", f.name)
        assertEquals("https://x/b.apk", f.pick(listOf("arm64-v8a", "armeabi-v7a"))!!.url)
        assertEquals("https://x/a.apk", f.pick(listOf("armeabi-v7a", "armeabi"))!!.url)
        assertNull(f.pick(listOf("mips")))
        assertEquals("https://h/u/k.apk", UpdateFeed.parse(feed("k.apk"), "https://h/u/")!!.pick(listOf("armeabi-v7a"))!!.url)
        assertNull(UpdateFeed.parse(feed("http://x/a.apk"))!!.pick(listOf("armeabi-v7a")))
        assertNull(f.pickPhone(listOf("arm64-v8a")))
        val both = UpdateFeed.parse(feed().dropLast(1) + ""","phone":{"arm64-v8a":{"url":"https://x/p.apk","size":6,"sha256":"$sha"}}}""")!!
        assertEquals("https://x/p.apk", both.pickPhone(listOf("arm64-v8a"))!!.url); assertEquals("https://x/b.apk", both.pick(listOf("arm64-v8a"))!!.url)
        for (bad in listOf("", "<html>", "{}", feed(s = "zz"))) assertNull(UpdateFeed.parse(bad))
    }

    @Test fun downloads() {
        val data = ByteArray(200_000) { (it * 7).toByte() }; var hits = 0
        val srv = object : fi.iki.elonen.NanoHTTPD("127.0.0.1", 0) {
            override fun serve(s: IHTTPSession): Response { hits++; return newFixedLengthResponse(Response.Status.OK, "application/zip", data.inputStream(), data.size.toLong()) }
        }
        srv.start()
        val dir = File.createTempFile("upd", "").also { it.delete() }
        try {
            val url = "http://127.0.0.1:${srv.listeningPort}/a.apk"
            val right = File.createTempFile("data", "").also { it.writeBytes(data) }.let { UpdateFeed.sha256(it) }
            val a = UpdateFeed.Apk(url, data.size.toLong(), right); var pct = 0
            assertArrayEquals(data, UpdateFeed.download(a, dir) { pct = it }.readBytes()); assertEquals(100, pct)
            UpdateFeed.download(a, dir); assertEquals(1, hits) // kept
            for (b in listOf(UpdateFeed.Apk(url, data.size.toLong(), sha), UpdateFeed.Apk(url, 100, right), UpdateFeed.Apk(url, 300_000, right)))
                try { UpdateFeed.download(b, File(dir, "x")); fail() } catch (e: IOException) { }
            assertEquals(0, File(dir, "x").listFiles()!!.size)
        } finally { srv.stop(); dir.deleteRecursively() }
    }
}
