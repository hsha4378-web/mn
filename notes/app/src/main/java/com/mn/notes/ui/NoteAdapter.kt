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
import com.google.android.material.color.MaterialColors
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
        val bg = NoteColors.get(ctx, n.color)
            ?: MaterialColors.getColor(b.root, com.google.android.material.R.attr.colorSurfaceContainerLow)
        b.card.setCardBackgroundColor(bg)

        b.title.text = n.title.ifBlank { if (n.body.isBlank()) ctx.getString(R.string.untitled) else "" }
        b.title.visibility = if (b.title.text.isBlank()) View.GONE else View.VISIBLE

        // body or to-do rows
        b.todoRows.removeAllViews()
        val items = if (n.isChecklist && !n.locked) Checklist.parse(n.body) else emptyList()
        if (n.isChecklist && !n.locked) {
            b.body.visibility = View.GONE
            val shown = items.withIndex().sortedBy { it.value.checked }.take(8)
            for ((index, item) in shown) {
                val r = ItemTodoRowBinding.inflate(LayoutInflater.from(ctx), b.todoRows, false)
                val c = if (item.checked) green else red
                r.mark.setImageResource(if (item.checked) R.drawable.ic_done else R.drawable.ic_todo)
                r.mark.imageTintList = ColorStateList.valueOf(c)
                r.text.text = item.text
                r.text.setTextColor(c)
                r.text.textSize = Prefs.bodyTextSp - 2
                r.text.paintFlags = if (item.checked) r.text.paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
                else r.text.paintFlags and Paint.STRIKE_THRU_TEXT_FLAG.inv()
                if (n.trashed == 0L) r.root.setOnClickListener { onToggle(n, index) }
                b.todoRows.addView(r.root)
            }
            if (items.size > shown.size) b.todoRows.addView(android.widget.TextView(ctx).apply {
                text = "… +" + (items.size - shown.size); alpha = 0.6f
            })
        } else {
            val preview = if (n.locked) "🔒 " + ctx.getString(R.string.locked_preview) else n.body.take(600)
            b.body.text = preview
            b.body.textSize = Prefs.bodyTextSp - 2
            b.body.visibility = if (preview.isBlank()) View.GONE else View.VISIBLE
        }

        // progress for to-do lists
        if (items.isNotEmpty()) {
            val done = items.count { it.checked }
            b.progressRow.visibility = View.VISIBLE
            b.progress.max = items.size
            b.progress.progress = done
            val all = done == items.size
            b.progressText.text = if (all) ctx.getString(R.string.all_done) else ctx.getString(R.string.progress, done, items.size)
            b.progressText.setTextColor(if (all) green else red)
            b.card.strokeWidth = ctx.dp(2)
            b.card.strokeColor = if (all) green else red
        } else {
            b.progressRow.visibility = View.GONE
            b.card.strokeWidth = 0
        }

        if (n.images.isNotEmpty() && !n.locked) {
            b.thumbBox.visibility = View.VISIBLE
            Images.bind(scope, b.thumb, n.images[0], 600)
            b.imageCount.visibility = if (n.images.size > 1) View.VISIBLE else View.GONE
            b.imageCount.text = "+" + "%d".format(n.images.size - 1)
        } else {
            b.thumbBox.visibility = View.GONE
            b.thumb.tag = null
        }

        b.category.text = n.category
        b.category.visibility = if (n.category.isBlank()) View.GONE else View.VISIBLE
        b.voiceCount.visibility = if (n.audio.isEmpty() || n.locked) View.GONE else View.VISIBLE
        b.voiceCount.text = "🎤 " + "%d".format(n.audio.size)
        b.date.text = ctx.formatDate(if (Prefs.sort == 1) n.created else n.updated)
        b.icPin.visibility = if (n.pinned && n.trashed == 0L) View.VISIBLE else View.GONE
        b.icAlarm.visibility = if (n.reminder > System.currentTimeMillis()) View.VISIBLE else View.GONE
        b.icLock.visibility = if (n.locked) View.VISIBLE else View.GONE
        val tint = ColorStateList.valueOf(b.date.currentTextColor)
        listOf(b.icPin, b.icAlarm, b.icLock).forEach { it.imageTintList = tint }

        b.card.setOnClickListener { onClick(n) }
        b.card.setOnLongClickListener { onLongClick(n); true }
    }
}
