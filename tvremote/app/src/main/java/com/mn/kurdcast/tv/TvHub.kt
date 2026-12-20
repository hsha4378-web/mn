package com.mn.kurdcast.tv

import android.app.Instrumentation
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.KeyEvent
import android.widget.Toast
import com.mn.kurdcast.Prefs
import com.mn.kurdcast.R
import com.mn.kurdcast.common.Protocol
import com.mn.kurdcast.common.UrlUtil
import org.json.JSONObject
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** One of our TV screens that can take commands from the phone. Called on the main thread. */
interface RemoteScreen {
    val screenKind: String
    /** true when the screen did it itself; false lets TvHub fall back (key injection, media keys, …). */
    fun onRemoteCommand(a: String, cmd: JSONObject): Boolean
    fun fillStatus(o: JSONObject)
}

/** Receives every command from the HTTP server and sends it to the right place. */
object TvHub {
    lateinit var app: Context
    @Volatile var screen: RemoteScreen? = null
    private val main = Handler(Looper.getMainLooper())
    private val instrumentation = Instrumentation()

    fun init(ctx: Context) { app = ctx.applicationContext }

    private fun <T> onMain(timeoutMs: Long = 2500, block: () -> T): T? {
        if (Looper.myLooper() == Looper.getMainLooper()) return block()
        var result: T? = null
        val latch = CountDownLatch(1)
        main.post { try { result = block() } catch (e: Exception) { } finally { latch.countDown() } }
        latch.await(timeoutMs, TimeUnit.MILLISECONDS)
        return result
    }

    private fun ok() = JSONObject().put("ok", true)
    private fun err(code: String) = JSONObject().put("ok", false).put("err", code)

    private val audio get() = app.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    /** Activities may be started from the background only with one of these (Android 10+). */
    fun canStartFromBackground(): Boolean =
        Build.VERSION.SDK_INT < 29 || KcAccessibilityService.instance != null ||
            (Build.VERSION.SDK_INT >= 23 && Settings.canDrawOverlays(app))

    fun status(): JSONObject {
        val o = JSONObject()
        val am = audio
        o.put("vol", am.getStreamVolume(AudioManager.STREAM_MUSIC))
        o.put("volMax", am.getStreamMaxVolume(AudioManager.STREAM_MUSIC))
        o.put("muted", Build.VERSION.SDK_INT >= 23 && am.isStreamMute(AudioManager.STREAM_MUSIC))
        o.put("acc", KcAccessibilityService.instance != null)
        o.put("bg", canStartFromBackground())
        o.put("name", TvService.deviceName(app))
        val s = screen
        o.put("screen", s?.screenKind ?: Protocol.SCREEN_OTHER)
        if (s != null) onMain { s.fillStatus(o) }
        return o
    }

    fun handle(cmd: JSONObject): JSONObject {
        val a = cmd.optString("a")
        return try {
            when (a) {
                "open" -> open(cmd)
                "vol" -> volume(cmd)
                "launch" -> launch(cmd.optString("pkg"))
                "close" -> { startActivity(Intent(app, TvHomeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)); ok() }
                "key" -> key(cmd)
                "settings" -> { startActivity(Intent(Settings.ACTION_SETTINGS)); ok() }
                else -> {
                    val s = screen
                    if (s != null && onMain { s.onRemoteCommand(a, cmd) } == true) ok() else fallback(a, cmd)
                }
            }
        } catch (e: Exception) {
            err(e.javaClass.simpleName + ": " + (e.message ?: ""))
        }
    }

    private fun startActivity(i: Intent): Boolean {
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try { app.startActivity(i); true } catch (e: ActivityNotFoundException) { false }
    }

    private fun open(cmd: JSONObject): JSONObject {
        val url = UrlUtil.normalize(cmd.optString("url"))
        if (url.isEmpty()) return err("empty")
        val mode = cmd.optString("mode", Protocol.MODE_AUTO)
        val title = cmd.optString("title").ifBlank { UrlUtil.titleOf(url) }
        val usePlayer = mode == Protocol.MODE_PLAYER || (mode == Protocol.MODE_AUTO && UrlUtil.isDirectMedia(url))
        val i = if (usePlayer) Intent(app, PlayerActivity::class.java) else Intent(app, BrowserActivity::class.java)
        i.putExtra("url", url).putExtra("title", title).putExtra("mode", mode)
            .putExtra("referer", cmd.optString("referer")).putExtra("ua", cmd.optString("ua"))
            .putExtra("sub", cmd.optString("sub")).putExtra("start", cmd.optLong("start", 0))
            .putExtra("headers", cmd.optJSONObject("headers")?.toString() ?: "")
        Prefs(app).addHistory(url, title, if (usePlayer) Protocol.MODE_PLAYER else Protocol.MODE_BROWSER, "tv_history", 30)
        val background = screen == null
        main.post { startActivity(i) }
        return if (background && !canStartFromBackground()) err("background") else ok()
    }

    private fun volume(cmd: JSONObject): JSONObject {
        val am = audio
        val flags = AudioManager.FLAG_SHOW_UI
        when (cmd.optString("v")) {
            "up" -> am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, flags)
            "down" -> am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, flags)
            "mute" -> if (Build.VERSION.SDK_INT >= 23) am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_TOGGLE_MUTE, flags)
                else am.setStreamMute(AudioManager.STREAM_MUSIC, am.getStreamVolume(AudioManager.STREAM_MUSIC) > 0)
            "set" -> am.setStreamVolume(AudioManager.STREAM_MUSIC, cmd.optInt("level").coerceIn(0, am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)), flags)
        }
        return ok()
    }

    private fun launch(pkg: String): JSONObject {
        val pm = app.packageManager
        val i = (if (Build.VERSION.SDK_INT >= 21) pm.getLeanbackLaunchIntentForPackage(pkg) else null)
            ?: pm.getLaunchIntentForPackage(pkg) ?: return err("notfound")
        val background = screen == null
        main.post { startActivity(i) }
        return if (background && !canStartFromBackground()) err("background") else ok()
    }

    private val keyCodes = mapOf(
        "up" to KeyEvent.KEYCODE_DPAD_UP, "down" to KeyEvent.KEYCODE_DPAD_DOWN,
        "left" to KeyEvent.KEYCODE_DPAD_LEFT, "right" to KeyEvent.KEYCODE_DPAD_RIGHT,
        "ok" to KeyEvent.KEYCODE_DPAD_CENTER, "back" to KeyEvent.KEYCODE_BACK,
        "menu" to KeyEvent.KEYCODE_MENU, "home" to KeyEvent.KEYCODE_HOME,
        "enter" to KeyEvent.KEYCODE_ENTER, "backspace" to KeyEvent.KEYCODE_DEL,
        "tab" to KeyEvent.KEYCODE_TAB, "space" to KeyEvent.KEYCODE_SPACE,
    )

    private fun key(cmd: JSONObject): JSONObject {
        val k = cmd.optString("k")
        val s = screen
        // 1) our own screen understands the key (player seeks, browser moves the cursor, …)
        if (s != null && k != "home" && onMain { s.onRemoteCommand("key", cmd) } == true) return ok()
        val acc = KcAccessibilityService.instance
        // 2) Home / recents / notifications: only the system can do them
        when (k) {
            "home" -> {
                if (acc != null) { acc.global(KcAccessibilityService.HOME); return ok() }
                startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)); return ok()
            }
            "recents" -> return if (acc?.global(KcAccessibilityService.RECENTS) == true) ok() else err("accessibility")
            "notifications" -> return if (acc?.global(KcAccessibilityService.NOTIFICATIONS) == true) ok() else err("accessibility")
            "power" -> return if (acc?.global(KcAccessibilityService.LOCK) == true) ok() else err("accessibility")
        }
        val code = keyCodes[k] ?: return err("key")
        // 3) one of our windows is in front: inject the key into it
        if (s != null) {
            try { instrumentation.sendKeyDownUpSync(code); return ok() } catch (e: Exception) { }
        }
        // 4) another app is in front: accessibility moves the focus there
        if (acc != null && acc.key(k)) return ok()
        return err("accessibility")
    }

    /** Commands the screen in front did not take. */
    private fun fallback(a: String, cmd: JSONObject): JSONObject {
        val acc = KcAccessibilityService.instance
        return when (a) {
            "media" -> {
                val code = when (cmd.optString("m")) {
                    "toggle" -> KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
                    "play" -> KeyEvent.KEYCODE_MEDIA_PLAY
                    "pause" -> KeyEvent.KEYCODE_MEDIA_PAUSE
                    "stop" -> KeyEvent.KEYCODE_MEDIA_STOP
                    "next" -> KeyEvent.KEYCODE_MEDIA_NEXT
                    "prev" -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
                    "rel" -> if (cmd.optLong("v") >= 0) KeyEvent.KEYCODE_MEDIA_FAST_FORWARD else KeyEvent.KEYCODE_MEDIA_REWIND
                    else -> return err("screen")
                }
                mediaKey(code); ok()
            }
            "text" -> if (acc?.typeText(cmd.optString("t"), cmd.optBoolean("enter")) == true) ok() else err("accessibility")
            "mouse" -> if (acc != null && acc.mouse(cmd)) ok() else err("accessibility")
            else -> err("screen")
        }
    }

    private fun mediaKey(code: Int) {
        val am = audio
        val now = SystemClock.uptimeMillis()
        am.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, code, 0))
        am.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, code, 0))
    }

    fun toast(text: String) = main.post { Toast.makeText(app, text, Toast.LENGTH_LONG).show() }

    fun showPairCode() = toast(app.getString(R.string.tv_pair_toast, Prefs(app).pairCode))

    @Suppress("unused")
    fun openUri(uri: Uri) = startActivity(Intent(Intent.ACTION_VIEW, uri))
}
