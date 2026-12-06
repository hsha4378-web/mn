package com.mn.notes

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import androidx.test.core.app.ActivityScenario
import com.mn.notes.data.Checklist
import com.mn.notes.data.Db
import com.mn.notes.data.Note
import com.mn.notes.data.Prefs
import com.mn.notes.ui.MainActivity
import com.mn.notes.ui.NoteSheet
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Not a check: draws the screens into build/shots so a person can look at them. Run with -Dshots=true. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "b+ckb-ldrtl-w411dp-h891dp-xxhdpi")
class ScreenshotTest {
    private fun idle() = shadowOf(Looper.getMainLooper()).idle()

    private fun shot(v: View, name: String) {
        val bmp = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        v.draw(Canvas(bmp))
        val dir = File("build/shots").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun shots() {
        if (System.getProperty("shots") != "true") return
        Prefs.languageChosen = true
        Prefs.backupTipDismissed = true
        AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags("ckb"))
        val now = System.currentTimeMillis()
        val day = 86_400_000L
        fun msg(n: Note, ago: Long) { n.created = now - ago; n.updated = n.created; Db.save(n, touch = false) }
        // a picture with a soft gradient, standing in for a photo
        val pic = "shot.png"
        val bmp = Bitmap.createBitmap(800, 600, Bitmap.Config.ARGB_8888)
        Canvas(bmp).drawPaint(android.graphics.Paint().apply {
            shader = android.graphics.LinearGradient(0f, 0f, 800f, 600f, 0xFF6A8DFF.toInt(), 0xFFFFB36B.toInt(), android.graphics.Shader.TileMode.CLAMP)
        })
        com.mn.notes.data.Images.file(androidx.test.core.app.ApplicationProvider.getApplicationContext(), pic)
            .outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 90, it) }
        msg(Note(body = "ژمارەی پاسپۆرت: A12345678\nبەسەرچوون: 2029", category = "زانیاری", pinned = true), day + 3 * 3600_000L)
        msg(Note(body = "قەرزی کاک دلشاد: 120 هەزار دینار، تا کۆتایی مانگ", reminder = now + day), day + 3600_000L)
        msg(Note(body = "وێنەی پسوولەی کارەبا", images = mutableListOf(pic)), 5 * 3600_000L)
        msg(Note(audio = mutableListOf("a.m4a")), 3 * 3600_000L)
        msg(Note(title = "کارەکانی ئەمڕۆ", isChecklist = true,
            body = Checklist.serialize(listOf(
                com.mn.notes.data.CheckItem("کڕینی نان", true),
                com.mn.notes.data.CheckItem("تەلەفۆن بۆ دایکم", false),
                com.mn.notes.data.CheckItem("پارەدانی کارەبا", true),
                com.mn.notes.data.CheckItem("بردنی ئۆتۆمبێل بۆ چاککردنەوە", false)))), 3600_000L)
        msg(Note(body = "سبەینێ کاتژمێر 10 کۆبوونەوە 👍"), 10 * 60_000L)
        ActivityScenario.launch(MainActivity::class.java).use { s ->
            idle()
            s.onActivity { a -> shot(a.window.decorView, "1-home") }
            s.onActivity { a -> a.findViewById<android.widget.EditText>(R.id.input).setText("ژمارەی دکتۆر: 0750 123 4567") }
            idle()
            s.onActivity { a -> shot(a.window.decorView, "2-typing") }
            s.onActivity { a -> a.findViewById<android.widget.EditText>(R.id.input).setText("") }
            s.onActivity { a -> a.showStats(true) }
            idle()
            s.onActivity { a -> shot(a.window.decorView, "5-stats") }
            s.onActivity { a -> a.showStats(false) }
            idle()
            val todo = Db.all().first { it.title == "کارەکانی ئەمڕۆ" }.id
            s.onActivity { a -> NoteSheet.open(a.supportFragmentManager, todo) }
            idle()
            s.onActivity { a ->
                val sheet = a.supportFragmentManager.findFragmentByTag("note") as NoteSheet
                shot(sheet.dialog!!.window!!.decorView, "3-todo-box")
                sheet.dismiss()
            }
            idle()
            s.onActivity { a -> NoteSheet.open(a.supportFragmentManager, 0, false) }
            idle()
            s.onActivity { a ->
                val sheet = a.supportFragmentManager.findFragmentByTag("note") as NoteSheet
                shot(sheet.dialog!!.window!!.decorView, "4-note-box")
            }
        }
    }
}
