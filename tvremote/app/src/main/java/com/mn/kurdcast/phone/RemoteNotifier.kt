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
            .setStyle(androidx.media.app.NotificationCompat.MediaStyle().setShowActionsInCompactView(0, 1, 2).also { st -> sessionToken()?.let { st.setMediaSession(it) } })
            .build()
        try { NotificationManagerCompat.from(ctx).notify(ID, n) } catch (e: SecurityException) { }
    }

    /** A new version is waiting, but Android wants a tap on this phone first. */
    fun newVersion(ctx: Context, name: String) = notice(ctx, ctx.getString(R.string.self_found, name), ctx.getString(R.string.self_tap))

    /** This phone's KurdCast has just been updated (Android closed it): a tap opens it, and it updates the TV. */
    fun updated(ctx: Context) = notice(ctx, ctx.getString(R.string.self_done, com.mn.kurdcast.BuildConfig.VERSION_NAME), ctx.getString(R.string.self_done_text))

    private fun notice(ctx: Context, title: String, text: String) {
        val open = PendingIntent.getActivity(ctx, 8, Intent(ctx, com.mn.kurdcast.LaunchActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(ctx, App.CHANNEL).setSmallIcon(R.drawable.ic_cast)
            .setContentTitle(title)
            .setContentText(text).setContentIntent(open).setAutoCancel(true).build()
        try { NotificationManagerCompat.from(ctx).notify(8, n) } catch (e: SecurityException) { }
    }

    fun hide(ctx: Context) {
        lastSig = ""
        NotificationManagerCompat.from(ctx).cancel(ID)
        session?.isActive = false
    }

    // ---------- phone volume keys → TV volume, also with the screen locked ----------
    private var session: android.support.v4.media.session.MediaSessionCompat? = null
    private var provider: androidx.media.VolumeProviderCompat? = null

    /**
     * While a film plays on the TV, the phone's volume keys and volume slider move the TV's volume
     * (the slider shows the TV's own level). Not while the phone itself plays the film's sound.
     */
    fun volumeSession(ctx: Context, active: Boolean, vol: Int, max: Int) {
        if (!active || ListenService.running || max <= 0) { session?.isActive = false; return }
        val s = session ?: android.support.v4.media.session.MediaSessionCompat(ctx.applicationContext, "kurdcast-tv").also { ms ->
            session = ms
            ms.setCallback(object : android.support.v4.media.session.MediaSessionCompat.Callback() {
                override fun onPlay() { TvClient.cmd(JSONObject().put("a", "media").put("m", "toggle")) }
                override fun onPause() { TvClient.cmd(JSONObject().put("a", "media").put("m", "toggle")) }
            })
            ms.setPlaybackState(android.support.v4.media.session.PlaybackStateCompat.Builder()
                .setState(android.support.v4.media.session.PlaybackStateCompat.STATE_PLAYING, 0, 1f)
                .setActions(android.support.v4.media.session.PlaybackStateCompat.ACTION_PLAY_PAUSE).build())
        }
        val p = provider
        if (p == null || p.maxVolume != max) {
            provider = object : androidx.media.VolumeProviderCompat(VOLUME_CONTROL_ABSOLUTE, max, vol) {
                override fun onAdjustVolume(direction: Int) {
                    if (direction == 0) return
                    TvClient.cmd(JSONObject().put("a", "vol").put("v", if (direction > 0) "up" else "down")) { r -> if (r.has("vol")) currentVolume = r.optInt("vol") }
                }
                override fun onSetVolumeTo(volume: Int) {
                    currentVolume = volume
                    TvClient.cmd(JSONObject().put("a", "vol").put("v", "set").put("level", volume))
                }
            }.also { s.setPlaybackToRemote(it) }
        } else if (p.currentVolume != vol) p.currentVolume = vol
        if (!s.isActive) s.isActive = true
    }

    fun sessionToken() = session?.sessionToken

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
