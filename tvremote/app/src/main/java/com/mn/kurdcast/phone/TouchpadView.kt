package com.mn.kurdcast.phone

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import kotlin.math.abs
import kotlin.math.hypot

/** Laptop-style touchpad: one finger moves, tap clicks, hold = long click, two fingers scroll. */
class TouchpadView @JvmOverloads constructor(ctx: Context, attrs: AttributeSet? = null) : View(ctx, attrs) {
    interface Listener {
        fun onMove(dx: Float, dy: Float)
        fun onClick()
        fun onLongClick()
        fun onScroll(dy: Float)
    }

    var listener: Listener? = null
    var sensitivity = 2.2f
    private val d = resources.displayMetrics.density
    private val h = Handler(Looper.getMainLooper())
    private var lastX = 0f
    private var lastY = 0f
    private var downX = 0f
    private var downY = 0f
    private var downAt = 0L
    private var moved = false
    private var multi = false
    private var accX = 0f
    private var accY = 0f
    private var accScroll = 0f
    private var longFired = false
    private var touchX = -1f
    private var touchY = -1f
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x5500C8F0 }

    private val flush = object : Runnable {
        override fun run() {
            if (abs(accX) >= 1 || abs(accY) >= 1) { listener?.onMove(accX, accY); accX = 0f; accY = 0f }
            if (abs(accScroll) >= 4) { listener?.onScroll(accScroll); accScroll = 0f }
        }
    }
    private val longPress = Runnable { if (!moved && !multi) { longFired = true; listener?.onLongClick(); performHapticFeedback(0) } }

    private fun schedule() { h.removeCallbacks(flush); h.postDelayed(flush, 30) }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                lastX = e.x; lastY = e.y; downX = e.x; downY = e.y
                downAt = SystemClock.uptimeMillis(); moved = false; multi = false; longFired = false
                h.postDelayed(longPress, 650)
            }
            MotionEvent.ACTION_POINTER_DOWN -> { multi = true; lastY = avgY(e); h.removeCallbacks(longPress) }
            MotionEvent.ACTION_MOVE -> {
                if (multi && e.pointerCount >= 2) {
                    val y = avgY(e)
                    accScroll += -(y - lastY) * 2.5f
                    lastY = y
                } else if (!multi) {
                    val dx = e.x - lastX; val dy = e.y - lastY
                    if (hypot(e.x - downX, e.y - downY) > 8 * d) { moved = true; h.removeCallbacks(longPress) }
                    // faster finger → bigger steps (pointer acceleration)
                    val speed = 1f + minOf(hypot(dx, dy) / (12 * d), 2f)
                    accX += dx * sensitivity * speed / d * 1.3f
                    accY += dy * sensitivity * speed / d * 1.3f
                    lastX = e.x; lastY = e.y
                }
                touchX = e.x; touchY = e.y
                invalidate()
                schedule()
            }
            MotionEvent.ACTION_UP -> {
                h.removeCallbacks(longPress)
                if (!moved && !multi && !longFired && SystemClock.uptimeMillis() - downAt < 350) { listener?.onClick(); performHapticFeedback(1) }
                flush.run()
                touchX = -1f; invalidate()
            }
            MotionEvent.ACTION_CANCEL -> { h.removeCallbacks(longPress); touchX = -1f; invalidate() }
        }
        return true
    }

    private fun avgY(e: MotionEvent): Float { var s = 0f; for (i in 0 until e.pointerCount) s += e.getY(i); return s / e.pointerCount }

    override fun onDraw(canvas: Canvas) {
        if (touchX >= 0) canvas.drawCircle(touchX, touchY, 26 * d, dot)
    }
}
