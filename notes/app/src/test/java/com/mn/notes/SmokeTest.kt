package com.mn.notes

import android.content.Intent
import android.graphics.Bitmap
import android.os.Looper
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.mn.notes.data.Backup
import com.mn.notes.data.CheckItem
import com.mn.notes.data.Checklist
import com.mn.notes.data.Db
import com.mn.notes.data.Images
import com.mn.notes.data.Note
import com.mn.notes.data.Prefs
import com.mn.notes.ui.NoteSheet
import com.mn.notes.ui.ImageViewerActivity
import com.mn.notes.ui.LockActivity
import com.mn.notes.ui.MainActivity
import com.mn.notes.ui.SettingsActivity
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SmokeTest {
    private val app get() = ApplicationProvider.getApplicationContext<App>()

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()

    private fun picture(): String {
        val name = "test.png"
        val bmp = Bitmap.createBitmap(64, 48, Bitmap.Config.ARGB_8888)
        Images.file(app, name).outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return name
    }

    @Test fun checklistRoundTrip() {
        val items = listOf(CheckItem("milk", true), CheckItem("bread"))
        assertEquals(items, Checklist.parse(Checklist.serialize(items)))
        assertEquals("a\nb", Checklist.toText(Checklist.fromText("a\n\nb")))
    }

    @Test fun jsonRoundTrip() {
        val n = Note(title = "t", body = "b", color = 3, pinned = true, category = "c", images = mutableListOf("x.jpg"))
        val back = Note.fromJson(JSONObject(n.toJson().toString()))
        assertEquals(n.copy(id = 0), back)
    }

    @Test fun backupRoundTrip() {
        val img = picture()
        Db.save(Note(title = "first", body = "hello", images = mutableListOf(img)))
        Db.save(Note(title = "list", body = Checklist.fromText("a\nb"), isChecklist = true))
        val out = ByteArrayOutputStream()
        Backup.export(app, out)
        val before = Db.all()
        Db.deleteForever(before.map { it.id })
        Images.file(app, img).delete()
        assertEquals(0, Db.all().size)
        val n = Backup.import(app, ByteArrayInputStream(out.toByteArray()))
        assertEquals(2, n)
        assertEquals(before.map { it.title }.toSet(), Db.all().map { it.title }.toSet())
        assertTrue(Images.file(app, img).exists())
        // importing again changes nothing
        assertEquals(0, Backup.import(app, ByteArrayInputStream(out.toByteArray())))
        assertEquals(-1, Backup.import(app, ByteArrayInputStream("nope".toByteArray())))
    }

    @Test fun pin() {
        Prefs.setPin("1234")
        assertTrue(Prefs.checkPin("1234"))
        assertTrue(!Prefs.checkPin("1235"))
        Prefs.clearPin()
    }

    @Test fun screensOpen() {
        val img = picture()
        Db.save(Note(title = "photo", body = "x", images = mutableListOf(img), audio = mutableListOf("v.m4a"),
            category = "Home", color = 2, pinned = true))
        Db.save(Note(title = "todo", body = Checklist.fromText("a\nb"), isChecklist = true))
        Db.save(Note(title = "old", trashed = System.currentTimeMillis()))
        Prefs.languageChosen = true

        ActivityScenario.launch(MainActivity::class.java).use { s ->
            idle()
            s.onActivity { a ->
                val list = a.findViewById<androidx.recyclerview.widget.RecyclerView>(R.id.list)
                assertEquals(3, list.adapter!!.itemCount) // a day label and two messages
                assertEquals(android.view.View.VISIBLE, a.findViewById<android.view.View>(R.id.pinnedBar).visibility)
                list.measure(1080, 1920); list.layout(0, 0, 1080, 1920)
                // tick the first task right in the chat
                val todoPos = (0 until list.adapter!!.itemCount).first { i ->
                    list.findViewHolderForAdapterPosition(i)?.itemView?.findViewById<android.view.ViewGroup>(R.id.todoRows)?.childCount ?: 0 > 0
                }
                list.findViewHolderForAdapterPosition(todoPos)!!.itemView
                    .findViewById<android.view.ViewGroup>(R.id.todoRows).getChildAt(0).performClick()
            }
            idle()
            // type a message and send it
            s.onActivity { a ->
                a.findViewById<android.widget.EditText>(R.id.input).setText("milk and bread")
                a.findViewById<android.view.View>(R.id.btnSend).performClick()
            }
            idle()
            assertTrue(Db.all().any { it.body == "milk and bread" && it.title.isEmpty() })
            s.onActivity { a ->
                assertEquals("", a.findViewById<android.widget.EditText>(R.id.input).text.toString())
                a.findViewById<android.view.View>(R.id.btnSearch).performClick()
                a.findViewById<android.widget.EditText>(R.id.search).setText("milk")
            }
            idle()
            s.onActivity { a ->
                assertEquals(2, a.findViewById<androidx.recyclerview.widget.RecyclerView>(R.id.list).adapter!!.itemCount)
                a.findViewById<android.view.View>(R.id.searchClose).performClick()
                a.findViewById<android.view.View>(R.id.pinnedBar).performClick()
            }
            idle()
            val todo = Db.all().first { it.title == "todo" }
            assertEquals(listOf(true, false), Checklist.parse(todo.body).map { it.checked })

            // open the box for an existing note, then rotate
            s.onActivity { a -> NoteSheet.open(a.supportFragmentManager, todo.id) }
            idle()
            s.recreate(); idle()
            s.onActivity { a -> (a.supportFragmentManager.findFragmentByTag("note") as NoteSheet).dismiss() }
            idle()
            assertEquals(todo.body, Db.get(todo.id)!!.body)

            // a new note written in the box is saved
            s.onActivity { a -> NoteSheet.open(a.supportFragmentManager, 0, false) }
            idle()
            s.onActivity { a ->
                val sheet = a.supportFragmentManager.findFragmentByTag("note") as NoteSheet
                sheet.requireView().findViewById<android.widget.EditText>(R.id.title).setText("brand new")
                sheet.requireView().findViewById<android.view.View>(R.id.save).performClick()
            }
            idle()
            assertTrue(Db.all().any { it.title == "brand new" })

            // a new to-do list: a task typed in the field is kept even without pressing +
            s.onActivity { a -> NoteSheet.open(a.supportFragmentManager, 0, true) }
            idle()
            s.onActivity { a ->
                a.findViewById<android.view.View>(R.id.btnMenu).performClick() // the menu opens
                a.showStats(true)
                a.showStats(false)
                val v = (a.supportFragmentManager.findFragmentByTag("note") as NoteSheet).requireView()
                v.findViewById<android.widget.EditText>(R.id.newTask).setText("call mom")
                v.findViewById<android.view.View>(R.id.addTask).performClick()
                v.findViewById<android.widget.EditText>(R.id.newTask).setText("buy bread")
                v.findViewById<android.view.View>(R.id.save).performClick()
            }
            idle()
            val list = Db.all().first { it.isChecklist && it.body.contains("call mom") }
            assertEquals(listOf("call mom", "buy bread"), Checklist.parse(list.body).map { it.text })

            // an empty box keeps nothing
            val count = Db.all().size
            s.onActivity { a -> NoteSheet.open(a.supportFragmentManager, 0, false) }
            idle()
            s.onActivity { a -> (a.supportFragmentManager.findFragmentByTag("note") as NoteSheet).dismiss() }
            idle()
            assertEquals(count, Db.all().size)
        }

        ActivityScenario.launch(SettingsActivity::class.java).use { idle() }
        ActivityScenario.launch<LockActivity>(Intent(app, LockActivity::class.java).putExtra(LockActivity.EXTRA_MODE, LockActivity.MODE_SET)).use { idle() }
        ActivityScenario.launch<ImageViewerActivity>(Intent(app, ImageViewerActivity::class.java)
            .putStringArrayListExtra(ImageViewerActivity.EXTRA_NAMES, arrayListOf(img))).use { idle() }
    }

    @Test fun upgradeFromVersion1() {
        Db.save(Note(title = "x")) // make sure the db exists, then turn it into a version 1 db
        val path = app.getDatabasePath("notes.db")
        android.database.sqlite.SQLiteDatabase.openDatabase(path.path, null, 0).use { db ->
            db.execSQL("CREATE TABLE n2 AS SELECT id,uid,title,body,checklist,color,pinned,archived,trashed,locked,category,reminder,images,created,updated FROM notes")
            db.execSQL("DROP TABLE notes"); db.execSQL("ALTER TABLE n2 RENAME TO notes")
            db.version = 1
        }
        Db.init(app)
        assertEquals("x", Db.all().single().title)
        Db.save(Note(title = "y", audio = mutableListOf("a.m4a")))
        assertEquals(listOf("a.m4a"), Db.all().first { it.title == "y" }.audio)
    }

    @Test fun lockedNoteAsksForPin() {
        Prefs.setPin("1234")
        Prefs.languageChosen = true
        App.instance.locked = false
        val n = Note(title = "secret", body = "s", locked = true)
        Db.save(n)
        ActivityScenario.launch<MainActivity>(Intent(app, MainActivity::class.java).putExtra(MainActivity.EXTRA_OPEN, n.id)).use { s ->
            idle()
            s.onActivity { a ->
                val next = shadowOf(a).nextStartedActivity
                assertEquals(LockActivity::class.java.name, next.component!!.className)
                assertTrue(a.supportFragmentManager.findFragmentByTag("note") == null)
            }
        }
        Prefs.clearPin()
    }
}
