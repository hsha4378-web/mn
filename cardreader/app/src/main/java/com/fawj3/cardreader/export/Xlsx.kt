package com.fawj3.cardreader.export

import org.w3c.dom.Element
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Minimal, dependency-free .xlsx writer: every cell is an inline string with the Text (@)
 * number format and Arial font, header row bold, sheets right-to-left. Opens in Excel,
 * LibreOffice and Google Sheets.
 */
class XlsxWriter {
    private val sheets = ArrayList<Pair<String, List<List<String>>>>()

    /** Authorship in docProps (core/app/custom). Null = no docProps parts (as before). */
    data class DocProps(val creator: String, val company: String, val generator: String)
    var props: DocProps? = null
    fun props(p: DocProps?) = apply { props = p }

    fun sheet(name: String, rows: List<List<String>>) = apply { sheets += name to rows }

    private fun esc(s: String) = buildString {
        for (c in s) when {
            c == '&' -> append("&amp;"); c == '<' -> append("&lt;"); c == '>' -> append("&gt;")
            c == '"' -> append("&quot;")
            c.code < 0x20 && c != '\t' && c != '\n' && c != '\r' -> {}
            else -> append(c)
        }
    }

    private fun col(i: Int): String { var n = i + 1; val sb = StringBuilder(); while (n > 0) { val r = (n - 1) % 26; sb.insert(0, ('A' + r)); n = (n - 1) / 26 }; return sb.toString() }

    fun write(out: OutputStream) {
        val zip = ZipOutputStream(out)
        fun put(name: String, body: String) { zip.putNextEntry(ZipEntry(name)); zip.write(body.toByteArray(Charsets.UTF_8)); zip.closeEntry() }
        val x = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" + "\n"
        put("[Content_Types].xml", x + """<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/><Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>""" +
            sheets.indices.joinToString("") { """<Override PartName="/xl/worksheets/sheet${it + 1}.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>""" } +
            (if (props != null) """<Override PartName="/docProps/core.xml" ContentType="application/vnd.openxmlformats-package.core-properties+xml"/><Override PartName="/docProps/app.xml" ContentType="application/vnd.openxmlformats-officedocument.extended-properties+xml"/><Override PartName="/docProps/custom.xml" ContentType="application/vnd.openxmlformats-officedocument.custom-properties+xml"/>""" else "") + "</Types>")
        put("_rels/.rels", x + """<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>""" +
            (if (props != null) """<Relationship Id="rId2" Type="http://schemas.openxmlformats.org/package/2006/relationships/metadata/core-properties" Target="docProps/core.xml"/><Relationship Id="rId3" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/extended-properties" Target="docProps/app.xml"/><Relationship Id="rId4" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/custom-properties" Target="docProps/custom.xml"/>""" else "") + "</Relationships>")
        props?.let { p ->
            val now = java.time.Instant.now().truncatedTo(java.time.temporal.ChronoUnit.SECONDS).toString()
            put("docProps/core.xml", x + """<cp:coreProperties xmlns:cp="http://schemas.openxmlformats.org/package/2006/metadata/core-properties" xmlns:dc="http://purl.org/dc/elements/1.1/" xmlns:dcterms="http://purl.org/dc/terms/" xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"><dc:creator>${esc(p.creator)}</dc:creator><cp:lastModifiedBy>${esc(p.creator)}</cp:lastModifiedBy><dcterms:created xsi:type="dcterms:W3CDTF">$now</dcterms:created><dcterms:modified xsi:type="dcterms:W3CDTF">$now</dcterms:modified></cp:coreProperties>""")
            put("docProps/app.xml", x + """<Properties xmlns="http://schemas.openxmlformats.org/officeDocument/2006/extended-properties"><Application>Fawj3 Card Reader</Application><Company>${esc(p.company)}</Company></Properties>""")
            put("docProps/custom.xml", x + """<Properties xmlns="http://schemas.openxmlformats.org/officeDocument/2006/custom-properties" xmlns:vt="http://schemas.openxmlformats.org/officeDocument/2006/docPropsVTypes"><property fmtid="{D5CDD505-2E9C-101B-9397-08002B2CF9AE}" pid="2" name="generator"><vt:lpwstr>${esc(p.generator)}</vt:lpwstr></property></Properties>""")
        }
        put("xl/workbook.xml", x + """<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><bookViews><workbookView activeTab="0"/></bookViews><sheets>""" +
            sheets.mapIndexed { i, s -> """<sheet name="${esc(s.first)}" sheetId="${i + 1}" r:id="rId${i + 1}"/>""" }.joinToString("") + "</sheets></workbook>")
        put("xl/_rels/workbook.xml.rels", x + """<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""" +
            sheets.indices.joinToString("") { """<Relationship Id="rId${it + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet${it + 1}.xml"/>""" } +
            """<Relationship Id="rId${sheets.size + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/></Relationships>""")
        put("xl/styles.xml", x + """<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><fonts count="2"><font><sz val="11"/><name val="Arial"/><family val="2"/></font><font><b/><sz val="11"/><name val="Arial"/><family val="2"/></font></fonts><fills count="2"><fill><patternFill patternType="none"/></fill><fill><patternFill patternType="gray125"/></fill></fills><borders count="1"><border><left/><right/><top/><bottom/><diagonal/></border></borders><cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs><cellXfs count="3"><xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/><xf numFmtId="49" fontId="1" fillId="0" borderId="0" xfId="0" applyNumberFormat="1" applyFont="1"/><xf numFmtId="49" fontId="0" fillId="0" borderId="0" xfId="0" applyNumberFormat="1" applyFont="1"/></cellXfs><cellStyles count="1"><cellStyle name="Normal" xfId="0" builtinId="0"/></cellStyles></styleSheet>""")
        sheets.forEachIndexed { si, (_, rows) ->
            val ncol = rows.maxOfOrNull { it.size } ?: 1
            val sb = StringBuilder(x)
            sb.append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><dimension ref="A1:${col(ncol - 1)}${maxOf(1, rows.size)}"/><sheetViews><sheetView rightToLeft="1" workbookViewId="0"><pane ySplit="1" topLeftCell="A2" activePane="bottomLeft" state="frozen"/></sheetView></sheetViews><sheetFormatPr defaultRowHeight="15"/><cols>""")
            for (c in 0 until ncol) sb.append("""<col min="${c + 1}" max="${c + 1}" width="${if (c == 0) 14 else 22}" style="2" customWidth="1"/>""")
            sb.append("</cols><sheetData>")
            rows.forEachIndexed { r, row ->
                sb.append("""<row r="${r + 1}">""")
                row.forEachIndexed { c, v ->
                    sb.append("""<c r="${col(c)}${r + 1}" s="${if (r == 0) 1 else 2}" t="inlineStr"><is><t xml:space="preserve">${esc(v)}</t></is></c>""")
                }
                sb.append("</row>")
            }
            sb.append("""</sheetData><pageMargins left="0.7" right="0.7" top="0.75" bottom="0.75" header="0.3" footer="0.3"/></worksheet>""")
            put("xl/worksheets/sheet${si + 1}.xml", sb.toString())
        }
        zip.finish()
    }

    fun toBytes(): ByteArray = ByteArrayOutputStream().also { write(it) }.toByteArray()
}

/** Minimal .xlsx reader (shared + inline strings, numbers as text). Used for imports and tests. */
object XlsxReader {
    data class Sheet(val name: String, val rows: List<List<String>>)

    fun read(input: InputStream): List<Sheet> {
        val files = HashMap<String, ByteArray>()
        ZipInputStream(input).use { z ->
            var e = z.nextEntry
            while (e != null) { if (!e.isDirectory) files[e.name] = z.readBytes(); e = z.nextEntry }
        }
        val dbf = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = false }
        fun doc(name: String) = files[name]?.let { dbf.newDocumentBuilder().parse(it.inputStream()) }
        val shared = ArrayList<String>()
        doc("xl/sharedStrings.xml")?.getElementsByTagName("si")?.let { nl ->
            for (i in 0 until nl.length) {
                val ts = (nl.item(i) as Element).getElementsByTagName("t")
                shared += (0 until ts.length).joinToString("") { ts.item(it).textContent }
            }
        }
        val wb = doc("xl/workbook.xml") ?: return emptyList()
        val rels = doc("xl/_rels/workbook.xml.rels")
        val relMap = HashMap<String, String>()
        rels?.getElementsByTagName("Relationship")?.let { nl ->
            for (i in 0 until nl.length) { val el = nl.item(i) as Element; relMap[el.getAttribute("Id")] = el.getAttribute("Target") }
        }
        val out = ArrayList<Sheet>()
        val sh = wb.getElementsByTagName("sheet")
        for (i in 0 until sh.length) {
            val el = sh.item(i) as Element
            val target = relMap[el.getAttribute("r:id")] ?: "worksheets/sheet${i + 1}.xml"
            val path = if (target.startsWith("/")) target.drop(1) else "xl/" + target
            val d = doc(path) ?: continue
            val rows = ArrayList<List<String>>()
            val rl = d.getElementsByTagName("row")
            for (r in 0 until rl.length) {
                val cells = (rl.item(r) as Element).getElementsByTagName("c")
                val row = ArrayList<String>()
                for (c in 0 until cells.length) {
                    val ce = cells.item(c) as Element
                    val ref = ce.getAttribute("r")
                    val idx = if (ref.isNotEmpty()) colIndex(ref) else row.size
                    while (row.size < idx) row += ""
                    val t = ce.getAttribute("t")
                    val v = when (t) {
                        "s" -> shared.getOrElse(ce.getElementsByTagName("v").item(0)?.textContent?.toIntOrNull() ?: -1) { "" }
                        "inlineStr" -> ce.getElementsByTagName("t").let { ts -> (0 until ts.length).joinToString("") { ts.item(it).textContent } }
                        else -> ce.getElementsByTagName("v").item(0)?.textContent?.let { num ->
                            plainNumber(num) } ?: ""
                    }
                    row += v
                }
                rows += row
            }
            out += Sheet(el.getAttribute("name"), rows)
        }
        return out
    }

    /** 1.98505123456E11 → 198505123456 ; 12.0 → 12 */
    fun plainNumber(num: String): String = try {
        if (num.contains('E') || num.contains('e') || num.endsWith(".0")) java.math.BigDecimal(num).stripTrailingZeros().toPlainString() else num
    } catch (_: NumberFormatException) { num }

    private fun colIndex(ref: String): Int {
        var n = 0
        for (ch in ref) { if (ch in 'A'..'Z') n = n * 26 + (ch - 'A' + 1) else break }
        return n - 1
    }
}
