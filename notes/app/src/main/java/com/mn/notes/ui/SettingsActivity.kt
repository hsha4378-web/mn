package com.mn.notes.ui

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.activity.enableEdgeToEdge
import androidx.biometric.BiometricManager
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.lifecycleScope
import com.google.android.material.color.MaterialColors
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.materialswitch.MaterialSwitch
import com.mn.notes.R
import com.mn.notes.data.Backup
import com.mn.notes.data.Db
import com.mn.notes.data.Images
import com.mn.notes.data.Prefs
import com.mn.notes.databinding.ActivitySettingsBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class SettingsActivity : AppCompatActivity() {
    private lateinit var b: ActivitySettingsBinding

    private val setPin = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { build() }
    private val removePin = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode == RESULT_OK) { Prefs.clearPin(); build() }
    }
    private val changePin = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode == RESULT_OK)
            setPin.launch(Intent(this, LockActivity::class.java).putExtra(LockActivity.EXTRA_MODE, LockActivity.MODE_SET))
    }
    private val exportFile = registerForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        uri ?: return@registerForActivityResult
        busy({ contentResolver.openOutputStream(uri)!!.use { Backup.export(applicationContext, it) }; true }) {
            toast(if (it) R.string.export_done else R.string.failed)
        }
    }
    private val importFile = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@registerForActivityResult
        busy({ contentResolver.openInputStream(uri)!!.use { Backup.import(applicationContext, it) } }) { n ->
            if (n < 0) toast(R.string.import_bad) else toast(getString(R.string.import_done, n))
            build()
        }
    }
    private val pickFolder = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        uri ?: return@registerForActivityResult
        try {
            contentResolver.takePersistableUriPermission(uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        } catch (e: Exception) { toast(R.string.failed); return@registerForActivityResult }
        Prefs.backupTree = uri.toString()
        Prefs.backupTipDismissed = true
        backupNow()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(b.root)
        enableEdgeToEdge()
        ViewCompat.setOnApplyWindowInsetsListener(b.root) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            b.toolbar.updatePadding(top = bars.top, left = bars.left, right = bars.right)
            b.list.updatePadding(bottom = bars.bottom + dp(24))
            insets
        }
        b.toolbar.setNavigationOnClickListener { finish() }
    }

    override fun onResume() {
        super.onResume()
        build()
    }

    private fun <T> busy(work: () -> T, done: (T) -> Unit) {
        val d = MaterialAlertDialogBuilder(this).setMessage(R.string.working).setCancelable(false).show()
        lifecycleScope.launch {
            val r = withContext(Dispatchers.IO) { runCatching(work) }
            d.dismiss()
            r.onSuccess(done).onFailure { toast(R.string.failed) }
        }
    }

    private fun backupNow() = busy({ Backup.autoBackup(applicationContext, force = true) }) {
        toast(if (it) R.string.export_done else R.string.failed); build()
    }

    // ---------- building the list ----------

    private fun build() {
        val l = b.list
        l.removeAllViews()

        header(R.string.sec_backup)
        val tree = Prefs.backupTree
        if (tree.isEmpty()) {
            row(getString(R.string.auto_backup), getString(R.string.auto_backup_off)) { pickFolder.launch(null) }
        } else {
            val last = if (Prefs.lastAutoBackup == 0L) getString(R.string.never) else formatDateTime(Prefs.lastAutoBackup)
            row(getString(R.string.auto_backup),
                getString(R.string.auto_backup_on, Backup.folderName(this), last) + "\n\n" + getString(R.string.auto_backup_explain)) {
                MaterialAlertDialogBuilder(this)
                    .setTitle(R.string.auto_backup)
                    .setItems(arrayOf(getString(R.string.backup_now), getString(R.string.change), getString(R.string.auto_backup_disable))) { _, w ->
                        when (w) {
                            0 -> backupNow()
                            1 -> pickFolder.launch(null)
                            2 -> {
                                runCatching { contentResolver.releasePersistableUriPermission(Uri.parse(tree),
                                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION) }
                                Prefs.backupTree = ""; build()
                            }
                        }
                    }.show()
            }
        }
        row(getString(R.string.export), getString(R.string.export_sub)) {
            exportFile.launch("MyNotes-" + SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) + ".zip")
        }
        row(getString(R.string.import_), getString(R.string.import_sub)) {
            importFile.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream"))
        }
        row(getString(R.string.cloud_backup), getString(R.string.cloud_backup_sub), null)

        header(R.string.sec_security)
        if (!Prefs.hasPin) {
            row(getString(R.string.app_lock), getString(R.string.app_lock_off)) {
                setPin.launch(Intent(this, LockActivity::class.java).putExtra(LockActivity.EXTRA_MODE, LockActivity.MODE_SET))
            }
        } else {
            row(getString(R.string.app_lock), getString(R.string.app_lock_on), null)
            row(getString(R.string.change_pin), null) {
                changePin.launch(Intent(this, LockActivity::class.java).putExtra(LockActivity.EXTRA_MODE, LockActivity.MODE_VERIFY))
            }
            row(getString(R.string.remove_pin), null) {
                removePin.launch(Intent(this, LockActivity::class.java).putExtra(LockActivity.EXTRA_MODE, LockActivity.MODE_VERIFY))
            }
            val bioOk = BiometricManager.from(this).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) ==
                BiometricManager.BIOMETRIC_SUCCESS
            switchRow(getString(R.string.biometric), if (bioOk) null else getString(R.string.biometric_na),
                Prefs.biometric && bioOk, bioOk) { Prefs.biometric = it }
            val timeouts = arrayOf(R.string.timeout_now, R.string.timeout_1, R.string.timeout_5).map { getString(it) }
            row(getString(R.string.lock_timeout), timeouts[Prefs.lockTimeout]) {
                choose(R.string.lock_timeout, timeouts, Prefs.lockTimeout) { Prefs.lockTimeout = it; build() }
            }
        }
        switchRow(getString(R.string.secure_screen), getString(R.string.secure_screen_sub), Prefs.secureScreen, true) {
            Prefs.secureScreen = it
            recreate()
        }

        header(R.string.sec_appearance)
        val themes = listOf(R.string.theme_system, R.string.theme_light, R.string.theme_dark).map { getString(it) }
        val modes = listOf(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM, AppCompatDelegate.MODE_NIGHT_NO, AppCompatDelegate.MODE_NIGHT_YES)
        val tIndex = modes.indexOf(Prefs.nightMode).coerceAtLeast(0)
        row(getString(R.string.theme), themes[tIndex]) {
            choose(R.string.theme, themes, tIndex) { Prefs.nightMode = modes[it]; AppCompatDelegate.setDefaultNightMode(modes[it]) }
        }
        val langs = listOf("کوردی (سۆرانی)", "English")
        val tags = listOf("ckb", "en")
        val cur = AppCompatDelegate.getApplicationLocales().toLanguageTags()
        val lIndex = if (cur.startsWith("en")) 1 else 0
        row(getString(R.string.language), langs[lIndex]) {
            choose(R.string.language, langs, lIndex) {
                AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tags[it]))
            }
        }
        val sizes = listOf(R.string.size_small, R.string.size_normal, R.string.size_large).map { getString(it) }
        row(getString(R.string.text_size), sizes[Prefs.textSize]) {
            choose(R.string.text_size, sizes, Prefs.textSize) { Prefs.textSize = it; build() }
        }

        header(R.string.sec_data)
        val notes = Db.all()
        val stats = getString(R.string.stats, notes.count { it.trashed == 0L }, notes.sumOf { it.images.size },
            formatSize(Images.totalSize(this) + getDatabasePath("notes.db").length()))
        row(stats, getString(R.string.trash_info), null)
        val trashed = notes.filter { it.trashed != 0L }
        if (trashed.isNotEmpty()) row(getString(R.string.empty_trash_now), null) {
            Dialogs.confirm(this, R.string.empty_trash_confirm, R.string.delete_forever) {
                busy({ Db.deleteForever(trashed.map { it.id }) }) { build() }
            }
        }

        header(R.string.about)
        val version = packageManager.getPackageInfo(packageName, 0).versionName ?: ""
        row(getString(R.string.app_name), getString(R.string.version, version), null)
    }

    private fun choose(title: Int, items: List<String>, checked: Int, onPick: (Int) -> Unit) {
        var d: AlertDialog? = null
        d = MaterialAlertDialogBuilder(this)
            .setTitle(title)
            .setSingleChoiceItems(items.toTypedArray(), checked) { _, w -> d?.dismiss(); onPick(w) }
            .show()
    }

    private fun header(res: Int) {
        b.list.addView(TextView(this).apply {
            setText(res)
            setTextColor(MaterialColors.getColor(this, androidx.appcompat.R.attr.colorPrimary))
            textSize = 14f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setPadding(dp(20), dp(24), dp(20), dp(6))
        })
    }

    private fun rowView(title: String, sub: String?): LinearLayout {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(12), dp(20), dp(12))
        }
        box.addView(TextView(this).apply {
            text = title
            textSize = 16f
            setTextColor(MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurface))
        })
        if (!sub.isNullOrEmpty()) box.addView(TextView(this).apply {
            text = sub
            textSize = 13f
            alpha = 0.7f
            setPadding(0, dp(2), 0, 0)
        })
        return box
    }

    private fun row(title: String, sub: String?, onClick: (() -> Unit)?) {
        val v = rowView(title, sub)
        if (onClick != null) {
            v.isClickable = true
            val tv = android.util.TypedValue()
            theme.resolveAttribute(android.R.attr.selectableItemBackground, tv, true)
            v.setBackgroundResource(tv.resourceId)
            v.setOnClickListener { onClick() }
        }
        b.list.addView(v)
    }

    private fun switchRow(title: String, sub: String?, checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
        val line = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        val text = rowView(title, sub)
        line.addView(text, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        val sw = MaterialSwitch(this).apply {
            isChecked = checked
            isEnabled = enabled
            setOnCheckedChangeListener { _, c -> onChange(c) }
        }
        line.addView(sw, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            .apply { marginEnd = dp(16) })
        if (enabled) line.setOnClickListener { sw.toggle() }
        text.alpha = if (enabled) 1f else 0.5f
        b.list.addView(line)
        line.visibility = View.VISIBLE
    }
}
