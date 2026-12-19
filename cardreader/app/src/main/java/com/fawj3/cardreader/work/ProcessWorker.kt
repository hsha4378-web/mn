package com.fawj3.cardreader.work

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import com.fawj3.cardreader.BuildConfig
import com.fawj3.cardreader.R
import com.fawj3.cardreader.data.Files
import com.fawj3.cardreader.data.JobEntity
import com.fawj3.cardreader.data.Json
import com.fawj3.cardreader.data.PageEntity
import com.fawj3.cardreader.data.Repo
import com.fawj3.cardreader.ocr.Imaging
import com.fawj3.cardreader.ocr.PageProcessor
import kotlinx.coroutines.CancellationException

/**
 * Processes the pending pages of one job, one page at a time (bitmaps recycled after each),
 * as a foreground service so 100+ page PDFs continue with the screen off. Every page result is
 * stored in Room immediately, so a crash or kill resumes at the first pending page.
 */
class ProcessWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    private val job = inputData.getLong("job", -1)

    override suspend fun getForegroundInfo(): ForegroundInfo =
        Jobs.foregroundInfo(applicationContext, job, applicationContext.getString(R.string.processing), 0, 0)

    override suspend fun doWork(): Result {
        val repo = Repo.get(applicationContext)
        val dao = repo.dao
        val j = dao.get(job) ?: return Result.failure()
        // v3: no active activation code → no new OCR work (finished pages stay viewable/exportable)
        if (!repo.license.canWork()) { dao.setStatus(job, JobEntity.STATUS_PAUSED); return Result.success() }
        dao.setStatus(job, JobEntity.STATUS_RUNNING)
        try { setForeground(getForegroundInfo()) } catch (_: Throwable) { /* background start not allowed: keep going */ }
        val ctx = applicationContext
        PageProcessor(ctx).use { proc ->
            while (!isStopped) {
                val p = dao.pending(job).firstOrNull() ?: break
                val total = dao.get(job)?.pageCount ?: j.pageCount
                val t0 = System.currentTimeMillis()
                try {
                    val res = proc.process(job, p.page) {
                        if (j.sourceType == "pdf") Imaging.renderPdfPage(Files.sourcePdf(ctx, job), p.page)
                        else Imaging.decodePhoto(Files.sourceImage(ctx, job, p.page))
                    }
                    dao.upsertPage(p.copy(status = PageEntity.DONE, resultJson = Json.page(res), error = "",
                        millis = System.currentTimeMillis() - t0, doneAt = System.currentTimeMillis()))
                    if (BuildConfig.DEBUG) Log.d("Fawj3", "page ${p.page}: ${res.backs.size} backs, ${res.fronts.size} fronts")
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    if (e is OutOfMemoryError) System.gc()
                    dao.upsertPage(p.copy(status = PageEntity.FAILED, error = e.javaClass.simpleName + ": " + (e.message ?: ""),
                        millis = System.currentTimeMillis() - t0, doneAt = System.currentTimeMillis()))
                }
                val done = dao.pagesNow(job).count { it.status != PageEntity.PENDING }
                try { setForeground(Jobs.foregroundInfo(ctx, job, ctx.getString(R.string.page_x_of_y, done, total), done, total)) } catch (_: Throwable) {}
            }
        }
        val status = dao.get(job)?.status
        if (!isStopped && status == JobEntity.STATUS_RUNNING) {
            dao.setStatus(job, JobEntity.STATUS_DONE)
            if (repo.settings.geminiReady) Jobs.startAi(ctx, job)
        }
        return Result.success()
    }
}
