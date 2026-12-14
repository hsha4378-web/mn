package com.mn.ipcamviewer.ui

import android.content.Context
import android.net.wifi.WifiManager
import android.os.Bundle
import android.text.InputType
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.progressindicator.LinearProgressIndicator
import com.google.android.material.textfield.TextInputEditText
import com.mn.ipcamviewer.R
import com.mn.ipcamviewer.data.Brands
import com.mn.ipcamviewer.data.Camera
import com.mn.ipcamviewer.data.CameraStore
import com.mn.ipcamviewer.net.Creds
import com.mn.ipcamviewer.net.DiscoveredDevice
import com.mn.ipcamviewer.net.NetScan
import com.mn.ipcamviewer.net.OnvifDiscovery
import com.mn.ipcamviewer.net.StreamFinder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.net.InetAddress

/**
 * Scans the Wi-Fi network for cameras by itself. The user only types the username and
 * password; every selected camera is then added with its best (highest-quality) stream.
 */
class AutoSetupActivity : AppCompatActivity() {

    private enum class State { FOUND, WORKING, ADDED, AUTH_FAILED, NO_STREAM, EXISTING }

    private class Row(
        var dev: DiscoveredDevice,
        var checked: Boolean = true,
        var state: State = State.FOUND,
        var detail: String = "",
        var trace: List<String> = emptyList(),
        var user: String? = null,
        var pass: String? = null,
    )

    private val rows = mutableListOf<Row>()
    private lateinit var store: CameraStore
    private lateinit var adapter: RowAdapter
    private lateinit var username: TextInputEditText
    private lateinit var password: TextInputEditText
    private lateinit var addAll: MaterialButton
    private lateinit var rescan: MaterialButton
    private lateinit var progress: LinearProgressIndicator
    private lateinit var status: TextView
    private var scanJob: Job? = null
    private var adding = false
    private var addedCount = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_auto_setup)
        store = CameraStore.get(this)
        val toolbar = findViewById<MaterialToolbar>(R.id.toolbar)
        toolbar.setNavigationIcon(R.drawable.ic_back)
        toolbar.setNavigationOnClickListener { finish() }
        username = findViewById(R.id.username)
        password = findViewById(R.id.password)
        addAll = findViewById(R.id.addAll)
        rescan = findViewById(R.id.rescan)
        progress = findViewById(R.id.progress)
        status = findViewById(R.id.status)
        val prefs = getSharedPreferences("ipcam", MODE_PRIVATE)
        val saved = com.mn.ipcamviewer.data.Logins.last(this)
        if (saved != null) { username.setText(saved.user); password.setText(saved.pass) }
        else username.setText(prefs.getString("last_user", "admin"))
        findViewById<com.google.android.material.textfield.TextInputLayout>(R.id.usernameLayout).setEndIconOnClickListener {
            LoginPicker.show(this) { l -> username.setText(l.user); password.setText(l.pass) }
        }

        adapter = RowAdapter()
        val list = findViewById<ListView>(R.id.list)
        list.adapter = adapter
        list.setOnItemClickListener { _, _, pos, _ ->
            val r = rows[pos]
            if ((r.state == State.AUTH_FAILED || r.state == State.NO_STREAM) && r.trace.isNotEmpty() && !adding) { TraceDialog.show(this, r.trace); return@setOnItemClickListener }
            if (r.state != State.ADDED && r.state != State.EXISTING && !adding) { r.checked = !r.checked; refresh() }
        }
        list.setOnItemLongClickListener { _, _, pos, _ -> askLogin(rows[pos]); true }

        addAll.setOnClickListener { if (addedCount > 0 && !hasPending()) finish() else addSelected() }
        rescan.setOnClickListener { startScan() }
        startScan()
    }

    private fun hasPending() = rows.any { it.checked && it.state != State.ADDED && it.state != State.EXISTING }

    private fun txt(e: TextInputEditText) = e.text?.toString() ?: ""

    // ---------------------------------------------------------------- scanning
    private fun startScan() {
        scanJob?.cancel()
        rescan.isEnabled = false
        progress.visibility = View.VISIBLE
        progress.isIndeterminate = true
        status.text = getString(R.string.scanning, 0)
        scanJob = lifecycleScope.launch {
            val wifi = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            val lock = wifi.createMulticastLock("ipcam-discovery").apply { setReferenceCounted(false); acquire() }
            try {
                val onvif = async(Dispatchers.IO) {
                    // probe twice: some cameras miss the first multicast packet
                    runCatching { OnvifDiscovery.discover(3000) + OnvifDiscovery.discover(2000) }.getOrDefault(emptyList())
                        .also { found -> withContext(Dispatchers.Main) { found.forEach(::merge) } }
                }
                val scan = async {
                    NetScan.scan(
                        progress = { done, total ->
                            runOnUiThread {
                                progress.isIndeterminate = false
                                progress.max = total
                                progress.progress = done
                                if (!adding) status.text = getString(R.string.scanning, done * 100 / total.coerceAtLeast(1))
                            }
                        },
                        onFound = { d -> runOnUiThread { merge(d) } },
                    )
                }
                awaitAll(onvif, scan)
            } finally {
                lock.release()
            }
            progress.visibility = View.GONE
            rescan.isEnabled = true
            if (!adding) showCount()
        }
    }

    private fun showCount() {
        status.text = if (rows.isEmpty()) getString(R.string.none_on_network) else getString(R.string.cameras_found, rows.size)
    }

    /** Add or update a device; ONVIF and port-scan results for the same IP are combined. */
    private fun merge(d: DiscoveredDevice) {
        val existing = rows.firstOrNull { it.dev.ip == d.ip }
        if (existing != null) {
            val o = existing.dev
            existing.dev = o.copy(
                onvif = o.onvif || d.onvif,
                port = if (o.onvif) o.port else if (d.onvif) d.port else o.port,
                xaddr = o.xaddr.ifEmpty { d.xaddr },
                name = o.name.ifEmpty { d.name },
                hardware = o.hardware.ifEmpty { d.hardware },
                ports = (o.ports + d.ports).distinct().sorted(),
                brandHint = o.brandHint.ifEmpty { d.brandHint },
            )
        } else {
            val known = store.cameras.any { it.host == d.ip }
            rows += Row(d, checked = !known, state = if (known) State.EXISTING else State.FOUND,
                detail = if (known) getString(R.string.already_added) else "")
            rows.sortBy { ipKey(it.dev.ip) }
        }
        addAll.isEnabled = !adding && rows.isNotEmpty()
        refresh()
    }

    private fun ipKey(ip: String): Long =
        runCatching { InetAddress.getByName(ip).address.fold(0L) { acc, b -> (acc shl 8) or (b.toLong() and 0xff) } }.getOrDefault(0L)

    // ---------------------------------------------------------------- adding
    private fun askLogin(row: Row) {
        if (adding || row.state == State.ADDED || row.state == State.EXISTING) return
        val pad = (16 * resources.displayMetrics.density).toInt()
        val u = EditText(this).apply { hint = getString(R.string.username); setText(row.user ?: txt(username)); textDirection = View.TEXT_DIRECTION_LTR }
        val p = EditText(this).apply {
            hint = getString(R.string.password); setText(row.pass ?: txt(password)); textDirection = View.TEXT_DIRECTION_LTR
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(pad, pad / 2, pad, 0); addView(u); addView(p) }
        MaterialAlertDialogBuilder(this).setTitle(getString(R.string.camera_login) + "  " + row.dev.ip).setView(box)
            .setPositiveButton(R.string.add) { _, _ ->
                row.user = Creds.clean(u.text.toString()); row.pass = Creds.clean(p.text.toString()); row.checked = true
                addSelected(listOf(row))
            }
            .setNegativeButton(R.string.cancel, null).show()
    }

    private fun addSelected(only: List<Row>? = null) {
        val todo = (only ?: rows.filter { it.checked }).filter { it.state != State.ADDED && it.state != State.EXISTING }
        if (todo.isEmpty()) { toast(getString(R.string.select_cameras)); return }
        val user = Creds.clean(txt(username))
        val pass = Creds.clean(txt(password))
        getSharedPreferences("ipcam", MODE_PRIVATE).edit().putString("last_user", user).apply()
        com.mn.ipcamviewer.data.Logins.save(this, com.mn.ipcamviewer.data.Login(user, pass))
        adding = true
        addAll.isEnabled = false
        status.text = getString(R.string.adding)
        todo.forEach { it.state = State.WORKING; it.detail = getString(R.string.working) }
        refresh()
        lifecycleScope.launch {
            val sem = Semaphore(3)
            todo.map { row -> async { sem.withPermit { addOne(row, row.user ?: user, row.pass ?: pass) } } }.awaitAll()
            adding = false
            addedCount = rows.count { it.state == State.ADDED }
            if (addedCount > 0) toast(getString(R.string.cameras_added, addedCount))
            addAll.isEnabled = true
            addAll.text = getString(if (addedCount > 0 && !hasPending()) R.string.done else R.string.add_cameras)
            showCount()
            refresh()
        }
    }

    private suspend fun addOne(row: Row, user: String, pass: String) {
        val d = row.dev
        val onvifPorts = d.ports.filter { it in NetScan.ONVIF_PORTS }
        val rtspPort = when {
            d.ports.contains(554) -> 0
            d.ports.contains(8554) -> 8554
            else -> 0
        }
        val cam = Camera(
            host = d.ip,
            brand = if (d.onvif) "onvif" else d.brandHint.ifEmpty { "generic" },
            port = rtspPort,
            username = user,
            password = pass,
            onvifPort = if (d.onvif) d.port else onvifPorts.firstOrNull() ?: 80,
            onvifXaddr = d.xaddr,
        )
        val res = try { StreamFinder.find(cam, onvifPorts) } catch (e: Exception) { null }
        val best = res?.streams?.firstOrNull()
        // NVR / DVR: every channel becomes its own camera
        val more = mutableListOf<Camera>()
        if (res != null && best != null) {
            if (res.channels > 1) {
                for (ch in 2..res.channels) {
                    val c = cam.copy(id = java.util.UUID.randomUUID().toString().take(12), channel = ch, onvifXaddr = res.onvifXaddr)
                    val r = try { StreamFinder.find(c) } catch (e: Exception) { null } ?: continue
                    val s = r.streams.firstOrNull() ?: continue
                    more += c.apply { url = s.url; subUrl = r.subUrl; ptzProfile = r.ptzProfile }
                }
            } else {
                for ((ch, s) in StreamFinder.findChannels(cam, best.url)) {
                    val c = cam.copy(id = java.util.UUID.randomUUID().toString().take(12), channel = ch)
                    more += c.apply { url = s.url; subUrl = Brands.guessSubUrl(s.url)?.takeIf { res.subUrl.isNotEmpty() } ?: "" }
                }
            }
        }
        withContext(Dispatchers.Main) {
            if (res == null || best == null) {
                row.state = if (res?.authFailed == true) State.AUTH_FAILED else State.NO_STREAM
                row.detail = getString(if (row.state == State.AUTH_FAILED) R.string.wrong_password_row else R.string.no_stream_row)
                if (res != null && row.state == State.AUTH_FAILED) AuthText.explain(this@AutoSetupActivity, res)?.let { row.detail = "✗ $it" }
                if (res?.onvifAuthFailed == true && row.state != State.AUTH_FAILED) row.detail += "\n" + getString(R.string.onvif_user_hint)
                if (res != null) {
                    if (res.codes.isNotEmpty()) row.detail += "\n" + getString(R.string.error_codes, res.codes.joinToString(" · "))
                    row.detail += "\n" + getString(R.string.tap_for_details)
                    row.trace = res.trace
                }
            } else {
                val model = res.device?.let { listOf(it["Manufacturer"], it["Model"]).filter { s -> !s.isNullOrBlank() }.joinToString(" ") } ?: ""
                val base = d.name.ifBlank { model }.ifBlank { getString(R.string.camera_n, d.ip.substringAfterLast('.')) }
                cam.name = if (more.isEmpty()) base else "$base - " + getString(R.string.channel_n, cam.channel)
                cam.url = best.url
                cam.subUrl = res.subUrl
                cam.ptzProfile = res.ptzProfile
                if (res.onvifXaddr.isNotEmpty()) cam.onvifXaddr = res.onvifXaddr
                store.upsert(cam)
                for (c in more) {
                    c.name = "$base - " + getString(R.string.channel_n, c.channel)
                    store.upsert(c)
                }
                row.state = State.ADDED
                row.checked = false
                row.detail = if (more.isEmpty()) getString(R.string.added_ok, best.resolution, best.codec)
                else getString(R.string.channels_added, more.size + 1, best.resolution, best.codec)
                if (res.onvifAuthFailed) row.detail += "\n" + getString(R.string.onvif_user_hint)
            }
            refresh()
        }
    }

    private fun refresh() = adapter.notifyDataSetChanged()
    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_LONG).show()

    // ---------------------------------------------------------------- list rows
    private inner class RowAdapter : BaseAdapter() {
        override fun getCount() = rows.size
        override fun getItem(position: Int) = rows[position]
        override fun getItemId(position: Int) = position.toLong()

        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val v = convertView ?: LayoutInflater.from(parent.context).inflate(R.layout.row_found_camera, parent, false)
            val r = rows[position]
            val d = r.dev
            v.findViewById<CheckBox>(R.id.check).apply {
                isChecked = r.checked
                isEnabled = r.state != State.ADDED && r.state != State.EXISTING && !adding
                setOnClickListener { r.checked = isChecked }
            }
            v.findViewById<TextView>(R.id.title).text = d.name.ifBlank { d.hardware }.ifBlank { d.ip }
            v.findViewById<TextView>(R.id.subtitle).text = buildString {
                append(d.ip)
                if (d.hardware.isNotBlank() && d.name.isNotBlank()) append("  ·  ").append(d.hardware)
                if (d.onvif) append("  ·  ONVIF")
                if (d.brandHint.isNotEmpty()) append("  ·  ").append(d.brandHint)
                val rtsp = d.ports.filter { it == 554 || it == 8554 }
                if (rtsp.isNotEmpty()) append("  ·  RTSP ").append(rtsp.joinToString(","))
            }
            v.findViewById<TextView>(R.id.state).apply {
                text = r.detail
                visibility = if (r.detail.isEmpty()) View.GONE else View.VISIBLE
                setTextColor(when (r.state) {
                    State.ADDED -> 0xFF4CD964.toInt()
                    State.AUTH_FAILED, State.NO_STREAM -> 0xFFFF6B6B.toInt()
                    else -> 0xFFAAAAAA.toInt()
                })
            }
            v.findViewById<ProgressBar>(R.id.busy).visibility = if (r.state == State.WORKING) View.VISIBLE else View.GONE
            return v
        }
    }
}
