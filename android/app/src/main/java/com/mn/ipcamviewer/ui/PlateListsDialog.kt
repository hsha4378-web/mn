package com.mn.ipcamviewer.ui

import android.content.Context
import android.text.InputType
import android.text.format.DateFormat
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.mn.ipcamviewer.R
import com.mn.ipcamviewer.ai.AiEventStore
import com.mn.ipcamviewer.ai.PlateLists
import java.util.Date

/** Black list (alarm) and white list (not logged) of number plates, and the report of one plate. */
object PlateListsDialog {
    private fun pad(c: Context) = (20 * c.resources.displayMetrics.density).toInt()

    fun show(c: Context) {
        val all = PlateLists.all(c)
        val items = all.map { e ->
            (if (e.list == PlateLists.BLACK) "⛔ " else "✓ ") + EventsActivity.ltr(e.plate) + (if (e.note.isNotEmpty()) " — ${e.note}" else "")
        }
        MaterialAlertDialogBuilder(c)
            .setTitle(R.string.plate_lists)
            .setMessage(if (all.isEmpty()) c.getString(R.string.plate_lists_empty) else null)
            .apply { if (all.isNotEmpty()) setItems(items.toTypedArray()) { _, i -> plateMenu(c, all[i].plate) { show(c) } } }
            .setPositiveButton(R.string.add_plate) { _, _ -> addPlate(c) }
            .setNegativeButton(android.R.string.ok, null)
            .show()
    }

    private fun addPlate(c: Context) {
        val p = pad(c)
        val plate = EditText(c).apply {
            hint = c.getString(R.string.plate); isSingleLine = true
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        }
        val note = EditText(c).apply { hint = c.getString(R.string.plate_note); isSingleLine = true }
        val box = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL; setPadding(p, p / 2, p, 0); addView(plate); addView(note) }
        MaterialAlertDialogBuilder(c)
            .setTitle(R.string.add_plate)
            .setView(box)
            .setPositiveButton(R.string.blacklist) { _, _ -> PlateLists.put(c, plate.text.toString(), PlateLists.BLACK, note.text.toString()); show(c) }
            .setNeutralButton(R.string.whitelist) { _, _ -> PlateLists.put(c, plate.text.toString(), PlateLists.WHITE, note.text.toString()); show(c) }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    /** add / remove one plate, and how often and when it was seen */
    fun plateMenu(c: Context, plate: String, after: () -> Unit = {}) {
        val cur = PlateLists.listOf(c, plate)
        val report = report(c, plate)
        val opts = mutableListOf<Pair<String, () -> Unit>>()
        if (cur?.list != PlateLists.BLACK) opts += c.getString(R.string.add_blacklist) to { askNote(c, plate, PlateLists.BLACK, after) }
        if (cur?.list != PlateLists.WHITE) opts += c.getString(R.string.add_whitelist) to { askNote(c, plate, PlateLists.WHITE, after) }
        if (cur != null) opts += c.getString(R.string.remove_from_list) to { PlateLists.remove(c, plate); after() }
        val state = when (cur?.list) {
            PlateLists.BLACK -> c.getString(R.string.in_blacklist)
            PlateLists.WHITE -> c.getString(R.string.in_whitelist)
            else -> ""
        }
        MaterialAlertDialogBuilder(c)
            .setTitle(EventsActivity.ltr(plate) + (if (state.isNotEmpty()) " · $state" else ""))
            .setMessage(report)
            .setPositiveButton(opts[0].first) { _, _ -> opts[0].second() }
            .apply { if (opts.size > 1) setNeutralButton(opts[1].first) { _, _ -> opts[1].second() } }
            .apply { if (opts.size > 2) setNegativeButton(opts[2].first) { _, _ -> opts[2].second() } else setNegativeButton(R.string.cancel, null) }
            .show()
    }

    private fun askNote(c: Context, plate: String, list: String, after: () -> Unit) {
        val p = pad(c)
        val note = EditText(c).apply { hint = c.getString(R.string.plate_note); isSingleLine = true }
        MaterialAlertDialogBuilder(c)
            .setTitle(c.getString(if (list == PlateLists.BLACK) R.string.add_blacklist else R.string.add_whitelist))
            .setView(FrameLayout(c).apply { setPadding(p, p / 2, p, 0); addView(note) })
            .setPositiveButton(R.string.save) { _, _ ->
                PlateLists.put(c, plate, list, note.text.toString())
                if (list == PlateLists.WHITE) android.widget.Toast.makeText(c, R.string.whitelist_hint, android.widget.Toast.LENGTH_LONG).show()
                after()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    /** "seen 12 times · first … · last … · cameras: …" */
    fun report(c: Context, plate: String): String {
        val k = PlateLists.k(plate)
        val seen = AiEventStore.get(c).all().filter { it.plate.isNotEmpty() && PlateLists.k(it.plate) == k }
        if (seen.isEmpty()) return c.getString(R.string.plate_never_seen)
        fun t(ms: Long) = DateFormat.getMediumDateFormat(c).format(Date(ms)) + " " + DateFormat.getTimeFormat(c).format(Date(ms))
        val first = seen.minOf { it.time }
        val last = seen.maxOf { it.lastSeen }
        val cams = seen.map { it.cameraName }.distinct().joinToString(", ")
        val days = seen.map { com.mn.ipcamviewer.net.Playback.dayStart(it.time) }.distinct().size
        return c.getString(R.string.plate_report, seen.size, days, t(first), t(last), cams)
    }
}
