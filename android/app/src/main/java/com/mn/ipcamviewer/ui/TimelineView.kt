package com.mn.ipcamviewer.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import com.mn.ipcamviewer.net.Playback
import java.util.Locale

/**
 * One day of recordings: recorded parts in green, the playing time in red. Drag or tap to choose a time.
 * Pinch-free zoom: the two buttons of the playback screen change [spanHours].
 */
class TimelineView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : View(context, attrs) {
    var dayStart = 0L
        set(v) { field = v; invalidate() }
    var segments: List<Playback.Segment> = emptyList()
        set(v) { field = v; invalidate() }
    /** playing time (ms, local time), 0 = none */
    var cursor = 0L
        set(v) { field = v; if (!dragging) invalidate() }
    /** hours visible at once (24 = whole day) */
    var spanHours = 24
        set(v) { field = v.coerceIn(1, 24); invalidate() }
    var onSeek: ((Long) -> Unit)? = null

    private var dragging = false
    private var dragTime = 0L
    private val d = resources.displayMetrics.density
    private val bg = Paint().apply { color = Color.rgb(40, 40, 40) }
    private val rec = Paint().apply { color = Color.rgb(40, 180, 90) }
    private val cur = Paint().apply { color = Color.rgb(255, 60, 60); strokeWidth = 2 * d }
    private val tick = Paint().apply { color = Color.argb(160, 255, 255, 255); strokeWidth = 1 * d }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 10 * d; textAlign = Paint.Align.CENTER }
    private val bubble = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 14 * d; textAlign = Paint.Align.CENTER; isFakeBoldText = true }

    init { textDirection = TEXT_DIRECTION_LTR; layoutDirection = LAYOUT_DIRECTION_LTR }

    /** first visible time: the window follows the cursor when zoomed in */
    private fun windowStart(): Long {
        val span = spanHours * 3600_000L
        if (spanHours >= 24) return dayStart
        if (dragging && fixedStart >= 0) return fixedStart
        val center = if (dragging) dragTime else if (cursor > 0) cursor else dayStart + 12 * 3600_000L
        return (center - span / 2).coerceIn(dayStart, dayStart + 24 * 3600_000L - span)
    }

    private fun xOf(t: Long): Float = ((t - windowStart()).toFloat() / (spanHours * 3600_000L)) * width
    private fun timeAt(x: Float): Long =
        (windowStart() + (x / width).coerceIn(0f, 1f) * spanHours * 3600_000L).toLong()

    override fun onDraw(canvas: Canvas) {
        val barTop = height * 0.45f
        val barBottom = height * 0.85f
        canvas.drawRect(0f, barTop, width.toFloat(), barBottom, bg)
        for (s in segments) {
            val a = xOf(s.start).coerceIn(0f, width.toFloat())
            val b = xOf(s.end).coerceIn(0f, width.toFloat())
            if (b > a) canvas.drawRect(a, barTop, maxOf(b, a + d), barBottom, rec)
        }
        val ws = windowStart()
        val step = when { spanHours >= 12 -> 3; spanHours >= 6 -> 1; else -> 0 }
        if (step > 0) {
            var h = 0
            while (h <= 24) {
                val t = dayStart + h * 3600_000L
                if (t >= ws && t <= ws + spanHours * 3600_000L) {
                    val x = xOf(t)
                    canvas.drawLine(x, barTop - 4 * d, x, barTop, tick)
                    canvas.drawText(String.format(Locale.US, "%02d", h % 24), x.coerceIn(8 * d, width - 8 * d), barTop - 6 * d, text)
                }
                h += step
            }
        } else {
            // zoomed in: a mark every 10 minutes
            var t = ws - ws % 600_000L
            while (t <= ws + spanHours * 3600_000L) {
                val x = xOf(t)
                canvas.drawLine(x, barTop - 4 * d, x, barTop, tick)
                canvas.drawText(hm(t), x.coerceIn(14 * d, width - 14 * d), barTop - 6 * d, text)
                t += if (spanHours <= 2) 600_000L else 1_800_000L
            }
        }
        val c = if (dragging) dragTime else cursor
        if (c > 0) {
            val x = xOf(c)
            canvas.drawLine(x, barTop - 2 * d, x, height.toFloat(), cur)
            if (dragging) canvas.drawText(hms(c), x.coerceIn(30 * d, width - 30 * d), 14 * d, bubble)
        }
    }

    private fun hm(t: Long) = java.text.SimpleDateFormat("HH:mm", Locale.US).format(java.util.Date(t))
    private fun hms(t: Long) = java.text.SimpleDateFormat("HH:mm:ss", Locale.US).format(java.util.Date(t))

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                fixedStart = -1L
                fixedStart = windowStart() // the window must not move under the finger
                dragTime = timeAt(e.x); dragging = true
                parent?.requestDisallowInterceptTouchEvent(true); invalidate()
            }
            MotionEvent.ACTION_MOVE -> { dragTime = timeAt(e.x); invalidate() }
            MotionEvent.ACTION_UP -> {
                dragging = false
                cursor = dragTime
                onSeek?.invoke(dragTime)
                invalidate()
            }
            MotionEvent.ACTION_CANCEL -> { dragging = false; invalidate() }
        }
        return true
    }

    private var fixedStart = -1L
}
