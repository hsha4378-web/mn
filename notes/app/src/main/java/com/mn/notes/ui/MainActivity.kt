package com.mn.notes.ui

import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.appcompat.widget.SearchView
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.lifecycleScope
import androidx.activity.result.contract.ActivityResultContracts
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.tabs.TabLayout
import com.mn.notes.data.Checklist
import androidx.recyclerview.widget.StaggeredGridLayoutManager
import com.google.android.material.chip.Chip
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import com.mn.notes.R
import com.mn.notes.data.Db
import com.mn.notes.data.Images
import com.mn.notes.data.Note
import com.mn.notes.data.Prefs
import com.mn.notes.data.Reminders
import com.mn.notes.databinding.ActivityMainBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
    private var filter = "all"
    /** 0 = notes, 1 = to-do lists */
    private var tab = 0
    private var pendingOpen = 0L
    private val verify = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode == RESULT_OK && pendingOpen != 0L) NoteSheet.open(supportFragmentManager, pendingOpen)
        pendingOpen = 0
    }
    private var query = ""
    private var buildingChips = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!Prefs.languageChosen) {
            Prefs.languageChosen = true
            if (AppCompatDelegate.getApplicationLocales().isEmpty)
                AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags("ckb"))
        }
        b = ActivityMainBinding.inflate(layoutInflater)
        setContentView(b.root)
        edgeToEdge(b.root)
        filter = savedInstanceState?.getString("filter") ?: "all"
        tab = savedInstanceState?.getInt("tab") ?: 0
        b.tabs.addTab(b.tabs.newTab().setText(R.string.tab_notes).setIcon(R.drawable.ic_note))
        b.tabs.addTab(b.tabs.newTab().setText(R.string.tab_todos).setIcon(R.drawable.ic_checklist))
        b.tabs.getTabAt(tab)?.select()
        b.tabs.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(t: TabLayout.Tab) { tab = t.position; buildChips(); apply(); updateSummary() }
            override fun onTabUnselected(t: TabLayout.Tab) {}
            override fun onTabReselected(t: TabLayout.Tab) {}
        })

        setupMenu()
        adapter = NoteAdapter(lifecycleScope, ::open, ::actions, ::toggleTask)
        b.list.adapter = adapter
        applyLayout()

        b.fab.setOnClickListener { newNote(tab == 1) }
        swipeToDelete()
        b.list.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(rv: RecyclerView, dx: Int, dy: Int) {
                if (dy > 8) b.fab.shrink() else if (dy < -8) b.fab.extend()
            }
        })
        b.tipLater.setOnClickListener { Prefs.backupTipDismissed = true; updateTip() }
        b.tipSetup.setOnClickListener { startActivity(Intent(this, SettingsActivity::class.java)) }
        b.chips.setOnCheckedStateChangeListener { g, ids ->
            if (buildingChips) return@setOnCheckedStateChangeListener
            val id = ids.firstOrNull() ?: return@setOnCheckedStateChangeListener
            filter = g.findViewById<Chip>(id).tag as String
            updateMenu(); apply()
        }
        if (savedInstanceState == null) handleShortcut(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleShortcut(intent)
    }

    private fun handleShortcut(i: Intent?) {
        val open = i?.getLongExtra(EXTRA_OPEN, 0L) ?: 0L
        when {
            open != 0L -> Db.get(open)?.let { open(it) }
            i?.action == ACTION_NEW_NOTE -> { selectTab(0); newNote(false) }
            i?.action == ACTION_NEW_CHECKLIST -> { selectTab(1); newNote(true) }
            else -> return
        }
        setIntent(Intent(this, MainActivity::class.java))
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("filter", filter)
        outState.putInt("tab", tab)
    }

    override fun onResume() {
        super.onResume()
        reload()
    }

    fun reload() {
        lifecycleScope.launch {
            all = withContext(Dispatchers.IO) { Db.all() }
            buildChips()
            apply()
            updateTip()
            updateSummary()
        }
    }

    private fun updateTip() {
        b.tip.visibility = if (Prefs.backupTree.isEmpty() && !Prefs.backupTipDismissed &&
            all.count { it.trashed == 0L } >= 3) View.VISIBLE else View.GONE
    }

    private fun setupMenu() {
        b.toolbar.inflateMenu(R.menu.main)
        val search = b.toolbar.menu.findItem(R.id.search).actionView as SearchView
        search.queryHint = getString(R.string.search_hint)
        search.maxWidth = Int.MAX_VALUE
        search.setOnQueryTextListener(object : SearchView.OnQueryTextListener {
            override fun onQueryTextSubmit(q: String) = true
            override fun onQueryTextChange(q: String): Boolean { query = q; apply(); return true }
        })
        b.toolbar.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                R.id.layout -> { Prefs.grid = !Prefs.grid; applyLayout() }
                R.id.sort -> pickSort()
                R.id.emptyTrash -> Dialogs.confirm(this, R.string.empty_trash_confirm, R.string.delete_forever) {
                    lifecycleScope.launch {
                        withContext(Dispatchers.IO) { Db.deleteForever(all.filter { it.trashed != 0L }.map { it.id }) }
                        reload()
                    }
                }
                R.id.settings -> startActivity(Intent(this, SettingsActivity::class.java))
            }
            true
        }
        updateMenu()
    }

    private fun updateMenu() {
        val m = b.toolbar.menu
        m.findItem(R.id.emptyTrash).isVisible = filter == "trash"
        m.findItem(R.id.layout).apply {
            setIcon(if (Prefs.grid) R.drawable.ic_list else R.drawable.ic_grid)
            setTitle(if (Prefs.grid) R.string.layout_list else R.string.layout_grid)
        }
    }

    private fun applyLayout() {
        val span = if (!Prefs.grid) 1 else if (resources.configuration.screenWidthDp >= 600) 3 else 2
        b.list.layoutManager = StaggeredGridLayoutManager(span, StaggeredGridLayoutManager.VERTICAL)
        updateMenu()
    }

    private fun pickSort() {
        val items = arrayOf(R.string.sort_updated, R.string.sort_created, R.string.sort_title, R.string.sort_color)
            .map { getString(it) }.toTypedArray()
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.sort)
            .setSingleChoiceItems(items, Prefs.sort) { d, which ->
                Prefs.sort = which; d.dismiss(); adapter.notifyDataSetChanged(); apply()
            }
            .show()
    }

    private fun buildChips() {
        val live = all.filter { it.trashed == 0L && !it.archived && it.isChecklist == (tab == 1) }
        val now = System.currentTimeMillis()
        val keys = mutableListOf("all" to getString(R.string.filter_all))
        if (live.any { it.pinned }) keys += "pinned" to getString(R.string.filter_pinned)
        live.map { it.category }.filter { it.isNotBlank() }.distinct().sortedWith(String.CASE_INSENSITIVE_ORDER)
            .forEach { keys += "cat:$it" to it }
        if (live.any { it.images.isNotEmpty() }) keys += "images" to getString(R.string.filter_images)
        if (live.any { it.reminder > now }) keys += "reminders" to getString(R.string.filter_reminders)
        if (live.any { it.locked }) keys += "locked" to getString(R.string.filter_locked)
        if (all.any { it.trashed == 0L && it.archived && it.isChecklist == (tab == 1) }) keys += "archive" to getString(R.string.filter_archive)
        if (all.any { it.trashed != 0L && it.isChecklist == (tab == 1) }) keys += "trash" to getString(R.string.filter_trash)
        if (keys.none { it.first == filter }) filter = "all"

        buildingChips = true
        b.chips.removeAllViews()
        for ((key, label) in keys) {
            val chip = Chip(this).apply {
                id = View.generateViewId()
                text = label
                tag = key
                isCheckable = true
                isCheckedIconVisible = false
                if (key.startsWith("cat:")) setChipIconResource(R.drawable.ic_label)
                if (key == "trash") setChipIconResource(R.drawable.ic_delete)
                if (key == "archive") setChipIconResource(R.drawable.ic_archive)
            }
            b.chips.addView(chip)
            if (key == filter) chip.isChecked = true
        }
        buildingChips = false
        updateMenu()
    }

    private fun apply() {
        val now = System.currentTimeMillis()
        val q = query.trim().lowercase()
        var list = all.filter { n ->
            n.isChecklist == (tab == 1) && when (filter) {
                "trash" -> n.trashed != 0L
                "archive" -> n.trashed == 0L && n.archived
                else -> n.trashed == 0L && (!n.archived || (filter == "all" && q.isNotEmpty())) && when {
                    filter == "pinned" -> n.pinned
                    filter == "images" -> n.images.isNotEmpty()
                    filter == "reminders" -> n.reminder > now
                    filter == "locked" -> n.locked
                    filter.startsWith("cat:") -> n.category == filter.substring(4)
                    else -> true
                }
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
        val pinFirst = filter != "trash" && filter != "archive"
        list = list.sortedWith(compareByDescending<Note> { pinFirst && it.pinned }.then(base))
        adapter.submitList(list)

        b.empty.visibility = if (list.isEmpty()) View.VISIBLE else View.GONE
        b.empty.setText(when {
            q.isNotEmpty() -> R.string.empty_search
            filter == "trash" -> R.string.empty_trash
            filter == "archive" -> R.string.empty_archive
            filter == "all" && tab == 1 -> R.string.empty_todos
            filter == "all" -> R.string.empty_notes
            else -> R.string.empty_filter
        })
    }

    private fun newNote(checklist: Boolean) {
        NoteSheet.open(supportFragmentManager, 0, checklist, if (filter.startsWith("cat:")) filter.substring(4) else "")
    }

    private fun selectTab(t: Int) { if (tab != t) b.tabs.getTabAt(t)?.select() }

    private fun open(n: Note) {
        if (n.trashed != 0L) { trashActions(n); return }
        selectTab(if (n.isChecklist) 1 else 0)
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

    private fun swipeToDelete() {
        ItemTouchHelper(object : ItemTouchHelper.SimpleCallback(0, ItemTouchHelper.LEFT or ItemTouchHelper.RIGHT) {
            override fun onMove(rv: RecyclerView, vh: RecyclerView.ViewHolder, t: RecyclerView.ViewHolder) = false
            override fun getSwipeDirs(rv: RecyclerView, vh: RecyclerView.ViewHolder) =
                if (filter == "trash") 0 else super.getSwipeDirs(rv, vh)
            override fun onSwiped(vh: RecyclerView.ViewHolder, dir: Int) {
                val n = adapter.currentList.getOrNull(vh.bindingAdapterPosition) ?: return
                n.trashed = System.currentTimeMillis(); save(n)
                Snackbar.make(b.root, R.string.moved_to_trash, Snackbar.LENGTH_LONG)
                    .setAnchorView(b.fab)
                    .setAction(R.string.undo) { n.trashed = 0; save(n) }.show()
            }
        }).attachToRecyclerView(b.list)
    }

    private fun updateSummary() {
        val live = all.filter { it.trashed == 0L && !it.archived }
        if (tab == 0) {
            val notes = live.filter { !it.isChecklist }
            b.summaryTitle.text = getString(R.string.summary_notes, notes.size)
            b.summarySub.text = getString(R.string.summary_notes_sub, notes.sumOf { it.images.size }, notes.sumOf { it.audio.size })
            b.todoStats.visibility = View.GONE
        } else {
            val lists = live.filter { it.isChecklist }
            val items = lists.flatMap { Checklist.parse(it.body) }
            val done = items.count { it.checked }
            b.summaryTitle.text = getString(R.string.summary_todo_lists, lists.size)
            b.summarySub.text = if (items.isNotEmpty() && done == items.size) getString(R.string.all_done)
                else getString(R.string.progress, done, items.size)
            b.todoStats.visibility = View.VISIBLE
            b.statLeft.text = getString(R.string.summary_todo_left, items.size - done)
            b.statDone.text = getString(R.string.summary_todo_done, done)
            b.summaryProgress.max = maxOf(1, items.size)
            b.summaryProgress.progress = done
        }
    }

    private fun save(n: Note, touch: Boolean = false) {
        Db.save(n, touch)
        Reminders.schedule(this, n)
        reload()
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
                id = 0; uid = java.util.UUID.randomUUID().toString(); reminder = 0
                created = System.currentTimeMillis()
                images = images.mapNotNull { Images.copy(this@MainActivity, it) }.toMutableList()
                audio = audio.mapNotNull { a ->
                    val f = com.mn.notes.data.Audio.file(this@MainActivity, a)
                    if (!f.exists()) null else (java.util.UUID.randomUUID().toString() + ".m4a")
                        .also { f.copyTo(com.mn.notes.data.Audio.file(this@MainActivity, it)) }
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
            Snackbar.make(b.root, R.string.moved_to_trash, Snackbar.LENGTH_LONG)
                .setAnchorView(b.fab)
                .setAction(R.string.undo) { n.trashed = 0; save(n) }.show()
        }
        MaterialAlertDialogBuilder(this)
            .setTitle(n.title.ifBlank { getString(R.string.untitled) })
            .setItems(acts.map { it.first }.toTypedArray()) { _, which -> acts[which].second() }
            .show()
    }
}
