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
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import org.xmlpull.v1.XmlPullParser
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import java.util.zip.ZipInputStream

/** Reads the first sheet of .xlsx, or a .csv / .txt table, without any library. */
object Table {
    fun read(bytes: ByteArray): List<List<String>> {
        if (bytes.size > 4 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()) return xlsx(bytes)
        if (bytes.size > 4 && bytes[0] == 0xD0.toByte() && bytes[1] == 0xCF.toByte())
            throw IllegalArgumentException("فایلی .xls ی کۆن پشتگیری ناکرێت — لە Excel وەک .xlsx یان .csv پاشەکەوتی بکە")
        return csv(decode(bytes))
    }

    private fun decode(b: ByteArray): String {
        val dec = Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
        return try { dec.decode(ByteBuffer.wrap(b)).toString() } catch (e: Exception) {
            String(b, charset("windows-1256")) // Arabic Excel CSV
        }.removePrefix("﻿")
    }

    private fun csv(text: String): List<List<String>> {
        val first = text.lineSequence().firstOrNull().orEmpty()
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

    private fun xlsx(bytes: ByteArray): List<List<String>> {
        val files = HashMap<String, ByteArray>()
        ZipInputStream(bytes.inputStream()).use { z ->
            while (true) {
                val e = z.nextEntry ?: break
                if (e.name == "xl/sharedStrings.xml" || e.name.startsWith("xl/worksheets/sheet")) files[e.name] = z.readBytes()
            }
        }
        val shared = ArrayList<String>()
        files["xl/sharedStrings.xml"]?.let { b ->
            val p = parser(b); val sb = StringBuilder(); var inSi = false
            while (p.next() != XmlPullParser.END_DOCUMENT) {
                if (p.eventType == XmlPullParser.START_TAG && p.name == "si") { inSi = true; sb.clear() }
                else if (p.eventType == XmlPullParser.START_TAG && p.name == "rPh") skip(p) // phonetic hints
                else if (p.eventType == XmlPullParser.TEXT && inSi) sb.append(p.text)
                else if (p.eventType == XmlPullParser.END_TAG && p.name == "si") { inSi = false; shared += sb.toString() }
            }
        }
        val sheetName = files.keys.filter { it.startsWith("xl/worksheets/sheet") }
            .minByOrNull { it.filter(Char::isDigit).toIntOrNull() ?: 999 } ?: throw IllegalArgumentException("هیچ شیتێک نییە")
        val p = parser(files[sheetName]!!)
        val rows = ArrayList<List<String>>()
        var row = HashMap<Int, String>(); var col = 0; var type = ""; val v = StringBuilder(); var inV = false
        while (p.next() != XmlPullParser.END_DOCUMENT) {
            when (p.eventType) {
                XmlPullParser.START_TAG -> when (p.name) {
                    "row" -> row = HashMap()
                    "c" -> { col = colIndex(p.getAttributeValue(null, "r")) ?: (row.keys.maxOrNull()?.plus(1) ?: 0); type = p.getAttributeValue(null, "t") ?: ""; v.clear() }
                    "v", "t" -> inV = true
                }
                XmlPullParser.TEXT -> if (inV) v.append(p.text)
                XmlPullParser.END_TAG -> when (p.name) {
                    "v", "t" -> inV = false
                    "c" -> {
                        val raw = v.toString()
                        row[col] = when (type) {
                            "s" -> shared.getOrElse(raw.trim().toIntOrNull() ?: -1) { "" }
                            "b" -> if (raw == "1") "1" else "0"
                            "str", "inlineStr" -> raw
                            else -> raw.toDoubleOrNull()?.let { if (it % 1.0 == 0.0 && kotlin.math.abs(it) < 1e15) it.toLong().toString() else it.toString() } ?: raw
                        }.trim()
                    }
                    "row" -> if (row.values.any { it.isNotBlank() }) {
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

    private fun skip(p: XmlPullParser) { var depth = 1; while (depth > 0) when (p.next()) { XmlPullParser.START_TAG -> depth++; XmlPullParser.END_TAG -> depth-- } }

    private fun colIndex(ref: String?): Int? {
        if (ref.isNullOrEmpty()) return null
        var n = 0
        for (ch in ref) { if (ch in 'A'..'Z') n = n * 26 + (ch - 'A' + 1) else break }
        return if (n == 0) null else n - 1
    }

    fun colName(i: Int): String { var n = i + 1; val sb = StringBuilder(); while (n > 0) { sb.insert(0, 'A' + (n - 1) % 26); n = (n - 1) / 26 }; return sb.toString() }
}

/** Column-mapping screen for مووچە / ئابوونە / بار / مانگ. The chosen columns are remembered by header text. */
class ExcelImportActivity : Activity() {
    private var rows: List<List<String>> = emptyList()
    private val spinners = HashMap<String, Spinner>()
    private lateinit var keyType: Spinner
    private lateinit var preview: TextView

    // key -> label, guess words
    private val targets = listOf(
        Triple("key", "ستوونی ناسینەوە", listOf("upn", "ڕەقەم", "رقم", "موحد", "ز", "زنجیرە", "mobile", "phone", "ژمارە", "هاتف", "موبايل")),
        Triple("salary", "مووچە", listOf("مووچە", "موچە", "راتب", "salary", "مبلغ الراتب")),
        Triple("subAmount", "ئابوونە (بڕ)", listOf("ئابوونە", "ابوونە", "اشتراك", "subscription", "amount")),
        Triple("subStatus", "بار (دراوە / نەدراوە)", listOf("بار", "حالة", "status", "دراوە", "paid")),
        Triple("subMonth", "مانگ", listOf("مانگ", "شهر", "month")),
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val uri: Uri = intent.data ?: return finish()
        rows = try {
            Table.read(contentResolver.openInputStream(uri)!!.use { it.readBytes() })
        } catch (e: Exception) {
            AlertDialog.Builder(this).setMessage("✗ فایلەکە نەخوێندرایەوە\n${e.message}").setPositiveButton("باشە") { _, _ -> finish() }
                .setCancelable(false).show()
            return
        }
        if (rows.size < 2) {
            AlertDialog.Builder(this).setMessage("✗ فایلەکە بەتاڵە").setPositiveButton("باشە") { _, _ -> finish() }.show(); return
        }
        build()
    }

    private fun build() {
        val d = { v: Number -> Ui.dp(this, v) }
        val prefs = Prefs(this)
        val header = rows[0]
        val ncol = rows.maxOf { it.size }
        val options = listOf("— هیچ —") + (0 until ncol).map { "${Table.colName(it)} · ${header.getOrElse(it) { "" }}" }

        val root = Ui.vbox(this).apply { setBackgroundColor(Ui.BG); setPadding(d(16), d(16), d(16), d(24)) }
        root.addView(Ui.text(this, "📊 هێنانی مووچە و ئابوونە", 22f, Ui.TEXT, bold = true))
        root.addView(Ui.text(this, "${Ui.ku(rows.size - 1)} ڕیز. ڕیزی یەکەم وەک سەردێڕ دادەنرێت. ستوونەکان دیاری بکە:", 14f, Ui.MUTED),
            Ui.lp(-1, -2).apply { topMargin = d(4) })

        root.addView(Ui.text(this, "ناسینەوە بە", 15f, Ui.ACCENT, bold = true), Ui.lp(-1, -2).apply { topMargin = d(14) })
        keyType = spinner(listOf("UPN", "ز", "ژمارەی مۆبایل"))
        keyType.setSelection(prefs.getStr("map_keyType").toIntOrNull() ?: 0)
        root.addView(keyType, Ui.lp(-1, -2))

        for ((k, label, words) in targets) {
            root.addView(Ui.text(this, label, 15f, Ui.ACCENT, bold = true), Ui.lp(-1, -2).apply { topMargin = d(12) })
            val sp = spinner(options)
            val remembered = prefs.getStr("map_$k")
            var idx = if (remembered.isNotEmpty()) header.indexOfFirst { it.trim() == remembered } else -1
            if (idx < 0) idx = header.indexOfFirst { h -> val n = ContactRepo.normName(h); words.any { w -> n == w || (w.length > 1 && n.contains(w)) } }
            sp.setSelection(idx + 1)
            spinners[k] = sp
            root.addView(sp, Ui.lp(-1, -2))
        }
        // guess the key type from the chosen key column the first time
        if (prefs.getStr("map_keyType").isEmpty()) {
            val h = ContactRepo.normName(header.getOrElse(spinners["key"]!!.selectedItemPosition - 1) { "" })
            keyType.setSelection(when { h.contains("upn") || h.contains("رقم") || h.contains("ڕەقەم") -> 0; h == "ز" || h.contains("زنجیر") -> 1; h.isEmpty() -> 0; else -> 2 })
        }

        preview = Ui.text(this, "", 13f, Ui.MUTED).apply { setTextIsSelectable(true) }
        root.addView(Ui.text(this, "نموونە:", 15f, Ui.ACCENT, bold = true), Ui.lp(-1, -2).apply { topMargin = d(14) })
        root.addView(preview)
        updatePreview()

        val br = Ui.hbox(this).apply { setPadding(0, d(16), 0, 0) }
        br.addView(Ui.button(this, "✓ هێنان") { run() }, Ui.lp(0, -2, 1f, d(3)))
        br.addView(Ui.button(this, "پاشگەزبوونەوە", false) { finish() }, Ui.lp(0, -2, 1f, d(3)))
        root.addView(br)
        setContentView(ScrollView(this).apply { setBackgroundColor(Ui.BG); addView(root) })
    }

    private fun spinner(items: List<String>) = Spinner(this).apply {
        adapter = object : ArrayAdapter<String>(this@ExcelImportActivity, android.R.layout.simple_spinner_item, items) {
            override fun getView(p: Int, v: View?, g: ViewGroup) = (super.getView(p, v, g) as TextView).apply { setTextColor(Ui.TEXT); textSize = 16f }
        }.apply { setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item) }
        background = Ui.bg(this@ExcelImportActivity, Ui.CARD, 12, 0xFF1F2A3A.toInt())
        setPadding(Ui.dp(context, 8), Ui.dp(context, 10), Ui.dp(context, 8), Ui.dp(context, 10))
        onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(a: AdapterView<*>?, v: View?, p: Int, id: Long) { if (::preview.isInitialized) updatePreview() }
            override fun onNothingSelected(a: AdapterView<*>?) {}
        }
    }

    private fun col(k: String) = (spinners[k]?.selectedItemPosition ?: 0) - 1

    private fun updatePreview() {
        preview.text = rows.drop(1).take(3).joinToString("\n") { r ->
            targets.mapNotNull { (k, label, _) -> col(k).takeIf { it >= 0 }?.let { "$label: ${r.getOrElse(it) { "" }}" } }.joinToString(" | ")
        }
    }

    private fun run() {
        val keyCol = col("key")
        if (keyCol < 0) return AlertDialog.Builder(this).setMessage("ستوونی ناسینەوە دیاری بکە").setPositiveButton("باشە", null).show().let { }
        val fieldsCols = targets.drop(1).map { it.first to col(it.first) }.filter { it.second >= 0 }
        if (fieldsCols.isEmpty()) return AlertDialog.Builder(this).setMessage("لانیکەم یەک ستوون (مووچە یان ئابوونە) دیاری بکە").setPositiveButton("باشە", null).show().let { }

        // remember the mapping by header text
        val prefs = Prefs(this); val header = rows[0]
        prefs.putStr("map_keyType", keyType.selectedItemPosition.toString())
        targets.forEach { (k, _, _) -> prefs.putStr("map_$k", col(k).let { if (it >= 0) header.getOrElse(it) { "" }.trim() else "" }) }

        val kt = keyType.selectedItemPosition
        var updated = 0; var skipped = 0
        ContactRepo.modify(this) { list ->
            val visible = list.filter { !it.deleted }
            for (r in rows.drop(1)) {
                val key = r.getOrElse(keyCol) { "" }.trim()
                if (key.isEmpty()) { skipped++; continue }
                val kd = ContactRepo.digits(key)
                val hits = when (kt) {
                    0 -> visible.filter { it.upn.isNotBlank() && (it.upn == key || (kd.isNotEmpty() && ContactRepo.digits(it.upn) == kd)) }
                    1 -> visible.filter { it.z.isNotBlank() && ContactRepo.digits(it.z) == kd }
                    else -> { val n = ContactRepo.norm(key); if (n.length < 7) emptyList() else visible.filter { c -> c.phones.any { ContactRepo.norm(it) == n } } }
                }
                if (hits.isEmpty()) { skipped++; continue }
                for (c in hits) for ((k, i) in fieldsCols) {
                    val v = r.getOrElse(i) { "" }.trim()
                    if (v.isEmpty()) continue
                    when (k) { "salary" -> c.salary = v; "subAmount" -> c.subAmount = v; "subStatus" -> c.subStatus = v; "subMonth" -> c.subMonth = v }
                }
                updated += hits.size
            }
        }
        AlertDialog.Builder(this).setTitle("✓ تەواو")
            .setMessage("زیادکراو: ٠\nنوێکراوە: ${Ui.ku(updated)}\nپەڕێنراو (نەدۆزرایەوە): ${Ui.ku(skipped)}")
            .setPositiveButton("باشە") { _, _ -> setResult(RESULT_OK); finish() }.setCancelable(false).show()
    }
}
