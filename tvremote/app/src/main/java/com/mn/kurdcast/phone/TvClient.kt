package com.mn.kurdcast.phone

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.mn.kurdcast.Prefs
import com.mn.kurdcast.common.Protocol
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

object Http {
    class Result(val code: Int, val body: String) {
        fun json(): JSONObject = try { JSONObject(body) } catch (e: Exception) { JSONObject().put("ok", false).put("err", "bad") }
    }

    fun request(url: String, body: String? = null, token: String? = null, timeout: Int = 4000): Result {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = timeout
            c.readTimeout = timeout + 2000
            c.useCaches = false
            if (token != null) c.setRequestProperty(Protocol.HEADER_TOKEN, token)
            if (body != null) {
                c.requestMethod = "POST"
                c.doOutput = true
                val bytes = body.toByteArray(Charsets.UTF_8)
                c.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                c.setFixedLengthStreamingMode(bytes.size)
                c.outputStream.use { it.write(bytes) }
            }
            val code = c.responseCode
            val stream = if (code >= 400) c.errorStream else c.inputStream
            // reading the whole answer and closing the stream keeps the connection alive for the next command
            val text = stream?.use { it.readBytes().toString(Charsets.UTF_8) } ?: ""
            return Result(code, text)
        } catch (e: Exception) {
            c.disconnect()
            throw e
        }
    }

    fun bytes(url: String, token: String?, timeout: Int = 5000): ByteArray? = try {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = timeout; c.readTimeout = timeout
        if (token != null) c.setRequestProperty(Protocol.HEADER_TOKEN, token)
        if (c.responseCode == 200) c.inputStream.use { it.readBytes() } else null
    } catch (e: Exception) { null }
}

/** The TV box this phone controls. Commands run in order on one thread; answers come back on the main thread. */
object TvClient {
    private val exec = Executors.newSingleThreadExecutor()
    private val side = Executors.newFixedThreadPool(3)
    private val main = Handler(Looper.getMainLooper())
    private lateinit var prefs: Prefs

    var host: String? = null; private set
    var port = Protocol.PORT; private set
    var name: String? = null; private set
    var id: String? = null; private set
    val token get() = id?.let { prefs.tokenFor(it) }
    val base get() = "http://$host:$port"
    val configured get() = host != null

    fun init(ctx: Context) {
        if (::prefs.isInitialized) return
        prefs = Prefs(ctx)
        host = prefs.deviceHost
        port = prefs.devicePort
        name = prefs.deviceName
        id = prefs.sp.getString("dev_id", null)
    }

    fun select(host: String, port: Int, name: String, id: String, token: String?) {
        this.host = host; this.port = port; this.name = name; this.id = id
        prefs.deviceHost = host; prefs.devicePort = port; prefs.deviceName = name
        prefs.sp.edit().putString("dev_id", id).apply()
        if (token != null) prefs.setToken(id, token)
    }

    fun updateHost(newHost: String) { host = newHost; prefs.deviceHost = newHost }

    /** Fire a command; [cb] gets the TV's answer (ok/err) on the main thread. */
    fun cmd(o: JSONObject, cb: ((JSONObject) -> Unit)? = null) {
        if (host == null) { cb?.invoke(JSONObject().put("ok", false).put("err", "nodevice")); return }
        val url = "$base/api/cmd"
        val tok = token
        exec.execute {
            val r = try { Http.request(url, o.toString(), tok, 3000).let { if (it.code == 401) JSONObject().put("ok", false).put("err", "auth") else it.json() } }
                catch (e: Exception) { JSONObject().put("ok", false).put("err", "offline") }
            if (cb != null) main.post { cb(r) }
        }
    }

    fun status(): JSONObject? = try {
        val r = Http.request("$base/api/status", null, token, 2500)
        if (r.code == 401) JSONObject().put("ok", false).put("err", "auth") else r.json()
    } catch (e: Exception) { null }

    fun async(work: () -> Unit) = side.execute { try { work() } catch (e: Exception) { } }
    fun ui(work: () -> Unit) = main.post(work)
}
