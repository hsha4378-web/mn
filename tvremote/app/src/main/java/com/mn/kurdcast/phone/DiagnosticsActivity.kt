package com.mn.kurdcast.phone

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.mn.kurdcast.BuildConfig
import com.mn.kurdcast.R
import com.mn.kurdcast.common.AdBlock
import com.mn.kurdcast.common.Diag
import com.mn.kurdcast.common.Net

/** What happened on the phone and on the TV, ready to copy or send when something does not work. */
class DiagnosticsActivity : AppCompatActivity() {
    private lateinit var text: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_diagnostics)
        TvClient.init(this)
        text = findViewById(R.id.diag_text)
        findViewById<Button>(R.id.btn_refresh).setOnClickListener { load() }
        findViewById<Button>(R.id.btn_copy).setOnClickListener {
            (getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("KurdCast", text.text))
            Toast.makeText(this, R.string.copied, Toast.LENGTH_SHORT).show()
        }
        findViewById<Button>(R.id.btn_share).setOnClickListener {
            startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text.text.toString()), null))
        }
        findViewById<TextView>(R.id.btn_close).setOnClickListener { finish() }
        load()
    }

    private fun load() {
        text.setText(R.string.loading)
        TvClient.async {
            val sb = StringBuilder()
            sb.append("KurdCast ").append(BuildConfig.VERSION_NAME).append("\n")
            sb.append("Phone: ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL).append(" · Android ").append(Build.VERSION.RELEASE).append("\n")
            sb.append("Phone IP: ").append(Net.localIp() ?: "-").append("\n")
            sb.append("TV: ").append(TvClient.name ?: "-").append(" @ ").append(TvClient.host ?: "-").append(':').append(TvClient.port).append("\n")
            sb.append("WebSocket: ").append(if (TvClient.wsOpen) "on" else "off").append(" · Ad list: ").append(AdBlock.size).append("\n\n")
            val st = TvClient.status()
            sb.append("== TV status ==\n").append(st?.toString(2)?.take(3000) ?: "no answer").append("\n\n")
            val tvLog = if (TvClient.configured) try { Http.request(TvClient.base + "/api/log", null, TvClient.token, 4000).body } catch (e: Exception) { "no answer: $e" } else "-"
            sb.append("== TV log ==\n").append(tvLog).append("\n\n")
            sb.append("== Phone log ==\n").append(Diag.dump())
            TvClient.ui { text.text = sb.toString() }
        }
    }
}
