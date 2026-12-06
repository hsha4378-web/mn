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
        Db.save(Note(title = "ژمارەی پاسپۆرت", body = "A12345678\nبەسەرچوون: ٢٠٢٩", category = "زانیاری", pinned = true, color = 6))
        Db.save(Note(title = "قەرزی کاک دلشاد", body = "١٢٠ هەزار دینار، تا کۆتایی مانگ", category = "پارە",
            reminder = System.currentTimeMillis() + 86_400_000L, created = System.currentTimeMillis() - 2 * 86_400_000L,
            updated = System.currentTimeMillis() - 2 * 86_400_000L), touch = false)
        Db.save(Note(title = "بیرۆکەی پڕۆژە", body = "ئەپێک بۆ ڕێکخستنی کارەکانی ماڵ، لەگەڵ وێنە و دەنگ.", audio = mutableListOf("a.m4a")))
        Db.save(Note(title = "کارەکانی ئەمڕۆ", isChecklist = true,
            body = Checklist.serialize(listOf(
                com.mn.notes.data.CheckItem("کڕینی نان", true),
                com.mn.notes.data.CheckItem("تەلەفۆن بۆ دایکم", false),
                com.mn.notes.data.CheckItem("پارەدانی کارەبا", true),
                com.mn.notes.data.CheckItem("بردنی ئۆتۆمبێل بۆ چاککردنەوە", false))), category = "ماڵ"))
        Db.save(Note(title = "بازاڕ", isChecklist = true, color = 4,
            body = Checklist.serialize(listOf(com.mn.notes.data.CheckItem("شیر", true), com.mn.notes.data.CheckItem("هێلکە", true)))))
        ActivityScenario.launch(MainActivity::class.java).use { s ->
            idle()
            s.onActivity { a -> shot(a.window.decorView, "1-home") }
            s.onActivity { a -> a.findViewById<android.view.ViewGroup>(R.id.pills).getChildAt(2).performClick() }
            idle()
            s.onActivity { a -> shot(a.window.decorView, "2-todos") }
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
