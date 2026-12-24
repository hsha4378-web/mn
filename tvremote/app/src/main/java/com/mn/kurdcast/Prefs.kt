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

    /** The TV box's address for ADB, kept after the first time. */
    var adbAddr: String
        get() = sp.getString("adb_addr", null) ?: ""
        set(v) = sp.edit().putString("adb_addr", v).putBoolean("adb_ok", false).apply()
    /** The box has accepted this phone's ADB key. */
    var adbOk: Boolean
        get() = sp.getBoolean("adb_ok", false)
        set(v) = sp.edit().putBoolean("adb_ok", v).apply()
    /** Open KurdCast on the TV when this app opens and the TV's is not running. */
    var adbAuto: Boolean
        get() = sp.getBoolean("adb_auto", true)
        set(v) = sp.edit().putBoolean("adb_auto", v).apply()
    /** Install a newer KurdCast found in Downloads, then send it to the TV. */
    var autoUpdate: Boolean
        get() = sp.getBoolean("auto_update", true)
        set(v) = sp.edit().putBoolean("auto_update", v).apply()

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
    /** TV: open the IPTV channels when the box starts or wakes up. */
    var liveOnStart: Boolean
        get() = sp.getBoolean("live_start", false)
        set(v) = sp.edit().putBoolean("live_start", v).apply()
    var lastChannel: Int
        get() = sp.getInt("last_channel", 0)
        set(v) = sp.edit().putInt("last_channel", v).apply()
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

    // ---- player settings (TV) ----
    var engine: String
        get() = sp.getString("engine", "auto") ?: "auto"
        set(v) = sp.edit().putString("engine", v).apply()
    var autoNext: Boolean
        get() = sp.getBoolean("auto_next", true)
        set(v) = sp.edit().putBoolean("auto_next", v).apply()
    var subSize: Int
        get() = sp.getInt("sub_size", 30)
        set(v) = sp.edit().putInt("sub_size", v).apply()
    var subColor: Int
        get() = sp.getInt("sub_color", 0xFFFFFFFF.toInt())
        set(v) = sp.edit().putInt("sub_color", v).apply()
    var subBg: Boolean
        get() = sp.getBoolean("sub_bg", true)
        set(v) = sp.edit().putBoolean("sub_bg", v).apply()

    // ---- phone settings ----
    var voiceLang: String
        get() = sp.getString("voice_lang", "ckb-IQ") ?: "ckb-IQ"
        set(v) = sp.edit().putString("voice_lang", v).apply()
    /** Listening on the phone: silence the film on the TV meanwhile. */
    var listenMuteTv: Boolean
        get() = sp.getBoolean("listen_mute_tv", true)
        set(v) = sp.edit().putBoolean("listen_mute_tv", v).apply()
    /** Listening on the phone: how far the phone's sound runs ahead (+) of the TV picture, for Bluetooth delay. */
    var listenOffset: Long
        get() = sp.getLong("listen_offset", 0)
        set(v) = sp.edit().putLong("listen_offset", v).apply()
    var notifRemote: Boolean
        get() = sp.getBoolean("notif_remote", true)
        set(v) = sp.edit().putBoolean("notif_remote", v).apply()
    var swipePad: Boolean
        get() = sp.getBoolean("swipe_pad", false)
        set(v) = sp.edit().putBoolean("swipe_pad", v).apply()

    // ---- sites (both sides) ----
    fun sites(): List<com.mn.kurdcast.common.Site> {
        val list = com.mn.kurdcast.common.Site.listFrom(sp.getString("sites", null))
        if (sp.getBoolean("sites_video", false)) return list
        // once: YouTube and the other video sites join a list saved by an older version
        val all = com.mn.kurdcast.common.Site.withVideoSites(list)
        sp.edit().putBoolean("sites_video", true).putString("sites", com.mn.kurdcast.common.Site.toJson(all)).apply()
        return all
    }

    /** TV: its name tag in the YouTube app's Cast list, always the same so the phone remembers it. */
    val dialUuid: String
        get() = sp.getString("dial_uuid", null) ?: java.util.UUID.randomUUID().toString().also { sp.edit().putString("dial_uuid", it).apply() }
    fun saveSites(list: List<com.mn.kurdcast.common.Site>) = sp.edit().putString("sites", com.mn.kurdcast.common.Site.toJson(list)).apply()

    // ---- continue watching: {url,title,pos,dur,page,mode,headers,ua,sub,ch,t} ----
    fun continueList() = list("continue")

    fun resumeOf(url: String): Long = continueList().firstOrNull { it.optString("url") == url }?.optLong("pos", 0) ?: 0

    /** Saves progress; finished (or barely started) videos leave the list. */
    fun saveProgress(item: JSONObject, pos: Long, dur: Long) {
        val url = item.optString("url")
        val l = continueList()
        l.removeAll { it.optString("url") == url }
        if (dur > 120_000 && pos > 30_000 && pos < dur - 90_000) {
            l.add(0, JSONObject(item.toString()).put("pos", pos).put("dur", dur).put("t", System.currentTimeMillis()))
        }
        while (l.size > 30) l.removeAt(l.size - 1)
        saveList("continue", l)
    }
}
