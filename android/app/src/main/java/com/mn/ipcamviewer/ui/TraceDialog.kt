package com.mn.ipcamviewer.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.mn.ipcamviewer.R

/** Shows the technical log of a camera setup (every request and its answer code), with copy / send. */
object TraceDialog {
    fun show(c: Context, lines: List<String>) {
        val text = lines.joinToString("\n")
        val pad = (16 * c.resources.displayMetrics.density).toInt()
        val tv = TextView(c).apply {
            this.text = text
            setTextIsSelectable(true)
            typeface = Typeface.MONOSPACE
            textSize = 11f
            setPadding(pad, pad / 2, pad, 0)
            textDirection = TextView.TEXT_DIRECTION_LTR
        }
        MaterialAlertDialogBuilder(c)
            .setTitle(R.string.tech_details)
            .setView(ScrollView(c).apply { addView(tv) })
            .setPositiveButton(R.string.diag_share) { _, _ ->
                c.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), c.getString(R.string.tech_details)))
            }
            .setNeutralButton(R.string.diag_copy) { _, _ ->
                (c.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("log", text))
                Toast.makeText(c, R.string.diag_copied, Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }
}
