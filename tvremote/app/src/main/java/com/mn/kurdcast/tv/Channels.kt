package com.mn.kurdcast.tv

import android.content.Context
import com.mn.kurdcast.common.M3u
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** The IPTV channel list sent by the phone, kept in a file (it can hold thousands of channels). */
object Channels {
    @Volatile var list: List<M3u.Channel> = emptyList(); private set
    @Volatile var hash = ""; private set
    @Volatile var current = -1

    private fun file(ctx: Context) = File(ctx.filesDir, "channels.json")

    fun load(ctx: Context) {
        try {
            val o = JSONObject(file(ctx).readText())
            hash = o.optString("hash")
            list = fromJson(o.getJSONArray("list"))
        } catch (e: Exception) { }
    }

    fun set(ctx: Context, arr: JSONArray, h: String) {
        list = fromJson(arr); hash = h; current = -1
        file(ctx).writeText(JSONObject().put("hash", h).put("list", arr).toString())
    }

    fun fromJson(a: JSONArray): List<M3u.Channel> = List(a.length()) {
        val o = a.getJSONObject(it)
        M3u.Channel(o.optString("name"), o.optString("url"), o.optString("logo"), o.optString("group"))
    }

    fun toJson(list: List<M3u.Channel>): JSONArray = JSONArray().also { a ->
        list.forEach { a.put(JSONObject().put("name", it.name).put("url", it.url).put("logo", it.logo).put("group", it.group)) }
    }
}
