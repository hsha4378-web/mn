package com.fawj3.cardreader.data

import android.content.Context
import java.io.File

/** Everything lives in internal storage (not readable by other apps). */
object Files {
    fun jobDir(ctx: Context, job: Long) = File(ctx.filesDir, "jobs/$job").apply { mkdirs() }
    fun sourcePdf(ctx: Context, job: Long) = File(jobDir(ctx, job), "source.pdf")
    fun sourceImage(ctx: Context, job: Long, page: Int) = File(jobDir(ctx, job), "src_%04d.jpg".format(page))
    fun pageImage(ctx: Context, job: Long, page: Int) = File(jobDir(ctx, job), "page_%04d.jpg".format(page))
    fun nameCrop(ctx: Context, job: Long, page: Int, nid: String) = File(jobDir(ctx, job), "name_%04d_%s.jpg".format(page, nid))
    /** One name-value crop of a front (`name`, `father` …) — shown next to the input and sent to Gemini. */
    fun fieldCrop(ctx: Context, job: Long, page: Int, nid: String, field: String) = File(jobDir(ctx, job), "f_%04d_%s_%s.jpg".format(page, nid, field))
    fun lists(ctx: Context) = File(ctx.filesDir, "lists").apply { mkdirs() }
    fun dictionary(ctx: Context) = File(lists(ctx), "names.txt")
    fun upnList(ctx: Context) = File(lists(ctx), "upn.tsv")
}
