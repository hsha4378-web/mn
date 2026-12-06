package com.mn.notes.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

object Db {
    private lateinit var h: Helper
    private lateinit var app: Context

    fun init(c: Context) { app = c.applicationContext; h = Helper(app) }

    private class Helper(c: Context) : SQLiteOpenHelper(c, "notes.db", null, 2) {
        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL(
                """CREATE TABLE notes(
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    uid TEXT NOT NULL UNIQUE,
                    title TEXT NOT NULL DEFAULT '',
                    body TEXT NOT NULL DEFAULT '',
                    checklist INTEGER NOT NULL DEFAULT 0,
                    color INTEGER NOT NULL DEFAULT 0,
                    pinned INTEGER NOT NULL DEFAULT 0,
                    archived INTEGER NOT NULL DEFAULT 0,
                    trashed INTEGER NOT NULL DEFAULT 0,
                    locked INTEGER NOT NULL DEFAULT 0,
                    category TEXT NOT NULL DEFAULT '',
                    reminder INTEGER NOT NULL DEFAULT 0,
                    images TEXT NOT NULL DEFAULT '',
                    audio TEXT NOT NULL DEFAULT '',
                    created INTEGER NOT NULL,
                    updated INTEGER NOT NULL)""")
        }
        override fun onUpgrade(db: SQLiteDatabase, old: Int, new: Int) {
            if (old < 2) db.execSQL("ALTER TABLE notes ADD COLUMN audio TEXT NOT NULL DEFAULT ''")
        }
    }

    private fun Cursor.toNote() = Note(
        id = getLong(0), uid = getString(1), title = getString(2), body = getString(3),
        isChecklist = getInt(4) != 0, color = getInt(5), pinned = getInt(6) != 0,
        archived = getInt(7) != 0, trashed = getLong(8), locked = getInt(9) != 0,
        category = getString(10), reminder = getLong(11),
        images = getString(12).split('\n').filter { it.isNotEmpty() }.toMutableList(),
        created = getLong(13), updated = getLong(14),
        audio = getString(15).split('\n').filter { it.isNotEmpty() }.toMutableList(),
    )

    private const val COLS = "id,uid,title,body,checklist,color,pinned,archived,trashed,locked,category,reminder,images,created,updated,audio"

    private fun query(where: String? = null, args: Array<String>? = null): List<Note> =
        h.readableDatabase.rawQuery("SELECT $COLS FROM notes" + (where?.let { " WHERE $it" } ?: ""), args).use { c ->
            buildList { while (c.moveToNext()) add(c.toNote()) }
        }

    @Synchronized fun all(): List<Note> = query()
    @Synchronized fun get(id: Long): Note? = query("id=?", arrayOf(id.toString())).firstOrNull()
    @Synchronized fun byUid(uid: String): Note? = query("uid=?", arrayOf(uid)).firstOrNull()

    /** Inserts or updates. [touch] = mark the note as edited now. */
    @Synchronized fun save(n: Note, touch: Boolean = true): Long {
        if (touch) n.updated = System.currentTimeMillis()
        val v = ContentValues().apply {
            put("uid", n.uid); put("title", n.title); put("body", n.body)
            put("checklist", if (n.isChecklist) 1 else 0); put("color", n.color)
            put("pinned", if (n.pinned) 1 else 0); put("archived", if (n.archived) 1 else 0)
            put("trashed", n.trashed); put("locked", if (n.locked) 1 else 0)
            put("category", n.category); put("reminder", n.reminder)
            put("images", n.images.joinToString("\n")); put("audio", n.audio.joinToString("\n")); put("created", n.created); put("updated", n.updated)
        }
        val db = h.writableDatabase
        if (n.id == 0L) n.id = db.insertOrThrow("notes", null, v)
        else db.update("notes", v, "id=?", arrayOf(n.id.toString()))
        Prefs.lastChange = System.currentTimeMillis()
        return n.id
    }

    @Synchronized fun deleteForever(ids: Collection<Long>) {
        if (ids.isEmpty()) return
        val db = h.writableDatabase
        db.beginTransaction()
        try {
            ids.forEach { db.delete("notes", "id=?", arrayOf(it.toString())) }
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
        Prefs.lastChange = System.currentTimeMillis()
        Images.deleteUnused(app)
    }

    /** removes notes that have been in the trash longer than 30 days */
    fun purgeTrash() {
        val limit = System.currentTimeMillis() - 30L * 24 * 3600 * 1000
        deleteForever(all().filter { it.trashed in 1 until limit }.map { it.id })
    }

    fun categories(): List<String> =
        all().filter { it.trashed == 0L }.map { it.category }.filter { it.isNotBlank() }
            .distinct().sortedWith(String.CASE_INSENSITIVE_ORDER)
}
