package com.mn.ipcamviewer.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.mn.ipcamviewer.R
import com.mn.ipcamviewer.ai.AiEvent
import com.mn.ipcamviewer.ai.AiEventStore
import com.mn.ipcamviewer.ai.Kind
import com.mn.ipcamviewer.ai.PlateLists
import com.mn.ipcamviewer.ai.PlateList
import com.mn.ipcamviewer.ai.PlateMatch
import com.mn.ipcamviewer.net.Playback
import java.util.Calendar
import java.util.Locale

/** How many people and vehicles were seen: per hour (one day) or per day (7 / 30 days), per camera. */
class StatsActivity : AppCompatActivity() {
    private var cameraId = ""
    private var days = 1
    private lateinit var camBtn: Button
    private lateinit var rangeBtn: Button
    private lateinit var totals: TextView
    private lateinit var chart: BarChart
    private lateinit var top: TextView

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setTitle(R.string.stats)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), dp(8), dp(12), dp(16)) }
        val row = LinearLayout(this)
        camBtn = com.google.android.material.button.MaterialButton(this).apply { setOnClickListener { chooseCamera() } }
        rangeBtn = com.google.android.material.button.MaterialButton(this).apply { setOnClickListener { chooseRange() } }
        row.addView(camBtn, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8) })
        row.addView(rangeBtn, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        box.addView(row)
        totals = TextView(this).apply { textSize = 16f; setPadding(0, dp(8), 0, dp(8)) }
        box.addView(totals)
        box.addView(TextView(this).apply {
            text = getString(R.string.stats_legend); textSize = 12f
        })
        chart = BarChart(this)
        box.addView(chart, LinearLayout.LayoutParams(-1, dp(220)))
        top = TextView(this).apply { textSize = 14f; setPadding(0, dp(12), 0, 0); textDirection = View.TEXT_DIRECTION_LOCALE }
        box.addView(top)
        box.addView(TextView(this).apply { text = getString(R.string.stats_note); textSize = 11f; setPadding(0, dp(12), 0, 0) })
        setContentView(ScrollView(this).apply { addView(box) })
        refresh()
    }

    override fun onSupportNavigateUp(): Boolean { finish(); return true }

    private fun chooseCamera() {
        val cams = com.mn.ipcamviewer.data.CameraStore.get(this).cameras
        val names = listOf(getString(R.string.all_cameras)) + cams.map { it.name }
        MaterialAlertDialogBuilder(this).setItems(names.toTypedArray()) { _, i ->
            cameraId = if (i == 0) "" else cams[i - 1].id
            refresh()
        }.show()
    }

    private fun chooseRange() {
        val opts = intArrayOf(1, 7, 30)
        MaterialAlertDialogBuilder(this).setItems(opts.map { rangeName(it) }.toTypedArray()) { _, i -> days = opts[i]; refresh() }.show()
    }

    private fun rangeName(d: Int) = when (d) { 1 -> getString(R.string.today); else -> getString(R.string.last_days, d) }

    private fun refresh() {
        val cams = com.mn.ipcamviewer.data.CameraStore.get(this).cameras
        camBtn.text = cams.firstOrNull { it.id == cameraId }?.name ?: getString(R.string.all_cameras)
        rangeBtn.text = rangeName(days)
        val today = Playback.dayStart(System.currentTimeMillis())
        val from = today - (days - 1) * 24 * 3600_000L
        val events = AiEventStore.get(this).all().filter { it.time >= from && (cameraId.isEmpty() || it.cameraId == cameraId) }
        val s = compute(events, from, days)
        totals.text = getString(R.string.stats_totals, s.people, s.vehicles, s.plates)
        chart.labels = s.labels
        chart.a = s.peopleBins
        chart.b = s.vehicleBins
        chart.invalidate()
        top.text = if (s.topPlates.isEmpty()) "" else buildString {
            append(getString(R.string.stats_top_plates)).append('\n')
            for ((p, n) in s.topPlates) {
                val pl = PlateLists.get(this@StatsActivity); val l = PlateMatch.find(p, pl.get(PlateList.BLACK), pl.get(PlateList.WHITE))
                val mark = when (l) { PlateList.BLACK -> " ⛔"; PlateList.WHITE -> " ✓"; else -> "" }
                append(EventsActivity.ltr(p)).append(" — ").append(getString(R.string.times_seen, n)).append(mark).append('\n')
            }
        }
    }

    class Stats(
        val people: Int, val vehicles: Int, val plates: Int,
        val labels: List<String>, val peopleBins: IntArray, val vehicleBins: IntArray, val topPlates: List<Pair<String, Int>>,
    )

    companion object {
        /** one bar per hour for a single day, else one per day */
        fun compute(events: List<AiEvent>, from: Long, days: Int): Stats {
            val n = if (days == 1) 24 else days
            val pb = IntArray(n)
            val vb = IntArray(n)
            val cal = Calendar.getInstance()
            for (e in events) {
                val i = if (days == 1) { cal.timeInMillis = e.time; cal.get(Calendar.HOUR_OF_DAY) }
                else ((Playback.dayStart(e.time) - from) / (24 * 3600_000L)).toInt()
                if (i !in 0 until n) continue
                if (e.kind == Kind.PERSON) pb[i]++ else vb[i]++
            }
            val labels = (0 until n).map { i ->
                if (days == 1) String.format(Locale.US, "%02d", i)
                else { cal.timeInMillis = from + i * 24 * 3600_000L + 12 * 3600_000L; String.format(Locale.US, "%d/%d", cal.get(Calendar.DAY_OF_MONTH), cal.get(Calendar.MONTH) + 1) }
            }
            val plates = events.filter { it.plate.isNotEmpty() }.groupingBy { PlateMatch.key(it.plate) }.eachCount()
            val names = events.filter { it.plate.isNotEmpty() }.associate { PlateMatch.key(it.plate) to it.plate }
            val topPlates: List<Pair<String,Int>> = plates.entries.sortedByDescending { (_, cnt) -> cnt }.take(10).map { (k2, cnt) -> (names[k2] ?: k2) to cnt }
            return Stats(pb.sum(), vb.sum(), plates.size, labels, pb, vb, topPlates)
        }
    }

    /** two bars per slot: people (yellow) and vehicles (blue) */
    class BarChart(context: Context) : View(context) {
        var labels: List<String> = emptyList()
        var a = IntArray(0)
        var b = IntArray(0)
        private val d = resources.displayMetrics.density
        private val pa = Paint().apply { color = Color.rgb(240, 180, 0) }
        private val pb = Paint().apply { color = Color.rgb(0, 200, 240) }
        private val axis = Paint().apply { color = Color.GRAY; strokeWidth = d }
        private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.GRAY; textSize = 9 * d; textAlign = Paint.Align.CENTER }
        private val num = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.GRAY; textSize = 10 * d }

        init { layoutDirection = LAYOUT_DIRECTION_LTR }

        override fun onDraw(c: Canvas) {
            val n = a.size
            if (n == 0) return
            val bottom = height - 14 * d
            val top = 14 * d
            val max = maxOf(1, (0 until n).maxOf { maxOf(a[it], b[it]) })
            c.drawText(max.toString(), 0f, top - 2 * d, num)
            c.drawLine(0f, bottom, width.toFloat(), bottom, axis)
            val slot = width.toFloat() / n
            val bw = slot * 0.4f
            val every = if (n > 12) (n + 11) / 12 else 1
            for (i in 0 until n) {
                val x = i * slot + slot * 0.1f
                val ha = (bottom - top) * a[i] / max
                val hb = (bottom - top) * b[i] / max
                if (a[i] > 0) c.drawRect(x, bottom - ha, x + bw, bottom, pa)
                if (b[i] > 0) c.drawRect(x + bw, bottom - hb, x + 2 * bw, bottom, pb)
                if (i % every == 0 && i < labels.size) c.drawText(labels[i], i * slot + slot / 2, height - 2 * d, text)
            }
        }
    }
}
