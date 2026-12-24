package com.mn.kurdcast

import com.mn.kurdcast.common.VideoInfo
import com.mn.kurdcast.common.VideoInfo.Found
import com.mn.kurdcast.common.VideoInfo.Result
import com.mn.kurdcast.common.VideoInfo.State
import com.mn.kurdcast.common.VideoInfo.Variant
import org.junit.Assert.*
import org.junit.Test

class VideoInfoTest {
    private val base = "https://cdn.x/film/master.m3u8?k=1"
    private val master = """#EXTM3U
#EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID="a",URI="aud/a.m3u8"
#EXT-X-STREAM-INF:BANDWIDTH=900000,RESOLUTION=854x480,CODECS="avc1.4d,mp4a.40.2"
480/i.m3u8
#EXT-X-STREAM-INF:AVERAGE-BANDWIDTH=4000000,BANDWIDTH=5000000,RESOLUTION=1920x800
1080/i.m3u8
#EXT-X-STREAM-INF:BANDWIDTH=3000000,RESOLUTION=1920x800
https://b.x/1080low.m3u8
#EXT-X-STREAM-INF:BANDWIDTH=64000,CODECS="mp4a.40.2"
audio.m3u8
"""

    @Test fun tiers() {
        assertEquals(1080, VideoInfo.tier(1920, 800)); assertEquals(1080, VideoInfo.tier(1080, 1920)); assertEquals(720, VideoInfo.tier(1280, 536))
        assertEquals(2160, VideoInfo.tier(3840, 1600)); assertEquals(480, VideoInfo.tier(854, 480)); assertEquals(0, VideoInfo.tier(0, 0)); assertEquals(720, VideoInfo.tier(0, 720))
        assertEquals(1080, VideoInfo.tierIn("film-1080p.mp4")); assertEquals(720, VideoInfo.tierIn("HD")); assertEquals(480, VideoInfo.tierIn("HD 480"))
        assertEquals(0, VideoInfo.tierIn("a7200b/21080.mp4")); assertEquals(2160, VideoInfo.tierIn("x/4K/y")); assertEquals(1080, VideoInfo.tierIn("film_1080p60.mp4".replace('_', '-')))
    }

    @Test fun hls() {
        val v = VideoInfo.hlsVariants(master, base)
        assertEquals(listOf(1080, 480), v.map { it.tier }); assertEquals(800, v[0].height); assertEquals(4000000L, v[0].bps)
        assertEquals("https://cdn.x/film/1080/i.m3u8", v[0].url)
        assertTrue(VideoInfo.hlsChildren(master, base).containsAll(listOf("https://cdn.x/film/aud/a.m3u8", "https://cdn.x/film/480/i.m3u8", "https://b.x/1080low.m3u8")))
        val media = "#EXTM3U\n#EXT-X-MAP:URI=\"init.mp4\"\n#EXTINF:10.5,\na.m4s\n#EXTINF:9.5,\nb.m4s\n"
        assertEquals(20000L, VideoInfo.hlsDuration(media)); assertTrue(VideoInfo.hlsLive(media)); assertFalse(VideoInfo.hlsLive("$media#EXT-X-ENDLIST"))
        assertEquals(listOf("https://cdn.x/film/init.mp4", "https://cdn.x/film/a.m4s"), VideoInfo.hlsFirst(media, base))
        assertTrue(VideoInfo.hlsFirst("#EXT-X-KEY:METHOD=AES-128,URI=\"k\"\n$media", base).isEmpty())
        val d = VideoInfo.dash("""<MPD type="static" mediaPresentationDuration="PT1H2M3.5S"><Representation id="1" bandwidth="5" width="1280" height="720"/><Representation bandwidth="9" codecs="mp4a"/></MPD>""")
        assertEquals(3723500L, d.durationMs); assertEquals(listOf(720), d.variants.map { it.tier })
    }

    @Test fun list() {
        val hour = 3600_000L
        val r = mapOf(
            base to Result(State.OK, VideoInfo.hlsVariants(master, base), hour, children = VideoInfo.hlsChildren(master, base)),
            "https://cdn.x/film/480/i.m3u8" to Result(State.OK, durationMs = hour),
            "https://s2.x/a.mp4" to Result(State.OK, listOf(Variant(1080, 1080, 0)), hour, 900_000_000),
            "https://s2.x/trailer.mp4" to Result(State.OK, listOf(Variant(2160, 2160, 0)), 60_000, 9_000_000),
            "https://s2.x/dead.mp4" to Result(State.BROKEN))
        val rows = VideoInfo.rows(r.keys.map { Found(it) } + Found("https://s3.x/new.mp4")) { r[it.url] }
        assertEquals(listOf(1080, 1080, 480, 0, 0, 2160), rows.map { it.tier })
        assertEquals(1_800_000_000L, rows[0].size); assertTrue(rows[0].sizeAbout); assertEquals(800, rows[0].maxHeight); assertTrue(rows[0].best)
        assertEquals(listOf(1, 2), rows.take(2).map { it.source }); assertEquals(0, rows[1].maxHeight)
        assertEquals(1, rows.count { it.best }); assertEquals(1, rows.count { it.auto }); assertEquals(State.CHECKING, rows[3].state); assertTrue(rows.last().short)
        // the same file with a fresh key is shown once, with the last key
        val same = Result(State.OK, listOf(Variant(720, 720, 0)), hour, 5)
        assertEquals("https://a/f.mp4?t=2", VideoInfo.rows(listOf(Found("https://a/f.mp4?t=1"), Found("https://a/f.mp4?t=2"))) { same }.single().found.url)
        assertEquals(State.BROKEN, VideoInfo.rows(listOf(Found("https://a/f.mp4"))) { Result(State.BROKEN) }.single().state)
        assertEquals(720, VideoInfo.rows(listOf(Found("https://a/f.mp4", "", "720p"))) { Result(State.UNKNOWN) }.single().tier)
    }

    @Test fun names() {
        assertEquals("فیلمی Inception", VideoInfo.cleanTitle("فیلمی  Inception | Kurd Cinama", "www.kurdcinama.com"))
        assertEquals("Spider-Man", VideoInfo.cleanTitle("Spider-Man", "x.com")); assertEquals("KurdCinama", VideoInfo.cleanTitle("KurdCinama", "kurdcinama.com"))
        assertEquals("Inception 2010", VideoInfo.fileTitle("https://a/Inception_2010.mp4?x=1"))
        for (u in listOf("https://a/index.m3u8", "https://a/a8f3e91c77.mp4", "https://a/video.mp4", "https://a/123456.mp4")) assertEquals(u, "", VideoInfo.fileTitle(u))
        assertEquals("1.8 GB", VideoInfo.sizeText(1_800_000_000)); assertEquals("350 MB", VideoInfo.sizeText(350_000_000))
    }
}
