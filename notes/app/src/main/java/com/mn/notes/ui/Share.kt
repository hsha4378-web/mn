package com.mn.notes.ui

import android.content.Context
import android.content.Intent
import com.mn.notes.R
import com.mn.notes.data.Images
import com.mn.notes.data.Note

object Share {
    fun note(c: Context, n: Note) {
        val text = n.plainText()
        val uris = ArrayList(n.images.filter { Images.file(c, it).exists() }.map { Images.uri(c, it) })
        val i = when {
            uris.isEmpty() -> Intent(Intent.ACTION_SEND).setType("text/plain")
            uris.size == 1 -> Intent(Intent.ACTION_SEND).setType("image/*").putExtra(Intent.EXTRA_STREAM, uris[0])
            else -> Intent(Intent.ACTION_SEND_MULTIPLE).setType("image/*").putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
        }
        if (text.isNotBlank()) i.putExtra(Intent.EXTRA_TEXT, text)
        if (n.title.isNotBlank()) i.putExtra(Intent.EXTRA_SUBJECT, n.title)
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        c.startActivity(Intent.createChooser(i, c.getString(R.string.share)))
    }
}
