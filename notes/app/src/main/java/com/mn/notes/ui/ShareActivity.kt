package com.mn.notes.ui

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.mn.notes.data.Db
import com.mn.notes.data.Images
import com.mn.notes.data.Note
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Receives text and pictures shared from other apps and turns them into a new note. */
class ShareActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null) { finish(); return }
        val i = intent
        val uris = mutableListOf<Uri>()
        if (i.action == Intent.ACTION_SEND_MULTIPLE) streams(i)?.let { uris += it }
        else stream(i)?.let { uris += it }
        val text = i.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString() ?: ""
        val subject = i.getStringExtra(Intent.EXTRA_SUBJECT) ?: ""
        lifecycleScope.launch {
            val note = withContext(Dispatchers.IO) {
                val n = Note(title = subject, body = text)
                n.images.addAll(uris.filter { contentResolver.getType(it)?.startsWith("image/") != false }
                    .mapNotNull { Images.import(applicationContext, it) })
                if (n.isEmpty) null else n.also { Db.save(it) }
            }
            if (note != null) startActivity(Intent(this@ShareActivity, MainActivity::class.java)
                .putExtra(MainActivity.EXTRA_OPEN, note.id)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))
            finish()
        }
    }

    @Suppress("DEPRECATION")
    private fun stream(i: Intent): Uri? =
        if (Build.VERSION.SDK_INT >= 33) i.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        else i.getParcelableExtra(Intent.EXTRA_STREAM)

    @Suppress("DEPRECATION")
    private fun streams(i: Intent): List<Uri>? =
        if (Build.VERSION.SDK_INT >= 33) i.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)
        else i.getParcelableArrayListExtra(Intent.EXTRA_STREAM)
}
