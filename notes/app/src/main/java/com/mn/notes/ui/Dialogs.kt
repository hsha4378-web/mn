package com.mn.notes.ui

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import com.google.android.material.color.MaterialColors
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.mn.notes.R
import com.mn.notes.data.Db
import com.mn.notes.data.NoteColors

object Dialogs {
    fun pickColor(ctx: Context, current: Int, onPick: (Int) -> Unit) {
        val col = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(ctx.dp(16), ctx.dp(12), ctx.dp(16), 0)
        }
        var dialog: AlertDialog? = null
        val perRow = 5
        var row: LinearLayout? = null
        val surface = MaterialColors.getColor(ctx, com.google.android.material.R.attr.colorSurface, 0)
        val outline = MaterialColors.getColor(ctx, com.google.android.material.R.attr.colorOutline, 0)
        val primary = MaterialColors.getColor(ctx, androidx.appcompat.R.attr.colorPrimary, 0)
        val onSurface = MaterialColors.getColor(ctx, com.google.android.material.R.attr.colorOnSurface, 0)
        for (i in 0 until NoteColors.COUNT) {
            if (i % perRow == 0) {
                row = LinearLayout(ctx).apply { gravity = Gravity.CENTER }
                col.addView(row)
            }
            val size = ctx.dp(46)
            val v = TextView(ctx).apply {
                gravity = Gravity.CENTER
                textSize = 20f
                setTextColor(onSurface)
                text = if (i == current) "✓" else if (i == 0) "⌀" else ""
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(NoteColors.get(ctx, i) ?: surface)
                    setStroke(ctx.dp(if (i == current) 3 else 1), if (i == current) primary else outline)
                }
                setOnClickListener { onPick(i); dialog?.dismiss() }
            }
            row!!.addView(FrameLayout(ctx).apply {
                setPadding(ctx.dp(5), ctx.dp(5), ctx.dp(5), ctx.dp(5))
                addView(v, FrameLayout.LayoutParams(size, size))
            })
        }
        dialog = MaterialAlertDialogBuilder(ctx)
            .setTitle(R.string.color)
            .setView(col)
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    fun pickCategory(ctx: Context, current: String, onPick: (String) -> Unit) {
        val cats = Db.categories()
        val items = listOf(ctx.getString(R.string.no_category)) + cats + ctx.getString(R.string.new_category)
        val checked = if (current.isBlank()) 0 else cats.indexOf(current) + 1
        MaterialAlertDialogBuilder(ctx)
            .setTitle(R.string.category)
            .setSingleChoiceItems(items.toTypedArray(), checked) { d, which ->
                d.dismiss()
                when (which) {
                    0 -> onPick("")
                    items.size - 1 -> askText(ctx, R.string.category_name, "") { onPick(it.trim()) }
                    else -> onPick(cats[which - 1])
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    fun askText(ctx: Context, title: Int, initial: String, onOk: (String) -> Unit) {
        val input = TextInputEditText(ctx).apply { setText(initial); setSingleLine() }
        val til = TextInputLayout(ctx).apply {
            setPadding(ctx.dp(20), ctx.dp(8), ctx.dp(20), 0)
            addView(input, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        MaterialAlertDialogBuilder(ctx)
            .setTitle(title)
            .setView(til)
            .setPositiveButton(R.string.ok) { _, _ -> if (input.text.toString().isNotBlank()) onOk(input.text.toString()) }
            .setNegativeButton(R.string.cancel, null)
            .show()
        input.requestFocus()
    }

    fun confirm(ctx: Context, msg: Int, positive: Int, onOk: () -> Unit) {
        MaterialAlertDialogBuilder(ctx)
            .setMessage(msg)
            .setPositiveButton(positive) { _, _ -> onOk() }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

}
