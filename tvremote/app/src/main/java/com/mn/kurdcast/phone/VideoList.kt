package com.mn.kurdcast.phone

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import com.mn.kurdcast.R
import com.mn.kurdcast.common.UrlUtil
import com.mn.kurdcast.common.VideoInfo
import com.mn.kurdcast.common.VideoInfo.State

/** Shows found videos by quality and name instead of their addresses. */
object VideoList {
    fun rows(found: List<VideoInfo.Found>) = VideoInfo.rows(found) { VideoProbe.result(it) }

    fun qualityName(ctx: Context, tier: Int): String = ctx.getString(when {
        tier >= 2160 -> R.string.q_4k
        tier >= 1440 -> R.string.q_2k
        tier >= 1080 -> R.string.q_1080
        tier >= 720 -> R.string.q_720
        tier >= 480 -> R.string.q_480
        tier > 0 -> R.string.q_low
        else -> R.string.q_unknown
    })

    fun badge(r: VideoInfo.Row) = when { r.auto -> "AUTO"; r.tier >= 2160 -> "4K"; r.tier > 0 -> "${r.tier}p"; r.state == State.CHECKING -> "…"; else -> "?" }

    /** [name]: the film's name from the page. */
    fun fill(box: LinearLayout, rows: List<VideoInfo.Row>, name: String, onPick: (VideoInfo.Row) -> Unit) {
        val ctx = box.context
        box.removeAllViews()
        for (r in rows) {
            val v = LayoutInflater.from(ctx).inflate(R.layout.item_video, box, false)
            v.findViewById<TextView>(R.id.video_badge).text = badge(r)
            val label = r.found.label.takeIf { it.isNotBlank() && VideoInfo.tierIn(it) == 0 }.orEmpty()
            val file = VideoInfo.fileTitle(r.found.url)
            v.findViewById<TextView>(R.id.title).text = listOf(name.ifBlank { file.ifBlank { UrlUtil.host(r.found.url) } }, label).filter { it.isNotBlank() }.joinToString(" · ")
            val q = when {
                r.auto -> ctx.getString(R.string.q_auto)
                r.state == State.CHECKING && r.tier == 0 -> ctx.getString(R.string.q_checking)
                r.state == State.BROKEN -> ctx.getString(R.string.q_broken)
                else -> qualityName(ctx, r.tier)
            }
            val info = listOfNotNull(
                q,
                if (r.live) ctx.getString(R.string.q_live) else if (r.durationMs > 0) "\u2066" + UrlUtil.formatTime(r.durationMs) + "\u2069" else null,
                if (r.size > 0) "\u2066" + (if (r.sizeAbout) "≈ " else "") + VideoInfo.sizeText(r.size) + "\u2069" else null,
                if (r.source > 0) ctx.getString(R.string.q_source, r.source) else null,
                if (r.source > 0 && file.isNotEmpty() && name.isNotBlank()) "\u2068$file\u2069" else null)
            v.findViewById<TextView>(R.id.subtitle).text = info.joinToString("  ·  ")
            v.findViewById<TextView>(R.id.video_tag).apply {
                visibility = if (r.best || r.short) View.VISIBLE else View.GONE
                setText(if (r.short) R.string.q_short else R.string.q_best)
                setTextColor(ctx.getColorCompat(if (r.short) R.color.warn else R.color.ok))
            }
            v.alpha = if (r.short || r.state == State.BROKEN) 0.6f else 1f
            v.setOnClickListener { onPick(r) }
            box.addView(v)
        }
    }

    private fun Context.getColorCompat(id: Int) = androidx.core.content.ContextCompat.getColor(this, id)
}
