package com.mn.ipcamviewer

import android.app.Application
import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import org.videolan.libvlc.LibVLC

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        // Kurdish (Sorani) is the default language; the user can switch to English in the menu
        val prefs = getSharedPreferences("ipcam", MODE_PRIVATE)
        if (!prefs.getBoolean("lang_init", false)) {
            prefs.edit().putBoolean("lang_init", true).apply()
            if (AppCompatDelegate.getApplicationLocales().isEmpty)
                AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags("ckb"))
        }
    }

    companion object {
        @Volatile private var vlc: LibVLC? = null

        /** One LibVLC instance for the whole app. Options favour quality: never drop or skip frames. */
        fun libVLC(context: Context): LibVLC = vlc ?: synchronized(this) {
            vlc ?: LibVLC(context.applicationContext, arrayListOf(
                "--no-skip-frames",
                "--network-caching=300",
                "--live-caching=300",
                "--clock-jitter=0",
                "--clock-synchro=0",
                "--http-reconnect",
                "--ipv4-timeout=8000",
                "-v", // warnings and errors in the log: shown in the diagnostics screen
            )).also { vlc = it }
        }
    }
}
