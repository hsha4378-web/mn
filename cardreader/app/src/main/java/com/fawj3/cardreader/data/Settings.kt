@file:Suppress("DEPRECATION")  // EncryptedSharedPreferences: still the simplest encrypted store

package com.fawj3.cardreader.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import java.security.MessageDigest

/** App settings. Stored encrypted (the Gemini key and PIN hash live here). */
class Settings(ctx: Context) {
    private val prefs: SharedPreferences = try {
        val key = MasterKey.Builder(ctx).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
        EncryptedSharedPreferences.create(ctx, "secure_settings", key,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM)
    } catch (e: Exception) {
        // keystore broken (rare, e.g. after a restore): fall back to private prefs, never crash
        ctx.getSharedPreferences("settings_fallback", Context.MODE_PRIVATE)
    }

    var onlineEnabled: Boolean
        get() = prefs.getBoolean("online", false)
        set(v) = prefs.edit().putBoolean("online", v).apply()
    var consentGiven: Boolean
        get() = prefs.getBoolean("consent", false)
        set(v) = prefs.edit().putBoolean("consent", v).apply()
    var geminiKey: String
        get() = prefs.getString("gkey", "") ?: ""
        set(v) = prefs.edit().putString("gkey", v.trim()).apply()
    var geminiModel: String
        get() = prefs.getString("gmodel", DEFAULT_MODEL)?.ifBlank { DEFAULT_MODEL } ?: DEFAULT_MODEL
        set(v) = prefs.edit().putString("gmodel", v.trim()).apply()
    /** Prefer Gemini names over offline names when both exist. */
    var preferAi: Boolean
        get() = prefs.getBoolean("preferAi", true)
        set(v) = prefs.edit().putBoolean("preferAi", v).apply()
    var pinHash: String
        get() = prefs.getString("pin", "") ?: ""
        set(v) = prefs.edit().putString("pin", v).apply()
    var devMode: Boolean
        get() = prefs.getBoolean("dev", false)
        set(v) = prefs.edit().putBoolean("dev", v).apply()

    val geminiReady get() = onlineEnabled && consentGiven && geminiKey.isNotBlank()

    fun setPin(pin: String) { pinHash = if (pin.isEmpty()) "" else hash(pin) }
    fun checkPin(pin: String) = pinHash.isNotEmpty() && hash(pin) == pinHash

    private fun hash(pin: String): String =
        MessageDigest.getInstance("SHA-256").digest(("fawj3:" + pin).toByteArray()).joinToString("") { "%02x".format(it) }

    fun clear() = prefs.edit().clear().apply()

    companion object { const val DEFAULT_MODEL = "gemini-flash-latest" }
}
