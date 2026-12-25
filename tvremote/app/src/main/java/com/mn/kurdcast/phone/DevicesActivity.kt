package com.mn.kurdcast.phone

import android.os.Bundle
import android.text.InputType
import android.view.LayoutInflater
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.mn.kurdcast.R
import com.mn.kurdcast.common.Net
import com.mn.kurdcast.common.Protocol
import com.mn.kurdcast.common.UrlUtil
import org.json.JSONObject

/** Find the TV box on the Wi-Fi and pair with the 4-digit code it shows. */
class DevicesActivity : AppCompatActivity() {
    private var discovery: Discovery? = null
    private lateinit var list: LinearLayout
    private lateinit var empty: TextView
    private lateinit var progress: ProgressBar

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_devices)
        TvClient.init(this)
        list = findViewById(R.id.device_list)
        empty = findViewById(R.id.empty)
        progress = findViewById(R.id.progress)
        findViewById<Button>(R.id.btn_scan).setOnClickListener { scan() }
        findViewById<Button>(R.id.btn_manual).setOnClickListener { manual() }
        findViewById<View>(R.id.btn_close).setOnClickListener { finish() }
    }

    private fun scan() {
        discovery?.stop()
        list.removeAllViews()
        empty.visibility = View.VISIBLE
        empty.setText(R.string.dev_searching)
        progress.visibility = View.VISIBLE
        val d = Discovery(this, { addClosed(it) }) { add(it) }
        discovery = d
        d.start()
        // it keeps looking; this only says what to check meanwhile
        list.postDelayed({
            if (discovery !== d || isDestroyed) return@postDelayed
            progress.visibility = View.GONE
            if (list.childCount == 0) empty.text = if (Net.onLan) getString(R.string.dev_none, Net.localIp() ?: "-") else getString(R.string.dev_no_wifi)
        }, 9000)
    }

    /** The TV is there, but KurdCast is not open on it: open it from here, over ADB. The search then finds it. */
    private fun addClosed(host: String) {
        empty.visibility = View.GONE
        val row = LayoutInflater.from(this).inflate(R.layout.item_device, list, false)
        row.tag = host
        row.findViewById<TextView>(R.id.title).setText(R.string.dev_closed)
        row.findViewById<TextView>(R.id.subtitle).text = host
        row.setOnClickListener { openClosed(host) }
        list.addView(row)
    }

    private fun openClosed(host: String) {
        var wait: AlertDialog? = null
        val started = TvAdb.start(this, host, onAsk = {
            if (!isFinishing) wait = AlertDialog.Builder(this).setTitle(R.string.adb_ask_title).setMessage(R.string.adb_ask).setPositiveButton(R.string.ok, null).show()
        }) { e ->
            if (isFinishing || isDestroyed) return@start
            wait?.dismiss()
            if (e == null) {
                com.mn.kurdcast.Prefs(this).adbAddr = host
                com.mn.kurdcast.Prefs(this).adbOk = true
                Toast.makeText(this, R.string.adb_opened, Toast.LENGTH_LONG).show()
            } else AlertDialog.Builder(this).setTitle(R.string.adb_failed).setMessage(when (e.kind) {
                "refused" -> getString(R.string.adb_e_refused)
                "timeout" -> getString(R.string.adb_e_timeout, host)
                "tls" -> getString(R.string.adb_e_tls)
                "denied" -> getString(R.string.adb_e_denied)
                "missing" -> getString(R.string.adb_e_missing)
                else -> getString(R.string.adb_e_other, e.message)
            }).setPositiveButton(R.string.ok, null).show()
        }
        Toast.makeText(this, R.string.adb_opening, if (started) Toast.LENGTH_LONG else Toast.LENGTH_SHORT).show()
    }

    private fun add(d: Discovery.Dev) {
        list.findViewWithTag<View>(d.host)?.let { list.removeView(it) }
        empty.visibility = View.GONE
        val row = LayoutInflater.from(this).inflate(R.layout.item_device, list, false)
        row.findViewById<TextView>(R.id.title).text = "📺 " + d.name
        row.findViewById<TextView>(R.id.subtitle).text = d.host + if (d.host == TvClient.host) "  ✓" else ""
        row.setOnClickListener { connect(d) }
        list.addView(row)
    }

    private fun manual() {
        val input = EditText(this).apply {
            hint = "192.168.1.20"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            setText(TvClient.host ?: "")
        }
        AlertDialog.Builder(this).setTitle(R.string.dev_manual).setView(pad(input))
            .setPositiveButton(R.string.connect) { _, _ ->
                val t = UrlUtil.toLatinDigits(input.text.toString()).trim()
                val host = t.substringBefore(':')
                val port = t.substringAfter(':', "").toIntOrNull() ?: Protocol.PORT
                if (host.isEmpty()) return@setPositiveButton
                progress.visibility = View.VISIBLE
                TvClient.async {
                    val info = try { JSONObject(Http.request("http://$host:$port/api/info", null, null, 3000).body) } catch (e: Exception) { null }
                    TvClient.ui {
                        progress.visibility = View.GONE
                        if (info == null || info.optString("app") != "kurdcast") Toast.makeText(this, R.string.dev_not_found, Toast.LENGTH_LONG).show()
                        else connect(Discovery.Dev(info.optString("name", host), host, port, info.optString("id", host), info.optBoolean("code", true)))
                    }
                }
            }.setNegativeButton(R.string.cancel, null).show()
    }

    private fun pad(v: View): View = LinearLayout(this).apply {
        val p = (20 * resources.displayMetrics.density).toInt()
        setPadding(p, p / 2, p, 0)
        addView(v, LinearLayout.LayoutParams(-1, -2))
    }

    private fun connect(d: Discovery.Dev) {
        val existing = com.mn.kurdcast.Prefs(this).tokenFor(d.id)
        if (!d.needsCode || existing != null) {
            // check the saved token still works, else ask for the code
            TvClient.async {
                val ok = if (existing == null) pair(d, "") else
                    try { Http.request("http://${d.host}:${d.port}/api/status", null, existing, 3000).code == 200 } catch (e: Exception) { false }
                TvClient.ui {
                    if (ok) { if (existing != null) TvClient.select(d.host, d.port, d.name, d.id, existing); done() }
                    else askCode(d)
                }
            }
            return
        }
        askCode(d)
    }

    /** Returns true when paired (and selects the device). Runs on a background thread. */
    private fun pair(d: Discovery.Dev, code: String): Boolean = try {
        val r = Http.request("http://${d.host}:${d.port}/api/pair", JSONObject().put("code", code).toString(), null, 4000).json()
        if (r.optBoolean("ok")) { TvClient.select(d.host, d.port, d.name, d.id, r.optString("token")); true } else false
    } catch (e: Exception) { false }

    private fun askCode(d: Discovery.Dev) {
        // asking once makes the TV show its code as a message
        TvClient.async { try { Http.request("http://${d.host}:${d.port}/api/pair", "{\"code\":\"\"}", null, 3000) } catch (e: Exception) { } }
        val input = EditText(this).apply {
            hint = "1234"
            inputType = InputType.TYPE_CLASS_NUMBER
            textSize = 28f
            textAlignment = View.TEXT_ALIGNMENT_CENTER
        }
        AlertDialog.Builder(this).setTitle(getString(R.string.dev_code_title, d.name)).setMessage(R.string.dev_code_msg).setView(pad(input))
            .setPositiveButton(R.string.connect) { _, _ ->
                val code = UrlUtil.toLatinDigits(input.text.toString()).trim()
                TvClient.async {
                    val ok = pair(d, code)
                    TvClient.ui { if (ok) done() else { Toast.makeText(this, R.string.dev_wrong_code, Toast.LENGTH_LONG).show(); askCode(d) } }
                }
            }.setNegativeButton(R.string.cancel, null).show()
    }

    private fun done() {
        Toast.makeText(this, getString(R.string.dev_connected, TvClient.name), Toast.LENGTH_SHORT).show()
        setResult(RESULT_OK)
        finish()
    }

    override fun onStart() { super.onStart(); scan() }
    override fun onStop() { discovery?.stop(); discovery = null; super.onStop() }
}
