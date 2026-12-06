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
import com.mn.notes.ui.EditorActivity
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
        Db.save(Note(title = "photo", body = "x", images = mutableListOf(img), category = "Home", color = 2, pinned = true))
        Db.save(Note(title = "todo", body = Checklist.fromText("a\nb"), isChecklist = true))
        Db.save(Note(title = "old", trashed = System.currentTimeMillis()))
        Prefs.languageChosen = true

        ActivityScenario.launch(MainActivity::class.java).use { s ->
            idle()
            s.onActivity { a ->
                val list = a.findViewById<androidx.recyclerview.widget.RecyclerView>(R.id.list)
                assertEquals(2, list.adapter!!.itemCount)
            }
        }
        val id = Db.all().first { it.title == "photo" }.id
        ActivityScenario.launch<EditorActivity>(Intent(app, EditorActivity::class.java).putExtra(EditorActivity.EXTRA_ID, id)).use { idle() }
        val todo = Db.all().first { it.title == "todo" }.id
        ActivityScenario.launch<EditorActivity>(Intent(app, EditorActivity::class.java).putExtra(EditorActivity.EXTRA_ID, todo)).use { s ->
            idle()
            s.recreate(); idle()
        }
        assertEquals(Checklist.fromText("a\nb"), Db.get(todo)!!.body)

        // a new note is saved when the editor closes
        ActivityScenario.launch<EditorActivity>(Intent(app, EditorActivity::class.java)).use { s ->
            idle()
            s.onActivity { a -> a.findViewById<android.widget.EditText>(R.id.body).setText("brand new") }
        }
        assertTrue(Db.all().any { it.body == "brand new" })
        // an empty new note is not kept
        val count = Db.all().size
        ActivityScenario.launch<EditorActivity>(Intent(app, EditorActivity::class.java).putExtra(EditorActivity.EXTRA_CHECKLIST, true)).use { idle() }
        assertEquals(count, Db.all().size)

        ActivityScenario.launch(SettingsActivity::class.java).use { idle() }
        ActivityScenario.launch<LockActivity>(Intent(app, LockActivity::class.java).putExtra(LockActivity.EXTRA_MODE, LockActivity.MODE_SET)).use { idle() }
        ActivityScenario.launch<ImageViewerActivity>(Intent(app, ImageViewerActivity::class.java)
            .putStringArrayListExtra(ImageViewerActivity.EXTRA_NAMES, arrayListOf(img))).use { idle() }
    }

    @Test fun lockedNoteAsksForPin() {
        Prefs.setPin("1234")
        App.instance.locked = false
        val n = Note(title = "secret", body = "s", locked = true)
        Db.save(n)
        ActivityScenario.launch<EditorActivity>(Intent(app, EditorActivity::class.java).putExtra(EditorActivity.EXTRA_ID, n.id)).use { s ->
            idle()
            s.onActivity { a ->
                val next = shadowOf(a).nextStartedActivity
                assertEquals(LockActivity::class.java.name, next.component!!.className)
            }
        }
        Prefs.clearPin()
    }
}
