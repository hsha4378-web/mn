package com.mn.ipcamviewer

import android.app.Activity
import android.app.Application
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.view.WindowManager
import android.widget.Toast

/**
 * App lock: fingerprint / face / the phone's PIN or pattern when the app is opened or comes back after
 * more than 30 seconds in the background. Uses the phone's own screen lock, no separate password.
 */
object AppLock : Application.ActivityLifecycleCallbacks {
    private const val GRACE_MS = 30_000L
    private var started = 0
    private var backgroundSince = 0L
    @Volatile var unlocked = false
        private set

    private fun prefs(c: Context) = c.getSharedPreferences("ipcam", Context.MODE_PRIVATE)
    fun enabled(c: Context) = prefs(c).getBoolean("app_lock", false)
    fun setEnabled(c: Context, on: Boolean) { prefs(c).edit().putBoolean("app_lock", on).apply(); if (on) unlocked = true }

    /** the phone has a screen lock (PIN, pattern, password or fingerprint) */
    fun canLock(c: Context) = c.getSystemService(KeyguardManager::class.java)?.isDeviceSecure == true

    fun install(app: Application) = app.registerActivityLifecycleCallbacks(this)

    override fun onActivityStarted(a: Activity) {
        if (started == 0 && backgroundSince > 0 && System.currentTimeMillis() - backgroundSince > GRACE_MS) unlocked = false
        started++
    }

    override fun onActivityStopped(a: Activity) {
        started--
        if (started <= 0) { started = 0; backgroundSince = System.currentTimeMillis() }
    }

    override fun onActivityResumed(a: Activity) {
        if (a is LockActivity || unlocked || !enabled(a) || !canLock(a)) return
        a.startActivity(Intent(a, LockActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION))
    }

    override fun onActivityCreated(a: Activity, b: Bundle?) {
        // the camera pictures must not show in the recent-apps list while locked
        if (enabled(a)) a.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }
    override fun onActivityPaused(a: Activity) {}
    override fun onActivitySaveInstanceState(a: Activity, b: Bundle) {}
    override fun onActivityDestroyed(a: Activity) {}

    fun markUnlocked() { unlocked = true }

    /** Covers the app until the person unlocks; back / cancel leaves the app. */
    class LockActivity : Activity() {
        private val confirm = 1
        private var asking = false

        override fun onCreate(savedInstanceState: Bundle?) {
            super.onCreate(savedInstanceState)
            setContentView(android.widget.FrameLayout(this).apply { setBackgroundColor(android.graphics.Color.BLACK) })
        }

        override fun onResume() {
            super.onResume()
            if (unlocked) { finish(); return }
            if (!asking) ask()
        }

        private fun ask() {
            asking = true
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val b = BiometricPrompt.Builder(this).setTitle(getString(R.string.app_lock_title))
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    b.setAllowedAuthenticators(android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_WEAK or
                        android.hardware.biometrics.BiometricManager.Authenticators.DEVICE_CREDENTIAL)
                } else {
                    @Suppress("DEPRECATION") b.setDeviceCredentialAllowed(true)
                }
                b.build().authenticate(CancellationSignal(), mainExecutor, object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) { done() }
                    override fun onAuthenticationError(code: Int, msg: CharSequence?) {
                        asking = false
                        Toast.makeText(this@LockActivity, msg ?: "", Toast.LENGTH_SHORT).show()
                        finishAffinity()
                    }
                })
            } else {
                @Suppress("DEPRECATION")
                val i = getSystemService(KeyguardManager::class.java).createConfirmDeviceCredentialIntent(getString(R.string.app_lock_title), null)
                if (i == null) done() else @Suppress("DEPRECATION") startActivityForResult(i, confirm)
            }
        }

        @Deprecated("Deprecated in Java")
        override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
            @Suppress("DEPRECATION") super.onActivityResult(requestCode, resultCode, data)
            asking = false
            if (requestCode == confirm && resultCode == RESULT_OK) done() else finishAffinity()
        }

        private fun done() { markUnlocked(); finish() }

        @Deprecated("Deprecated in Java")
        override fun onBackPressed() { finishAffinity() }
    }
}
