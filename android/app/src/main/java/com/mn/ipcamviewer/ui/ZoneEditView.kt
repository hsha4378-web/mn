package com.mn.ipcamviewer.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import com.mn.ipcamviewer.ai.Box
import kotlin.math.abs

/**
 * Draw the AI areas over the video: drag a finger to draw a rectangle, tap a rectangle to delete it.
 * Coordinates are kept in 0..1 of the picture (the video is fitted in the view keeping its aspect).
 */
class ZoneEditView(context: Context, private val videoW: Int, private val videoH: Int) : View(context) {
    val zones = mutableListOf<Box>()
    private var start: Pair<Float, Float>? = null
    private var current: Pair<Float, Float>? = null
    private val d = resources.displayMetrics.density
    private val fill = Paint().apply { color = Color.argb(70, 0, 200, 120) }
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(0, 230, 140); style = Paint.Style.STROKE; strokeWidth = 2 * d }
    private val drawing = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE; style = Paint.Style.STROKE; strokeWidth = 2 * d; pathEffect = DashPathEffect(floatArrayOf(8 * d, 6 * d), 0f)
    }
    private val dim = Paint().apply { color = Color.argb(90, 0, 0, 0) }

    /** the picture's place in the view */
    private fun frame(): RectF {
        if (videoW <= 0 || videoH <= 0 || width == 0) return RectF(0f, 0f, width.toFloat(), height.toFloat())
        val va = videoW.toFloat() / videoH
        return if (width.toFloat() / height > va) {
            val fw = height * va
            RectF((width - fw) / 2, 0f, (width + fw) / 2, height.toFloat())
        } else {
            val fh = width / va
            RectF(0f, (height - fh) / 2, width.toFloat(), (height + fh) / 2)
        }
    }

    private fun toView(b: Box): RectF {
        val f = frame()
        return RectF(f.left + b.l * f.width(), f.top + b.t * f.height(), f.left + b.r * f.width(), f.top + b.b * f.height())
    }

    private fun toPicture(x: Float, y: Float): Pair<Float, Float> {
        val f = frame()
        return ((x - f.left) / f.width()).coerceIn(0f, 1f) to ((y - f.top) / f.height()).coerceIn(0f, 1f)
    }

    override fun onDraw(canvas: Canvas) {
        // outside the areas is darker: shows what the AI will ignore
        if (zones.isNotEmpty()) canvas.drawRect(frame(), dim)
        for (z in zones) {
            val r = toView(z)
            canvas.drawRect(r, fill)
            canvas.drawRect(r, line)
        }
        val s = start
        val c = current
        if (s != null && c != null) {
            canvas.drawRect(toView(Box(minOf(s.first, c.first), minOf(s.second, c.second), maxOf(s.first, c.first), maxOf(s.second, c.second))), drawing)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        val p = toPicture(e.x, e.y)
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { start = p; current = p }
            MotionEvent.ACTION_MOVE -> { current = p; invalidate() }
            MotionEvent.ACTION_UP -> {
                val s = start ?: return true
                if (abs(p.first - s.first) < 0.03f && abs(p.second - s.second) < 0.03f) {
                    // a tap: delete the area under the finger
                    zones.lastOrNull { p.first in it.l..it.r && p.second in it.t..it.b }?.let { zones.remove(it) }
                } else {
                    zones += Box(minOf(s.first, p.first), minOf(s.second, p.second), maxOf(s.first, p.first), maxOf(s.second, p.second))
                }
                start = null; current = null
                invalidate()
            }
            MotionEvent.ACTION_CANCEL -> { start = null; current = null; invalidate() }
        }
        return true
    }
}
