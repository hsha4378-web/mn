package com.mn.notes.ui

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Paint
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.text.format.DateFormat
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.ImageView
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.chip.Chip
import com.google.android.material.color.MaterialColors
import com.google.android.material.datepicker.MaterialDatePicker
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.timepicker.MaterialTimePicker
import com.google.android.material.timepicker.TimeFormat
import com.mn.notes.R
import com.mn.notes.data.CheckItem
import com.mn.notes.data.Checklist
import com.mn.notes.data.Db
import com.mn.notes.data.Images
import com.mn.notes.data.Note
import com.mn.notes.data.NoteColors
import com.mn.notes.data.Prefs
import com.mn.notes.data.Reminders
import com.mn.notes.databinding.ActivityEditorBinding
import com.mn.notes.databinding.ItemCheckBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.util.Calendar
import java.util.TimeZone
import java.util.UUID

class EditorActivity : AppCompatActivity() {
    companion object {
        const val EXTRA_ID = "id"
        const val EXTRA_CHECKLIST = "checklist"
        const val EXTRA_CATEGORY = "category"
    }

    private lateinit var b: ActivityEditorBinding
    private lateinit var note: Note
    /** what is stored in the database, to know if anything changed */
    private var saved: Note? = null
    private var verified = false
    private var cameraTarget: String? = null
    private var removedImages = false
    private val imageAdapter = ImageStripAdapter()

    private val pickImages = registerForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(30)) { uris ->
        addImages(uris)
    }
    private val takePhoto = registerForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val name = cameraTarget ?: return@registerForActivityResult
        cameraTarget = null
        if (ok && Images.file(this, name).length() > 0) {
            note.images.add(name); renderImages(); saveNow()
        } else Images.file(this, name).delete()
    }
    private val viewer = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val removed = r.data?.getStringArrayListExtra(ImageViewerActivity.EXTRA_REMOVED) ?: return@registerForActivityResult
        if (removed.isNotEmpty()) {
            note.images.removeAll(removed.toSet()); removedImages = true; renderImages(); saveNow()
        }
    }
    private val verify = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode == RESULT_OK) { verified = true; b.content.visibility = View.VISIBLE } else finish()
    }
    private val setPin = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode == RESULT_OK) { note.locked = true; verified = true; saveNow(); invalidateOptionsMenu2() }
    }
    private val notifPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (!ok) toast(R.string.notif_permission)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivityEditorBinding.inflate(layoutInflater)
        setContentView(b.root)
        edgeToEdge(b.root)

        val restored = savedInstanceState?.getString("note")?.let { s ->
            Note.fromJson(JSONObject(s)).also { it.id = savedInstanceState.getLong("id") }
        }
        cameraTarget = savedInstanceState?.getString("camera")
        verified = savedInstanceState?.getBoolean("verified") ?: false
        val id = intent.getLongExtra(EXTRA_ID, 0)
        note = restored ?: if (id != 0L) (Db.get(id) ?: run { finish(); return }) else Note(
            isChecklist = intent.getBooleanExtra(EXTRA_CHECKLIST, false),
            category = intent.getStringExtra(EXTRA_CATEGORY) ?: "",
        )
        if (note.id != 0L) saved = Db.get(note.id)

        b.toolbar.setNavigationOnClickListener { finish() }
        b.toolbar.inflateMenu(R.menu.editor)
        b.toolbar.setOnMenuItemClickListener { onMenu(it.itemId); true }
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() { finish() }
        })

        b.images.layoutManager = LinearLayoutManager(this, RecyclerView.HORIZONTAL, false)
        b.images.adapter = imageAdapter
        b.title.setText(note.title)
        b.body.setText(if (note.isChecklist) "" else note.body)
        b.body.textSize = Prefs.bodyTextSp
        b.addItem.setOnClickListener { addRow(CheckItem(""), b.checklist.childCount, true) }
        val watcher = object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, c: Int, d: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, c: Int, d: Int) {}
            override fun afterTextChanged(s: Editable?) { updateFooter() }
        }
        b.title.addTextChangedListener(watcher)
        b.body.addTextChangedListener(watcher)

        renderAll()
        if (note.id == 0L && savedInstanceState == null) {
            if (note.isChecklist) addRow(CheckItem(""), 0, true) else b.body.requestFocus()
        }
        if (note.locked && Prefs.hasPin && !verified) {
            b.content.visibility = View.INVISIBLE
            verify.launch(Intent(this, LockActivity::class.java).putExtra(LockActivity.EXTRA_MODE, LockActivity.MODE_VERIFY))
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        sync()
        outState.putString("note", note.toJson().toString())
        outState.putLong("id", note.id)
        outState.putString("camera", cameraTarget)
        outState.putBoolean("verified", verified)
    }

    override fun onPause() {
        super.onPause()
        saveNow()
    }

    override fun finish() {
        saveNow()
        if (removedImages) {
            val app = applicationContext
            lifecycleScope.launch(Dispatchers.IO) { Images.deleteUnused(app) }
        }
        super.finish()
    }

    // ---------- reading the screen into the note ----------

    private fun sync() {
        if (!::b.isInitialized || !::note.isInitialized) return
        note.title = b.title.text.toString()
        note.body = if (note.isChecklist) Checklist.serialize(readRows()) else b.body.text.toString()
    }

    private fun readRows(): List<CheckItem> = (0 until b.checklist.childCount).map { i ->
        val r = ItemCheckBinding.bind(b.checklist.getChildAt(i))
        CheckItem(r.text.text.toString(), r.check.isChecked)
    }.filter { it.text.isNotBlank() }

    /** Stores the note if it changed. An empty new note is not kept. */
    private fun saveNow() {
        if (!::note.isInitialized || (note.locked && Prefs.hasPin && !verified)) return
        sync()
        if (note.isEmpty) {
            if (note.id != 0L) { Db.deleteForever(listOf(note.id)); note.id = 0; saved = null }
            return
        }
        val old = saved
        val same = old != null && old.title == note.title && old.body == note.body && old.isChecklist == note.isChecklist &&
            old.color == note.color && old.pinned == note.pinned && old.archived == note.archived &&
            old.trashed == note.trashed && old.locked == note.locked && old.category == note.category &&
            old.reminder == note.reminder && old.images == note.images
        if (same) return
        val contentChanged = old == null || old.title != note.title || old.body != note.body || old.images != note.images
        Db.save(note, touch = contentChanged)
        Reminders.schedule(this, note)
        saved = note.deepCopy()
        updateFooter()
    }

    // ---------- drawing ----------

    private fun renderAll() {
        val color = NoteColors.get(this, note.color)
            ?: MaterialColors.getColor(b.root, com.google.android.material.R.attr.colorSurface)
        b.root.setBackgroundColor(color)
        b.body.visibility = if (note.isChecklist) View.GONE else View.VISIBLE
        b.checklist.visibility = if (note.isChecklist) View.VISIBLE else View.GONE
        b.addItem.visibility = b.checklist.visibility
        if (note.isChecklist && b.checklist.childCount == 0) {
            Checklist.parse(note.body).forEachIndexed { i, it -> addRow(it, i, false) }
        }
        renderImages()
        renderChips()
        invalidateOptionsMenu2()
        updateFooter()
    }

    private fun renderImages() {
        imageAdapter.names = note.images.toList()
        imageAdapter.notifyDataSetChanged()
        b.images.visibility = if (note.images.isEmpty()) View.GONE else View.VISIBLE
    }

    private fun renderChips() {
        b.infoChips.removeAllViews()
        if (note.category.isNotBlank()) b.infoChips.addView(Chip(this).apply {
            text = note.category
            setChipIconResource(R.drawable.ic_label)
            setOnClickListener { pickCategory() }
        })
        if (note.reminder > 0) b.infoChips.addView(Chip(this).apply {
            text = formatDateTime(note.reminder)
            setChipIconResource(R.drawable.ic_alarm)
            if (note.reminder < System.currentTimeMillis()) paintFlags = paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
            isCloseIconVisible = true
            setOnCloseIconClickListener { note.reminder = 0; saveNow(); renderChips() }
            setOnClickListener { pickReminder() }
        })
        b.infoChips.visibility = if (b.infoChips.childCount == 0) View.GONE else View.VISIBLE
    }

    private fun invalidateOptionsMenu2() {
        val m = b.toolbar.menu
        m.findItem(R.id.pin).apply {
            setTitle(if (note.pinned) R.string.unpin else R.string.pin)
            icon?.mutate()?.alpha = if (note.pinned) 255 else 110
        }
        m.findItem(R.id.lock).setTitle(if (note.locked) R.string.unlock_note else R.string.lock_note)
        m.findItem(R.id.convert).setTitle(if (note.isChecklist) R.string.to_note else R.string.to_checklist)
        m.findItem(R.id.uncheckAll).isVisible = note.isChecklist
        m.findItem(R.id.deleteChecked).isVisible = note.isChecklist
        m.findItem(R.id.archive).setTitle(if (note.archived) R.string.unarchive else R.string.archive)
    }

    private fun updateFooter() {
        val text = if (note.isChecklist) readRows().joinToString(" ") { it.text } else b.body.text.toString()
        val all = b.title.text.toString() + " " + text
        val words = all.split(Regex("\\s+")).count { it.isNotBlank() }
        val chars = all.count { !it.isWhitespace() }
        val counts = getString(R.string.counts, words, chars)
        b.footer.text = if (note.id != 0L) getString(R.string.edited_at, formatDateTime(note.updated)) + "   ·   " + counts else counts
    }

    // ---------- checklist rows ----------

    private fun addRow(item: CheckItem, index: Int, focus: Boolean) {
        val r = ItemCheckBinding.inflate(LayoutInflater.from(this), b.checklist, false)
        // rows share view ids, so Android must not restore their state: the note itself is restored instead
        r.text.isSaveEnabled = false
        r.check.isSaveEnabled = false
        r.text.setText(item.text)
        r.text.textSize = Prefs.bodyTextSp
        r.check.isChecked = item.checked
        styleRow(r)
        r.check.setOnCheckedChangeListener { _, _ -> styleRow(r); saveNow() }
        r.remove.setOnClickListener { b.checklist.removeView(r.root); updateFooter() }
        r.text.setOnEditorActionListener { _, action, _ ->
            if (action == EditorInfo.IME_ACTION_NEXT || action == EditorInfo.IME_ACTION_DONE) {
                addRow(CheckItem(""), b.checklist.indexOfChild(r.root) + 1, true); true
            } else false
        }
        r.text.setOnKeyListener { _, code, ev ->
            if (code == KeyEvent.KEYCODE_DEL && ev.action == KeyEvent.ACTION_DOWN && r.text.text.isEmpty() &&
                b.checklist.childCount > 1) {
                val i = b.checklist.indexOfChild(r.root)
                b.checklist.removeView(r.root)
                val prev = b.checklist.getChildAt(maxOf(0, i - 1))
                ItemCheckBinding.bind(prev).text.apply { requestFocus(); setSelection(text.length) }
                true
            } else false
        }
        r.text.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, c: Int, d: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, c: Int, d: Int) {}
            override fun afterTextChanged(s: Editable?) { updateFooter() }
        })
        b.checklist.addView(r.root, index.coerceIn(0, b.checklist.childCount))
        if (focus) {
            r.text.requestFocus()
            r.text.post { showKeyboard(r.text) }
        }
    }

    private fun styleRow(r: ItemCheckBinding) {
        r.text.paintFlags = if (r.check.isChecked) r.text.paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
        else r.text.paintFlags and Paint.STRIKE_THRU_TEXT_FLAG.inv()
        r.text.alpha = if (r.check.isChecked) 0.55f else 1f
    }

    private fun showKeyboard(v: View) {
        val imm = getSystemService(android.view.inputmethod.InputMethodManager::class.java)
        imm.showSoftInput(v, 0)
    }

    private fun rebuildRows(items: List<CheckItem>) {
        b.checklist.removeAllViews()
        items.forEachIndexed { i, it -> addRow(it, i, false) }
    }

    // ---------- actions ----------

    private fun onMenu(id: Int) {
        when (id) {
            R.id.pin -> { note.pinned = !note.pinned; saveNow(); invalidateOptionsMenu2() }
            R.id.reminder -> pickReminder()
            R.id.image -> MaterialAlertDialogBuilder(this)
                .setTitle(R.string.add_image)
                .setItems(arrayOf(getString(R.string.from_gallery), getString(R.string.from_camera))) { _, w ->
                    if (w == 0) pickImages.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    else openCamera()
                }.show()
            R.id.color -> Dialogs.pickColor(this, note.color) { note.color = it; saveNow(); renderAll() }
            R.id.category -> pickCategory()
            R.id.lock -> toggleLock()
            R.id.convert -> {
                sync()
                if (note.isChecklist) {
                    note.body = Checklist.toText(note.body); note.isChecklist = false
                    b.body.setText(note.body); b.checklist.removeAllViews()
                } else {
                    note.body = Checklist.fromText(note.body); note.isChecklist = true
                    rebuildRows(Checklist.parse(note.body))
                    if (b.checklist.childCount == 0) addRow(CheckItem(""), 0, true)
                }
                renderAll(); saveNow()
            }
            R.id.uncheckAll -> { rebuildRows(readRows().map { it.copy(checked = false) }); saveNow() }
            R.id.deleteChecked -> { rebuildRows(readRows().filter { !it.checked }); saveNow() }
            R.id.share -> { sync(); Share.note(this, note) }
            R.id.copyText -> {
                sync()
                getSystemService(ClipboardManager::class.java)
                    .setPrimaryClip(ClipData.newPlainText(note.title, note.plainText()))
                if (Build.VERSION.SDK_INT < 33) toast(R.string.copied)
            }
            R.id.duplicate -> {
                saveNow()
                val c = note.deepCopy().apply {
                    this.id = 0; uid = UUID.randomUUID().toString(); reminder = 0
                    created = System.currentTimeMillis()
                    images = images.mapNotNull { Images.copy(this@EditorActivity, it) }.toMutableList()
                }
                if (!c.isEmpty) {
                    Db.save(c)
                    toast(R.string.duplicated)
                    startActivity(Intent(this, EditorActivity::class.java).putExtra(EXTRA_ID, c.id))
                    finish()
                }
            }
            R.id.archive -> {
                note.archived = !note.archived; saveNow()
                toast(if (note.archived) R.string.archived else R.string.unarchived)
                finish()
            }
            R.id.delete -> {
                sync()
                if (!note.isEmpty) {
                    note.trashed = System.currentTimeMillis(); saveNow(); toast(R.string.moved_to_trash)
                }
                finish()
            }
        }
    }

    private fun pickCategory() = Dialogs.pickCategory(this, note.category) {
        note.category = it; saveNow(); renderChips()
    }

    private fun toggleLock() {
        if (note.locked) { note.locked = false; saveNow(); invalidateOptionsMenu2(); return }
        if (Prefs.hasPin) { note.locked = true; verified = true; saveNow(); invalidateOptionsMenu2(); return }
        MaterialAlertDialogBuilder(this)
            .setMessage(R.string.set_pin_first)
            .setPositiveButton(R.string.set_pin) { _, _ ->
                setPin.launch(Intent(this, LockActivity::class.java).putExtra(LockActivity.EXTRA_MODE, LockActivity.MODE_SET))
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun openCamera() {
        try {
            val (name, uri) = Images.newCameraTarget(this)
            cameraTarget = name
            takePhoto.launch(uri)
        } catch (e: Exception) {
            cameraTarget?.let { Images.file(this, it).delete() }
            cameraTarget = null
            toast(R.string.failed)
        }
    }

    private fun addImages(uris: List<Uri>) {
        if (uris.isEmpty()) return
        lifecycleScope.launch {
            val names = withContext(Dispatchers.IO) { uris.mapNotNull { Images.import(applicationContext, it) } }
            if (names.size < uris.size) toast(R.string.failed)
            note.images.addAll(names)
            renderImages()
            saveNow()
        }
    }

    private fun pickReminder() {
        if (note.reminder > 0) {
            MaterialAlertDialogBuilder(this)
                .setTitle(R.string.reminder)
                .setMessage(formatDateTime(note.reminder))
                .setPositiveButton(R.string.change) { _, _ -> chooseReminderTime() }
                .setNegativeButton(R.string.remove) { _, _ -> note.reminder = 0; saveNow(); renderChips() }
                .show()
        } else chooseReminderTime()
    }

    private fun chooseReminderTime() {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        val start = Calendar.getInstance().apply {
            if (note.reminder > 0) timeInMillis = note.reminder else { add(Calendar.HOUR_OF_DAY, 1); set(Calendar.MINUTE, 0) }
        }
        val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear(); set(start.get(Calendar.YEAR), start.get(Calendar.MONTH), start.get(Calendar.DAY_OF_MONTH))
        }
        val dp = MaterialDatePicker.Builder.datePicker()
            .setTitleText(R.string.reminder)
            .setSelection(utc.timeInMillis)
            .build()
        dp.addOnPositiveButtonClickListener { sel ->
            val day = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = sel }
            val tp = MaterialTimePicker.Builder()
                .setTimeFormat(if (DateFormat.is24HourFormat(this)) TimeFormat.CLOCK_24H else TimeFormat.CLOCK_12H)
                .setHour(start.get(Calendar.HOUR_OF_DAY))
                .setMinute(start.get(Calendar.MINUTE))
                .setTitleText(R.string.reminder)
                .build()
            tp.addOnPositiveButtonClickListener {
                val t = Calendar.getInstance().apply {
                    clear()
                    set(day.get(Calendar.YEAR), day.get(Calendar.MONTH), day.get(Calendar.DAY_OF_MONTH), tp.hour, tp.minute, 0)
                }.timeInMillis
                if (t <= System.currentTimeMillis()) { toast(R.string.reminder_past); return@addOnPositiveButtonClickListener }
                note.reminder = t
                saveNow()
                renderChips()
            }
            tp.show(supportFragmentManager, "time")
        }
        dp.show(supportFragmentManager, "date")
    }

    // ---------- photo strip ----------

    inner class ImageStripAdapter : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
        var names: List<String> = emptyList()
        override fun getItemCount() = names.size
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = object : RecyclerView.ViewHolder(
            LayoutInflater.from(parent.context).inflate(R.layout.item_image, parent, false)) {}
        override fun onBindViewHolder(h: RecyclerView.ViewHolder, position: Int) {
            val iv = h.itemView as ImageView
            Images.bind(lifecycleScope, iv, names[position], 500)
            iv.setOnClickListener {
                viewer.launch(Intent(this@EditorActivity, ImageViewerActivity::class.java)
                    .putStringArrayListExtra(ImageViewerActivity.EXTRA_NAMES, ArrayList(names))
                    .putExtra(ImageViewerActivity.EXTRA_POS, h.bindingAdapterPosition))
            }
        }
    }
}
