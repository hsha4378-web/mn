package com.fawj3.cardreader.work

import android.content.Context
import android.graphics.BitmapFactory
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.fawj3.cardreader.core.FrontNames
import com.fawj3.cardreader.data.Files
import com.fawj3.cardreader.data.Json
import com.fawj3.cardreader.data.PageEntity
import com.fawj3.cardreader.data.Repo
import com.fawj3.cardreader.ocr.Gemini
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Upgrades names with Gemini in the background, one request at a time (free-tier friendly),
 * a few name crops per request, backing off on 429. Resumable: a crop already answered is skipped.
 */
class GeminiWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val job = inputData.getLong("job", -1)
        val repo = Repo.get(applicationContext)
        val s = repo.settings
        if (!s.geminiReady) return Result.success()
        val api = Gemini(s.geminiKey, s.geminiModel)
        val status = applicationContext.getSharedPreferences("ai_status", Context.MODE_PRIVATE)
        status.edit().putString("err", "").apply()

        data class Item(val page: Int, val nid: String)
        val todo = repo.dao.pagesNow(job).filter { it.status == PageEntity.DONE }.flatMap { pe ->
            (Json.page(pe.resultJson)?.fronts ?: emptyList()).filter { it.namesAi == null }.map { Item(pe.page, it.nid) }
        }.filter { Files.nameCrop(applicationContext, job, it.page, it.nid).exists() }
        var done = 0
        for (batch in todo.chunked(4)) {
            if (isStopped) return Result.success()
            val bmps = batch.map { BitmapFactory.decodeFile(Files.nameCrop(applicationContext, job, it.page, it.nid).path) }
            var tries = 0
            while (true) {
                try {
                    val res = withContext(Dispatchers.IO) { api.read(bmps.filterNotNull()) }
                    val ok = batch.filterIndexed { i, _ -> bmps[i] != null }
                    val byPage = HashMap<Int, MutableMap<String, FrontNames>>()
                    ok.forEachIndexed { i, it -> res.getOrNull(i)?.let { n -> byPage.getOrPut(it.page) { HashMap() }[it.nid] = n } }
                    for ((pg, m) in byPage) repo.setAiNames(job, pg, m)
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
                }
            }
            bmps.forEach { it?.recycle() }
            done += batch.size
            setProgress(workDataOf("done" to done, "total" to todo.size))
            delay(4500)   // ≈ 13 requests / minute – inside the free tier
        }
        return Result.success()
    }
}
