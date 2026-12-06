package com.mn.notes.data

import android.content.Context
import android.content.SharedPreferences
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.edit
import java.security.MessageDigest
import java.security.SecureRandom

object Prefs {
    private lateinit var p: SharedPreferences
    fun init(c: Context) { p = c.getSharedPreferences("prefs", Context.MODE_PRIVATE) }

    private fun str(k: String) = p.getString(k, "") ?: ""
    private fun setStr(k: String, v: String) = p.edit { putString(k, v) }

    val hasPin get() = str("pin_hash").isNotEmpty()
    fun setPin(pin: String) {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }
        p.edit { putString("pin_salt", salt); putString("pin_hash", hash(salt, pin)) }
    }
    fun checkPin(pin: String) = hasPin && MessageDigest.isEqual(
        hash(str("pin_salt"), pin).toByteArray(), str("pin_hash").toByteArray())
    fun clearPin() = p.edit { remove("pin_hash"); remove("pin_salt"); putBoolean("biometric", false) }
    private fun hash(salt: String, pin: String): String {
        var b = (salt + pin).toByteArray()
        val md = MessageDigest.getInstance("SHA-256")
        repeat(20000) { b = md.digest(b) }
        return b.joinToString("") { "%02x".format(it) }
    }

    var biometric: Boolean
        get() = p.getBoolean("biometric", false); set(v) = p.edit { putBoolean("biometric", v) }
    var secureScreen: Boolean
        get() = p.getBoolean("secure", false); set(v) = p.edit { putBoolean("secure", v) }
    /** 0 = immediately, 1 = 1 minute, 2 = 5 minutes */
    var lockTimeout: Int
        get() = p.getInt("lock_timeout", 1); set(v) = p.edit { putInt("lock_timeout", v) }
    val lockTimeoutMs get() = when (lockTimeout) { 0 -> 0L; 2 -> 300_000L; else -> 60_000L }
    var nightMode: Int
        get() = p.getInt("night", AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM); set(v) = p.edit { putInt("night", v) }
    var languageChosen: Boolean
        get() = p.getBoolean("lang_chosen", false); set(v) = p.edit { putBoolean("lang_chosen", v) }
    var grid: Boolean
        get() = p.getBoolean("grid", true); set(v) = p.edit { putBoolean("grid", v) }
    /** 0 = last edited, 1 = created, 2 = title, 3 = color */
    var sort: Int
        get() = p.getInt("sort", 0); set(v) = p.edit { putInt("sort", v) }
    /** 0 small, 1 normal, 2 large */
    var textSize: Int
        get() = p.getInt("text_size", 1); set(v) = p.edit { putInt("text_size", v) }
    val bodyTextSp get() = when (textSize) { 0 -> 14f; 2 -> 21f; else -> 17f }
    var backupTree: String
        get() = str("backup_tree"); set(v) = setStr("backup_tree", v)
    var lastChange: Long
        get() = p.getLong("last_change", 0); set(v) = p.edit { putLong("last_change", v) }
    var lastAutoBackup: Long
        get() = p.getLong("last_auto_backup", 0); set(v) = p.edit { putLong("last_auto_backup", v) }
    var hideContents: Boolean
        get() = p.getBoolean("hide_contents", false); set(v) = p.edit { putBoolean("hide_contents", v) }
    var backupTipDismissed: Boolean
        get() = p.getBoolean("tip_dismissed", false); set(v) = p.edit { putBoolean("tip_dismissed", v) }
}
