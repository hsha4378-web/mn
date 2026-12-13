package com.mn.milk.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

private fun Cursor.s(n: String): String = getString(getColumnIndexOrThrow(n)) ?: ""
private fun Cursor.d(n: String) = getDouble(getColumnIndexOrThrow(n))
private fun Cursor.l(n: String) = getLong(getColumnIndexOrThrow(n))
private fun Cursor.b(n: String) = getInt(getColumnIndexOrThrow(n)) == 1

class MilkDb(ctx: Context) : SQLiteOpenHelper(ctx, "milk.db", null, 5) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE cows(id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, active INTEGER NOT NULL DEFAULT 1)")
        db.execSQL("CREATE TABLE days(date TEXT PRIMARY KEY, am_all REAL NOT NULL DEFAULT 0, pm_all REAL NOT NULL DEFAULT 0, note TEXT NOT NULL DEFAULT '')")
        db.execSQL("CREATE TABLE entries(date TEXT NOT NULL, cow_id INTEGER NOT NULL, session INTEGER NOT NULL, liters REAL NOT NULL, PRIMARY KEY(date, cow_id, session))")
        db.execSQL("CREATE TABLE media(id INTEGER PRIMARY KEY AUTOINCREMENT, date TEXT NOT NULL, type TEXT NOT NULL, file TEXT NOT NULL)")
        db.execSQL("CREATE INDEX media_date ON media(date)")
        upgradeTo2(db)
        upgradeTo3(db)
        upgradeTo4(db)
        upgradeTo5(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) upgradeTo2(db)
        if (oldVersion < 3) upgradeTo3(db)
        if (oldVersion < 4) upgradeTo4(db)
        if (oldVersion < 5) upgradeTo5(db)
    }

    private fun upgradeTo2(db: SQLiteDatabase) {
        for (col in listOf("tag", "birth", "mother", "photo", "note")) db.execSQL("ALTER TABLE cows ADD COLUMN $col TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE cows ADD COLUMN status TEXT NOT NULL DEFAULT 'MILKING'")
        db.execSQL(
            "CREATE TABLE health(id INTEGER PRIMARY KEY AUTOINCREMENT, cow_id INTEGER NOT NULL, date TEXT NOT NULL, type TEXT NOT NULL, " +
                "title TEXT NOT NULL, medicine TEXT NOT NULL DEFAULT '', cost REAL NOT NULL DEFAULT 0, vet TEXT NOT NULL DEFAULT '', " +
                "withdraw_until TEXT NOT NULL DEFAULT '', next_due TEXT NOT NULL DEFAULT '', healed INTEGER NOT NULL DEFAULT 0, note TEXT NOT NULL DEFAULT '')"
        )
        db.execSQL("CREATE TABLE breeding(id INTEGER PRIMARY KEY AUTOINCREMENT, cow_id INTEGER NOT NULL, date TEXT NOT NULL, type TEXT NOT NULL, note TEXT NOT NULL DEFAULT '')")
        db.execSQL(
            "CREATE TABLE expenses(id INTEGER PRIMARY KEY AUTOINCREMENT, date TEXT NOT NULL, cat TEXT NOT NULL, amount REAL NOT NULL, " +
                "qty REAL NOT NULL DEFAULT 0, unit TEXT NOT NULL DEFAULT '', note TEXT NOT NULL DEFAULT '', photo TEXT NOT NULL DEFAULT '')"
        )
        db.execSQL(
            "CREATE TABLE sales(id INTEGER PRIMARY KEY AUTOINCREMENT, date TEXT NOT NULL, buyer TEXT NOT NULL, liters REAL NOT NULL, " +
                "price REAL NOT NULL, paid REAL NOT NULL DEFAULT 0, note TEXT NOT NULL DEFAULT '')"
        )
    }

    private fun upgradeTo5(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE buyers(id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL UNIQUE COLLATE NOCASE)")
        db.execSQL("CREATE TABLE milk_adj(id INTEGER PRIMARY KEY AUTOINCREMENT, date TEXT NOT NULL, liters REAL NOT NULL, note TEXT NOT NULL DEFAULT '')")
    }

    private fun upgradeTo4(db: SQLiteDatabase) {
        db.execSQL("ALTER TABLE cows ADD COLUMN calvings0 INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE breeding ADD COLUMN result TEXT NOT NULL DEFAULT 'PENDING'")
    }

    private fun upgradeTo3(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE stock_items(id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, unit TEXT NOT NULL DEFAULT 'کیلۆ', cat TEXT NOT NULL DEFAULT 'FEED')")
        db.execSQL(
            "CREATE TABLE stock_moves(id INTEGER PRIMARY KEY AUTOINCREMENT, item_id INTEGER NOT NULL, date TEXT NOT NULL, qty REAL NOT NULL, " +
                "cost REAL NOT NULL DEFAULT 0, kind TEXT NOT NULL DEFAULT 'BUY', note TEXT NOT NULL DEFAULT '')"
        )
        db.execSQL("CREATE TABLE feed(date TEXT NOT NULL, item_id INTEGER NOT NULL, qty REAL NOT NULL, PRIMARY KEY(date, item_id))")
    }

    private fun <T> query(sql: String, args: Array<String>? = null, map: (Cursor) -> T): List<T> =
        readableDatabase.rawQuery(sql, args).use { c -> buildList { while (c.moveToNext()) add(map(c)) } }

    /** Inserts when [id] is 0 (or [forceId]), otherwise updates; returns the row id. */
    private fun upsert(table: String, id: Long, cv: ContentValues, forceId: Boolean = false): Long {
        val db = writableDatabase
        return if (id == 0L || forceId) {
            if (forceId) cv.put("id", id)
            db.insertWithOnConflict(table, null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        } else {
            db.update(table, cv, "id=?", arrayOf(id.toString())); id
        }
    }

    private fun remove(table: String, id: Long) = writableDatabase.delete(table, "id=?", arrayOf(id.toString()))

    // ---- cows ----
    fun cows(): List<Cow> = query("SELECT * FROM cows ORDER BY id") {
        Cow(it.l("id"), it.s("name"), it.b("active"), it.s("tag"), it.s("birth"), it.s("mother"),
            enumOr(it.s("status"), CowStatus.MILKING), it.s("photo"), it.s("note"), it.getInt(it.getColumnIndexOrThrow("calvings0")))
    }

    fun saveCow(c: Cow, keepId: Boolean = false): Long = upsert("cows", c.id, ContentValues().apply {
        put("name", c.name); put("active", if (c.active) 1 else 0); put("tag", c.tag); put("birth", c.birth)
        put("mother", c.mother); put("status", c.status.name); put("photo", c.photo); put("note", c.note); put("calvings0", c.calvings0)
    }, keepId)

    // ---- health ----
    fun health(): List<Health> = query("SELECT * FROM health ORDER BY date DESC, id DESC") {
        Health(it.l("id"), it.l("cow_id"), it.s("date"), enumOr(it.s("type"), HealthType.SICK), it.s("title"), it.s("medicine"),
            it.d("cost"), it.s("vet"), it.s("withdraw_until"), it.s("next_due"), it.b("healed"), it.s("note"))
    }

    fun saveHealth(h: Health): Long = upsert("health", h.id, ContentValues().apply {
        put("cow_id", h.cowId); put("date", h.date); put("type", h.type.name); put("title", h.title); put("medicine", h.medicine)
        put("cost", h.cost); put("vet", h.vet); put("withdraw_until", h.withdrawUntil); put("next_due", h.nextDue)
        put("healed", if (h.healed) 1 else 0); put("note", h.note)
    })

    fun deleteHealth(id: Long) = remove("health", id)

    // ---- breeding ----
    fun breeding(): List<Breeding> = query("SELECT * FROM breeding ORDER BY date DESC, id DESC") {
        Breeding(it.l("id"), it.l("cow_id"), it.s("date"), enumOr(it.s("type"), BreedType.INSEM), it.s("note"), enumOr(it.s("result"), InsemResult.PENDING))
    }

    fun saveBreeding(b: Breeding): Long = upsert("breeding", b.id, ContentValues().apply {
        put("cow_id", b.cowId); put("date", b.date); put("type", b.type.name); put("note", b.note); put("result", b.result.name)
    })

    fun deleteBreeding(id: Long) = remove("breeding", id)

    // ---- money ----
    fun expenses(from: String = "0000", to: String = "9999"): List<Expense> =
        query("SELECT * FROM expenses WHERE date BETWEEN ? AND ? ORDER BY date DESC, id DESC", arrayOf(from, to)) {
            Expense(it.l("id"), it.s("date"), enumOr(it.s("cat"), ExpenseCat.OTHER), it.d("amount"), it.d("qty"), it.s("unit"), it.s("note"), it.s("photo"))
        }

    fun saveExpense(e: Expense): Long = upsert("expenses", e.id, ContentValues().apply {
        put("date", e.date); put("cat", e.cat.name); put("amount", e.amount); put("qty", e.qty)
        put("unit", e.unit); put("note", e.note); put("photo", e.photo)
    })

    fun deleteExpense(id: Long) = remove("expenses", id)

    fun sales(from: String = "0000", to: String = "9999"): List<Sale> =
        query("SELECT * FROM sales WHERE date BETWEEN ? AND ? ORDER BY date DESC, id DESC", arrayOf(from, to)) {
            Sale(it.l("id"), it.s("date"), it.s("buyer"), it.d("liters"), it.d("price"), it.d("paid"), it.s("note"))
        }

    fun saveSale(s: Sale): Long = upsert("sales", s.id, ContentValues().apply {
        put("date", s.date); put("buyer", s.buyer); put("liters", s.liters); put("price", s.price); put("paid", s.paid); put("note", s.note)
    })

    fun deleteSale(id: Long) = remove("sales", id)

    // ---- buyers & milk stock ----
    fun buyers(): List<String> = query("SELECT name FROM buyers ORDER BY id") { it.getString(0) }

    fun addBuyer(name: String) {
        if (name.isBlank()) return
        writableDatabase.insertWithOnConflict("buyers", null, ContentValues().apply { put("name", name.trim()) }, SQLiteDatabase.CONFLICT_IGNORE)
    }

    fun milkAdjs(): List<MilkAdj> = query("SELECT * FROM milk_adj ORDER BY date DESC, id DESC") {
        MilkAdj(it.l("id"), it.s("date"), it.d("liters"), it.s("note"))
    }

    fun saveMilkAdj(a: MilkAdj): Long = upsert("milk_adj", a.id, ContentValues().apply { put("date", a.date); put("liters", a.liters); put("note", a.note) })
    fun deleteMilkAdj(id: Long) = remove("milk_adj", id)

    /** Every litre ever recorded, over all days. */
    fun milkProducedTotal(): Double = readableDatabase.rawQuery(
        "SELECT (SELECT IFNULL(SUM(liters),0) FROM entries) + (SELECT IFNULL(SUM(am_all + pm_all),0) FROM days)", null,
    ).use { if (it.moveToFirst()) it.getDouble(0) else 0.0 }

    // ---- stock ----
    fun stockItems(): List<StockItem> = query("SELECT * FROM stock_items ORDER BY id") {
        StockItem(it.l("id"), it.s("name"), it.s("unit"), enumOr(it.s("cat"), ExpenseCat.FEED))
    }

    fun saveStockItem(i: StockItem, keepId: Boolean = false): Long = upsert("stock_items", i.id, ContentValues().apply {
        put("name", i.name); put("unit", i.unit); put("cat", i.cat.name)
    }, keepId)

    fun deleteStockItem(id: Long) {
        val db = writableDatabase
        db.delete("stock_items", "id=?", arrayOf(id.toString()))
        db.delete("stock_moves", "item_id=?", arrayOf(id.toString()))
        db.delete("feed", "item_id=?", arrayOf(id.toString()))
    }

    fun stockMoves(from: String = "0000", to: String = "9999"): List<StockMove> =
        query("SELECT * FROM stock_moves WHERE date BETWEEN ? AND ? ORDER BY date DESC, id DESC", arrayOf(from, to)) {
            StockMove(it.l("id"), it.l("item_id"), it.s("date"), it.d("qty"), it.d("cost"), enumOr(it.s("kind"), MoveKind.BUY), it.s("note"))
        }

    fun saveStockMove(m: StockMove): Long = upsert("stock_moves", m.id, ContentValues().apply {
        put("item_id", m.itemId); put("date", m.date); put("qty", m.qty); put("cost", m.cost); put("kind", m.kind.name); put("note", m.note)
    })

    fun deleteStockMove(id: Long) = remove("stock_moves", id)

    fun feedTotals(): Map<Long, Double> =
        query("SELECT item_id, SUM(qty) FROM feed GROUP BY item_id") { it.getLong(0) to it.getDouble(1) }.toMap()

    // ---- milk days ----
    fun day(date: String): DayRecord? = days(date, date).firstOrNull()

    /** Days between [from] and [to] (inclusive, yyyy-MM-dd), newest first. */
    fun days(from: String, to: String): List<DayRecord> {
        val args = arrayOf(from, to)
        val am = HashMap<String, MutableMap<Long, Double>>()
        val pm = HashMap<String, MutableMap<Long, Double>>()
        query("SELECT date, cow_id, session, liters FROM entries WHERE date BETWEEN ? AND ?", args) { c ->
            val m = if (c.getInt(2) == 0) am else pm
            m.getOrPut(c.getString(0)) { HashMap() }[c.getLong(1)] = c.getDouble(3)
        }
        val media = HashMap<String, MutableList<Media>>()
        query("SELECT id, date, type, file FROM media WHERE date BETWEEN ? AND ? ORDER BY id", args) { c ->
            media.getOrPut(c.getString(1)) { ArrayList() } += Media(c.getLong(0), c.getString(1), c.getString(2), c.getString(3))
        }
        val feed = HashMap<String, MutableMap<Long, Double>>()
        query("SELECT date, item_id, qty FROM feed WHERE date BETWEEN ? AND ?", args) { c ->
            feed.getOrPut(c.getString(0)) { HashMap() }[c.getLong(1)] = c.getDouble(2)
        }
        return query("SELECT date, am_all, pm_all, note FROM days WHERE date BETWEEN ? AND ? ORDER BY date DESC", args) { c ->
            val d = c.getString(0)
            DayRecord(d, am[d] ?: emptyMap(), pm[d] ?: emptyMap(), c.getDouble(1), c.getDouble(2), c.getString(3), media[d] ?: emptyList(), feed[d] ?: emptyMap())
        }
    }

    fun recent(limit: Int): List<DayRecord> {
        val dates = query("SELECT date FROM days ORDER BY date DESC LIMIT $limit") { it.getString(0) }
        if (dates.isEmpty()) return emptyList()
        return days(dates.last(), dates.first())
    }

    fun allDays() = days("0000-00-00", "9999-99-99")

    fun saveDay(r: DayRecord) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.insertWithOnConflict("days", null, ContentValues().apply {
                put("date", r.date); put("am_all", r.amAll); put("pm_all", r.pmAll); put("note", r.note)
            }, SQLiteDatabase.CONFLICT_REPLACE)
            db.delete("entries", "date=?", arrayOf(r.date))
            for ((s, m) in listOf(0 to r.am, 1 to r.pm)) for ((cow, l) in m) if (l > 0) {
                db.insert("entries", null, ContentValues().apply {
                    put("date", r.date); put("cow_id", cow); put("session", s); put("liters", l)
                })
            }
            db.delete("feed", "date=?", arrayOf(r.date))
            for ((item, q) in r.feed) if (q > 0) db.insert("feed", null, ContentValues().apply {
                put("date", r.date); put("item_id", item); put("qty", q)
            })
            db.delete("media", "date=?", arrayOf(r.date))
            for (m in r.media) db.insert("media", null, ContentValues().apply {
                put("date", r.date); put("type", m.type); put("file", m.file)
            })
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun deleteDay(date: String) {
        val db = writableDatabase
        for (t in listOf("days", "entries", "media", "feed")) db.delete(t, "date=?", arrayOf(date))
    }

    fun clearAll() {
        val db = writableDatabase
        for (t in listOf("days", "entries", "media", "cows", "health", "breeding", "expenses", "sales", "stock_items", "stock_moves", "feed", "buyers", "milk_adj")) db.delete(t, null, null)
        db.delete("sqlite_sequence", null, null)
    }
}
