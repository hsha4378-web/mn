package com.mn.ipcamviewer.ui

import android.content.Context
import android.util.AttributeSet
import android.view.View
import android.view.ViewGroup
import kotlin.math.ceil
import kotlin.math.sqrt

/** Lays out camera tiles in a grid of 16:9 cells. columns = 0 means automatic. */
class GridContainer @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : ViewGroup(context, attrs) {
    var columns = 0
        set(v) { field = v; requestLayout() }
    private val gap = (2 * resources.displayMetrics.density).toInt()

    private fun cols(): Int {
        val n = visibleChildren().size
        if (n <= 1) return 1
        if (columns > 0) return columns
        val landscape = resources.displayMetrics.widthPixels > resources.displayMetrics.heightPixels
        return if (landscape) ceil(sqrt(n.toDouble())).toInt().coerceAtLeast(2) else if (n <= 3) 1 else 2
    }

    private fun visibleChildren() = (0 until childCount).map { getChildAt(it) }.filter { it.visibility != View.GONE }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val kids = visibleChildren()
        val c = cols()
        val cellW = (w - paddingLeft - paddingRight - gap * (c - 1)) / c
        val cellH = cellW * 9 / 16
        kids.forEach {
            it.measure(MeasureSpec.makeMeasureSpec(cellW, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(cellH, MeasureSpec.EXACTLY))
        }
        val rows = if (kids.isEmpty()) 0 else (kids.size + c - 1) / c
        setMeasuredDimension(w, paddingTop + paddingBottom + rows * cellH + (rows - 1).coerceAtLeast(0) * gap)
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val c = cols()
        val rtl = layoutDirection == LAYOUT_DIRECTION_RTL
        visibleChildren().forEachIndexed { i, v ->
            val col = i % c
            val row = i / c
            val x0 = paddingLeft + col * (v.measuredWidth + gap)
            val x = if (rtl) (r - l) - paddingRight - (x0 - paddingLeft) - v.measuredWidth else x0
            val y = paddingTop + row * (v.measuredHeight + gap)
            v.layout(x, y, x + v.measuredWidth, y + v.measuredHeight)
        }
    }
}
