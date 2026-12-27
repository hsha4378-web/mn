package com.mn.kurdcast

import com.mn.kurdcast.common.AdBlock
import com.mn.kurdcast.common.M3u
import com.mn.kurdcast.common.ShrinkPlan
import com.mn.kurdcast.common.ShrinkPlan.Video
import com.mn.kurdcast.common.Site
import com.mn.kurdcast.common.Subs
import com.mn.kurdcast.common.UrlUtil
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FeaturesTest {
    @Test fun nextEpisodeFromKeyword() {
        assertEquals("https://s.com/show/episode-6", UrlUtil.nextEpisode("https://s.com/show/episode-5"))
        assertEquals("https://s.com/x/ep09.mp4", UrlUtil.nextEpisode("https://s.com/x/ep08.mp4"))
        assertEquals("https://s.com/x/ep07.mp4", UrlUtil.nextEpisode("https://s.com/x/ep08.mp4", -1))
        assertEquals(12, UrlUtil.episodeNumber("https://s.com/drama-2024/episode-12/"))
    }

    @Test fun nextEpisodeFallsBackToLastNumber() {
        assertEquals("https://s.com/series/kurd/3", UrlUtil.nextEpisode("https://s.com/series/kurd/2"))
    }

    @Test fun parsesM3u() {
        val list = M3u.parse("#EXTM3U\n#EXTINF:-1 tvg-logo=\"http://l/a.png\" group-title=\"News\",Rudaw, HD\nhttp://x/rudaw.m3u8\n#EXTINF:-1,K24\nhttp://x/k24.m3u8\n")
        assertEquals(2, list.size)
        assertEquals("Rudaw, HD", list[0].name)
        assertEquals("News", list[0].group)
        assertEquals("http://l/a.png", list[0].logo)
        assertEquals("http://x/k24.m3u8", list[1].url)
    }

    @Test fun parsesSrtAndWindows1256() {
        val srt = "1\r\n00:00:01,000 --> 00:00:02,500\r\nسڵاو\r\n\r\n2\r\n00:00:03,000 --> 00:00:04,000\r\nLine <i>two</i>\r\n"
        val cues = Subs.parse(Subs.decode(srt.toByteArray()))
        assertEquals(2, cues.size)
        assertEquals(1000L, cues[0].start)
        assertEquals("سڵاو", Subs.at(cues, 1500))
        assertEquals("", Subs.at(cues, 2700))
        val arabic = "مرحبا".toByteArray(charset("windows-1256"))
        assertEquals("مرحبا", Subs.decode(arabic))
    }

    @Test fun parsesVtt() {
        val cues = Subs.parse("WEBVTT\n\n00:01.000 --> 00:02.000\nHi\n")
        assertEquals(1, cues.size)
        assertEquals(1000L, cues[0].start)
    }

    @Test fun adBlockMatchesParents() {
        assertTrue(AdBlock.isAd("https://a.b.doubleclick.net/x"))
        assertFalse(AdBlock.isAd("https://kurdcinama.com/film"))
        val set = AdBlock.parse("# c\n0.0.0.0 ads.example.com\n127.0.0.1 localhost\n0.0.0.0 t.co # x\n")
        assertTrue("ads.example.com" in set)
        assertFalse("localhost" in set)
    }

    @Test fun siteMatchesSubdomains() {
        val s = Site("k", "Kurd", "https://kurdcinama.com")
        assertTrue(s.matches("https://www.kurdcinama.com/movie/1"))
        assertTrue(s.matches("https://m.kurdcinama.com/"))
        assertFalse(s.matches("https://other.com/kurdcinama.com"))
        assertFalse(Site("x", "X", "").matches("https://a.com"))
        assertTrue(Site.isSearchPage("https://www.google.com/search?q=a"))
        assertNull(null)
    }
}

class NavGuardTest {
    private val sites = listOf(Site("a", "A", "https://kurdcinama.com"), Site("b", "B", "https://kurdsubtitle.net"))

    @Test fun baseDomains() {
        assertEquals("kurdcinama.com", com.mn.kurdcast.common.NavGuard.baseDomain("https://www.m.kurdcinama.com/x"))
        assertEquals("site.com.iq", com.mn.kurdcast.common.NavGuard.baseDomain("https://a.site.com.iq/"))
    }

    @Test fun keepsTheSiteAndStopsAds() {
        val g = com.mn.kurdcast.common.NavGuard
        assertTrue(g.allowTop("https://kurdcinama.com/film/1", "https://www.kurdcinama.com/film/2", false, sites))
        assertFalse(g.allowTop("https://kurdcinama.com/film/1", "https://win-prize.xyz/land", false, sites))
        assertTrue(g.allowTop("https://kurdcinama.com/film/1", "https://kurdsubtitle.net/x", false, sites))
        assertTrue(g.allowTop("https://www.google.com/search?q=x", "https://shafilm.example/", false, sites))
        assertTrue(g.allowTop("https://kurdcinama.com/", "https://cdn.other.com/", true, sites))
        assertFalse(g.allowTop("https://kurdcinama.com/", "https://doubleclick.net/x", true, sites))
        assertFalse(g.allowPopup("https://kurdcinama.com/film/1", "https://ads.example/pop", sites))
        assertTrue(g.allowPopup("https://kurdcinama.com/film/1", "https://kurdcinama.com/watch/1", sites))
    }

    @Test fun homePages() {
        val g = com.mn.kurdcast.common.NavGuard
        assertTrue(g.isHomePage("https://kurdcinama.com"))
        assertTrue(g.isHomePage("https://kurdcinama.com/?ref=1"))
        assertTrue(g.isHomePage("https://kurdcinama.com/index.php"))
        assertFalse(g.isHomePage("https://kurdcinama.com/movie/123"))
    }
}

class AssTest {
    @Test fun parsesAss() {
        val text = "[Script Info]\nTitle: x\n\n[Events]\nFormat: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text\n" +
            "Dialogue: 0,0:00:01.50,0:00:03.00,Default,,0,0,0,,{\\i1}Hello{\\i0}, world\\Nline two\n"
        val cues = Subs.parse(text)
        assertEquals(1, cues.size)
        assertEquals(1500L, cues[0].start)
        assertEquals("Hello, world\nline two", cues[0].text)
    }

    @Test fun homeNetworks() {
        val n = com.mn.kurdcast.common.Net
        assertEquals(listOf("192.168.0", "10.0.5"), n.prefixesOf(listOf("192.168.0.103", "10.0.5.2", "192.168.0.103")))
        assertTrue(n.isMobile("rmnet_data0") && n.isMobile("tun0")); assertFalse(n.isMobile("wlan0") || n.isMobile("swlan0") || n.isMobile("eth0"))
        java.net.ServerSocket(0, 1, java.net.InetAddress.getByName("127.0.0.1")).use { s -> n.factory.createSocket("127.0.0.1", s.localPort).use { assertTrue(it.isConnected) } }
    }

    @Test fun fileSlices() {
        val f = java.io.File.createTempFile("slice", ".bin"); val data = ByteArray(100_000) { (it * 31).toByte() }; f.writeBytes(data)
        java.io.FileInputStream(f).channel.use { ch ->
            val a = com.mn.kurdcast.common.FileSlice(ch, 0, 100_000); val b = com.mn.kurdcast.common.FileSlice(ch, 70_000, 500)
            val head = ByteArray(1000); assertEquals(1000, a.read(head, 0, 1000))
            assertArrayEquals(data.copyOfRange(70_000, 70_500), b.readBytes()); assertEquals(-1, b.read()); b.close()
            assertArrayEquals(data, head + a.readBytes()) // reading and closing one does not disturb the other
        }
        f.delete()
    }

    @Test fun lighterCopies() {
        val P = com.mn.kurdcast.common.ShrinkPlan
        val min = 60_000L
        val uhd = Video(3840, 2160, 10 * min, 3_600_000_000) // 48 Mbit/s
        assertEquals(listOf(1080, 720, 480), P.options(uhd).map { it.lines }); assertEquals(1080, P.suggested(uhd)!!.lines)
        assertEquals(459_600_000L, P.options(uhd)[0].size)
        val upright = Video(1080, 1920, 10 * min, 1_200_000_000) // 16 Mbit/s
        assertEquals(1080, upright.lines); assertEquals(1080, P.suggested(upright)!!.lines)
        val film = Video(1920, 800, 120 * min, 1_800_000_000) // 2 Mbit/s: only 480p is lighter
        assertEquals(listOf(480), P.options(film).map { it.lines }); assertNull(P.suggested(film))
        assertTrue(P.options(Video(640, 360, min, 90_000_000)).isEmpty()); assertTrue(P.options(Video(0, 0, 0, 5)).isEmpty())
        assertEquals(-1L, P.left(60_000, 1)); assertEquals(60_000L, P.left(60_000, 50))
    }

    @Test fun startsBeforeTheCopyIsDone() {
        val P = ShrinkPlan
        assertFalse(P.canStart(20_000, 5_000, 600_000))            // too little yet
        assertTrue(P.canStart(40_000, 20_000, 600_000))            // twice as fast as the film
        assertFalse(P.canStart(60_000, 75_000, 600_000))           // slower than the film: 0.8
        assertTrue(P.canStart(220_000, 275_000, 600_000))
    }

    /** Two fragments as Media3's muxer writes them, handed over in odd pieces. */
    @Test fun partsOfAGrowingMp4() {
        fun box(t: String, vararg c: ByteArray): ByteArray { val b = c.fold(ByteArray(0)) { a, x -> a + x }; return java.nio.ByteBuffer.allocate(8 + b.size).putInt(8 + b.size).put(t.toByteArray()).put(b).array() }
        fun ints(vararg v: Int) = java.nio.ByteBuffer.allocate(v.size * 4).also { b -> v.forEach { b.putInt(it) } }.array()
        fun traf(id: Int, at: Int, off: Int) = box("traf", box("tfhd", ints(1, id, 0, at)), box("trun", ints(0x01000701, 2, off, 3000, 5, 0, 3000, 5, 0)))
        fun moof(at: Int) = box("moof", box("mfhd", ints(0, 1)), traf(1, at, 200), traf(2, at, 210))
        val out = java.io.ByteArrayOutputStream(); val m = com.mn.kurdcast.common.LiveMp4(out)
        m.addTrack(48_000, false); m.addTrack(90_000, true)
        fun put(b: ByteArray) = b.toList().chunked(7).forEach { m.write(it.toByteArray(), 0, it.size) }
        val init = box("ftyp", ints(1)) + box("moov", ints(1, 2, 3)); put(init)
        m.sample(0, 0); m.sample(1, 0); m.sample(0, 21_000); m.sample(1, 33_000)
        m.nextVideoUs = 4_000_000; put(moof(init.size) + box("mdat", ByteArray(20)))
        assertEquals(4000L, m.readyMs); assertTrue(m.playlist().contains("EVENT")); assertFalse(m.playlist().contains("ENDLIST"))
        m.sample(0, 4_000_000); m.sample(1, 4_000_000); m.sample(0, 4_021_000); m.sample(1, 4_033_000)
        m.nextVideoUs = -1; put(moof(300) + box("mdat", ByteArray(20))); m.end()
        val size = moof(0).size + 24 + 28
        assertTrue(m.playlist().contains("BYTERANGE:$size@${init.size + size}")); assertTrue(m.playlist().contains("ENDLIST"))
        assertEquals(init.size + 2 * size, out.size())
        val b = java.nio.ByteBuffer.wrap(out.toByteArray()); val text = String(out.toByteArray(), Charsets.ISO_8859_1)
        val last = text.lastIndexOf("tfdt"); assertEquals(360_000L, b.getLong(last + 8))
        assertEquals(234, b.getInt(text.lastIndexOf("trun") + 12))
    }
}
