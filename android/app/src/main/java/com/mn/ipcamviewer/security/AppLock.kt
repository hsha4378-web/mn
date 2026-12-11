package com.mn.ipcamviewer.security

import android.content.Context
import java.security.SecureRandom

/** The app's PIN lock: stored as a salted hash in the app's private settings, never as the PIN itself. */
object AppLock {
    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences("ipcam", Context.MODE_PRIVATE)

    fun isSet(c: Context) = prefs(c).getString("pin_hash", "").orEmpty().isNotEmpty()

    fun useFingerprint(c: Context) = prefs(c).getBoolean("pin_fingerprint", true)
    fun setUseFingerprint(c: Context, on: Boolean) = prefs(c).edit().putBoolean("pin_fingerprint", on).apply()

    fun set(c: Context, pin: String) {
        require(PinRules.valid(pin))
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }
        prefs(c).edit().putString("pin_salt", salt).putString("pin_hash", PinRules.hash(salt, pin))
            .putInt("pin_wrong", 0).putLong("pin_wrong_at", 0).apply()
    }

    fun clear(c: Context) {
        prefs(c).edit().remove("pin_salt").remove("pin_hash").remove("pin_wrong").remove("pin_wrong_at").apply()
    }

    /** seconds left before the next try is allowed (0 = try now) */
    fun waitLeft(c: Context): Int {
        val p = prefs(c)
        val wait = PinRules.waitSeconds(p.getInt("pin_wrong", 0)) * 1000L
        val left = p.getLong("pin_wrong_at", 0) + wait - System.currentTimeMillis()
        return if (left > 0) ((left + 999) / 1000).toInt() else 0
    }

    fun check(c: Context, pin: String): Boolean {
        val p = prefs(c)
        if (waitLeft(c) > 0) return false
        val ok = PinRules.hash(p.getString("pin_salt", "").orEmpty(), pin) == p.getString("pin_hash", "")
        if (ok) p.edit().putInt("pin_wrong", 0).apply()
        else p.edit().putInt("pin_wrong", p.getInt("pin_wrong", 0) + 1).putLong("pin_wrong_at", System.currentTimeMillis()).apply()
        return ok
    }

    // ---- when to ask: at start, and after the app was in the background for a while ----
    private const val GRACE_MS = 30_000L
    @Volatile var unlocked = false
    /** the lock screen is open or about to open: don't open a second one */
    @Volatile var lockShowing = false
    private var startedCount = 0
    private var leftAt = 0L

    /** from App's activity callbacks: true when the lock screen must be shown */
    fun onActivityStarted(c: Context, isLockScreen: Boolean): Boolean {
        val firstVisible = startedCount == 0
        startedCount++
        if (isLockScreen || !isSet(c)) return false
        if (firstVisible && unlocked && System.currentTimeMillis() - leftAt > GRACE_MS) unlocked = false
        if (unlocked || lockShowing) return false
        lockShowing = true
        return true
    }

    fun onActivityStopped() {
        startedCount = maxOf(0, startedCount - 1)
        if (startedCount == 0) leftAt = System.currentTimeMillis()
    }
}
