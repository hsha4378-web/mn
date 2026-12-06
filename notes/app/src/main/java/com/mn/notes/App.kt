package com.mn.notes

import android.app.Activity
import android.app.Application
import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.view.WindowManager
import androidx.appcompat.app.AppCompatDelegate
import com.google.android.material.color.DynamicColors
import com.mn.notes.data.Backup
import com.mn.notes.data.Db
import com.mn.notes.data.Prefs
import com.mn.notes.data.Reminders
import com.mn.notes.ui.LockActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class App : Application(), Application.ActivityLifecycleCallbacks {
    companion object {
        lateinit var instance: App
            private set
    }

    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var started = 0
    private var backgroundAt = 0L
    /** true while the app lock must be shown before any note */
    var locked = true

    override fun onCreate() {
        super.onCreate()
        instance = this
        Prefs.init(this)
        Db.init(this)
        AppCompatDelegate.setDefaultNightMode(Prefs.nightMode)
        DynamicColors.applyToActivitiesIfAvailable(this)
        Reminders.createChannel(this)
        registerActivityLifecycleCallbacks(this)
        scope.launch(Dispatchers.IO) { runCatching { Db.purgeTrash() } }
    }

    override fun onActivityCreated(a: Activity, b: Bundle?) {
        if (Prefs.secureScreen) a.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }

    override fun onActivityStarted(a: Activity) {
        if (started == 0 && backgroundAt != 0L &&
            SystemClock.elapsedRealtime() - backgroundAt >= Prefs.lockTimeoutMs) locked = true
        started++
        if (Prefs.hasPin && locked && a !is LockActivity) {
            a.startActivity(Intent(a, LockActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION))
        }
    }

    override fun onActivityStopped(a: Activity) {
        started--
        if (started <= 0) {
            started = 0
            backgroundAt = SystemClock.elapsedRealtime()
            scope.launch(Dispatchers.IO) { runCatching { Backup.autoBackup(this@App) } }
        }
    }

    override fun onActivityResumed(a: Activity) {}
    override fun onActivityPaused(a: Activity) {}
    override fun onActivitySaveInstanceState(a: Activity, b: Bundle) {}
    override fun onActivityDestroyed(a: Activity) {}
}
