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
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.view.animation.AccelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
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
            if (OverlayManager.isShowing(key)) return@post // same call reported twice (screening + PHONE_STATE)
            val i = Intent(app, OverlayService::class.java).putExtra("number", number).putExtra("dir", direction)
            try {
                if (Build.VERSION.SDK_INT >= 26) app.startForegroundService(i) else app.startService(i)
            } catch (e: Exception) {
                OverlayManager.show(app, number, direction) // no foreground service allowed: draw directly
            }
        }
    }

    fun onCallAnswered(ctx: Context) {
        Handler(Looper.getMainLooper()).post {
            if (OverlayManager.currentDirection() == Ui.DIR_IN) OverlayManager.hide(ctx.applicationContext)
        }
    }

    fun onCallEnded(ctx: Context) {
        Handler(Looper.getMainLooper()).post { OverlayManager.hide(ctx.applicationContext) }
    }
}

/**
 * The call banner: a heads-up style card at the top of the screen (never an Activity).
 * Slides in from above, follows its HTML content height (max 45 % of the screen), swipe up or ✕ to
 * dismiss, tap to expand / collapse. A second call swaps the content in place.
 */
object OverlayManager {
    private var root: SwipeFrame? = null
    private var web: CardWebView? = null
    private var lp: WindowManager.LayoutParams? = null
    private var shownKey: String? = null
    private var shownDir = Ui.DIR_NONE
    private var entered = false
    private var exiting = false
    private var topY = 0
    private var lastResizeAt = 0L
    private var yAnim: ValueAnimator? = null
    private var hAnim: ValueAnimator? = null
    private val handler = Handler(Looper.getMainLooper())
    private val autoClose = Runnable { root?.context?.let { hide(it.applicationContext) } }

    fun isShowing(key: String) = root != null && !exiting && shownKey == key
    /** direction of the banner on screen (DIR_NONE when nothing is shown) */
    fun currentDirection() = if (root != null && !exiting) shownDir else Ui.DIR_NONE

    fun canDraw(ctx: Context) = Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(ctx)

    /** Shows the card for the number. Returns false when nothing was shown. */
    fun show(ctx: Context, number: String, direction: Int): Boolean {
        val matches = ContactRepo.lookup(ctx, number)
        if (matches.isEmpty()) return false
        return showContact(ctx, matches.first(), direction, matches.drop(1), ContactRepo.norm(number))
    }

    private fun wm(ctx: Context) = ctx.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private fun statusBar(ctx: Context): Int {
        val id = ctx.resources.getIdentifier("status_bar_height", "dimen", "android")
        return if (id > 0) ctx.resources.getDimensionPixelSize(id) else Ui.dp(ctx, 24)
    }
    private fun maxH(ctx: Context) = (ctx.resources.displayMetrics.heightPixels * 0.45).toInt()
    private fun update(ctx: Context) { val r = root ?: return; val l = lp ?: return; runCatching { wm(ctx).updateViewLayout(r, l) } }

    fun showContact(ctx: Context, c: Contact, direction: Int, others: List<Contact>, key: String): Boolean {
        if (!canDraw(ctx)) return false
        val app = ctx.applicationContext
        val prefs = Prefs(app)
        fun armAutoClose() {
            handler.removeCallbacks(autoClose)
            if (prefs.autoCloseSec > 0) handler.postDelayed(autoClose, prefs.autoCloseSec * 1000L)
        }

        // a banner is already on screen: swap its content with a short animation, never stack
        if (root != null && !exiting) {
            shownKey = key; shownDir = direction
            replaceContent(app, c, direction, others)
            armAutoClose()
            return true
        }
        removeNow(app)

        val dm = app.resources.displayMetrics
        topY = statusBar(app) + Ui.dp(app, 8)
        val type = if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        else @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE
        val startH = Ui.dp(app, 150)
        val l = WindowManager.LayoutParams(
            dm.widthPixels - 2 * Ui.dp(app, 12), startH, type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = -startH - topY // off screen until the content has its height
            windowAnimations = 0
        }
        lp = l
        val frame = SwipeFrame(app,
            canScrollDown = { web?.canScrollVertically(1) == true },
            onDrag = { dy -> drag(app, dy) },
            onRelease = { dy, vy -> release(app, dy, vy) },
            onTap = { web?.hook("cardToggle") },
        ).apply { alpha = 0f; scaleX = 0.96f; scaleY = 0.96f; pivotY = 0f }
        root = frame; shownKey = key; shownDir = direction; entered = false; exiting = false
        frame.addView(newWeb(app, c, direction, others), FrameLayout.LayoutParams(-1, -1))
        return try {
            wm(app).addView(frame, l)
            // a design that never reports its height still appears, with the size it has
            handler.postDelayed({ if (root === frame && !entered) enter(app) }, 1500)
            armAutoClose()
            true
        } catch (e: Exception) { removeNow(app); false }
    }

    private fun newWeb(app: Context, c: Contact, direction: Int, others: List<Contact>): CardWebView {
        lateinit var w: CardWebView
        w = CardWebView(app, c, direction, others, onClose = { hide(app) }, mode = "popup") { h ->
            if (web !== w || exiting) return@CardWebView
            setHeight(app, h)
            if (!entered && root?.alpha == 0f) enter(app)
        }
        web = w
        return w
    }

    /** window height follows the HTML; jumps animate, continuous CSS animations are followed frame by frame */
    private fun setHeight(app: Context, h: Int) {
        val l = lp ?: return
        val target = minOf(h, maxH(app)).coerceAtLeast(Ui.dp(app, 48))
        val now = android.os.SystemClock.uptimeMillis()
        val continuous = now - lastResizeAt < 80
        lastResizeAt = now
        hAnim?.cancel()
        if (!entered || continuous || abs(target - l.height) < Ui.dp(app, 6)) { l.height = target; update(app); return }
        hAnim = ValueAnimator.ofInt(l.height, target).apply {
            duration = 220; interpolator = DecelerateInterpolator()
            addUpdateListener { l.height = it.animatedValue as Int; update(app) }
            start()
        }
    }

    /** slide down from above the screen, fade and scale in (≈450 ms, slight overshoot) */
    private fun enter(app: Context) {
        val r = root ?: return; val l = lp ?: return
        entered = true
        r.alpha = 0f; r.scaleX = 0.96f; r.scaleY = 0.96f
        yAnim?.cancel()
        yAnim = ValueAnimator.ofInt(-l.height - topY, topY).apply {
            duration = 450; interpolator = OvershootInterpolator(1.1f)
            addUpdateListener { l.y = it.animatedValue as Int; update(app) }
            start()
        }
        r.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(380).setInterpolator(DecelerateInterpolator()).start()
        web?.hook("cardEnter")
    }

    private fun replaceContent(app: Context, c: Contact, direction: Int, others: List<Contact>) {
        val r = root ?: return
        r.animate().cancel()
        r.animate().alpha(0f).translationY(-Ui.dp(app, 16).toFloat()).setDuration(150).withEndAction {
            if (root !== r) return@withEndAction
            val old = web
            r.removeAllViews(); old?.destroy()
            lateinit var w: CardWebView
            var shown = false
            w = CardWebView(app, c, direction, others, onClose = { hide(app) }, mode = "popup") { h ->
                if (web !== w || exiting) return@CardWebView
                setHeight(app, h)
                if (!shown) {
                    shown = true
                    r.translationY = -Ui.dp(app, 16).toFloat()
                    r.animate().alpha(1f).translationY(0f).setDuration(300).setInterpolator(OvershootInterpolator(1.1f)).start()
                    w.hook("cardEnter")
                }
            }
            web = w
            r.addView(w, FrameLayout.LayoutParams(-1, -1))
            handler.postDelayed({ if (web === w && !shown) { shown = true; r.animate().alpha(1f).translationY(0f).setDuration(250).start() } }, 1500)
        }.start()
    }

    private fun drag(app: Context, dy: Float) {
        val r = root ?: return; val l = lp ?: return
        if (exiting || !entered) return
        yAnim?.cancel()
        l.y = topY + dy.toInt(); update(app)
        r.alpha = (1f + dy / (l.height * 1.2f)).coerceIn(0.2f, 1f)
    }

    private fun release(app: Context, dy: Float, vy: Float) {
        val r = root ?: return; val l = lp ?: return
        if (exiting || !entered) return
        if (dy < -l.height * 0.35f || vy < -1200f) { hide(app); return }
        // spring back
        yAnim = ValueAnimator.ofInt(l.y, topY).apply {
            duration = 260; interpolator = OvershootInterpolator(1.3f)
            addUpdateListener { l.y = it.animatedValue as Int; update(app) }
            start()
        }
        r.animate().alpha(1f).setDuration(200).start()
    }

    /** slide up and fade out (≈250 ms): ✕, swipe up, auto-close, call answered / ended */
    fun hide(ctx: Context, stopService: Boolean = true) {
        val app = ctx.applicationContext
        handler.removeCallbacks(autoClose)
        val r = root; val l = lp
        if (r == null || l == null || !entered) { removeNow(app); if (stopService) stopSvc(app); return }
        if (exiting) return
        exiting = true
        web?.hook("cardExit")
        yAnim?.cancel(); hAnim?.cancel()
        yAnim = ValueAnimator.ofInt(l.y, -l.height - topY).apply {
            duration = 250; interpolator = AccelerateInterpolator()
            addUpdateListener { l.y = it.animatedValue as Int; update(app) }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(a: Animator) { if (root === r) removeNow(app); if (stopService) stopSvc(app) }
            })
            start()
        }
        r.animate().alpha(0f).setDuration(230).start()
    }

    /** remove at once, no animation (service destroyed, new banner) */
    fun removeNow(ctx: Context) {
        handler.removeCallbacksAndMessages(null)
        yAnim?.cancel(); hAnim?.cancel()
        root?.let { v -> v.animate().cancel(); runCatching { wm(ctx.applicationContext).removeView(v) } }
        web?.destroy()
        root = null; web = null; lp = null; shownKey = null; shownDir = Ui.DIR_NONE; entered = false; exiting = false
    }

    private fun stopSvc(ctx: Context) { runCatching { ctx.stopService(Intent(ctx, OverlayService::class.java)) } }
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
        OverlayManager.removeNow(applicationContext)
        super.onDestroy()
    }
}
