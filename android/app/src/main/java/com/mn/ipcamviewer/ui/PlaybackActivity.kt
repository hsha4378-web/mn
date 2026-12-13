package com.mn.ipcamviewer.ui

import android.app.DatePickerDialog
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.mn.ipcamviewer.R
import com.mn.ipcamviewer.data.Camera
import com.mn.ipcamviewer.data.CameraStore
import com.mn.ipcamviewer.net.Endpoint
import com.mn.ipcamviewer.net.Playback
import com.mn.ipcamviewer.player.CameraView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** Recordings of the DVR / NVR: pick a day, see what was recorded on a timeline, play from any time. */
class PlaybackActivity : AppCompatActivity(), CameraView.Listener {
    companion object { const val EXTRA_ID = "camera_id" }

    private lateinit var cam: Camera
    private lateinit var view: CameraView
    private lateinit var timeline: TimelineView
    private lateinit var dateBtn: Button
    private lateinit var timeText: TextView
    private lateinit var status: TextView
    private val handler = Handler(Looper.getMainLooper())
    private var day = Playback.dayStart(System.currentTimeMillis())
    /** time the stream was asked to start at, and when it started playing */
    private var startAt = 0L
    private var liveSince = 0L
    private var paused = false

    private val tick = object : Runnable {
        override fun run() {
            if (liveSince > 0 && !paused) {
                val t = startAt + (System.currentTimeMillis() - liveSince)
                timeline.cursor = t
                timeText.text = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date(t))
            }
            handler.postDelayed(this, 500)
        }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        cam = CameraStore.get(this).get(intent.getStringExtra(EXTRA_ID))?.copy() ?: run { finish(); return }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(Color.BLACK); fitsSystemWindows = true }
        val top = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(dp(4), dp(4), dp(4), dp(4)) }
        top.addView(ImageButton(this).apply {
            setImageResource(R.drawable.ic_back); setBackgroundColor(Color.TRANSPARENT)
            contentDescription = getString(R.string.back); setOnClickListener { finish() }
        }, LinearLayout.LayoutParams(dp(48), dp(48)))
        top.addView(TextView(this).apply {
            text = getString(R.string.playback_title, cam.name); setTextColor(Color.WHITE); textSize = 16f; setPadding(dp(8), 0, dp(8), 0)
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        dateBtn = Button(this).apply { setOnClickListener { pickDay() } }
        top.addView(dateBtn)
        root.addView(top)

        view = CameraView(this).apply { bind(cam.copy(url = "")); zoomEnabled = true; showOverlay = false; listener = this@PlaybackActivity }
        root.addView(FrameLayout(this).apply { addView(view, FrameLayout.LayoutParams(-1, -1)) },
            LinearLayout.LayoutParams(-1, 0, 1f))

        val controls = LinearLayout(this).apply { gravity = Gravity.CENTER; setPadding(dp(4), dp(4), dp(4), 0); layoutDirection = LinearLayout.LAYOUT_DIRECTION_LTR }
        fun btn(label: String, desc: Int, f: () -> Unit) = Button(this).apply {
            text = label; contentDescription = getString(desc); minWidth = 0; minimumWidth = 0
            setOnClickListener { f() }
        }.also { controls.addView(it, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)) }
        btn("−5m", R.string.back_5_min) { seek(current() - 5 * 60_000L) }
        btn("−30s", R.string.back_30_s) { seek(current() - 30_000L) }
        val pause = btn("❚❚", R.string.pause) {}
        pause.setOnClickListener {
            if (paused) { paused = false; pause.text = "❚❚"; seek(startAt) }
            else { paused = true; pause.text = "▶"; startAt = current(); liveSince = 0; view.stop() }
        }
        btn("+30s", R.string.forward_30_s) { seek(current() + 30_000L) }
        btn("+5m", R.string.forward_5_min) { seek(current() + 5 * 60_000L) }
        root.addView(controls)

        val zoomRow = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(dp(8), 0, dp(8), 0); layoutDirection = LinearLayout.LAYOUT_DIRECTION_LTR }
        timeText = TextView(this).apply { setTextColor(Color.WHITE); textSize = 15f; textDirection = TextView.TEXT_DIRECTION_LTR }
        zoomRow.addView(timeText, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        zoomRow.addView(Button(this).apply { text = "−"; contentDescription = getString(R.string.zoom_out); setOnClickListener { zoom(false) } })
        zoomRow.addView(Button(this).apply { text = "+"; contentDescription = getString(R.string.zoom_in); setOnClickListener { zoom(true) } })
        root.addView(zoomRow)

        timeline = TimelineView(this).apply { onSeek = { t -> paused = false; seek(t) } }
        root.addView(timeline, LinearLayout.LayoutParams(-1, dp(72)))
        status = TextView(this).apply { setTextColor(Color.LTGRAY); textSize = 12f; setPadding(dp(12), dp(2), dp(12), dp(8)) }
        root.addView(status)
        setContentView(root)

        if (Playback.kindOf(cam) == Playback.Kind.NONE) {
            status.text = getString(R.string.playback_not_supported)
            dateBtn.isEnabled = false
            return
        }
        loadDay(day, play = true)
    }

    private val spans = intArrayOf(24, 6, 2, 1)
    private fun zoom(inward: Boolean) {
        val i = spans.indexOf(timeline.spanHours).coerceAtLeast(0)
        timeline.spanHours = spans[(if (inward) i + 1 else i - 1).coerceIn(0, spans.size - 1)]
    }

    private fun current(): Long =
        if (liveSince > 0 && !paused) startAt + (System.currentTimeMillis() - liveSince) else startAt

    private fun pickDay() {
        val c = Calendar.getInstance().apply { timeInMillis = day }
        DatePickerDialog(this, { _, y, m, d ->
            val t = Calendar.getInstance().apply { set(y, m, d, 0, 0, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis
            loadDay(t, play = true)
        }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).apply {
            datePicker.maxDate = System.currentTimeMillis()
        }.show()
    }

    private fun loadDay(d: Long, play: Boolean) {
        day = d
        dateBtn.text = android.text.format.DateFormat.getMediumDateFormat(this).format(Date(d))
        timeline.dayStart = d
        timeline.segments = emptyList()
        status.text = getString(R.string.playback_searching)
        val c = cam
        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                if (Endpoint.stale(c)) Endpoint.refresh(c)
                runCatching { Playback.search(Endpoint.effective(c), d) }
            }
            if (day != d) return@launch
            result.onSuccess { segs ->
                timeline.segments = segs
                status.text = if (segs.isEmpty()) getString(R.string.playback_nothing) else getString(R.string.playback_found, segs.size)
                if (play) {
                    // start at the beginning of the last recorded hour of the day (today: one minute ago)
                    val now = System.currentTimeMillis()
                    val t = when {
                        segs.isEmpty() -> if (d == Playback.dayStart(now)) now - 120_000L else d + 12 * 3600_000L
                        d == Playback.dayStart(now) -> minOf(segs.last().end, now) - 120_000L
                        else -> maxOf(segs.last().start, segs.last().end - 3600_000L)
                    }
                    seek(t)
                }
            }.onFailure { e ->
                status.text = getString(R.string.playback_search_failed, e.message ?: "")
                if (play) seek(if (d == Playback.dayStart(System.currentTimeMillis())) System.currentTimeMillis() - 120_000L else d + 12 * 3600_000L)
            }
        }
    }

    private fun seek(t: Long) {
        val tt = t.coerceIn(day, minOf(day + 24 * 3600_000L - 60_000L, System.currentTimeMillis() - 10_000L))
        startAt = tt
        liveSince = 0
        paused = false
        timeline.cursor = tt
        timeText.text = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date(tt))
        val url = Playback.url(cam, tt)
        view.stop()
        view.bind(cam.copy(url = url, subUrl = "", aiEnabled = false, motionEnabled = false, recordOnMotion = false, name = cam.name))
        view.start()
    }

    override fun onStart() { super.onStart(); handler.post(tick); if (startAt > 0 && !paused) seek(current()) }
    override fun onStop() { super.onStop(); handler.removeCallbacks(tick); if (::view.isInitialized) { startAt = current(); liveSince = 0; view.stop() } }
    override fun onDestroy() { if (::view.isInitialized) view.release(); super.onDestroy() }

    override fun onStateChanged(view: CameraView) {
        if (view.status == CameraView.Status.LIVE && liveSince == 0L) liveSince = System.currentTimeMillis()
        // a reconnect plays the same address again, i.e. from [startAt] again
        if (view.status != CameraView.Status.LIVE && liveSince > 0L) liveSince = 0
        if (view.status == CameraView.Status.ERROR) status.text = view.errorText
    }
}
