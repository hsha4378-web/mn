package com.mn.kurdcast

import com.mn.kurdcast.common.UrlUtil
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UrlUtilTest {
    @Test fun extractsUrlFromSharedText() {
        assertEquals("https://example.com/film/123", UrlUtil.extractUrl("سەیری ئەم فیلمە بکە https://example.com/film/123 زۆر خۆشە"))
        assertEquals("https://example.com", UrlUtil.extractUrl("example.com"))
        assertEquals("https://a.b/c", UrlUtil.extractUrl("(https://a.b/c)."))
        assertNull(UrlUtil.extractUrl("no link here"))
    }

    @Test fun normalizesTypedLinks() {
        assertEquals("https://site.com/a", UrlUtil.normalize(" site.com/a "))
        assertEquals("http://192.168.1.5:8080/x", UrlUtil.normalize("http://١٩٢.١٦٨.١.٥:٨٠٨٠/x"))
        assertEquals("rtsp://cam/live", UrlUtil.normalize("rtsp://cam/live"))
    }

    @Test fun detectsDirectMedia() {
        assertTrue(UrlUtil.isDirectMedia("https://cdn.x.com/hls/master.m3u8?token=abc"))
        assertTrue(UrlUtil.isDirectMedia("https://x.com/v/film.mp4"))
        assertTrue(UrlUtil.isDirectMedia("https://x.com/v/film.MKV#t=10"))
        assertFalse(UrlUtil.isDirectMedia("https://kurdsite.com/film/123"))
        assertFalse(UrlUtil.isDirectMedia("https://kurdsite.com/watch.php?v=film.mp4"))
    }

    @Test fun snifferSkipsSegments() {
        assertTrue(UrlUtil.isSniffableMedia("https://cdn/x/index.m3u8"))
        assertFalse(UrlUtil.isSniffableMedia("https://cdn/x/seg-12.ts"))
        assertFalse(UrlUtil.isSniffableMedia("https://cdn/x/chunk.m4s"))
        assertFalse(UrlUtil.isSniffableMedia("https://cdn/sub.vtt"))
    }

    @Test fun titles() {
        assertEquals("My Film", UrlUtil.titleOf("https://x.com/movies/My_Film.mp4?x=1"))
        assertEquals("cdn.x.com", UrlUtil.titleOf("https://cdn.x.com/hls/master.m3u8"))
        assertEquals("x.com", UrlUtil.titleOf("https://x.com/"))
    }

    @Test fun ranges() {
        assertEquals(0L..99L, UrlUtil.parseRange("bytes=0-99", 1000))
        assertEquals(500L..999L, UrlUtil.parseRange("bytes=500-", 1000))
        assertEquals(900L..999L, UrlUtil.parseRange("bytes=-100", 1000))
        assertEquals(10L..999L, UrlUtil.parseRange("bytes=10-5000", 1000))
        assertNull(UrlUtil.parseRange("bytes=2000-", 1000))
        assertNull(UrlUtil.parseRange(null, 1000))
    }

    @Test fun time() {
        assertEquals("01:05", UrlUtil.formatTime(65_000))
        assertEquals("1:01:05", UrlUtil.formatTime(3_665_000))
    }
}
