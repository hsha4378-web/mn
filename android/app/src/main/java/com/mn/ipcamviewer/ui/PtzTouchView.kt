package com.mn.ipcamviewer.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import kotlin.math.hypot

/**
 * Invisible PTZ joystick over the whole video: put a finger down anywhere and drag. The point where the
 * finger went down is the centre, so the direction of the drag moves the camera and the distance sets the
 * speed. Two fingers: spread = optical zoom in, pinch = zoom out. A short tap without moving = onTap.
 * While a finger is down a small faint ring shows the centre and the knob.
 */
class PtzTouchView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : View(context, attrs) {
    /** x: right = +1, y: up = +1, in -1..1 */
    var onMove: ((x: Float, y: Float) -> Unit)? = null
    /** +1 zoom in, -1 zoom out, 0 stop */
    var onZoom: ((z: Float) -> Unit)? = null
    var onRelease: (() -> Unit)? = null
    var onTap: (() -> Unit)? = null

    private val density = resources.displayMetrics.density
    /** drag this far for full speed */
    private val fullSpeed = 70 * density
    private val tapSlop = 10 * density
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x66FFFFFF; style = Paint.Style.STROKE; strokeWidth = 1.5f * density
    }
    private val knob = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x88FFFFFF.toInt() }

    private var ox = 0f
    private var oy = 0f
    private var fx = 0f
    private var fy = 0f
    private var down = false
    private var moved = false
    private var pinch = false
    private var pinchStart = 0f
    private var lastZoom = 0f

    override fun onDraw(canvas: Canvas) {
        if (!down || pinch) return
        canvas.drawCircle(ox, oy, fullSpeed, ring)
        var dx = fx - ox
        var dy = fy - oy
        val d = hypot(dx, dy)
        if (d > fullSpeed) { dx = dx / d * fullSpeed; dy = dy / d * fullSpeed }
        canvas.drawCircle(ox + dx, oy + dy, 14 * density, knob)
    }

    private fun spread(e: MotionEvent) = hypot(e.getX(0) - e.getX(1), e.getY(0) - e.getY(1))

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                down = true; moved = false; pinch = false
                ox = e.x; oy = e.y; fx = ox; fy = oy
                invalidate()
            }
            MotionEvent.ACTION_POINTER_DOWN -> if (e.pointerCount == 2) {
                // second finger: switch from pan/tilt to zoom
                pinch = true; moved = true
                pinchStart = spread(e)
                lastZoom = 0f
                onMove?.invoke(0f, 0f)
                invalidate()
            }
            MotionEvent.ACTION_MOVE -> {
                if (pinch) {
                    if (e.pointerCount < 2 || pinchStart <= 0f) return true
                    val r = spread(e) / pinchStart
                    val z = when { r > 1.12f -> 1f; r < 0.89f -> -1f; else -> 0f }
                    if (z != lastZoom) { lastZoom = z; onZoom?.invoke(z) }
                } else {
                    fx = e.x; fy = e.y
                    val dx = (fx - ox) / fullSpeed
                    val dy = (fy - oy) / fullSpeed
                    val d = hypot(dx, dy)
                    if (!moved && d * fullSpeed < tapSlop) return true
                    moved = true
                    val k = if (d > 1f) 1f / d else 1f
                    var x = dx * k
                    var y = -dy * k
                    if (hypot(x, y) < 0.15f) { x = 0f; y = 0f } // dead zone around the centre
                    onMove?.invoke(x, y)
                    invalidate()
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val wasTap = !moved && e.actionMasked == MotionEvent.ACTION_UP
                down = false; pinch = false
                invalidate()
                onRelease?.invoke()
                if (wasTap) { performClick(); onTap?.invoke() }
            }
        }
        return true
    }

    override fun performClick(): Boolean = super.performClick()
}
