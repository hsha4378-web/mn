package com.mn.ipcamviewer.ui

import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.ArrayAdapter
import android.widget.AutoCompleteTextView
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.button.MaterialButton
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.progressindicator.LinearProgressIndicator
import com.google.android.material.slider.Slider
import com.google.android.material.textfield.TextInputEditText
import com.mn.ipcamviewer.R
import com.mn.ipcamviewer.data.Brands
import com.mn.ipcamviewer.data.Camera
import com.mn.ipcamviewer.data.CameraStore
import com.mn.ipcamviewer.net.RtspProbe
import com.mn.ipcamviewer.net.Creds
import com.mn.ipcamviewer.net.StreamFinder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class EditCameraActivity : AppCompatActivity() {
    companion object {
        const val EXTRA_ID = "camera_id"
        const val EXTRA_HOST = "host"
        const val EXTRA_NAME = "name"
        const val EXTRA_ONVIF = "onvif"
        const val EXTRA_ONVIF_PORT = "onvif_port"
        const val EXTRA_XADDR = "xaddr"
        const val EXTRA_RTSP_PORT = "rtsp_port"
    }

    private lateinit var cam: Camera
    private lateinit var name: TextInputEditText
    private lateinit var brand: AutoCompleteTextView
    private lateinit var host: TextInputEditText
    private lateinit var port: TextInputEditText
    private lateinit var channel: TextInputEditText
    private lateinit var username: TextInputEditText
    private lateinit var password: TextInputEditText
    private lateinit var onvifPort: TextInputEditText
    private lateinit var url: TextInputEditText
    private lateinit var info: TextView
    private lateinit var progress: LinearProgressIndicator
    private lateinit var streamsBox: View
    private lateinit var streams: RadioGroup
    private lateinit var findBest: MaterialButton
    private lateinit var test: MaterialButton
    private lateinit var tcp: MaterialSwitch
    private lateinit var hw: MaterialSwitch
    private lateinit var motion: MaterialSwitch
    private lateinit var sensitivity: Slider
    private lateinit var recordOnMotion: MaterialSwitch
    private lateinit var remoteHost: TextInputEditText
    private lateinit var remoteRtspPort: TextInputEditText
    private lateinit var remoteHttpPort: TextInputEditText
    private var brandKey = "generic"
    private var urlTouched = false
    private var settingUrl = false
    private var foundSubFor: Pair<String, String>? = null // main url -> sub url from the last search

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_edit)
        val toolbar = findViewById<MaterialToolbar>(R.id.toolbar)
        toolbar.setNavigationIcon(R.drawable.ic_back)
        toolbar.setNavigationOnClickListener { finish() }

        val store = CameraStore.get(this)
        cam = store.get(intent.getStringExtra(EXTRA_ID))?.copy() ?: Camera().apply {
            intent.getStringExtra(EXTRA_HOST)?.let { host = it; name = intent.getStringExtra(EXTRA_NAME) ?: it }
            if (intent.getBooleanExtra(EXTRA_ONVIF, false)) {
                brand = "onvif"
                onvifPort = intent.getIntExtra(EXTRA_ONVIF_PORT, 80)
                onvifXaddr = intent.getStringExtra(EXTRA_XADDR) ?: ""
            }
            port = intent.getIntExtra(EXTRA_RTSP_PORT, 0)
        }

        name = findViewById(R.id.name); brand = findViewById(R.id.brand); host = findViewById(R.id.host)
        port = findViewById(R.id.port); channel = findViewById(R.id.channel); username = findViewById(R.id.username)
        password = findViewById(R.id.password); onvifPort = findViewById(R.id.onvifPort); url = findViewById(R.id.url)
        info = findViewById(R.id.info); progress = findViewById(R.id.progress); streamsBox = findViewById(R.id.streamsBox)
        streams = findViewById(R.id.streams); findBest = findViewById(R.id.findBest); test = findViewById(R.id.test)
        tcp = findViewById(R.id.tcp); hw = findViewById(R.id.hw); motion = findViewById(R.id.motion)
        sensitivity = findViewById(R.id.sensitivity); recordOnMotion = findViewById(R.id.recordOnMotion)

        name.setText(cam.name)
        host.setText(cam.host)
        port.setText(if (cam.port > 0) cam.port.toString() else "")
        channel.setText(cam.channel.toString())
        username.setText(cam.username)
        password.setText(cam.password)
        // a new camera starts with the last saved login
        if (store.get(cam.id) == null && cam.username.isEmpty() && cam.password.isEmpty()) {
            com.mn.ipcamviewer.data.Logins.last(this)?.let { username.setText(it.user); password.setText(it.pass) }
        }
        findViewById<com.google.android.material.textfield.TextInputLayout>(R.id.usernameLayout).setEndIconOnClickListener {
            LoginPicker.show(this) { l -> username.setText(l.user); password.setText(l.pass) }
        }
        onvifPort.setText(cam.onvifPort.toString())
        url.setText(cam.url)
        urlTouched = cam.url.isNotEmpty()
        tcp.isChecked = cam.transport == "tcp"
        hw.isChecked = cam.hwDecoding
        motion.isChecked = cam.motionEnabled
        sensitivity.value = cam.motionSensitivity.coerceIn(1, 100).toFloat()
        recordOnMotion.isChecked = cam.recordOnMotion

        remoteHost = findViewById(R.id.remoteHost)
        remoteRtspPort = findViewById(R.id.remoteRtspPort)
        remoteHttpPort = findViewById(R.id.remoteHttpPort)
        remoteHost.setText(cam.remoteHost)
        remoteRtspPort.setText(if (cam.remoteRtspPort > 0) cam.remoteRtspPort.toString() else "")
        remoteHttpPort.setText(if (cam.remoteHttpPort > 0) cam.remoteHttpPort.toString() else "")
        if (cam.ptzProfile.isNotEmpty()) info.text = getString(R.string.ptz_available)

        brandKey = cam.brand
        brand.setAdapter(ArrayAdapter(this, android.R.layout.simple_list_item_1, Brands.ALL.map { it.label }))
        brand.setText(Brands.byKey(brandKey).label, false)
        brand.setOnItemClickListener { _, _, pos, _ -> brandKey = Brands.ALL[pos].key; regenUrl() }

        val regen = object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) = regenUrl()
        }
        host.addTextChangedListener(regen)
        port.addTextChangedListener(regen)
        channel.addTextChangedListener(regen)
        url.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) { if (!settingUrl) urlTouched = true }
        })

        findBest.setOnClickListener { findBestStream() }
        test.setOnClickListener { testUrl() }
        findViewById<MaterialButton>(R.id.save).setOnClickListener { save() }

        // a camera found on the network: look for its best stream straight away
        if (store.get(cam.id) == null && cam.host.isNotEmpty() && cam.url.isEmpty()) findBestStream()
    }

    private fun txt(e: TextInputEditText) = e.text?.toString()?.trim() ?: ""

    private fun collect(): Camera = cam.copy(
        name = txt(name).ifEmpty { txt(host).ifEmpty { "Camera" } },
        brand = brandKey,
        host = txt(host),
        port = txt(port).toIntOrNull() ?: 0,
        channel = txt(channel).toIntOrNull()?.coerceAtLeast(1) ?: 1,
        username = Creds.clean(txt(username)),
        password = Creds.clean(password.text?.toString() ?: ""),
        onvifPort = txt(onvifPort).toIntOrNull() ?: 80,
        url = txt(url),
        transport = if (tcp.isChecked) "tcp" else "udp",
        hwDecoding = hw.isChecked,
        motionEnabled = motion.isChecked,
        motionSensitivity = sensitivity.value.toInt(),
        recordOnMotion = recordOnMotion.isChecked,
        remoteHost = txt(remoteHost),
        remoteRtspPort = txt(remoteRtspPort).toIntOrNull() ?: 0,
        remoteHttpPort = txt(remoteHttpPort).toIntOrNull() ?: 0,
    )

    private fun setUrl(u: String) {
        settingUrl = true
        url.setText(u)
        settingUrl = false
    }

    private fun regenUrl() {
        if (urlTouched || brandKey == "onvif") return
        val h = txt(host)
        if (h.isNotEmpty()) setUrl(Brands.withCreds(Brands.defaultUrl(brandKey, h, txt(port).toIntOrNull() ?: 0, txt(channel).toIntOrNull() ?: 1), txt(username), txt(password)))
    }

    private fun busy(on: Boolean) {
        progress.visibility = if (on) View.VISIBLE else View.GONE
        findBest.isEnabled = !on
        test.isEnabled = !on
        if (on) info.text = getString(R.string.working)
    }

    private fun findBestStream() {
        val c = collect()
        if (c.host.isEmpty()) { toast(getString(R.string.need_host)); return }
        busy(true)
        streamsBox.visibility = View.GONE
        lifecycleScope.launch {
            val res = StreamFinder.find(c) { done, total ->
                runOnUiThread { progress.isIndeterminate = false; progress.max = total; progress.progress = done }
            }
            progress.isIndeterminate = true
            busy(false)
            val lines = mutableListOf<String>()
            res.device?.let { d -> lines += getString(R.string.onvif_device, listOf(d["Manufacturer"], d["Model"]).filter { !it.isNullOrEmpty() }.joinToString(" ")) }
            if (res.onvifXaddr.isNotEmpty()) cam.onvifXaddr = res.onvifXaddr
            cam.ptzProfile = res.ptzProfile
            if (res.ptzProfile.isNotEmpty()) lines += getString(R.string.ptz_available)
            if (res.channels > 1) lines += getString(R.string.channel_n, c.channel) + " / ${res.channels}"
            if (res.onvifAuthFailed) lines += getString(R.string.onvif_user_hint)
            if (res.streams.isEmpty()) {
                lines += getString(if (res.authFailed) R.string.auth_failed else R.string.none_found)
                if (res.authFailed) lines += AuthText.explain(this@EditCameraActivity, res) ?: getString(R.string.auth_lock_hint)
                if (res.codes.isNotEmpty()) lines += getString(R.string.error_codes, res.codes.joinToString(" · "))
                lines += getString(R.string.tap_for_details)
                info.text = lines.joinToString("\n")
                info.setOnClickListener { TraceDialog.show(this@EditCameraActivity, res.trace) }
                return@launch
            }
            info.setOnClickListener { TraceDialog.show(this@EditCameraActivity, res.trace) }
            val best = res.streams.first()
            lines += getString(R.string.best_found, best.resolution, best.codec)
            info.text = lines.joinToString("\n")
            setUrl(best.url)
            urlTouched = true
            foundSubFor = best.url to res.subUrl
            streams.removeAllViews()
            res.streams.forEachIndexed { i, s ->
                streams.addView(RadioButton(this@EditCameraActivity).apply {
                    id = View.generateViewId()
                    text = "${s.resolution}  ${s.codec}  ${s.source}\n${s.url}"
                    textDirection = View.TEXT_DIRECTION_LTR
                    isChecked = i == 0
                    setOnClickListener { setUrl(s.url); urlTouched = true }
                })
            }
            streamsBox.visibility = if (res.streams.size > 1) View.VISIBLE else View.GONE
        }
    }

    private fun testUrl() {
        val c = collect()
        if (c.url.isEmpty()) { toast(getString(R.string.need_url)); return }
        busy(true)
        lifecycleScope.launch {
            var auth = false
            val r = withContext(Dispatchers.IO) { RtspProbe.check(c.url, c.username, c.password) { auth = true } }
            busy(false)
            info.text = when {
                r != null -> getString(R.string.test_ok, r.resolution, r.codec)
                auth -> getString(R.string.auth_failed)
                else -> getString(R.string.test_fail)
            }
        }
    }

    private fun save() {
        var c = collect()
        if (c.url.isEmpty() && c.host.isNotEmpty() && c.brand != "onvif")
            c = c.copy(url = Brands.withCreds(Brands.defaultUrl(c.brand, c.host, c.port, c.channel), c.username, c.password))
        if (c.url.isEmpty()) { toast(getString(R.string.need_url)); return }
        // sub stream belongs to the main stream it was found with; a changed URL drops it
        c = c.copy(subUrl = when {
            foundSubFor?.first == c.url -> foundSubFor!!.second
            c.url == cam.url -> cam.subUrl
            else -> ""
        })
        CameraStore.get(this).upsert(c)
        if (findViewById<com.google.android.material.materialswitch.MaterialSwitch>(R.id.rememberLogin).isChecked)
            com.mn.ipcamviewer.data.Logins.save(this, com.mn.ipcamviewer.data.Login(c.username, c.password))
        finish()
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_LONG).show()
}
