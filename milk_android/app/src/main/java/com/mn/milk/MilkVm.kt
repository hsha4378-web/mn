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

    // ---- settings ----
    var mode by mutableStateOf(enumOr(prefs.getString("mode", null), EntryMode.COW)); private set
    var range by mutableStateOf(enumOr(prefs.getString("range", null), RangeType.DAY)); private set
    var theme by mutableStateOf(enumOr(prefs.getString("theme", null), ThemeMode.SYSTEM)); private set
    var milkPrice by mutableStateOf(prefs.getFloat("price", 0f).toDouble()); private set
    var reminderOn by mutableStateOf(prefs.getBoolean("remind", true)); private set
    var reminderHour by mutableStateOf(prefs.getInt("remindHour", 20)); private set

    // ---- data ----
    var cows by mutableStateOf<List<Cow>>(emptyList()); private set
    var recent by mutableStateOf<List<DayRecord>>(emptyList()); private set
    var year by mutableStateOf<List<DayRecord>>(emptyList()); private set   // last ~13 months, newest first
    var health by mutableStateOf<List<Health>>(emptyList()); private set
    var breeding by mutableStateOf<List<Breeding>>(emptyList()); private set
    var alerts by mutableStateOf<List<Alert>>(emptyList()); private set
    var allSales by mutableStateOf<List<Sale>>(emptyList()); private set
    var savedBuyers by mutableStateOf<List<String>>(emptyList()); private set
    var milkAdjs by mutableStateOf<List<MilkAdj>>(emptyList()); private set
    var milkProduced by mutableStateOf(0.0); private set
    var yearExpenses by mutableStateOf<List<Expense>>(emptyList()); private set
    var stock by mutableStateOf<List<StockInfo>>(emptyList()); private set
    var stockMoves by mutableStateOf<List<StockMove>>(emptyList()); private set
    var monthStockBuys by mutableStateOf<List<Pair<StockItem, StockMove>>>(emptyList()); private set

    // ---- milk report ----
    var reportDay by mutableStateOf(LocalDate.now()); private set
    var reportMonth by mutableStateOf<YearMonth?>(null); private set
    var report by mutableStateOf<Report?>(null); private set

    // ---- finance ----
    var finMonth by mutableStateOf(YearMonth.now()); private set
    var expenses by mutableStateOf<List<Expense>>(emptyList()); private set
    var sales by mutableStateOf<List<Sale>>(emptyList()); private set
    var finance by mutableStateOf<FinanceSummary?>(null); private set

    val milkSold get() = allSales.sumOf { it.liters }
    /** Litres produced but not yet sold or written off. */
    val milkBalance get() = milkProduced - milkSold - milkAdjs.sumOf { it.liters }
    val milkPriceNow get() = defaultMilkPrice(milkPrice, allSales)

    /** Buyer names, most recently sold-to first, then saved ones without sales. */
    val buyerNames: List<String> get() {
        val fromSales = allSales.sortedByDescending { it.date }.map { it.buyer.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }
        return fromSales + savedBuyers.filter { b -> fromSales.none { it.equals(b, true) } }
    }

    fun buyerSales(name: String) = allSales.filter { it.buyer.trim().equals(name.trim(), true) }
    fun buyerDebt(name: String) = buyerSales(name).sumOf { it.debt }
    fun buyerLastPrice(name: String) = buyerSales(name).filter { it.price > 0 }.maxByOrNull { it.date }?.price ?: 0.0

    fun saveMilkAdj(a: MilkAdj) = write({ db.saveMilkAdj(a) })
    fun deleteMilkAdj(id: Long) = write({ db.deleteMilkAdj(id) })

    val week get() = LocalDate.now().minusDays(6).toString().let { f -> year.filter { it.date >= f } }

    init {
        refresh()
        Reminders.schedule(app, reminderOn, reminderHour)
    }

    fun updateMode(m: EntryMode) { mode = m; prefs.edit().putString("mode", m.name).apply() }
    fun updateRange(r: RangeType) { range = r; prefs.edit().putString("range", r.name).apply(); refreshReport() }
    fun updateReportDay(d: LocalDate) { reportDay = d; refreshReport() }
    fun updateReportMonth(m: YearMonth?) { reportMonth = m; refreshReport() }
    fun updateTheme(t: ThemeMode) { theme = t; prefs.edit().putString("theme", t.name).apply() }
    fun updatePrice(p: Double) { milkPrice = p; prefs.edit().putFloat("price", p.toFloat()).apply() }
    fun updateReminder(on: Boolean, hour: Int) {
        reminderOn = on; reminderHour = hour
        prefs.edit().putBoolean("remind", on).putInt("remindHour", hour).apply()
        Reminders.schedule(ctx, on, hour)
    }
    fun updateFinMonth(m: YearMonth) { finMonth = m; refreshFinance() }

    fun cow(id: Long) = cows.firstOrNull { it.id == id }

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
        val from = YearMonth.now().minusMonths(12).atDay(1).toString()
        withContext(Dispatchers.IO) {
            listOf(db.cows(), db.recent(40), db.days(from, today.toString()), db.health(), db.breeding(), db.sales(),
                db.stockItems(), db.stockMoves(), db.feedTotals(), db.buyers(), db.milkAdjs(), db.milkProducedTotal(), db.expenses(from, today.toString()))
        }.let {
            @Suppress("UNCHECKED_CAST")
            run {
                cows = it[0] as List<Cow>; recent = it[1] as List<DayRecord>; year = it[2] as List<DayRecord>
                health = it[3] as List<Health>; breeding = it[4] as List<Breeding>; allSales = it[5] as List<Sale>
                stockMoves = it[7] as List<StockMove>
                savedBuyers = it[9] as List<String>; milkAdjs = it[10] as List<MilkAdj>; milkProduced = it[11] as Double
                yearExpenses = it[12] as List<Expense>
                stock = buildStock(it[6] as List<StockItem>, stockMoves, it[8] as Map<Long, Double>, year.take(20), today)
            }
        }
        alerts = buildAlerts(today, cows, health, breeding, year.take(15), stock)
        refreshReport()
        refreshFinance()
    }

    fun refreshReport() = viewModelScope.launch {
        val (f, t) = reportRange()
        val days = withContext(Dispatchers.IO) { db.days(f.toString(), t.toString()) }
        report = buildReport(f, t, days, cows)
    }

    fun finRange() = finMonth.atDay(1).toString() to finMonth.atEndOfMonth().toString()

    fun refreshFinance() = viewModelScope.launch {
        val (f, t) = finRange()
        val (e, s, l) = withContext(Dispatchers.IO) { Triple(db.expenses(f, t), db.sales(f, t), db.days(f, t).sumOf { it.total }) }
        expenses = e; sales = s
        val byId = stock.associate { it.item.id to it.item }
        monthStockBuys = stockMoves.filter { it.kind == MoveKind.BUY && it.date in f..t }.mapNotNull { m -> byId[m.itemId]?.let { it to m } }
        finance = buildFinance(s, e, health.filter { it.date in f..t }, l, monthStockBuys.groupBy { it.first.cat }.mapValues { g -> g.value.sumOf { it.second.cost } })
    }

    private fun write(block: () -> Unit, done: () -> Unit = {}) = viewModelScope.launch {
        withContext(Dispatchers.IO) { block() }
        refresh(); done()
    }

    // ---- milk ----
    suspend fun loadDay(date: LocalDate) = withContext(Dispatchers.IO) { db.day(date.toString()) }

    fun saveDay(r: DayRecord, removedFiles: List<String>, done: () -> Unit) = write({
        db.saveDay(r)
        removedFiles.forEach { File(mediaDir(ctx), it).delete() }
    }, done)

    fun deleteDay(date: String, done: () -> Unit) = write({
        db.day(date)?.media?.forEach { File(mediaDir(ctx), it.file).delete() }
        db.deleteDay(date)
    }, done)

    // ---- cows & records ----
    fun saveCow(c: Cow, oldPhoto: String?) = write({
        db.saveCow(c)
        if (!oldPhoto.isNullOrBlank() && oldPhoto != c.photo) File(mediaDir(ctx), oldPhoto).delete()
    })

    fun saveHealth(h: Health) = write({ db.saveHealth(h) })
    fun deleteHealth(id: Long) = write({ db.deleteHealth(id) })
    fun saveBreeding(b: Breeding) = write({
        val isNew = b.id == 0L
        val all = db.breeding().filter { it.cowId == b.cowId }
        if (isNew && b.type == BreedType.INSEM) {
            // a new insemination means the earlier unconfirmed one did not take
            val lastCalving = all.filter { it.type == BreedType.CALVING }.maxOfOrNull { it.date }
            all.filter { it.type == BreedType.INSEM && it.result == InsemResult.PENDING && it.date < b.date && (lastCalving == null || it.date > lastCalving) }
                .forEach { db.saveBreeding(it.copy(result = InsemResult.FAILED)) }
        }
        db.saveBreeding(b)
        if (isNew && b.type != BreedType.INSEM && all.none { it.date > b.date }) {
            db.cows().firstOrNull { it.id == b.cowId }?.let {
                db.saveCow(it.copy(status = if (b.type == BreedType.CALVING) CowStatus.MILKING else CowStatus.DRY))
            }
        }
    })
    fun deleteBreeding(id: Long) = write({ db.deleteBreeding(id) })

    fun saveExpense(e: Expense, oldPhoto: String?) = write({
        db.saveExpense(e)
        if (!oldPhoto.isNullOrBlank() && oldPhoto != e.photo) File(mediaDir(ctx), oldPhoto).delete()
    })

    fun deleteExpense(e: Expense) = write({
        db.deleteExpense(e.id)
        if (e.photo.isNotBlank()) File(mediaDir(ctx), e.photo).delete()
    })

    fun inseminate(cowId: Long, date: LocalDate = LocalDate.now()) = saveBreeding(Breeding(cowId = cowId, date = date.toString(), type = BreedType.INSEM))

    fun saveStockItem(i: StockItem) = write({ db.saveStockItem(i) })
    fun deleteStockItem(id: Long) = write({ db.deleteStockItem(id) })
    fun saveStockMove(m: StockMove) = write({ db.saveStockMove(m) })
    fun deleteStockMove(id: Long) = write({ db.deleteStockMove(id) })

    /** Days (newest first) on which [itemId] was fed, from the full history. */
    suspend fun feedHistory(itemId: Long): List<Pair<String, Double>> = withContext(Dispatchers.IO) {
        db.allDays().mapNotNull { d -> d.feed[itemId]?.takeIf { it > 0 }?.let { d.date to it } }
    }

    fun saveSale(s: Sale) = write({ db.addBuyer(s.buyer); db.saveSale(s) })
    fun deleteSale(id: Long) = write({ db.deleteSale(id) })

    fun buyers() = allSales.map { it.buyer.trim() }.filter { it.isNotEmpty() }.groupingBy { it }.eachCount()
        .entries.sortedByDescending { it.value }.map { it.key }

    // ---- files ----
    private fun io(ok: String, msg: (String) -> Unit, block: () -> Unit) = viewModelScope.launch {
        val res = withContext(Dispatchers.IO) { runCatching { block() } }
        msg(if (res.isSuccess) ok else "هەڵە: ${res.exceptionOrNull()?.message ?: ""}")
        refresh()
    }

    private fun writeText(uri: Uri, text: String) =
        ctx.contentResolver.openOutputStream(uri)!!.use { it.write(text.toByteArray()) }

    fun exportCsv(uri: Uri, msg: (String) -> Unit) {
        val r = report ?: return
        io("CSV پاشەکەوت کرا ✓", msg) { writeText(uri, Csv.report(r, cows)) }
    }

    fun exportAllCsv(uri: Uri, msg: (String) -> Unit) = io("CSV پاشەکەوت کرا ✓", msg) {
        val days = db.allDays()
        val r = if (days.isEmpty()) buildReport(LocalDate.now(), LocalDate.now(), days, cows)
        else buildReport(LocalDate.parse(days.last().date), LocalDate.parse(days.first().date), days, cows)
        writeText(uri, Csv.report(r, cows))
    }

    fun exportFinanceCsv(uri: Uri, all: Boolean, msg: (String) -> Unit) = io("CSV پاشەکەوت کرا ✓", msg) {
        val (f, t) = if (all) "0000-00-00" to "9999-99-99" else finRange()
        writeText(uri, FinanceCsv.build(
            if (all) "" else f, if (all) "" else t, db.sales(f, t), db.expenses(f, t),
            db.health().filter { it.date in f..t }, cows, db.days(f, t).sumOf { it.total },
            db.stockItems(), db.stockMoves(f, t),
        ))
    }

    fun backup(uri: Uri, msg: (String) -> Unit) = io("Backup پاشەکەوت کرا ✓", msg) {
        ctx.contentResolver.openOutputStream(uri)!!.use { o -> Backup.export(ctx, db, o) }
    }

    fun restore(uri: Uri, msg: (String) -> Unit) = io("داتاکان گەڕێندرانەوە ✓", msg) {
        ctx.contentResolver.openInputStream(uri)!!.use { i -> Backup.import(ctx, db, i) }
    }
}
