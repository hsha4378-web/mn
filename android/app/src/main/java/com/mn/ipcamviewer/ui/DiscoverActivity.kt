package com.mn.ipcamviewer.ui

import android.content.Context
import android.content.Intent
import android.net.wifi.WifiManager
import android.os.Bundle
import android.view.View
import android.widget.ArrayAdapter
import android.widget.ListView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.button.MaterialButton
import com.google.android.material.progressindicator.LinearProgressIndicator
import com.mn.ipcamviewer.R
import com.mn.ipcamviewer.net.DiscoveredDevice
import com.mn.ipcamviewer.net.NetScan
import com.mn.ipcamviewer.net.OnvifDiscovery
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Finds cameras on the local Wi-Fi: ONVIF WS-Discovery and an RTSP port scan. */
class DiscoverActivity : AppCompatActivity() {
    private val found = LinkedHashMap<String, DiscoveredDevice>()
    private lateinit var status: TextView
    private lateinit var progress: LinearProgressIndicator
    private lateinit var onvifBtn: MaterialButton
    private lateinit var scanBtn: MaterialButton

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_discover)
        val toolbar = findViewById<MaterialToolbar>(R.id.toolbar)
        toolbar.setNavigationIcon(R.drawable.ic_back)
        toolbar.setNavigationOnClickListener { finish() }
        status = findViewById(R.id.status)
        progress = findViewById(R.id.progress)
        onvifBtn = findViewById(R.id.onvif)
        scanBtn = findViewById(R.id.scan)
        val list = findViewById<ListView>(R.id.list)
        list.adapter = object : ArrayAdapter<DiscoveredDevice>(this, android.R.layout.simple_list_item_2, android.R.id.text1) {
            override fun getCount() = found.size
            override fun getItem(position: Int) = found.values.elementAt(position)
            override fun getView(position: Int, convertView: View?, parent: android.view.ViewGroup): View {
                val v = super.getView(position, convertView, parent)
                val d = getItem(position)
                v.findViewById<TextView>(android.R.id.text1).text = d.name.ifEmpty { d.ip }
                v.findViewById<TextView>(android.R.id.text2).text = buildString {
                    append(d.ip)
                    if (d.hardware.isNotEmpty()) append("  ·  ").append(d.hardware)
                    append(if (d.onvif) "  ·  ONVIF" else "  ·  RTSP ${d.ports.joinToString(",")}")
                }
                return v
            }
        }
        list.setOnItemClickListener { _, _, pos, _ -> add(found.values.elementAt(pos)) }
        onvifBtn.setOnClickListener { onvifSearch() }
        scanBtn.setOnClickListener { scan() }
        onvifSearch()
    }

    private fun busy(on: Boolean) {
        progress.visibility = if (on) View.VISIBLE else View.GONE
        onvifBtn.isEnabled = !on
        scanBtn.isEnabled = !on
        if (on) status.text = getString(R.string.searching)
    }

    private fun merge(items: List<DiscoveredDevice>) {
        for (d in items) {
            val old = found[d.ip]
            found[d.ip] = if (old == null) d else old.copy(
                name = old.name.ifEmpty { d.name }, hardware = old.hardware.ifEmpty { d.hardware },
                ports = (old.ports + d.ports).distinct(),
            )
        }
        (findViewById<ListView>(R.id.list).adapter as ArrayAdapter<*>).notifyDataSetChanged()
        status.text = getString(R.string.found_n, found.size) + if (found.isEmpty()) "\n" + getString(R.string.wifi_needed) else ""
    }

    private fun onvifSearch() {
        busy(true)
        lifecycleScope.launch {
            val wifi = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            val lock = wifi.createMulticastLock("onvif").apply { setReferenceCounted(false); acquire() }
            val items = try {
                withContext(Dispatchers.IO) { OnvifDiscovery.discover(3500) }
            } catch (e: Exception) {
                emptyList()
            } finally {
                lock.release()
            }
            busy(false)
            merge(items)
        }
    }

    private fun scan() {
        busy(true)
        progress.isIndeterminate = false
        lifecycleScope.launch {
            val items = NetScan.scan { done, total -> runOnUiThread { progress.max = total; progress.progress = done } }
            progress.isIndeterminate = true
            busy(false)
            merge(items)
        }
    }

    private fun add(d: DiscoveredDevice) {
        startActivity(Intent(this, EditCameraActivity::class.java).apply {
            putExtra(EditCameraActivity.EXTRA_HOST, d.ip)
            putExtra(EditCameraActivity.EXTRA_NAME, d.name.ifEmpty { d.ip })
            putExtra(EditCameraActivity.EXTRA_ONVIF, d.onvif)
            putExtra(EditCameraActivity.EXTRA_ONVIF_PORT, if (d.onvif) d.port else 80)
            putExtra(EditCameraActivity.EXTRA_XADDR, d.xaddr)
            if (!d.onvif && d.ports.contains(8554) && !d.ports.contains(554)) putExtra(EditCameraActivity.EXTRA_RTSP_PORT, 8554)
        })
        finish()
    }
}
