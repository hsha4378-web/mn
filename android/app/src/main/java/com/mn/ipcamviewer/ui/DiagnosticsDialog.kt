package com.mn.ipcamviewer.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.mn.ipcamviewer.R
import com.mn.ipcamviewer.player.CameraView
import com.mn.ipcamviewer.player.VlcLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Shows why a camera has no picture: the view's own report plus recent player (VLC) warnings and errors. */
object DiagnosticsDialog {
    fun show(activity: AppCompatActivity, view: CameraView, onDismiss: () -> Unit = {}) {
        val pad = (16 * activity.resources.displayMetrics.density).toInt()
        val text = TextView(activity).apply {
            setTextIsSelectable(true)
            typeface = Typeface.MONOSPACE
            textSize = 11f
            setPadding(pad, pad / 2, pad, 0)
            textDirection = TextView.TEXT_DIRECTION_LTR
        }
        val scroll = ScrollView(activity).apply { addView(text) }
        var report = view.diagnosticsReport()
        text.text = report
        MaterialAlertDialogBuilder(activity)
            .setTitle(R.string.diagnostics)
            .setView(scroll)
            .setPositiveButton(R.string.diag_share) { _, _ ->
                val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, report)
                activity.startActivity(Intent.createChooser(send, activity.getString(R.string.diagnostics)))
            }
            .setNeutralButton(R.string.diag_copy) { _, _ ->
                val cm = activity.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("diagnostics", report))
                Toast.makeText(activity, R.string.diag_copied, Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton(R.string.cancel, null)
            .setOnDismissListener { onDismiss() }
            .show()
        activity.lifecycleScope.launch {
            val vlc = withContext(Dispatchers.IO) { vlcLog() }
            if (vlc.isNotEmpty()) {
                report = report + "\n" + activity.getString(R.string.diag_vlc_log) + "\n" + vlc
                text.text = report
            }
        }
    }

    /** recent player (VLC) warnings and errors of all cameras */
    private fun vlcLog(): String =
        VlcLog.read().filter { it.level in "WEF" }.takeLast(40).joinToString("\n") { it.text }
}
