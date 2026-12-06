package com.mn.ipcamviewer.ui

import android.annotation.SuppressLint
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.ImageButton
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import com.mn.ipcamviewer.R
import com.mn.ipcamviewer.data.CameraStore
import com.mn.ipcamviewer.net.OnvifClient
import com.mn.ipcamviewer.player.CameraView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** One camera, full screen: pinch zoom, snapshot, record, sound, motion, PTZ. */
class PlayerActivity : AppCompatActivity(), CameraView.Listener {
    companion object { const val EXTRA_ID = "camera_id" }

    private lateinit var view: CameraView
    private lateinit var topBar: View
    private lateinit var bottomBar: View
    private lateinit var ptzPanel: GridLayout
    private lateinit var btnRecord: ImageButton
    private lateinit var btnSound: ImageButton
    private lateinit var btnMotion: ImageButton
    private val handler = Handler(Looper.getMainLooper())
    private val hideControls = Runnable { setControlsVisible(false) }
    private var onvif: OnvifClient? = null
    private val ptzLock = Mutex()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val cam = CameraStore.get(this).get(intent.getStringExtra(EXTRA_ID)) ?: run { finish(); return }
        setContentView(R.layout.activity_player)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }

        view = CameraView(this).apply {
            bind(cam.copy())
            zoomEnabled = true
            listener = this@PlayerActivity
            showOverlay = CameraStore.get(context).showOverlay
            setOnClickListener { toggleControls() }
        }
        findViewById<FrameLayout>(R.id.videoHost).addView(view, FrameLayout.LayoutParams(-1, -1))
        topBar = findViewById(R.id.topBar)
        bottomBar = findViewById(R.id.bottomBar)
        // keep the buttons out of the camera cutout / gesture areas so they can be tapped
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.root)) { _, insets ->
            val i = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            val pad = (4 * resources.displayMetrics.density).toInt()
            topBar.setPadding(i.left + pad, i.top + pad, i.right + pad, pad)
            bottomBar.setPadding(i.left + pad, pad, i.right + pad, i.bottom + pad)
            ptzPanel.translationX = -i.right.toFloat()
            insets
        }
        ptzPanel = findViewById(R.id.ptzPanel)
        findViewById<TextView>(R.id.title).text = cam.name
        findViewById<View>(R.id.back).setOnClickListener { finish() }
        findViewById<View>(R.id.btnSnapshot).setOnClickListener { view.takeSnapshot(); bump() }
        btnRecord = findViewById(R.id.btnRecord)
        btnRecord.setOnClickListener {
            if (view.recording) view.stopRecording()
            else if (!view.startRecording()) toast(getString(R.string.record_not_supported))
            bump()
        }
        btnSound = findViewById(R.id.btnSound)
        btnSound.setOnClickListener { view.muted = !view.muted; refreshButtons(); bump() }
        btnMotion = findViewById(R.id.btnMotion)
        btnMotion.setOnClickListener {
            view.camera.motionEnabled = !view.camera.motionEnabled
            CameraStore.get(this).let { s -> s.get(cam.id)?.motionEnabled = view.camera.motionEnabled; s.save() }
            toast(getString(if (view.camera.motionEnabled) R.string.motion_on else R.string.motion_off))
            refreshButtons(); bump()
        }
        findViewById<View>(R.id.btnPtz).setOnClickListener {
            if (view.camera.ptzProfile.isEmpty()) toast(getString(R.string.no_ptz))
            else ptzPanel.visibility = if (ptzPanel.visibility == View.VISIBLE) View.GONE else View.VISIBLE
            bump()
        }
        findViewById<View>(R.id.btnZoom).setOnClickListener { view.resetZoom(); bump() }
        buildPtzPanel()
        refreshButtons()
        bump()
    }

    override fun onStart() { super.onStart(); view.start() }
    override fun onStop() { super.onStop(); view.stop() }
    override fun onDestroy() { if (::view.isInitialized) view.release(); super.onDestroy() }

    private fun refreshButtons() {
        btnRecord.setImageResource(if (view.recording) R.drawable.ic_stop else R.drawable.ic_record)
        btnRecord.setColorFilter(if (view.recording) 0xFFFF5050.toInt() else 0xFFFFFFFF.toInt())
        btnSound.setImageResource(if (view.muted) R.drawable.ic_volume_off else R.drawable.ic_volume_on)
        btnMotion.alpha = if (view.camera.motionEnabled) 1f else 0.45f
    }

    private fun setControlsVisible(v: Boolean) {
        val vis = if (v) View.VISIBLE else View.GONE
        topBar.visibility = vis
        bottomBar.visibility = vis
    }

    private fun toggleControls() {
        if (bottomBar.visibility == View.VISIBLE) setControlsVisible(false) else bump()
    }

    /** show controls and hide them again after 5 s */
    private fun bump() {
        setControlsVisible(true)
        handler.removeCallbacks(hideControls)
        if (!view.recording) handler.postDelayed(hideControls, 5000)
    }

    // ---------------------------------------------------------------- PTZ (ONVIF continuous move)
    @SuppressLint("ClickableViewAccessibility")
    private fun buildPtzPanel() {
        val dirs = listOf(
            "↖" to floatArrayOf(-1f, 1f, 0f), "↑" to floatArrayOf(0f, 1f, 0f), "↗" to floatArrayOf(1f, 1f, 0f),
            "←" to floatArrayOf(-1f, 0f, 0f), "⌂" to null, "→" to floatArrayOf(1f, 0f, 0f),
            "↙" to floatArrayOf(-1f, -1f, 0f), "↓" to floatArrayOf(0f, -1f, 0f), "↘" to floatArrayOf(1f, -1f, 0f),
            "−" to floatArrayOf(0f, 0f, -1f), "" to null, "+" to floatArrayOf(0f, 0f, 1f),
        )
        val size = (56 * resources.displayMetrics.density).toInt()
        for ((label, vec) in dirs) {
            val b = Button(this).apply {
                text = label
                textSize = 20f
                minWidth = 0; minHeight = 0
                visibility = if (label.isEmpty()) View.INVISIBLE else View.VISIBLE
            }
            if (label == "⌂") b.setOnClickListener { ptz { c, t -> c.gotoHome(t) } }
            else if (vec != null) b.setOnTouchListener { _, e ->
                when (e.actionMasked) {
                    MotionEvent.ACTION_DOWN -> ptz { c, t -> c.continuousMove(t, vec[0] * 0.5f, vec[1] * 0.5f, vec[2] * 0.5f) }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> ptz { c, t -> c.stop(t) }
                }
                bump()
                false
            }
            ptzPanel.addView(b, GridLayout.LayoutParams().apply { width = size; height = size })
        }
    }

    private fun ptz(action: (OnvifClient, String) -> Unit) {
        val cam = view.camera
        lifecycleScope.launch(Dispatchers.IO) {
            ptzLock.withLock { // keep move/stop in order
                try {
                    val c = onvif ?: OnvifClient(cam.host, cam.onvifPort, cam.username, cam.password, cam.onvifXaddr)
                        .also { it.connect(); onvif = it }
                    action(c, cam.ptzProfile)
                } catch (e: Exception) {
                    launch(Dispatchers.Main) { toast("PTZ: ${e.message}") }
                }
            }
        }
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()

    override fun onStateChanged(view: CameraView) {
        refreshButtons()
        if (view.recording) handler.removeCallbacks(hideControls)
    }

    override fun onMessage(view: CameraView, text: String) = toast(text)
    override fun onMotion(view: CameraView) {}
}
