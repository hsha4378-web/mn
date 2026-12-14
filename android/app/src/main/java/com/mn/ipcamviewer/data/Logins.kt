package com.mn.ipcamviewer.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** A camera login (username + password) kept for new cameras. */
data class Login(val user: String, val pass: String) {
    /** what a list shows: the username and the password hidden, e.g. "admin · ••••••" */
    fun label() = user.ifEmpty { "—" } + " · " + "•".repeat(pass.length.coerceIn(0, 8))
}

/**
 * Saved camera logins, newest first. Kept in the app's settings ("saved_logins", a JSON string), so the
 * backup file carries them. The pure parts are unit tested.
 */
object Logins {
    const val KEY = "saved_logins"
    private const val MAX = 12

    fun parse(json: String?): List<Login> = runCatching {
        val a = JSONArray(json ?: return emptyList())
        (0 until a.length()).mapNotNull { i ->
            a.optJSONObject(i)?.let { o -> Login(o.optString("u"), o.optString("p")) }?.takeIf { it.user.isNotEmpty() || it.pass.isNotEmpty() }
        }
    }.getOrDefault(emptyList())

    fun format(list: List<Login>): String =
        JSONArray().apply { list.forEach { put(JSONObject().put("u", it.user).put("p", it.pass)) } }.toString()

    /** [l] moved to the front; the same user+password only once; at most [MAX] */
    fun add(list: List<Login>, l: Login): List<Login> {
        if (l.user.isEmpty() && l.pass.isEmpty()) return list
        return (listOf(l) + list.filter { it != l }).take(MAX)
    }

    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences("ipcam", Context.MODE_PRIVATE)

    fun all(c: Context): List<Login> = parse(prefs(c).getString(KEY, null))

    fun save(c: Context, l: Login) = prefs(c).edit().putString(KEY, format(add(all(c), l))).apply()

    fun remove(c: Context, l: Login) = prefs(c).edit().putString(KEY, format(all(c).filter { it != l })).apply()

    fun last(c: Context): Login? = all(c).firstOrNull()
}
