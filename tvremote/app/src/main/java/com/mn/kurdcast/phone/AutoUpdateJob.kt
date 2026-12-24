package com.mn.kurdcast.phone

import android.app.ActivityManager
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import com.mn.kurdcast.BuildConfig
import com.mn.kurdcast.Prefs
import com.mn.kurdcast.common.Diag
import com.mn.kurdcast.common.Protocol
import com.mn.kurdcast.tv.Updater

/** On Wi-Fi, a few times a day, with the app closed: a new version for this phone, then the same for the TV. */
class AutoUpdateJob : JobService() {
    override fun onStartJob(params: JobParameters): Boolean {
        val app = applicationContext
        Thread({
            try { work(app) } catch (e: Exception) { Diag.log("update", "background: $e") }
            jobFinished(params, false)
        }, "auto-update").start()
        return true
    }

    override fun onStopJob(params: JobParameters) = false

    private fun work(app: Context) {
        val prefs = Prefs(app)
        if (!prefs.autoUpdate || prefs.role != "phone" || inUse()) return
        val f = SelfUpdate.online(app)
        if (f != null) {
            if (inUse()) return // opened meanwhile: the app itself goes on
            if (!Updater.canInstall(app)) { RemoteNotifier.newVersion(app, f.name); return }
            Updater.background = true; Updater.backgroundName = f.name
            Updater.startFile(app, f.file) // Android closes this app; the notification comes from the new version
            Thread.sleep(60_000)           // keep the process until the installer has finished
            return
        }
        // this phone has the newest: now the TV, when it is on and nothing plays there
        if (!prefs.adbOk || prefs.adbAddr.isEmpty()) return
        TvClient.init(app)
        val s = TvClient.status() ?: return
        val screen = s.optString("screen")
        if (!s.optBoolean("ok") || s.optInt("ver") !in 1 until BuildConfig.VERSION_CODE) return
        if (screen == Protocol.SCREEN_PLAYER || screen == Protocol.SCREEN_BROWSER) return
        val key = "tv_bg_" + BuildConfig.VERSION_CODE
        val tries = prefs.sp.getInt(key, 0)
        if (tries >= 5) return
        prefs.sp.edit().putInt(key, tries + 1).apply()
        TvAdb.installNow(app, prefs.adbAddr, reopen = false) { }
    }

    private fun inUse(): Boolean {
        val me = ActivityManager.RunningAppProcessInfo()
        ActivityManager.getMyMemoryState(me)
        return RemoteActivity.visible || me.importance == ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND || ListenService.running || FileServer.active
    }

    companion object {
        private const val PERIODIC = 41
        private const val SOON = 42

        fun schedule(ctx: Context) {
            val js = ctx.getSystemService(Context.JOB_SCHEDULER_SERVICE) as JobScheduler
            if (!Prefs(ctx).autoUpdate) { js.cancel(PERIODIC); js.cancel(SOON); return }
            if (js.allPendingJobs.any { it.id == PERIODIC }) return
            js.schedule(job(ctx, PERIODIC).setPeriodic(6 * 3600_000L).setPersisted(true).build())
        }

        /** Right after this phone was updated: the TV's turn. */
        fun soon(ctx: Context) {
            if (!Prefs(ctx).autoUpdate) return
            (ctx.getSystemService(Context.JOB_SCHEDULER_SERVICE) as JobScheduler).schedule(job(ctx, SOON).setMinimumLatency(5000).build())
        }

        private fun job(ctx: Context, id: Int) = JobInfo.Builder(id, ComponentName(ctx, AutoUpdateJob::class.java)).setRequiredNetworkType(JobInfo.NETWORK_TYPE_UNMETERED)
    }
}
