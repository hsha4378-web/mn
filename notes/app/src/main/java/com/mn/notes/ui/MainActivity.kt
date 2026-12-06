package com.mn.notes.ui

import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.appcompat.widget.SearchView
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.RecyclerView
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
    }

    private lateinit var b: ActivityMainBinding
    private lateinit var adapter: NoteAdapter
    private var all: List<Note> = emptyList()
    private var filter = "all"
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

        setupMenu()
        adapter = NoteAdapter(lifecycleScope, ::open, ::actions)
        b.list.adapter = adapter
        applyLayout()

        b.fab.setOnClickListener { newNote(false) }
        b.fabChecklist.setOnClickListener { newNote(true) }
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
        when (i?.action) {
            ACTION_NEW_NOTE -> newNote(false)
            ACTION_NEW_CHECKLIST -> newNote(true)
            else -> return
        }
        setIntent(Intent(this, MainActivity::class.java))
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("filter", filter)
    }

    override fun onResume() {
        super.onResume()
        reload()
    }

    private fun reload() {
        lifecycleScope.launch {
            all = withContext(Dispatchers.IO) { Db.all() }
            buildChips()
            apply()
            updateTip()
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
        val live = all.filter { it.trashed == 0L && !it.archived }
        val now = System.currentTimeMillis()
        val keys = mutableListOf("all" to getString(R.string.filter_all))
        if (live.any { it.pinned }) keys += "pinned" to getString(R.string.filter_pinned)
        live.map { it.category }.filter { it.isNotBlank() }.distinct().sortedWith(String.CASE_INSENSITIVE_ORDER)
            .forEach { keys += "cat:$it" to it }
        if (live.any { it.isChecklist }) keys += "checklists" to getString(R.string.filter_checklists)
        if (live.any { it.images.isNotEmpty() }) keys += "images" to getString(R.string.filter_images)
        if (live.any { it.reminder > now }) keys += "reminders" to getString(R.string.filter_reminders)
        if (live.any { it.locked }) keys += "locked" to getString(R.string.filter_locked)
        if (all.any { it.trashed == 0L && it.archived }) keys += "archive" to getString(R.string.filter_archive)
        if (all.any { it.trashed != 0L }) keys += "trash" to getString(R.string.filter_trash)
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
            when (filter) {
                "trash" -> n.trashed != 0L
                "archive" -> n.trashed == 0L && n.archived
                else -> n.trashed == 0L && (!n.archived || (filter == "all" && q.isNotEmpty())) && when {
                    filter == "pinned" -> n.pinned
                    filter == "checklists" -> n.isChecklist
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
            filter == "all" -> R.string.empty_notes
            else -> R.string.empty_filter
        })
    }

    private fun newNote(checklist: Boolean) {
        startActivity(Intent(this, EditorActivity::class.java)
            .putExtra(EditorActivity.EXTRA_CHECKLIST, checklist)
            .putExtra(EditorActivity.EXTRA_CATEGORY, if (filter.startsWith("cat:")) filter.substring(4) else ""))
    }

    private fun open(n: Note) {
        if (n.trashed != 0L) { trashActions(n); return }
        startActivity(Intent(this, EditorActivity::class.java).putExtra(EditorActivity.EXTRA_ID, n.id))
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
