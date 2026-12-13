package com.mn.milk

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.mn.milk.data.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import java.time.YearMonth

class MilkVm(app: Application) : AndroidViewModel(app) {
    private val ctx get() = getApplication<Application>()
    val db = MilkDb(app)
    private val prefs = app.getSharedPreferences("milk", 0)

    var cows by mutableStateOf<List<Cow>>(emptyList()); private set
    var recent by mutableStateOf<List<DayRecord>>(emptyList()); private set
    var week by mutableStateOf<List<DayRecord>>(emptyList()); private set
    var mode by mutableStateOf(runCatching { EntryMode.valueOf(prefs.getString("mode", "")!!) }.getOrDefault(EntryMode.COW)); private set
    var range by mutableStateOf(runCatching { RangeType.valueOf(prefs.getString("range", "")!!) }.getOrDefault(RangeType.DAY)); private set
    var reportDay by mutableStateOf(LocalDate.now()); private set
    var reportMonth by mutableStateOf<YearMonth?>(null); private set
    var report by mutableStateOf<Report?>(null); private set

    init { refresh() }

    fun updateMode(m: EntryMode) { mode = m; prefs.edit().putString("mode", m.name).apply() }
    fun updateRange(r: RangeType) { range = r; prefs.edit().putString("range", r.name).apply(); refreshReport() }
    fun updateReportDay(d: LocalDate) { reportDay = d; refreshReport() }
    fun updateReportMonth(m: YearMonth?) { reportMonth = m; refreshReport() }

    fun reportRange(): Pair<LocalDate, LocalDate> {
        val today = LocalDate.now()
        return when (range) {
            RangeType.DAY -> reportDay to reportDay
            RangeType.WEEK -> today.minusDays(6) to today
            RangeType.MONTH -> reportMonth?.let { it.atDay(1) to it.atEndOfMonth() } ?: (today.minusDays(29) to today)
        }
    }

    fun refresh() = viewModelScope.launch {
        val today = LocalDate.now()
        val (c, r, w) = withContext(Dispatchers.IO) {
            Triple(db.cows(), db.recent(40), db.days(today.minusDays(6).toString(), today.toString()))
        }
        cows = c; recent = r; week = w
        refreshReport()
    }

    fun refreshReport() = viewModelScope.launch {
        val (f, t) = reportRange()
        val days = withContext(Dispatchers.IO) { db.days(f.toString(), t.toString()) }
        report = buildReport(f, t, days, cows)
    }

    suspend fun loadDay(date: LocalDate) = withContext(Dispatchers.IO) { db.day(date.toString()) }

    fun saveDay(r: DayRecord, removedFiles: List<String>, done: () -> Unit) = viewModelScope.launch {
        withContext(Dispatchers.IO) {
            db.saveDay(r)
            removedFiles.forEach { File(mediaDir(ctx), it).delete() }
        }
        refresh(); done()
    }

    fun deleteDay(date: String, done: () -> Unit) = viewModelScope.launch {
        withContext(Dispatchers.IO) {
            db.day(date)?.media?.forEach { File(mediaDir(ctx), it.file).delete() }
            db.deleteDay(date)
        }
        refresh(); done()
    }

    fun addCow(name: String) = viewModelScope.launch { withContext(Dispatchers.IO) { db.addCow(name) }; refresh() }
    fun updateCow(c: Cow) = viewModelScope.launch { withContext(Dispatchers.IO) { db.updateCow(c) }; refresh() }

    private fun io(uri: Uri, ok: String, msg: (String) -> Unit, block: (Uri) -> Unit) = viewModelScope.launch {
        val res = withContext(Dispatchers.IO) { runCatching { block(uri) } }
        msg(if (res.isSuccess) ok else "هەڵە: ${res.exceptionOrNull()?.message ?: ""}")
        refresh()
    }

    fun exportCsv(uri: Uri, msg: (String) -> Unit) {
        val r = report ?: return
        io(uri, "CSV پاشەکەوت کرا ✓", msg) {
            ctx.contentResolver.openOutputStream(it)!!.use { o -> o.write(Csv.report(r, cows).toByteArray()) }
        }
    }

    fun exportAllCsv(uri: Uri, msg: (String) -> Unit) = io(uri, "CSV پاشەکەوت کرا ✓", msg) {
        val days = db.allDays()
        val r = if (days.isEmpty()) buildReport(LocalDate.now(), LocalDate.now(), days, cows)
        else buildReport(LocalDate.parse(days.last().date), LocalDate.parse(days.first().date), days, cows)
        ctx.contentResolver.openOutputStream(it)!!.use { o -> o.write(Csv.report(r, cows).toByteArray()) }
    }

    fun backup(uri: Uri, msg: (String) -> Unit) = io(uri, "Backup پاشەکەوت کرا ✓", msg) {
        ctx.contentResolver.openOutputStream(it)!!.use { o -> Backup.export(ctx, db, o) }
    }

    fun restore(uri: Uri, msg: (String) -> Unit) = io(uri, "داتاکان گەڕێندرانەوە ✓", msg) {
        ctx.contentResolver.openInputStream(it)!!.use { i -> Backup.import(ctx, db, i) }
    }
}
