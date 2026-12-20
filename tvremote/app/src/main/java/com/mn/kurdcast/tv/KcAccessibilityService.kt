package com.mn.kurdcast.tv

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.PixelFormat
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.DisplayMetrics
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import org.json.JSONObject

/**
 * Optional, turned on by the user in the TV settings. It lets the phone control every app on the box:
 * Home/Back/Recents, D-pad focus, typing into any text field, and a mouse pointer over any app.
 * It also allows opening the player from the background on Android 10+.
 */
class KcAccessibilityService : AccessibilityService() {
    private val main = Handler(Looper.getMainLooper())
    private var cursor: CursorView? = null
    private var cx = 0f
    private var cy = 0f
    private val hideCursor = Runnable { cursor?.visibility = View.GONE }

    override fun onServiceConnected() { instance = this; TvService.start(this) }
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}
    override fun onDestroy() { removeCursor(); if (instance === this) instance = null; super.onDestroy() }

    fun global(action: Int): Boolean = performGlobalAction(action)

    private fun focused(): AccessibilityNodeInfo? =
        try { findFocus(AccessibilityNodeInfo.FOCUS_INPUT) ?: rootInActiveWindow?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) } catch (e: Exception) { null }

    fun key(k: String): Boolean {
        if (Build.VERSION.SDK_INT >= 33) {
            val g = when (k) {
                "up" -> GLOBAL_ACTION_DPAD_UP; "down" -> GLOBAL_ACTION_DPAD_DOWN
                "left" -> GLOBAL_ACTION_DPAD_LEFT; "right" -> GLOBAL_ACTION_DPAD_RIGHT
                "ok", "enter" -> GLOBAL_ACTION_DPAD_CENTER
                else -> -1
            }
            if (g != -1 && performGlobalAction(g)) return true
        }
        when (k) {
            "back" -> return performGlobalAction(GLOBAL_ACTION_BACK)
            "home" -> return performGlobalAction(GLOBAL_ACTION_HOME)
            "menu" -> return performGlobalAction(GLOBAL_ACTION_RECENTS)
        }
        val f = focused()
        if (k == "ok" || k == "enter") {
            var n = f
            while (n != null && !n.isClickable) n = n.parent
            return n?.performAction(AccessibilityNodeInfo.ACTION_CLICK) ?: false
        }
        val dir = when (k) {
            "up" -> View.FOCUS_UP; "down" -> View.FOCUS_DOWN
            "left" -> View.FOCUS_LEFT; "right" -> View.FOCUS_RIGHT
            else -> return false
        }
        if (f == null) return firstFocusable(rootInActiveWindow)?.performAction(AccessibilityNodeInfo.ACTION_FOCUS) ?: false
        val next = try { f.focusSearch(dir) } catch (e: Exception) { null }
        if (next != null) return next.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        // nothing more in that direction: scroll the list instead
        var n: AccessibilityNodeInfo? = f
        while (n != null && !n.isScrollable) n = n.parent
        return n?.performAction(if (dir == View.FOCUS_UP || dir == View.FOCUS_LEFT) AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD else AccessibilityNodeInfo.ACTION_SCROLL_FORWARD) ?: false
    }

    private fun firstFocusable(n: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (n == null) return null
        if (n.isFocusable && n.isVisibleToUser) return n
        for (i in 0 until n.childCount) firstFocusable(n.getChild(i))?.let { return it }
        return null
    }

    /** Types into the focused text field of any app. */
    fun typeText(t: String, enter: Boolean): Boolean {
        val f = focused() ?: return false
        if (t.isNotEmpty()) {
            val old = f.text?.toString().orEmpty().let { if (f.isShowingHintTextCompat()) "" else it }
            val args = Bundle()
            args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, if (t == "\b") old.dropLast(1) else old + t)
            if (!f.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)) return false
        }
        if (enter) {
            if (Build.VERSION.SDK_INT >= 30) f.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)
            else key("ok")
        }
        return true
    }

    private fun AccessibilityNodeInfo.isShowingHintTextCompat() = Build.VERSION.SDK_INT >= 26 && isShowingHintText

    // ---------- mouse pointer over any app ----------
    private fun screenSize(): Pair<Int, Int> {
        val wm = getSystemService(WINDOW_SERVICE) as WindowManager
        val dm = DisplayMetrics()
        @Suppress("DEPRECATION") wm.defaultDisplay.getRealMetrics(dm)
        return dm.widthPixels to dm.heightPixels
    }

    private fun ensureCursor(): CursorView? {
        if (Build.VERSION.SDK_INT < 24) return null
        cursor?.let { return it }
        val (w, h) = screenSize()
        cx = w / 2f; cy = h / 2f
        val v = CursorView(this)
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        )
        lp.gravity = Gravity.TOP or Gravity.START
        return try {
            (getSystemService(WINDOW_SERVICE) as WindowManager).addView(v, lp)
            cursor = v; v
        } catch (e: Exception) { null }
    }

    private fun removeCursor() {
        cursor?.let { try { (getSystemService(WINDOW_SERVICE) as WindowManager).removeView(it) } catch (e: Exception) { } }
        cursor = null
    }

    /** Runs on the server thread; drawing and gestures go to the main thread. */
    fun mouse(cmd: JSONObject): Boolean {
        if (Build.VERSION.SDK_INT < 24) return false
        main.post {
            val v = ensureCursor() ?: return@post
            val (w, h) = screenSize()
            v.visibility = View.VISIBLE
            main.removeCallbacks(hideCursor)
            main.postDelayed(hideCursor, 8000)
            when (cmd.optString("m")) {
                "move" -> {
                    cx = (cx + cmd.optDouble("dx", 0.0).toFloat()).coerceIn(0f, w - 1f)
                    cy = (cy + cmd.optDouble("dy", 0.0).toFloat()).coerceIn(0f, h - 1f)
                    v.moveTo(cx, cy)
                }
                "click" -> { v.moveTo(cx, cy); v.pulse(); gesture(cx, cy, cx, cy, 60) }
                "long" -> gesture(cx, cy, cx, cy, 900)
                "scroll" -> {
                    val dy = cmd.optDouble("dy", 0.0).toFloat()
                    val y2 = (cy - dy).coerceIn(1f, h - 1f)
                    gesture(cx, cy, cx, y2, 250)
                }
                "hide" -> v.visibility = View.GONE
            }
        }
        return true
    }

    private fun gesture(x1: Float, y1: Float, x2: Float, y2: Float, duration: Long) {
        if (Build.VERSION.SDK_INT < 24) return
        val p = Path().apply { moveTo(x1, y1); lineTo(x2, y2) }
        val g = GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(p, 0, duration)).build()
        dispatchGesture(g, null, null)
    }

    companion object {
        @Volatile var instance: KcAccessibilityService? = null
        const val HOME = GLOBAL_ACTION_HOME
        const val RECENTS = GLOBAL_ACTION_RECENTS
        const val NOTIFICATIONS = GLOBAL_ACTION_NOTIFICATIONS
        const val LOCK = 8 // GLOBAL_ACTION_LOCK_SCREEN (API 28)
    }
}
