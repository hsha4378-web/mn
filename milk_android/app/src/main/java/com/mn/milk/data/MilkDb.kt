package com.mn.milk.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

class MilkDb(ctx: Context) : SQLiteOpenHelper(ctx, "milk.db", null, 1) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE cows(id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, active INTEGER NOT NULL DEFAULT 1)")
        db.execSQL("CREATE TABLE days(date TEXT PRIMARY KEY, am_all REAL NOT NULL DEFAULT 0, pm_all REAL NOT NULL DEFAULT 0, note TEXT NOT NULL DEFAULT '')")
        db.execSQL("CREATE TABLE entries(date TEXT NOT NULL, cow_id INTEGER NOT NULL, session INTEGER NOT NULL, liters REAL NOT NULL, PRIMARY KEY(date, cow_id, session))")
        db.execSQL("CREATE TABLE media(id INTEGER PRIMARY KEY AUTOINCREMENT, date TEXT NOT NULL, type TEXT NOT NULL, file TEXT NOT NULL)")
        db.execSQL("CREATE INDEX media_date ON media(date)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {}

    fun cows(): List<Cow> = readableDatabase.rawQuery("SELECT id, name, active FROM cows ORDER BY id", null).use { c ->
        buildList { while (c.moveToNext()) add(Cow(c.getLong(0), c.getString(1), c.getInt(2) == 1)) }
    }

    fun addCow(name: String, id: Long? = null, active: Boolean = true): Long =
        writableDatabase.insert("cows", null, ContentValues().apply {
            if (id != null) put("id", id)
            put("name", name)
            put("active", if (active) 1 else 0)
        })

    fun updateCow(c: Cow) {
        writableDatabase.update("cows", ContentValues().apply {
            put("name", c.name)
            put("active", if (c.active) 1 else 0)
        }, "id=?", arrayOf(c.id.toString()))
    }

    fun day(date: String): DayRecord? = days(date, date).firstOrNull()

    /** Days between [from] and [to] (inclusive, yyyy-MM-dd), newest first. */
    fun days(from: String, to: String): List<DayRecord> {
        val db = readableDatabase
        val args = arrayOf(from, to)
        val am = HashMap<String, MutableMap<Long, Double>>()
        val pm = HashMap<String, MutableMap<Long, Double>>()
        db.rawQuery("SELECT date, cow_id, session, liters FROM entries WHERE date BETWEEN ? AND ?", args).use { c ->
            while (c.moveToNext()) {
                val m = if (c.getInt(2) == 0) am else pm
                m.getOrPut(c.getString(0)) { HashMap() }[c.getLong(1)] = c.getDouble(3)
            }
        }
        val media = HashMap<String, MutableList<Media>>()
        db.rawQuery("SELECT id, date, type, file FROM media WHERE date BETWEEN ? AND ? ORDER BY id", args).use { c ->
            while (c.moveToNext()) {
                media.getOrPut(c.getString(1)) { ArrayList() } += Media(c.getLong(0), c.getString(1), c.getString(2), c.getString(3))
            }
        }
        return db.rawQuery("SELECT date, am_all, pm_all, note FROM days WHERE date BETWEEN ? AND ? ORDER BY date DESC", args).use { c ->
            buildList {
                while (c.moveToNext()) {
                    val d = c.getString(0)
                    add(DayRecord(d, am[d] ?: emptyMap(), pm[d] ?: emptyMap(), c.getDouble(1), c.getDouble(2), c.getString(3), media[d] ?: emptyList()))
                }
            }
        }
    }

    fun recent(limit: Int): List<DayRecord> {
        val dates = readableDatabase.rawQuery("SELECT date FROM days ORDER BY date DESC LIMIT $limit", null).use { c ->
            buildList { while (c.moveToNext()) add(c.getString(0)) }
        }
        if (dates.isEmpty()) return emptyList()
        return days(dates.last(), dates.first())
    }

    fun allDays() = days("0000-00-00", "9999-99-99")

    fun saveDay(r: DayRecord) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.insertWithOnConflict("days", null, ContentValues().apply {
                put("date", r.date)
                put("am_all", r.amAll)
                put("pm_all", r.pmAll)
                put("note", r.note)
            }, SQLiteDatabase.CONFLICT_REPLACE)
            db.delete("entries", "date=?", arrayOf(r.date))
            for ((s, m) in listOf(0 to r.am, 1 to r.pm)) for ((cow, l) in m) if (l > 0) {
                db.insert("entries", null, ContentValues().apply {
                    put("date", r.date); put("cow_id", cow); put("session", s); put("liters", l)
                })
            }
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
        for (t in listOf("days", "entries", "media")) db.delete(t, "date=?", arrayOf(date))
    }

    fun clearAll() {
        val db = writableDatabase
        for (t in listOf("days", "entries", "media", "cows")) db.delete(t, null, null)
        db.delete("sqlite_sequence", null, null)
    }
}
