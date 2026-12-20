package com.mn.kurdcast

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

/** Small JSON lists kept in SharedPreferences: history, favourites, tokens, resume positions. */
class Prefs(ctx: Context) {
    val sp: SharedPreferences = ctx.applicationContext.getSharedPreferences("kurdcast", Context.MODE_PRIVATE)

    var role: String?
        get() = sp.getString("role", null)
        set(v) = sp.edit().putString("role", v).apply()

    var language: String
        get() = sp.getString("lang", "ckb") ?: "ckb"
        set(v) = sp.edit().putString("lang", v).apply()

    // ---- phone side ----
    var deviceHost: String?
        get() = sp.getString("dev_host", null)
        set(v) = sp.edit().putString("dev_host", v).apply()
    var devicePort: Int
        get() = sp.getInt("dev_port", com.mn.kurdcast.common.Protocol.PORT)
        set(v) = sp.edit().putInt("dev_port", v).apply()
    var deviceName: String?
        get() = sp.getString("dev_name", null)
        set(v) = sp.edit().putString("dev_name", v).apply()

    fun tokenFor(id: String): String? = sp.getString("tok_$id", null)
    fun setToken(id: String, token: String?) = sp.edit().putString("tok_$id", token).apply()

    var volumeKeys: Boolean
        get() = sp.getBoolean("vol_keys", true)
        set(v) = sp.edit().putBoolean("vol_keys", v).apply()
    var vibrate: Boolean
        get() = sp.getBoolean("vibrate", true)
        set(v) = sp.edit().putBoolean("vibrate", v).apply()
    var askModeOnShare: Boolean
        get() = sp.getBoolean("ask_share", true)
        set(v) = sp.edit().putBoolean("ask_share", v).apply()

    // ---- TV side ----
    var pairCode: String
        get() = sp.getString("pair_code", null) ?: (1000..9999).random().toString().also { sp.edit().putString("pair_code", it).apply() }
        set(v) = sp.edit().putString("pair_code", v).apply()
    var requireCode: Boolean
        get() = sp.getBoolean("require_code", true)
        set(v) = sp.edit().putBoolean("require_code", v).apply()
    var adBlock: Boolean
        get() = sp.getBoolean("adblock", true)
        set(v) = sp.edit().putBoolean("adblock", v).apply()
    var startOnBoot: Boolean
        get() = sp.getBoolean("boot", true)
        set(v) = sp.edit().putBoolean("boot", v).apply()

    fun tvTokens(): Set<String> = sp.getStringSet("tv_tokens", emptySet()) ?: emptySet()
    fun addTvToken(t: String) = sp.edit().putStringSet("tv_tokens", tvTokens() + t).apply()
    fun clearTvTokens() = sp.edit().remove("tv_tokens").apply()

    // ---- shared lists: {url,title,mode,t} ----
    fun list(key: String): MutableList<JSONObject> {
        val arr = try { JSONArray(sp.getString(key, "[]")) } catch (e: Exception) { JSONArray() }
        return MutableList(arr.length()) { arr.getJSONObject(it) }
    }

    fun saveList(key: String, items: List<JSONObject>) =
        sp.edit().putString(key, JSONArray(items).toString()).apply()

    fun addHistory(url: String, title: String, mode: String, key: String = "history", max: Int = 40) {
        val l = list(key)
        l.removeAll { it.optString("url") == url }
        l.add(0, JSONObject().put("url", url).put("title", title).put("mode", mode).put("t", System.currentTimeMillis()))
        while (l.size > max) l.removeAt(l.size - 1)
        saveList(key, l)
    }

    fun favorites() = list("favorites")
    fun isFavorite(url: String) = favorites().any { it.optString("url") == url }
    fun toggleFavorite(url: String, title: String, mode: String): Boolean {
        val l = favorites()
        val had = l.removeAll { it.optString("url") == url }
        if (!had) l.add(JSONObject().put("url", url).put("title", title).put("mode", mode))
        saveList("favorites", l)
        return !had
    }

    // resume position per link (TV player)
    fun resumeOf(url: String): Long = try { JSONObject(sp.getString("resume", "{}")!!).optLong(url.take(300), 0) } catch (e: Exception) { 0 }
    fun setResume(url: String, ms: Long) {
        val o = try { JSONObject(sp.getString("resume", "{}")!!) } catch (e: Exception) { JSONObject() }
        val k = url.take(300)
        if (ms <= 0) o.remove(k) else o.put(k, ms)
        if (o.length() > 60) o.keys().asSequence().firstOrNull()?.let { o.remove(it) }
        sp.edit().putString("resume", o.toString()).apply()
    }
}
