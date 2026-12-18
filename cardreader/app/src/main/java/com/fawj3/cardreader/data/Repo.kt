package com.fawj3.cardreader.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.fawj3.cardreader.core.*
import com.fawj3.cardreader.export.UpnInfo
import com.fawj3.cardreader.export.XlsxReader
import com.fawj3.cardreader.ocr.Imaging
import com.fawj3.cardreader.work.Jobs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.withContext
import java.io.File

class Repo(private val ctx: Context) {
    val db = AppDb.get(ctx)
    val dao = db.jobs()
    val settings = Settings(ctx)

    /** Bumped whenever the name dictionary / UPN list / preferences change, so families re-assemble. */
    val listsVersion = MutableStateFlow(0)

    @Volatile private var dictCache: NameDictionary? = null
    @Volatile private var upnCache: UpnList? = null

    fun dictionary(): NameDictionary? = dictCache ?: Files.dictionary(ctx).takeIf { it.exists() }
        ?.readLines()?.filter { it.isNotBlank() }?.let { NameDictionary(it) }?.also { dictCache = it }

    fun upnList(): UpnList? = upnCache ?: Files.upnList(ctx).takeIf { it.exists() }?.readLines()?.map { l ->
        val c = l.split('\t'); UpnInfo(c.getOrElse(0) { "" }, c.getOrElse(1) { "" }, c.getOrElse(2) { "" }, c.getOrElse(3) { "" },
            c.getOrElse(4) { "" }, c.getOrElse(5) { "" }, c.getOrElse(6) { "" }, c.getOrElse(7) { "" })
    }?.let { UpnList(it) }?.also { upnCache = it }

    fun displayName(uri: Uri): String = ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
        if (it.moveToFirst()) it.getString(0) else null
    } ?: uri.lastPathSegment ?: "file"

    private fun readRows(uri: Uri): List<List<String>> {
        val name = displayName(uri).lowercase()
        return ctx.contentResolver.openInputStream(uri)!!.use { input ->
            if (name.endsWith(".xlsx")) XlsxReader.read(input).flatMap { it.rows }
            else UpnList.parseCsv(input.bufferedReader().readText())
        }
    }

    suspend fun importDictionary(uri: Uri): Int = withContext(Dispatchers.IO) {
        val rows = readRows(uri)
        val names = rows.flatMap { it }.map { CardText.cleanName(it) }.filter { it.length >= 2 }.distinct()
        Files.dictionary(ctx).writeText(names.joinToString("\n"))
        dictCache = null; listsVersion.value++
        dictionary()?.size ?: 0
    }

    suspend fun importUpn(uri: Uri): Int = withContext(Dispatchers.IO) {
        val list = UpnList.fromRows(readRows(uri))
        Files.upnList(ctx).writeText(list.entries.joinToString("\n") { e ->
            listOf(e.upn, e.name, e.nid, e.zNo, e.rank, e.group, e.unit, e.mobile).joinToString("\t") { it.replace('\t', ' ').replace('\n', ' ') }
        })
        upnCache = null; listsVersion.value++
        list.entries.size
    }

    fun clearLists() { Files.dictionary(ctx).delete(); Files.upnList(ctx).delete(); dictCache = null; upnCache = null; listsVersion.value++ }

    // ------------------------------------------------------------------ jobs
    suspend fun newPdfJob(uri: Uri): Long = withContext(Dispatchers.IO) {
        val id = dao.insert(JobEntity(title = displayName(uri).removeSuffix(".pdf"), sourceType = "pdf"))
        val f = Files.sourcePdf(ctx, id)
        ctx.contentResolver.openInputStream(uri)!!.use { i -> f.outputStream().use { i.copyTo(it) } }
        val n = Imaging.pdfPageCount(f)
        dao.setPageCount(id, n)
        dao.insertPages((0 until n).map { PageEntity(id, it) })
        Jobs.start(ctx, id); id
    }

    suspend fun newImagesJob(uris: List<Uri>): Long = withContext(Dispatchers.IO) {
        val id = dao.insert(JobEntity(title = "وێنە " + java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.US).format(java.util.Date()), sourceType = "images"))
        uris.forEachIndexed { i, u ->
            ctx.contentResolver.openInputStream(u)!!.use { inp -> Files.sourceImage(ctx, id, i).outputStream().use { inp.copyTo(it) } }
        }
        dao.setPageCount(id, uris.size)
        dao.insertPages(uris.indices.map { PageEntity(id, it) })
        Jobs.start(ctx, id); id
    }

    suspend fun newCameraJob(): Long = dao.insert(JobEntity(title = "کامێرا " + java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.US).format(java.util.Date()), sourceType = "camera"))

    /** Adds a captured photo to a camera job and processes it in the background. */
    suspend fun addCameraShot(job: Long, file: File) = withContext(Dispatchers.IO) {
        val n = dao.get(job)?.pageCount ?: 0
        file.renameTo(Files.sourceImage(ctx, job, n)) || run { file.copyTo(Files.sourceImage(ctx, job, n), true); file.delete() }
        dao.setPageCount(job, n + 1)
        dao.insertPages(listOf(PageEntity(job, n)))
        Jobs.start(ctx, job)
    }

    suspend fun deleteJob(id: Long) = withContext(Dispatchers.IO) {
        Jobs.stop(ctx, id)
        dao.deletePages(id); dao.deletePersonEdits(id); dao.deleteFamilyEdits(id); dao.delete(id)
        Files.jobDir(ctx, id).deleteRecursively()
    }

    suspend fun clearAll() = withContext(Dispatchers.IO) {
        Jobs.stopAll(ctx)
        db.clearAllTables()
        File(ctx.filesDir, "jobs").deleteRecursively()
        clearLists()
        settings.clear()
        ctx.cacheDir.deleteRecursively()
    }

    // ------------------------------------------------------------------ assembly
    fun pageResults(job: Long): Flow<List<PageResult>> = dao.pages(job).map { list ->
        list.filter { it.status == PageEntity.DONE }.mapNotNull { runCatching { Json.page(it.resultJson) }.getOrNull() }
    }

    fun families(job: Long): Flow<List<Family>> = combine(
        pageResults(job), dao.personEdits(job), dao.familyEdits(job), listsVersion,
    ) { pages, pe, fe, _ ->
        val pEdits = pe.associate { it.nid to Json.personEdit(it.json) }
        val fEdits = fe.associate { it.key to Json.familyEdit(it.json) }
        val fams = Assembler(dictionary(), settings.preferAi).build(pages, pEdits, fEdits)
        val upn = upnList()
        if (upn != null) for (f in fams) if (f.upn.isEmpty()) upn.match(f.peshmerga)?.let { info ->
            f.upn = info.upn; if (f.mobile.isEmpty()) f.mobile = info.mobile
        }
        fams
    }.flowOn(Dispatchers.Default)

    suspend fun editPerson(job: Long, nid: String, change: (PersonEdit) -> PersonEdit) {
        val cur = dao.personEdit(job, nid)?.let { Json.personEdit(it.json) } ?: PersonEdit(nid)
        dao.upsertPersonEdit(PersonEditEntity(job, nid, Json.personEdit(change(cur))))
    }

    suspend fun editFamily(job: Long, key: String, change: (FamilyEdit) -> FamilyEdit) {
        val cur = dao.familyEdit(job, key)?.let { Json.familyEdit(it.json) } ?: FamilyEdit(key)
        dao.upsertFamilyEdit(FamilyEditEntity(job, key, Json.familyEdit(change(cur))))
    }

    /** Stores names returned by Gemini into the page result. */
    suspend fun setAiNames(job: Long, page: Int, byNid: Map<String, FrontNames>) {
        val pe = dao.pagesNow(job).firstOrNull { it.page == page } ?: return
        val pr = Json.page(pe.resultJson) ?: return
        val upd = pr.copy(fronts = pr.fronts.map { f -> byNid[f.nid]?.let { f.copy(namesAi = it) } ?: f })
        dao.upsertPage(pe.copy(resultJson = Json.page(upd)))
    }

    companion object {
        @Volatile private var inst: Repo? = null
        fun get(ctx: Context): Repo = inst ?: synchronized(this) { inst ?: Repo(ctx.applicationContext).also { inst = it } }
    }
}
