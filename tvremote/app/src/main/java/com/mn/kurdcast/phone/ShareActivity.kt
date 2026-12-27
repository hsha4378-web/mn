package com.mn.kurdcast.phone

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.mn.kurdcast.Prefs
import com.mn.kurdcast.R
import com.mn.kurdcast.common.Protocol
import com.mn.kurdcast.common.UrlUtil
import org.json.JSONObject

/** "Share → KurdCast" from any app (browser, YouTube, Telegram, gallery…): plays it on the TV. */
class ShareActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        TvClient.init(this)
        val i = intent
        if (!TvClient.configured) {
            startActivity(Intent(this, RemoteActivity::class.java)); finish(); return
        }
        val stream: Uri? = if (Build.VERSION.SDK_INT >= 33) i.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
            else @Suppress("DEPRECATION") i.getParcelableExtra(Intent.EXTRA_STREAM)
        val type = i.type.orEmpty()
        if (stream != null && (type.startsWith("video/") || type.startsWith("audio/"))) {
            if (type.startsWith("video/")) VideoShrink.choose(this, stream, { sendFile(stream) }) {
                if (VideoShrink.busy) done(getString(R.string.shrink_started)) else finish()
            } else sendFile(stream)
            return
        }
        val text = if (i.action == Intent.ACTION_VIEW) i.dataString else i.getStringExtra(Intent.EXTRA_TEXT)
        val url = UrlUtil.extractUrl(text)
        if (url == null) { done(getString(R.string.link_empty)); return }
        val title = i.getStringExtra(Intent.EXTRA_SUBJECT)?.takeIf { it.isNotBlank() } ?: UrlUtil.titleOf(url)
        if (!Prefs(this).askModeOnShare) { open(url, title, Protocol.MODE_AUTO); return }
        val names = arrayOf(getString(R.string.share_auto), getString(R.string.open_player), getString(R.string.open_browser), getString(R.string.share_edit))
        AlertDialog.Builder(this).setTitle(getString(R.string.share_title, TvClient.name ?: "TV")).setItems(names) { _, w ->
            when (w) {
                0 -> open(url, title, Protocol.MODE_AUTO)
                1 -> open(url, title, Protocol.MODE_PLAYER)
                2 -> open(url, title, Protocol.MODE_BROWSER)
                3 -> { startActivity(Intent(this, RemoteActivity::class.java).putExtra("url", url).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)); finish() }
            }
        }.setOnCancelListener { finish() }.show()
    }

    private fun sendFile(uri: Uri) {
        val r = FileServer.share(this, uri)
        if (r == null) { done(getString(R.string.err_no_wifi)); return }
        send(JSONObject().put("a", "open").put("url", r.first).put("title", r.second).put("mode", Protocol.MODE_PLAYER), r.first, r.second, Protocol.MODE_PLAYER, false)
    }

    private fun open(url: String, title: String, mode: String) =
        send(JSONObject().put("a", "open").put("url", url).put("title", title).put("mode", mode), url, title, mode, true)

    private fun send(o: JSONObject, url: String, title: String, mode: String, history: Boolean) {
        TvClient.cmd(o) { r ->
            if (r.optBoolean("ok")) {
                if (history) Prefs(this).addHistory(url, title, mode)
                done(getString(R.string.share_sent, TvClient.name ?: "TV"))
            } else done(getString(when (r.optString("err")) {
                "background" -> R.string.err_background
                "notshown" -> R.string.err_notshown
                "auth" -> R.string.err_auth
                else -> R.string.err_offline
            }))
        }
    }

    private fun done(msg: String) { Toast.makeText(this, msg, Toast.LENGTH_LONG).show(); finish() }
}
