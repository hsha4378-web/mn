package com.mn.ipcamviewer

import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import com.mn.ipcamviewer.alert.Alerts
import com.mn.ipcamviewer.security.AppLock
import com.mn.ipcamviewer.ui.LockActivity
import org.videolan.libvlc.LibVLC

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        // log file always on: crashes and the app's log lines are kept for the "Log file" screen
        com.mn.ipcamviewer.diag.LogBook.init(this)
        // Kurdish (Sorani) is the default language; the user can switch to English in the menu
        val prefs = getSharedPreferences("ipcam", MODE_PRIVATE)
        if (!prefs.getBoolean("lang_init", false)) {
            prefs.edit().putBoolean("lang_init", true).apply()
            if (AppCompatDelegate.getApplicationLocales().isEmpty)
                AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags("ckb"))
        }
        Alerts.createChannels(this)
        // the phone moved to another network (Wi-Fi <-> mobile data): check again which camera address answers
        runCatching {
            getSystemService(android.net.ConnectivityManager::class.java).registerDefaultNetworkCallback(object : android.net.ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: android.net.Network) = com.mn.ipcamviewer.net.Endpoint.clear()
                override fun onLost(network: android.net.Network) = com.mn.ipcamviewer.net.Endpoint.clear()
            })
        }
        com.mn.ipcamviewer.service.MonitorService.sync(this)
        // PIN lock: asked when the app opens and after it was in the background for a while
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityStarted(a: Activity) {
                if (AppLock.onActivityStarted(a, a is LockActivity))
                    a.startActivity(Intent(a, LockActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION))
            }
            override fun onActivityStopped(a: Activity) = AppLock.onActivityStopped()
            override fun onActivityCreated(a: Activity, b: Bundle?) {}
            override fun onActivityResumed(a: Activity) {}
            override fun onActivityPaused(a: Activity) {}
            override fun onActivitySaveInstanceState(a: Activity, b: Bundle) {}
            override fun onActivityDestroyed(a: Activity) {}
        })
    }

    companion object {
        @Volatile private var vlc: LibVLC? = null

        /** why the video library could not be loaded, or null */
        @Volatile var vlcError: String? = null
        @Volatile private var vlcLoaded = false

        /**
         * Loads libVLC's native libraries first. libVLC itself ends the whole app (System.exit) when they
         * cannot be loaded; done here, the reason is caught, logged and shown on the camera instead.
         */
        fun vlcReady(): Boolean {
            if (vlcLoaded) return true
            if (vlcError != null) return false
            return try {
                System.loadLibrary("c++_shared")
                System.loadLibrary("vlc")
                System.loadLibrary("vlcjni")
                vlcLoaded = true
                true
            } catch (t: Throwable) {
                vlcError = t.toString()
                android.util.Log.e("IPCamLog", "video library (libVLC) not loaded", t)
                false
            }
        }

        /** One LibVLC instance for the whole app. Options favour quality: never drop or skip frames. */
        fun libVLC(context: Context): LibVLC = vlc ?: synchronized(this) {
            if (!vlcReady()) throw IllegalStateException("video library not loaded: $vlcError")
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
