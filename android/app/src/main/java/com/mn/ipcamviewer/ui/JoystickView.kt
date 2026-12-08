package com.mn.ipcamviewer.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import kotlin.math.hypot
import kotlin.math.min

/**
 * Round joystick: drag the knob in any direction. Reports x (right = +1) and y (up = +1) in -1..1,
 * the further from the centre the faster. Reports (0,0) once when released.
 */
class JoystickView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : View(context, attrs) {
    /** called with the new position on every move and with (0, 0) on release */
    var onMove: ((x: Float, y: Float) -> Unit)? = null
    var onRelease: (() -> Unit)? = null

    private val density = resources.displayMetrics.density
    private val base = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x55FFFFFF }
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xAAFFFFFF.toInt(); style = Paint.Style.STROKE; strokeWidth = 2 * density
    }
    private val knob = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xEEFFFFFF.toInt() }
    private val arrow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xCCFFFFFF.toInt(); textAlign = Paint.Align.CENTER; textSize = 16 * density
    }
    private var kx = 0f
    private var ky = 0f
    private var active = false

    init { layoutDirection = LAYOUT_DIRECTION_LTR }

    private val radius get() = min(width, height) / 2f - knobRadius
    private val knobRadius get() = min(width, height) / 6f

    override fun onDraw(canvas: Canvas) {
        val cx = width / 2f
        val cy = height / 2f
        val r = min(width, height) / 2f - ring.strokeWidth
        canvas.drawCircle(cx, cy, r, base)
        canvas.drawCircle(cx, cy, r, ring)
        val off = r - arrow.textSize * 0.7f
        val t = arrow.textSize / 3
        canvas.drawText("▲", cx, cy - off + t, arrow)
        canvas.drawText("▼", cx, cy + off + t, arrow)
        canvas.drawText("◀", cx - off, cy + t, arrow)
        canvas.drawText("▶", cx + off, cy + t, arrow)
        knob.alpha = if (active) 255 else 200
        canvas.drawCircle(cx + kx, cy + ky, knobRadius, knob)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                active = true
                var dx = e.x - width / 2f
                var dy = e.y - height / 2f
                val d = hypot(dx, dy)
                val max = radius
                if (d > max && d > 0) { dx = dx / d * max; dy = dy / d * max }
                kx = dx; ky = dy
                invalidate()
                var x = dx / max
                var y = -dy / max
                // small dead zone in the middle so a tap does not move the camera
                if (hypot(x, y) < 0.12f) { x = 0f; y = 0f }
                onMove?.invoke(x, y)
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                active = false
                kx = 0f; ky = 0f
                invalidate()
                onRelease?.invoke()
            }
        }
        return true
    }
}
