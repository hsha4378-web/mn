package com.mn.kurdcast

import com.mn.kurdcast.common.Dial
import com.mn.kurdcast.common.Site
import com.mn.kurdcast.common.YouTube
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayInputStream
import javax.xml.parsers.DocumentBuilderFactory

class YouTubeDialTest {
    private val id = "dQw4w9WgXcQ"
    private val uuid = "11111111-2222-3333-4444-555555555555"
    private fun xml(s: String) = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(ByteArrayInputStream(s.toByteArray()))

    @Test fun links() {
        for (u in listOf("https://youtu.be/$id?si=abc", "https://www.youtube.com/watch?v=$id&pp=x", "https://m.youtube.com/watch?app=desktop&v=$id",
            "https://youtube.com/shorts/$id?feature=share", "https://www.youtube.com/live/$id", "https://www.youtube-nocookie.com/embed/$id", "https://music.youtube.com/watch?v=$id"))
            assertEquals(u, "https://www.youtube.com/tv?v=$id#/watch?v=$id", YouTube.tvUrl(u))
        assertEquals("https://www.youtube.com/tv?v=$id&list=PL1-_a&t=90#/watch?v=$id&list=PL1-_a&t=90", YouTube.tvUrl("https://youtu.be/$id?list=PL1-_a&t=1m30s"))
        assertEquals(YouTube.TV, YouTube.tvUrl("https://www.youtube.com"))
        assertEquals(YouTube.TV, YouTube.tvUrl("https://www.youtube.com/@rudaw"))
        assertNull(YouTube.tvUrl("https://notyoutube.com/watch?v=$id"))
        assertNull(YouTube.tvUrl("https://youtube.com.evil.net/watch?v=$id"))
        assertTrue(YouTube.isTvPage("https://www.youtube.com/tv?v=1#/watch"))
        assertFalse(YouTube.isTvPage("https://www.youtube.com/tvshow"))
        assertFalse(YouTube.isTvPage("https://www.youtube.com/?app=desktop"))
    }

    @Test fun search() {
        val q = "M-SEARCH * HTTP/1.1\r\nHOST: 239.255.255.250:1900\r\nMAN: \"ssdp:discover\"\r\nMX: 1\r\nST: ${Dial.ST}\r\n\r\n"
        val r = Dial.searchReplies(q, "http://192.168.0.105:8765", uuid)
        assertEquals(1, r.size)
        assertTrue(r[0].startsWith("HTTP/1.1 200 OK\r\n") && r[0].endsWith("\r\n\r\n"))
        assertTrue(r[0].contains("LOCATION: http://192.168.0.105:8765/dial/dd.xml\r\n"))
        assertTrue(r[0].contains("USN: uuid:$uuid::${Dial.ST}\r\n"))
        assertTrue(Dial.searchReplies(q.replace(Dial.ST, "urn:other"), "http://x", uuid).isEmpty())
        assertTrue(Dial.searchReplies("NOTIFY * HTTP/1.1\r\n\r\n", "http://x", uuid).isEmpty())
        assertTrue(Dial.searchReplies("", "http://x", uuid).isEmpty())
    }

    @Test fun documents() {
        assertEquals("A & <B>", xml(Dial.description("A & <B>", "m", "x", uuid)).getElementsByTagName("friendlyName").item(0).textContent)
        val on = xml(Dial.appInfo(true, mapOf("screenId" to "a&b", "bad tag" to "x")))
        assertEquals("running", on.getElementsByTagName("state").item(0).textContent)
        assertEquals("a&b", on.getElementsByTagName("screenId").item(0).textContent)
        assertEquals("stopped", xml(Dial.appInfo(false, emptyMap())).getElementsByTagName("state").item(0).textContent)
    }

    @Test fun launch() {
        assertEquals("https://www.youtube.com/tv?pairingCode=ab-1&theme=cl&additionalDataUrl=http%3A%2F%2Flocalhost%3A8765%2Fapps%2FYouTube%2Fdial_data%3F",
            Dial.launchUrl("pairingCode=ab-1&theme=cl", 8765))
        // our own address goes through the same door as every link: it must stay as it is
        val u = Dial.launchUrl("pairingCode=ab-1", 8765)
        assertEquals(u, YouTube.tvUrl(u))
        assertTrue(Dial.validPayload("pairingCode=ab-1&v=$id&t=0.0"))
        assertFalse(Dial.validPayload("a#b")); assertFalse(Dial.validPayload("a b")); assertFalse(Dial.validPayload("a\"b"))
        assertEquals(mapOf("screenId" to "x y"), Dial.form("screenId=x+y"))
        assertTrue(Dial.originAllowed(null)); assertTrue(Dial.originAllowed("package:com.google.android.youtube")); assertTrue(Dial.originAllowed("https://www.youtube.com"))
        assertFalse(Dial.originAllowed("https://evil.com")); assertFalse(Dial.originAllowed("http://192.168.0.7"))
    }

    @Test fun sitesJoinAnOldList() {
        val old = listOf(Site("a", "A", "https://a.com"), Site("fb", "FB", "https://facebook.com"))
        val l = Site.withVideoSites(old)
        assertEquals("youtube", l[0].id)
        assertEquals(old, l.subList(1, 3))
        assertFalse(l.any { it.id == "facebook" })
    }
}
