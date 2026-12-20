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
import fi.iki.elonen.NanoHTTPD
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.UUID

/** HTTP API on port 8765. Every call but /api/info and /api/pair needs the token from pairing. */
class TvServer(private val ctx: Context, port: Int) : NanoHTTPD(port) {
    private val prefs = Prefs(ctx)

    private fun json(o: Any, status: Response.Status = Response.Status.OK): Response =
        newFixedLengthResponse(status, "application/json; charset=utf-8", o.toString()).also {
            it.addHeader("Access-Control-Allow-Origin", "*")
            it.addHeader("Cache-Control", "no-store")
        }

    private fun body(s: IHTTPSession): String {
        val len = s.headers["content-length"]?.toIntOrNull() ?: return ""
        if (len <= 0 || len > 1_000_000) return ""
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

    override fun serve(s: IHTTPSession): Response {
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
