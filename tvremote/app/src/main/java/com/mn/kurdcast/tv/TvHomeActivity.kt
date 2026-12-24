package com.mn.kurdcast.tv

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.materialswitch.MaterialSwitch
import com.mn.kurdcast.App
import com.mn.kurdcast.LaunchActivity
import com.mn.kurdcast.Prefs
import com.mn.kurdcast.R
import com.mn.kurdcast.common.Net
import com.mn.kurdcast.common.Protocol
import com.mn.kurdcast.common.UrlUtil
import com.mn.kurdcast.phone.RemoteActivity
import org.json.JSONObject

/** The TV's start screen: address + pairing code, setup checklist, recent links. */
class TvHomeActivity : AppCompatActivity(), RemoteScreen {
    override val screenKind = Protocol.SCREEN_HOME
    private lateinit var prefs: Prefs
    private val h = Handler(Looper.getMainLooper())
    private val tick = object : Runnable { override fun run() { refresh(); h.postDelayed(this, 3000) } }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_tv_home)
        prefs = Prefs(this)
        prefs.role = LaunchActivity.ROLE_TV
        TvService.start(this)

        findViewById<Button>(R.id.btn_accessibility).setOnClickListener { openSettings(Settings.ACTION_ACCESSIBILITY_SETTINGS) }
        findViewById<Button>(R.id.btn_overlay).setOnClickListener {
            if (Build.VERSION.SDK_INT >= 23) openSettings(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
        }
        findViewById<Button>(R.id.btn_new_code).setOnClickListener {
            AlertDialog.Builder(this).setMessage(R.string.tv_new_code_confirm)
                .setPositiveButton(R.string.yes) { _, _ ->
                    prefs.pairCode = (1000..9999).random().toString(); prefs.clearTvTokens(); refresh()
                }.setNegativeButton(R.string.no, null).show()
        }
        findViewById<Button>(R.id.btn_language).setOnClickListener {
            val next = if (prefs.language == "en") "ckb" else "en"
            prefs.language = next; App.applyLanguage(next)
        }
        findViewById<Button>(R.id.btn_phone_mode).setOnClickListener {
            prefs.role = LaunchActivity.ROLE_PHONE
            startActivity(Intent(this, RemoteActivity::class.java)); finish()
        }
        bindSwitch(R.id.sw_code, prefs.requireCode) { prefs.requireCode = it }
        bindSwitch(R.id.sw_adblock, prefs.adBlock) { prefs.adBlock = it }
        bindSwitch(R.id.sw_boot, prefs.startOnBoot) { prefs.startOnBoot = it }
        bindSwitch(R.id.sw_live, prefs.liveOnStart) { prefs.liveOnStart = it; if (it) { prefs.startOnBoot = true; findViewById<MaterialSwitch>(R.id.sw_boot).isChecked = true } }
        findViewById<Button>(R.id.btn_live).setOnClickListener {
            if (Channels.list.isEmpty()) Toast.makeText(this, R.string.live_no_channels, Toast.LENGTH_LONG).show()
            else TvHub.playChannel(prefs.lastChannel)
        }
        // KurdCast opened from the launcher in Live TV mode: straight to the channels
        if (savedInstanceState == null && intent.getBooleanExtra("launch", false) && prefs.liveOnStart && Channels.list.isNotEmpty())
            h.postDelayed({ TvHub.playChannel(prefs.lastChannel) }, 400)

        val input = findViewById<EditText>(R.id.url_input)
        val go = {
            val u = input.text.toString()
            if (u.isNotBlank()) TvHub.handle(JSONObject().put("a", "open").put("url", u).put("mode", Protocol.MODE_AUTO))
        }
        findViewById<Button>(R.id.btn_open).setOnClickListener { go() }
        input.setOnEditorActionListener { _, id, _ -> if (id == EditorInfo.IME_ACTION_GO || id == EditorInfo.IME_ACTION_DONE) { go(); true } else false }
    }

    private fun bindSwitch(id: Int, value: Boolean, set: (Boolean) -> Unit) {
        val s = findViewById<MaterialSwitch>(id)
        s.isChecked = value
        s.setOnCheckedChangeListener { _, c -> set(c) }
    }

    private fun openSettings(action: String, data: Uri? = null) {
        try { startActivity(Intent(action).also { if (data != null) it.data = data }) }
        catch (e: Exception) {
            try { startActivity(Intent(Settings.ACTION_SETTINGS)) } catch (x: Exception) { }
            Toast.makeText(this, R.string.tv_settings_missing, Toast.LENGTH_LONG).show()
        }
    }

    private fun refresh() {
        val ip = Net.localIp()
        findViewById<TextView>(R.id.tv_address).text = if (ip != null) "$ip" else getString(R.string.tv_no_network)
        findViewById<TextView>(R.id.tv_code).text = if (prefs.requireCode) prefs.pairCode else "—"
        findViewById<TextView>(R.id.tv_name).text = TvService.deviceName(this)
        findViewById<TextView>(R.id.tv_web).text = getString(R.string.tv_web_remote, (ip ?: "IP") + ":" + Protocol.PORT)
        findViewById<TextView>(R.id.tv_server).text = getString(if (TvService.running) R.string.tv_server_on else R.string.tv_server_off)

        val acc = AccBridge.enabledInSettings(this)
        findViewById<Button>(R.id.btn_accessibility).text = getString(if (acc) R.string.tv_acc_on else R.string.tv_acc_off)
        findViewById<TextView>(R.id.tv_acc_help).text = getString(R.string.tv_acc_help) + "\n" +
            if (AccBridge.canRepair(this)) getString(R.string.tv_acc_guard_on) else getString(R.string.tv_acc_guard_off, packageName)
        val overlayOk = Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(this)
        findViewById<Button>(R.id.btn_overlay).apply {
            text = getString(if (overlayOk) R.string.tv_overlay_on else R.string.tv_overlay_off)
            visibility = if (Build.VERSION.SDK_INT >= 29) View.VISIBLE else View.GONE
        }
        renderRecent()
    }

    private var lastLists = ""
    private fun renderLists() {
        val cont = prefs.continueList()
        val sig = TvHub.sites.joinToString { it.url + it.name } + cont.joinToString { it.optString("url") + it.optLong("pos") / 60000 } + Channels.hash
        if (sig == lastLists) return
        lastLists = sig
        val sitesBox = findViewById<LinearLayout>(R.id.sites_list)
        sitesBox.removeAllViews()
        for (site in TvHub.sites) {
            val b = LayoutInflater.from(this).inflate(R.layout.item_tv_chip, sitesBox, false) as Button
            b.text = site.name.substringBefore(" · ")
            b.setOnClickListener {
                if (site.url.isNotBlank()) TvHub.open(JSONObject().put("url", site.url).put("mode", Protocol.MODE_BROWSER))
                else startActivity(Intent(this, BrowserActivity::class.java).putExtra("url", com.mn.kurdcast.common.Site.searchUrl(site)).putExtra("learnSite", site.id))
            }
            sitesBox.addView(b)
        }
        val contBox = findViewById<LinearLayout>(R.id.continue_list)
        contBox.removeAllViews()
        findViewById<View>(R.id.continue_title).visibility = if (cont.isEmpty()) View.GONE else View.VISIBLE
        for (c in cont.take(10)) {
            val row = LayoutInflater.from(this).inflate(R.layout.item_tv_link, contBox, false)
            row.findViewById<TextView>(R.id.title).text = "⏯ " + c.optString("title")
            val pct = if (c.optLong("dur") > 0) (100 * c.optLong("pos") / c.optLong("dur")) else 0
            row.findViewById<TextView>(R.id.subtitle).text = UrlUtil.formatTime(c.optLong("pos")) + " / " + UrlUtil.formatTime(c.optLong("dur")) + "  (" + pct + "%)"
            row.setOnClickListener { TvHub.open(JSONObject(c.toString()).put("start", c.optLong("pos")).put("mode", Protocol.MODE_PLAYER)) }
            contBox.addView(row)
        }
        val chBox = findViewById<LinearLayout>(R.id.channels_list)
        chBox.removeAllViews()
        val chs = Channels.list
        findViewById<View>(R.id.channels_title).visibility = if (chs.isEmpty()) View.GONE else View.VISIBLE
        chs.take(200).forEachIndexed { i, c ->
            val row = LayoutInflater.from(this).inflate(R.layout.item_tv_link, chBox, false)
            row.findViewById<TextView>(R.id.title).text = "📡 ${i + 1}. " + c.name
            row.findViewById<TextView>(R.id.subtitle).text = c.group.ifBlank { UrlUtil.host(c.url) }
            row.setOnClickListener { TvHub.playChannel(i) }
            chBox.addView(row)
        }
    }

    private var lastRecent = ""
    private fun renderRecent() {
        renderLists()
        val items = prefs.list("tv_history")
        val sig = items.joinToString { it.optString("url") }
        if (sig == lastRecent) return
        lastRecent = sig
        val box = findViewById<LinearLayout>(R.id.recent_list)
        box.removeAllViews()
        findViewById<View>(R.id.recent_empty).visibility = if (items.isEmpty()) View.VISIBLE else View.GONE
        for (it in items) {
            val row = LayoutInflater.from(this).inflate(R.layout.item_tv_link, box, false)
            row.findViewById<TextView>(R.id.title).text = it.optString("title").ifBlank { UrlUtil.titleOf(it.optString("url")) }
            row.findViewById<TextView>(R.id.subtitle).text = (if (it.optString("mode") == Protocol.MODE_PLAYER) "▶ " else "🌐 ") + it.optString("url")
            row.setOnClickListener { _ -> TvHub.handle(JSONObject().put("a", "open").put("url", it.optString("url")).put("mode", it.optString("mode"))) }
            box.addView(row)
        }
    }

    // number keys of the TV remote: type a channel number
    private var digits = ""
    private val digitRun = Runnable { val n = digits.toIntOrNull() ?: 0; digits = ""; if (n in 1..Channels.list.size) TvHub.playChannel(n - 1) }
    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean {
        val d = ChannelKeys.digit(event.keyCode)
        if (d >= 0 && Channels.list.isNotEmpty() && currentFocus !is EditText) {
            if (event.action == android.view.KeyEvent.ACTION_DOWN && digits.length < 4) {
                digits += d
                Toast.makeText(this, getString(R.string.live_channel_n, digits), Toast.LENGTH_SHORT).show()
                h.removeCallbacks(digitRun); h.postDelayed(digitRun, 1800)
            }
            return true
        }
        if (event.action == android.view.KeyEvent.ACTION_DOWN && ChannelKeys.isChannelKey(event.keyCode) && Channels.list.isNotEmpty()) {
            TvHub.playChannel(prefs.lastChannel); return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onRemoteCommand(a: String, cmd: JSONObject): Boolean {
        if (a != "text") return false
        val e = currentFocus as? EditText ?: findViewById<EditText>(R.id.url_input).also { it.requestFocus() }
        val t = cmd.optString("t")
        if (t == "\b") { if (e.text.isNotEmpty()) e.text.delete(e.text.length - 1, e.text.length) } else e.text.append(t)
        if (cmd.optBoolean("enter")) findViewById<Button>(R.id.btn_open).performClick()
        return true
    }
    override fun fillStatus(o: JSONObject) { o.put("title", getString(R.string.app_name)) }

    override fun onResume() { super.onResume(); prefs.sp.edit().putBoolean("tv_front", true).apply(); TvHub.screen = this; lastRecent = "-"; lastLists = "-"; h.post(tick) }
    override fun onPause() { super.onPause(); prefs.sp.edit().putBoolean("tv_front", false).apply(); if (TvHub.screen === this) TvHub.screen = null; h.removeCallbacks(tick) }
}
