package com.fawj3.cardreader.export

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.fawj3.cardreader.core.Family
import com.fawj3.cardreader.core.PageResult
import com.fawj3.cardreader.data.Files
import com.fawj3.cardreader.data.Repo
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Saves export files to Downloads/Fawj3 (new timestamped name every time) and offers the share sheet. */
class Exporter(private val ctx: Context) {
    data class Saved(val name: String, val uri: Uri, val shareUri: Uri, val mime: String)

    private fun stamp() = SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.US).format(Date())

    fun save(base: String, ext: String, mime: String, bytes: ByteArray): Saved = save(base, ext, mime) { it.write(bytes) }

    /** Streams into a private file first (no big byte arrays for 100-page exports), then copies to Downloads. */
    fun save(base: String, ext: String, mime: String, write: (java.io.OutputStream) -> Unit): Saved = saveAs("${base}_${stamp()}.$ext", mime, write)

    /** Saves under exactly [name] (Downloads may add « (1)» when it already exists). */
    fun saveAs(name: String, mime: String, write: (java.io.OutputStream) -> Unit): Saved {
        val shareDir = File(ctx.cacheDir, "share").apply { mkdirs() }
        shareDir.listFiles()?.filter { System.currentTimeMillis() - it.lastModified() > 86_400_000L }?.forEach { it.delete() }
        val shareFile = File(shareDir, name)
        shareFile.outputStream().buffered().use(write)
        val shareUri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", shareFile)
        val uri: Uri = if (Build.VERSION.SDK_INT >= 29) {
            val cv = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, name)
                put(MediaStore.Downloads.MIME_TYPE, mime)
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Fawj3")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val r = ctx.contentResolver
            val u = r.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv) ?: error("MediaStore insert failed")
            r.openOutputStream(u)!!.use { o -> shareFile.inputStream().use { it.copyTo(o) } }
            cv.clear(); cv.put(MediaStore.Downloads.IS_PENDING, 0); r.update(u, cv, null, null)
            u
        } else {
            val dir = File(ctx.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "Fawj3").apply { mkdirs() }
            val f = File(dir, name); shareFile.copyTo(f, true)
            Uri.fromFile(f)
        }
        return Saved(name, uri, shareUri, mime)
    }

    fun shareIntent(s: Saved): Intent = Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
        type = s.mime; putExtra(Intent.EXTRA_STREAM, s.shareUri); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }, s.name)

    fun ministry(fams: List<Family>) = save("ministry", "xlsx",
        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", MinistryExport.build(fams)
            .props(Ownership.xlsx(com.fawj3.cardreader.BuildConfig.VERSION_NAME, Repo.get(ctx).license.deviceCode)).toBytes())

    fun scanCheck(fams: List<Family>): Saved {
        val upn = Repo.get(ctx).upnList()
        val txt = ScanCheckExport.build(fams, { f -> f.info ?: upn?.match(f.peshmerga) })
        return save("scan_check_patch", "txt", "text/plain", txt.toByteArray())
    }

    fun csv(fams: List<Family>) = save("cards", "csv", "text/csv", TableExport.csv(fams))
    fun json(fams: List<Family>) = save("cards", "json", "application/json", TableExport.json(fams).toByteArray())
    fun debug(pages: List<PageResult>) = save("debug_ocr", "json", "application/json", TableExport.debug(pages).toByteArray())

    /** v4: one folder per guided profile with its dossier PDF (all cards, front + back) + index.json. */
    fun guidedZip(fams: List<Family>): Saved {
        val store = Repo.get(ctx).guided
        return save("family_cards", "zip", "application/zip") { out ->
            val people = JSONArray(); val used = HashSet<String>()
            ZipOutputStream(out).use { zip ->
                for (f in fams) {
                    val info = f.info ?: continue
                    val pdf = kotlinx.coroutines.runBlocking { store.dossierPdf(info.upn) }
                    var folder = ((if (info.zNo.isNotEmpty()) "ز" + info.zNo else info.upn) + " - " + info.name).replace(Regex("[/\\\\:*?\"<>|]"), " ").trim()
                    var k = 2; val base = folder
                    while (!used.add(folder)) folder = "$base ($k)".also { k++ }
                    val file = com.fawj3.cardreader.core.Guided.fileName(info)
                    zip.putNextEntry(ZipEntry("$folder/$file")); zip.write(pdf); zip.closeEntry()
                    people.put(JSONObject().put("k", info.upn).put("d", folder).put("f", JSONArray().put(JSONArray(listOf(file, "n")))))
                }
                zip.putNextEntry(ZipEntry("index.json"))
                zip.write(JSONObject().put("v", 1).put("app", "fawj3_scan").put("people", people).toString().toByteArray())
                zip.closeEntry()
            }
        }
    }

    /** One folder per peshmerga: `ز<no> - <full name>/فۆڕمی دەرماڵە.pdf` (the family's pages) + index.json. */
    fun pdfZip(job: Long, fams: List<Family>): Saved {
        val upn = Repo.get(ctx).upnList()
        return save("family_pdfs", "zip", "application/zip") { out -> writePdfZip(job, fams, upn, out) }
    }

    private fun writePdfZip(job: Long, fams: List<Family>, upn: com.fawj3.cardreader.core.UpnList?, out: java.io.OutputStream) {
        val people = JSONArray()
        val usedNames = HashSet<String>()
        ZipOutputStream(out).use { zip ->
            for (f in fams) {
                val pesh = f.peshmerga ?: continue
                val info = f.info ?: upn?.match(pesh)
                val pages = f.members.flatMap { listOf(it.backPage, it.frontPage) }.filter { it >= 0 }.distinct().sorted()
                if (pages.isEmpty()) continue
                val imgs = pages.mapNotNull { pg ->
                    val file = Files.pageImage(ctx, job, pg)
                    if (!file.exists()) return@mapNotNull null
                    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(file.path, o)
                    PdfWriter.Image(file.readBytes(), o.outWidth, o.outHeight)
                }
                if (imgs.isEmpty()) continue
                var folder = ("ز" + (info?.zNo?.ifEmpty { null } ?: "؟") + " - " + f.title.ifEmpty { Names.full(pesh) }).replace(Regex("[/\\\\:*?\"<>|]"), " ").trim()
                var k = 2; val base = folder
                while (!usedNames.add(folder)) folder = "$base ($k)".also { k++ }
                val file = "فۆڕمی دەرماڵە.pdf"
                zip.putNextEntry(ZipEntry("$folder/$file")); zip.write(PdfWriter.write(imgs, Ownership.pdf(com.fawj3.cardreader.BuildConfig.VERSION_NAME))); zip.closeEntry()
                people.put(JSONObject().put("k", f.upn.ifEmpty { info?.upn ?: pesh.nid }).put("d", folder)
                    .put("f", JSONArray().put(JSONArray(listOf(file, "n")))))
            }
            zip.putNextEntry(ZipEntry("index.json"))
            zip.write(JSONObject().put("v", 1).put("app", "fawj3_scan").put("people", people).toString().toByteArray())
            zip.closeEntry()
        }
    }
}
