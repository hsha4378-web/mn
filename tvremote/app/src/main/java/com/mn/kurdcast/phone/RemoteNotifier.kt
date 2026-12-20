package com.mn.kurdcast.phone

import android.Manifest
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.widget.RemoteViews
import androidx.annotation.RequiresApi
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.mn.kurdcast.App
import com.mn.kurdcast.R
import org.json.JSONObject

/** Remote buttons outside the app: notification (also on the lock screen), home-screen widget, Quick Settings tile. */
object RemoteNotifier {
    private const val ID = 7
    private var lastSig = ""

    private fun action(ctx: Context, what: String, req: Int): PendingIntent =
        PendingIntent.getBroadcast(ctx, req, Intent(ctx, RemoteActionReceiver::class.java).setAction("com.mn.kurdcast.REMOTE").putExtra("do", what),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    fun show(ctx: Context, title: String, playing: Boolean) {
        val sig = "$title|$playing"
        if (sig == lastSig) return
        lastSig = sig
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val open = PendingIntent.getActivity(ctx, 0, Intent(ctx, RemoteActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(ctx, App.CHANNEL)
            .setSmallIcon(R.drawable.ic_cast)
            .setContentTitle(title.ifBlank { TvClient.name ?: ctx.getString(R.string.app_name) })
            .setContentText(TvClient.name ?: "")
            .setContentIntent(open)
            .setOnlyAlertOnce(true)
            .setOngoing(playing)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .addAction(0, "⏪", action(ctx, "rew", 1))
            .addAction(0, if (playing) "⏸" else "▶", action(ctx, "toggle", 2))
            .addAction(0, "⏩", action(ctx, "fwd", 3))
            .addAction(0, "🔉", action(ctx, "voldown", 4))
            .addAction(0, "🔊", action(ctx, "volup", 5))
            .setStyle(androidx.media.app.NotificationCompat.MediaStyle().setShowActionsInCompactView(0, 1, 2))
            .build()
        try { NotificationManagerCompat.from(ctx).notify(ID, n) } catch (e: SecurityException) { }
    }

    fun hide(ctx: Context) { lastSig = ""; NotificationManagerCompat.from(ctx).cancel(ID) }

    fun command(what: String): JSONObject? = when (what) {
        "toggle" -> JSONObject().put("a", "media").put("m", "toggle")
        "rew" -> JSONObject().put("a", "media").put("m", "rel").put("v", -10000)
        "fwd" -> JSONObject().put("a", "media").put("m", "rel").put("v", 10000)
        "volup" -> JSONObject().put("a", "vol").put("v", "up")
        "voldown" -> JSONObject().put("a", "vol").put("v", "down")
        "ok" -> JSONObject().put("a", "key").put("k", "ok")
        "back" -> JSONObject().put("a", "key").put("k", "back")
        "next" -> JSONObject().put("a", "media").put("m", "next")
        else -> null
    }
}

class RemoteActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        TvClient.init(context)
        val cmd = RemoteNotifier.command(intent.getStringExtra("do").orEmpty()) ?: return
        val done = goAsync()
        TvClient.cmd(cmd) { done.finish() }
    }
}

/** 4×1 home-screen widget: ⏪ ⏯ ⏩ 🔉 🔊 */
class RemoteWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        val v = RemoteViews(ctx.packageName, R.layout.widget_remote)
        fun pi(what: String, req: Int) = PendingIntent.getBroadcast(ctx, 100 + req,
            Intent(ctx, RemoteActionReceiver::class.java).setAction("com.mn.kurdcast.REMOTE").putExtra("do", what),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        v.setOnClickPendingIntent(R.id.w_rew, pi("rew", 1))
        v.setOnClickPendingIntent(R.id.w_toggle, pi("toggle", 2))
        v.setOnClickPendingIntent(R.id.w_fwd, pi("fwd", 3))
        v.setOnClickPendingIntent(R.id.w_voldown, pi("voldown", 4))
        v.setOnClickPendingIntent(R.id.w_volup, pi("volup", 5))
        v.setOnClickPendingIntent(R.id.w_open, PendingIntent.getActivity(ctx, 0, Intent(ctx, RemoteActivity::class.java), PendingIntent.FLAG_IMMUTABLE))
        mgr.updateAppWidget(ids, v)
    }

    companion object {
        fun refresh(ctx: Context) {
            val mgr = AppWidgetManager.getInstance(ctx)
            val ids = mgr.getAppWidgetIds(ComponentName(ctx, RemoteWidget::class.java))
            if (ids.isNotEmpty()) RemoteWidget().onUpdate(ctx, mgr, ids)
        }
    }
}

/** Quick Settings tile: play / pause on the TV without opening anything. */
@RequiresApi(24)
class RemoteTileService : TileService() {
    override fun onStartListening() {
        qsTile?.apply { state = Tile.STATE_INACTIVE; label = getString(R.string.tile_label); updateTile() }
    }

    override fun onClick() {
        TvClient.init(this)
        qsTile?.apply { state = Tile.STATE_ACTIVE; updateTile() }
        TvClient.cmd(JSONObject().put("a", "media").put("m", "toggle")) {
            qsTile?.apply { state = Tile.STATE_INACTIVE; updateTile() }
        }
    }
}
