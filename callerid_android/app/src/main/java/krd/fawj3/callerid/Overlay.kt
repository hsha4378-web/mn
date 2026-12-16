package krd.fawj3.callerid

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import kotlin.math.abs

/** Entry point for every call source (screening service, redirection service, PHONE_STATE receiver). */
object CallEvents {
    fun onCall(ctx: Context, number: String?, direction: Int) {
        val prefs = Prefs(ctx)
        if (direction == Ui.DIR_IN && !prefs.incoming) return
        if (direction == Ui.DIR_OUT && !prefs.outgoing) return
        val app = ctx.applicationContext
        val matches = ContactRepo.lookup(app, number)
        if (matches.isEmpty()) return // unknown number: show nothing
        val key = ContactRepo.norm(number!!)
        Handler(Looper.getMainLooper()).post {
            if (OverlayManager.isShowing(key)) return@post
            val i = Intent(app, OverlayService::class.java).putExtra("number", number).putExtra("dir", direction)
            try {
                if (Build.VERSION.SDK_INT >= 26) app.startForegroundService(i) else app.startService(i)
            } catch (e: Exception) {
                OverlayManager.show(app, number, direction) // no foreground service allowed: draw directly
            }
        }
    }

    fun onCallEnded(ctx: Context) {
        Handler(Looper.getMainLooper()).post { OverlayManager.hide(ctx.applicationContext) }
    }
}

object OverlayManager {
    private var view: View? = null
    private var shownKey: String? = null
    private val handler = Handler(Looper.getMainLooper())
    private val autoClose = Runnable { view?.context?.let { hide(it.applicationContext) } }

    fun isShowing(key: String) = view != null && shownKey == key

    fun canDraw(ctx: Context) = Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(ctx)

    /** Shows the card for the number. Returns false when nothing was shown. */
    fun show(ctx: Context, number: String, direction: Int): Boolean {
        val matches = ContactRepo.lookup(ctx, number)
        if (matches.isEmpty()) return false
        return showContact(ctx, matches.first(), direction, matches.drop(1), ContactRepo.norm(number))
    }

    @SuppressLint("ClickableViewAccessibility")
    fun showContact(ctx: Context, c: Contact, direction: Int, others: List<Contact>, key: String): Boolean {
        if (!canDraw(ctx)) return false
        val app = ctx.applicationContext
        hide(app, stopService = false)
        val wm = app.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val prefs = Prefs(app)
        val inner = Ui.card(app, c, direction, others) { hide(app) }

        val dm = app.resources.displayMetrics
        val width = minOf(dm.widthPixels - Ui.dp(app, 24), Ui.dp(app, 420))
        inner.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY), View.MeasureSpec.UNSPECIFIED)
        val maxH = (dm.heightPixels * 0.85).toInt()
        // a very long card scrolls instead of running off the screen
        val card: View = if (inner.measuredHeight <= maxH) inner else android.widget.ScrollView(app).apply { addView(inner) }
        val h = minOf(inner.measuredHeight, maxH)
        val type = if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        else @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE
        val lp = WindowManager.LayoutParams(
            width, if (card === inner) WindowManager.LayoutParams.WRAP_CONTENT else h, type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (dm.widthPixels - width) / 2
            y = when (prefs.position) {
                1 -> (dm.heightPixels - h) / 2
                2 -> dm.heightPixels - h - Ui.dp(app, 170)
                else -> Ui.dp(app, 70)
            }.coerceAtLeast(0)
        }

        // drag anywhere on the card to move it
        var downX = 0f; var downY = 0f; var startX = 0; var startY = 0
        card.setOnTouchListener { v, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { downX = e.rawX; downY = e.rawY; startX = lp.x; startY = lp.y; true }
                MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - downX; val dy = e.rawY - downY
                    if (abs(dx) > 4 || abs(dy) > 4) {
                        lp.x = startX + dx.toInt(); lp.y = startY + dy.toInt()
                        runCatching { wm.updateViewLayout(v, lp) }
                    }
                    true
                }
                else -> true
            }
        }
        return try {
            wm.addView(card, lp)
            view = card; shownKey = key
            handler.removeCallbacks(autoClose)
            if (prefs.autoCloseSec > 0) handler.postDelayed(autoClose, prefs.autoCloseSec * 1000L)
            true
        } catch (e: Exception) { false }
    }

    fun hide(ctx: Context, stopService: Boolean = true) {
        handler.removeCallbacks(autoClose)
        view?.let { v ->
            runCatching { (ctx.getSystemService(Context.WINDOW_SERVICE) as WindowManager).removeView(v) }
        }
        view = null; shownKey = null
        if (stopService) runCatching { ctx.stopService(Intent(ctx, OverlayService::class.java)) }
    }
}

/** Short-lived foreground service that keeps the process alive while the card is on screen. */
class OverlayService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startAsForeground()
        val number = intent?.getStringExtra("number")
        val dir = intent?.getIntExtra("dir", Ui.DIR_IN) ?: Ui.DIR_IN
        if (number == null || !OverlayManager.show(this, number, dir)) stopSelf()
        return START_NOT_STICKY
    }

    private fun startAsForeground() {
        val nm = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26)
            nm.createNotificationChannel(NotificationChannel("popup", "پیشاندانی ناسنامە", NotificationManager.IMPORTANCE_MIN))
        val n = (if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, "popup") else @Suppress("DEPRECATION") Notification.Builder(this))
            .setSmallIcon(android.R.drawable.sym_call_incoming)
            .setContentTitle(getString(R.string.app_name))
            .setContentText("پیشاندانی زانیاریی پەیوەندی")
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= 34) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        else startForeground(1, n)
    }

    override fun onDestroy() {
        OverlayManager.hide(applicationContext, stopService = false)
        super.onDestroy()
    }
}
