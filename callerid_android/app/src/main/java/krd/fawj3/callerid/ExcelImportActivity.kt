package krd.fawj3.callerid

import android.app.Activity
import android.app.AlertDialog
import android.net.Uri
import android.os.Bundle
import android.util.Xml
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import org.xmlpull.v1.XmlPullParser
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import java.util.zip.ZipInputStream

/** Reads every sheet of an .xlsx (ZIP + XML), or a .csv / .txt table, without any library. */
object Table {
    class Sheet(val name: String, val rows: List<List<String>>)

    fun read(bytes: ByteArray): List<Sheet> {
        if (bytes.size > 4 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()) return xlsx(bytes)
        if (bytes.size > 4 && bytes[0] == 0xD0.toByte() && bytes[1] == 0xCF.toByte())
            throw IllegalArgumentException("فایلی .xls ی کۆن پشتگیری ناکرێت — لە Excel وەک .xlsx یان .csv پاشەکەوتی بکە")
        return listOf(Sheet("CSV", csv(decode(bytes))))
    }

    private fun decode(b: ByteArray): String {
        val dec = Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
        return try { dec.decode(ByteBuffer.wrap(b)).toString() } catch (e: Exception) {
            String(b, charset("windows-1256")) // Arabic Excel CSV
        }.removePrefix("﻿")
    }

    private fun csv(text: String): List<List<String>> {
        val first = text.lineSequence().firstOrNull { it.isNotBlank() }.orEmpty()
        val sep = listOf(',', ';', '\t').maxByOrNull { c -> first.count { it == c } } ?: ','
        val rows = ArrayList<List<String>>()
        var row = ArrayList<String>(); val cell = StringBuilder(); var q = false; var i = 0
        while (i < text.length) {
            val ch = text[i]
            if (q) {
                if (ch == '"') { if (i + 1 < text.length && text[i + 1] == '"') { cell.append('"'); i++ } else q = false }
                else cell.append(ch)
            } else when (ch) {
                '"' -> q = true
                sep -> { row += cell.toString().trim(); cell.clear() }
                '\r' -> {}
                '\n' -> { row += cell.toString().trim(); cell.clear(); rows += row; row = ArrayList() }
                else -> cell.append(ch)
            }
            i++
        }
        if (cell.isNotEmpty() || row.isNotEmpty()) { row += cell.toString().trim(); rows += row }
        return rows.filter { r -> r.any { it.isNotBlank() } }
    }

    private fun xlsx(bytes: ByteArray): List<Sheet> {
        val files = HashMap<String, ByteArray>()
        ZipInputStream(bytes.inputStream()).use { z ->
            while (true) {
                val e = z.nextEntry ?: break
                val n = e.name.removePrefix("/")
                if (n == "xl/sharedStrings.xml" || n == "xl/workbook.xml" || n == "xl/_rels/workbook.xml.rels" || n.startsWith("xl/worksheets/sheet"))
                    files[n] = z.readBytes()
            }
        }
        val shared = ArrayList<String>()
        files["xl/sharedStrings.xml"]?.let { b ->
            val p = parser(b); val sb = StringBuilder(); var inSi = false; var inT = false
            while (p.next() != XmlPullParser.END_DOCUMENT) when (p.eventType) {
                XmlPullParser.START_TAG -> when (p.name) { "si" -> { inSi = true; sb.clear() }; "rPh" -> skip(p); "t" -> inT = true }
                XmlPullParser.END_TAG -> when (p.name) { "si" -> { inSi = false; shared += sb.toString() }; "t" -> inT = false }
                XmlPullParser.TEXT -> if (inSi && inT) sb.append(p.text)
            }
        }
        // sheet order and names from workbook.xml (+ rels), else by file number
        val rels = HashMap<String, String>()
        files["xl/_rels/workbook.xml.rels"]?.let { b ->
            val p = parser(b)
            while (p.next() != XmlPullParser.END_DOCUMENT) if (p.eventType == XmlPullParser.START_TAG && p.name == "Relationship")
                rels[p.getAttributeValue(null, "Id")] = "xl/" + p.getAttributeValue(null, "Target").removePrefix("/xl/").removePrefix("/")
        }
        val order = ArrayList<Pair<String, String>>()
        files["xl/workbook.xml"]?.let { b ->
            val p = parser(b)
            while (p.next() != XmlPullParser.END_DOCUMENT) if (p.eventType == XmlPullParser.START_TAG && p.name == "sheet") {
                val rid = (0 until p.attributeCount).firstOrNull { p.getAttributeName(it).endsWith("id") && p.getAttributeName(it) != "sheetId" }
                    ?.let { p.getAttributeValue(it) }
                rels[rid]?.let { if (files.containsKey(it)) order += p.getAttributeValue(null, "name").orEmpty() to it }
            }
        }
        if (order.isEmpty()) files.keys.filter { it.startsWith("xl/worksheets/sheet") }
            .sortedBy { it.filter(Char::isDigit).toIntOrNull() ?: 999 }.forEach { order += it.substringAfterLast('/').removeSuffix(".xml") to it }
        return order.map { (name, f) -> Sheet(name, sheet(files[f]!!, shared)) }
    }

    private fun sheet(b: ByteArray, shared: List<String>): List<List<String>> {
        val p = parser(b)
        val rows = ArrayList<List<String>>()
        var rowNum = 0
        var row = HashMap<Int, String>(); var col = 0; var type = ""; val v = StringBuilder(); var inV = false
        while (p.next() != XmlPullParser.END_DOCUMENT) {
            when (p.eventType) {
                XmlPullParser.START_TAG -> when (p.name) {
                    "row" -> { row = HashMap(); rowNum = p.getAttributeValue(null, "r")?.toIntOrNull() ?: (rowNum + 1) }
                    "c" -> { col = colIndex(p.getAttributeValue(null, "r")) ?: (row.keys.maxOrNull()?.plus(1) ?: 0); type = p.getAttributeValue(null, "t") ?: ""; v.clear() }
                    "v", "t" -> inV = true
                    "rPh" -> skip(p)
                }
                XmlPullParser.TEXT -> if (inV) v.append(p.text)
                XmlPullParser.END_TAG -> when (p.name) {
                    "v", "t" -> inV = false
                    "c" -> {
                        val raw = v.toString()
                        row[col] = when (type) {
                            "s" -> shared.getOrElse(raw.trim().toIntOrNull() ?: -1) { "" }
                            "b" -> if (raw == "1") "1" else "0"
                            "str", "inlineStr", "e" -> raw
                            else -> raw.toDoubleOrNull()?.let { if (it % 1.0 == 0.0 && kotlin.math.abs(it) < 1e15) it.toLong().toString() else it.toString() } ?: raw
                        }.trim()
                    }
                    "row" -> {
                        while (rows.size < rowNum - 1) rows.add(emptyList()) // keep real row numbers
                        val n = (row.keys.maxOrNull() ?: -1) + 1
                        rows += (0 until n).map { row[it] ?: "" }
                    }
                }
            }
        }
        return rows
    }

    private fun parser(b: ByteArray) = Xml.newPullParser().apply {
        setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false); setInput(b.inputStream(), "UTF-8")
    }

    private fun skip(p: XmlPullParser) { var depth = 1; while (depth > 0) when (p.next()) { XmlPullParser.START_TAG -> depth++; XmlPullParser.END_TAG -> depth--; XmlPullParser.END_DOCUMENT -> return } }

    private fun colIndex(ref: String?): Int? {
        if (ref.isNullOrEmpty()) return null
        var n = 0
        for (ch in ref) { if (ch in 'A'..'Z') n = n * 26 + (ch - 'A' + 1) else break }
        return if (n == 0) null else n - 1
    }

    fun colName(i: Int): String { var n = i + 1; val sb = StringBuilder(); while (n > 0) { sb.insert(0, 'A' + (n - 1) % 26); n = (n - 1) / 26 }; return sb.toString() }
}

/** «📥 نوێکردنەوە لە ئێکسڵ»: auto-detect → preview → save. Manual column mapping when needed (remembered). */
class ExcelImportActivity : Activity() {
    private var sheets: List<Table.Sheet> = emptyList()
    private var plan: ExcelSync.Plan? = null
    private val manual = HashMap<String, ExcelSync.Detection>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val uri: Uri = intent.data ?: return finish()
        setContentView(LinearLayout(this).apply {
            setBackgroundColor(Ui.BG); gravity = android.view.Gravity.CENTER; addView(ProgressBar(this@ExcelImportActivity))
        })
        Thread {
            val err = try {
                ContactRepo.ensureLoaded(this)
                sheets = Table.read(contentResolver.openInputStream(uri)!!.use { it.readBytes() })
                null
            } catch (e: Exception) { e.message ?: e.toString() }
            runOnUiThread {
                if (err != null) fail("✗ فایلەکە نەخوێندرایەوە\n$err") else recompute()
            }
        }.start()
    }

    private fun fail(m: String) {
        AlertDialog.Builder(this).setMessage(m).setPositiveButton("باشە") { _, _ -> finish() }.setCancelable(false).show()
    }

    private fun remembered(): Map<String, String> {
        val p = Prefs(this)
        return ExcelSync.LABELS.keys.associateWith { p.getStr("xmap_$it") }.filterValues { it.isNotEmpty() }
    }

    private fun recompute() {
        val pl = ExcelSync.plan(sheets, ContactRepo.allIncludingHidden(), remembered(), manual)
        plan = pl
        if (pl.detections.isEmpty() || pl.rows.isEmpty()) showMapping("ستوونەکان بە خۆکاری نەدۆزرانەوە — تکایە خۆت دیاریان بکە.")
        else showPreview(pl)
    }

    // ---------- preview ----------
    private fun showPreview(pl: ExcelSync.Plan) {
        val d = { v: Number -> Ui.dp(this, v) }
        val root = Ui.vbox(this).apply { setBackgroundColor(Ui.BG); setPadding(d(16), d(16), d(16), d(24)) }
        root.addView(Ui.text(this, "📊 پێشبینینی نوێکردنەوە", 22f, Ui.TEXT, bold = true))

        val det = pl.detections.joinToString("\n\n") { dt ->
            "📄 ${dt.sheet.name} — سەردێڕ لە ڕیزی ${Ui.ku(dt.headerRow + 1)}\n" + dt.cols.entries.joinToString("\n") { (f, i) ->
                "  • ${ExcelSync.LABELS[f]} ← ${Table.colName(i)} «${dt.header(i)}»"
            }
        }
        root.addView(card(det, Ui.TEXT))

        val changedPeople = pl.changed.map { it.contactId }.distinct().size
        root.addView(Ui.text(this,
            "✓ دۆزرایەوە: ${Ui.ku(pl.matched.size)} ڕیز\n✏️ گۆڕانکاری بۆ: ${Ui.ku(changedPeople)} کەس\n＝ بێ گۆڕانکاری: ${Ui.ku(pl.matched.count { it.changes.isEmpty() })} ڕیز\n✗ نەدۆزرایەوە: ${Ui.ku(pl.unmatched.size)} ڕیز",
            17f, Ui.ACCENT, bold = true), Ui.lp(-1, -2).apply { topMargin = d(12) })

        val people = ContactRepo.allIncludingHidden().associateBy { it.id }
        val changes = pl.changed.take(300).joinToString("\n\n") { rp ->
            "${people[rp.contactId]?.name ?: rp.label}  (${rp.matchedBy})\n" + rp.changes.joinToString("\n") {
                "  ${ExcelSync.LABELS[it.field]}: ${it.old.ifBlank { "—" }} ← ${it.new}".let { s -> "  " + s.trim() }
            }
        } + if (pl.changed.size > 300) "\n\n… و ${Ui.ku(pl.changed.size - 300)} ی تر" else ""
        if (pl.changed.isNotEmpty()) {
            root.addView(Ui.text(this, "گۆڕانکارییەکان (کۆن ← نوێ):", 15f, Ui.TEXT, bold = true), Ui.lp(-1, -2).apply { topMargin = d(12) })
            root.addView(card(changes, Ui.TEXT))
        }

        val addBox = CheckBox(this).apply {
            text = "➕ زیادکردنی ${Ui.ku(pl.addable.size)} ڕیزی نەدۆزراوە کە ناو و ژمارەیان هەیە وەک کەسی نوێ"
            setTextColor(Ui.TEXT); textSize = 15f; isEnabled = pl.addable.isNotEmpty()
        }
        if (pl.unmatched.isNotEmpty()) {
            root.addView(Ui.text(this, "ڕیزە نەدۆزراوەکان:", 15f, Ui.TEXT, bold = true), Ui.lp(-1, -2).apply { topMargin = d(12) })
            root.addView(card(pl.unmatched.take(150).joinToString("\n") { rp ->
                "• ${rp.sheet} / ڕیز ${Ui.ku(rp.excelRow)}: ${rp.label.ifBlank { rp.values.values.take(3).joinToString(" · ") }}"
            } + if (pl.unmatched.size > 150) "\n…" else "", Ui.MUTED))
            root.addView(addBox)
        }

        val br = Ui.hbox(this).apply { setPadding(0, d(16), 0, 0) }
        br.addView(Ui.button(this, "✓ پاشەکەوتکردن") { save(pl, addBox.isChecked) }, Ui.lp(0, -2, 1f, d(3)))
        br.addView(Ui.button(this, "🔧 ستوونەکان", false) { showMapping(null) }, Ui.lp(0, -2, 1f, d(3)))
        root.addView(br)
        root.addView(Ui.button(this, "پاشگەزبوونەوە", false) { finish() }, Ui.lp(-1, -2, 0f, d(3)))
        setContentView(ScrollView(this).apply { setBackgroundColor(Ui.BG); addView(root) })
    }

    private fun card(t: String, color: Int) = Ui.text(this, t, 14f, color).apply {
        background = Ui.bg(this@ExcelImportActivity, Ui.CARD, 12)
        val p = Ui.dp(context, 10); setPadding(p, p, p, p); setTextIsSelectable(true)
        layoutParams = Ui.lp(-1, -2).apply { topMargin = Ui.dp(context, 6) }
    }

    private fun save(pl: ExcelSync.Plan, addNew: Boolean) {
        if (pl.changed.isEmpty() && !(addNew && pl.addable.isNotEmpty())) {
            AlertDialog.Builder(this).setMessage("هیچ گۆڕانکارییەک نییە.").setPositiveButton("باشە") { _, _ -> finish() }.show(); return
        }
        val r = ExcelSync.commit(this, pl, addNew)
        AlertDialog.Builder(this).setTitle("✓ تەواو")
            .setMessage("زیادکراو: ${Ui.ku(r.added)}\nنوێکراوە: ${Ui.ku(r.updated)} کەس\nبێ گۆڕانکاری: ${Ui.ku(r.unchanged)} ڕیز\nپەڕێنراو: ${Ui.ku(r.skipped)} ڕیز")
            .setPositiveButton("باشە") { _, _ -> setResult(RESULT_OK); finish() }.setCancelable(false).show()
    }

    // ---------- manual mapping ----------
    private fun showMapping(message: String?) {
        val d = { v: Number -> Ui.dp(this, v) }
        val root = Ui.vbox(this).apply { setBackgroundColor(Ui.BG); setPadding(d(16), d(16), d(16), d(24)) }
        root.addView(Ui.text(this, "🔧 دیاریکردنی ستوونەکان", 22f, Ui.TEXT, bold = true))
        message?.let { root.addView(Ui.text(this, it, 14f, Ui.BAD), Ui.lp(-1, -2).apply { topMargin = d(6) }) }
        val usable = sheets.filter { it.rows.isNotEmpty() }
        if (usable.isEmpty()) return fail("✗ فایلەکە بەتاڵە")

        val body = Ui.vbox(this)
        root.addView(Ui.text(this, "شیت", 15f, Ui.ACCENT, bold = true), Ui.lp(-1, -2).apply { topMargin = d(10) })
        val sheetSp = spinner(usable.map { "${it.name} (${Ui.ku(it.rows.size)} ڕیز)" }) { buildMappingBody(body, usable[it]) }
        root.addView(sheetSp)
        root.addView(body)
        buildMappingBody(body, usable[0])
        root.addView(Ui.button(this, "پاشگەزبوونەوە", false) { if (plan?.rows?.isNotEmpty() == true) showPreview(plan!!) else finish() },
            Ui.lp(-1, -2).apply { topMargin = d(6) })
        setContentView(ScrollView(this).apply { setBackgroundColor(Ui.BG); addView(root) })
    }

    private fun buildMappingBody(body: LinearLayout, sheet: Table.Sheet) {
        val d = { v: Number -> Ui.dp(this, v) }
        body.removeAllViews()
        val auto = manual[sheet.name] ?: ExcelSync.detect(sheet, remembered())
        val rowsN = minOf(15, sheet.rows.size)
        body.addView(Ui.text(this, "ڕیزی سەردێڕ", 15f, Ui.ACCENT, bold = true), Ui.lp(-1, -2).apply { topMargin = d(10) })
        val fieldBox = Ui.vbox(this)
        val spinners = LinkedHashMap<String, Spinner>()
        var headerRow = auto?.headerRow ?: 0
        fun fillFields() {
            fieldBox.removeAllViews(); spinners.clear()
            val header = sheet.rows.getOrNull(headerRow).orEmpty()
            val ncol = sheet.rows.maxOf { it.size }
            val opts = listOf("— نییە —") + (0 until ncol).map { "${Table.colName(it)} · ${header.getOrElse(it) { "" }}" }
            val guess = if (auto != null && auto.headerRow == headerRow) auto.cols else ExcelSync.assign(header, remembered())
            for ((f, label) in ExcelSync.LABELS) {
                fieldBox.addView(Ui.text(this, label, 14f, Ui.MUTED), Ui.lp(-1, -2).apply { topMargin = d(6) })
                val sp = spinner(opts) {}
                sp.setSelection((guess[f] ?: -1) + 1)
                spinners[f] = sp; fieldBox.addView(sp)
            }
        }
        body.addView(spinner((0 until rowsN).map { r -> "${Ui.ku(r + 1)}: " + sheet.rows[r].filter { it.isNotBlank() }.take(4).joinToString(" | ") }) {
            headerRow = it; fillFields()
        }.apply { setSelection(headerRow) })
        body.addView(fieldBox)
        fillFields()
        body.addView(Ui.button(this, "✓ بەکارهێنان و بیرهێشتنەوە") {
            val header = sheet.rows.getOrNull(headerRow).orEmpty()
            val cols = spinners.mapValues { it.value.selectedItemPosition - 1 }.filterValues { it >= 0 }
            if (cols.isEmpty()) return@button
            val p = Prefs(this)
            ExcelSync.LABELS.keys.forEach { f -> p.putStr("xmap_$f", cols[f]?.let { ExcelSync.normH(header.getOrElse(it) { "" }) }.orEmpty()) }
            manual[sheet.name] = ExcelSync.Detection(sheet, headerRow, cols)
            recompute()
        }, Ui.lp(-1, -2).apply { topMargin = d(14) })
    }

    private fun spinner(items: List<String>, onPick: (Int) -> Unit) = Spinner(this).apply {
        adapter = object : ArrayAdapter<String>(this@ExcelImportActivity, android.R.layout.simple_spinner_item, items) {
            override fun getView(p: Int, v: View?, g: ViewGroup) = (super.getView(p, v, g) as TextView).apply { setTextColor(Ui.TEXT); textSize = 15f }
        }.apply { setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item) }
        background = Ui.bg(this@ExcelImportActivity, Ui.CARD, 12, 0xFF1F2A3A.toInt())
        setPadding(Ui.dp(context, 8), Ui.dp(context, 8), Ui.dp(context, 8), Ui.dp(context, 8))
        var first = true
        onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(a: AdapterView<*>?, v: View?, p: Int, id: Long) { if (first) first = false else onPick(p) }
            override fun onNothingSelected(a: AdapterView<*>?) {}
        }
    }
}
