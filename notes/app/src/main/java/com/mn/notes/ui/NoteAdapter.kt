package com.mn.notes.ui

import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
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
import kotlinx.coroutines.CoroutineScope

class NoteAdapter(
    private val scope: CoroutineScope,
    private val onClick: (Note) -> Unit,
    private val onLongClick: (Note) -> Unit,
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
        val bg = NoteColors.get(ctx, n.color)
            ?: MaterialColors.getColor(b.root, com.google.android.material.R.attr.colorSurfaceContainerLow)
        b.card.setCardBackgroundColor(bg)
        b.card.strokeColor = if (n.color == 0)
            MaterialColors.getColor(b.root, com.google.android.material.R.attr.colorOutlineVariant)
        else bg

        b.title.text = n.title
        b.title.visibility = if (n.title.isBlank()) View.GONE else View.VISIBLE
        b.body.textSize = Prefs.bodyTextSp - 2
        val preview = when {
            n.locked -> "🔒 " + ctx.getString(R.string.locked_preview)
            n.isChecklist -> Checklist.parse(n.body).take(9).joinToString("\n") {
                (if (it.checked) "☑ " else "☐ ") + it.text
            }
            else -> n.body.take(600)
        }
        b.body.text = preview
        b.body.visibility = if (preview.isBlank()) View.GONE else View.VISIBLE
        if (n.title.isBlank() && preview.isBlank() && n.images.isEmpty()) {
            b.title.text = ctx.getString(R.string.untitled); b.title.visibility = View.VISIBLE
        }

        if (n.images.isNotEmpty() && !n.locked) {
            b.thumbBox.visibility = View.VISIBLE
            Images.bind(scope, b.thumb, n.images[0], 600)
            b.imageCount.visibility = if (n.images.size > 1) View.VISIBLE else View.GONE
            b.imageCount.text = "+" + (n.images.size - 1)
        } else {
            b.thumbBox.visibility = View.GONE
            b.thumb.tag = null
        }

        b.category.text = n.category
        b.category.visibility = if (n.category.isBlank()) View.GONE else View.VISIBLE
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
