package com.mn.ipcamviewer.ui

import android.Manifest
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.MenuItem
import android.view.View
import android.view.WindowManager
import android.widget.PopupMenu
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.floatingactionbutton.FloatingActionButton
import com.google.android.material.tabs.TabLayout
import com.mn.ipcamviewer.R
import com.mn.ipcamviewer.ai.PlateList
import com.mn.ipcamviewer.ai.PlateLists
import com.mn.ipcamviewer.data.Backup
import com.mn.ipcamviewer.data.CameraStore
import com.mn.ipcamviewer.player.CameraView

class MainActivity : AppCompatActivity(), CameraView.Listener {
    private lateinit var store: CameraStore
    private lateinit var grid: GridContainer
    private lateinit var empty: View
    private lateinit var tabs: TabLayout
    private var buildingTabs = false
    private val views = LinkedHashMap<String, CameraView>()

    private val notifPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) toast(getString(R.string.alerts_no_permission))
    }
    private val updateFolderPick = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri == null) return@registerForActivityResult
        com.mn.ipcamviewer.update.FolderUpdate.setFolder(this, uri)
        toast(getString(R.string.update_folder_set))
        com.mn.ipcamviewer.update.FolderUpdate.checkAtStart(this)
    }
    private val updateFilePick = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) com.mn.ipcamviewer.update.Updater.installFromUri(this, uri)
    }

    private val backupSave = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) writeBackup(uri)
    }
    private val backupOpen = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) readBackup(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        store = CameraStore.get(this)
        grid = findViewById(R.id.grid)
        empty = findViewById(R.id.empty)
        tabs = findViewById(R.id.groupTabs)
        tabs.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab) {
                if (buildingTabs) return
                store.selectedGroup = tab.tag as? String ?: ""
                syncViews()
            }
            override fun onTabUnselected(tab: TabLayout.Tab) {}
            override fun onTabReselected(tab: TabLayout.Tab) {}
        })
        findViewById<View>(R.id.btnDiscover).setOnClickListener { openAutoSetup() }
        findViewById<View>(R.id.btnLayout).setOnClickListener { chooseLayout() }
        findViewById<View>(R.id.btnMenu).setOnClickListener { v ->
            PopupMenu(this, v).apply {
                menuInflater.inflate(R.menu.main, menu)
                menu.findItem(R.id.action_overlay).isChecked = store.showOverlay
                setOnMenuItemClickListener { onOptionsItemSelected(it) }
                show()
            }
        }
        findViewById<FloatingActionButton>(R.id.fab).setOnClickListener {
            startActivity(Intent(this, EditCameraActivity::class.java))
        }
        findViewById<View>(R.id.emptyScan).setOnClickListener { openAutoSetup() }
        onBackPressedDispatcher.addCallback(this, leaveWall)
        grid.columns = store.gridColumns
        // first start without cameras: go straight to the automatic network scan
        val prefs = getSharedPreferences("ipcam", MODE_PRIVATE)
        if (savedInstanceState == null && store.cameras.isEmpty() && !prefs.getBoolean("auto_setup_shown", false)) {
            prefs.edit().putBoolean("auto_setup_shown", true).apply()
            openAutoSetup()
        }
        // the camera chosen as "open on start" goes straight to full screen
        // the app closed by itself last time: say so and offer the log file
        if (savedInstanceState == null) showLastCrash()
        // a newer APK in the update folder on the phone
        if (savedInstanceState == null) com.mn.ipcamviewer.update.FolderUpdate.checkAtStart(this)
        // a newer version on GitHub: offered once at start (at most every 6 hours)
        if (savedInstanceState == null) com.mn.ipcamviewer.update.Updater.check(this, manual = false)
        if (savedInstanceState == null && !safeStart && store.get(store.startupCameraId) != null) {
            skipGridStart = true
            openPlayer(store.startupCameraId)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        // TV / big screen: start as a camera wall
        if (savedInstanceState == null && packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_LEANBACK) && store.cameras.isNotEmpty()) {
            grid.post { applyWall(true) }
        }
    }

    private var started = false
    /** the grid is hidden behind the startup camera: don't open every stream for nothing */
    private var skipGridStart = false

    // ---------------------------------------------------------------- log file / crashes
    /** true after a crash: the cameras wait until the crash dialog is closed (a camera may be the cause) */
    private var safeStart = false

    private fun showLastCrash() {
        // found by the app at its start (before this screen), so a crash in this screen is reported too
        val report = com.mn.ipcamviewer.diag.LogBook.pendingReport ?: return
        com.mn.ipcamviewer.diag.LogBook.pendingReport = null
        safeStart = true
        // a copy in the update folder, where the Files app finds it
        Thread { com.mn.ipcamviewer.update.FolderUpdate.writeText(this, "ipcam-log.txt", com.mn.ipcamviewer.diag.LogBook.fullLog(this)) }.start() // also in the chosen folder
        showLogs(report)
    }

    /** [crash]: the report of a crash just found, else the log screen opened from the menu */
    private fun showLogs(crash: String?) {
        val folder = com.mn.ipcamviewer.update.FolderUpdate.folder(this) != null
        val msg = if (crash != null) getString(R.string.crash_text) + "\n\n" + crash.lineSequence().drop(2).take(6).joinToString("\n")
        else getString(R.string.logs_text)
        MaterialAlertDialogBuilder(this)
            .setTitle(if (crash != null) R.string.crash_title else R.string.logs)
            .setMessage(msg)
            .setPositiveButton(R.string.log_share) { _, _ -> shareLog() }
            .setNeutralButton(R.string.log_save_folder) { _, _ ->
                if (!folder) { toast(getString(R.string.log_no_folder)); updateFolderPick.launch(null); return@setNeutralButton }
                Thread {
                    val ok = com.mn.ipcamviewer.update.FolderUpdate.writeText(this, "ipcam-log.txt", com.mn.ipcamviewer.diag.LogBook.fullLog(this))
                    runOnUiThread { toast(getString(if (ok) R.string.log_saved_folder else R.string.error)) }
                }.start()
            }
            .setNegativeButton(if (crash != null && safeStart) R.string.open_cameras else R.string.close, null)
            .setOnDismissListener {
                if (safeStart) {
                    safeStart = false
                    if (started) views.values.forEach { it.start() }
                }
            }
            .show()
    }

    private fun shareLog() {
        Thread {
            val f = runCatching { com.mn.ipcamviewer.diag.LogBook.exportFile(this) }.getOrNull()
            runOnUiThread {
                if (f == null || isDestroyed) return@runOnUiThread
                val uri = androidx.core.content.FileProvider.getUriForFile(this, "$packageName.apk", f)
                val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_STREAM, uri)
                    .putExtra(Intent.EXTRA_SUBJECT, "IP Camera Viewer log").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                runCatching { startActivity(Intent.createChooser(send, getString(R.string.log_share))) }
            }
        }.start()
    }

    // ---------------------------------------------------------------- delete every camera
    private fun deleteAllCameras() {
        val n = store.cameras.size
        if (n == 0) return
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.delete_all_cameras)
            .setMessage(getString(R.string.delete_all_cameras_confirm, n))
            .setPositiveButton(R.string.delete) { _, _ ->
                store.removeAll()
                syncViews()
                com.mn.ipcamviewer.service.MonitorService.sync(this)
                toast(getString(R.string.cameras_deleted, n))
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    override fun onResume() {
        super.onResume()
        // back from "allow installing apps": go on with the downloaded update
        com.mn.ipcamviewer.update.Updater.pendingInstall(this)
    }

    override fun onStart() {
        super.onStart()
        if (skipGridStart) { skipGridStart = false; return }
        syncViews()
        started = true
        if (!safeStart) views.values.forEach { it.start() }
    }

    override fun onStop() {
        super.onStop()
        started = false
        views.values.forEach { it.stop() }
    }

    override fun onDestroy() {
        views.values.forEach { it.release() }
        super.onDestroy()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        grid.requestLayout()
    }

    /** One tab per group, plus "All". Hidden while there is only one group. */
    private fun buildTabs() {
        val groups = store.groups()
        if (store.selectedGroup.isNotEmpty() && store.selectedGroup !in groups) store.selectedGroup = ""
        val wanted = listOf("") + groups
        val current = (0 until tabs.tabCount).map { tabs.getTabAt(it)?.tag as? String ?: "" }
        tabs.visibility = if (groups.size > 1 && !wall) View.VISIBLE else View.GONE
        if (wanted == current && (0 until tabs.tabCount).all { i -> tabs.getTabAt(i)?.text == tabTitle(wanted[i]) }) {
            tabs.getTabAt(wanted.indexOf(store.selectedGroup).coerceAtLeast(0))?.let { if (!it.isSelected) { buildingTabs = true; it.select(); buildingTabs = false } }
            return
        }
        buildingTabs = true
        tabs.removeAllTabs()
        for (g in wanted) {
            val t = tabs.newTab().setText(tabTitle(g)).setTag(g)
            tabs.addTab(t, g == store.selectedGroup)
            if (g.isNotEmpty()) t.view.setOnLongClickListener { showGroupMenu(g); true }
        }
        buildingTabs = false
    }

    private fun tabTitle(g: String) =
        if (g.isEmpty()) getString(R.string.all_cameras) + " (${store.cameras.size})" else "$g (${store.inGroup(g).size})"

    private fun showGroupMenu(g: String) {
        MaterialAlertDialogBuilder(this)
            .setTitle(g)
            .setItems(arrayOf(getString(R.string.rename_group), getString(R.string.delete_group))) { _, i ->
                if (i == 0) renameGroup(g) else confirmDeleteGroup(g)
            }
            .show()
    }

    private fun confirmDeleteGroup(g: String) {
        val cams = store.inGroup(g)
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.delete_group)
            .setMessage(getString(R.string.confirm_delete_group, g, cams.size))
            .setPositiveButton(R.string.delete) { _, _ ->
                cams.forEach { store.remove(it.id) }
                store.selectedGroup = ""
                syncViews()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun renameGroup(g: String) {
        val input = android.widget.EditText(this).apply { setText(g); setSelection(g.length); isSingleLine = true }
        val pad = (20 * resources.displayMetrics.density).toInt()
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.rename_group)
            .setView(android.widget.FrameLayout(this).apply { setPadding(pad, pad / 2, pad, 0); addView(input) })
            .setPositiveButton(R.string.save) { _, _ -> store.renameGroup(g, input.text.toString()); syncViews() }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun moveToGroup(id: String) {
        val cam = store.get(id) ?: return
        val groups = store.groups()
        val items = (groups + getString(R.string.new_group)).toTypedArray()
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.move_to_group)
            .setItems(items) { _, i ->
                if (i < groups.size) { cam.group = groups[i]; store.save(); syncViews() }
                else {
                    val input = android.widget.EditText(this).apply { hint = getString(R.string.group_name); isSingleLine = true }
                    val pad = (20 * resources.displayMetrics.density).toInt()
                    MaterialAlertDialogBuilder(this)
                        .setTitle(R.string.new_group)
                        .setView(android.widget.FrameLayout(this).apply { setPadding(pad, pad / 2, pad, 0); addView(input) })
                        .setPositiveButton(R.string.save) { _, _ ->
                            val n = input.text.toString().trim()
                            if (n.isNotEmpty()) { cam.group = n; store.save(); store.selectedGroup = n; syncViews() }
                        }
                        .setNegativeButton(R.string.cancel, null)
                        .show()
                }
            }
            .show()
    }

    /** Create / update / remove tiles to match the stored camera list (only the selected group plays). */
    private fun syncViews() {
        buildTabs()
        val shown = store.inGroup(store.selectedGroup)
        val ids = shown.map { it.id }.toSet()
        views.keys.filter { it !in ids }.forEach { id -> views.remove(id)?.let { it.release(); grid.removeView(it) } }
        for (cam in shown) {
            val existing = views[cam.id]
            if (existing != null && existing.camera == cam) continue
            existing?.let { it.release(); grid.removeView(it) }
            val v = CameraView(this).apply {
                bind(cam.copy())
                preferSubStream = true // small tiles: sub stream; full screen plays the main stream
                listener = this@MainActivity
                showOverlay = store.showOverlay
                isClickable = true
                isLongClickable = true
                setOnClickListener { openPlayer(cam.id) }
                setOnLongClickListener { showTileMenu(this); true }
            }
            views[cam.id] = v
        }
        val wanted = shown.mapNotNull { views[it.id] }
        val current = (0 until grid.childCount).map { grid.getChildAt(it) }
        if (wanted != current) {
            grid.removeAllViews()
            wanted.forEach { grid.addView(it) }
            // re-attached views get a new video surface: restart their streams
            if (started) wanted.forEach { if (it.status == CameraView.Status.IDLE) it.start() else it.reconnect() }
        }
        empty.visibility = if (store.cameras.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun openAutoSetup() = startActivity(Intent(this, AutoSetupActivity::class.java))

    private fun openPlayer(id: String) {
        // close the grid's streams first: a DVR / NVR allows only a few streams at the same time
        started = false
        views.values.forEach { it.stop() }
        startActivity(Intent(this, PlayerActivity::class.java).putExtra(PlayerActivity.EXTRA_ID, id))
    }

    private fun showTileMenu(v: CameraView) {
        val id = v.camera.id
        PopupMenu(this, v).apply {
            menu.add(0, 8, 0, R.string.open_full)
            if (v.recording) menu.add(0, 2, 0, R.string.stop_record)
            menu.add(0, 3, 0, R.string.reconnect)
            menu.add(0, 12, 0, R.string.diagnostics)
            menu.add(0, 9, 0, R.string.open_on_start).apply { isCheckable = true; isChecked = store.startupCameraId == id }
            menu.add(0, 10, 0, R.string.ai).apply { isCheckable = true; isChecked = v.camera.aiEnabled }
            menu.add(0, 11, 0, R.string.move_to_group)
            menu.add(0, 4, 0, R.string.edit)
            menu.add(0, 5, 0, R.string.move_up)
            menu.add(0, 6, 0, R.string.move_down)
            menu.add(0, 7, 0, R.string.delete)
            setOnMenuItemClickListener { item ->
                when (item.itemId) {
                    8 -> openPlayer(id)
                    11 -> moveToGroup(id)
                    10 -> {
                        val on = !v.camera.aiEnabled
                        v.camera.aiEnabled = on
                        store.get(id)?.aiEnabled = on
                        store.save()
                        v.reconnect() // AI needs the full-resolution main stream
                        Toast.makeText(this@MainActivity, if (on) R.string.ai_on else R.string.ai_off, Toast.LENGTH_SHORT).show()
                    }
                    9 -> {
                        val on = store.startupCameraId != id
                        store.startupCameraId = if (on) id else ""
                        Toast.makeText(this@MainActivity, if (on) getString(R.string.startup_set, v.camera.name) else getString(R.string.startup_cleared), Toast.LENGTH_SHORT).show()
                    }
                    2 -> v.stopRecording()
                    3 -> v.reconnect()
                    12 -> DiagnosticsDialog.show(this@MainActivity, v)
                    4 -> startActivity(Intent(this@MainActivity, EditCameraActivity::class.java).putExtra(EditCameraActivity.EXTRA_ID, id))
                    5 -> { store.move(id, -1); syncViews() }
                    6 -> { store.move(id, 1); syncViews() }
                    7 -> confirmDelete(id)
                }
                true
            }
            show()
        }
    }

    private fun showAiSettings() {
        // plates are read on the phone only; forget any token saved by an older version
        getSharedPreferences("ipcam", MODE_PRIVATE).edit().remove("plate_token").remove("plate_region").apply()
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.ai_settings)
            .setMessage(R.string.ai_settings_text)
            .setPositiveButton(android.R.string.ok, null)
            .show()
    }

    // ---------------------------------------------------------------- wall mode (TV / big screen)
    private var wall = false
    private val wallCycle = object : Runnable {
        override fun run() {
            if (!wall) return
            val groups = store.groups()
            if (groups.size > 1) {
                val i = groups.indexOf(store.selectedGroup)
                store.selectedGroup = groups[(i + 1) % groups.size]
                syncViews()
            }
            grid.postDelayed(this, wallSeconds() * 1000L)
        }
    }

    private fun wallSeconds() = getSharedPreferences("ipcam", MODE_PRIVATE).getInt("wall_seconds", 20)

    /** full screen grid without bars; with several groups they take turns every few seconds */
    private fun setWallMode() {
        if (store.groups().size > 1) {
            val opts = intArrayOf(0, 10, 20, 30, 60)
            MaterialAlertDialogBuilder(this).setTitle(R.string.wall_cycle)
                .setItems(opts.map { if (it == 0) getString(R.string.wall_no_cycle) else getString(R.string.every_seconds, it) }.toTypedArray()) { _, i ->
                    getSharedPreferences("ipcam", MODE_PRIVATE).edit().putInt("wall_seconds", opts[i]).apply()
                    applyWall(true)
                }.show()
            return
        }
        applyWall(true)
    }

    private fun applyWall(on: Boolean) {
        wall = on
        leaveWall.isEnabled = on
        val vis = if (on) View.GONE else View.VISIBLE
        for (id in intArrayOf(R.id.topBar, R.id.topLine, R.id.fab)) findViewById<View>(id).visibility = vis
        if (on) tabs.visibility = View.GONE else buildTabs()
        val ctl = androidx.core.view.WindowInsetsControllerCompat(window, window.decorView)
        grid.removeCallbacks(wallCycle)
        if (on) {
            ctl.hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
            ctl.systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            toast(getString(R.string.wall_exit_hint))
            if (wallSeconds() > 0 && store.groups().size > 1) {
                if (store.selectedGroup.isEmpty()) { store.selectedGroup = store.groups().first(); syncViews() }
                grid.postDelayed(wallCycle, wallSeconds() * 1000L)
            }
        } else {
            ctl.show(androidx.core.view.WindowInsetsCompat.Type.systemBars())
        }
    }

    private val leaveWall = object : androidx.activity.OnBackPressedCallback(false) {
        override fun handleOnBackPressed() = applyWall(false)
    }

    private fun confirmDelete(id: String) {
        val cam = store.get(id) ?: return
        MaterialAlertDialogBuilder(this)
            .setMessage(getString(R.string.confirm_delete, cam.name))
            .setPositiveButton(R.string.delete) { _, _ -> store.remove(id); syncViews() }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        when (item.itemId) {
            R.id.action_network_scan -> startActivity(Intent(this, NetworkScanActivity::class.java))
            R.id.action_events -> startActivity(Intent(this, EventsActivity::class.java))
            R.id.action_ai_settings -> showAiSettings()
            R.id.action_alerts -> AlertsDialog.show(this, { askNotificationPermission() }) { com.mn.ipcamviewer.service.MonitorService.sync(this) }
            R.id.action_plate_lists -> PlateListsDialog.show(this)
            R.id.action_stats -> startActivity(Intent(this, StatsActivity::class.java))
            R.id.action_wall -> setWallMode()
            R.id.action_backup -> showBackup()
            R.id.action_pin -> PinDialog.show(this)
            R.id.action_group_by_ip -> {
                store.cameras.forEach { it.group = "" }
                store.save()
                syncViews()
            }
            R.id.action_overlay -> {
                store.showOverlay = !store.showOverlay
                item.isChecked = store.showOverlay
                views.values.forEach { it.showOverlay = store.showOverlay }
            }
            R.id.action_language -> chooseLanguage()
            R.id.action_update -> com.mn.ipcamviewer.update.Updater.check(this, manual = true)
            R.id.action_update_folder -> updateFolderPick.launch(null)
            R.id.action_update_file -> updateFilePick.launch(arrayOf("application/vnd.android.package-archive", "application/octet-stream", "*/*"))
            R.id.action_logs -> showLogs(null)
            R.id.action_delete_all -> deleteAllCameras()
            R.id.action_about -> MaterialAlertDialogBuilder(this).setTitle(R.string.app_name)
                .setMessage(getString(R.string.about_text) + "\n\nv" + packageManager.getPackageInfo(packageName, 0).versionName)
                .setPositiveButton(android.R.string.ok, null).show()
            else -> return super.onOptionsItemSelected(item)
        }
        return true
    }

    private fun askNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        else runCatching {
            // notifications were turned off in the phone's settings: open them
            startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
        }.onFailure { toast(getString(R.string.alerts_no_permission)) }
    }

    private fun showBackup() {
        MaterialAlertDialogBuilder(this).setTitle(R.string.backup)
            .setItems(arrayOf(getString(R.string.backup_save), getString(R.string.backup_restore))) { _, i ->
                if (i == 0) MaterialAlertDialogBuilder(this).setTitle(R.string.backup_save)
                    .setMessage(R.string.backup_warning)
                    .setPositiveButton(R.string.continue_) { _, _ ->
                        val day = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
                        runCatching { backupSave.launch("IPCam-backup-$day.json") }.onFailure { toast(getString(R.string.backup_failed, it.message ?: "")) }
                    }
                    .setNegativeButton(R.string.cancel, null).show()
                else runCatching { backupOpen.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }
                    .onFailure { toast(getString(R.string.backup_failed, it.message ?: "")) }
            }
            .show()
    }

    private fun writeBackup(uri: Uri) {
        try {
            val lists = PlateLists.get(this)
            val prefs = getSharedPreferences("ipcam", MODE_PRIVATE).all
            val text = Backup.build(store.cameras.toList(), lists.get(PlateList.BLACK), lists.get(PlateList.WHITE), prefs, System.currentTimeMillis())
            contentResolver.openOutputStream(uri, "wt")!!.use { it.write(text.toByteArray()) }
            toast(getString(R.string.backup_saved, store.cameras.size))
        } catch (e: Exception) {
            toast(getString(R.string.backup_failed, e.message ?: e.javaClass.simpleName))
        }
    }

    private fun readBackup(uri: Uri) {
        val parsed = try {
            val text = contentResolver.openInputStream(uri)!!.use { it.readBytes().toString(Charsets.UTF_8) }
            Backup.parse(text)
        } catch (e: IllegalArgumentException) {
            toast(getString(R.string.backup_not_valid)); return
        } catch (e: Exception) {
            toast(getString(R.string.backup_failed, e.message ?: e.javaClass.simpleName)); return
        }
        MaterialAlertDialogBuilder(this).setTitle(R.string.backup_restore)
            .setMessage(getString(R.string.restore_question, parsed.cameras.size))
            .setPositiveButton(R.string.restore_add) { _, _ -> applyBackup(parsed, replace = false) }
            .setNeutralButton(R.string.restore_replace) { _, _ -> applyBackup(parsed, replace = true) }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun applyBackup(p: Backup.Parsed, replace: Boolean) {
        val cams = if (replace) p.cameras else Backup.merge(store.cameras, p.cameras)
        store.cameras.clear()
        store.cameras.addAll(cams)
        store.save()
        val lists = PlateLists.get(this)
        if (replace) {
            lists.set(PlateList.BLACK, p.black)
            lists.set(PlateList.WHITE, p.white)
            val e = getSharedPreferences("ipcam", MODE_PRIVATE).edit()
            for ((k, v) in p.settings) when (v) {
                is Boolean -> e.putBoolean(k, v)
                is String -> e.putString(k, v)
                is Number -> e.putInt(k, v.toInt())
            }
            e.apply()
        } else {
            p.black.forEach { lists.add(PlateList.BLACK, it) }
            p.white.forEach { lists.add(PlateList.WHITE, it) }
        }
        grid.columns = store.gridColumns
        views.values.forEach { it.showOverlay = store.showOverlay }
        invalidateOptionsMenu()
        syncViews()
        if (started) views.values.forEach { if (it.status == CameraView.Status.IDLE) it.start() }
        com.mn.ipcamviewer.service.MonitorService.sync(this)
        com.mn.ipcamviewer.widget.CameraWidget.updateAll(this)
        toast(getString(R.string.restored, p.cameras.size))
    }

    private fun chooseLayout() {
        val options = arrayOf(getString(R.string.layout_auto)) + (1..4).map { getString(R.string.layout_cols, it) }
        MaterialAlertDialogBuilder(this).setTitle(R.string.layout)
            .setSingleChoiceItems(options, store.gridColumns.coerceIn(0, 4)) { d, which ->
                store.gridColumns = which
                grid.columns = which
                d.dismiss()
            }.show()
    }

    private fun chooseLanguage() {
        val tags = arrayOf("ckb", "en")
        val names = arrayOf("کوردی (سۆرانی)", "English")
        val current = AppCompatDelegate.getApplicationLocales().toLanguageTags()
        MaterialAlertDialogBuilder(this).setTitle(R.string.language)
            .setSingleChoiceItems(names, if (current.startsWith("en")) 1 else 0) { d, which ->
                d.dismiss()
                AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tags[which]))
            }.show()
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_LONG).show()

    // CameraView.Listener
    override fun onMessage(view: CameraView, text: String) = toast(text)
    override fun onMotion(view: CameraView) = toast(getString(R.string.motion_detected, view.camera.name))
}
