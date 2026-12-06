package com.mn.notes.ui

import android.content.res.ColorStateList
import android.graphics.Paint
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.imageview.ShapeableImageView
import com.google.android.material.shape.CornerFamily
import com.mn.notes.R
import com.mn.notes.data.Audio
import com.mn.notes.data.Checklist
import com.mn.notes.data.Images
import com.mn.notes.data.Note
import com.mn.notes.data.NoteColors
import com.mn.notes.data.Prefs
import com.mn.notes.databinding.ItemDayBinding
import com.mn.notes.databinding.ItemMsgBinding
import com.mn.notes.databinding.ItemTodoRowBinding
import com.mn.notes.databinding.ItemVoiceBinding
import kotlinx.coroutines.CoroutineScope
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** One row of the chat: a day label or a note shown as a message bubble. */
data class Row(val day: String? = null, val note: Note? = null) {
    val key get() = day?.let { "d:$it" } ?: "n:${note!!.id}"
}

class ChatAdapter(
    private val scope: CoroutineScope,
    /** tap on a bubble that has nothing else to tap (locked, hidden, trashed) */
    private val onOpen: (Note) -> Unit,
    private val onLongClick: (Note, View) -> Unit,
    private val onToggle: (Note, Int) -> Unit,
    private val onImage: (Note, Int) -> Unit,
) : ListAdapter<Row, RecyclerView.ViewHolder>(Diff) {

    /** privacy mode hides what notes say */
    var hidden = false
    /** the note to flash after a jump from the pinned bar */
    var highlight = 0L

    object Diff : DiffUtil.ItemCallback<Row>() {
        override fun areItemsTheSame(a: Row, b: Row) = a.key == b.key
        override fun areContentsTheSame(a: Row, b: Row) = a == b
    }

    class DayVH(val b: ItemDayBinding) : RecyclerView.ViewHolder(b.root)
    class MsgVH(val b: ItemMsgBinding) : RecyclerView.ViewHolder(b.root)

    override fun getItemViewType(position: Int) = if (getItem(position).day != null) 0 else 1

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inf = LayoutInflater.from(parent.context)
        return if (viewType == 0) DayVH(ItemDayBinding.inflate(inf, parent, false))
        else MsgVH(ItemMsgBinding.inflate(inf, parent, false))
    }

    override fun onBindViewHolder(h: RecyclerView.ViewHolder, position: Int) {
        val row = getItem(position)
        if (h is DayVH) { h.b.day.text = row.day; return }
        bind((h as MsgVH).b, row.note!!)
    }

    private fun bind(b: ItemMsgBinding, n: Note) {
        val ctx = b.root.context
        val res = ctx.resources
        val screen = res.displayMetrics.widthPixels
        val maxW = (screen * 0.80f).toInt()
        val green = ContextCompat.getColor(ctx, R.color.todo_done)
        val red = ContextCompat.getColor(ctx, R.color.todo_pending)
        val ink = ContextCompat.getColor(ctx, R.color.ink)
        val private = hidden || n.locked

        // bubble: a small corner where the tail would be
        val rtl = b.root.layoutDirection == View.LAYOUT_DIRECTION_RTL
        val r = ctx.dp(18).toFloat(); val tail = ctx.dp(5).toFloat()
        b.bubble.shapeAppearanceModel = b.bubble.shapeAppearanceModel.toBuilder()
            .setAllCorners(CornerFamily.ROUNDED, r)
            .apply { if (rtl) setBottomLeftCorner(CornerFamily.ROUNDED, tail) else setBottomRightCorner(CornerFamily.ROUNDED, tail) }
            .build()
        val tint = NoteColors.get(ctx, n.color)
        b.bubble.setCardBackgroundColor(if (tint != null) blend(tint, ContextCompat.getColor(ctx, R.color.card), 0.30f)
            else ContextCompat.getColor(ctx, R.color.bubble))
        b.bubble.strokeWidth = if (highlight == n.id) ctx.dp(2) else 0
        b.bubble.strokeColor = ContextCompat.getColor(ctx, R.color.accent)

        // wide bubbles for pictures, voice and lists; text bubbles wrap their text
        val wide = !private && (n.images.isNotEmpty() || n.audio.isNotEmpty() || n.isChecklist)
        b.bubble.layoutParams = (b.bubble.layoutParams as FrameLayout.LayoutParams).apply {
            width = if (wide) maxW else ViewGroup.LayoutParams.WRAP_CONTENT
        }
        b.inner.layoutParams = b.inner.layoutParams.apply {
            width = if (wide) ViewGroup.LayoutParams.MATCH_PARENT else ViewGroup.LayoutParams.WRAP_CONTENT
        }
        b.title.maxWidth = maxW - ctx.dp(28)
        b.body.maxWidth = maxW - ctx.dp(28)

        b.title.text = n.title.trim()
        b.title.visibility = if (n.title.isBlank()) View.GONE else View.VISIBLE

        // pictures
        b.images.removeAllViews()
        if (!private && n.images.isNotEmpty()) buildImages(b, n, maxW - ctx.dp(10))

        // voice
        b.audioList.removeAllViews()
        if (!private) for (name in n.audio) {
            val v = ItemVoiceBinding.inflate(LayoutInflater.from(ctx), b.audioList, false)
            val playing = Audio.playing == name
            val total = Audio.durationMs(ctx, name)
            v.play.setImageResource(if (playing) R.drawable.ic_pause else R.drawable.ic_play)
            v.progress.max = maxOf(1, total.toInt())
            v.progress.progress = if (playing) Audio.position() else 0
            v.label.text = if (playing) Audio.format(Audio.position().toLong()) else Audio.format(total)
            v.play.setOnClickListener { if (n.trashed == 0L) playVoice(name) }
            b.audioList.addView(v.root)
        }

        // text or tasks
        b.todoRows.removeAllViews()
        b.body.paintFlags = b.body.paintFlags and Paint.STRIKE_THRU_TEXT_FLAG.inv()
        if (private) {
            b.body.visibility = View.VISIBLE
            b.body.text = "🔒  " + ctx.getString(if (n.locked) R.string.locked_preview else R.string.hidden) +
                "\n" + ctx.getString(R.string.tap_to_open)
            b.body.alpha = 0.75f
        } else if (n.isChecklist) {
            b.body.visibility = View.GONE
            val items = Checklist.parse(n.body)
            for ((index, item) in items.withIndex()) {
                val t = ItemTodoRowBinding.inflate(LayoutInflater.from(ctx), b.todoRows, false)
                val c = if (item.checked) green else red
                t.mark.setImageResource(if (item.checked) R.drawable.ic_done else R.drawable.ic_todo)
                t.mark.imageTintList = ColorStateList.valueOf(c)
                t.text.text = item.text
                t.text.setTextColor(if (item.checked) green else ink)
                t.text.textSize = Prefs.bodyTextSp
                t.text.paintFlags = if (item.checked) t.text.paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
                else t.text.paintFlags and Paint.STRIKE_THRU_TEXT_FLAG.inv()
                if (n.trashed == 0L) t.root.setOnClickListener { onToggle(n, index) }
                t.root.setOnLongClickListener { onLongClick(n, b.bubble); true }
                b.todoRows.addView(t.root)
            }
            if (items.isNotEmpty()) {
                val done = items.count { it.checked }
                b.todoRows.addView(TextView(ctx).apply {
                    text = if (done == items.size) ctx.getString(R.string.all_done) else ctx.getString(R.string.progress, done, items.size)
                    setTextColor(if (done == items.size) green else red)
                    textSize = 13f
                    setTypeface(typeface, android.graphics.Typeface.BOLD)
                    setPadding(ctx.dp(4), ctx.dp(4), 0, 0)
                })
            }
        } else {
            b.body.alpha = 1f
            b.body.text = n.body.trim()
            b.body.textSize = Prefs.bodyTextSp
            b.body.visibility = if (n.body.isBlank()) View.GONE else View.VISIBLE
        }
        b.todoRows.visibility = if (b.todoRows.childCount == 0) View.GONE else View.VISIBLE

        // the small line at the bottom: category, reminder, pin, time
        val now = System.currentTimeMillis()
        b.meta.text = buildList {
            if (n.category.isNotBlank()) add("🏷 " + n.category)
            if (n.reminder > now) add("⏰ " + ctx.formatDateTime(n.reminder))
            if (!n.isChecklist && n.updated - n.created > 60_000) add(ctx.getString(R.string.edited))
        }.joinToString("  ")
        b.meta.visibility = if (b.meta.text.isEmpty()) View.GONE else View.VISIBLE
        b.icPin.visibility = if (n.pinned && n.trashed == 0L) View.VISIBLE else View.GONE
        b.time.text = SimpleDateFormat("HH:mm", Locale.US).format(Date(n.created))

        b.bubble.setOnClickListener { if (private || n.trashed != 0L) onOpen(n) }
        b.bubble.setOnLongClickListener { onLongClick(n, b.bubble); true }
        b.body.setOnLongClickListener { onLongClick(n, b.bubble); true }
        b.body.setOnClickListener { if (private || n.trashed != 0L) onOpen(n) }
    }

    private fun buildImages(b: ItemMsgBinding, n: Note, width: Int) {
        val ctx = b.root.context
        val gap = ctx.dp(3)
        val shown = n.images.take(4)
        // one big picture, or rows of two
        val rows = if (shown.size == 1) listOf(listOf(0)) else shown.indices.chunked(2)
        for (r in rows) {
            val line = LinearLayout(ctx)
            for (i in r) {
                val cell = FrameLayout(ctx)
                val iv = ShapeableImageView(ctx).apply {
                    scaleType = android.widget.ImageView.ScaleType.CENTER_CROP
                    shapeAppearanceModel = shapeAppearanceModel.toBuilder().setAllCorners(CornerFamily.ROUNDED, ctx.dp(13).toFloat()).build()
                    contentDescription = null
                    setOnClickListener { onImage(n, i) }
                    setOnLongClickListener { onLongClick(n, b.bubble); true }
                }
                cell.addView(iv, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
                Images.bind(scope, iv, n.images[i], if (shown.size == 1) 900 else 500)
                if (i == 3 && n.images.size > 4) cell.addView(TextView(ctx).apply {
                    text = "+" + (n.images.size - 4)
                    gravity = Gravity.CENTER
                    textSize = 22f
                    setTextColor(0xFFFFFFFF.toInt())
                    setBackgroundResource(R.drawable.bg_pill)
                    backgroundTintList = ColorStateList.valueOf(0x66000000)
                }, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
                val h = if (shown.size == 1) (width * 0.75f).toInt() else width / 2
                line.addView(cell, LinearLayout.LayoutParams(0, h, 1f).apply { setMargins(gap / 2, gap / 2, gap / 2, gap / 2) })
            }
            if (r.size == 1 && shown.size > 1) line.addView(View(ctx), LinearLayout.LayoutParams(0, 1, 1f))
            b.images.addView(line)
        }
    }

    private var playingRefresh: (() -> Unit)? = null

    /** set by the activity: redraws bubbles while a voice note plays */
    fun setOnVoiceChanged(f: () -> Unit) { playingRefresh = f }

    private fun playVoice(name: String) {
        val ctx = playingContext ?: return
        Audio.toggle(ctx, name) { playingRefresh?.invoke() }
        playingRefresh?.invoke()
    }

    var playingContext: android.content.Context? = null

    private fun blend(a: Int, b: Int, t: Float): Int {
        fun ch(s: Int) = ((a shr s and 0xFF) * t + (b shr s and 0xFF) * (1 - t)).toInt() shl s
        return (0xFF shl 24) or ch(16) or ch(8) or ch(0)
    }
}
