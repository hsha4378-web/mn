package com.mn.kurdcast.tv

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.view.View

/** A mouse arrow drawn over the browser (or over any app through the accessibility overlay). */
class CursorView @JvmOverloads constructor(ctx: Context, attrs: AttributeSet? = null) : View(ctx, attrs) {
    var cx = 0f; private set
    var cy = 0f; private set
    private val d = resources.displayMetrics.density
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; style = Paint.Style.FILL }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK; style = Paint.Style.STROKE; strokeWidth = 2f * d; strokeJoin = Paint.Join.ROUND }
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF00C8F0.toInt(); style = Paint.Style.STROKE; strokeWidth = 3f * d }
    private var pulseUntil = 0L
    private val arrow = Path()

    init { isClickable = false; isFocusable = false }

    fun moveTo(x: Float, y: Float) { cx = x; cy = y; invalidate() }
    fun pulse() { pulseUntil = System.currentTimeMillis() + 250; invalidate(); postDelayed({ invalidate() }, 260) }

    override fun onDraw(canvas: Canvas) {
        val s = 22f * d
        arrow.reset()
        arrow.moveTo(cx, cy)
        arrow.lineTo(cx, cy + s)
        arrow.lineTo(cx + s * 0.28f, cy + s * 0.74f)
        arrow.lineTo(cx + s * 0.48f, cy + s * 1.1f)
        arrow.lineTo(cx + s * 0.62f, cy + s * 1.03f)
        arrow.lineTo(cx + s * 0.44f, cy + s * 0.68f)
        arrow.lineTo(cx + s * 0.78f, cy + s * 0.68f)
        arrow.close()
        if (System.currentTimeMillis() < pulseUntil) canvas.drawCircle(cx, cy, 16f * d, ring)
        canvas.drawPath(arrow, fill)
        canvas.drawPath(arrow, stroke)
    }
}
