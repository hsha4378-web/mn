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
import android.os.Build
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.button.MaterialButton
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.materialswitch.MaterialSwitch
import com.mn.kurdcast.App
import com.mn.kurdcast.BuildConfig
import com.mn.kurdcast.LaunchActivity
import com.mn.kurdcast.Prefs
import com.mn.kurdcast.R
import com.mn.kurdcast.common.M3u
import com.mn.kurdcast.common.Protocol
import com.mn.kurdcast.common.Site
import com.mn.kurdcast.common.UrlUtil
import com.mn.kurdcast.common.VideoInfo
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
    companion object {
        /** On screen now: an update in the background waits. */
        @Volatile var visible = false
    }
    private var lastToastErr = 0L

    private val pickVideo = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) sendLocalFile(uri)
    }
    /** A subtitle file on the phone: served to the TV, then loaded by its player or put in the link form. */
    private var subToField = false
    private val pickSub = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri == null) return@registerForActivityResult
        val r = FileServer.share(this, uri)
        if (r == null) { Toast.makeText(this, R.string.err_no_wifi, Toast.LENGTH_LONG).show(); return@registerForActivityResult }
        if (subToField) {
            findViewById<EditText>(R.id.sub_input).setText(r.first)
            Toast.makeText(this, getString(R.string.sub_file_ready, r.second), Toast.LENGTH_SHORT).show()
        } else send(media("subfile").put("url", r.first)) { Toast.makeText(this, getString(R.string.sub_file_sent, r.second), Toast.LENGTH_SHORT).show() }
    }
    private val pickDevice = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        refreshHeader(); sitesSynced = false; TvClient.disconnect(true); TvClient.connect(); poll()
    }
    private var voiceTarget: ((String) -> Unit)? = null
    private val voice = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val text = r.data?.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (r.resultCode == RESULT_OK && !text.isNullOrBlank()) voiceTarget?.invoke(text)
    }
    private val pickM3u = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) TvClient.async {
            val text = try { contentResolver.openInputStream(uri)?.use { com.mn.kurdcast.common.Subs.decode(it.readBytes()) } } catch (e: Exception) { null }
            TvClient.ui { importChannels(text) }
        }
    }
    private val notifPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }
    private var sitesSynced = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_remote)
        prefs = Prefs(this)
        prefs.role = LaunchActivity.ROLE_PHONE
        TvClient.init(this)
        AutoUpdateJob.schedule(this)

        setupHeader()
        setupNav()
        setupHome()
        setupSettings()
        setupNowPlaying()
        setupRemote()
        setupLink()
        setupMouse()
        setupApps()
        setupChannels()
        setupExtras()
        refreshHeader()
        if (android.os.Build.VERSION.SDK_INT >= 33 && prefs.notifRemote &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED)
            notifPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        if (!TvClient.configured) pickDevice.launch(Intent(this, DevicesActivity::class.java))
        handleIncoming(intent)
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); handleIncoming(intent) }

    /** A link handed over from ShareActivity / PhoneBrowserActivity ("open the link tab with this"). */
    private fun handleIncoming(i: Intent?) {
        val u = i?.getStringExtra("url") ?: return
        findViewById<EditText>(R.id.url_input).setText(u)
        selectTab(1)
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
            "background", "notshown" -> { tvHelp(err); return }
            "auth" -> { pickDevice.launch(Intent(this, DevicesActivity::class.java)); getString(R.string.err_auth) }
            "offline" -> getString(R.string.err_offline)
            "nodevice" -> { pickDevice.launch(Intent(this, DevicesActivity::class.java)); getString(R.string.err_nodevice) }
            "screen" -> getString(R.string.err_screen)
            "notfound" -> getString(R.string.err_app_missing)
            "install_perm" -> { tvHelpText(R.string.update_perm); return }
            "abi" -> { tvHelpText(R.string.update_abi); return }
            "same_version" -> getString(R.string.update_same)
            "busy" -> getString(R.string.update_busy)
            else -> getString(R.string.err_generic, err)
        }
        Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
    }

    /** The TV did not show the page: explain what to do on the TV. */
    private fun tvHelp(err: String) {
        if (isFinishing) return
        AlertDialog.Builder(this)
            .setTitle(R.string.err_tv_title)
            .setMessage(if (err == "background") R.string.err_background else R.string.err_notshown)
            .setPositiveButton(R.string.ok, null)
            .setNeutralButton(R.string.menu_diag) { _, _ -> startActivity(Intent(this, DiagnosticsActivity::class.java)) }
            .show()
    }

    private fun tvHelpText(msg: Int) {
        if (isFinishing) return
        AlertDialog.Builder(this).setTitle(R.string.update_title).setMessage(msg).setPositiveButton(R.string.ok, null).show()
    }

    // ---------- updating the TV's KurdCast from this phone ----------
    /** The new version goes to the TV: over ADB (no question on the TV), or the TV downloads it from this phone and installs it. */
    private fun updateTv(force: Boolean) {
        if (adbUpdate != null) return
        val show = { t: String -> adbUpdate = t; findViewById<Button>(R.id.b_update_tv).run { text = t; visibility = View.VISIBLE } }
        if (!prefs.adbOk || prefs.adbAddr.isEmpty()) { show(getString(R.string.update_started)); updateTvByLink(force); return }
        val started = TvAdb.install(this, prefs.adbAddr, { p -> show(if (p < 100) getString(R.string.adb_sending, p) else getString(R.string.update_installing)) }) { e ->
            if (isFinishing || isDestroyed) return@install
            if (e == null || e.kind == "install" || e.kind == "abi") hideTvUpdate()
            when {
                e == null -> Toast.makeText(this, R.string.adb_updated, Toast.LENGTH_LONG).show()
                e.kind == "abi" -> tvHelpText(R.string.update_abi)
                e.kind == "install" -> AlertDialog.Builder(this).setTitle(R.string.update_title).setMessage(getString(R.string.update_error, e.message)).setPositiveButton(R.string.ok, null).show()
                else -> updateTvByLink(force) // ADB is off now
            }
        }
        if (started) show(getString(R.string.update_started)) else Toast.makeText(this, R.string.update_busy, Toast.LENGTH_SHORT).show()
    }
    private var adbUpdate: String? = null
    private fun hideTvUpdate() { adbUpdate = null; findViewById<View>(R.id.b_update_tv).visibility = View.GONE }

    private fun updateTvByLink(force: Boolean) {
        val said = status.optJSONArray("abis")
        // versions before 2.8 do not say; the 32-bit APK runs on nearly every box
        val tvAbis = if (said != null && said.length() > 0) List(said.length()) { said.optString(it) } else listOf("armeabi-v7a")
        val app = applicationContext
        Thread {
            val f = SelfUpdate.forTv(app, tvAbis)
            val abis = if (f != null) JSONArray(SelfUpdate.abisOf(f.file).toList()) else null
            TvClient.ui {
                if (isFinishing || isDestroyed) return@ui
                hideTvUpdate()
                if (f == null) { tvHelpText(R.string.update_abi); return@ui }
                val r = FileServer.share(this, Uri.fromFile(f.file), "kurdcast.apk")
                if (r == null) { Toast.makeText(this, R.string.err_no_wifi, Toast.LENGTH_LONG).show(); return@ui }
                send(JSONObject().put("a", "update").put("url", r.first).put("ver", f.code).put("force", force).put("abis", abis)) {
                    Toast.makeText(this, R.string.update_started, Toast.LENGTH_LONG).show()
                }
            }
        }.start()
    }

    /** After this phone was updated: the TV gets the same version by itself, once; asks first while something plays. */
    private fun autoUpdateTv(s: JSONObject) {
        val v = s.optInt("ver")
        if (!prefs.autoUpdate || v !in 1 until BuildConfig.VERSION_CODE || s.has("update") || prefs.sp.getInt("tv_update_tried", 0) >= BuildConfig.VERSION_CODE) return
        prefs.sp.edit().putInt("tv_update_tried", BuildConfig.VERSION_CODE).apply()
        val screen = s.optString("screen")
        if (screen != Protocol.SCREEN_PLAYER && screen != Protocol.SCREEN_BROWSER) { updateTv(false); return }
        AlertDialog.Builder(this).setTitle(R.string.update_title).setMessage(getString(R.string.auto_tv_ask, BuildConfig.VERSION_NAME))
            .setPositiveButton(R.string.yes) { _, _ -> updateTv(false) }.setNegativeButton(R.string.later, null).show()
    }

    // ---------- updating this phone's KurdCast from Downloads ----------
    private var scanning = false
    private var installing: SelfUpdate.Found? = null
    private val readPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) checkDownloads(true) }

    private fun askDownloads() {
        AlertDialog.Builder(this).setTitle(R.string.self_title).setMessage(R.string.self_perm)
            .setPositiveButton(R.string.self_allow) { _, _ ->
                if (android.os.Build.VERSION.SDK_INT >= 30) {
                    try { startActivity(Intent(android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:$packageName"))) }
                    catch (e: Exception) { try { startActivity(Intent(android.provider.Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)) } catch (x: Exception) { } }
                } else if (android.os.Build.VERSION.SDK_INT >= 23) readPermission.launch(android.Manifest.permission.READ_EXTERNAL_STORAGE)
            }.setNegativeButton(R.string.later, null).show()
    }

    /** Looks on the internet, and in Download when allowed. [asked]: the user pressed "look now", so also say when there is nothing. */
    private fun checkDownloads(asked: Boolean) {
        if (scanning || !asked && (installing != null || !prefs.autoUpdate)) return
        if (!asked && (TvClient.hold || ListenService.running)) return // the phone is playing the film's sound
        val now = android.os.SystemClock.elapsedRealtime()
        val net = asked || lastOnline == 0L || now - lastOnline > 10 * 60_000
        val files = SelfUpdate.canRead(this)
        if (!net && !files) return
        if (net) lastOnline = now
        if (asked) Toast.makeText(this, R.string.self_looking, Toast.LENGTH_SHORT).show()
        scanning = true
        val app = applicationContext
        Thread {
            val local = try { if (files) SelfUpdate.find(app, asked) else null } catch (e: Exception) { null }
            var err: String? = null
            val online = try {
                if (net) SelfUpdate.online(app) { p -> if (p % 10 == 0) TvClient.ui { if (polling) phoneProgress(p) } } else null
            } catch (e: Exception) { err = e.message ?: e.javaClass.simpleName; com.mn.kurdcast.common.Diag.log("update", "download: $err"); null }
            val f = listOfNotNull(online, local).maxByOrNull { it.code }?.takeIf { asked || it.code !in SelfUpdate.declined }
            TvClient.ui {
                scanning = false
                if (isFinishing || isDestroyed) return@ui
                phoneProgress(-1)
                if (!polling) { if (f != null) lastOnline = 0L; return@ui } // left the app meanwhile: goes on next time
                if (f != null) installSelf(f, asked)
                else if (asked) Toast.makeText(this, if (err != null) getString(R.string.self_error, err) else getString(R.string.self_none, BuildConfig.VERSION_NAME), Toast.LENGTH_LONG).show()
            }
        }.start()
    }
    private fun phoneProgress(p: Int) {
        findViewById<TextView>(R.id.self_progress).apply {
            visibility = if (p in 0..99) View.VISIBLE else View.GONE
            text = getString(R.string.self_downloading, p)
        }
    }

    private fun installSelf(f: SelfUpdate.Found, asked: Boolean) {
        if (!com.mn.kurdcast.tv.Updater.canInstall(this)) {
            SelfUpdate.declined.add(f.code)
            AlertDialog.Builder(this).setTitle(getString(R.string.self_found, f.name)).setMessage(R.string.self_install_perm)
                .setPositiveButton(R.string.self_allow) { _, _ -> waitingInstall = f; com.mn.kurdcast.tv.Updater.openInstallSetting(this) }
                .setNegativeButton(R.string.later, null).show()
            return
        }
        installing = f
        Toast.makeText(this, getString(R.string.self_installing, f.name), Toast.LENGTH_LONG).show()
        com.mn.kurdcast.tv.Updater.onState = { o ->
            if (o.optString("state") == "error") TvClient.ui {
                installing = null; SelfUpdate.declined.add(f.code)
                // code 3: the user pressed Cancel
                if (o.optInt("code") != 3 && !isFinishing) AlertDialog.Builder(this).setTitle(R.string.self_title)
                    .setMessage(getString(R.string.self_error, o.optString("msg"))).setPositiveButton(R.string.ok, null).show()
            }
        }
        if (!com.mn.kurdcast.tv.Updater.startFile(this, f.file)) installing = null
    }
    private var waitingInstall: SelfUpdate.Found? = null
    private var lastOnline = 0L

    // ---------- opening KurdCast on the TV over ADB ----------
    private fun askAdb() {
        val input = EditText(this).apply {
            hint = "192.168.1.20"
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_URI
            setText(prefs.adbAddr.ifEmpty { TvClient.host ?: "" })
        }
        val box = LinearLayout(this).apply {
            val p = (20 * resources.displayMetrics.density).toInt()
            setPadding(p, p / 2, p, 0); addView(input, LinearLayout.LayoutParams(-1, -2))
        }
        AlertDialog.Builder(this).setTitle(R.string.adb_ip_title).setMessage(R.string.adb_ip_msg).setView(box)
            .setPositiveButton(R.string.adb_save_open) { _, _ ->
                val a = com.mn.kurdcast.common.Adb.parseAddress(input.text.toString())
                if (a == null) { Toast.makeText(this, R.string.adb_bad_ip, Toast.LENGTH_LONG).show(); return@setPositiveButton }
                val addr = if (a.second == com.mn.kurdcast.common.Adb.PORT) a.first else a.first + ":" + a.second
                if (addr != prefs.adbAddr) prefs.adbAddr = addr
                if (settingsOpen) renderSettings()
                openOnTv(false)
            }.setNegativeButton(R.string.cancel, null).show()
    }

    /** [quiet]: started by itself when the app opened, so nothing is said when the box is simply off. */
    private fun openOnTv(quiet: Boolean) {
        if (prefs.adbAddr.isEmpty()) { if (!quiet) askAdb(); return }
        var wait: AlertDialog? = null
        val b = findViewById<Button>(R.id.b_open_tv)
        val started = TvAdb.start(this, prefs.adbAddr, onAsk = {
            if (!isFinishing) wait = AlertDialog.Builder(this).setTitle(R.string.adb_ask_title).setMessage(R.string.adb_ask).setPositiveButton(R.string.ok, null).show()
        }) { e ->
            if (isFinishing || isDestroyed) return@start
            wait?.dismiss()
            b.isEnabled = true; b.setText(R.string.adb_open)
            if (e == null) {
                Toast.makeText(this, R.string.adb_opened, Toast.LENGTH_SHORT).show()
                if (settingsOpen) renderSettings()
                TvClient.connect(); poll()
            } else if (!quiet) AlertDialog.Builder(this).setTitle(R.string.adb_failed).setMessage(when (e.kind) {
                "refused" -> getString(R.string.adb_e_refused)
                "timeout" -> getString(R.string.adb_e_timeout, prefs.adbAddr)
                "tls" -> getString(R.string.adb_e_tls)
                "denied" -> getString(R.string.adb_e_denied)
                "missing" -> getString(R.string.adb_e_missing)
                else -> getString(R.string.adb_e_other, e.message)
            }).setPositiveButton(R.string.ok, null).setNeutralButton(R.string.adb_change_ip) { _, _ -> askAdb() }.show()
        }
        if (started) { b.isEnabled = false; b.setText(R.string.adb_opening) }
        else if (!quiet) Toast.makeText(this, R.string.adb_opening, Toast.LENGTH_SHORT).show()
    }
    private var autoOpened = false

    private var lastUpdateState = ""

    private fun renderUpdate(s: JSONObject) {
        if (adbUpdate != null) return
        val b = findViewById<Button>(R.id.b_update_tv)
        val tvVer = s.optInt("ver")
        val u = s.optJSONObject("update")
        val st = u?.optString("state").orEmpty()
        when {
            st == "download" -> b.text = getString(R.string.update_download, u!!.optInt("pct").coerceAtLeast(0))
            st == "install" -> b.text = getString(R.string.update_installing)
            st == "confirm" -> b.text = getString(R.string.update_confirm)
            st == "error" -> b.text = getString(R.string.update_error, u!!.optString("msg"))
            tvVer in 1 until BuildConfig.VERSION_CODE -> b.text = getString(R.string.update_available, s.optString("verName"), BuildConfig.VERSION_NAME)
            else -> b.text = ""
        }
        if (st != lastUpdateState) {
            lastUpdateState = st
            if (st == "confirm") Toast.makeText(this, R.string.update_confirm_toast, Toast.LENGTH_LONG).show()
        }
        b.visibility = if (b.text.isNullOrEmpty() || (st == "" && tvVer >= BuildConfig.VERSION_CODE)) View.GONE else View.VISIBLE
        b.setOnClickListener {
            when (st) {
                "confirm" -> send(key("ok"))
                "download", "install" -> {}
                else -> updateTv(st == "error")
            }
        }
    }

    private var volToast: Toast? = null

    /** "🔊 TV 9 / 15" with a bar, so the phone's keys feel like the TV's own. */
    private fun showTvVolume(r: JSONObject) {
        if (!r.has("vol")) return
        val v = r.optInt("vol"); val max = r.optInt("volMax").coerceAtLeast(1)
        val bar = "▮".repeat((v * 10 + max / 2) / max) + "▯".repeat(10 - (v * 10 + max / 2) / max)
        val text = getString(R.string.tv_volume, v, max) + "\n" + bar + if (r.optBoolean("fixed")) "\n" + getString(R.string.tv_volume_fixed) else ""
        volToast?.cancel()
        volToast = Toast.makeText(this, text, Toast.LENGTH_SHORT).also { it.show() }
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
        findViewById<View>(R.id.btn_menu).setOnClickListener { showSettings(true) }
    }

    private fun refreshHeader() {
        findViewById<TextView>(R.id.device_name).text = TvClient.name ?: getString(R.string.no_device)
    }

    // ---------- sections (bottom navigation) ----------
    private val navPages = intArrayOf(R.id.page_home, R.id.page_link, R.id.page_player, R.id.page_remote, R.id.page_tv)
    private val navIds = intArrayOf(R.id.nav_home, R.id.nav_browse, R.id.nav_player, R.id.nav_remote, R.id.nav_tv)
    private var curPage = 0
    private var settingsOpen = false
    private var tvSegment = 0
    private val settingsBack = object : androidx.activity.OnBackPressedCallback(false) {
        override fun handleOnBackPressed() { showSettings(false) }
    }

    private fun setupNav() {
        val nav = findViewById<BottomNavigationView>(R.id.bottom_nav)
        nav.setOnItemSelectedListener { item -> showPage(navIds.indexOf(item.itemId).coerceAtLeast(0)); true }
        nav.setOnItemReselectedListener { showSettings(false) }
        onBackPressedDispatcher.addCallback(this, settingsBack)
        val start = prefs.sp.getInt("tab", 0).coerceIn(0, 4)
        nav.selectedItemId = navIds[start]
        showPage(start)

        val tvGroup = findViewById<MaterialButtonToggleGroup>(R.id.tv_mode_group)
        tvGroup.addOnButtonCheckedListener { _, id, checked -> if (checked) showTvSegment(if (id == R.id.tv_seg_apps) 1 else 0) }
        tvGroup.check(if (prefs.sp.getInt("tv_seg", 0) == 1) R.id.tv_seg_apps else R.id.tv_seg_channels)
    }

    private fun showPage(i: Int) {
        curPage = i
        showSettings(false)
        navPages.forEachIndexed { k, id -> findViewById<View>(id).visibility = if (k == i) View.VISIBLE else View.GONE }
        prefs.sp.edit().putInt("tab", i).apply()
        if (i == 0 || i == 1) { renderLists(); loadTvLists() }
        if (i == 4 && tvSegment == 1 && !appsLoaded) loadApps()
        updateMini()
    }

    private fun selectTab(i: Int) { findViewById<BottomNavigationView>(R.id.bottom_nav).selectedItemId = navIds[i] }

    private fun showTvSegment(seg: Int) {
        tvSegment = seg
        prefs.sp.edit().putInt("tv_seg", seg).apply()
        findViewById<View>(R.id.page_channels).visibility = if (seg == 0) View.VISIBLE else View.GONE
        findViewById<View>(R.id.page_apps).visibility = if (seg == 1) View.VISIBLE else View.GONE
        if (seg == 1 && !appsLoaded && curPage == 4) loadApps()
    }

    private fun openTvSegment(seg: Int) {
        findViewById<MaterialButtonToggleGroup>(R.id.tv_mode_group).check(if (seg == 1) R.id.tv_seg_apps else R.id.tv_seg_channels)
        selectTab(4)
        showTvSegment(seg)
    }

    // ---------- home ----------
    private fun setupHome() {
        findViewById<View>(R.id.b_open_tv).setOnClickListener { buzz(it); openOnTv(false) }
        findViewById<View>(R.id.home_tv_card).setOnClickListener {
            if (status.optBoolean("ok")) selectTab(3) else pickDevice.launch(Intent(this, DevicesActivity::class.java))
        }
        findViewById<View>(R.id.home_now).setOnClickListener { selectTab(2) }
        bind(R.id.home_now_play) { media("toggle") }
        findViewById<View>(R.id.mini_player).setOnClickListener { selectTab(2) }
        bind(R.id.mini_play) { media("toggle") }
        findViewById<View>(R.id.player_go_browse).setOnClickListener { selectTab(1) }
        findViewById<View>(R.id.q_link).setOnClickListener { selectTab(1); focusField(R.id.url_input) }
        findViewById<View>(R.id.q_sites).setOnClickListener { selectTab(1) }
        findViewById<View>(R.id.q_file).setOnClickListener { pickVideo.launch("video/*") }
        findViewById<View>(R.id.q_channels).setOnClickListener { openTvSegment(0) }
        findViewById<View>(R.id.q_apps).setOnClickListener { openTvSegment(1) }
        findViewById<View>(R.id.q_keyboard).setOnClickListener { selectTab(3); focusField(R.id.kb_input) }
        renderHomeTv(null)
    }

    private fun focusField(id: Int) {
        val f = findViewById<EditText>(id)
        f.post {
            f.requestFocus()
            (f.parent as? View)?.let { p -> var v: View? = p; while (v != null && v !is android.widget.ScrollView) v = v.parent as? View; (v as? android.widget.ScrollView)?.smoothScrollTo(0, 0) }
            (getSystemService(Context.INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager).showSoftInput(f, 0)
        }
    }

    private var nowShown = false
    private fun renderNow(s: JSONObject, show: Boolean, sub: String) {
        nowShown = show
        val title = s.optString("title").ifBlank { UrlUtil.titleOf(s.optString("url")) }
        val playIcon = if (s.optBoolean("playing")) R.drawable.ic_pause else R.drawable.ic_play
        findViewById<View>(R.id.home_now).visibility = if (show) View.VISIBLE else View.GONE
        findViewById<TextView>(R.id.home_now_title).text = title
        findViewById<TextView>(R.id.home_now_sub).text = sub
        findViewById<MaterialButton>(R.id.home_now_play).setIconResource(playIcon)
        findViewById<TextView>(R.id.mini_title).text = title
        findViewById<TextView>(R.id.mini_sub).text = sub
        findViewById<MaterialButton>(R.id.mini_play).setIconResource(playIcon)
        val dur = s.optLong("dur", -1); val pos = s.optLong("pos", 0)
        findViewById<com.google.android.material.progressindicator.LinearProgressIndicator>(R.id.mini_progress).apply {
            max = 1000; progress = if (dur > 0) (pos * 1000 / dur).toInt().coerceIn(0, 1000) else 0
            visibility = if (dur > 0) View.VISIBLE else View.INVISIBLE
        }
        updateMini()
    }

    private fun updateMini() {
        findViewById<View>(R.id.mini_player).visibility = if (nowShown && curPage != 2 && !settingsOpen) View.VISIBLE else View.GONE
    }

    private fun renderHomeTv(s: JSONObject?) {
        val ok = s != null && s.optBoolean("ok")
        if (!ok) nowShown = false
        findViewById<TextView>(R.id.home_tv_name).text = TvClient.name ?: getString(R.string.home_no_tv)
        findViewById<TextView>(R.id.home_tv_info).text = if (ok) listOfNotNull(TvClient.host, s!!.optString("verName").takeIf { it.isNotBlank() }?.let { "KurdCast $it" }).joinToString(" · ")
            else getString(R.string.home_tap_connect)
        findViewById<TextView>(R.id.home_chip_conn).apply {
            text = getString(if (ok) R.string.chip_online else R.string.chip_offline)
            setCompoundDrawablesRelativeWithIntrinsicBounds(if (ok) R.drawable.dot_on else R.drawable.dot_off, 0, 0, 0)
        }
        findViewById<TextView>(R.id.home_chip_vol).apply {
            visibility = if (ok && s!!.optInt("volMax") > 0) View.VISIBLE else View.GONE
            if (ok) text = getString(R.string.volume) + "  " + s!!.optInt("vol") + " / " + s.optInt("volMax")
        }
        if (!ok) updateMini()
    }

    // ---------- settings page ----------
    private fun showSettings(open: Boolean) {
        if (open == settingsOpen) return
        settingsOpen = open
        settingsBack.isEnabled = open
        if (open) renderSettings()
        findViewById<View>(R.id.page_settings).visibility = if (open) View.VISIBLE else View.GONE
        findViewById<View>(R.id.bottom_nav).visibility = if (open) View.GONE else View.VISIBLE
        updateMini()
    }

    private fun setupSettings() {
        findViewById<View>(R.id.settings_back).setOnClickListener { showSettings(false) }
        findViewById<TextView>(R.id.settings_version).text = "KurdCast · " + getString(R.string.version_label, BuildConfig.VERSION_NAME)
    }

    private class SetRow(val id: Int, val icon: Int, val title: Int, val sub: (() -> String?)? = null, val switch: (() -> Boolean)? = null)

    private fun renderSettings() {
        val box = findViewById<LinearLayout>(R.id.settings_list)
        box.removeAllViews()
        val voiceNames = mapOf("ckb-IQ" to "کوردی (سۆرانی)", "ar-IQ" to "العربية", "en-US" to "English", "fa-IR" to "فارسی", "tr-TR" to "Türkçe")
        val groups = listOf(
            R.string.set_connection to listOf(
                SetRow(1, R.drawable.ic_tv, R.string.menu_devices, { TvClient.name ?: getString(R.string.no_device) }),
                SetRow(15, R.drawable.ic_power, R.string.adb_open, { if (prefs.adbAddr.isEmpty()) getString(R.string.adb_not_set) else getString(R.string.adb_row_sub, prefs.adbAddr) }),
                SetRow(16, R.drawable.ic_edit, R.string.adb_change_ip),
                SetRow(17, R.drawable.ic_refresh, R.string.adb_auto, { getString(R.string.adb_auto_sub) }, switch = { prefs.adbAuto }),
                SetRow(14, R.drawable.ic_live, R.string.menu_live_start, { getString(R.string.menu_live_sub) }, switch = { status.optBoolean("liveStart") }),
                SetRow(12, R.drawable.ic_bug, R.string.menu_diag)),
            R.string.set_update to listOf(
                SetRow(18, R.drawable.ic_update, R.string.self_auto, { getString(R.string.self_auto_sub) }, switch = { prefs.autoUpdate }),
                SetRow(19, R.drawable.ic_search, R.string.self_check, { BuildConfig.VERSION_NAME }),
                SetRow(20, R.drawable.ic_folder, R.string.self_folder, { getString(if (SelfUpdate.canRead(this)) R.string.self_folder_on else R.string.self_folder_off) }),
                SetRow(13, R.drawable.ic_tv, R.string.menu_update_tv)),
            R.string.set_controls to listOf(
                SetRow(3, R.drawable.ic_vol_up, R.string.menu_volume_keys, switch = { prefs.volumeKeys }),
                SetRow(4, R.drawable.ic_vibrate, R.string.menu_vibrate, switch = { prefs.vibrate }),
                SetRow(10, R.drawable.ic_bell, R.string.menu_notif, switch = { prefs.notifRemote }),
                SetRow(11, R.drawable.ic_mic, R.string.menu_voice, { voiceNames[prefs.voiceLang] ?: prefs.voiceLang }),
                SetRow(9, R.drawable.ic_movie, R.string.menu_player)),
            R.string.set_general to listOf(
                SetRow(2, R.drawable.ic_language, R.string.menu_language, { getString(R.string.lang_current) }),
                SetRow(5, R.drawable.ic_share, R.string.menu_ask_share, switch = { prefs.askModeOnShare }),
                SetRow(6, R.drawable.ic_folder, R.string.menu_stop_file)),
            R.string.set_tools to listOf(
                SetRow(7, R.drawable.ic_desktop, R.string.menu_tv_mode),
                SetRow(8, R.drawable.ic_info, R.string.menu_about, { BuildConfig.VERSION_NAME })))
        val dp = resources.displayMetrics.density
        for ((head, rows) in groups) {
            val h = TextView(this, null, 0, R.style.Section)
            h.setText(head)
            box.addView(h, LinearLayout.LayoutParams(-1, -2).apply { topMargin = (22 * dp).toInt(); bottomMargin = (10 * dp).toInt() })
            val card = LinearLayout(this)
            card.orientation = LinearLayout.VERTICAL
            card.setBackgroundResource(R.drawable.bg_card)
            card.clipToOutline = true
            box.addView(card, LinearLayout.LayoutParams(-1, -2))
            for (r in rows) {
                val v = LayoutInflater.from(this).inflate(R.layout.item_setting, card, false)
                v.findViewById<ImageView>(R.id.set_icon).setImageResource(r.icon)
                v.findViewById<TextView>(R.id.set_title).setText(r.title)
                val subText = r.sub?.invoke()
                v.findViewById<TextView>(R.id.set_sub).apply { visibility = if (subText.isNullOrBlank()) View.GONE else View.VISIBLE; text = subText }
                val sw = v.findViewById<MaterialSwitch>(R.id.set_switch)
                if (r.switch != null) {
                    sw.visibility = View.VISIBLE; sw.isChecked = r.switch.invoke()
                    v.findViewById<View>(R.id.set_chevron).visibility = View.GONE
                }
                v.setOnClickListener {
                    buzz(it)
                    menuAction(r.id)
                    if (r.switch != null) sw.isChecked = r.switch.invoke()
                }
                card.addView(v)
            }
        }
    }

    private fun menuAction(id: Int) {
        when (id) {
            1 -> pickDevice.launch(Intent(this, DevicesActivity::class.java))
            2 -> { val n = if (prefs.language == "en") "ckb" else "en"; prefs.language = n; App.applyLanguage(n) }
            3 -> prefs.volumeKeys = !prefs.volumeKeys
            4 -> prefs.vibrate = !prefs.vibrate
            5 -> prefs.askModeOnShare = !prefs.askModeOnShare
            6 -> { FileServer.stop(this); Toast.makeText(this, R.string.menu_stop_file, Toast.LENGTH_SHORT).show() }
            7 -> AlertDialog.Builder(this).setMessage(R.string.menu_tv_mode_confirm).setPositiveButton(R.string.yes) { _, _ ->
                prefs.role = LaunchActivity.ROLE_TV; startActivity(Intent(this, TvHomeActivity::class.java)); finish()
            }.setNegativeButton(R.string.no, null).show()
            9 -> playerSettings()
            10 -> { prefs.notifRemote = !prefs.notifRemote; if (!prefs.notifRemote) RemoteNotifier.hide(this) }
            11 -> {
                val codes = arrayOf("ckb-IQ", "ar-IQ", "en-US", "fa-IR", "tr-TR")
                val names = arrayOf("کوردی (سۆرانی)", "العربية", "English", "فارسی", "Türkçe")
                AlertDialog.Builder(this).setTitle(R.string.menu_voice).setSingleChoiceItems(names, codes.indexOf(prefs.voiceLang)) { d, w ->
                    prefs.voiceLang = codes[w]; d.dismiss(); if (settingsOpen) renderSettings()
                }.show()
            }
            12 -> startActivity(Intent(this, DiagnosticsActivity::class.java))
            13 -> updateTv(true)
            15 -> openOnTv(false)
            16 -> askAdb()
            17 -> prefs.adbAuto = !prefs.adbAuto
            18 -> { prefs.autoUpdate = !prefs.autoUpdate; AutoUpdateJob.schedule(this); if (prefs.autoUpdate) checkDownloads(false) }
            19 -> checkDownloads(true)
            20 -> if (SelfUpdate.canRead(this)) checkDownloads(true) else askDownloads()
            14 -> {
                val on = !status.optBoolean("liveStart")
                status.put("liveStart", on)
                send(JSONObject().put("a", "prefs").put("liveStart", on)) {
                    if (on && status.optInt("channels") == 0) Toast.makeText(this, R.string.live_no_channels, Toast.LENGTH_LONG).show()
                }
            }
            8 -> AlertDialog.Builder(this).setTitle(R.string.app_name)
                .setMessage(getString(R.string.about_text, BuildConfig.VERSION_NAME)).setPositiveButton(R.string.ok, null).show()
        }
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
        // close the film (player) or the web page (browser) and go back to the TV's KurdCast screen
        bind(R.id.b_stop) { if (status.optString("screen") == Protocol.SCREEN_PLAYER) media("stop") else JSONObject().put("a", "close") }
        findViewById<View>(R.id.b_listen).setOnClickListener { if (ListenService.running) listenDialog() else startListening() }
        findViewById<View>(R.id.btn_sub_file).setOnClickListener { subToField = true; pickSub.launch("*/*") }
        bind(R.id.b_prev) { media("prev") }
        bind(R.id.b_next) { media("next") }
        bind(R.id.b_engine) { media("engine") }
        findViewById<View>(R.id.b_sleep).setOnClickListener { sleepDialog() }
        findViewById<View>(R.id.b_subset).setOnClickListener { subtitleDialog() }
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
            findViewById<View>(R.id.player_empty).visibility = View.VISIBLE
            findViewById<View>(R.id.home_now).visibility = View.GONE
            findViewById<View>(R.id.mini_player).visibility = View.GONE
            renderHomeTv(null)
            val asleep = s == null
            findViewById<View>(R.id.b_open_tv).visibility = if (asleep) View.VISIBLE else View.GONE
            // once each time the app is opened, after KurdCast on the TV has not answered twice
            if (asleep && failures >= 2 && !autoOpened && prefs.adbAuto && prefs.adbOk) { autoOpened = true; openOnTv(true) }
            return
        }
        status = s
        autoOpened = true
        findViewById<View>(R.id.b_open_tv).visibility = View.GONE
        dot.setBackgroundResource(R.drawable.dot_on)
        banner.visibility = View.GONE
        findViewById<View>(R.id.acc_hint).visibility = if (s.optBoolean("acc")) View.GONE else View.VISIBLE

        val screen = s.optString("screen")
        val hasMedia = screen == Protocol.SCREEN_PLAYER || (screen == Protocol.SCREEN_BROWSER && s.has("dur"))
        val card = findViewById<View>(R.id.now_card)
        card.visibility = if (hasMedia || screen == Protocol.SCREEN_BROWSER) View.VISIBLE else View.GONE
        findViewById<View>(R.id.player_empty).visibility = if (card.visibility == View.VISIBLE) View.GONE else View.VISIBLE
        findViewById<View>(R.id.browser_box).visibility = if (screen == Protocol.SCREEN_BROWSER && !s.optBoolean("youtube")) View.VISIBLE else View.GONE
        findViewById<TextView>(R.id.now_title).text = s.optString("title").ifBlank { UrlUtil.titleOf(s.optString("url")) }
        val isPlayer = screen == Protocol.SCREEN_PLAYER
        listOf(R.id.b_audio, R.id.b_sub, R.id.b_resize, R.id.b_engine, R.id.b_subset, R.id.b_listen).forEach { findViewById<View>(it).visibility = if (isPlayer) View.VISIBLE else View.GONE }
        val extra = StringBuilder()
        extra.append(UrlUtil.host(s.optString("url")))
        if (s.optBoolean("buffering")) extra.append(" · ").append(getString(R.string.buffering))
        s.optString("audio").takeIf { it.isNotBlank() }?.let { extra.append(" · 🔈").append(it) }
        s.optString("sub").takeIf { it.isNotBlank() }?.let { extra.append(" · 💬").append(it) }
        if (s.has("error")) extra.append(" · ⚠ ").append(s.optString("error"))
        if (isPlayer) extra.append(" · ").append(if (s.optString("engine") == "vlc") "VLC" else "Exo")
        s.optString("site").takeIf { it.isNotBlank() }?.let { extra.append(" · ").append(it.substringBefore(" · ")) }
        if (s.has("countdown")) extra.append(" · ⏭ ").append(s.optInt("countdown"))
        findViewById<TextView>(R.id.now_sub).text = extra
        findViewById<MaterialButton>(R.id.b_play).setIconResource(if (s.optBoolean("playing")) R.drawable.ic_pause else R.drawable.ic_play)
        renderNow(s, hasMedia || screen == Protocol.SCREEN_BROWSER, extra.toString())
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
        renderEpisodes(s.optJSONArray("episodes"), screen == Protocol.SCREEN_BROWSER)
        renderExtras(s)
        findViewById<Button>(R.id.w_cursor).text = getString(if (s.optBoolean("cursor", true)) R.string.w_cursor_hide else R.string.w_cursor_show)
        renderHomeTv(s)
        findViewById<Button>(R.id.w_desktop).text = getString(if (s.optBoolean("desktop")) R.string.w_mobile else R.string.w_desktop)
    }

    // ---------- polling ----------
    private val pollTask = object : Runnable {
        override fun run() { poll(); if (polling) h.postDelayed(this, 1000) }
    }

    private fun poll() {
        if (TvClient.wsOpen) return
        if (TvClient.configured) TvClient.connect()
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
        polling = true; visible = true
        com.mn.kurdcast.tv.Updater.background = false
        refreshHeader()
        TvClient.onStatus = { st -> failures = 0; renderStatus(st) }
        ListenService.onState = { updateListenButton() }
        updateListenButton()
        TvClient.connect()
        h.post(pollTask)
        val w = waitingInstall
        waitingInstall = null
        if (w != null && com.mn.kurdcast.tv.Updater.canInstall(this)) installSelf(w, true) else checkDownloads(false)
    }

    override fun onStop() { super.onStop(); if (!isChangingConfigurations) autoOpened = false }

    override fun onPause() {
        super.onPause()
        polling = false; visible = false
        h.removeCallbacks(pollTask)
        TvClient.onStatus = null
        ListenService.onState = null
        TvClient.disconnect()
    }

    override fun onDestroy() { rediscovery?.stop(); com.mn.kurdcast.tv.Updater.onState = null; super.onDestroy() }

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
        findViewById<View>(R.id.kb_voice).setOnClickListener {
            listen { t -> send(JSONObject().put("a", "text").put("t", t)) { Toast.makeText(this, "🎤 $t", Toast.LENGTH_SHORT).show() } }
        }
        val pad = findViewById<GesturePadView>(R.id.gesture_pad)
        pad.onKey = { k -> send(key(k)) }
        if (!prefs.sp.contains("pad_mode")) prefs.sp.edit().putInt("pad_mode", if (prefs.swipePad) 1 else 0).apply()
        val group = findViewById<MaterialButtonToggleGroup>(R.id.pad_mode_group)
        val modeIds = intArrayOf(R.id.pad_mode_buttons, R.id.pad_mode_swipe, R.id.pad_mode_mouse)
        val applyPad = { m: Int ->
            findViewById<View>(R.id.dpad_box).visibility = if (m == 0) View.VISIBLE else View.GONE
            pad.visibility = if (m == 1) View.VISIBLE else View.GONE
            findViewById<View>(R.id.mouse_box).visibility = if (m == 2) View.VISIBLE else View.GONE
        }
        val start = prefs.sp.getInt("pad_mode", 0).coerceIn(0, 2)
        group.check(modeIds[start]); applyPad(start)
        group.addOnButtonCheckedListener { _, id, checked ->
            if (!checked) return@addOnButtonCheckedListener
            val m = modeIds.indexOf(id).coerceAtLeast(0)
            prefs.sp.edit().putInt("pad_mode", m).apply(); prefs.swipePad = m == 1; applyPad(m)
        }
    }

    /** Speech → text, in the language chosen in the menu. */
    private fun listen(target: (String) -> Unit) {
        voiceTarget = target
        val i = Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE, prefs.voiceLang)
            .putExtra(android.speech.RecognizerIntent.EXTRA_PROMPT, getString(R.string.voice_prompt))
        try { voice.launch(i) } catch (e: Exception) { Toast.makeText(this, R.string.voice_missing, Toast.LENGTH_LONG).show() }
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
        findViewById<View>(R.id.search_bar).setOnClickListener { buzz(it); startActivity(Intent(this, PhoneBrowserActivity::class.java)) }
        findViewById<View>(R.id.search_voice).setOnClickListener {
            buzz(it); listen { t -> startActivity(Intent(this, PhoneBrowserActivity::class.java).putExtra("url", t)) }
        }
        findViewById<View>(R.id.btn_clear_history).setOnClickListener { prefs.saveList("history", emptyList()); renderLists() }
        input.setOnEditorActionListener { _, id, _ -> if (id == EditorInfo.IME_ACTION_GO) { openLink(Protocol.MODE_AUTO); true } else false }
        findViewById<View>(R.id.btn_voice_link).setOnClickListener {
            listen { t ->
                val u = UrlUtil.extractUrl(t)
                if (u != null && !t.contains(' ')) input.setText(u)
                else startActivity(Intent(this, PhoneBrowserActivity::class.java).putExtra("url", t))
            }
        }
        findViewById<View>(R.id.btn_queue_add).setOnClickListener {
            val u = UrlUtil.normalize(input.text.toString())
            if (u.isBlank()) return@setOnClickListener
            send(JSONObject().put("a", "queue").put("op", "add").put("item", JSONObject().put("url", u).put("title", UrlUtil.titleOf(u)).put("mode", Protocol.MODE_AUTO))) {
                Toast.makeText(this, R.string.queue_added, Toast.LENGTH_SHORT).show(); loadTvLists()
            }
        }
        findViewById<View>(R.id.btn_queue_clear).setOnClickListener { send(JSONObject().put("a", "queue").put("op", "clear")) { loadTvLists() } }
        findViewById<View>(R.id.btn_add_site).setOnClickListener { editSite(null) }
        renderSites()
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
            row.findViewById<TextView>(R.id.title).text = it.optString("title").ifBlank { UrlUtil.titleOf(u) }
            row.findViewById<ImageView>(R.id.row_icon).setImageResource(if (fav) R.drawable.ic_star else R.drawable.ic_history)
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
        val found = List(arr?.length() ?: 0) { i -> arr!!.getJSONObject(i).let { VideoInfo.Found(it.optString("url"), it.optString("referer")) } }
        for (f in found) {
            val headers = hashMapOf("User-Agent" to Protocol.DESKTOP_UA)
            if (f.referer.isNotBlank()) { headers["Referer"] = f.referer; headers["Origin"] = f.referer.substringBefore("://") + "://" + UrlUtil.host(f.referer) }
            VideoProbe.check(this, f, headers) { if (!isDestroyed && lastMediaSig == sig) { lastMediaSig = ""; renderFound(arr, browser) } }
        }
        val rows = VideoList.rows(found)
        findViewById<TextView>(R.id.found_title).text = if (browser) getString(R.string.found_title, rows.count { !it.auto }) else getString(R.string.found_none_browser)
        VideoList.fill(box, rows, VideoInfo.cleanTitle(status.optString("title"), UrlUtil.host(status.optString("url")))) { r ->
            send(web("play").put("i", found.indexOfFirst { it.url == r.found.url }).put("url", r.found.url).put("quality", r.maxHeight))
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
        // while the phone plays the film's sound, its keys change the phone's own volume (headphones)
        if (prefs.volumeKeys && TvClient.configured && status.optBoolean("ok") && !ListenService.running) {
            val v = when (event.keyCode) { KeyEvent.KEYCODE_VOLUME_UP -> "up"; KeyEvent.KEYCODE_VOLUME_DOWN -> "down"; else -> null }
            if (v != null) {
                if (event.action == KeyEvent.ACTION_DOWN) TvClient.cmd(JSONObject().put("a", "vol").put("v", v)) { r -> showTvVolume(r) }
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }

    // ---------- extras: episodes, sites sync, notification ----------
    private fun setupExtras() {
        bind(R.id.w_prev_ep) { web("prev") }
        bind(R.id.w_next_ep) { web("next") }
        bind(R.id.w_autoplay) { web("autoplay") }
    }

    private var lastEpsSig = ""
    private fun renderEpisodes(arr: JSONArray?, browser: Boolean) {
        val sig = (arr?.toString() ?: "") + browser
        if (sig == lastEpsSig) return
        lastEpsSig = sig
        val box = findViewById<LinearLayout>(R.id.eps_list)
        box.removeAllViews()
        val n = if (browser) arr?.length() ?: 0 else 0
        findViewById<View>(R.id.eps_title).visibility = if (n > 0) View.VISIBLE else View.GONE
        findViewById<TextView>(R.id.eps_title).text = getString(R.string.eps_title, n)
        for (i in 0 until n) {
            val o = arr!!.getJSONObject(i)
            val row = LayoutInflater.from(this).inflate(R.layout.item_link, box, false)
            row.findViewById<TextView>(R.id.title).text = o.optString("t")
            row.findViewById<ImageView>(R.id.row_icon).setImageResource(R.drawable.ic_movie)
            row.findViewById<TextView>(R.id.subtitle).text = o.optString("u")
            row.setOnClickListener { send(web("open").put("url", o.optString("u")).put("autoplay", true)) }
            box.addView(row)
        }
    }

    private var lastQueue = -1
    private fun renderExtras(s: JSONObject) {
        val screen = s.optString("screen")
        val media = screen == Protocol.SCREEN_PLAYER || screen == Protocol.SCREEN_BROWSER
        findViewById<View>(R.id.b_prev).visibility = if (media) View.VISIBLE else View.GONE
        findViewById<View>(R.id.b_next).visibility = if (media) View.VISIBLE else View.GONE
        val sleep = s.optLong("sleep", 0)
        findViewById<Button>(R.id.b_sleep).text = if (sleep > 0) "" + (sleep / 60000 + 1) + "′" else getString(R.string.sleep_title)
        findViewById<Button>(R.id.b_engine).text = if (s.optString("engine") == "vlc") "VLC" else "Exo"
        findViewById<MaterialButton>(R.id.w_autoplay).apply {
            val on = s.optBoolean("autoplay")
            setIconResource(if (on) R.drawable.ic_check else R.drawable.ic_play)
            setTextColor(getColor(if (on) R.color.accent else R.color.text))
        }
        if (s.optInt("queue") != lastQueue) { lastQueue = s.optInt("queue"); if (findViewById<View>(R.id.page_link).visibility == View.VISIBLE) loadTvLists() }
        if (!sitesSynced) {
            sitesSynced = true
            TvClient.cmd(JSONObject().put("a", "sites_set").put("list", JSONArray(Site.toJson(prefs.sites()))))
        }
        renderUpdate(s)
        autoUpdateTv(s)
        RemoteNotifier.volumeSession(this, media && prefs.volumeKeys, s.optInt("vol"), s.optInt("volMax"))
        if (prefs.notifRemote) {
            if (media) RemoteNotifier.show(this, s.optString("title"), s.optBoolean("playing")) else RemoteNotifier.hide(this)
        }
    }

    // ---------- queue + continue watching (kept on the TV) ----------
    private fun loadTvLists() {
        if (!TvClient.configured) return
        TvClient.cmd(JSONObject().put("a", "queue").put("op", "list")) { r -> renderQueue(r.optJSONArray("items") ?: JSONArray()) }
        TvClient.cmd(JSONObject().put("a", "continue")) { r -> renderContinue(r.optJSONArray("items") ?: JSONArray()) }
    }

    private fun renderQueue(arr: JSONArray) {
        val box = findViewById<LinearLayout>(R.id.queue_list)
        box.removeAllViews()
        findViewById<TextView>(R.id.queue_title).text = getString(R.string.queue_title, arr.length())
        findViewById<View>(R.id.btn_queue_clear).visibility = if (arr.length() > 0) View.VISIBLE else View.GONE
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val row = LayoutInflater.from(this).inflate(R.layout.item_link, box, false)
            row.findViewById<TextView>(R.id.title).text = "${i + 1}. " + o.optString("title")
            row.findViewById<ImageView>(R.id.row_icon).setImageResource(R.drawable.ic_queue)
            row.findViewById<TextView>(R.id.subtitle).text = o.optString("url")
            row.setOnClickListener { send(JSONObject().put("a", "queue").put("op", "play").put("i", i)) { loadTvLists() } }
            row.setOnLongClickListener { send(JSONObject().put("a", "queue").put("op", "remove").put("i", i)) { loadTvLists() }; true }
            box.addView(row)
        }
    }

    private fun renderContinue(arr: JSONArray) {
        val box = findViewById<LinearLayout>(R.id.continue_list)
        box.removeAllViews()
        findViewById<View>(R.id.continue_title).visibility = if (arr.length() > 0) View.VISIBLE else View.GONE
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val row = LayoutInflater.from(this).inflate(R.layout.item_continue, box, false)
            row.findViewById<TextView>(R.id.title).text = o.optString("title")
            val dur = o.optLong("dur"); val pos = o.optLong("pos")
            row.findViewById<TextView>(R.id.subtitle).text = UrlUtil.formatTime(pos) + " / " + UrlUtil.formatTime(dur)
            row.findViewById<android.widget.ProgressBar>(R.id.progress).apply { max = 1000; progress = if (dur > 0) (pos * 1000 / dur).toInt() else 0 }
            row.setOnClickListener { send(JSONObject(o.toString()).put("a", "open").put("start", pos).put("mode", Protocol.MODE_PLAYER)) }
            box.addView(row)
        }
    }

    // ---------- Kurdish film sites ----------
    private fun renderSites() {
        val box = findViewById<android.widget.GridLayout>(R.id.sites_list)
        box.removeAllViews()
        for (site in prefs.sites()) {
            val v = LayoutInflater.from(this).inflate(R.layout.item_site_tile, box, false)
            val name = site.name.substringBefore(" · ")
            val latin = site.name.substringAfter(" · ", name)
            v.findViewById<TextView>(R.id.site_mono).text = latin.firstOrNull { it.isLetterOrDigit() }?.uppercase() ?: "•"
            v.findViewById<TextView>(R.id.title).text = name
            v.findViewById<TextView>(R.id.subtitle).text = if (site.url.isBlank()) getString(R.string.site_find_short) else UrlUtil.host(site.url)
            v.layoutParams = android.widget.GridLayout.LayoutParams(
                android.widget.GridLayout.spec(android.widget.GridLayout.UNDEFINED),
                android.widget.GridLayout.spec(android.widget.GridLayout.UNDEFINED, 1f)).apply {
                width = 0; val m = (5 * resources.displayMetrics.density).toInt(); setMargins(m, m, m, m)
            }
            v.setOnClickListener { openSite(site) }
            v.setOnLongClickListener { editSite(site); true }
            box.addView(v)
        }
    }

    private fun openSite(site: Site) {
        val opts = arrayOf(getString(R.string.site_on_tv), getString(R.string.site_on_phone), getString(R.string.site_edit))
        AlertDialog.Builder(this).setTitle(site.name).setItems(opts) { _, w ->
            when (w) {
                0 -> if (site.url.isNotBlank()) openLink(Protocol.MODE_BROWSER, site.url, site.name)
                     else Toast.makeText(this, R.string.site_find_first, Toast.LENGTH_LONG).show().also {
                         startActivity(Intent(this, PhoneBrowserActivity::class.java).putExtra("url", Site.searchUrl(site)).putExtra("learnSite", site.id))
                     }
                1 -> startActivity(Intent(this, PhoneBrowserActivity::class.java)
                    .putExtra("url", site.url.ifBlank { Site.searchUrl(site) }).also { if (site.url.isBlank()) it.putExtra("learnSite", site.id) })
                2 -> editSite(site)
            }
        }.show()
    }

    private fun editSite(site: Site?) {
        val v = LayoutInflater.from(this).inflate(R.layout.dialog_site, null)
        val name = v.findViewById<EditText>(R.id.site_name)
        val url = v.findViewById<EditText>(R.id.site_url)
        val auto = v.findViewById<CheckBox>(R.id.site_auto)
        val desk = v.findViewById<CheckBox>(R.id.site_desktop)
        name.setText(site?.name.orEmpty()); url.setText(site?.url.orEmpty())
        auto.isChecked = site?.autoPlay ?: true; desk.isChecked = site?.desktop ?: false
        val b = AlertDialog.Builder(this).setTitle(if (site == null) R.string.site_add else R.string.site_edit).setView(v)
            .setPositiveButton(R.string.ok) { _, _ ->
                val n = name.text.toString().trim()
                if (n.isEmpty()) return@setPositiveButton
                val u = url.text.toString().trim().let { if (it.isEmpty()) "" else UrlUtil.normalize(it) }
                val updated = Site(site?.id ?: ("s" + System.currentTimeMillis()), n, u, auto.isChecked, desk.isChecked)
                val list = prefs.sites().toMutableList()
                val i = list.indexOfFirst { it.id == updated.id }
                if (i >= 0) list[i] = updated else list.add(updated)
                saveSites(list)
            }.setNegativeButton(R.string.cancel, null)
        if (site != null) b.setNeutralButton(R.string.delete) { _, _ -> saveSites(prefs.sites().filter { it.id != site.id }) }
        b.show()
    }

    private fun saveSites(list: List<Site>) {
        prefs.saveSites(list)
        renderSites()
        TvClient.cmd(JSONObject().put("a", "sites_set").put("list", JSONArray(Site.toJson(list))))
    }

    // ---------- dialogs ----------
    private fun sleepDialog() {
        val mins = intArrayOf(0, 15, 30, 45, 60, 90, 120)
        val names = mins.map { if (it == 0) getString(R.string.sleep_off) else getString(R.string.sleep_min, it) }.toTypedArray()
        AlertDialog.Builder(this).setTitle(R.string.sleep_title).setItems(names) { _, w -> send(JSONObject().put("a", "sleep").put("min", mins[w])) }.show()
    }

    private fun subtitleDialog() {
        val v = LayoutInflater.from(this).inflate(R.layout.dialog_subs, null)
        val delay = v.findViewById<TextView>(R.id.sub_delay_text)
        fun show() { delay.text = String.format(java.util.Locale.ROOT, "%+.1f s", status.optLong("subDelay") / 1000.0) }
        show()
        v.findViewById<View>(R.id.sub_file).setOnClickListener { subToField = false; pickSub.launch("*/*") }
        fun d(ms: Long) = send(media("subdelay").put("v", ms)) { h.postDelayed({ show() }, 600) }
        v.findViewById<View>(R.id.sub_minus).setOnClickListener { d(-500) }
        v.findViewById<View>(R.id.sub_plus).setOnClickListener { d(500) }
        v.findViewById<View>(R.id.sub_minus5).setOnClickListener { d(-5000) }
        v.findViewById<View>(R.id.sub_plus5).setOnClickListener { d(5000) }
        v.findViewById<View>(R.id.sub_reset).setOnClickListener { send(media("subdelay").put("set", 0)) { h.postDelayed({ show() }, 600) } }
        v.findViewById<View>(R.id.sub_next).setOnClickListener { send(media("sub")) }
        val sizes = intArrayOf(22, 26, 30, 36, 42, 50)
        v.findViewById<View>(R.id.sub_size).setOnClickListener {
            AlertDialog.Builder(this).setItems(sizes.map { "$it" }.toTypedArray()) { _, w -> send(JSONObject().put("a", "prefs").put("subSize", sizes[w])) }.show()
        }
        val colors = intArrayOf(0xFFFFFFFF.toInt(), 0xFFFFEB3B.toInt(), 0xFF00C8F0.toInt(), 0xFF8BC34A.toInt())
        v.findViewById<View>(R.id.sub_color).setOnClickListener {
            val names = arrayOf(getString(R.string.color_white), getString(R.string.color_yellow), getString(R.string.color_cyan), getString(R.string.color_green))
            AlertDialog.Builder(this).setItems(names) { _, w -> send(JSONObject().put("a", "prefs").put("subColor", colors[w])) }.show()
        }
        v.findViewById<CheckBox>(R.id.sub_bg).setOnCheckedChangeListener { _, c -> send(JSONObject().put("a", "prefs").put("subBg", c)) }
        AlertDialog.Builder(this).setTitle(R.string.sub_settings).setView(v).setPositiveButton(R.string.ok, null).show()
    }

    // ---------- the film's sound on the phone ----------
    private fun startListening() {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(this, android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            notifPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        ListenService.start(this)
        Toast.makeText(this, R.string.listen_started, Toast.LENGTH_LONG).show()
        updateListenButton()
    }

    private fun updateListenButton() {
        findViewById<Button>(R.id.b_listen).text = getString(if (ListenService.running) R.string.b_listen_on else R.string.b_listen)
    }

    private fun listenDialog() {
        val v = LayoutInflater.from(this).inflate(R.layout.dialog_listen, null)
        val off = v.findViewById<TextView>(R.id.listen_offset)
        val st = v.findViewById<TextView>(R.id.listen_state)
        fun show() { off.text = String.format(java.util.Locale.ROOT, "%+.1f s", prefs.listenOffset / 1000.0); st.text = ListenService.state }
        show()
        fun shift(ms: Long) { prefs.listenOffset = (prefs.listenOffset + ms).coerceIn(-3000, 3000); show() }
        v.findViewById<View>(R.id.listen_minus).setOnClickListener { shift(-100) }
        v.findViewById<View>(R.id.listen_plus).setOnClickListener { shift(100) }
        v.findViewById<View>(R.id.listen_reset).setOnClickListener { prefs.listenOffset = 0; show() }
        v.findViewById<CheckBox>(R.id.listen_mute_tv).apply {
            isChecked = prefs.listenMuteTv
            setOnCheckedChangeListener { _, c -> prefs.listenMuteTv = c; ListenService.setTvMuted(this@RemoteActivity, c) }
        }
        AlertDialog.Builder(this).setTitle(R.string.listen_title).setView(v)
            .setPositiveButton(R.string.ok, null)
            .setNegativeButton(R.string.listen_stop) { _, _ -> ListenService.stop(this); h.postDelayed({ updateListenButton() }, 300) }
            .show()
    }

    private fun playerSettings() {
        TvClient.cmd(JSONObject().put("a", "prefs")) { r ->
            if (!r.optBoolean("ok")) { showErr(r.optString("err")); return@cmd }
            val engines = arrayOf("auto", "exo", "vlc")
            val names = arrayOf(getString(R.string.engine_auto), "ExoPlayer", "VLC")
            val v = LayoutInflater.from(this).inflate(R.layout.dialog_player, null)
            val group = v.findViewById<android.widget.RadioGroup>(R.id.engine_group)
            names.forEachIndexed { i, n -> group.addView(android.widget.RadioButton(this).apply { text = n; id = 100 + i; isChecked = r.optString("engine") == engines[i] }) }
            val autoNext = v.findViewById<CheckBox>(R.id.auto_next).apply { isChecked = r.optBoolean("autoNext", true) }
            val ad = v.findViewById<CheckBox>(R.id.adblock).apply { isChecked = r.optBoolean("adblock", true) }
            AlertDialog.Builder(this).setTitle(R.string.menu_player).setView(v).setPositiveButton(R.string.ok) { _, _ ->
                val e = engines.getOrElse(group.checkedRadioButtonId - 100) { "auto" }
                send(JSONObject().put("a", "prefs").put("engine", e).put("autoNext", autoNext.isChecked).put("adblock", ad.isChecked))
            }.setNegativeButton(R.string.cancel, null).show()
        }
    }

    // ---------- IPTV channels ----------
    private var channels: List<M3u.Channel> = emptyList()
    private var shownChannels: List<Pair<Int, M3u.Channel>> = emptyList()

    private fun channelsFile() = java.io.File(filesDir, "phone_channels.json")
    private fun channelsHash() = channels.size.toString() + "-" + channels.joinToString("") { it.url }.hashCode()

    private fun setupChannels() {
        channels = try { com.mn.kurdcast.tv.Channels.fromJson(JSONArray(channelsFile().readText())) } catch (e: Exception) { emptyList() }
        val list = findViewById<RecyclerView>(R.id.ch_list)
        list.layoutManager = androidx.recyclerview.widget.LinearLayoutManager(this)
        list.adapter = ChannelAdapter()
        findViewById<View>(R.id.btn_ch_file).setOnClickListener { pickM3u.launch("*/*") }
        findViewById<View>(R.id.btn_ch_url).setOnClickListener {
            val input = EditText(this).apply { hint = "https://…/playlist.m3u"; inputType = android.text.InputType.TYPE_TEXT_VARIATION_URI; textDirection = View.TEXT_DIRECTION_LTR }
            AlertDialog.Builder(this).setTitle(R.string.ch_from_url).setView(input).setPositiveButton(R.string.ok) { _, _ ->
                val u = UrlUtil.normalize(input.text.toString())
                if (u.isBlank()) return@setPositiveButton
                Toast.makeText(this, R.string.loading, Toast.LENGTH_SHORT).show()
                TvClient.async {
                    val text = try { Http.request(u, null, null, 15000).let { if (it.code == 200) it.body else null } } catch (e: Exception) { null }
                    TvClient.ui { importChannels(text) }
                }
            }.setNegativeButton(R.string.cancel, null).show()
        }
        findViewById<View>(R.id.btn_ch_clear).setOnClickListener {
            channels = emptyList(); channelsFile().delete(); filterChannels()
        }
        findViewById<EditText>(R.id.ch_search).addTextChangedListener(object : android.text.TextWatcher {
            override fun afterTextChanged(e: android.text.Editable?) = filterChannels()
            override fun beforeTextChanged(a: CharSequence?, b: Int, c: Int, d: Int) {}
            override fun onTextChanged(a: CharSequence?, b: Int, c: Int, d: Int) {}
        })
        filterChannels()
    }

    private fun importChannels(text: String?) {
        val list = if (text == null) emptyList() else M3u.parse(text)
        if (list.isEmpty()) { Toast.makeText(this, R.string.ch_none_found, Toast.LENGTH_LONG).show(); return }
        channels = list
        channelsFile().writeText(com.mn.kurdcast.tv.Channels.toJson(list).toString())
        Toast.makeText(this, getString(R.string.ch_imported, list.size), Toast.LENGTH_LONG).show()
        filterChannels()
    }

    private fun filterChannels() {
        val q = findViewById<EditText>(R.id.ch_search).text.toString().trim().lowercase()
        shownChannels = channels.mapIndexed { i, c -> i to c }.filter { q.isEmpty() || it.second.name.lowercase().contains(q) || it.second.group.lowercase().contains(q) }
        findViewById<TextView>(R.id.ch_empty).visibility = if (channels.isEmpty()) View.VISIBLE else View.GONE
        findViewById<RecyclerView>(R.id.ch_list).adapter?.notifyDataSetChanged()
    }

    private fun playChannel(i: Int) {
        val hash = channelsHash()
        val go = { send(JSONObject().put("a", "channel").put("i", i)) }
        if (status.optString("chHash") == hash) go()
        else {
            Toast.makeText(this, R.string.ch_sending, Toast.LENGTH_SHORT).show()
            send(JSONObject().put("a", "channels_set").put("hash", hash).put("list", com.mn.kurdcast.tv.Channels.toJson(channels))) { status.put("chHash", hash); go() }
        }
    }

    private inner class ChannelAdapter : RecyclerView.Adapter<ChannelAdapter.VH>() {
        inner class VH(v: View) : RecyclerView.ViewHolder(v) {
            val title: TextView = v.findViewById(R.id.title)
            val sub: TextView = v.findViewById(R.id.subtitle)
        }
        override fun onCreateViewHolder(p: ViewGroup, t: Int) = VH(LayoutInflater.from(p.context).inflate(R.layout.item_link, p, false))
        override fun getItemCount() = shownChannels.size
        override fun onBindViewHolder(vh: VH, pos: Int) {
            val (i, c) = shownChannels[pos]
            vh.title.text = "📡 ${i + 1}. " + c.name
            vh.sub.text = c.group.ifBlank { UrlUtil.host(c.url) }
            vh.itemView.setOnClickListener { buzz(it); playChannel(i) }
        }
    }
}
