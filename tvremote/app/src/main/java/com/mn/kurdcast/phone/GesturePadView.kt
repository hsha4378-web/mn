package com.mn.kurdcast.phone

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.os.Handler
import android.os.Looper
import android.util.AttributeSet
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import kotlin.math.abs

/** Swipe remote: swipe = arrow, tap = OK, hold = back, hold after a swipe = keep moving. */
class GesturePadView @JvmOverloads constructor(ctx: Context, attrs: AttributeSet? = null) : View(ctx, attrs) {
    var onKey: ((String) -> Unit)? = null
    private val d = resources.displayMetrics.density
    private val h = Handler(Looper.getMainLooper())
    private var x0 = 0f
    private var y0 = 0f
    private var lastDir: String? = null
    private var fired = false
    private var longDone = false
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x3300C8F0; style = Paint.Style.STROKE; strokeWidth = 2 * d }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x668A97A8; textAlign = Paint.Align.CENTER; textSize = 40 * d }
    private val repeat = object : Runnable {
        override fun run() { lastDir?.let { send(it) }; h.postDelayed(this, 140) }
    }
    private val hold = Runnable { if (!fired) { longDone = true; send("back") } }

    private fun send(k: String) { performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY); onKey?.invoke(k) }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        val step = 42 * d
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { x0 = e.x; y0 = e.y; fired = false; longDone = false; lastDir = null; h.postDelayed(hold, 700) }
            MotionEvent.ACTION_MOVE -> {
                val dx = e.x - x0; val dy = e.y - y0
                if (abs(dx) > step || abs(dy) > step) {
                    h.removeCallbacks(hold)
                    val dir = if (abs(dx) > abs(dy)) (if (dx > 0) "right" else "left") else (if (dy > 0) "down" else "up")
                    send(dir); fired = true; lastDir = dir
                    x0 = e.x; y0 = e.y
                    h.removeCallbacks(repeat); h.postDelayed(repeat, 550)
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                h.removeCallbacks(hold); h.removeCallbacks(repeat)
                if (e.actionMasked == MotionEvent.ACTION_UP && !fired && !longDone) send("ok")
            }
        }
        return true
    }

    override fun onDraw(c: Canvas) {
        val cx = width / 2f; val cy = height / 2f
        c.drawCircle(cx, cy, minOf(width, height) / 2.6f, ring)
        c.drawText("OK", cx, cy + 14 * d, text)
    }
}
