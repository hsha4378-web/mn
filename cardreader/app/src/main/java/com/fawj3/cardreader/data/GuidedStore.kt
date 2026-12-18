package com.fawj3.cardreader.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import com.fawj3.cardreader.core.*
import com.fawj3.cardreader.export.PdfWriter
import com.fawj3.cardreader.export.UpnInfo
import com.fawj3.cardreader.ocr.Gemini
import com.fawj3.cardreader.ocr.Imaging
import com.fawj3.cardreader.ocr.PageProcessor
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * v4 guided capture: profiles (one per roster UPN) and their card slots, stored in Room;
 * card images in app-internal storage per UPN. Images never leave the phone, except the
 * name crops sent to Gemini when the user enabled it (wife / children only).
 */
class GuidedStore(private val ctx: Context, private val repo: Repo) {
    private val dao = repo.db.guided()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    // ------------------------------------------------------------------ mapping
    fun slot(e: SlotEntity): GuidedSlot {
        val page = runCatching { Json.page(e.readJson) }.getOrNull()
        val edits = runCatching { JSONObject(e.editsJson).let { o -> o.keys().asSequence().associateWith { o.getString(it) } } }.getOrDefault(emptyMap())
        return GuidedSlot(e.id, e.upn, SlotRole.of(e.role), e.ord, e.frontPath, e.backPath, page?.backs?.firstOrNull(), page?.fronts?.firstOrNull(), edits)
    }

    private fun entity(s: GuidedSlot) = SlotEntity(s.id, s.upn, s.role.code, s.order, s.frontPath, s.backPath, s.nid,
        if (s.back == null && s.front == null) "" else Json.page(PageResult(s.order, listOfNotNull(s.back), listOfNotNull(s.front), 0)),
        if (s.edits.isEmpty()) "" else JSONObject(s.edits).toString())

    private fun profile(e: ProfileEntity?) = e?.let { GuidedProfile(it.upn, it.setupDone, it.marriageDate, it.contractNo, it.mobile) }

    val profiles: Flow<Map<String, GuidedProfile>> = dao.profiles().map { l -> l.associate { it.upn to profile(it)!! } }
    val allSlots: Flow<Map<String, List<GuidedSlot>>> = dao.allSlots().map { l -> l.map(::slot).groupBy { it.upn } }
    fun profileFlow(upn: String): Flow<GuidedProfile?> = dao.profile(upn).map(::profile)
    fun slotsFlow(upn: String): Flow<List<GuidedSlot>> = dao.slots(upn).map { l -> l.map(::slot) }
    suspend fun slotNow(id: Long) = dao.slot(id)?.let(::slot)

    fun roster(upn: String): UpnInfo? = repo.upnList()?.entries?.firstOrNull { it.upn == upn }

    // ------------------------------------------------------------------ setup / slots
    suspend fun setup(upn: String, wives: Int, children: Int) {
        if (!repo.license.canWork()) throw LicenseExpired()
        dao.insertSlots(Guided.setupSlots(upn, wives, children).map(::entity))
        val p = dao.getProfile(upn) ?: ProfileEntity(upn)
        dao.upsertProfile(p.copy(setupDone = true, updatedAt = System.currentTimeMillis()))
    }

    suspend fun addChild(upn: String) { dao.insertSlots(listOf(entity(Guided.newChild(upn, dao.slotsNow(upn).map(::slot))))) }
    suspend fun addWife(upn: String) { dao.insertSlots(listOf(entity(Guided.newWife(upn, dao.slotsNow(upn).map(::slot))))) }

    suspend fun deleteSlot(id: Long) {
        val s = dao.slot(id) ?: return
        dao.deleteSlot(id)
        Files.guidedDir(ctx, s.upn).listFiles()?.filter { it.name.startsWith("slot_${id}_") }?.forEach { it.delete() }
    }

    suspend fun saveProfile(upn: String, marriageDate: String, contractNo: String, mobile: String) {
        val p = dao.getProfile(upn) ?: ProfileEntity(upn)
        dao.upsertProfile(p.copy(marriageDate = marriageDate.trim(), contractNo = contractDigits(contractNo), mobile = mobile.filter { it.isDigit() || it == '+' },
            updatedAt = System.currentTimeMillis()))
    }

    suspend fun saveEdits(id: Long, edits: Map<String, String>) {
        val s = slotNow(id) ?: return
        dao.updateSlot(entity(s.copy(edits = (s.edits + edits).filterValues { it.isNotBlank() })))
    }

    // ------------------------------------------------------------------ capture
    /** Result of reading one photo, shown on the confirm sheet before it is saved. */
    class Capture(val slotId: Long, val side: String, val back: BackRead?, val front: FrontRead?, val cardFile: File, val error: String?,
                  /** region → crop file (for the confirm sheet). */
                  val crops: Map<String, File>)

    private val processor by lazy { PageProcessor(ctx) }
    private val lock = kotlinx.coroutines.sync.Mutex()

    /** Reads [photo] as the [side] ("front" | "back") of slot [slotId] and runs every check. Nothing is saved yet. */
    suspend fun read(slotId: Long, side: String, photo: File): Capture = withContext(Dispatchers.Default) {
        if (!repo.license.canWork()) throw LicenseExpired()
        val s = slotNow(slotId) ?: error("slot")
        val tmp = File(Files.guidedDir(ctx, s.upn), "slot_${slotId}_${side}_new.jpg")
        val files = PageProcessor.CropFiles({ _, f -> Files.slotCrop(ctx, s.upn, slotId, f) }, { _ -> Files.slotCrop(ctx, s.upn, slotId, "names") })
        val bmp = Imaging.decodePhoto(photo, 2400)
        val read = try { lock.withLock { processor.readSingle(bmp, files, tmp) } } finally { bmp.recycle() }
        var back: BackRead? = null; var front: FrontRead? = null
        val err: String? = when (read) {
            is CardReader.Side.Back -> { back = read.read; if (side == "front") Guided.ERR_WRONG_SIDE_FRONT else Guided.acceptBack(read.read) }
            is CardReader.Side.Front -> { front = read.read; if (side == "back") Guided.ERR_WRONG_SIDE_BACK else Guided.frontMatchesBack(read.read, s.back) }
            else -> Guided.ERR_NOTHING
        } ?: run {
            // the other side already taken must be the same card
            if (back != null && s.front != null) Guided.frontMatchesBack(s.front, back) else null
        } ?: run {
            val nid = back?.mrz?.nid ?: front?.nid.orEmpty()
            Guided.checkPesh(s.role, nid, roster(s.upn)) ?: Guided.duplicate(nid, slotId, dao.byNid(nid).map(::slot))?.let { o ->
                Guided.errDuplicate((roster(o.upn)?.name ?: o.upn) + " — " + o.role.ku)
            }
        }
        val crops = HashMap<String, File>()
        if (read is CardReader.Side.Back || read is CardReader.Side.Front) {
            val regions = when (read) { is CardReader.Side.Back -> read.regions; is CardReader.Side.Front -> read.regions; else -> emptyMap() }
            val card = BitmapFactory.decodeFile(tmp.path)
            if (card != null) try {
                for ((name, r) in regions) {
                    if (name.startsWith("photo") || name.endsWith("ignore") || name.startsWith("labels") || name.startsWith("surname")) continue   // never the photo
                    val f = Files.slotCrop(ctx, s.upn, slotId, "${side}_$name")
                    val c = Imaging.crop(card, r.toBox(card.width, card.height, 0.05))
                    Imaging.saveJpeg(c, f, 85); c.recycle(); crops[name] = f
                }
            } finally { card.recycle() }
        }
        Capture(slotId, side, back, front, tmp, err, crops)
    }

    /** «✔ ڕاستە»: keeps the image and the reading. */
    suspend fun commit(c: Capture, edits: Map<String, String> = emptyMap()) {
        val s = slotNow(c.slotId) ?: return
        val final = Files.slotSide(ctx, s.upn, s.id, c.side)
        if (c.cardFile.exists()) { final.delete(); c.cardFile.renameTo(final) }
        val n = if (c.side == "back") s.copy(back = c.back, backPath = final.path) else s.copy(front = c.front, frontPath = final.path)
        dao.updateSlot(entity(n.copy(edits = (n.edits + edits).filterValues { it.isNotBlank() })))
        if (c.side == "front" && s.role != SlotRole.PESH) askGemini(s.id)
    }

    fun discard(c: Capture) { c.cardFile.delete() }

    /** Wife / child names: Gemini reads the stacked name crops (never the photo, number or MRZ) with what is known. */
    private fun askGemini(slotId: Long) = scope.launch {
        val st = repo.settings
        if (!st.geminiReady || !repo.license.canWork()) return@launch
        val s = slotNow(slotId) ?: return@launch
        val f = s.front ?: return@launch
        val stacked = Files.slotCrop(ctx, s.upn, slotId, "names").takeIf { it.exists() } ?: return@launch
        val info = roster(s.upn)
        val words = CardText.normalizeName(info?.name.orEmpty()).split(' ').filter { it.isNotEmpty() }
        val dict = repo.dictionary()
        val mrz = s.back?.mrz?.name.orEmpty()
        val cx = Gemini.CardContext(mrzName = mrz, sex = s.back?.mrz?.sex.orEmpty(), birthYear = s.back?.mrz?.birth?.take(4).orEmpty(),
            peshmerga = info?.name.orEmpty(),
            expectedFather = if (s.role == SlotRole.CHILD) words.getOrElse(0) { "" } else "",
            expectedGrandfather = if (s.role == SlotRole.CHILD) words.getOrElse(1) { "" } else "",
            candidates = mapOf("name" to dict.candidates(f.names?.name.orEmpty(), mrz.ifEmpty { null }, emptyList(), 30)))
        val bmp = BitmapFactory.decodeFile(stacked.path) ?: return@launch
        val ans = try { runCatching { Gemini(st.geminiKey, st.geminiModel).readCard(bmp, cx) }.getOrNull() } finally { bmp.recycle() } ?: return@launch
        val now = slotNow(slotId) ?: return@launch
        val nf = now.front ?: return@launch
        dao.updateSlot(entity(now.copy(front = nf.copy(namesAi = ans.names.copy(engine = "gemini"),
            aiStatus = listOf("name", "father", "grandfather", "mother", "mother_father").associateWith { if (it in ans.unreadable) "fail" else "ok" }))))
    }

    // ------------------------------------------------------------------ families / documents
    suspend fun family(upn: String): Family? = withContext(Dispatchers.Default) {
        val info = roster(upn) ?: return@withContext null
        Guided.family(info, profile(dao.getProfile(upn)), dao.slotsNow(upn).map(::slot), repo.dictionary(), repo.settings.preferAi)
    }

    suspend fun families(upns: List<String>): List<Family> = upns.mapNotNull { family(it) }.filter { it.members.isNotEmpty() }

    /**
     * «📄 PDFی دۆسیە»: every card of the family, front and back side by side, one person per row
     * (4 rows per A4 page), plain sRGB JPEG pages.
     */
    suspend fun dossierPdf(upn: String): ByteArray = withContext(Dispatchers.IO) {
        val info = roster(upn)
        val slots = dao.slotsNow(upn).map(::slot).filter { it.frontPath.isNotEmpty() || it.backPath.isNotEmpty() }
        val pw = 1240; val ph = 1754; val margin = 50; val rowsPerPage = 4
        val cardW = (pw - margin * 3) / 2; val cardH = (cardW / 1.586).toInt(); val rowH = (ph - margin * 2 - 70) / rowsPerPage
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK; textSize = 26f; textAlign = Paint.Align.RIGHT }
        val title = Paint(text).apply { textSize = 32f; isFakeBoldText = true }
        val images = ArrayList<PdfWriter.Image>()
        val counts = HashMap<SlotRole, Int>()
        slots.chunked(rowsPerPage).forEach { chunk ->
            val page = Bitmap.createBitmap(pw, ph, Bitmap.Config.ARGB_8888)
            val cv = Canvas(page); cv.drawColor(Color.WHITE)
            cv.drawText(info?.name.orEmpty() + "   " + (info?.upn ?: upn), (pw - margin).toFloat(), (margin + 30).toFloat(), title)
            chunk.forEachIndexed { i, s ->
                val idx = counts.getOrDefault(s.role, 0); counts[s.role] = idx + 1
                val top = margin + 70 + i * rowH
                cv.drawText(s.label(idx) + (if (s.nid.isNotEmpty()) "  ·  " + s.nid else ""), (pw - margin).toFloat(), (top + 28).toFloat(), text)
                listOf(s.frontPath, s.backPath).forEachIndexed { k, path ->
                    // front on the right (RTL reading order), back on the left
                    val x = if (k == 0) pw - margin - cardW else margin
                    val dst = Rect(x, top + 40, x + cardW, top + 40 + cardH)
                    val b = path.takeIf { it.isNotEmpty() }?.let { BitmapFactory.decodeFile(it) }
                    if (b != null) { cv.drawBitmap(b, null, dst, null); b.recycle() }
                    else cv.drawRect(dst, Paint().apply { style = Paint.Style.STROKE; color = Color.LTGRAY; strokeWidth = 3f })
                }
            }
            val bos = ByteArrayOutputStream()
            page.compress(Bitmap.CompressFormat.JPEG, 85, bos); page.recycle()
            images += PdfWriter.Image(bos.toByteArray(), pw, ph)
        }
        PdfWriter.write(images, com.fawj3.cardreader.export.Ownership.pdf(com.fawj3.cardreader.BuildConfig.VERSION_NAME))
    }
}
