package com.mn.ipcamviewer.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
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
import com.mn.ipcamviewer.R
import com.mn.ipcamviewer.data.CameraStore
import com.mn.ipcamviewer.net.LanScan
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withPermit

/** Every device on the network: IP, name, open ports, web page (open in Chrome or inside the app), copy IP. */
class NetworkScanActivity : AppCompatActivity() {
    private val hosts = mutableListOf<LanScan.Host>()
    private lateinit var adapter: Adapter
    private lateinit var status: TextView
    private lateinit var bar: ProgressBar
    private var job: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_netscan)
        setSupportActionBar(findViewById<MaterialToolbar>(R.id.toolbar))
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        status = findViewById(R.id.status)
        bar = findViewById(R.id.progress)
        adapter = Adapter()
        findViewById<ListView>(R.id.list).adapter = adapter
        scan()
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menu.add(0, 1, 0, R.string.scan_again).setIcon(android.R.drawable.ic_popup_sync).setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        when (item.itemId) {
            android.R.id.home -> finish()
            1 -> scan()
            else -> return super.onOptionsItemSelected(item)
        }
        return true
    }

    private fun scan() {
        job?.cancel()
        hosts.clear()
        adapter.notifyDataSetChanged()
        bar.visibility = View.VISIBLE
        val own = LanScan.localIpv4()
        if (own.isEmpty()) { status.setText(R.string.scan_no_wifi); bar.visibility = View.GONE; return }
        val detailSem = kotlinx.coroutines.sync.Semaphore(12)
        job = lifecycleScope.launch {
            val found = LanScan.scan(
                progress = { done, total -> runOnUiThread { bar.max = total; bar.progress = done; status.text = getString(R.string.scan_progress, done, total, hosts.size) } },
                onFound = { h ->
                    runOnUiThread { put(h) }
                    // title / name as soon as a device is found, not after the whole scan
                    if (!h.isPhone) launch { val d = detailSem.withPermit { LanScan.details(h) }; put(d) }
                },
            )
            status.text = getString(R.string.scan_done, found.size, own.joinToString())
            bar.visibility = View.GONE

        }
    }

    private fun put(h: LanScan.Host) {
        val i = hosts.indexOfFirst { it.ip == h.ip }
        if (i >= 0) hosts[i] = h else hosts += h
        hosts.sortBy { it.sortKey }
        adapter.notifyDataSetChanged()
    }

    private fun copy(text: String) {
        (getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("ip", text))
        Toast.makeText(this, getString(R.string.copied_x, text), Toast.LENGTH_SHORT).show()
    }

    private fun openInChrome(url: String) {
        val i = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE)
        val chrome = Intent(i).setPackage("com.android.chrome")
        try {
            startActivity(if (chrome.resolveActivity(packageManager) != null) chrome else i)
        } catch (e: Exception) {
            Toast.makeText(this, R.string.no_browser, Toast.LENGTH_SHORT).show()
        }
    }

    /** asks for user / password (filled in from a saved camera on the same IP) and opens the page inside the app */
    private fun openInApp(url: String, ip: String) {
        val saved = CameraStore.get(this).cameras.firstOrNull { it.host == ip }
        val pad = (20 * resources.displayMetrics.density).toInt()
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(pad, pad / 2, pad, 0) }
        val user = EditText(this).apply { hint = getString(R.string.username); setText(saved?.username ?: "admin"); inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI; isSingleLine = true }
        val pass = EditText(this).apply { hint = getString(R.string.password); setText(saved?.password ?: ""); inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD; isSingleLine = true }
        box.addView(user); box.addView(pass)
        MaterialAlertDialogBuilder(this)
            .setTitle(url)
            .setMessage(R.string.web_login_hint)
            .setView(box)
            .setPositiveButton(R.string.open) { _, _ ->
                startActivity(Intent(this, WebViewActivity::class.java)
                    .putExtra(WebViewActivity.EXTRA_URL, url)
                    .putExtra(WebViewActivity.EXTRA_USER, user.text.toString())
                    .putExtra(WebViewActivity.EXTRA_PASS, pass.text.toString()))
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun describe(h: LanScan.Host): String = buildList {
        if (h.isPhone) add(getString(R.string.this_phone))
        if (h.isGateway) add(getString(R.string.router))
        if (h.kind == "camera") add(getString(R.string.camera_device))
        h.web.firstOrNull { it.title.isNotEmpty() }?.let { add(it.title) }
        h.web.firstOrNull { it.server.isNotEmpty() }?.let { add(it.server) }
        if (h.name.isNotEmpty()) add(h.name)
    }.distinct().joinToString("  ·  ")

    private inner class Adapter : BaseAdapter() {
        override fun getCount() = hosts.size
        override fun getItem(p: Int) = hosts[p]
        override fun getItemId(p: Int) = p.toLong()

        override fun getView(pos: Int, convert: View?, parent: ViewGroup): View {
            val h = hosts[pos]
            val ctx = parent.context
            val d = resources.displayMetrics.density
            val root = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                setPadding((14 * d).toInt(), (10 * d).toInt(), (14 * d).toInt(), (10 * d).toInt())
            }
            root.addView(TextView(ctx).apply {
                text = h.ip
                textSize = 17f
                setTypeface(typeface, Typeface.BOLD)
                textDirection = View.TEXT_DIRECTION_LTR
                gravity = Gravity.START
                setOnLongClickListener { copy(h.ip); true }
            })
            describe(h).takeIf { it.isNotEmpty() }?.let { t -> root.addView(TextView(ctx).apply { text = t; textSize = 13f }) }
            if (h.ports.isNotEmpty()) root.addView(TextView(ctx).apply {
                text = getString(R.string.open_ports, h.ports.joinToString(", ") { portName(it) })
                textSize = 12f
                alpha = 0.7f
            })
            val buttons = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.START }
            fun button(label: String, onClick: () -> Unit) = MaterialButton(ctx, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
                text = label
                textSize = 12f
                minWidth = 0; minimumWidth = 0
                setPadding((10 * d).toInt(), 0, (10 * d).toInt(), 0)
                setOnClickListener { onClick() }
                buttons.addView(this, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = (6 * d).toInt() })
            }
            val web = h.web.firstOrNull()
            if (web != null) {
                val url = web.urlFor(h.ip)
                button(getString(R.string.open_chrome)) { openInChrome(url) }
                button(getString(R.string.open_in_app)) { openInApp(url, h.ip) }
            }
            button(getString(R.string.copy_ip)) { copy(h.ip) }
            if (h.kind == "camera" && !h.isPhone) button(getString(R.string.add_as_camera)) {
                startActivity(Intent(ctx, EditCameraActivity::class.java).putExtra(EditCameraActivity.EXTRA_HOST, h.ip))
            }
            root.addView(buttons)
            if (h.web.size > 1) root.addView(TextView(ctx).apply {
                text = h.web.drop(1).joinToString("   ") { it.urlFor(h.ip) }
                textSize = 12f
                setTextColor(0xFF64B5F6.toInt())
                textDirection = View.TEXT_DIRECTION_LTR
                setOnClickListener { openInChrome(h.web[1].urlFor(h.ip)) }
            })
            return root
        }
    }

    private fun portName(p: Int) = when (p) {
        80 -> "80 web"; 443 -> "443 https"; 554, 8554 -> "$p RTSP"; 8000 -> "8000 Hikvision"; 37777 -> "37777 Dahua"
        34567 -> "34567 XMeye"; 22 -> "22 SSH"; 23 -> "23 Telnet"; 21 -> "21 FTP"; 53 -> "53 DNS"; 445, 139 -> "$p Windows"
        3389 -> "3389 RDP"; 62078 -> "62078 iPhone"; 8008, 8009 -> "$p Chromecast"; 1883 -> "1883 MQTT"; else -> "$p"
    }
}
