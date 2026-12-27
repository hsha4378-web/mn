package com.mn.kurdcast.phone

import android.view.HapticFeedbackConstants
import android.view.View
import android.widget.ImageView
import android.widget.SeekBar
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import com.google.android.material.button.MaterialButton
import com.mn.kurdcast.Prefs
import com.mn.kurdcast.R
import com.mn.kurdcast.common.Protocol
import com.mn.kurdcast.common.UrlUtil
import org.json.JSONObject

/** The controls of the video on the TV, on any screen of the phone app. [send] also shows the TV's errors. */
class ControlBar(private val root: View, private val prefs: Prefs, private val onInfo: (() -> Unit)?, private val send: (JSONObject) -> Unit) {
    private val ctx = root.context
    private var status = JSONObject()
    private var seeking = false
    private var open = prefs.sp.getBoolean("bar_open", true)
    private val title = root.findViewById<TextView>(R.id.bar_title)
    private val sub = root.findViewById<TextView>(R.id.bar_sub)
    private val seek = root.findViewById<SeekBar>(R.id.bar_seek)
    private val pos = root.findViewById<TextView>(R.id.bar_pos)

    companion object {
        /** A film, a channel, or a video inside a web page is on the TV. */
        fun hasVideo(s: JSONObject): Boolean = s.optBoolean("ok") &&
            (s.optString("screen") == Protocol.SCREEN_PLAYER || s.optString("screen") == Protocol.SCREEN_BROWSER && s.has("dur"))
    }

    init {
        on(R.id.bar_play) { media("toggle") }
        on(R.id.bar_play_small) { media("toggle") }
        on(R.id.bar_rew) { media("rel", -10000) }
        on(R.id.bar_fwd) { media("rel", 10000) }
        on(R.id.bar_prev) { media("prev") }
        on(R.id.bar_next) { media("next") }
        on(R.id.bar_vol_down) { JSONObject().put("a", "vol").put("v", "down") }
        on(R.id.bar_vol_up) { JSONObject().put("a", "vol").put("v", "up") }
        on(R.id.bar_stop) { if (player()) media("stop") else JSONObject().put("a", "close") }
        root.findViewById<View>(R.id.bar_more).setOnClickListener { buzz(it); more() }
        root.findViewById<View>(R.id.bar_expand).setOnClickListener { buzz(it); toggle() }
        root.findViewById<View>(R.id.bar_info).setOnClickListener { if (onInfo != null) onInfo.invoke() else toggle() }
        seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar, p: Int, fromUser: Boolean) { if (fromUser) pos.text = UrlUtil.formatTime(p * 1000L) }
            override fun onStartTrackingTouch(sb: SeekBar) { seeking = true }
            override fun onStopTrackingTouch(sb: SeekBar) { seeking = false; send(media("seek", sb.progress * 1000L)) }
        })
        layout()
    }

    private fun player() = status.optString("screen") == Protocol.SCREEN_PLAYER
    private fun media(m: String, v: Any? = null) = JSONObject().put("a", "media").put("m", m).also { if (v != null) it.put("v", v) }
    private fun buzz(v: View) { if (prefs.vibrate) v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY) }
    private fun on(id: Int, o: () -> JSONObject) = root.findViewById<View>(id).setOnClickListener { buzz(it); send(o()) }
    private fun show(id: Int, on: Boolean) { root.findViewById<View>(id).visibility = if (on) View.VISIBLE else View.GONE }

    private fun toggle() { open = !open; prefs.sp.edit().putBoolean("bar_open", open).apply(); layout() }

    private fun layout() {
        root.findViewById<ImageView>(R.id.bar_expand).rotation = if (open) 0f else 180f
        show(R.id.bar_full, open)
        show(R.id.bar_play_small, !open)
        show(R.id.bar_more, open)
    }

    fun render(s: JSONObject, info: String? = null) {
        status = s
        val dur = s.optLong("dur", -1); val at = s.optLong("pos", 0)
        val timed = dur > 0 && !s.optBoolean("live")
        title.text = s.optString("title").ifBlank { UrlUtil.titleOf(s.optString("url")) }
        sub.text = when {
            s.has("error") -> "⚠ " + s.optString("error")
            s.optBoolean("buffering") -> ctx.getString(R.string.buffering)
            !open && timed -> "\u2066" + UrlUtil.formatTime(at) + " / " + UrlUtil.formatTime(dur) + "\u2069"
            s.optBoolean("live") -> ctx.getString(R.string.live)
            else -> info ?: (TvClient.name ?: "TV")
        }
        val icon = if (s.optBoolean("playing")) R.drawable.ic_pause else R.drawable.ic_play
        root.findViewById<MaterialButton>(R.id.bar_play).setIconResource(icon)
        root.findViewById<MaterialButton>(R.id.bar_play_small).setIconResource(icon)
        show(R.id.bar_seek_row, timed)
        show(R.id.bar_rew, timed); show(R.id.bar_fwd, timed)
        if (timed && !seeking) {
            seek.max = (dur / 1000).toInt(); seek.progress = (at / 1000).toInt()
            seek.secondaryProgress = (s.optLong("ready", 0) / 1000).toInt() // the phone still makes the rest
            pos.text = UrlUtil.formatTime(at)
        }
        if (timed) root.findViewById<TextView>(R.id.bar_dur).text = UrlUtil.formatTime(dur)
    }

    /** What the bar has no room for; a web page's own video has only the speed and the jumps. */
    private fun more() {
        val items = ArrayList<Pair<String, () -> Unit>>()
        fun add(name: Int, m: String) = items.add(ctx.getString(name) to { send(media(m)) })
        if (player()) { add(R.string.b_audio, "audio"); add(R.string.b_sub, "sub"); add(R.string.b_resize, "resize") }
        items.add(ctx.getString(R.string.speed) + " · ${status.optDouble("speed", 1.0)}x" to ::speed)
        if (status.optLong("dur", -1) > 0 && !status.optBoolean("live")) {
            items.add(ctx.getString(R.string.bar_back_min) to { send(media("rel", -60000)) })
            items.add(ctx.getString(R.string.bar_fwd_min) to { send(media("rel", 60000)) })
        }
        AlertDialog.Builder(ctx).setTitle(title.text).setItems(items.map { it.first }.toTypedArray()) { _, i -> items[i].second() }.show()
    }

    private fun speed() {
        val all = doubleArrayOf(0.5, 0.75, 1.0, 1.25, 1.5, 2.0)
        AlertDialog.Builder(ctx).setTitle(R.string.speed).setItems(all.map { "${it}x" }.toTypedArray()) { _, i -> send(media("speed", all[i])) }.show()
    }
}
