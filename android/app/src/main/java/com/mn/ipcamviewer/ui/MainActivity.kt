package com.mn.ipcamviewer.ui

import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.WindowManager
import android.widget.PopupMenu
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.floatingactionbutton.FloatingActionButton
import com.mn.ipcamviewer.R
import com.mn.ipcamviewer.data.CameraStore
import com.mn.ipcamviewer.player.CameraView

class MainActivity : AppCompatActivity(), CameraView.Listener {
    private lateinit var store: CameraStore
    private lateinit var grid: GridContainer
    private lateinit var empty: View
    private val views = LinkedHashMap<String, CameraView>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        store = CameraStore.get(this)
        grid = findViewById(R.id.grid)
        empty = findViewById(R.id.empty)
        setSupportActionBar(findViewById<MaterialToolbar>(R.id.toolbar))
        findViewById<FloatingActionButton>(R.id.fab).setOnClickListener {
            startActivity(Intent(this, EditCameraActivity::class.java))
        }
        findViewById<View>(R.id.emptyScan).setOnClickListener { openAutoSetup() }
        grid.columns = store.gridColumns
        // first start without cameras: go straight to the automatic network scan
        val prefs = getSharedPreferences("ipcam", MODE_PRIVATE)
        if (savedInstanceState == null && store.cameras.isEmpty() && !prefs.getBoolean("auto_setup_shown", false)) {
            prefs.edit().putBoolean("auto_setup_shown", true).apply()
            openAutoSetup()
        }
        // the camera chosen as "open on start" goes straight to full screen
        if (savedInstanceState == null && store.get(store.startupCameraId) != null) {
            skipGridStart = true
            openPlayer(store.startupCameraId)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    private var started = false
    /** the grid is hidden behind the startup camera: don't open every stream for nothing */
    private var skipGridStart = false

    override fun onStart() {
        super.onStart()
        if (skipGridStart) { skipGridStart = false; return }
        syncViews()
        started = true
        views.values.forEach { it.start() }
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

    /** Create / update / remove tiles to match the stored camera list. */
    private fun syncViews() {
        val ids = store.cameras.map { it.id }.toSet()
        views.keys.filter { it !in ids }.forEach { id -> views.remove(id)?.let { it.release(); grid.removeView(it) } }
        for (cam in store.cameras) {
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
        val wanted = store.cameras.mapNotNull { views[it.id] }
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

    private fun openPlayer(id: String) =
        startActivity(Intent(this, PlayerActivity::class.java).putExtra(PlayerActivity.EXTRA_ID, id))

    private fun showTileMenu(v: CameraView) {
        val id = v.camera.id
        PopupMenu(this, v).apply {
            menu.add(0, 8, 0, R.string.open_full)
            if (v.recording) menu.add(0, 2, 0, R.string.stop_record)
            menu.add(0, 3, 0, R.string.reconnect)
            menu.add(0, 9, 0, R.string.open_on_start).apply { isCheckable = true; isChecked = store.startupCameraId == id }
            menu.add(0, 10, 0, R.string.ai).apply { isCheckable = true; isChecked = v.camera.aiEnabled }
            menu.add(0, 4, 0, R.string.edit)
            menu.add(0, 5, 0, R.string.move_up)
            menu.add(0, 6, 0, R.string.move_down)
            menu.add(0, 7, 0, R.string.delete)
            setOnMenuItemClickListener { item ->
                when (item.itemId) {
                    8 -> openPlayer(id)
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
        val pad = (20 * resources.displayMetrics.density).toInt()
        val token = android.widget.EditText(this).apply {
            hint = getString(R.string.plate_token)
            setText(com.mn.ipcamviewer.ai.AiSettings.cloudToken(this@MainActivity))
            isSingleLine = true
        }
        val region = android.widget.EditText(this).apply {
            hint = getString(R.string.plate_region)
            setText(com.mn.ipcamviewer.ai.AiSettings.region(this@MainActivity))
            isSingleLine = true
        }
        val box = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            setPadding(pad, pad / 2, pad, 0)
            addView(android.widget.TextView(context).apply { text = getString(R.string.ai_settings_text) })
            addView(android.widget.TextView(context).apply { text = getString(R.string.plate_token); setPadding(0, pad, 0, 0) })
            addView(token)
            addView(android.widget.TextView(context).apply { text = getString(R.string.plate_region) })
            addView(region)
        }
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.ai_settings)
            .setView(android.widget.ScrollView(this).apply { addView(box) })
            .setPositiveButton(R.string.save) { _, _ ->
                com.mn.ipcamviewer.ai.AiSettings.setCloudToken(this, token.text.toString())
                com.mn.ipcamviewer.ai.AiSettings.setRegion(this, region.text.toString())
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun confirmDelete(id: String) {
        val cam = store.get(id) ?: return
        MaterialAlertDialogBuilder(this)
            .setMessage(getString(R.string.confirm_delete, cam.name))
            .setPositiveButton(R.string.delete) { _, _ -> store.remove(id); syncViews() }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.main, menu)
        menu.findItem(R.id.action_overlay).isChecked = store.showOverlay
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        when (item.itemId) {
            R.id.action_discover -> openAutoSetup()
            R.id.action_events -> startActivity(Intent(this, EventsActivity::class.java))
            R.id.action_ai_settings -> showAiSettings()
            R.id.action_layout -> chooseLayout()
            R.id.action_overlay -> {
                store.showOverlay = !store.showOverlay
                item.isChecked = store.showOverlay
                views.values.forEach { it.showOverlay = store.showOverlay }
            }
            R.id.action_language -> chooseLanguage()
            R.id.action_about -> MaterialAlertDialogBuilder(this).setTitle(R.string.app_name)
                .setMessage(getString(R.string.about_text) + "\n\nv" + packageManager.getPackageInfo(packageName, 0).versionName)
                .setPositiveButton(android.R.string.ok, null).show()
            else -> return super.onOptionsItemSelected(item)
        }
        return true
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
