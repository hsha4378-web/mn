package com.mn.kurdcast.phone

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.tabs.TabLayout
import com.mn.kurdcast.App
import com.mn.kurdcast.BuildConfig
import com.mn.kurdcast.LaunchActivity
import com.mn.kurdcast.Prefs
import com.mn.kurdcast.R
import com.mn.kurdcast.common.Protocol
import com.mn.kurdcast.common.UrlUtil
import com.mn.kurdcast.tv.TvHomeActivity
import org.json.JSONArray
import org.json.JSONObject

/** The phone remote: D-pad, media controls, links, touchpad mouse, TV apps. */
class RemoteActivity : AppCompatActivity() {
    private lateinit var prefs: Prefs
    private val h = Handler(Looper.getMainLooper())
    private var polling = false
    private var inFlight = false
    private var failures = 0
    private var rediscovery: Discovery? = null
    private var status = JSONObject()
    private var seeking = false
    private var lastMediaSig = ""
    private var lastToastErr = 0L

    private val pickVideo = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) sendLocalFile(uri)
    }
    private val pickDevice = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { refreshHeader(); poll() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_remote)
        prefs = Prefs(this)
        prefs.role = LaunchActivity.ROLE_PHONE
        TvClient.init(this)

        setupHeader()
        setupTabs()
        setupNowPlaying()
        setupRemote()
        setupLink()
        setupMouse()
        setupApps()
        refreshHeader()
        if (!TvClient.configured) pickDevice.launch(Intent(this, DevicesActivity::class.java))
        handleIncoming(intent)
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); handleIncoming(intent) }

    /** A link handed over from ShareActivity / PhoneBrowserActivity ("open the link tab with this"). */
    private fun handleIncoming(i: Intent?) {
        val u = i?.getStringExtra("url") ?: return
        findViewById<EditText>(R.id.url_input).setText(u)
        findViewById<TabLayout>(R.id.tabs).getTabAt(1)?.select()
    }

    // ---------- helpers ----------
    private fun buzz(v: View) { if (prefs.vibrate) v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY) }

    private fun send(o: JSONObject, onOk: (() -> Unit)? = null) {
        TvClient.cmd(o) { r -> if (r.optBoolean("ok")) onOk?.invoke() else showErr(r.optString("err")) }
    }

    private fun showErr(err: String) {
        val now = System.currentTimeMillis()
        if (now - lastToastErr < 1500) return
        lastToastErr = now
        val msg = when (err) {
            "accessibility" -> getString(R.string.err_accessibility)
            "background" -> getString(R.string.err_background)
            "auth" -> { pickDevice.launch(Intent(this, DevicesActivity::class.java)); getString(R.string.err_auth) }
            "offline" -> getString(R.string.err_offline)
            "nodevice" -> { pickDevice.launch(Intent(this, DevicesActivity::class.java)); getString(R.string.err_nodevice) }
            "screen" -> getString(R.string.err_screen)
            "notfound" -> getString(R.string.err_app_missing)
            else -> getString(R.string.err_generic, err)
        }
        Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
    }

    private fun bind(id: Int, o: () -> JSONObject) {
        findViewById<View>(id).setOnClickListener { buzz(it); send(o()) }
    }

    private fun key(k: String) = JSONObject().put("a", "key").put("k", k)
    private fun media(m: String, v: Any? = null) = JSONObject().put("a", "media").put("m", m).also { if (v != null) it.put("v", v) }
    private fun web(w: String) = JSONObject().put("a", "web").put("w", w)
    private fun mouse(m: String) = JSONObject().put("a", "mouse").put("m", m)

    /** A button that repeats while held (D-pad, volume). */
    private fun repeating(id: Int, o: () -> JSONObject) {
        val v = findViewById<View>(id)
        var repeat: Runnable? = null
        v.setOnTouchListener { view, e ->
            when (e.actionMasked) {
                android.view.MotionEvent.ACTION_DOWN -> {
                    view.isPressed = true; buzz(view); send(o())
                    repeat = object : Runnable { override fun run() { send(o()); h.postDelayed(this, 120) } }
                    h.postDelayed(repeat!!, 450)
                }
                android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> {
                    view.isPressed = false; repeat?.let { h.removeCallbacks(it) }
                    if (e.actionMasked == android.view.MotionEvent.ACTION_UP) view.performClick()
                }
            }
            true
        }
    }

    // ---------- header ----------
    private fun setupHeader() {
        findViewById<View>(R.id.device_box).setOnClickListener { pickDevice.launch(Intent(this, DevicesActivity::class.java)) }
        findViewById<View>(R.id.conn_banner).setOnClickListener { pickDevice.launch(Intent(this, DevicesActivity::class.java)) }
        findViewById<View>(R.id.btn_menu).setOnClickListener { v -> showMenu(v) }
    }

    private fun refreshHeader() {
        findViewById<TextView>(R.id.device_name).text = TvClient.name ?: getString(R.string.no_device)
    }

    private fun showMenu(anchor: View) {
        val m = PopupMenu(this, anchor)
        m.menu.add(0, 1, 0, R.string.menu_devices)
        m.menu.add(0, 2, 0, R.string.menu_language)
        m.menu.add(0, 3, 0, R.string.menu_volume_keys).apply { isCheckable = true; isChecked = prefs.volumeKeys }
        m.menu.add(0, 4, 0, R.string.menu_vibrate).apply { isCheckable = true; isChecked = prefs.vibrate }
        m.menu.add(0, 5, 0, R.string.menu_ask_share).apply { isCheckable = true; isChecked = prefs.askModeOnShare }
        m.menu.add(0, 6, 0, R.string.menu_stop_file)
        m.menu.add(0, 7, 0, R.string.menu_tv_mode)
        m.menu.add(0, 8, 0, R.string.menu_about)
        m.setOnMenuItemClickListener {
            when (it.itemId) {
                1 -> pickDevice.launch(Intent(this, DevicesActivity::class.java))
                2 -> { val n = if (prefs.language == "en") "ckb" else "en"; prefs.language = n; App.applyLanguage(n) }
                3 -> prefs.volumeKeys = !prefs.volumeKeys
                4 -> prefs.vibrate = !prefs.vibrate
                5 -> prefs.askModeOnShare = !prefs.askModeOnShare
                6 -> FileServer.stop(this)
                7 -> AlertDialog.Builder(this).setMessage(R.string.menu_tv_mode_confirm).setPositiveButton(R.string.yes) { _, _ ->
                    prefs.role = LaunchActivity.ROLE_TV; startActivity(Intent(this, TvHomeActivity::class.java)); finish()
                }.setNegativeButton(R.string.no, null).show()
                8 -> AlertDialog.Builder(this).setTitle(R.string.app_name)
                    .setMessage(getString(R.string.about_text, BuildConfig.VERSION_NAME)).setPositiveButton(R.string.ok, null).show()
            }
            true
        }
        m.show()
    }

    // ---------- tabs ----------
    private val pages = intArrayOf(R.id.page_remote, R.id.page_link, R.id.page_mouse, R.id.page_apps)
    private fun setupTabs() {
        val tabs = findViewById<TabLayout>(R.id.tabs)
        listOf(R.string.tab_remote, R.string.tab_link, R.string.tab_mouse, R.string.tab_apps).forEach { tabs.addTab(tabs.newTab().setText(it)) }
        tabs.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(t: TabLayout.Tab) {
                pages.forEachIndexed { i, id -> findViewById<View>(id).visibility = if (i == t.position) View.VISIBLE else View.GONE }
                prefs.sp.edit().putInt("tab", t.position).apply()
                if (t.position == 3 && appsLoaded.not()) loadApps()
                if (t.position == 1) renderLists()
            }
            override fun onTabUnselected(t: TabLayout.Tab) {}
            override fun onTabReselected(t: TabLayout.Tab) {}
        })
        tabs.getTabAt(prefs.sp.getInt("tab", 0).coerceIn(0, 3))?.select()
        pages.forEachIndexed { i, id -> findViewById<View>(id).visibility = if (i == tabs.selectedTabPosition) View.VISIBLE else View.GONE }
    }

    // ---------- now playing ----------
    private val speeds = doubleArrayOf(0.5, 0.75, 1.0, 1.25, 1.5, 2.0)
    private fun setupNowPlaying() {
        bind(R.id.b_rew30) { media("rel", -30000) }
        bind(R.id.b_rew10) { media("rel", -10000) }
        bind(R.id.b_play) { media("toggle") }
        bind(R.id.b_fwd10) { media("rel", 10000) }
        bind(R.id.b_fwd30) { media("rel", 30000) }
        bind(R.id.b_audio) { media("audio") }
        bind(R.id.b_sub) { media("sub") }
        bind(R.id.b_resize) { media("resize") }
        bind(R.id.b_stop) { media("stop") }
        findViewById<View>(R.id.b_speed).setOnClickListener {
            val names = speeds.map { s -> "${s}x" }.toTypedArray()
            AlertDialog.Builder(this).setTitle(R.string.speed).setItems(names) { _, i -> send(media("speed", speeds[i])) }.show()
        }
        val seek = findViewById<SeekBar>(R.id.seek)
        seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar, p: Int, fromUser: Boolean) {
                if (fromUser) findViewById<TextView>(R.id.time_pos).text = UrlUtil.formatTime(p * 1000L)
            }
            override fun onStartTrackingTouch(sb: SeekBar) { seeking = true }
            override fun onStopTrackingTouch(sb: SeekBar) { seeking = false; send(media("seek", sb.progress * 1000L)) }
        })
    }

    private fun renderStatus(s: JSONObject?) {
        val banner = findViewById<TextView>(R.id.conn_banner)
        val dot = findViewById<View>(R.id.dot)
        if (s == null || !s.optBoolean("ok")) {
            dot.setBackgroundResource(R.drawable.dot_off)
            banner.visibility = View.VISIBLE
            banner.text = getString(if (s?.optString("err") == "auth") R.string.err_auth else if (TvClient.configured) R.string.banner_offline else R.string.err_nodevice)
            findViewById<View>(R.id.now_card).visibility = View.GONE
            return
        }
        status = s
        dot.setBackgroundResource(R.drawable.dot_on)
        banner.visibility = View.GONE
        findViewById<View>(R.id.acc_hint).visibility = if (s.optBoolean("acc")) View.GONE else View.VISIBLE

        val screen = s.optString("screen")
        val hasMedia = screen == Protocol.SCREEN_PLAYER || (screen == Protocol.SCREEN_BROWSER && s.has("dur"))
        val card = findViewById<View>(R.id.now_card)
        card.visibility = if (hasMedia || screen == Protocol.SCREEN_BROWSER) View.VISIBLE else View.GONE
        findViewById<TextView>(R.id.now_title).text = s.optString("title").ifBlank { UrlUtil.titleOf(s.optString("url")) }
        val isPlayer = screen == Protocol.SCREEN_PLAYER
        listOf(R.id.b_audio, R.id.b_sub, R.id.b_resize).forEach { findViewById<View>(it).visibility = if (isPlayer) View.VISIBLE else View.GONE }
        val extra = StringBuilder(if (isPlayer) "🎬 " else "🌐 ")
        extra.append(UrlUtil.host(s.optString("url")))
        if (s.optBoolean("buffering")) extra.append(" · ").append(getString(R.string.buffering))
        s.optString("audio").takeIf { it.isNotBlank() }?.let { extra.append(" · 🔈").append(it) }
        s.optString("sub").takeIf { it.isNotBlank() }?.let { extra.append(" · 💬").append(it) }
        if (s.has("error")) extra.append(" · ⚠ ").append(s.optString("error"))
        findViewById<TextView>(R.id.now_sub).text = extra
        findViewById<Button>(R.id.b_play).text = if (s.optBoolean("playing")) "⏸" else "▶"
        findViewById<Button>(R.id.b_speed).text = "${s.optDouble("speed", 1.0)}x"

        val dur = s.optLong("dur", -1)
        val pos = s.optLong("pos", 0)
        val seek = findViewById<SeekBar>(R.id.seek)
        val timeRow = findViewById<View>(R.id.time_row)
        if (dur > 0 && !s.optBoolean("live")) {
            seek.visibility = View.VISIBLE; timeRow.visibility = View.VISIBLE
            if (!seeking) {
                seek.max = (dur / 1000).toInt()
                seek.progress = (pos / 1000).toInt()
                findViewById<TextView>(R.id.time_pos).text = UrlUtil.formatTime(pos)
            }
            findViewById<TextView>(R.id.time_dur).text = UrlUtil.formatTime(dur)
        } else {
            seek.visibility = View.GONE; timeRow.visibility = if (s.optBoolean("live")) View.VISIBLE else View.GONE
            findViewById<TextView>(R.id.time_pos).text = if (s.optBoolean("live")) getString(R.string.live) else ""
            findViewById<TextView>(R.id.time_dur).text = ""
        }
        renderFound(s.optJSONArray("media"), screen == Protocol.SCREEN_BROWSER)
        findViewById<Button>(R.id.w_cursor).text = getString(if (s.optBoolean("cursor", true)) R.string.w_cursor_hide else R.string.w_cursor_show)
        findViewById<Button>(R.id.w_desktop).text = getString(if (s.optBoolean("desktop")) R.string.w_mobile else R.string.w_desktop)
    }

    // ---------- polling ----------
    private val pollTask = object : Runnable {
        override fun run() { poll(); if (polling) h.postDelayed(this, 1000) }
    }

    private fun poll() {
        if (inFlight || !TvClient.configured) { if (!TvClient.configured) renderStatus(null); return }
        inFlight = true
        TvClient.async {
            val s = TvClient.status()
            TvClient.ui {
                inFlight = false
                if (s == null) { failures++; if (failures == 3) rediscover() } else failures = 0
                renderStatus(s)
            }
        }
    }

    /** The TV got a new IP from the router: find it again by its id. */
    private fun rediscover() {
        val id = TvClient.id ?: return
        rediscovery?.stop()
        rediscovery = Discovery(this) { d -> if (d.id == id && d.host != TvClient.host) { TvClient.updateHost(d.host); poll() } }.also { it.start() }
        h.postDelayed({ rediscovery?.stop(); rediscovery = null }, 10000)
    }

    override fun onResume() {
        super.onResume()
        polling = true
        refreshHeader()
        h.post(pollTask)
    }

    override fun onPause() {
        super.onPause()
        polling = false
        h.removeCallbacks(pollTask)
    }

    override fun onDestroy() { rediscovery?.stop(); super.onDestroy() }

    // ---------- remote tab ----------
    private fun setupRemote() {
        repeating(R.id.d_up) { key("up") }
        repeating(R.id.d_down) { key("down") }
        repeating(R.id.d_left) { key("left") }
        repeating(R.id.d_right) { key("right") }
        bind(R.id.d_ok) { key("ok") }
        bind(R.id.k_back) { key("back") }
        bind(R.id.k_home) { key("home") }
        bind(R.id.k_menu) { key("menu") }
        repeating(R.id.v_down) { JSONObject().put("a", "vol").put("v", "down") }
        repeating(R.id.v_up) { JSONObject().put("a", "vol").put("v", "up") }
        bind(R.id.v_mute) { JSONObject().put("a", "vol").put("v", "mute") }
        bind(R.id.k_recents) { key("recents") }
        bind(R.id.k_notif) { key("notifications") }
        bind(R.id.k_settings) { JSONObject().put("a", "settings") }
        bind(R.id.k_power) { key("power") }
        bind(R.id.k_tvapp) { JSONObject().put("a", "close") }
        bind(R.id.kb_backspace) {
            if (status.optString("screen") == Protocol.SCREEN_BROWSER) key("backspace") else JSONObject().put("a", "text").put("t", "\b")
        }
        bind(R.id.kb_enter) { JSONObject().put("a", "text").put("t", "").put("enter", true) }
        val input = findViewById<EditText>(R.id.kb_input)
        val sendText = {
            val t = input.text.toString()
            if (t.isNotEmpty()) send(JSONObject().put("a", "text").put("t", t)) { input.setText("") }
        }
        findViewById<View>(R.id.kb_send).setOnClickListener { buzz(it); sendText() }
        input.setOnEditorActionListener { _, id, _ -> if (id == EditorInfo.IME_ACTION_SEND) { sendText(); true } else false }
    }

    // ---------- link tab ----------
    private fun setupLink() {
        val input = findViewById<EditText>(R.id.url_input)
        findViewById<View>(R.id.btn_paste).setOnClickListener {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            val t = cm.primaryClip?.getItemAt(0)?.coerceToText(this)?.toString()
            val u = UrlUtil.extractUrl(t)
            if (u != null) input.setText(u) else Toast.makeText(this, R.string.link_no_clip, Toast.LENGTH_SHORT).show()
        }
        findViewById<View>(R.id.btn_play_auto).setOnClickListener { openLink(Protocol.MODE_AUTO) }
        findViewById<View>(R.id.btn_player).setOnClickListener { openLink(Protocol.MODE_PLAYER) }
        findViewById<View>(R.id.btn_browser).setOnClickListener { openLink(Protocol.MODE_BROWSER) }
        findViewById<View>(R.id.btn_fav).setOnClickListener {
            val u = UrlUtil.normalize(input.text.toString())
            if (u.isBlank()) return@setOnClickListener
            val added = prefs.toggleFavorite(u, UrlUtil.titleOf(u), Protocol.MODE_AUTO)
            Toast.makeText(this, if (added) R.string.fav_added else R.string.fav_removed, Toast.LENGTH_SHORT).show()
            renderLists()
        }
        val adv = findViewById<CheckBox>(R.id.adv_toggle)
        adv.setOnCheckedChangeListener { _, c -> findViewById<View>(R.id.adv_box).visibility = if (c) View.VISIBLE else View.GONE }
        findViewById<View>(R.id.btn_file).setOnClickListener { pickVideo.launch("video/*") }
        findViewById<View>(R.id.btn_phone_browser).setOnClickListener {
            startActivity(Intent(this, PhoneBrowserActivity::class.java).putExtra("url", input.text.toString()))
        }
        findViewById<View>(R.id.btn_clear_history).setOnClickListener { prefs.saveList("history", emptyList()); renderLists() }
        input.setOnEditorActionListener { _, id, _ -> if (id == EditorInfo.IME_ACTION_GO) { openLink(Protocol.MODE_AUTO); true } else false }
        renderLists()
    }

    private fun openLink(mode: String, url: String? = null, title: String? = null) {
        val raw = url ?: findViewById<EditText>(R.id.url_input).text.toString()
        val u = UrlUtil.normalize(UrlUtil.extractUrl(raw) ?: raw)
        if (u.isBlank()) { Toast.makeText(this, R.string.link_empty, Toast.LENGTH_SHORT).show(); return }
        val o = JSONObject().put("a", "open").put("url", u).put("mode", mode)
        if (title != null) o.put("title", title)
        if (url == null && findViewById<CheckBox>(R.id.adv_toggle).isChecked) {
            findViewById<EditText>(R.id.referer_input).text.toString().trim().takeIf { it.isNotEmpty() }?.let { o.put("referer", UrlUtil.normalize(it)) }
            findViewById<EditText>(R.id.sub_input).text.toString().trim().takeIf { it.isNotEmpty() }?.let { o.put("sub", UrlUtil.normalize(it)) }
            if (findViewById<CheckBox>(R.id.desktop_ua).isChecked) o.put("ua", Protocol.DESKTOP_UA)
        }
        send(o) {
            Toast.makeText(this, R.string.link_sent, Toast.LENGTH_SHORT).show()
            prefs.addHistory(u, title ?: UrlUtil.titleOf(u), mode)
            renderLists()
        }
    }

    private fun sendLocalFile(uri: Uri) {
        val r = FileServer.share(this, uri)
        if (r == null) { Toast.makeText(this, R.string.err_no_wifi, Toast.LENGTH_LONG).show(); return }
        send(JSONObject().put("a", "open").put("url", r.first).put("title", r.second).put("mode", Protocol.MODE_PLAYER)) {
            Toast.makeText(this, getString(R.string.file_playing, r.second), Toast.LENGTH_LONG).show()
        }
    }

    private fun renderLists() {
        fill(findViewById(R.id.fav_list), findViewById(R.id.fav_empty), prefs.favorites(), true)
        fill(findViewById(R.id.history_list), null, prefs.list("history"), false)
    }

    private fun fill(box: LinearLayout, empty: View?, items: List<JSONObject>, fav: Boolean) {
        box.removeAllViews()
        empty?.visibility = if (items.isEmpty()) View.VISIBLE else View.GONE
        for (it in items) {
            val u = it.optString("url")
            val row = LayoutInflater.from(this).inflate(R.layout.item_link, box, false)
            row.findViewById<TextView>(R.id.title).text = (if (fav) "⭐ " else "") + it.optString("title").ifBlank { UrlUtil.titleOf(u) }
            row.findViewById<TextView>(R.id.subtitle).text = u
            row.setOnClickListener { _ -> openLink(it.optString("mode", Protocol.MODE_AUTO).ifBlank { Protocol.MODE_AUTO }, u, it.optString("title")) }
            row.setOnLongClickListener { _ ->
                val opts = arrayOf(getString(R.string.open_player), getString(R.string.open_browser), getString(R.string.edit_link),
                    getString(if (prefs.isFavorite(u)) R.string.fav_remove else R.string.fav_add), getString(R.string.copy_link), getString(R.string.delete))
                AlertDialog.Builder(this).setTitle(it.optString("title")).setItems(opts) { _, w ->
                    when (w) {
                        0 -> openLink(Protocol.MODE_PLAYER, u)
                        1 -> openLink(Protocol.MODE_BROWSER, u)
                        2 -> { findViewById<EditText>(R.id.url_input).setText(u) }
                        3 -> { prefs.toggleFavorite(u, it.optString("title"), it.optString("mode")); renderLists() }
                        4 -> (getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(android.content.ClipData.newPlainText("url", u))
                        5 -> {
                            val key = if (fav) "favorites" else "history"
                            prefs.saveList(key, prefs.list(key).filter { x -> x.optString("url") != u }); renderLists()
                        }
                    }
                }.show()
                true
            }
            box.addView(row)
        }
    }

    // ---------- mouse tab ----------
    private fun setupMouse() {
        val pad = findViewById<TouchpadView>(R.id.touchpad)
        pad.listener = object : TouchpadView.Listener {
            override fun onMove(dx: Float, dy: Float) = TvClient.cmd(mouse("move").put("dx", dx.toDouble()).put("dy", dy.toDouble()))
            override fun onClick() = send(mouse("click"))
            override fun onLongClick() = send(mouse("long"))
            override fun onScroll(dy: Float) = TvClient.cmd(mouse("scroll").put("dy", dy.toDouble() * 3))
        }
        bind(R.id.m_click) { mouse("click") }
        bind(R.id.m_long) { mouse("long") }
        repeating(R.id.m_scroll_up) { mouse("scroll").put("dy", -400) }
        repeating(R.id.m_scroll_down) { mouse("scroll").put("dy", 400) }
        bind(R.id.w_back) { web("back") }
        bind(R.id.w_forward) { web("forward") }
        bind(R.id.w_reload) { web("reload") }
        bind(R.id.w_desktop) { web("desktop") }
        bind(R.id.w_zoomin) { web("zoomin") }
        bind(R.id.w_zoomout) { web("zoomout") }
        bind(R.id.w_cursor) { mouse("toggle") }
        bind(R.id.w_fullscreen) { web("fullscreen") }
        bind(R.id.w_top) { web("top") }
    }

    private fun renderFound(arr: JSONArray?, browser: Boolean) {
        val sig = (arr?.toString() ?: "") + browser
        if (sig == lastMediaSig) return
        lastMediaSig = sig
        val box = findViewById<LinearLayout>(R.id.found_list)
        box.removeAllViews()
        val n = arr?.length() ?: 0
        findViewById<TextView>(R.id.found_title).text = if (browser) getString(R.string.found_title, n) else getString(R.string.found_none_browser)
        for (i in n - 1 downTo 0) {
            val o = arr!!.getJSONObject(i)
            val row = LayoutInflater.from(this).inflate(R.layout.item_link, box, false)
            row.findViewById<TextView>(R.id.title).text = "▶ " + o.optString("kind") + " · " + UrlUtil.titleOf(o.optString("url"))
            row.findViewById<TextView>(R.id.subtitle).text = o.optString("url")
            row.setOnClickListener { send(web("play").put("i", i)) }
            box.addView(row)
        }
    }

    // ---------- apps tab ----------
    private var appsLoaded = false
    private val icons = LruCache<String, Bitmap>(120)
    private var apps = JSONArray()

    private fun setupApps() {
        val grid = findViewById<RecyclerView>(R.id.apps_grid)
        grid.layoutManager = GridLayoutManager(this, 3)
        grid.adapter = AppsAdapter()
        findViewById<View>(R.id.btn_refresh_apps).setOnClickListener { loadApps() }
    }

    private fun loadApps() {
        if (!TvClient.configured) return
        val empty = findViewById<TextView>(R.id.apps_empty)
        empty.visibility = View.VISIBLE
        empty.setText(R.string.loading)
        val base = TvClient.base; val tok = TvClient.token
        TvClient.async {
            val r = try { Http.request("$base/api/apps", null, tok, 6000).json() } catch (e: Exception) { null }
            TvClient.ui {
                if (r?.optBoolean("ok") == true) {
                    apps = r.optJSONArray("apps") ?: JSONArray(); appsLoaded = true
                    empty.visibility = if (apps.length() == 0) View.VISIBLE else View.GONE
                    empty.setText(R.string.apps_none)
                } else empty.setText(R.string.err_offline)
                findViewById<RecyclerView>(R.id.apps_grid).adapter?.notifyDataSetChanged()
            }
        }
    }

    private inner class AppsAdapter : RecyclerView.Adapter<AppsAdapter.VH>() {
        inner class VH(v: View) : RecyclerView.ViewHolder(v) {
            val icon: ImageView = v.findViewById(R.id.icon)
            val label: TextView = v.findViewById(R.id.label)
        }
        override fun onCreateViewHolder(p: ViewGroup, t: Int) = VH(LayoutInflater.from(p.context).inflate(R.layout.item_app, p, false))
        override fun getItemCount() = apps.length()
        override fun onBindViewHolder(vh: VH, pos: Int) {
            val a = apps.getJSONObject(pos)
            val pkg = a.optString("pkg")
            vh.label.text = a.optString("label")
            vh.itemView.setOnClickListener { buzz(it); send(JSONObject().put("a", "launch").put("pkg", pkg)) }
            vh.icon.tag = pkg
            val cached = icons.get(pkg)
            if (cached != null) { vh.icon.setImageBitmap(cached); return }
            vh.icon.setImageResource(R.drawable.ic_cast)
            val base = TvClient.base; val tok = TvClient.token
            TvClient.async {
                val b = Http.bytes("$base/api/icon?pkg=${Uri.encode(pkg)}", tok)?.let { BitmapFactory.decodeByteArray(it, 0, it.size) } ?: return@async
                icons.put(pkg, b)
                TvClient.ui { if (vh.icon.tag == pkg) vh.icon.setImageBitmap(b) }
            }
        }
    }

    // ---------- phone volume keys → TV volume ----------
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (prefs.volumeKeys && TvClient.configured && status.optBoolean("ok")) {
            val v = when (event.keyCode) { KeyEvent.KEYCODE_VOLUME_UP -> "up"; KeyEvent.KEYCODE_VOLUME_DOWN -> "down"; else -> null }
            if (v != null) {
                if (event.action == KeyEvent.ACTION_DOWN) TvClient.cmd(JSONObject().put("a", "vol").put("v", v))
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }
}
