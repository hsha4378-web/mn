package com.mn.notes.ui

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.DialogInterface
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Paint
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.format.DateFormat
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.ImageView
import android.widget.PopupMenu
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.os.bundleOf
import androidx.fragment.app.FragmentManager
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.android.material.chip.Chip
import com.google.android.material.color.MaterialColors
import com.google.android.material.datepicker.MaterialDatePicker
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.timepicker.MaterialTimePicker
import com.google.android.material.timepicker.TimeFormat
import com.mn.notes.R
import com.mn.notes.data.Audio
import com.mn.notes.data.CheckItem
import com.mn.notes.data.Checklist
import com.mn.notes.data.Db
import com.mn.notes.data.Images
import com.mn.notes.data.Note
import com.mn.notes.data.NoteColors
import com.mn.notes.data.Prefs
import com.mn.notes.data.Reminders
import com.mn.notes.databinding.ItemAudioBinding
import com.mn.notes.databinding.ItemTodoEditBinding
import com.mn.notes.databinding.SheetNoteBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.util.Calendar
import java.util.TimeZone
import java.util.UUID

/** The box that opens from the bottom to write or edit a note or a to-do list. */
class NoteSheet : BottomSheetDialogFragment() {
    companion object {
        private const val TAG = "note"
        fun open(fm: FragmentManager, id: Long = 0, todo: Boolean = false, category: String = "") {
            if (fm.findFragmentByTag(TAG) != null || fm.isStateSaved) return
            NoteSheet().apply { arguments = bundleOf("id" to id, "todo" to todo, "category" to category) }.show(fm, TAG)
        }
    }

    private var _b: SheetNoteBinding? = null
    private val b get() = _b!!
    private lateinit var note: Note
    private var saved: Note? = null
    private var cameraTarget: String? = null
    private var removedFiles = false
    private val imageAdapter = ImageStripAdapter()
    private val ticker = Handler(Looper.getMainLooper())

    private val pickImages = registerForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(30)) { addImages(it) }
    private val takePhoto = registerForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val name = cameraTarget ?: return@registerForActivityResult
        cameraTarget = null
        val ctx = context ?: return@registerForActivityResult
        if (ok && Images.file(ctx, name).length() > 0) { note.images.add(name); renderImages() }
        else Images.file(ctx, name).delete()
    }
    private val viewer = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val removed = r.data?.getStringArrayListExtra(ImageViewerActivity.EXTRA_REMOVED) ?: return@registerForActivityResult
        if (removed.isNotEmpty()) { note.images.removeAll(removed.toSet()); removedFiles = true; renderImages() }
    }
    private val setPin = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode == android.app.Activity.RESULT_OK) note.locked = true
    }
    private val micPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) startRecording() else requireContext().toast(R.string.mic_permission)
    }
    private val notifPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (!ok) context?.toast(R.string.notif_permission)
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, s: Bundle?): View {
        _b = SheetNoteBinding.inflate(inflater, container, false)
        return b.root
    }

    override fun onViewCreated(view: View, s: Bundle?) {
        val args = requireArguments()
        val restored = s?.getString("note")?.let { Note.fromJson(JSONObject(it)).also { n -> n.id = s.getLong("id") } }
        cameraTarget = s?.getString("camera")
        val id = args.getLong("id")
        note = restored ?: (if (id != 0L) Db.get(id) else null) ?: Note(
            isChecklist = args.getBoolean("todo"), category = args.getString("category") ?: "")
        if (note.id != 0L) saved = Db.get(note.id)

        b.sheetTitle.setText(when {
            note.id == 0L && note.isChecklist -> R.string.new_todo
            note.id == 0L -> R.string.shortcut_note
            note.isChecklist -> R.string.edit_todo
            else -> R.string.edit_note
        })
        b.title.setText(note.title)
        b.body.setText(if (note.isChecklist) "" else note.body)
        b.body.textSize = Prefs.bodyTextSp
        b.images.layoutManager = LinearLayoutManager(requireContext(), RecyclerView.HORIZONTAL, false)
        b.images.adapter = imageAdapter

        b.pin.setOnClickListener { note.pinned = !note.pinned; renderHeader() }
        b.reminder.setOnClickListener { pickReminder() }
        b.more.setOnClickListener { showMore(it) }
        b.camera.setOnClickListener { openCamera() }
        b.gallery.setOnClickListener { pickImages.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
        b.voice.setOnClickListener { if (Audio.isRecording) stopRecording() else askMic() }
        b.recordingBar.setOnClickListener { stopRecording() }
        b.save.setOnClickListener { saveNow(); dismiss() }
        b.addTask.setOnClickListener { addTaskFromField() }
        b.newTask.setOnEditorActionListener { _, a, _ ->
            if (a == EditorInfo.IME_ACTION_DONE || a == EditorInfo.IME_ACTION_NEXT) { addTaskFromField(); true } else false
        }
        renderType()
        if (note.isChecklist) Checklist.parse(note.body).forEach { addRow(it) }
        renderAll()
        if (note.id == 0L && s == null) {
            b.title.requestFocus()
        }
    }

    override fun onStart() {
        super.onStart()
        (dialog as? BottomSheetDialog)?.behavior?.apply {
            state = BottomSheetBehavior.STATE_EXPANDED
            skipCollapsed = true
        }
        renderColor()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        if (_b == null) return
        sync()
        outState.putString("note", note.toJson().toString())
        outState.putLong("id", note.id)
        outState.putString("camera", cameraTarget)
    }

    override fun onPause() {
        super.onPause()
        if (Audio.isRecording) stopRecording()
        Audio.stopPlaying()
        saveNow()
    }

    override fun onDismiss(dialog: DialogInterface) {
        super.onDismiss(dialog)
        saveNow()
        if (removedFiles) context?.applicationContext?.let { app ->
            (activity as? MainActivity)?.lifecycleScope?.launch(Dispatchers.IO) { Images.deleteUnused(app) }
        }
        (activity as? MainActivity)?.reload()
    }

    override fun onDestroyView() {
        ticker.removeCallbacksAndMessages(null)
        super.onDestroyView()
        _b = null
    }

    // ---------- reading and saving ----------

    private fun rowsView() = b.todoItems
    private fun readRows(): List<CheckItem> = (0 until rowsView().childCount).map { i ->
        val r = ItemTodoEditBinding.bind(rowsView().getChildAt(i))
        CheckItem(r.text.text.toString(), r.root.tag == true)
    }.filter { it.text.isNotBlank() }

    private fun sync() {
        if (_b == null || !::note.isInitialized) return
        note.title = b.title.text.toString()
        if (note.isChecklist) {
            val pending = b.newTask.text.toString()
            val items = readRows() + if (pending.isNotBlank()) listOf(CheckItem(pending)) else emptyList()
            note.body = Checklist.serialize(items)
        } else note.body = b.body.text.toString()
    }

    private fun saveNow() {
        if (!::note.isInitialized) return
        sync()
        if (note.isEmpty) {
            if (note.id != 0L) { Db.deleteForever(listOf(note.id)); note.id = 0; saved = null }
            return
        }
        val old = saved
        if (old != null && old == note.copy(updated = old.updated)) return
        val contentChanged = old == null || old.title != note.title || old.body != note.body ||
            old.images != note.images || old.audio != note.audio
        Db.save(note, touch = contentChanged)
        context?.let { Reminders.schedule(it, note) }
        saved = note.deepCopy()
    }

    // ---------- drawing ----------

    private fun renderType() {
        b.bodyBox.visibility = if (note.isChecklist) View.GONE else View.VISIBLE
        b.todoBox.visibility = if (note.isChecklist) View.VISIBLE else View.GONE
        b.title.hint = getString(if (note.isChecklist) R.string.todo_title_hint else R.string.title_hint)
    }

    private fun renderAll() {
        renderHeader(); renderChips(); renderImages(); renderAudio(); renderProgress()
    }

    private fun renderColor() {
        val ctx = context ?: return
        val color = NoteColors.get(ctx, note.color)
            ?: MaterialColors.getColor(ctx, com.google.android.material.R.attr.colorSurfaceContainerLow, 0)
        dialog?.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)
            ?.backgroundTintList = ColorStateList.valueOf(color)
    }

    private fun renderHeader() {
        b.pin.alpha = if (note.pinned) 1f else 0.4f
        b.reminder.alpha = if (note.reminder > System.currentTimeMillis()) 1f else 0.4f
    }

    private fun renderChips() {
        b.infoChips.removeAllViews()
        val ctx = requireContext()
        if (note.category.isNotBlank()) b.infoChips.addView(Chip(ctx).apply {
            text = note.category; setChipIconResource(R.drawable.ic_label); setOnClickListener { pickCategory() }
        })
        if (note.reminder > 0) b.infoChips.addView(Chip(ctx).apply {
            text = ctx.formatDateTime(note.reminder)
            setChipIconResource(R.drawable.ic_alarm)
            if (note.reminder < System.currentTimeMillis()) paintFlags = paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
            isCloseIconVisible = true
            setOnCloseIconClickListener { note.reminder = 0; renderChips(); renderHeader() }
            setOnClickListener { pickReminder() }
        })
        if (note.locked) b.infoChips.addView(Chip(ctx).apply {
            setText(R.string.filter_locked); setChipIconResource(R.drawable.ic_lock)
        })
        b.infoChips.visibility = if (b.infoChips.childCount == 0) View.GONE else View.VISIBLE
    }

    private fun renderImages() {
        imageAdapter.names = note.images.toList()
        imageAdapter.notifyDataSetChanged()
        b.images.visibility = if (note.images.isEmpty()) View.GONE else View.VISIBLE
    }

    private fun renderAudio() {
        val ctx = requireContext()
        b.audioList.removeAllViews()
        for (name in note.audio) {
            val r = ItemAudioBinding.inflate(layoutInflater, b.audioList, false)
            val isPlaying = Audio.playing == name
            r.play.setImageResource(if (isPlaying) R.drawable.ic_pause else R.drawable.ic_play)
            val total = Audio.format(Audio.durationMs(ctx, name))
            r.label.text = if (isPlaying) Audio.format(Audio.position().toLong()) + " / " + total else total
            r.play.setOnClickListener {
                Audio.toggle(ctx, name) { if (_b != null) renderAudio() }
                renderAudio()
                tick()
            }
            r.delete.setOnClickListener {
                Dialogs.confirm(ctx, R.string.voice_delete_confirm, R.string.delete) {
                    if (Audio.playing == name) Audio.stopPlaying()
                    note.audio.remove(name); removedFiles = true; renderAudio()
                }
            }
            b.audioList.addView(r.root)
        }
    }

    private fun renderProgress() {
        if (!note.isChecklist) return
        val items = readRows()
        val done = items.count { it.checked }
        b.todoProgress.visibility = if (items.isEmpty()) View.GONE else View.VISIBLE
        b.todoProgress.text = if (items.isNotEmpty() && done == items.size) getString(R.string.all_done)
        else getString(R.string.progress, done, items.size)
        b.todoProgress.setTextColor(ContextCompat.getColor(requireContext(),
            if (items.isNotEmpty() && done == items.size) R.color.todo_done else R.color.todo_pending))
    }

    /** refreshes the recording timer and the playing position */
    private fun tick() {
        ticker.removeCallbacksAndMessages(null)
        val run = object : Runnable {
            override fun run() {
                if (_b == null) return
                if (Audio.isRecording) {
                    b.recordingBar.text = getString(R.string.recording, Audio.format(System.currentTimeMillis() - Audio.recordStart))
                }
                if (Audio.playing != null) renderAudio()
                if (Audio.isRecording || Audio.playing != null) ticker.postDelayed(this, 500)
            }
        }
        run.run()
    }

    // ---------- to-do rows ----------

    private fun addTaskFromField() {
        val t = b.newTask.text.toString().trim()
        if (t.isEmpty()) return
        addRow(CheckItem(t))
        b.newTask.setText("")
        renderProgress()
    }

    private fun addRow(item: CheckItem) {
        val r = ItemTodoEditBinding.inflate(layoutInflater, rowsView(), false)
        r.text.isSaveEnabled = false
        r.text.setText(item.text)
        r.text.textSize = Prefs.bodyTextSp
        setDone(r, item.checked)
        r.mark.setOnClickListener { setDone(r, r.root.tag != true); renderProgress() }
        r.remove.setOnClickListener { rowsView().removeView(r.root); renderProgress() }
        r.text.setOnEditorActionListener { _, a, _ ->
            if (a == EditorInfo.IME_ACTION_NEXT) { b.newTask.requestFocus(); true } else false
        }
        r.text.setOnKeyListener { _, code, ev ->
            if (code == KeyEvent.KEYCODE_DEL && ev.action == KeyEvent.ACTION_DOWN && r.text.text.isNullOrEmpty()) {
                rowsView().removeView(r.root); b.newTask.requestFocus(); renderProgress(); true
            } else false
        }
        rowsView().addView(r.root)
    }

    private fun setDone(r: ItemTodoEditBinding, done: Boolean) {
        r.root.tag = done
        val color = ContextCompat.getColor(requireContext(), if (done) R.color.todo_done else R.color.todo_pending)
        r.mark.setImageResource(if (done) R.drawable.ic_done else R.drawable.ic_todo)
        r.mark.imageTintList = ColorStateList.valueOf(color)
        r.text.setTextColor(color)
        r.text.paintFlags = if (done) r.text.paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
        else r.text.paintFlags and Paint.STRIKE_THRU_TEXT_FLAG.inv()
    }

    private fun rebuildRows(items: List<CheckItem>) {
        rowsView().removeAllViews(); items.forEach { addRow(it) }; renderProgress()
    }

    // ---------- photos and voice ----------

    private fun openCamera() {
        val ctx = requireContext()
        try {
            val (name, uri) = Images.newCameraTarget(ctx)
            cameraTarget = name
            takePhoto.launch(uri)
        } catch (e: Exception) {
            cameraTarget?.let { Images.file(ctx, it).delete() }
            cameraTarget = null
            ctx.toast(R.string.failed)
        }
    }

    private fun addImages(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val app = requireContext().applicationContext
        lifecycleScope.launch {
            val names = withContext(Dispatchers.IO) { uris.mapNotNull { Images.import(app, it) } }
            if (names.size < uris.size) app.toast(R.string.failed)
            note.images.addAll(names)
            if (_b != null) renderImages()
        }
    }

    private fun askMic() {
        if (ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
            startRecording()
        else micPermission.launch(Manifest.permission.RECORD_AUDIO)
    }

    private fun startRecording() {
        Audio.stopPlaying()
        if (!Audio.start(requireContext().applicationContext)) { requireContext().toast(R.string.mic_failed); return }
        b.recordingBar.visibility = View.VISIBLE
        b.voice.setIconResource(R.drawable.ic_stop)
        tick()
    }

    private fun stopRecording() {
        val ctx = context?.applicationContext ?: return
        val name = Audio.stop(ctx)
        if (name != null) note.audio.add(name)
        if (_b != null) {
            b.recordingBar.visibility = View.GONE
            b.voice.setIconResource(R.drawable.ic_mic)
            renderAudio()
        }
    }

    // ---------- menu ----------

    private fun showMore(anchor: View) {
        val ctx = requireContext()
        val pm = PopupMenu(ctx, anchor)
        val m = pm.menu
        m.add(0, 11, 0, R.string.color)
        m.add(0, 1, 0, R.string.category)
        m.add(0, 2, 0, if (note.locked) R.string.unlock_note else R.string.lock_note)
        m.add(0, 3, 0, if (note.isChecklist) R.string.to_note else R.string.to_checklist)
        if (note.isChecklist) { m.add(0, 4, 0, R.string.uncheck_all); m.add(0, 5, 0, R.string.delete_checked) }
        m.add(0, 6, 0, R.string.share)
        m.add(0, 7, 0, R.string.copy_text)
        m.add(0, 8, 0, R.string.duplicate)
        m.add(0, 9, 0, if (note.archived) R.string.unarchive else R.string.archive)
        m.add(0, 10, 0, R.string.delete)
        pm.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                11 -> Dialogs.pickColor(ctx, note.color) { note.color = it; renderColor() }
                1 -> pickCategory()
                2 -> toggleLock()
                3 -> {
                    sync()
                    if (note.isChecklist) {
                        note.body = Checklist.toText(note.body); note.isChecklist = false
                        b.body.setText(note.body); rowsView().removeAllViews(); b.newTask.setText("")
                    } else {
                        note.body = Checklist.fromText(note.body); note.isChecklist = true
                        rebuildRows(Checklist.parse(note.body))
                    }
                    renderType(); renderProgress()
                }
                4 -> rebuildRows(readRows().map { it.copy(checked = false) })
                5 -> rebuildRows(readRows().filter { !it.checked })
                6 -> { sync(); Share.note(ctx, note) }
                7 -> {
                    sync()
                    ctx.getSystemService(ClipboardManager::class.java)
                        .setPrimaryClip(ClipData.newPlainText(note.title, note.plainText()))
                    if (Build.VERSION.SDK_INT < 33) ctx.toast(R.string.copied)
                }
                8 -> {
                    saveNow()
                    val c = note.deepCopy().apply {
                        id = 0; uid = UUID.randomUUID().toString(); reminder = 0; created = System.currentTimeMillis()
                        images = images.mapNotNull { Images.copy(ctx, it) }.toMutableList()
                        audio = audio.mapNotNull { a ->
                            val f = Audio.file(ctx, a)
                            if (!f.exists()) null else (UUID.randomUUID().toString() + ".m4a").also { f.copyTo(Audio.file(ctx, it)) }
                        }.toMutableList()
                    }
                    if (!c.isEmpty) { Db.save(c); ctx.toast(R.string.duplicated) }
                    dismiss()
                }
                9 -> {
                    note.archived = !note.archived
                    ctx.toast(if (note.archived) R.string.archived else R.string.unarchived)
                    saveNow(); dismiss()
                }
                10 -> {
                    sync()
                    if (!note.isEmpty) { note.trashed = System.currentTimeMillis(); ctx.toast(R.string.moved_to_trash) }
                    saveNow(); dismiss()
                }
            }
            true
        }
        pm.show()
    }

    private fun pickCategory() = Dialogs.pickCategory(requireContext(), note.category) { note.category = it; renderChips() }

    private fun toggleLock() {
        if (note.locked) { note.locked = false; renderChips(); return }
        if (Prefs.hasPin) { note.locked = true; renderChips(); return }
        MaterialAlertDialogBuilder(requireContext())
            .setMessage(R.string.set_pin_first)
            .setPositiveButton(R.string.set_pin) { _, _ ->
                setPin.launch(Intent(requireContext(), LockActivity::class.java).putExtra(LockActivity.EXTRA_MODE, LockActivity.MODE_SET))
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun pickReminder() {
        if (note.reminder > 0) {
            MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.reminder)
                .setMessage(requireContext().formatDateTime(note.reminder))
                .setPositiveButton(R.string.change) { _, _ -> chooseReminderTime() }
                .setNegativeButton(R.string.remove) { _, _ -> note.reminder = 0; renderChips(); renderHeader() }
                .show()
        } else chooseReminderTime()
    }

    private fun chooseReminderTime() {
        val ctx = requireContext()
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        val start = Calendar.getInstance().apply {
            if (note.reminder > 0) timeInMillis = note.reminder else { add(Calendar.HOUR_OF_DAY, 1); set(Calendar.MINUTE, 0) }
        }
        val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear(); set(start.get(Calendar.YEAR), start.get(Calendar.MONTH), start.get(Calendar.DAY_OF_MONTH))
        }
        val dp = MaterialDatePicker.Builder.datePicker().setTitleText(R.string.reminder).setSelection(utc.timeInMillis).build()
        dp.addOnPositiveButtonClickListener { sel ->
            val day = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = sel }
            val tp = MaterialTimePicker.Builder()
                .setTimeFormat(if (DateFormat.is24HourFormat(ctx)) TimeFormat.CLOCK_24H else TimeFormat.CLOCK_12H)
                .setHour(start.get(Calendar.HOUR_OF_DAY)).setMinute(start.get(Calendar.MINUTE))
                .setTitleText(R.string.reminder).build()
            tp.addOnPositiveButtonClickListener {
                val t = Calendar.getInstance().apply {
                    clear()
                    set(day.get(Calendar.YEAR), day.get(Calendar.MONTH), day.get(Calendar.DAY_OF_MONTH), tp.hour, tp.minute, 0)
                }.timeInMillis
                if (t <= System.currentTimeMillis()) { ctx.toast(R.string.reminder_past); return@addOnPositiveButtonClickListener }
                note.reminder = t
                if (_b != null) { renderChips(); renderHeader() }
            }
            tp.show(childFragmentManager, "time")
        }
        dp.show(childFragmentManager, "date")
    }

    inner class ImageStripAdapter : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
        var names: List<String> = emptyList()
        override fun getItemCount() = names.size
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = object : RecyclerView.ViewHolder(
            LayoutInflater.from(parent.context).inflate(R.layout.item_image, parent, false)) {}
        override fun onBindViewHolder(h: RecyclerView.ViewHolder, position: Int) {
            val iv = h.itemView as ImageView
            Images.bind(viewLifecycleOwner.lifecycleScope, iv, names[position], 400)
            iv.setOnClickListener {
                viewer.launch(Intent(requireContext(), ImageViewerActivity::class.java)
                    .putStringArrayListExtra(ImageViewerActivity.EXTRA_NAMES, ArrayList(names))
                    .putExtra(ImageViewerActivity.EXTRA_POS, h.bindingAdapterPosition))
            }
        }
    }
}
