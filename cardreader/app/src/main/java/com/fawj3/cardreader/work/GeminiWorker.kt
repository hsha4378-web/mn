package com.fawj3.cardreader.work

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.fawj3.cardreader.core.*
import com.fawj3.cardreader.data.Files
import com.fawj3.cardreader.data.Json
import com.fawj3.cardreader.data.PageEntity
import com.fawj3.cardreader.data.Repo
import com.fawj3.cardreader.ocr.Gemini
import com.fawj3.cardreader.ocr.Imaging
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/**
 * Upgrades names with Gemini in the background (spec v2 §3): one request per card front with
 * only its name-value crops, the known context in the prompt (MRZ name, sex, birth year,
 * roster name, expected father/grandfather, 30 dictionary candidates per field), then a
 * post-check; a field that fails is retried once with a 1.5× crop, then flagged.
 * Resumable: a front already answered is skipped. Backs off on 429.
 */
class GeminiWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    private fun first(s: String) = s.trim().split(' ').firstOrNull().orEmpty()

    override suspend fun doWork(): Result {
        val job = inputData.getLong("job", -1)
        val repo = Repo.get(applicationContext)
        val s = repo.settings
        if (!s.geminiReady || !repo.license.canWork()) return Result.success()
        val api = Gemini(s.geminiKey, s.geminiModel)
        val status = applicationContext.getSharedPreferences("ai_status", Context.MODE_PRIVATE)
        status.edit().putString("err", "").apply()
        val ctx = applicationContext
        val dict = repo.dictionary()

        // who is who (roles, roster) from the current assembly
        val fams = repo.families(job).first()
        val byFront = HashMap<Pair<Int, String>, Pair<Person, Family>>()
        for (f in fams) for (p in f.members) p.frontNid?.let { byFront[p.frontPage to it] = p to f }

        data class Item(val page: Int, val front: FrontRead)
        val todo = repo.dao.pagesNow(job).filter { it.status == PageEntity.DONE }.flatMap { pe ->
            (Json.page(pe.resultJson)?.fronts ?: emptyList()).filter { it.namesAi == null }.map { Item(pe.page, it) }
        }.filter { Files.nameCrop(ctx, job, it.page, it.front.nid).exists() }

        var done = 0
        for (it in todo) {
            if (isStopped) return Result.success()
            val (person, fam) = byFront[it.page to it.front.nid] ?: (null to null)
            val cc = context(it.front, person, fam, dict)
            var tries = 0
            while (true) {
                try {
                    val (names, st) = withContext(Dispatchers.IO) { readOne(api, job, it.page, it.front, cc) }
                    repo.setAiNames(job, it.page, mapOf(it.front.nid to names), mapOf(it.front.nid to st))
                    break
                } catch (e: Gemini.RateLimited) {
                    if (++tries > 6) return Result.retry()
                    delay(minOf(120, maxOf(e.retryAfterSec, 10 * tries)) * 1000L)
                } catch (e: Gemini.ApiError) {
                    status.edit().putString("err", "${e.code}: ${e.message}").apply()
                    return Result.failure()
                } catch (e: java.io.IOException) {
                    if (++tries > 3) return Result.retry()
                    delay(5000L * tries)
                } catch (e: org.json.JSONException) {
                    break   // unusable answer: keep the offline reading
                }
            }
            done++
            setProgress(workDataOf("done" to done, "total" to todo.size))
            delay(4500)   // ≈ 13 requests / minute – inside the free tier
        }
        return Result.success()
    }

    private fun context(f: FrontRead, p: Person?, fam: Family?, dict: NameDictionary?): Gemini.CardContext {
        val pesh = fam?.peshmerga
        val roster = fam?.info?.name?.let { CardText.normalizeName(it).split(' ').filter { w -> w.isNotEmpty() } } ?: emptyList()
        val isChild = p?.role == Role.CHILD && pesh != null
        val isPesh = p != null && p === pesh
        val expFather = when { isChild -> pesh!!.firstName; isPesh -> roster.getOrNull(1).orEmpty(); else -> "" }
        val expGrand = when { isChild -> first(pesh!!.father); isPesh -> roster.getOrNull(2).orEmpty(); else -> "" }
        val off = f.names ?: FrontNames()
        val cands = if (dict == null) emptyMap() else mapOf(
            "name" to dict.candidates(first(off.name), p?.mrzName, roster, 30),
            "father" to dict.candidates(first(off.father), if (isChild) pesh!!.mrzName else null, listOfNotNull(expFather.ifEmpty { null }) + roster, 30),
            "grandfather" to dict.candidates(first(off.grand), null, listOfNotNull(expGrand.ifEmpty { null }) + roster, 30),
            "mother" to dict.candidates(first(off.mother), if (isChild) fam!!.wife?.mrzName else null, listOfNotNull(fam?.wife?.firstName), 30),
            "mother_father" to dict.candidates(first(off.motherFather), null, emptyList(), 30),
        )
        return Gemini.CardContext(p?.mrzName.orEmpty(), p?.sex.orEmpty(), p?.birth?.take(4).orEmpty(),
            fam?.info?.name ?: pesh?.let { listOf(it.name, it.father, it.grand).joinToString(" ").trim() }.orEmpty(), expFather, expGrand, cands)
    }

    /** Post-check of one field (§3/§5). */
    private fun passes(field: String, v: String, c: Gemini.CardContext): Boolean {
        val w = first(CardText.normalizeName(v))
        if (w.isEmpty()) return field == "mother_father"
        return when (field) {
            "name" -> c.mrzName.isEmpty() || Translit.mrzAgrees(w, c.mrzName)
            "father" -> c.expectedFather.isEmpty() || Fuzzy.close(w, c.expectedFather)
            "grandfather" -> c.expectedGrandfather.isEmpty() || Fuzzy.close(w, c.expectedGrandfather)
            else -> true
        }
    }

    private fun readOne(api: Gemini, job: Long, page: Int, f: FrontRead, c: Gemini.CardContext): Pair<FrontNames, Map<String, String>> {
        val ctx = applicationContext
        val hasFields = Files.fieldCrop(ctx, job, page, f.nid, "name").exists()
        val stacked = BitmapFactory.decodeFile(Files.nameCrop(ctx, job, page, f.nid).path) ?: throw java.io.IOException("crop")
        try {
            if (!hasFields) return (api.read(listOf(stacked)).firstOrNull() ?: FrontNames(engine = "gemini")) to emptyMap()
            val ans = api.readCard(stacked, c)
            val v = mutableMapOf("name" to ans.names.name, "father" to ans.names.father, "grandfather" to ans.names.grand,
                "mother" to ans.names.mother, "mother_father" to ans.names.motherFather)
            val st = HashMap<String, String>()
            for (field in v.keys.toList()) {
                if (passes(field, v[field]!!, c) && field !in ans.unreadable) { st[field] = "ok"; continue }
                // retry once with a 1.5× crop of only that field
                val file = Files.fieldCrop(ctx, job, page, f.nid, field)
                val crop = BitmapFactory.decodeFile(file.path)
                if (crop == null) { st[field] = "fail"; continue }
                val big: Bitmap = Imaging.scale(crop, 1.5f); crop.recycle()
                Thread.sleep(4500)
                val again = try { api.readField(big, field, c) } finally { big.recycle() }
                if (passes(field, again, c) && again.isNotBlank()) { v[field] = again; st[field] = "ok" }
                else { if (v[field].isNullOrBlank()) v[field] = again; st[field] = "fail" }
            }
            return FrontNames(v["name"]!!, v["father"]!!, v["grandfather"]!!, v["mother"]!!, v["mother_father"]!!, null, "gemini",
                ans.names.confidence) to st
        } finally { stacked.recycle() }
    }
}
