package com.mn.ipcamviewer.widget

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.mn.ipcamviewer.R
import com.mn.ipcamviewer.data.CameraStore
import java.util.concurrent.Executors

/** Shown when a widget is placed: choose its camera. */
class CameraWidgetConfig : androidx.appcompat.app.AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        setResult(Activity.RESULT_CANCELED, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
        if (id == AppWidgetManager.INVALID_APPWIDGET_ID) { finish(); return }
        val cams = CameraStore.get(this).cameras.toList()
        if (cams.isEmpty()) {
            MaterialAlertDialogBuilder(this).setMessage(R.string.widget_add_camera_first)
                .setPositiveButton(android.R.string.ok) { _, _ -> finish() }.setOnCancelListener { finish() }.show()
            return
        }
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.widget_choose_camera)
            .setItems(cams.map { it.name }.toTypedArray()) { _, i ->
                CameraWidget.setCamera(this, id, cams[i].id)
                val m = AppWidgetManager.getInstance(this)
                val app = applicationContext
                Executors.newSingleThreadExecutor().execute { CameraWidget.update(app, m, id) }
                setResult(Activity.RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
                finish()
            }
            .setOnCancelListener { finish() }
            .show()
    }
}
