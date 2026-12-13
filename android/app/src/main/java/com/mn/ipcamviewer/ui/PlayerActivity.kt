package com.mn.ipcamviewer.ui

import android.annotation.SuppressLint
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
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
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.mn.ipcamviewer.data.CameraStore
import com.mn.ipcamviewer.net.OnvifClient
import com.mn.ipcamviewer.net.OnvifProfile
import com.mn.ipcamviewer.net.RtspProbe
import com.mn.ipcamviewer.player.CameraView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** One camera, full screen: pinch zoom, snapshot, record, sound, motion, PTZ. */
class PlayerActivity : AppCompatActivity(), CameraView.Listener {
    companion object { const val EXTRA_ID = "camera_id" }

    private lateinit var view: CameraView
    private lateinit var topBar: View
    private lateinit var bottomBar: View
    private lateinit var ptzPanel: View
    private lateinit var btnPin: ImageButton
    private lateinit var btnPtz: ImageButton
    private lateinit var btnAi: ImageButton
    private var sdpProbed = false
    private lateinit var ptzTouch: PtzTouchView
    private lateinit var streamInfo: TextView
    private var insetTop = 0
    private val infoTick = object : Runnable {
        override fun run() { updateStreamInfo(); handler.postDelayed(this, 1000) }
    }
    private lateinit var btnRecord: ImageButton
    private lateinit var btnSound: ImageButton
    private lateinit var btnMotion: ImageButton
    private val handler = Handler(Looper.getMainLooper())
    private val hideControls = Runnable { setControlsVisible(false) }
    private var onvif: OnvifClient? = null
    private val ptzLock = Mutex()
    /** wanted PTZ speed (pan, tilt, zoom), rounded so tiny finger moves don't flood the camera */
    private data class PtzSpeed(val x: Float, val y: Float, val z: Float)
    private val ptzTarget = MutableStateFlow(PtzSpeed(0f, 0f, 0f))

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
            showOverlay = false // replaced by the small line at the top (streamInfo)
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
            insetTop = i.top
            placeStreamInfo()
            insets
        }
        ptzPanel = findViewById(R.id.ptzPanel)
        ptzTouch = findViewById(R.id.ptzTouch)
        streamInfo = findViewById(R.id.streamInfo)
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
        btnPtz = findViewById(R.id.btnPtz)
        btnPtz.setOnClickListener {
            if (view.camera.ptzProfile.isEmpty()) toast(getString(R.string.no_ptz))
            else {
                val on = ptzTouch.visibility != View.VISIBLE
                ptzTouch.visibility = if (on) View.VISIBLE else View.GONE
                ptzPanel.visibility = ptzTouch.visibility
                if (on) toast(getString(R.string.ptz_hint))
                refreshButtons()
            }
            bump()
        }
        findViewById<View>(R.id.btnZoom).setOnClickListener { view.resetZoom(); bump() }
        findViewById<View>(R.id.btnInfo).setOnClickListener { showStreamInfo() }
        findViewById<View>(R.id.btnEvents).setOnClickListener {
            startActivity(android.content.Intent(this, EventsActivity::class.java))
        }
        btnAi = findViewById(R.id.btnAi)
        btnAi.setOnClickListener {
            val on = !view.camera.aiEnabled
            view.camera.aiEnabled = on
            CameraStore.get(this).let { st -> st.get(cam.id)?.aiEnabled = on; st.save() }
            toast(getString(if (on) R.string.ai_on else R.string.ai_off))
            refreshButtons(); bump()
        }
        btnPin = findViewById(R.id.btnPin)
        btnPin.setOnClickListener {
            val store = CameraStore.get(this)
            val on = store.startupCameraId != cam.id
            store.startupCameraId = if (on) cam.id else ""
            toast(if (on) getString(R.string.startup_set, cam.name) else getString(R.string.startup_cleared))
            refreshButtons(); bump()
        }
        findViewById<View>(R.id.btnPlayback).setOnClickListener {
            startActivity(android.content.Intent(this, PlaybackActivity::class.java).putExtra(PlaybackActivity.EXTRA_ID, cam.id))
        }
        btnTalk = findViewById(R.id.btnTalk)
        btnTalk.setOnClickListener { toggleTalk(); bump() }
        findViewById<View>(R.id.btnMore).setOnClickListener { showMore(it) }
        buildPtzPanel()
        refreshButtons()
        bump()
    }

    // ---------------------------------------------------------------- more: AI areas, alerts
    private fun showMore(anchor: View) {
        val cam = view.camera
        android.widget.PopupMenu(this, anchor).apply {
            menu.add(0, 1, 0, R.string.ai_zones)
            menu.add(0, 2, 0, R.string.alerts_for_camera).also { it.isCheckable = true; it.isChecked = cam.monitor }
            menu.add(0, 3, 0, R.string.diagnostics)
            setOnMenuItemClickListener { item ->
                when (item.itemId) {
                    1 -> editZones()
                    2 -> {
                        val on = !cam.monitor
                        cam.monitor = on
                        CameraStore.get(this@PlayerActivity).let { st -> st.get(cam.id)?.monitor = on; st.save() }
                        if (on && !com.mn.ipcamviewer.alert.Alerts.anyOn(this@PlayerActivity)) toast(getString(R.string.alerts_turn_on_hint))
                        else toast(getString(if (on) R.string.alerts_camera_on else R.string.alerts_camera_off))
                        com.mn.ipcamviewer.service.MonitorService.sync(this@PlayerActivity)
                    }
                    3 -> DiagnosticsDialog.show(this@PlayerActivity, view)
                }
                true
            }
            show()
        }
        bump()
    }

    private var zoneOverlay: View? = null

    private fun editZones() {
        if (zoneOverlay != null) return
        view.resetZoom()
        setControlsVisible(false)
        handler.removeCallbacks(hideControls)
        val host = findViewById<FrameLayout>(R.id.videoHost)
        val ed = ZoneEditView(this, view.videoWidth, view.videoHeight)
        ed.zones += com.mn.ipcamviewer.ai.Zones.parse(view.camera.zones)
        val d = resources.displayMetrics.density
        val box = FrameLayout(this)
        box.addView(ed, FrameLayout.LayoutParams(-1, -1))
        val bar = android.widget.LinearLayout(this).apply {
            setBackgroundColor(0xAA000000.toInt())
            gravity = android.view.Gravity.CENTER_VERTICAL
            setPadding((8 * d).toInt(), (4 * d).toInt(), (8 * d).toInt(), (4 * d).toInt())
        }
        bar.addView(TextView(this).apply {
            text = getString(R.string.ai_zones_hint); setTextColor(0xFFFFFFFF.toInt()); textSize = 13f
        }, android.widget.LinearLayout.LayoutParams(0, -2, 1f))
        fun b(t: Int, f: () -> Unit) = bar.addView(android.widget.Button(this).apply { setText(t); setOnClickListener { f() } })
        fun close() { host.removeView(box); zoneOverlay = null; bump() }
        b(R.string.clear) { ed.zones.clear(); ed.invalidate() }
        b(R.string.cancel) { close() }
        b(R.string.save) {
            val z = com.mn.ipcamviewer.ai.Zones.format(ed.zones)
            view.camera.zones = z
            CameraStore.get(this).let { st -> st.get(view.camera.id)?.zones = z; st.save() }
            toast(getString(if (ed.zones.isEmpty()) R.string.ai_zones_none else R.string.ai_zones_saved, ed.zones.size))
            close()
        }
        val top = (insetTop + 4 * d).toInt()
        box.addView(bar, FrameLayout.LayoutParams(-1, -2, android.view.Gravity.TOP).apply { topMargin = top })
        host.addView(box, FrameLayout.LayoutParams(-1, -1))
        zoneOverlay = box
        if (!view.camera.aiEnabled) toast(getString(R.string.ai_zones_ai_off))
    }

    // ---------------------------------------------------------------- talk through the camera
    private lateinit var btnTalk: ImageButton
    private var talk: com.mn.ipcamviewer.net.TwoWayAudio? = null
    private var talkStarting = false
    private val micPermission = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) toggleTalk() else toast(getString(R.string.talk_no_mic))
    }

    private fun toggleTalk() {
        talk?.let { t ->
            talk = null
            lifecycleScope.launch(Dispatchers.IO) { t.stop() }
            refreshButtons()
            toast(getString(R.string.talk_stopped))
            return
        }
        if (talkStarting) return
        val t = com.mn.ipcamviewer.net.TwoWayAudio(view.camera)
        if (!t.supported()) { toast(getString(R.string.talk_not_supported)); return }
        if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            micPermission.launch(android.Manifest.permission.RECORD_AUDIO); return
        }
        talkStarting = true
        toast(getString(R.string.talk_connecting))
        lifecycleScope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { t.start() } }
            talkStarting = false
            r.onSuccess { talk = t; toast(getString(R.string.talk_on, t.codec)) }
                .onFailure { e -> toast(getString(R.string.talk_failed, e.message ?: e.javaClass.simpleName)) }
            refreshButtons()
        }
    }

    private fun stopTalk() {
        val t = talk ?: return
        talk = null
        Thread { t.stop() }.start()
    }

    override fun onStart() { super.onStart(); view.start(); handler.post(infoTick) }
    override fun onStop() { super.onStop(); handler.removeCallbacks(infoTick); view.stop(); stopTalk() }

    // leaving: close the stream right away (before the grid restarts), so a DVR never gets one stream too many
    override fun onPause() {
        super.onPause()
        if (isFinishing && ::view.isInitialized) { handler.removeCallbacks(infoTick); view.stop() }
    }
    override fun onDestroy() { if (::view.isInitialized) view.release(); super.onDestroy() }

    private fun refreshButtons() {
        btnRecord.setImageResource(if (view.recording) R.drawable.ic_stop else R.drawable.ic_record)
        btnRecord.setColorFilter(if (view.recording) 0xFFFF5050.toInt() else 0xFFDDE5F0.toInt())
        btnSound.setImageResource(if (view.muted) R.drawable.ic_volume_off else R.drawable.ic_volume_on)
        btnMotion.alpha = if (view.camera.motionEnabled) 1f else 0.45f
        btnPtz.alpha = if (ptzTouch.visibility == View.VISIBLE) 1f else 0.6f
        findViewById<View>(R.id.invertX).alpha = if (view.camera.ptzInvertX) 1f else 0.45f
        findViewById<View>(R.id.invertY).alpha = if (view.camera.ptzInvertY) 1f else 0.45f
        btnAi.alpha = if (view.camera.aiEnabled) 1f else 0.45f
        btnPin.alpha = if (CameraStore.get(this).startupCameraId == view.camera.id) 1f else 0.45f
        if (::btnTalk.isInitialized) btnTalk.setColorFilter(if (talk != null) 0xFFFF5050.toInt() else 0xFFDDE5F0.toInt())
    }

    private fun setControlsVisible(v: Boolean) {
        val vis = if (v) View.VISIBLE else View.GONE
        topBar.visibility = vis
        bottomBar.visibility = vis
        placeStreamInfo()
    }

    /** the info line sits just under the top bar when it is shown, else at the top edge */
    private fun placeStreamInfo() {
        streamInfo.post {
            streamInfo.translationY = (if (topBar.visibility == View.VISIBLE) topBar.height else insetTop).toFloat()
        }
    }

    private fun updateStreamInfo() {
        val v = view
        // the player could not tell the size: read it from the camera's stream description (SDP)
        if (v.videoWidth == 0 && v.fps > 0 && !sdpProbed) {
            sdpProbed = true
            val cam = v.camera
            lifecycleScope.launch(Dispatchers.IO) {
                val info = runCatching { RtspProbe.check(cam.url, cam.username, cam.password) }.getOrNull()
                if (info != null && info.width > 0) withContext(Dispatchers.Main) {
                    v.setStreamInfoFallback(info.width, info.height, info.codec)
                }
            }
        }
        val text = buildString {
            if (v.videoWidth > 0) append("${v.videoWidth}×${v.videoHeight}  ${"%.1f".format(java.util.Locale.US, v.videoWidth * v.videoHeight / 1e6)}MP")
            if (v.fps > 0) append("  ·  ${v.fps.roundToInt()} fps")
            if (v.codec.isNotEmpty()) append("  ·  ${v.codec}")
            if (v.bitrateKbps > 0) append("  ·  ${if (v.bitrateKbps >= 1000) "%.1f Mbps".format(java.util.Locale.US, v.bitrateKbps / 1000f) else "${v.bitrateKbps} kbps"}")
        }
        streamInfo.text = text
        streamInfo.visibility = if (text.isEmpty()) View.GONE else View.VISIBLE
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
        val cam = view.camera
        // drag anywhere on the video = pan/tilt, two fingers = optical zoom, tap = show/hide the bars
        ptzTouch.onMove = { x, y -> setPtz(x, y, 0f); handler.removeCallbacks(hideControls) }
        ptzTouch.onZoom = { z -> setPtz(0f, 0f, z * 0.5f) }
        ptzTouch.onRelease = { setPtz(0f, 0f, 0f) }
        ptzTouch.onTap = { toggleControls() }
        fun holdZoom(id: Int, dir: Float) = findViewById<View>(id).setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> setPtz(0f, 0f, dir)
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> setPtz(0f, 0f, 0f)
            }
            bump()
            false
        }
        holdZoom(R.id.ptzZoomIn, 0.5f)
        holdZoom(R.id.ptzZoomOut, -0.5f)
        findViewById<View>(R.id.ptzHome).setOnClickListener { ptz { c, t -> c.gotoHome(t) }; bump() }
        fun saveInvert() = CameraStore.get(this).let { st ->
            st.get(cam.id)?.let { c -> st.upsert(c.copy(ptzInvertX = cam.ptzInvertX, ptzInvertY = cam.ptzInvertY)) }
        }
        findViewById<View>(R.id.invertX).setOnClickListener {
            cam.ptzInvertX = !cam.ptzInvertX; saveInvert(); refreshButtons()
            toast(getString(R.string.invert_lr) + if (cam.ptzInvertX) " ✓" else " ✗"); bump()
        }
        findViewById<View>(R.id.invertY).setOnClickListener {
            cam.ptzInvertY = !cam.ptzInvertY; saveInvert(); refreshButtons()
            toast(getString(R.string.invert_ud) + if (cam.ptzInvertY) " ✓" else " ✗"); bump()
        }

        // one sender: always sends the newest speed, in order, never more than one request at a time
        lifecycleScope.launch(Dispatchers.IO) {
            var sent = PtzSpeed(0f, 0f, 0f)
            ptzTarget.collect { want ->
                if (want == sent) return@collect
                val stop = want.x == 0f && want.y == 0f && want.z == 0f
                runPtz { c, t -> if (stop) c.stop(t) else c.continuousMove(t, want.x, want.y, want.z) }
                sent = want
            }
        }
    }

    private fun setPtz(x: Float, y: Float, z: Float) {
        val cam = view.camera
        fun q(v: Float) = (v * 10).roundToInt() / 10f // 0.1 steps
        val px = q(if (cam.ptzInvertX) -x else x)
        val py = q(if (cam.ptzInvertY) -y else y)
        ptzTarget.value = PtzSpeed(if (abs(px) < 0.05f) 0f else px, if (abs(py) < 0.05f) 0f else py, z)
    }

    private fun ptz(action: (OnvifClient, String) -> Unit) {
        lifecycleScope.launch(Dispatchers.IO) { runPtz(action) }
    }

    private suspend fun runPtz(action: (OnvifClient, String) -> Unit) {
        val cam = view.camera
        ptzLock.withLock { // keep move/stop in order
            try {
                action(onvifClient(), cam.ptzProfile)
            } catch (e: Exception) {
                withContext(Dispatchers.Main) { toast("PTZ: ${e.message}") }
            }
        }
    }

    private fun onvifClient(): OnvifClient {
        val cam = com.mn.ipcamviewer.net.Endpoint.effective(view.camera)
        return onvif ?: OnvifClient(cam.host, cam.onvifPort, cam.username, cam.password, cam.onvifXaddr)
            .also { it.connect(); onvif = it }
    }

    // ---------------------------------------------------------------- stream quality
    private fun res(w: Int, h: Int) = if (w > 0) "${w}×$h (${"%.1f".format(java.util.Locale.US, w * h / 1e6)} MP)" else "?"

    private fun showStreamInfo() {
        handler.removeCallbacks(hideControls)
        val cam = view.camera
        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle(R.string.stream_info)
            .setMessage(getString(R.string.info_checking))
            .setNeutralButton(R.string.diagnostics) { _, _ -> DiagnosticsDialog.show(this, view) { bump() } }
            .setNegativeButton(R.string.cancel, null)
            .setOnDismissListener { bump() }
            .show()
        lifecycleScope.launch {
            val text = StringBuilder(getString(R.string.info_now, res(view.videoWidth, view.videoHeight)))
            var best: OnvifProfile? = null
            withContext(Dispatchers.IO) {
                runCatching { RtspProbe.check(cam.url, cam.username, cam.password) }.getOrNull()?.let {
                    if (it.width > 0) text.append("\nRTSP: ${it.resolution} ${it.codec}")
                }
                if (cam.host.isEmpty()) return@withContext
                try {
                    val c = onvifClient()
                    val profiles = c.sortedProfiles()
                    text.append("\n\n").append(getString(R.string.info_profiles))
                    profiles.forEach { p ->
                        text.append("\n• ${p.name}: ${res(p.width, p.height)} ${p.encoding} ${p.fps.roundToInt()}fps ${p.bitrate}kbps")
                    }
                    best = profiles.firstOrNull()
                    best?.let { p ->
                        runCatching { c.encoderOptions(p.encoderToken, p.token, p.encoding) }.getOrNull()?.best?.let { m ->
                            text.append("\n\n").append(getString(R.string.info_max, res(m.first, m.second)))
                        }
                    }
                } catch (e: Exception) {
                    text.append("\n\n").append(getString(R.string.info_no_onvif))
                }
            }
            if (!dialog.isShowing) return@launch
            val p = best
            if (p == null) { dialog.setMessage(text); return@launch }
            dialog.dismiss() // show again with the "maximum quality" button
            MaterialAlertDialogBuilder(this@PlayerActivity)
                .setTitle(R.string.stream_info)
                .setMessage(text)
                .setPositiveButton(R.string.set_max_quality) { _, _ -> setMaxQuality(p) }
                .setNeutralButton(R.string.diagnostics) { _, _ -> DiagnosticsDialog.show(this@PlayerActivity, view) { bump() } }
                .setNegativeButton(R.string.cancel, null)
                .setOnDismissListener { bump() }
                .show()
        }
    }

    /** Raise the best profile to the camera's highest resolution/bitrate and play that profile's stream. */
    private fun setMaxQuality(p: OnvifProfile) {
        val cam = view.camera
        lifecycleScope.launch {
            val msg = withContext(Dispatchers.IO) {
                try {
                    val c = onvifClient()
                    val ch = c.raiseToMaxQuality(p)
                    val uri = runCatching { c.streamUri(p.token) }.getOrDefault("")
                    val urlChanged = uri.isNotEmpty() && uri != cam.url
                    if (urlChanged) {
                        cam.url = uri
                        CameraStore.get(this@PlayerActivity).let { st -> st.get(cam.id)?.let { st.upsert(it.copy(url = uri)) } }
                    }
                    when {
                        ch.changed -> getString(R.string.max_quality_done, res(ch.oldW, ch.oldH), res(ch.newW, ch.newH))
                        urlChanged -> getString(R.string.max_quality_done, res(view.videoWidth, view.videoHeight), res(p.width, p.height))
                        else -> getString(R.string.max_quality_same)
                    }.also { if (ch.changed || urlChanged) withContext(Dispatchers.Main) { view.bind(cam); view.reconnect() } }
                } catch (e: Exception) {
                    getString(R.string.max_quality_failed, e.message ?: "?")
                }
            }
            MaterialAlertDialogBuilder(this@PlayerActivity).setMessage(msg).setPositiveButton(android.R.string.ok, null).show()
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
