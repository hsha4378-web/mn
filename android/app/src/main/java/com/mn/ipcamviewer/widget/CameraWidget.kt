package com.mn.ipcamviewer.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.mn.ipcamviewer.R
import com.mn.ipcamviewer.data.CameraStore
import com.mn.ipcamviewer.net.Endpoint
import com.mn.ipcamviewer.net.Snapshots
import com.mn.ipcamviewer.ui.PlayerActivity
import java.text.DateFormat
import java.util.Date
import java.util.concurrent.Executors

/** Home-screen widget: the latest picture of one camera. Tap the picture to open it, ↻ to refresh. */
class CameraWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val pending = goAsync()
        EXEC.execute {
            try { ids.forEach { update(context, manager, it) } } finally { pending.finish() }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_REFRESH) {
            val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, -1)
            if (id >= 0) {
                val m = AppWidgetManager.getInstance(context)
                val v = RemoteViews(context.packageName, R.layout.widget_camera)
                v.setTextViewText(R.id.widgetStatus, context.getString(R.string.loading))
                m.partiallyUpdateAppWidget(id, v)
                onUpdate(context, m, intArrayOf(id))
            }
            return
        }
        super.onReceive(context, intent)
    }

    override fun onDeleted(context: Context, ids: IntArray) {
        val p = prefs(context).edit()
        ids.forEach { p.remove("widget_$it") }
        p.apply()
    }

    companion object {
        const val ACTION_REFRESH = "com.mn.ipcamviewer.WIDGET_REFRESH"
        private val EXEC = Executors.newSingleThreadExecutor()

        private fun prefs(c: Context) = c.getSharedPreferences("ipcam", Context.MODE_PRIVATE)
        fun cameraOf(c: Context, widgetId: Int) = prefs(c).getString("widget_$widgetId", "") ?: ""
        fun setCamera(c: Context, widgetId: Int, cameraId: String) = prefs(c).edit().putString("widget_$widgetId", cameraId).apply()

        /** refresh every widget (e.g. after the camera list changed) */
        fun updateAll(c: Context) {
            val m = AppWidgetManager.getInstance(c)
            val ids = m.getAppWidgetIds(ComponentName(c, CameraWidget::class.java))
            if (ids.isNotEmpty()) c.sendBroadcast(Intent(c, CameraWidget::class.java)
                .setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE).putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids))
        }

        /** background thread */
        fun update(c: Context, m: AppWidgetManager, widgetId: Int) {
            val v = RemoteViews(c.packageName, R.layout.widget_camera)
            val cam = CameraStore.get(c).get(cameraOf(c, widgetId))
            val refresh = PendingIntent.getBroadcast(c, widgetId,
                Intent(c, CameraWidget::class.java).setAction(ACTION_REFRESH).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            v.setOnClickPendingIntent(R.id.widgetRefresh, refresh)
            if (cam == null) {
                v.setTextViewText(R.id.widgetStatus, c.getString(R.string.widget_no_camera))
                v.setTextViewText(R.id.widgetName, "")
                m.updateAppWidget(widgetId, v)
                return
            }
            v.setOnClickPendingIntent(R.id.widgetImage, PendingIntent.getActivity(c, 1000 + widgetId,
                Intent(c, PlayerActivity::class.java).putExtra(PlayerActivity.EXTRA_ID, cam.id).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            if (Endpoint.stale(cam)) Endpoint.refresh(cam)
            val bmp = runCatching { Snapshots.fetch(cam, 640) }.getOrNull()
            val time = DateFormat.getTimeInstance(DateFormat.SHORT).format(Date())
            v.setTextViewText(R.id.widgetName, "${cam.name} · $time")
            if (bmp != null) {
                v.setImageViewBitmap(R.id.widgetImage, bmp)
                v.setTextViewText(R.id.widgetStatus, "")
            } else {
                v.setTextViewText(R.id.widgetStatus, c.getString(R.string.widget_no_picture) + "\n" + (Snapshots.lastError[cam.id] ?: ""))
            }
            m.updateAppWidget(widgetId, v)
        }
    }
}
