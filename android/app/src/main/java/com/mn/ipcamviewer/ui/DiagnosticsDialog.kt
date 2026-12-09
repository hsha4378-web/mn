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
import com.mn.ipcamviewer.net.Hikvision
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
        val box = android.widget.LinearLayout(activity).apply { orientation = android.widget.LinearLayout.VERTICAL }
        // Hikvision: one tap sets the channel to plain H.264 (no H.265+ / Smart Codec), which every phone plays
        val hikId = Hikvision.channelId(view.streamUrl)
        if (hikId != null) box.addView(com.google.android.material.button.MaterialButton(activity).apply {
            setText(R.string.hik_set_h264)
            isAllCaps = false
            setOnClickListener { confirmH264(activity, view, hikId) }
        }, android.widget.LinearLayout.LayoutParams(-1, -2).apply { setMargins(pad, pad / 2, pad, 0) })
        box.addView(text)
        val scroll = ScrollView(activity).apply { addView(box) }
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

    private fun confirmH264(activity: AppCompatActivity, view: CameraView, id: Int) {
        MaterialAlertDialogBuilder(activity)
            .setTitle(R.string.hik_set_h264)
            .setMessage(R.string.hik_set_h264_confirm)
            .setPositiveButton(R.string.hik_set_h264_go) { _, _ ->
                val cam = view.camera
                val host = CameraView.hostOf(view.streamUrl)
                activity.lifecycleScope.launch {
                    val err = withContext(Dispatchers.IO) {
                        var last: String? = "?"
                        for (port in listOf(cam.onvifPort, 80, 8080).filter { it > 0 }.distinct()) {
                            last = runCatching { Hikvision.setPlainH264(host, port, cam.username, cam.password, id) }.getOrElse { it.javaClass.simpleName }
                            if (last == null || last.startsWith("HTTP 401")) break
                        }
                        last
                    }
                    if (err == null) {
                        Toast.makeText(activity, R.string.hik_set_h264_done, Toast.LENGTH_LONG).show()
                        view.reconnect()
                    } else {
                        Toast.makeText(activity, activity.getString(R.string.hik_set_h264_failed, err), Toast.LENGTH_LONG).show()
                    }
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    /** recent player (VLC) warnings and errors of all cameras */
    private fun vlcLog(): String =
        VlcLog.read().filter { it.level in "WEF" }.takeLast(40).joinToString("\n") { it.text }
}
