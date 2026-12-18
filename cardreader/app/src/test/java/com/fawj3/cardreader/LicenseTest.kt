package com.fawj3.cardreader

import com.fawj3.cardreader.core.License
import com.fawj3.cardreader.core.License.DAY_MS
import com.fawj3.cardreader.core.License.Error
import com.fawj3.cardreader.core.License.Status
import org.bouncycastle.crypto.params.Ed25519PrivateKeyParameters
import org.bouncycastle.crypto.signers.Ed25519Signer
import org.junit.Assert.*
import org.junit.Test
import java.security.SecureRandom

class LicenseTest {
    private val vector = "06GV5-GYM05-FG01V-ACQK7-9GGHK-T251S-E9ZWM-EV5D7-S1X6R-BK6TG-7703W-P68FN-1JW0G-R1ZXX-YPXFT-0YX9N-ZH5TK-YKJQ0-88433-FBY0P-JPFZV-6X1BH-GQP6S-GC"
    private fun utc(d: String) = java.time.LocalDate.parse(d).atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli()

    /** Test-only key pair, so codes for any device / unlimited / any date can be made here. */
    private val priv = Ed25519PrivateKeyParameters(SecureRandom())
    private val pub = priv.generatePublicKey().encoded
    private fun make(device: String, issueDay: Int, days: Int): String {
        val p = byteArrayOf(1) + License.unhex(device) +
            byteArrayOf((issueDay shr 8).toByte(), issueDay.toByte(), (days shr 8).toByte(), days.toByte())
        val sig = Ed25519Signer().run { init(true, priv); update(p, 0, p.size); generateSignature() }
        return License.encode(p + sig)
    }

    @Test fun testVector() {
        val c = License.parse(vector)!!
        assertEquals("01a1b2c3d4015f0007", License.hex(c.payload))
        assertEquals(1, c.version); assertEquals("A1B2C3D4", c.device)
        assertEquals(351, c.issueDay); assertEquals(7, c.days)
        assertEquals("2026-12-18", License.day(c.startMs))
        assertEquals(utc("2026-12-25"), c.endMs)
        // round trip of the encoder, and paste-friendly input (lower case, spaces, new lines, O/I/L)
        assertEquals(vector, License.encode(c.payload + c.signature))
        assertNotNull(License.parse(vector.lowercase().replace("-", " \n")))
        assertNotNull(License.parse(vector.replace('0', 'O').replace('1', 'I')))
    }

    @Test fun anyChangedCharacterFails() {
        val alphabet = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"
        for ((i, ch) in vector.withIndex()) {
            if (ch == '-') continue
            for (other in alphabet) if (other != ch)
                assertNull("pos $i $ch→$other", License.parse(vector.substring(0, i) + other + vector.substring(i + 1)))
        }
        assertNull(License.parse(vector.dropLast(1)))
        assertNull(License.parse(vector + "0"))
        assertNull(License.parse("hello"))
    }

    @Test fun deviceRules() {
        val now = utc("2026-12-20")
        assertNull(License.check(vector, "A1B2C3D4", now, 0, emptySet()).second)
        assertEquals(Error.OTHER_DEVICE, License.check(vector, "DEADBEEF", now, 0, emptySet()).second)
        val any = make("00000000", 351, 7)
        assertNull(License.check(any, "DEADBEEF", now, 0, emptySet(), pub).second)
        assertNull(License.check(any, "12345678", now, 0, emptySet(), pub).second)
        // signed with the test key: the real public key must reject it
        assertNull(License.parse(any))
        assertEquals(8, License.deviceCode("9774d56d682e549c").length)
        assertEquals(License.deviceCode("x"), License.deviceCode("x"))
        assertNotEquals(License.deviceCode("x"), License.deviceCode("y"))
    }

    @Test fun expiryBoundary() {
        val end = utc("2026-12-25")
        assertNull(License.check(vector, "A1B2C3D4", end - 1, 0, emptySet()).second)
        assertEquals(Error.EXPIRED, License.check(vector, "A1B2C3D4", end, 0, emptySet()).second)
        // start − 1 day is allowed (time zones), earlier is not yet valid
        val start = utc("2026-12-18")
        assertNull(License.check(vector, "A1B2C3D4", start - DAY_MS, 0, emptySet()).second)
        assertEquals(Error.NOT_YET, License.check(vector, "A1B2C3D4", start - DAY_MS - 1, 0, emptySet()).second)

        assertTrue(License.status(end, end - 1, 0) is Status.Active)
        assertTrue(License.status(end, end, 0) is Status.Expired)
        assertEquals(Status.None, License.status(0, end, 0))
        val s = License.status(end, end - 3 * DAY_MS, 0) as Status.Active
        assertEquals(3, s.daysLeft); assertFalse(s.warn)
        assertTrue((License.status(end, end - DAY_MS, 0) as Status.Active).warn)
    }

    @Test fun unlimitedAndLaterEndWins() {
        val u = License.parse(make("00000000", 10, 65535), pub)!!
        assertTrue(u.unlimited); assertEquals(Long.MAX_VALUE, u.endMs)
        assertNull(License.check(make("00000000", 10, 65535), "AAAAAAAA", utc("2099-01-01"), 0, emptySet(), pub).second)
        assertTrue(License.status(u.endMs, utc("2099-01-01"), 0).canWork)

        val c = License.parse(vector)!!
        val longer = License.parse(make("A1B2C3D4", 351, 30), pub)!!
        assertEquals(longer.endMs, License.combine(c.endMs, longer))
        assertEquals(longer.endMs, License.combine(longer.endMs, c))   // a shorter new code never shortens
    }

    @Test fun usedOnce() {
        val c = License.parse(vector)!!
        assertEquals(Error.USED, License.check(vector, "A1B2C3D4", utc("2026-12-20"), 0, setOf(c.hash)).second)
    }

    @Test fun clockRollback() {
        val seen = utc("2026-12-22")
        assertNull(License.check(vector, "A1B2C3D4", seen - 11 * 3_600_000L, seen, emptySet()).second)
        assertEquals(Error.CLOCK, License.check(vector, "A1B2C3D4", seen - 13 * 3_600_000L, seen, emptySet()).second)
        assertEquals(Status.Clock, License.status(utc("2026-12-25"), seen - 13 * 3_600_000L, seen))
        assertTrue(License.status(utc("2026-12-25"), seen - 11 * 3_600_000L, seen).canWork)
    }

    @Test fun ownershipMarks() {
        val w = com.fawj3.cardreader.export.XlsxWriter().sheet("a", listOf(listOf("h"), listOf("1")))
            .props(com.fawj3.cardreader.export.Ownership.xlsx("1.3.0", "A1B2C3D4", "2026-12-18"))
        val bytes = w.toBytes()
        val files = HashMap<String, String>()
        java.util.zip.ZipInputStream(bytes.inputStream()).use { z -> var e = z.nextEntry; while (e != null) { files[e.name] = String(z.readBytes()); e = z.nextEntry } }
        assertTrue(files["docProps/core.xml"]!!.contains("<dc:creator>هاوکار باقی</dc:creator>"))
        assertTrue(files["docProps/app.xml"]!!.contains("<Company>فەوجی ٣ — لیوای ٥١</Company>"))
        assertTrue(files["docProps/custom.xml"]!!.contains("Fawj3 Card Reader 1.3.0 · A1B2C3D4 · 2026-12-18"))
        assertTrue(files["[Content_Types].xml"]!!.contains("/docProps/custom.xml"))
        assertEquals(listOf(listOf("h"), listOf("1")), com.fawj3.cardreader.export.XlsxReader.read(bytes.inputStream())[0].rows)

        val pdf = String(com.fawj3.cardreader.export.PdfWriter.write(emptyList(), com.fawj3.cardreader.export.Ownership.pdf("1.3.0")), Charsets.ISO_8859_1)
        assertTrue(pdf.contains("/Info 3 0 R"))
        assertTrue(pdf.contains("/Author <FEFF06470627"))   // هاوکار in UTF-16BE
    }
}
