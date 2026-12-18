package com.fawj3.cardreader.export

import java.io.ByteArrayOutputStream

/**
 * Writes JPEG images as pages of a PDF without re-encoding: plain DCTDecode + DeviceRGB,
 * no ICC profile (some viewers show ICC-tagged images black). One image per A4-proportioned page.
 */
object PdfWriter {
    data class Image(val jpeg: ByteArray, val width: Int, val height: Int, val gray: Boolean = false)

    fun write(images: List<Image>): ByteArray {
        val out = ByteArrayOutputStream()
        val offsets = ArrayList<Int>()
        fun w(s: String) = out.write(s.toByteArray(Charsets.ISO_8859_1))
        w("%PDF-1.4\n%\u00e2\u00e3\u00cf\u00d3\n")
        val n = images.size
        // object numbers: 1 catalog, 2 pages, then per page: page, content, image
        fun obj(id: Int, body: () -> Unit) { while (offsets.size < id) offsets += 0; offsets[id - 1] = out.size(); w("$id 0 obj\n"); body(); w("\nendobj\n") }
        obj(1) { w("<< /Type /Catalog /Pages 2 0 R >>") }
        obj(2) { w("<< /Type /Pages /Count $n /Kids [" + (0 until n).joinToString(" ") { "${3 + it * 3} 0 R" } + "] >>") }
        images.forEachIndexed { i, img ->
            val pid = 3 + i * 3; val cid = pid + 1; val iid = pid + 2
            // page = image size in points, scaled so the long side is A4 (842 pt)
            val scale = 842.0 / maxOf(img.width, img.height)
            val pw = img.width * scale; val ph = img.height * scale
            obj(pid) { w("<< /Type /Page /Parent 2 0 R /MediaBox [0 0 ${"%.2f".format(java.util.Locale.US, pw)} ${"%.2f".format(java.util.Locale.US, ph)}] /Resources << /XObject << /Im$i $iid 0 R >> >> /Contents $cid 0 R >>") }
            val content = "q ${"%.2f".format(java.util.Locale.US, pw)} 0 0 ${"%.2f".format(java.util.Locale.US, ph)} 0 0 cm /Im$i Do Q"
            obj(cid) { w("<< /Length ${content.length} >>\nstream\n$content\nendstream") }
            obj(iid) {
                w("<< /Type /XObject /Subtype /Image /Width ${img.width} /Height ${img.height} /ColorSpace /${if (img.gray) "DeviceGray" else "DeviceRGB"} /BitsPerComponent 8 /Filter /DCTDecode /Length ${img.jpeg.size} >>\nstream\n")
                out.write(img.jpeg); w("\nendstream")
            }
        }
        val xref = out.size()
        w("xref\n0 ${offsets.size + 1}\n0000000000 65535 f \n")
        for (o in offsets) w("%010d 00000 n \n".format(o))
        w("trailer\n<< /Size ${offsets.size + 1} /Root 1 0 R >>\nstartxref\n$xref\n%%EOF\n")
        return out.toByteArray()
    }
}
