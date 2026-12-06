package com.mn.notes.ui

import android.content.res.ColorStateList
import android.graphics.Paint
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.mn.notes.R
import com.mn.notes.data.Checklist
import com.mn.notes.data.Images
import com.mn.notes.data.Note
import com.mn.notes.data.NoteColors
import com.mn.notes.data.Prefs
import com.mn.notes.databinding.ItemNoteBinding
import com.mn.notes.databinding.ItemTodoRowBinding
import kotlinx.coroutines.CoroutineScope

class NoteAdapter(
    private val scope: CoroutineScope,
    private val onClick: (Note) -> Unit,
    private val onLongClick: (Note) -> Unit,
    /** a task was ticked or unticked right on the card */
    private val onToggle: (Note, Int) -> Unit,
) : ListAdapter<Note, NoteAdapter.VH>(Diff) {

    /** privacy mode: the eye button on the header hides what notes say */
    var hidden = false

    object Diff : DiffUtil.ItemCallback<Note>() {
        override fun areItemsTheSame(a: Note, b: Note) = a.id == b.id
        override fun areContentsTheSame(a: Note, b: Note) = a == b
    }

    class VH(val b: ItemNoteBinding) : RecyclerView.ViewHolder(b.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        VH(ItemNoteBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(h: VH, position: Int) {
        val n = getItem(position)
        val b = h.b
        val ctx = b.root.context
        val green = ContextCompat.getColor(ctx, R.color.todo_done)
        val red = ContextCompat.getColor(ctx, R.color.todo_pending)
        val private = hidden || n.locked

        val title = n.title.trim()
        b.title.text = title.ifEmpty { n.body.lineSequence().firstOrNull { it.isNotBlank() }?.trim()?.removePrefix("- [ ] ")
            ?.removePrefix("- [x] ") ?: ctx.getString(R.string.untitled) }
        b.date.text = ctx.formatAgo(if (Prefs.sort == 1) n.created else n.updated)
        b.icPin.visibility = if (n.pinned && n.trashed == 0L) View.VISIBLE else View.GONE
        b.icLock.visibility = if (n.locked) View.VISIBLE else View.GONE

        val items = if (n.isChecklist) Checklist.parse(n.body) else emptyList()
        val done = items.count { it.checked }
        val allDone = items.isNotEmpty() && done == items.size

        // small dot: the note's colour, or red/green for a list
        val dotColor = when {
            n.isChecklist && items.isNotEmpty() -> if (allDone) green else red
            else -> NoteColors.avatar(ctx, n)
        }
        b.dot.backgroundTintList = ColorStateList.valueOf(dotColor)

        // body
        b.todoRows.removeAllViews()
        if (private) {
            b.body.visibility = View.VISIBLE
            b.body.text = "🔒 " + ctx.getString(if (n.locked) R.string.locked_preview else R.string.hidden)
        } else if (n.isChecklist) {
            b.body.visibility = View.GONE
            val shown = items.withIndex().sortedBy { it.value.checked }.take(5)
            for ((index, item) in shown) {
                val r = ItemTodoRowBinding.inflate(LayoutInflater.from(ctx), b.todoRows, false)
                val c = if (item.checked) green else red
                r.mark.setImageResource(if (item.checked) R.drawable.ic_done else R.drawable.ic_todo)
                r.mark.imageTintList = ColorStateList.valueOf(c)
                r.text.text = item.text
                r.text.setTextColor(if (item.checked) c else ContextCompat.getColor(ctx, R.color.ink))
                r.text.textSize = Prefs.bodyTextSp - 1
                r.text.paintFlags = if (item.checked) r.text.paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
                else r.text.paintFlags and Paint.STRIKE_THRU_TEXT_FLAG.inv()
                if (n.trashed == 0L) r.root.setOnClickListener { onToggle(n, index) }
                b.todoRows.addView(r.root)
            }
            if (items.size > shown.size) b.todoRows.addView(android.widget.TextView(ctx).apply {
                text = "+" + (items.size - shown.size); alpha = 0.6f; setPadding(0, ctx.dp(4), 0, 0)
            })
        } else {
            val text = n.body.trim().take(400)
            b.body.text = text
            b.body.textSize = Prefs.bodyTextSp - 1
            b.body.visibility = if (text.isEmpty() || n.title.isBlank() && text.lines().size <= 1) View.GONE else View.VISIBLE
        }
        b.todoRows.visibility = if (b.todoRows.childCount == 0) View.GONE else View.VISIBLE

        // photo
        if (n.images.isNotEmpty() && !private) {
            b.thumbBox.visibility = View.VISIBLE
            Images.bind(scope, b.thumb, n.images[0], 700)
            b.imageCount.visibility = if (n.images.size > 1) View.VISIBLE else View.GONE
            b.imageCount.text = "+" + (n.images.size - 1)
        } else {
            b.thumbBox.visibility = View.GONE
            b.thumb.tag = null
        }

        // progress for lists
        b.progressRow.visibility = if (items.isNotEmpty()) View.VISIBLE else View.GONE
        b.progress.max = maxOf(1, items.size)
        b.progress.progress = done
        b.count.text = "$done/${items.size}"
        b.count.setTextColor(if (allDone) green else ContextCompat.getColor(ctx, R.color.ink2))

        // one quiet line: category, photos, voice, reminder
        val extras = buildList {
            if (n.category.isNotBlank()) add("🏷 " + n.category)
            if (!private && n.images.size > 1) add("🖼 " + n.images.size)
            if (!private && n.audio.isNotEmpty()) add("🎤 " + n.audio.size)
            if (n.reminder > System.currentTimeMillis()) add("⏰ " + ctx.formatDateTime(n.reminder))
        }
        b.chips.text = extras.joinToString("   ")
        b.chips.visibility = if (extras.isEmpty()) View.GONE else View.VISIBLE

        b.card.setOnClickListener { onClick(n) }
        b.card.setOnLongClickListener { onLongClick(n); true }
    }
}
