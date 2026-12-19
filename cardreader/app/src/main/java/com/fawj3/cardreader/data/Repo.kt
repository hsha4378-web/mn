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
    val license = Licensing(ctx, settings)
    val guided by lazy { GuidedStore(ctx, this) }

    /** Bumped whenever the name dictionary / UPN list / preferences change, so families re-assemble. */
    val listsVersion = MutableStateFlow(0)

    @Volatile private var dictCache: NameDictionary? = null
    @Volatile private var upnCache: UpnList? = null

    /** The unit's name list (assets/kurdish_names_fawj3.json) + the user's own imported names + roster names. */
    fun dictionary(): NameDictionary = dictCache ?: synchronized(this) {
        dictCache ?: run {
            val base = runCatching { NameDictionary.fromJson(ctx.assets.open("kurdish_names_fawj3.json").bufferedReader().readText()) }.getOrDefault(emptyMap())
            val own = Files.dictionary(ctx).takeIf { it.exists() }?.readLines()?.filter { it.isNotBlank() }.orEmpty()
            val roster = upnList()?.entries?.map { it.name }.orEmpty()
            NameDictionary(base + (own + roster).associateWith { (base[it] ?: 0) + 1 })
        }.also { dictCache = it }
    }

    /** The roster from Room (cached). */
    fun upnList(): UpnList? {
        upnCache?.let { return it.takeIf { l -> l.entries.isNotEmpty() } }
        val l = kotlinx.coroutines.runBlocking(Dispatchers.IO) {
            migrateRoster()
            UpnList(db.roster().all().map { UpnInfo(it.upn, it.name, it.nid, it.zNo, it.rank, it.grp, it.unit, it.mobile) })
        }
        upnCache = l
        return l.takeIf { it.entries.isNotEmpty() }
    }

    /** v1 kept the list in lists/upn.tsv: move it into the Room roster table once. */
    private suspend fun migrateRoster() {
        val f = Files.upnList(ctx)
        if (!f.exists()) return
        val list = f.readLines().filter { it.isNotBlank() }.map { l ->
            val c = l.split('\t'); RosterEntity(c.getOrElse(0) { "" }, c.getOrElse(1) { "" }, c.getOrElse(2) { "" }, c.getOrElse(3) { "" },
                c.getOrElse(4) { "" }, c.getOrElse(5) { "" }, c.getOrElse(6) { "" }, c.getOrElse(7) { "" })
        }
        if (db.roster().count() == 0) db.roster().insert(list.distinctBy { it.nid to it.upn })
        f.delete()
    }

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
        names.size
    }

    suspend fun importUpn(uri: Uri): Int = withContext(Dispatchers.IO) {
        val list = UpnList.fromRows(readRows(uri))
        db.roster().replace(list.entries.map { e -> RosterEntity(e.upn, e.name, e.nid, e.zNo, e.rank, e.group, e.unit, e.mobile) }
            .distinctBy { it.nid to it.upn })
        Files.upnList(ctx).delete()
        upnCache = null; dictCache = null; listsVersion.value++
        list.entries.size
    }

    fun clearLists() {
        Files.dictionary(ctx).delete(); Files.upnList(ctx).delete()
        kotlinx.coroutines.runBlocking(Dispatchers.IO) { db.roster().clear() }
        dictCache = null; upnCache = null; listsVersion.value++
    }

    // ------------------------------------------------------------------ jobs
    suspend fun newPdfJob(uri: Uri): Long = withContext(Dispatchers.IO) {
        if (!license.canWork()) throw LicenseExpired()
        val id = dao.insert(JobEntity(title = displayName(uri).removeSuffix(".pdf"), sourceType = "pdf"))
        val f = Files.sourcePdf(ctx, id)
        ctx.contentResolver.openInputStream(uri)!!.use { i -> f.outputStream().use { i.copyTo(it) } }
        val n = Imaging.pdfPageCount(f)
        dao.setPageCount(id, n)
        dao.insertPages((0 until n).map { PageEntity(id, it) })
        Jobs.start(ctx, id); id
    }

    suspend fun newImagesJob(uris: List<Uri>): Long = withContext(Dispatchers.IO) {
        if (!license.canWork()) throw LicenseExpired()
        val id = dao.insert(JobEntity(title = "وێنە " + java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.US).format(java.util.Date()), sourceType = "images"))
        uris.forEachIndexed { i, u ->
            ctx.contentResolver.openInputStream(u)!!.use { inp -> Files.sourceImage(ctx, id, i).outputStream().use { inp.copyTo(it) } }
        }
        dao.setPageCount(id, uris.size)
        dao.insertPages(uris.indices.map { PageEntity(id, it) })
        Jobs.start(ctx, id); id
    }

    suspend fun newCameraJob(): Long = if (!license.canWork()) throw LicenseExpired() else dao.insert(JobEntity(title = "کامێرا " + java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.US).format(java.util.Date()), sourceType = "camera"))

    /** Adds a captured photo to a camera job and processes it in the background. */
    suspend fun addCameraShot(job: Long, file: File) = withContext(Dispatchers.IO) {
        if (!license.canWork()) throw LicenseExpired()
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
        Assembler(dictionary(), settings.preferAi, upnList()).build(pages, pEdits, fEdits)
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
    suspend fun setAiNames(job: Long, page: Int, byNid: Map<String, FrontNames>, status: Map<String, Map<String, String>> = emptyMap()) {
        val pe = dao.pagesNow(job).firstOrNull { it.page == page } ?: return
        val pr = Json.page(pe.resultJson) ?: return
        val upd = pr.copy(fronts = pr.fronts.map { f -> byNid[f.nid]?.let { f.copy(namesAi = it, aiStatus = status[f.nid] ?: f.aiStatus) } ?: f })
        dao.upsertPage(pe.copy(resultJson = Json.page(upd)))
    }

    companion object {
        @Volatile private var inst: Repo? = null
        fun get(ctx: Context): Repo = inst ?: synchronized(this) { inst ?: Repo(ctx.applicationContext).also { inst = it } }
    }
}
