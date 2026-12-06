package com.mn.notes.ui

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.ContextCompat
import androidx.core.os.LocaleListCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.card.MaterialCardView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.progressindicator.LinearProgressIndicator
import com.google.android.material.snackbar.Snackbar
import com.mn.notes.App
import com.mn.notes.R
import com.mn.notes.data.Audio
import com.mn.notes.data.Checklist
import com.mn.notes.data.Db
import com.mn.notes.data.Images
import com.mn.notes.data.Note
import com.mn.notes.data.NoteColors
import com.mn.notes.data.Prefs
import com.mn.notes.data.Reminders
import com.mn.notes.databinding.ActivityMainBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar
import java.util.UUID

/** The main screen is a chat with yourself: every note is a message. */
class MainActivity : AppCompatActivity() {
    companion object {
        const val ACTION_NEW_NOTE = "com.mn.notes.NEW_NOTE"
        const val ACTION_NEW_CHECKLIST = "com.mn.notes.NEW_CHECKLIST"
        /** id of a note to open (from a reminder or a share) */
        const val EXTRA_OPEN = "open"
    }

    private lateinit var b: ActivityMainBinding
    private lateinit var adapter: ChatAdapter
    private var all: List<Note> = emptyList()
    /** what the chat shows: all, archive, trash */
    private var pill = "all"
    /** filter from the menu: pinned, images, voice, todos, notes, reminders, locked, cat:<name> */
    private var extra = ""
    private var query = ""
    private var pendingOpen = 0L
    private var scrollToEnd = true
    private var pinIndex = 0
    private var topInset = 0
    private var cameraTarget: String? = null
    private val ui = Handler(Looper.getMainLooper())

    private val verify = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode == RESULT_OK && pendingOpen != 0L) NoteSheet.open(supportFragmentManager, pendingOpen)
        pendingOpen = 0
    }
    private val pickImages = registerForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(30)) { uris ->
        if (uris.isEmpty()) return@registerForActivityResult
        lifecycleScope.launch {
            val names = withContext(Dispatchers.IO) { uris.mapNotNull { Images.import(applicationContext, it) } }
            if (names.isEmpty()) toast(R.string.failed) else send(images = names)
        }
    }
    private val takePhoto = registerForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val name = cameraTarget ?: return@registerForActivityResult
        cameraTarget = null
        if (ok && Images.file(this, name).length() > 0) send(images = listOf(name)) else Images.file(this, name).delete()
    }
    private val micPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) startRecording() else toast(R.string.mic_permission)
    }
    private val viewer = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val removed = r.data?.getStringArrayListExtra(ImageViewerActivity.EXTRA_REMOVED) ?: return@registerForActivityResult
        val id = viewerNote; viewerNote = 0
        val n = Db.get(id) ?: return@registerForActivityResult
        if (removed.isEmpty()) return@registerForActivityResult
        n.images.removeAll(removed)
        if (n.isEmpty) { n.trashed = System.currentTimeMillis() }
        save(n)
    }
    private var viewerNote = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!Prefs.languageChosen) {
            Prefs.languageChosen = true
            if (AppCompatDelegate.getApplicationLocales().isEmpty)
                AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags("ckb"))
        }
        b = ActivityMainBinding.inflate(layoutInflater)
        setContentView(b.root)
        enableEdgeToEdge()
        insets()
        pill = savedInstanceState?.getString("pill") ?: "all"
        extra = savedInstanceState?.getString("extra") ?: ""
        cameraTarget = savedInstanceState?.getString("camera")

        adapter = ChatAdapter(lifecycleScope, ::open, ::actions, ::toggleTask, ::showImage)
        adapter.hidden = Prefs.hideContents
        adapter.playingContext = applicationContext
        adapter.setOnVoiceChanged { refreshVoice() }
        b.list.layoutManager = LinearLayoutManager(this).apply { stackFromEnd = true }
        b.list.adapter = adapter
        b.list.itemAnimator = null

        // typing bar
        b.input.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, c: Int, d: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, c: Int, d: Int) {}
            override fun afterTextChanged(s: Editable?) { updateSendButton() }
        })
        b.btnSend.setOnClickListener {
            when {
                Audio.isRecording -> stopRecording(keep = true)
                b.input.text.isNullOrBlank() -> askMic()
                else -> send()
            }
        }
        b.recCancel.setOnClickListener { stopRecording(keep = false) }
        b.btnGallery.setOnClickListener { pickImages.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
        b.btnCamera.setOnClickListener { openCamera() }
        b.btnAttach.setOnClickListener { attachMenu() }

        // top bar
        b.subtitle.text = formatLongDate(System.currentTimeMillis())
        b.btnMenu.setOnClickListener { menu() }
        b.btnSearch.setOnClickListener { showSearch(true) }
        b.searchClose.setOnClickListener { showSearch(false) }
        b.search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, c: Int, d: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, c: Int, d: Int) {}
            override fun afterTextChanged(s: Editable?) { query = s.toString(); scrollToEnd = true; apply() }
        })
        b.pinnedBar.setOnClickListener { jumpToPinned() }
        b.filterBar.setOnClickListener { extra = ""; pill = "all"; scrollToEnd = true; apply() }
        b.tipLater.setOnClickListener { Prefs.backupTipDismissed = true; updateTip() }
        b.tipSetup.setOnClickListener { startActivity(Intent(this, SettingsActivity::class.java)) }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when {
                    b.statsPage.visibility == View.VISIBLE -> showStats(false)
                    Audio.isRecording -> stopRecording(keep = false)
                    b.searchRow.visibility == View.VISIBLE -> showSearch(false)
                    extra.isNotEmpty() || pill != "all" -> { extra = ""; pill = "all"; scrollToEnd = true; apply() }
                    else -> { isEnabled = false; onBackPressedDispatcher.onBackPressed(); isEnabled = true }
                }
            }
        })
        updateSendButton()
        if (savedInstanceState == null) handleIntent(intent)
    }

    /** bars on top and bottom; the typing bar rides on the keyboard */
    private fun insets() {
        val top0 = b.header.paddingTop
        val bar0 = b.inputBar.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(b.root) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            topInset = bars.top
            b.header.updatePadding(top = top0 + bars.top)
            b.root.updatePadding(left = bars.left, right = bars.right)
            b.inputBar.updatePadding(bottom = bar0 + maxOf(bars.bottom, ime.bottom))
            b.statsPage.updatePadding(bottom = bars.bottom)
            if (ime.bottom > 0) b.list.post { scrollToBottom() }
            insets
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(i: Intent?) {
        val open = i?.getLongExtra(EXTRA_OPEN, 0L) ?: 0L
        when {
            open != 0L -> Db.get(open)?.let { open(it) }
            i?.action == ACTION_NEW_NOTE -> b.input.post { focusInput() }
            i?.action == ACTION_NEW_CHECKLIST -> NoteSheet.open(supportFragmentManager, 0, true)
            else -> return
        }
        setIntent(Intent(this, MainActivity::class.java))
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("pill", pill)
        outState.putString("extra", extra)
        cameraTarget?.let { outState.putString("camera", it) }
    }

    override fun onResume() {
        super.onResume()
        reload()
    }

    override fun onPause() {
        super.onPause()
        if (Audio.isRecording) stopRecording(keep = true)
        Audio.stopPlaying()
    }

    fun reload() {
        lifecycleScope.launch {
            all = withContext(Dispatchers.IO) { Db.all() }
            if (extra.startsWith("cat:") && all.none { it.category == extra.substring(4) }) extra = ""
            apply()
            updateTip()
        }
    }

    private fun updateTip() {
        b.tip.visibility = if (Prefs.backupTree.isEmpty() && !Prefs.backupTipDismissed &&
            all.count { it.trashed == 0L } >= 3) View.VISIBLE else View.GONE
    }

    // ---------- sending ----------

    private fun updateSendButton() {
        val typing = !b.input.text.isNullOrBlank()
        val rec = Audio.isRecording
        b.btnSend.setImageResource(if (typing || rec) R.drawable.ic_send else R.drawable.ic_mic)
        b.btnSend.contentDescription = getString(if (typing || rec) R.string.send else R.string.voice)
        b.btnGallery.visibility = if (typing) View.GONE else View.VISIBLE
        b.btnCamera.visibility = if (typing) View.GONE else View.VISIBLE
        b.typeBox.visibility = if (rec) View.INVISIBLE else View.VISIBLE
        b.recordBox.visibility = if (rec) View.VISIBLE else View.GONE
        b.btnAttach.isEnabled = !rec
    }

    /** makes a new message from what is typed, plus [images] or [audio] */
    private fun send(images: List<String> = emptyList(), audio: List<String> = emptyList()) {
        val text = b.input.text?.toString()?.trim().orEmpty()
        val n = Note(body = text, images = images.toMutableList(), audio = audio.toMutableList(),
            category = if (extra.startsWith("cat:")) extra.substring(4) else "")
        if (n.isEmpty) return
        b.input.setText("")
        Db.save(n, true)
        if (pill != "all") pill = "all"
        if (extra.isNotEmpty() && !extra.startsWith("cat:")) extra = ""
        query = ""; if (b.searchRow.visibility == View.VISIBLE) showSearch(false)
        scrollToEnd = true
        reload()
    }

    private fun attachMenu() {
        val acts = listOf<Pair<String, () -> Unit>>(
            "🖼   " + getString(R.string.gallery) to { pickImages.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
            "📷   " + getString(R.string.camera) to { openCamera() },
            "🎤   " + getString(R.string.voice) to { askMic() },
            "✅   " + getString(R.string.attach_todo) to { NoteSheet.open(supportFragmentManager, 0, true, currentCategory()) },
            "📝   " + getString(R.string.attach_long) to { NoteSheet.open(supportFragmentManager, 0, false, currentCategory()) },
        )
        MaterialAlertDialogBuilder(this)
            .setItems(acts.map { it.first }.toTypedArray()) { _, w -> acts[w].second() }
            .show()
    }

    private fun currentCategory() = if (extra.startsWith("cat:")) extra.substring(4) else ""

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

    private fun askMic() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
            startRecording()
        else micPermission.launch(Manifest.permission.RECORD_AUDIO)
    }

    private val recTick = object : Runnable {
        override fun run() {
            if (!Audio.isRecording) return
            b.recTime.text = Audio.format(System.currentTimeMillis() - Audio.recordStart)
            b.recDot.alpha = if (b.recDot.alpha > 0.5f) 0.2f else 1f
            ui.postDelayed(this, 500)
        }
    }

    private fun startRecording() {
        Audio.stopPlaying()
        if (!Audio.start(applicationContext)) { toast(R.string.mic_failed); return }
        updateSendButton()
        recTick.run()
    }

    private fun stopRecording(keep: Boolean) {
        val name = Audio.stop(applicationContext)
        ui.removeCallbacks(recTick)
        updateSendButton()
        if (name == null) return
        if (keep) send(audio = listOf(name)) else Audio.file(this, name).delete()
    }

    private val voiceTick = object : Runnable {
        override fun run() {
            refreshVoiceRows()
            if (Audio.playing != null) ui.postDelayed(this, 300)
        }
    }

    private fun refreshVoice() {
        ui.removeCallbacks(voiceTick)
        refreshVoiceRows()
        if (Audio.playing != null) ui.postDelayed(voiceTick, 300)
    }

    private fun refreshVoiceRows() {
        adapter.currentList.forEachIndexed { i, r -> if (r.note?.audio?.isNotEmpty() == true) adapter.notifyItemChanged(i) }
    }

    private fun focusInput() {
        b.input.requestFocus()
        getSystemService(InputMethodManager::class.java).showSoftInput(b.input, 0)
    }

    // ---------- top bar ----------

    private fun showSearch(show: Boolean) {
        b.searchRow.visibility = if (show) View.VISIBLE else View.GONE
        if (show) {
            b.search.requestFocus()
            getSystemService(InputMethodManager::class.java).showSoftInput(b.search, 0)
        } else {
            b.search.setText("")
            getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(b.search.windowToken, 0)
        }
    }

    private fun pinned() = all.filter { it.pinned && it.trashed == 0L && !it.archived }.sortedByDescending { it.created }

    private fun updatePinned() {
        val p = pinned()
        if (p.isEmpty() || pill != "all") { b.pinnedBar.visibility = View.GONE; return }
        pinIndex %= p.size
        val n = p[pinIndex]
        b.pinnedBar.visibility = View.VISIBLE
        b.pinnedLabel.text = getString(R.string.pinned_label) + if (p.size > 1) "  ${pinIndex + 1}/${p.size}" else ""
        b.pinnedText.text = when {
            n.locked || Prefs.hideContents -> "🔒 " + getString(R.string.locked_preview)
            else -> preview(n)
        }
    }

    private fun preview(n: Note): String = n.title.ifBlank {
        when {
            n.isChecklist -> "✅ " + Checklist.parse(n.body).joinToString("، ") { it.text }
            n.body.isNotBlank() -> n.body.trim().lineSequence().first()
            n.images.isNotEmpty() -> "🖼 " + getString(R.string.st_photos)
            n.audio.isNotEmpty() -> "🎤 " + getString(R.string.voice)
            else -> getString(R.string.untitled)
        }
    }

    private fun jumpToPinned() {
        val p = pinned()
        if (p.isEmpty()) return
        val n = p[pinIndex % p.size]
        if (extra.isNotEmpty() || query.isNotEmpty()) { extra = ""; if (query.isNotEmpty()) showSearch(false); apply() }
        val pos = adapter.currentList.indexOfFirst { it.note?.id == n.id }
        if (pos >= 0) {
            b.list.scrollToPosition(pos)
            adapter.highlight = n.id
            adapter.notifyItemChanged(pos)
            ui.postDelayed({ adapter.highlight = 0; val i = adapter.currentList.indexOfFirst { it.note?.id == n.id }; if (i >= 0) adapter.notifyItemChanged(i) }, 1500)
        }
        pinIndex = (pinIndex + 1) % p.size
        updatePinned()
    }

    private fun menu() {
        val acts = mutableListOf<Pair<String, () -> Unit>>()
        acts += "🔎   " + getString(R.string.filter) to { pickFilter() }
        acts += "📦   " + getString(R.string.filter_archive) to { extra = ""; pill = "archive"; scrollToEnd = true; apply() }
        acts += "🗑   " + getString(R.string.filter_trash) to { extra = ""; pill = "trash"; scrollToEnd = true; apply() }
        acts += "📊   " + getString(R.string.nav_stats) to { showStats(true) }
        acts += (if (Prefs.hideContents) "👁   " + getString(R.string.show_contents) else "🙈   " + getString(R.string.privacy)) to {
            Prefs.hideContents = !Prefs.hideContents
            adapter.hidden = Prefs.hideContents
            adapter.notifyDataSetChanged()
            updatePinned()
        }
        if (Prefs.hasPin) acts += "🔒   " + getString(R.string.lock_app_now) to {
            App.instance.locked = true
            startActivity(Intent(this, LockActivity::class.java))
        }
        acts += "⚙️   " + getString(R.string.settings) to { startActivity(Intent(this, SettingsActivity::class.java)) }
        MaterialAlertDialogBuilder(this)
            .setItems(acts.map { it.first }.toTypedArray()) { _, w -> acts[w].second() }
            .show()
    }

    private fun filterNames(): List<Pair<String, String>> {
        val live = all.filter { it.trashed == 0L }
        return buildList {
            add("" to getString(R.string.filter_all))
            add("notes" to getString(R.string.pill_notes))
            add("todos" to getString(R.string.pill_todos))
            add("pinned" to getString(R.string.filter_pinned))
            add("images" to getString(R.string.filter_images))
            add("voice" to getString(R.string.filter_voice))
            add("reminders" to getString(R.string.filter_reminders))
            add("locked" to getString(R.string.filter_locked))
            live.map { it.category }.filter { it.isNotBlank() }.distinct().sortedWith(String.CASE_INSENSITIVE_ORDER)
                .forEach { add("cat:$it" to "🏷  $it") }
        }
    }

    private fun pickFilter() {
        val opts = filterNames()
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.filter)
            .setSingleChoiceItems(opts.map { it.second }.toTypedArray(), opts.indexOfFirst { it.first == extra }.coerceAtLeast(0)) { d, w ->
                extra = opts[w].first; d.dismiss(); scrollToEnd = true; apply()
            }
            .show()
    }

    // ---------- the chat ----------

    private fun apply() {
        val now = System.currentTimeMillis()
        val q = query.trim().lowercase()
        var list = all.filter { n ->
            when (pill) {
                "trash" -> n.trashed != 0L
                "archive" -> n.trashed == 0L && n.archived
                else -> n.trashed == 0L && (!n.archived || q.isNotEmpty())
            } && when {
                extra == "notes" -> !n.isChecklist
                extra == "todos" -> n.isChecklist
                extra == "pinned" -> n.pinned
                extra == "images" -> n.images.isNotEmpty()
                extra == "voice" -> n.audio.isNotEmpty()
                extra == "reminders" -> n.reminder > now
                extra == "locked" -> n.locked
                extra.startsWith("cat:") -> n.category == extra.substring(4)
                else -> true
            }
        }
        if (q.isNotEmpty()) list = list.filter {
            it.title.lowercase().contains(q) || it.category.lowercase().contains(q) ||
                (!it.locked && it.body.lowercase().contains(q))
        }
        list = list.sortedBy { it.created }

        // day labels between messages, like a chat
        val rows = ArrayList<Row>()
        var lastDay = ""
        for (n in list) {
            val day = dayLabel(n.created)
            if (day != lastDay) { rows += Row(day = day); lastDay = day }
            rows += Row(note = n)
        }
        val end = scrollToEnd
        scrollToEnd = false
        adapter.submitList(rows) { if (end) scrollToBottom() }

        val live = all.count { it.trashed == 0L && !it.archived }
        b.subtitle.text = getString(R.string.notes_count, live.toString()) + "  ،  " + formatLongDate(now)
        val what = when {
            pill == "archive" -> "📦  " + getString(R.string.filter_archive)
            pill == "trash" -> "🗑  " + getString(R.string.filter_trash)
            extra.isNotEmpty() -> "🔎  " + (filterNames().firstOrNull { it.first == extra }?.second ?: "")
            else -> null
        }
        b.filterBar.visibility = if (what == null) View.GONE else View.VISIBLE
        b.filterBar.text = what
        b.inputBar.visibility = if (pill == "trash" || pill == "archive") View.GONE else View.VISIBLE
        updatePinned()

        b.empty.visibility = if (list.isEmpty()) View.VISIBLE else View.GONE
        b.empty.setText(when {
            q.isNotEmpty() -> R.string.empty_search
            pill == "trash" -> R.string.empty_trash
            pill == "archive" -> R.string.empty_archive
            extra.isNotEmpty() -> R.string.empty_filter
            else -> R.string.chat_empty
        })
    }

    private fun scrollToBottom() {
        val n = adapter.itemCount
        if (n > 0) b.list.scrollToPosition(n - 1)
    }

    private fun dayLabel(t: Long): String {
        val c = Calendar.getInstance()
        fun key(x: Calendar) = x.get(Calendar.YEAR) * 1000 + x.get(Calendar.DAY_OF_YEAR)
        val today = key(c)
        c.add(Calendar.DAY_OF_YEAR, -1)
        val yesterday = key(c)
        val d = key(Calendar.getInstance().apply { timeInMillis = t })
        return when (d) {
            today -> getString(R.string.day_today)
            yesterday -> getString(R.string.day_yesterday)
            else -> formatLongDate(t)
        }
    }

    private fun open(n: Note) {
        if (n.trashed != 0L) { trashActions(n); return }
        if (n.locked && Prefs.hasPin) {
            pendingOpen = n.id
            verify.launch(Intent(this, LockActivity::class.java).putExtra(LockActivity.EXTRA_MODE, LockActivity.MODE_VERIFY))
        } else if (adapter.hidden) {
            Prefs.hideContents = false; adapter.hidden = false; adapter.notifyDataSetChanged(); updatePinned()
        } else NoteSheet.open(supportFragmentManager, n.id)
    }

    private fun showImage(n: Note, index: Int) {
        if (n.trashed != 0L) { trashActions(n); return }
        viewerNote = n.id
        viewer.launch(Intent(this, ImageViewerActivity::class.java)
            .putStringArrayListExtra(ImageViewerActivity.EXTRA_NAMES, ArrayList(n.images))
            .putExtra(ImageViewerActivity.EXTRA_POS, index))
    }

    private fun toggleTask(n: Note, index: Int) {
        val items = Checklist.parse(n.body)
        val item = items.getOrNull(index) ?: return
        item.checked = !item.checked
        n.body = Checklist.serialize(items)
        Db.save(n)
        reload()
    }

    private fun save(n: Note, touch: Boolean = false) {
        Db.save(n, touch)
        Reminders.schedule(this, n)
        reload()
    }

    private fun delete(n: Note) {
        n.trashed = System.currentTimeMillis(); save(n)
        Snackbar.make(b.coord, R.string.moved_to_trash, Snackbar.LENGTH_LONG)
            .setAction(R.string.undo) { n.trashed = 0; save(n) }.show()
    }

    private fun trashActions(n: Note) {
        val items = arrayOf(getString(R.string.restore), getString(R.string.delete_forever))
        MaterialAlertDialogBuilder(this)
            .setTitle(n.title.ifBlank { getString(R.string.untitled) })
            .setItems(items) { _, which ->
                if (which == 0) { n.trashed = 0; save(n); toast(R.string.restored) }
                else Dialogs.confirm(this, R.string.delete_forever_confirm, R.string.delete_forever) {
                    lifecycleScope.launch {
                        withContext(Dispatchers.IO) { Db.deleteForever(listOf(n.id)) }
                        reload()
                    }
                }
            }
            .show()
    }

    /** long press on a message */
    private fun actions(n: Note, anchor: View) {
        if (n.trashed != 0L) { trashActions(n); return }
        if (n.locked && Prefs.hasPin) { open(n); return }
        val acts = mutableListOf<Pair<String, () -> Unit>>()
        acts += "✏️   " + getString(R.string.edit) to { open(n) }
        if (n.plainText().isNotBlank()) acts += "📋   " + getString(R.string.copy_text) to {
            getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(n.title, n.plainText()))
            if (Build.VERSION.SDK_INT < 33) toast(R.string.copied)
        }
        acts += (if (n.pinned) "📌   " + getString(R.string.unpin_short) else "📌   " + getString(R.string.pin)) to {
            n.pinned = !n.pinned; save(n); if (n.pinned) pinIndex = 0
        }
        acts += "🎨   " + getString(R.string.color) to { Dialogs.pickColor(this, n.color) { n.color = it; save(n) } }
        acts += "🏷   " + getString(R.string.category) to { Dialogs.pickCategory(this, n.category) { n.category = it; save(n) } }
        acts += "📤   " + getString(R.string.share) to { Share.note(this, n) }
        acts += "📑   " + getString(R.string.duplicate) to {
            val c = n.deepCopy().apply {
                id = 0; uid = UUID.randomUUID().toString(); reminder = 0; pinned = false
                created = System.currentTimeMillis()
                images = images.mapNotNull { Images.copy(this@MainActivity, it) }.toMutableList()
                audio = audio.mapNotNull { a ->
                    val f = Audio.file(this@MainActivity, a)
                    if (!f.exists()) null else (UUID.randomUUID().toString() + ".m4a").also { f.copyTo(Audio.file(this@MainActivity, it)) }
                }.toMutableList()
            }
            scrollToEnd = true
            save(c, true); toast(R.string.duplicated)
        }
        acts += "📦   " + getString(if (n.archived) R.string.unarchive else R.string.archive) to {
            n.archived = !n.archived; save(n)
            toast(if (n.archived) R.string.archived else R.string.unarchived)
        }
        acts += "🗑   " + getString(R.string.delete) to { delete(n) }
        MaterialAlertDialogBuilder(this)
            .setTitle(preview(n).take(60))
            .setItems(acts.map { it.first }.toTypedArray()) { _, which -> acts[which].second() }
            .show()
    }

    // ---------- stats page ----------

    internal fun showStats(show: Boolean) {
        b.statsPage.visibility = if (show) View.VISIBLE else View.GONE
        b.home.visibility = if (show) View.GONE else View.VISIBLE
        if (show) getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(b.root.windowToken, 0)
        if (show) { buildStats(); b.statsPage.scrollTo(0, 0) }
    }

    private fun card(): LinearLayout {
        val c = MaterialCardView(this).apply {
            radius = dp(26).toFloat()
            cardElevation = dp(1).toFloat()
            strokeWidth = 0
            setCardBackgroundColor(ContextCompat.getColor(context, R.color.card))
        }
        val inner = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(18), dp(20), dp(18))
        }
        c.addView(inner)
        b.stats.addView(c, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            .apply { setMargins(dp(16), dp(7), dp(16), dp(7)) })
        return inner
    }

    private fun label(text: String, size: Float = 15f, bold: Boolean = false, color: Int = R.color.ink2) = TextView(this).apply {
        this.text = text; textSize = size
        if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
        setTextColor(ContextCompat.getColor(context, color))
    }

    private fun bar(value: Int, max: Int, color: Int) = LinearProgressIndicator(this).apply {
        this.max = maxOf(1, max); progress = value
        trackThickness = dp(10); trackCornerRadius = dp(5)
        setIndicatorColor(ContextCompat.getColor(context, color))
        trackColor = ContextCompat.getColor(context, R.color.line)
    }

    private fun buildStats() {
        val s = b.stats
        s.removeAllViews()
        val live = all.filter { it.trashed == 0L }
        val lists = live.filter { it.isChecklist }
        val items = lists.flatMap { Checklist.parse(it.body) }
        val done = items.count { it.checked }

        // gradient title block
        s.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_header)
            setPadding(dp(22), dp(12) + topInset, dp(22), dp(28))
            addView(LinearLayout(context).apply {
                gravity = Gravity.CENTER_VERTICAL
                addView(android.widget.ImageButton(context).apply {
                    setImageResource(R.drawable.ic_back)
                    setBackgroundResource(R.drawable.bg_glass)
                    imageTintList = ColorStateList.valueOf(0xFFFFFFFF.toInt())
                    contentDescription = getString(R.string.back)
                    setOnClickListener { showStats(false) }
                }, LinearLayout.LayoutParams(dp(44), dp(44)).apply { marginEnd = dp(14) })
                addView(label(getString(R.string.nav_stats), 24f, true).apply { setTextColor(0xFFFFFFFF.toInt()) })
            })
            addView(label(getString(R.string.st_completion), 15f).apply { setTextColor(0xDDFFFFFF.toInt()); setPadding(0, dp(18), 0, 0) })
            addView(label(if (items.isEmpty()) "—" else "${done * 100 / items.size}%", 52f, true).apply {
                setTextColor(0xFFFFFFFF.toInt())
                typeface = android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD)
                includeFontPadding = false
                setPadding(0, dp(10), 0, dp(10))
            })
            addView(label(getString(R.string.st_tasks, done.toString(), items.size.toString()), 15f).apply { setTextColor(0xDDFFFFFF.toInt()) })
        })

        // four small numbers
        val grid = listOf(
            getString(R.string.st_notes) to live.count { !it.isChecklist },
            getString(R.string.st_lists) to lists.size,
            getString(R.string.st_photos) to live.sumOf { it.images.size },
            getString(R.string.st_voice) to live.sumOf { it.audio.size },
        )
        for (row in grid.chunked(2)) {
            val line = LinearLayout(this)
            for ((name, value) in row) {
                val c = MaterialCardView(this).apply {
                    radius = dp(22).toFloat(); cardElevation = dp(1).toFloat(); strokeWidth = 0
                    setCardBackgroundColor(ContextCompat.getColor(context, R.color.card))
                }
                c.addView(LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(18), dp(14), dp(18), dp(14))
                    addView(label(name))
                    addView(label(value.toString(), 26f, true, R.color.ink).apply {
                        typeface = android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD)
                    })
                })
                line.addView(c, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    .apply { setMargins(dp(6), dp(6), dp(6), dp(6)) })
            }
            s.addView(line, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                .apply { setMargins(dp(10), dp(4), dp(10), 0) })
        }

        // tasks per list
        if (lists.isNotEmpty()) {
            val c = card()
            c.addView(label(getString(R.string.pill_todos), 17f, true, R.color.ink))
            for (l in lists.sortedByDescending { it.updated }.take(8)) {
                val its = Checklist.parse(l.body)
                val d = its.count { it.checked }
                c.addView(label(l.title.ifBlank { getString(R.string.untitled) } + "   " + "$d/${its.size}", 15f, false, R.color.ink)
                    .apply { setPadding(0, dp(12), 0, dp(4)) })
                c.addView(bar(d, its.size, R.color.todo_done))
            }
        }

        // categories
        val cats = live.filter { it.category.isNotBlank() }.groupingBy { it.category }.eachCount()
            .entries.sortedByDescending { it.value }
        if (cats.isNotEmpty()) {
            val c = card()
            c.addView(label(getString(R.string.st_categories), 17f, true, R.color.ink))
            val max = cats.first().value
            cats.take(10).forEachIndexed { i, (name, count) ->
                c.addView(label("$name   $count", 15f, false, R.color.ink).apply { setPadding(0, dp(12), 0, dp(4)) })
                val color = NoteColors.avatar(this, Note(uid = name, color = 1 + i % (NoteColors.COUNT - 1)))
                c.addView(bar(count, max, R.color.accent).apply { setIndicatorColor(color) })
            }
        }

        // the last 7 days
        val c = card()
        c.addView(label(getString(R.string.st_week), 17f, true, R.color.ink))
        val days = (6 downTo 0).map { back ->
            val start = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
                add(Calendar.DAY_OF_MONTH, -back)
            }.timeInMillis
            val end = start + 24 * 3600 * 1000
            start to live.count { it.updated in start until end }
        }
        val maxDay = maxOf(1, days.maxOf { it.second })
        val chart = LinearLayout(this).apply { gravity = Gravity.BOTTOM; setPadding(0, dp(16), 0, 0) }
        for ((start, count) in days) {
            val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL }
            col.addView(label(count.toString(), 12f).apply { gravity = Gravity.CENTER })
            col.addView(View(this).apply {
                setBackgroundResource(R.drawable.bg_soft)
                backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(context, if (count > 0) R.color.accent else R.color.line))
            }, LinearLayout.LayoutParams(dp(22), dp(8) + dp(100) * count / maxDay).apply { topMargin = dp(4) })
            val cal = Calendar.getInstance().apply { timeInMillis = start }
            col.addView(label(cal.get(Calendar.DAY_OF_MONTH).toString(), 12f).apply { gravity = Gravity.CENTER })
            chart.addView(col, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        }
        c.addView(chart)

        // storage
        val st = card()
        st.addView(label(getString(R.string.st_storage), 17f, true, R.color.ink))
        lifecycleScope.launch {
            val size = withContext(Dispatchers.IO) { Images.totalSize(applicationContext) + getDatabasePath("notes.db").length() }
            st.addView(label(formatSize(size), 24f, true, R.color.ink))
        }
    }
}
