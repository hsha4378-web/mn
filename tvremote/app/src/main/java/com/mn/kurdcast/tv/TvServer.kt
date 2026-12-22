package com.mn.kurdcast.tv

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import com.mn.kurdcast.BuildConfig
import com.mn.kurdcast.Prefs
import com.mn.kurdcast.common.Protocol
import com.mn.kurdcast.common.Diag
import com.mn.kurdcast.common.Dial
import fi.iki.elonen.NanoHTTPD
import fi.iki.elonen.NanoWSD
import java.io.IOException
import java.util.concurrent.CopyOnWriteArraySet
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.UUID

/**
 * HTTP API on port 8765 plus a WebSocket at /ws (commands in, live status out).
 * Every call but /api/info and /api/pair needs the token from pairing.
 */
class TvServer(private val ctx: Context, port: Int) : NanoWSD(port) {
    private val prefs = Prefs(ctx)
    private val sockets = CopyOnWriteArraySet<Ws>()
    private val pusher = Executors.newSingleThreadScheduledExecutor()
    @Volatile private var pushQueued = false

    init {
        pusher.scheduleWithFixedDelay({ if (sockets.isNotEmpty()) pushStatus() }, 1, 1, TimeUnit.SECONDS)
        TvHub.onChanged = { schedulePush() }
    }

    private fun schedulePush() {
        if (sockets.isEmpty() || pushQueued) return
        pushQueued = true
        pusher.schedule({ pushQueued = false; pushStatus() }, 120, TimeUnit.MILLISECONDS)
    }

    private fun pushStatus() {
        val text = try { TvHub.status().put("ok", true).put("type", "status").toString() } catch (e: Exception) { return }
        for (w in sockets) try { w.send(text) } catch (e: Exception) { sockets.remove(w) }
    }

    inner class Ws(handshake: IHTTPSession) : WebSocket(handshake) {
        override fun onOpen() { sockets.add(this); Diag.log("ws", "phone connected (${sockets.size})"); schedulePush() }
        override fun onClose(code: NanoWSD.WebSocketFrame.CloseCode?, reason: String?, remote: Boolean) { sockets.remove(this); Diag.log("ws", "phone left") }
        override fun onPong(f: NanoWSD.WebSocketFrame?) {}
        override fun onException(e: IOException?) { sockets.remove(this) }
        override fun onMessage(f: NanoWSD.WebSocketFrame) {
            val cmd = try { JSONObject(f.textPayload) } catch (e: Exception) { return }
            if (cmd.optString("a") == "ping") return
            val id = cmd.opt("id")
            val r = TvHub.handle(cmd)
            if (id != null) try { send(r.put("type", "reply").put("id", id).toString()) } catch (e: Exception) { }
        }
    }

    override fun openWebSocket(handshake: IHTTPSession): WebSocket = Ws(handshake)

    override fun serve(s: IHTTPSession): Response {
        if (isWebsocketRequested(s) && !authorized(s)) return json(JSONObject().put("ok", false).put("err", "auth"), Response.Status.UNAUTHORIZED)
        return super.serve(s)
    }

    override fun stop() {
        pusher.shutdownNow()
        sockets.forEach { try { it.close(NanoWSD.WebSocketFrame.CloseCode.GoingAway, "bye", false) } catch (e: Exception) { } }
        super.stop()
    }

    private fun json(o: Any, status: Response.Status = Response.Status.OK): Response =
        newFixedLengthResponse(status, "application/json; charset=utf-8", o.toString()).also {
            it.addHeader("Access-Control-Allow-Origin", "*")
            it.addHeader("Cache-Control", "no-store")
        }

    private fun body(s: IHTTPSession): String {
        val len = s.headers["content-length"]?.toIntOrNull() ?: return ""
        if (len <= 0 || len > 16_000_000) return ""
        val buf = ByteArray(len)
        var read = 0
        while (read < len) {
            val n = s.inputStream.read(buf, read, len - read)
            if (n < 0) break
            read += n
        }
        return String(buf, 0, read, Charsets.UTF_8)
    }

    private fun authorized(s: IHTTPSession): Boolean {
        if (!prefs.requireCode) return true
        val t = s.headers[Protocol.HEADER_TOKEN.lowercase()] ?: s.parameters["t"]?.firstOrNull() ?: return false
        return t in prefs.tvTokens()
    }

    // ---- DIAL: the YouTube app's Cast button (see Dial). It has no pairing by design, so it can only open YouTube. ----
    private fun dial(s: IHTTPSession): Response? {
        val path = s.uri.replace(Regex("/{2,}"), "/").trimEnd('/')
        if (path != "/dial/dd.xml" && path != "/apps" && !path.startsWith("/apps/")) return null
        val origin = s.headers["origin"]
        fun reply(st: Response.Status, type: String = "text/plain", text: String = "") = newFixedLengthResponse(st, type, text).also {
            if (origin != null && Dial.originAllowed(origin)) {
                it.addHeader("Access-Control-Allow-Origin", origin)
                it.addHeader("Access-Control-Allow-Methods", "GET, POST, DELETE, OPTIONS")
                it.addHeader("Access-Control-Allow-Headers", s.headers["access-control-request-headers"] ?: "Content-Type")
                it.addHeader("Access-Control-Allow-Private-Network", "true")
                it.addHeader("Access-Control-Expose-Headers", "Location, Application-URL")
            }
        }
        val xml = "text/xml; charset=\"utf-8\""
        val base = "http://" + (com.mn.kurdcast.common.Net.localIp() ?: "127.0.0.1") + ":" + Protocol.PORT
        if (path == "/dial/dd.xml") return reply(Response.Status.OK, xml,
            Dial.description("KurdCast · " + TvService.deviceName(ctx), Build.MANUFACTURER, Build.MODEL, prefs.dialUuid)).also { it.addHeader("Application-URL", "$base/apps") }
        if (!Dial.originAllowed(origin)) return reply(Response.Status.FORBIDDEN)
        if (s.method == Method.OPTIONS) return reply(Response.Status.NO_CONTENT)
        val app = "/apps/" + Dial.APP
        return when {
            path == app && s.method == Method.GET -> reply(Response.Status.OK, xml, Dial.appInfo(YouTubeActivity.alive != null, YouTubeActivity.dialData))
            path == app && s.method == Method.POST -> {
                if ((s.headers["content-length"]?.toIntOrNull() ?: 0) > Dial.MAX_PAYLOAD) return reply(Response.Status.PAYLOAD_TOO_LARGE).also { it.closeConnection(true) }
                val payload = body(s).trim()
                if (!Dial.validPayload(payload)) return reply(Response.Status.BAD_REQUEST)
                Diag.log("dial", "YouTube started from a phone")
                // answer at once; opening can take a few seconds
                Thread {
                    val r = TvHub.open(JSONObject().put("url", Dial.launchUrl(payload, Protocol.PORT)).put("title", "YouTube").put("mode", Protocol.MODE_BROWSER).put("dial", true))
                    if (!r.optBoolean("ok")) Diag.log("dial", "YouTube did not open: " + r.optString("err"))
                }.start()
                reply(Response.Status.CREATED).also { it.addHeader("Location", "$base$app/run") }
            }
            path == "$app/dial_data" && (s.method == Method.POST || s.method == Method.GET) -> { // the page uses both
                if (s.remoteIpAddress != "127.0.0.1" && s.remoteIpAddress != "::1") return reply(Response.Status.FORBIDDEN)
                Dial.form(if (s.method == Method.POST) body(s) else s.queryParameterString.orEmpty()).let { if (it.isNotEmpty()) YouTubeActivity.dialData = it }
                reply(Response.Status.OK)
            }
            path == "$app/run" && s.method == Method.DELETE -> { TvHub.stopYouTube(); reply(Response.Status.OK) }
            else -> reply(Response.Status.NOT_FOUND)
        }
    }

    override fun serveHttp(s: IHTTPSession): Response {
        dial(s)?.let { return it }
        if (s.method == Method.OPTIONS) return json(JSONObject()).also {
            it.addHeader("Access-Control-Allow-Headers", "Content-Type, X-Token")
            it.addHeader("Access-Control-Allow-Methods", "GET, POST, OPTIONS")
        }
        return try {
            when (s.uri) {
                "/", "/index.html" -> page()
                "/api/info" -> json(JSONObject()
                    .put("app", "kurdcast").put("name", TvService.deviceName(ctx))
                    .put("id", Build.MODEL + "-" + (Build.SERIAL.takeIf { it != Build.UNKNOWN } ?: "")).put("version", BuildConfig.VERSION_NAME)
                    .put("protocol", Protocol.VERSION).put("code", prefs.requireCode))
                "/api/pair" -> pair(s)
                else -> {
                    if (!authorized(s)) return json(JSONObject().put("ok", false).put("err", "auth"), Response.Status.UNAUTHORIZED)
                    when (s.uri) {
                        "/api/status" -> json(TvHub.status().put("ok", true))
                        "/api/cmd" -> json(TvHub.handle(JSONObject(body(s).ifBlank { "{}" })))
                        "/api/apps" -> json(apps())
                        "/api/icon" -> icon(s.parameters["pkg"]?.firstOrNull().orEmpty())
                        "/api/log" -> newFixedLengthResponse(Response.Status.OK, "text/plain; charset=utf-8", Diag.dump())
                        else -> newFixedLengthResponse(Response.Status.NOT_FOUND, "text/plain", "not found")
                    }
                }
            }
        } catch (e: Exception) {
            json(JSONObject().put("ok", false).put("err", e.toString()), Response.Status.INTERNAL_ERROR)
        }
    }

    private fun pair(s: IHTTPSession): Response {
        val code = try { JSONObject(body(s)).optString("code") } catch (e: Exception) { s.parameters["code"]?.firstOrNull().orEmpty() }
        if (prefs.requireCode && code.trim() != prefs.pairCode) {
            TvHub.showPairCode()
            return json(JSONObject().put("ok", false).put("err", "code"), Response.Status.FORBIDDEN)
        }
        val token = UUID.randomUUID().toString()
        prefs.addTvToken(token)
        return json(JSONObject().put("ok", true).put("token", token).put("name", TvService.deviceName(ctx)))
    }

    private fun page(): Response {
        val html = ctx.assets.open("remote.html").use { it.readBytes() }
        return newFixedLengthResponse(Response.Status.OK, "text/html; charset=utf-8", ByteArrayInputStream(html), html.size.toLong())
    }

    private fun launchables(): List<android.content.pm.ResolveInfo> {
        val pm = ctx.packageManager
        val lean = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER), 0)
        val normal = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
        return (lean + normal).distinctBy { it.activityInfo.packageName }
    }

    private fun apps(): JSONObject {
        val pm = ctx.packageManager
        val arr = JSONArray()
        launchables().filter { it.activityInfo.packageName != ctx.packageName }
            .map { it.activityInfo.packageName to it.loadLabel(pm).toString() }
            .sortedBy { it.second.lowercase() }
            .forEach { (p, l) -> arr.put(JSONObject().put("pkg", p).put("label", l)) }
        return JSONObject().put("ok", true).put("apps", arr)
    }

    private fun icon(pkg: String): Response {
        val pm = ctx.packageManager
        val d: Drawable = try {
            (if (Build.VERSION.SDK_INT >= 20) pm.getApplicationBanner(pkg) else null) ?: pm.getApplicationIcon(pkg)
        } catch (e: PackageManager.NameNotFoundException) {
            return newFixedLengthResponse(Response.Status.NOT_FOUND, "text/plain", "")
        }
        val bmp = if (d is BitmapDrawable && d.bitmap != null) scale(d.bitmap) else {
            val w = d.intrinsicWidth.takeIf { it > 0 } ?: 128
            val h = d.intrinsicHeight.takeIf { it > 0 } ?: 128
            val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            d.setBounds(0, 0, w, h); d.draw(Canvas(b)); scale(b)
        }
        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
        val bytes = out.toByteArray()
        return newFixedLengthResponse(Response.Status.OK, "image/png", ByteArrayInputStream(bytes), bytes.size.toLong()).also {
            it.addHeader("Cache-Control", "max-age=86400")
        }
    }

    private fun scale(b: Bitmap): Bitmap {
        val max = 192
        if (b.width <= max && b.height <= max) return b
        val f = max.toFloat() / maxOf(b.width, b.height)
        return Bitmap.createScaledBitmap(b, (b.width * f).toInt().coerceAtLeast(1), (b.height * f).toInt().coerceAtLeast(1), true)
    }
}
