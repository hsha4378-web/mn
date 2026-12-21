package com.mn.kurdcast

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.UiModeManager
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        installCrashLog()
        applyLanguage(Prefs(this).language)
        if (isAccProcess()) return // the accessibility process stays small: no server, no players
        com.mn.kurdcast.tv.TvHub.init(this)
        if (Build.VERSION.SDK_INT >= 26) {
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(NotificationChannel(CHANNEL, getString(R.string.app_name), NotificationManager.IMPORTANCE_LOW))
        }
    }

    private fun isAccProcess(): Boolean {
        val name = if (Build.VERSION.SDK_INT >= 28) getProcessName()
            else try { java.io.File("/proc/self/cmdline").readText().trim('\u0000', ' ') } catch (e: Exception) { "" }
        return name.endsWith(":acc")
    }

    /** A crash is written to a file and shown in the diagnostics log the next time the app starts. */
    private fun installCrashLog() {
        val file = java.io.File(filesDir, if (isAccProcess()) "crash_acc.txt" else "crash.txt")
        if (file.exists()) {
            try { com.mn.kurdcast.common.Diag.log("crash", "last crash:\n" + file.readText().take(4000)) } catch (e: Exception) { }
            file.renameTo(java.io.File(filesDir, "crash_last.txt"))
        }
        val prev = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            try { file.writeText(java.util.Date().toString() + " (" + t.name + ")\n" + android.util.Log.getStackTraceString(e).take(6000)) } catch (x: Exception) { }
            prev?.uncaughtException(t, e)
        }
    }

    companion object {
        const val CHANNEL = "kurdcast"

        fun applyLanguage(tag: String) {
            AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tag))
        }

        /** Android TV / TV box (leanback or television UI mode). */
        fun isTv(ctx: Context): Boolean {
            val ui = ctx.getSystemService(Context.UI_MODE_SERVICE) as UiModeManager
            if (ui.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION) return true
            val pm = ctx.packageManager
            return pm.hasSystemFeature(PackageManager.FEATURE_LEANBACK) ||
                pm.hasSystemFeature("android.software.leanback_only") ||
                !pm.hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN)
        }
    }
}
