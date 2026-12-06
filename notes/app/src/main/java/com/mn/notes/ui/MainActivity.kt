package com.mn.notes.ui

import android.content.Intent
import android.content.res.ColorStateList
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.ContextCompat
import androidx.core.os.LocaleListCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updateLayoutParams
import androidx.core.view.updatePadding
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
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

class MainActivity : AppCompatActivity() {
    companion object {
        const val ACTION_NEW_NOTE = "com.mn.notes.NEW_NOTE"
        const val ACTION_NEW_CHECKLIST = "com.mn.notes.NEW_CHECKLIST"
        /** id of a note to open (from a reminder or a share) */
        const val EXTRA_OPEN = "open"
    }

    private lateinit var b: ActivityMainBinding
    private lateinit var adapter: NoteAdapter
    private var all: List<Note> = emptyList()
    /** the pill: all, notes, todos, archive, trash */
    private var pill = "all"
    /** the extra filter from the filter button: none, pinned, images, voice, reminders, locked, cat:<name> */
    private var extra = ""
    private var query = ""
    private var pendingOpen = 0L
    private val verify = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode == RESULT_OK && pendingOpen != 0L) NoteSheet.open(supportFragmentManager, pendingOpen)
        pendingOpen = 0
    }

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

        adapter = NoteAdapter(lifecycleScope, ::open, ::actions, ::toggleTask)
        adapter.hidden = Prefs.hideContents
        b.list.layoutManager = LinearLayoutManager(this)
        b.list.adapter = adapter
        swipeToDelete()

        b.today.text = formatLongDate(System.currentTimeMillis())
        b.fab.setOnClickListener { newNote(when (pill) { "todos" -> true; "notes" -> false; else -> null }) }
        b.btnMenu.setOnClickListener { menu() }
        b.filterBar.setOnClickListener { extra = ""; selectPill("all") }
        b.search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, c: Int, d: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, c: Int, d: Int) {}
            override fun afterTextChanged(s: Editable?) {
                query = s.toString()
                b.searchClear.visibility = if (query.isEmpty()) View.GONE else View.VISIBLE
                apply()
            }
        })
        b.searchClear.setOnClickListener { b.search.setText("") }
        b.tipLater.setOnClickListener { Prefs.backupTipDismissed = true; updateTip() }
        b.tipSetup.setOnClickListener { startActivity(Intent(this, SettingsActivity::class.java)) }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when {
                    b.statsPage.visibility == View.VISIBLE -> showStats(false)
                    query.isNotEmpty() -> b.search.setText("")
                    extra.isNotEmpty() || pill != "all" -> { extra = ""; selectPill("all") }
                    else -> { isEnabled = false; onBackPressedDispatcher.onBackPressed(); isEnabled = true }
                }
            }
        })
        if (savedInstanceState == null) handleIntent(intent)
    }

    private var topInset = 0

    /** the header goes under the status bar; the list and the + button stay above the navigation bar */
    private fun insets() {
        val top0 = b.header.paddingTop
        val list0 = b.list.paddingBottom
        val fab0 = (b.fab.layoutParams as android.view.ViewGroup.MarginLayoutParams).bottomMargin
        ViewCompat.setOnApplyWindowInsetsListener(b.root) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            topInset = bars.top
            b.header.updatePadding(top = top0 + bars.top)
            b.root.updatePadding(left = bars.left, right = bars.right)
            b.list.updatePadding(bottom = list0 + bars.bottom)
            b.statsPage.updatePadding(bottom = bars.bottom)
            b.fab.updateLayoutParams<android.view.ViewGroup.MarginLayoutParams> { bottomMargin = fab0 + bars.bottom }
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
            i?.action == ACTION_NEW_NOTE -> newNote(false)
            i?.action == ACTION_NEW_CHECKLIST -> newNote(true)
            else -> return
        }
        setIntent(Intent(this, MainActivity::class.java))
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("pill", pill)
        outState.putString("extra", extra)
    }

    override fun onResume() {
        super.onResume()
        reload()
    }

    fun reload() {
        lifecycleScope.launch {
            all = withContext(Dispatchers.IO) { Db.all() }
            if (extra.startsWith("cat:") && all.none { it.category == extra.substring(4) }) extra = ""
            buildPills()
            apply()
            updateTip()
            if (b.statsPage.visibility == View.VISIBLE) buildStats()
        }
    }

    private fun updateTip() {
        b.tip.visibility = if (Prefs.backupTree.isEmpty() && !Prefs.backupTipDismissed &&
            all.count { it.trashed == 0L } >= 3) View.VISIBLE else View.GONE
    }

    // ---------- the one menu that holds everything else ----------

    private fun menu() {
        val acts = mutableListOf<Pair<String, () -> Unit>>()
        acts += "🔎   " + getString(R.string.filter) to { pickFilter() }
        acts += "⇅   " + getString(R.string.sort) to { pickSort() }
        acts += "📦   " + getString(R.string.filter_archive) to { extra = ""; selectPill("archive") }
        acts += "🗑   " + getString(R.string.filter_trash) to { extra = ""; selectPill("trash") }
        acts += "📊   " + getString(R.string.nav_stats) to { showStats(true) }
        acts += (if (Prefs.hideContents) "👁   " + getString(R.string.show_contents) else "🙈   " + getString(R.string.privacy)) to {
            Prefs.hideContents = !Prefs.hideContents
            adapter.hidden = Prefs.hideContents
            adapter.notifyDataSetChanged()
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

    // ---------- pills ----------

    private fun selectPill(p: String) {
        pill = p
        buildPills(); apply()
    }

    private fun buildPills() {
        val keys = mutableListOf(
            "all" to getString(R.string.pill_all),
            "notes" to getString(R.string.pill_notes),
            "todos" to getString(R.string.pill_todos),
        )
        b.pills.removeAllViews()
        for ((key, label) in keys) {
            val on = key == pill
            b.pills.addView(TextView(this).apply {
                text = label
                textSize = 15f
                gravity = Gravity.CENTER
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                setBackgroundResource(if (on) R.drawable.bg_pill_on else R.drawable.bg_pill_off)
                setTextColor(ContextCompat.getColor(context, if (on) R.color.card else R.color.ink))
                setPadding(dp(8), dp(10), dp(8), dp(10))
                setOnClickListener { selectPill(key) }
            }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                .apply { setMargins(dp(4), 0, dp(4), 0) })
        }
        // archive, trash or a filter: one bar that says so, tap it to go back
        val what = when {
            pill == "archive" -> "📦  " + getString(R.string.filter_archive)
            pill == "trash" -> "🗑  " + getString(R.string.filter_trash)
            extra.isNotEmpty() -> "🔎  " + (filterNames().firstOrNull { it.first == extra }?.second ?: "")
            else -> null
        }
        b.filterBar.visibility = if (what == null) View.GONE else View.VISIBLE
        b.filterBar.text = what
    }

    private fun filterNames(): List<Pair<String, String>> {
        val live = all.filter { it.trashed == 0L }
        return buildList {
            add("" to getString(R.string.filter_all))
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
                extra = opts[w].first; d.dismiss(); buildPills(); apply()
            }
            .show()
    }

    private fun pickSort() {
        val items = arrayOf(R.string.sort_recent, R.string.sort_created, R.string.sort_title, R.string.sort_color)
            .map { getString(it) }.toTypedArray()
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.sort)
            .setSingleChoiceItems(items, Prefs.sort) { d, which ->
                Prefs.sort = which; d.dismiss(); adapter.notifyDataSetChanged(); apply()
            }
            .show()
    }

    // ---------- list ----------

    private fun apply() {
        val now = System.currentTimeMillis()
        val q = query.trim().lowercase()
        var list = all.filter { n ->
            when (pill) {
                "trash" -> n.trashed != 0L
                "archive" -> n.trashed == 0L && n.archived
                else -> n.trashed == 0L && (!n.archived || q.isNotEmpty()) && when (pill) {
                    "notes" -> !n.isChecklist
                    "todos" -> n.isChecklist
                    else -> true
                }
            } && when {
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
        val base: Comparator<Note> = when (Prefs.sort) {
            1 -> compareByDescending { it.created }
            2 -> compareBy(String.CASE_INSENSITIVE_ORDER) { it.title.ifBlank { it.body }.trim() }
            3 -> compareBy<Note> { if (it.color == 0) Int.MAX_VALUE else it.color }.thenByDescending { it.updated }
            else -> compareByDescending { it.updated }
        }
        val pinFirst = pill != "trash" && pill != "archive"
        list = list.sortedWith(compareByDescending<Note> { pinFirst && it.pinned }.then(base))
        adapter.submitList(list)

        b.empty.visibility = if (list.isEmpty()) View.VISIBLE else View.GONE
        b.empty.setText(when {
            q.isNotEmpty() -> R.string.empty_search
            pill == "trash" -> R.string.empty_trash
            pill == "archive" -> R.string.empty_archive
            extra.isNotEmpty() -> R.string.empty_filter
            pill == "todos" -> R.string.empty_todos
            else -> R.string.empty_notes
        })
    }

    /** [checklist] null = ask which one, like the two big buttons of the debts app */
    private fun newNote(checklist: Boolean?) {
        val cat = if (extra.startsWith("cat:")) extra.substring(4) else ""
        if (checklist != null) { NoteSheet.open(supportFragmentManager, 0, checklist, cat); return }
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.add)
            .setItems(arrayOf("📝   " + getString(R.string.shortcut_note), "✅   " + getString(R.string.new_todo))) { _, w ->
                NoteSheet.open(supportFragmentManager, 0, w == 1, cat)
            }.show()
    }

    private fun open(n: Note) {
        if (n.trashed != 0L) { trashActions(n); return }
        if (n.locked && Prefs.hasPin) {
            pendingOpen = n.id
            verify.launch(Intent(this, LockActivity::class.java).putExtra(LockActivity.EXTRA_MODE, LockActivity.MODE_VERIFY))
        } else NoteSheet.open(supportFragmentManager, n.id)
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

    private fun swipeToDelete() {
        ItemTouchHelper(object : ItemTouchHelper.SimpleCallback(0, ItemTouchHelper.LEFT or ItemTouchHelper.RIGHT) {
            override fun onMove(rv: RecyclerView, vh: RecyclerView.ViewHolder, t: RecyclerView.ViewHolder) = false
            override fun getSwipeDirs(rv: RecyclerView, vh: RecyclerView.ViewHolder) =
                if (pill == "trash") 0 else super.getSwipeDirs(rv, vh)
            override fun onSwiped(vh: RecyclerView.ViewHolder, dir: Int) {
                val n = adapter.currentList.getOrNull(vh.bindingAdapterPosition) ?: return
                n.trashed = System.currentTimeMillis(); save(n)
                Snackbar.make(b.coord, R.string.moved_to_trash, Snackbar.LENGTH_LONG)
                    .setAnchorView(b.fab)
                    .setAction(R.string.undo) { n.trashed = 0; save(n) }.show()
            }
        }).attachToRecyclerView(b.list)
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

    private fun actions(n: Note) {
        if (n.trashed != 0L) { trashActions(n); return }
        val acts = mutableListOf<Pair<String, () -> Unit>>()
        acts += getString(if (n.pinned) R.string.unpin else R.string.pin) to { n.pinned = !n.pinned; save(n) }
        acts += getString(R.string.color) to { Dialogs.pickColor(this, n.color) { n.color = it; save(n) } }
        acts += getString(R.string.category) to { Dialogs.pickCategory(this, n.category) { n.category = it; save(n) } }
        if (!n.locked) acts += getString(R.string.share) to { Share.note(this, n) }
        acts += getString(R.string.duplicate) to {
            val c = n.deepCopy().apply {
                id = 0; uid = UUID.randomUUID().toString(); reminder = 0
                created = System.currentTimeMillis()
                images = images.mapNotNull { Images.copy(this@MainActivity, it) }.toMutableList()
                audio = audio.mapNotNull { a ->
                    val f = Audio.file(this@MainActivity, a)
                    if (!f.exists()) null else (UUID.randomUUID().toString() + ".m4a").also { f.copyTo(Audio.file(this@MainActivity, it)) }
                }.toMutableList()
            }
            save(c, true); toast(R.string.duplicated)
        }
        acts += getString(if (n.archived) R.string.unarchive else R.string.archive) to {
            n.archived = !n.archived; save(n)
            toast(if (n.archived) R.string.archived else R.string.unarchived)
        }
        acts += getString(R.string.delete) to {
            n.trashed = System.currentTimeMillis(); save(n)
            Snackbar.make(b.coord, R.string.moved_to_trash, Snackbar.LENGTH_LONG)
                .setAnchorView(b.fab)
                .setAction(R.string.undo) { n.trashed = 0; save(n) }.show()
        }
        MaterialAlertDialogBuilder(this)
            .setTitle(n.title.ifBlank { getString(R.string.untitled) })
            .setItems(acts.map { it.first }.toTypedArray()) { _, which -> acts[which].second() }
            .show()
    }

    // ---------- stats page ----------

    internal fun showStats(show: Boolean) {
        b.statsPage.visibility = if (show) View.VISIBLE else View.GONE
        b.home.visibility = if (show) View.GONE else View.VISIBLE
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
