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
import com.mn.kurdcast.common.Diag
import com.mn.kurdcast.common.Site
import com.mn.kurdcast.common.UrlUtil
import com.mn.kurdcast.common.YouTube
import org.json.JSONArray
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

    /** Videos waiting to be played after the current one (each one is an "open" command). */
    val queue = java.util.concurrent.CopyOnWriteArrayList<JSONObject>()
    @Volatile var sleepAt = 0L
    /** The phone plays the film's sound: the TV player stays silent, also for the next video. */
    @Volatile var filmMuted = false
    @Volatile var lastListenAt = 0L
    @Volatile var sites: List<Site> = Site.DEFAULTS
    /** Called after every command so WebSocket clients get the new state at once. */
    @Volatile var onChanged: (() -> Unit)? = null
    private val sleepTask = Runnable { goToSleep() }

    fun init(ctx: Context) {
        if (::app.isInitialized) return
        app = ctx.applicationContext
        sites = Prefs(app).sites()
        Channels.load(app)
        com.mn.kurdcast.common.AdBlock.init(app)
    }

    fun siteFor(url: String): Site? = sites.firstOrNull { it.matches(url) }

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
        Build.VERSION.SDK_INT < 29 || AccBridge.get(app) != null ||
            (Build.VERSION.SDK_INT >= 23 && Settings.canDrawOverlays(app))

    fun status(): JSONObject {
        val o = JSONObject()
        val am = audio
        o.put("vol", am.getStreamVolume(AudioManager.STREAM_MUSIC))
        o.put("volMax", am.getStreamMaxVolume(AudioManager.STREAM_MUSIC))
        o.put("muted", Build.VERSION.SDK_INT >= 23 && am.isStreamMute(AudioManager.STREAM_MUSIC))
        o.put("acc", AccBridge.get(app) != null)
        o.put("bg", canStartFromBackground())
        o.put("name", TvService.deviceName(app))
        o.put("queue", queue.size)
        o.put("ver", com.mn.kurdcast.BuildConfig.VERSION_CODE).put("verName", com.mn.kurdcast.BuildConfig.VERSION_NAME)
        o.put("abis", JSONArray(Build.SUPPORTED_ABIS.toList()))
        Updater.state?.let { o.put("update", it) }
        if (sleepAt > 0) o.put("sleep", (sleepAt - System.currentTimeMillis()).coerceAtLeast(0))
        o.put("chHash", Channels.hash).put("ch", Channels.current)
        val pr = Prefs(app)
        o.put("engine", pr.engine).put("autoNext", pr.autoNext).put("liveStart", pr.liveOnStart).put("channels", Channels.list.size)
        val s = screen
        o.put("screen", s?.screenKind ?: Protocol.SCREEN_OTHER)
        if (s != null) onMain { s.fillStatus(o) }
        return o
    }

    fun handle(cmd: JSONObject): JSONObject {
        val a = cmd.optString("a")
        if (a != "mouse") Diag.log("cmd", a + " " + (cmd.optString("k") + cmd.optString("m") + cmd.optString("w") + cmd.optString("v")).take(20))
        val result = try {
            when (a) {
                "open" -> open(cmd)
                "vol" -> volume(cmd)
                "launch" -> launch(cmd.optString("pkg"))
                "close" -> { startActivity(Intent(app, TvHomeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)); ok() }
                "key" -> key(cmd)
                "settings" -> { startActivity(Intent(Settings.ACTION_SETTINGS)); ok() }
                "queue" -> queueCmd(cmd)
                "sleep" -> { setSleep(cmd.optInt("min")); ok() }
                "channels_set" -> { Channels.set(app, cmd.optJSONArray("list") ?: JSONArray(), cmd.optString("hash")); ok() }
                "channel" -> playChannel(cmd.optInt("i"))
                "continue" -> ok().put("items", JSONArray(Prefs(app).continueList()))
                "continue_clear" -> { Prefs(app).saveList("continue", emptyList()); ok() }
                "prefs" -> prefsCmd(cmd)
                "sites_set" -> {
                    val arr = cmd.optJSONArray("list") ?: JSONArray()
                    sites = List(arr.length()) { Site.fromJson(arr.getJSONObject(it)) }
                    Prefs(app).saveSites(sites); ok()
                }
                "log" -> ok().put("log", Diag.dump())
                "update" -> {
                    val v = cmd.optInt("ver")
                    val abis = cmd.optJSONArray("abis")
                    val fits = abis == null || abis.length() == 0 || (0 until abis.length()).any { abis.optString(it) in Build.SUPPORTED_ABIS }
                    if (!fits) err("abi")
                    else if (v in 1..com.mn.kurdcast.BuildConfig.VERSION_CODE && !cmd.optBoolean("force")) err("same_version")
                    else Updater.start(app, cmd.optString("url"), v)
                }
                "listen", "pos" -> {
                    lastListenAt = SystemClock.uptimeMillis()
                    val p = screen as? BasePlayerActivity
                    if (p == null) err("screen") else (onMain { ok().also { if (a == "listen") p.listenInfo(it) else p.posInfo(it) } } ?: err("screen"))
                }
                else -> {
                    val s = screen
                    if (s != null && onMain { s.onRemoteCommand(a, cmd) } == true) ok() else fallback(a, cmd)
                }
            }
        } catch (e: Exception) {
            Diag.log("error", a + ": " + e)
            err(e.javaClass.simpleName + ": " + (e.message ?: ""))
        }
        if (a != "mouse" && a != "pos") onChanged?.invoke()
        return result
    }

    fun stopYouTube() = main.post { YouTubeActivity.alive?.finish() }

    private fun startActivity(i: Intent): Boolean {
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try { app.startActivity(i); true } catch (e: ActivityNotFoundException) { false }
    }

    /** Opens a link: direct videos in a player (ExoPlayer, or VLC), web pages in the TV browser. */
    fun open(cmd: JSONObject): JSONObject {
        val url = UrlUtil.normalize(cmd.optString("url"))
        if (url.isEmpty()) return err("empty")
        val mode = cmd.optString("mode", Protocol.MODE_AUTO)
        val youtube = YouTube.tvUrl(url)
        val title = cmd.optString("title").ifBlank { UrlUtil.titleOf(url) }
        val usePlayer = youtube == null && (mode == Protocol.MODE_PLAYER || mode == Protocol.MODE_AUTO && UrlUtil.isDirectMedia(url))
        val engine = cmd.optString("engine").ifBlank { Prefs(app).engine }
        val cls = when {
            youtube != null -> YouTubeActivity::class.java
            !usePlayer -> BrowserActivity::class.java
            engine == "vlc" && cmd.optLong("total") <= 0 -> VlcPlayerActivity::class.java
            else -> PlayerActivity::class.java
        }
        val i = Intent(app, cls)
        i.putExtra("url", youtube ?: url).putExtra("title", title).putExtra("mode", mode)
            .putExtra("referer", cmd.optString("referer")).putExtra("ua", cmd.optString("ua"))
            .putExtra("sub", cmd.optString("sub")).putExtra("start", cmd.optLong("start", 0))
            .putExtra("page", cmd.optString("page")).putExtra("ch", cmd.optInt("ch", -1))
            .putExtra("quality", cmd.optInt("quality", 0)).putExtra("total", cmd.optLong("total", 0))
            .putExtra("autoplay", cmd.optBoolean("autoplay")).putExtra("fromBrowser", cmd.optBoolean("fromBrowser"))
            .putExtra("headers", cmd.optJSONObject("headers")?.toString() ?: "")
        if (cmd.optInt("ch", -1) < 0 && !cmd.optBoolean("dial")) Prefs(app).addHistory(url, title, if (usePlayer) Protocol.MODE_PLAYER else Protocol.MODE_BROWSER, "tv_history", 30)
        val s = screen
        val background = s == null
        Diag.log("open", (if (usePlayer) "player " else "browser ") + UrlUtil.host(url) + if (background) " (from background)" else "")
        main.post {
            // a player of the other engine is in front: close it so Back does not return to the old video
            if (s is BasePlayerActivity && s.javaClass != cls) s.finish()
            if (s is YouTubeActivity && s.javaClass != cls) s.finish()
            startActivity(i)
        }
        // From the phone (not the main thread): wait until the page or player is really on screen,
        // so the phone can tell the user when the TV refused it or it closed at once.
        if (Looper.myLooper() == Looper.getMainLooper()) return ok()
        if (waitForScreen(cls, 3500)) return ok()
        if (background) {
            main.post { startViaPendingIntent(i) }
            if (waitForScreen(cls, 2000)) return ok()
        }
        Diag.log("open", "not shown: " + cls.simpleName + if (canStartFromBackground()) "" else " (no permission to open from background)")
        return err(if (background && !canStartFromBackground()) "background" else "notshown")
    }

    private fun waitForScreen(cls: Class<*>, ms: Long): Boolean {
        val end = SystemClock.uptimeMillis() + ms
        while (SystemClock.uptimeMillis() < end) {
            if (cls.isInstance(screen)) return true
            SystemClock.sleep(100)
        }
        return false
    }

    /** Second try from the background: a PendingIntent that asks for the app's own right to start activities. */
    private fun startViaPendingIntent(i: Intent) {
        try {
            val flags = android.app.PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 23) android.app.PendingIntent.FLAG_IMMUTABLE else 0)
            val pi = android.app.PendingIntent.getActivity(app, 77, i, flags)
            val opts = android.app.ActivityOptions.makeBasic()
            if (Build.VERSION.SDK_INT >= 34) {
                @Suppress("DEPRECATION")
                opts.setPendingIntentBackgroundActivityStartMode(android.app.ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED)
            }
            if (Build.VERSION.SDK_INT >= 23) pi.send(app, 0, null, null, null, null, opts.toBundle()) else pi.send()
        } catch (e: Exception) { Diag.log("open", "pending intent: $e") }
    }

    private fun queueCmd(cmd: JSONObject): JSONObject {
        when (cmd.optString("op")) {
            "add" -> cmd.optJSONObject("item")?.let { queue.add(it) }
            "clear" -> queue.clear()
            "remove" -> cmd.optInt("i", -1).takeIf { it in queue.indices }?.let { queue.removeAt(it) }
            "play" -> {
                val i = cmd.optInt("i", 0)
                if (i in queue.indices) { val item = queue.removeAt(i); return open(item) }
            }
        }
        return ok().put("items", JSONArray(queue.toList()))
    }

    /** The next video in the queue, if any (the player calls this when a video ends or ⏭ is pressed). */
    fun playNextInQueue(): Boolean {
        if (queue.isEmpty()) return false
        open(queue.removeAt(0))
        return true
    }

    @Volatile var previousChannel = -1

    fun playChannel(i: Int): JSONObject {
        val list = Channels.list
        if (list.isEmpty()) return err("nochannels")
        val idx = ((i % list.size) + list.size) % list.size
        if (Channels.current >= 0 && Channels.current != idx) previousChannel = Channels.current
        Channels.current = idx
        Prefs(app).lastChannel = idx
        val c = list[idx]
        return open(JSONObject().put("url", c.url).put("title", c.name).put("mode", Protocol.MODE_PLAYER).put("ch", idx))
    }

    /** Live TV mode: the box started, woke up or KurdCast was opened → the last channel, unless a film or page is in front. */
    fun autoLive(force: Boolean = false) {
        val p = Prefs(app)
        if ((!p.liveOnStart && !force) || Channels.list.isEmpty()) return
        val s = screen
        if (s is BrowserActivity || s is YouTubeActivity) return
        if (s is BasePlayerActivity) { if (!s.isChannel) return; main.post { s.resumeLive() }; return }
        Diag.log("live", "start channel " + (p.lastChannel + 1))
        playChannel(p.lastChannel.coerceIn(0, Channels.list.size - 1))
    }

    private fun prefsCmd(cmd: JSONObject): JSONObject {
        val p = Prefs(app)
        if (cmd.has("liveStart")) { p.liveOnStart = cmd.optBoolean("liveStart"); if (p.liveOnStart) p.startOnBoot = true }
        if (cmd.has("engine")) p.engine = cmd.optString("engine")
        if (cmd.has("autoNext")) p.autoNext = cmd.optBoolean("autoNext")
        if (cmd.has("subSize")) p.subSize = cmd.optInt("subSize").coerceIn(12, 80)
        if (cmd.has("subColor")) p.subColor = cmd.optInt("subColor")
        if (cmd.has("subBg")) p.subBg = cmd.optBoolean("subBg")
        if (cmd.has("adblock")) p.adBlock = cmd.optBoolean("adblock")
        (screen as? BasePlayerActivity)?.let { pl -> main.post { pl.applySubStyle() } }
        return ok().put("liveStart", p.liveOnStart).put("engine", p.engine).put("autoNext", p.autoNext).put("subSize", p.subSize)
            .put("subColor", p.subColor).put("subBg", p.subBg).put("adblock", p.adBlock)
    }

    private fun setSleep(min: Int) {
        main.removeCallbacks(sleepTask)
        if (min <= 0) { sleepAt = 0; return }
        sleepAt = System.currentTimeMillis() + min * 60_000L
        main.postDelayed(sleepTask, min * 60_000L)
        toast(app.getString(R.string.sleep_set, min))
    }

    private fun goToSleep() {
        sleepAt = 0
        val s = screen
        if (s != null) s.onRemoteCommand("media", JSONObject().put("m", "pause")) else mediaKey(KeyEvent.KEYCODE_MEDIA_PAUSE)
        val acc = AccBridge.get(app)
        if (acc == null || !acc.global(KcAccessibilityService.LOCK)) {
            if (acc != null) acc.global(KcAccessibilityService.HOME)
        }
        onChanged?.invoke()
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
        // the phone shows the TV's level and keeps its own volume slider in step
        return ok().put("vol", am.getStreamVolume(AudioManager.STREAM_MUSIC)).put("volMax", am.getStreamMaxVolume(AudioManager.STREAM_MUSIC))
            .put("fixed", Build.VERSION.SDK_INT >= 21 && am.isVolumeFixed)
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
        val acc = AccBridge.get(app)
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
        val acc = AccBridge.get(app)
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
