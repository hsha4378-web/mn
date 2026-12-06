package com.mn.notes.ui

import android.content.Context
import android.view.View
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import java.util.Date

/** Draws behind the system bars and pads [root] so nothing hides under them or the keyboard. */
fun ComponentActivity.edgeToEdge(root: View) {
    enableEdgeToEdge()
    val l = root.paddingLeft; val t = root.paddingTop; val r = root.paddingRight; val b = root.paddingBottom
    ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
        val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
        val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
        v.updatePadding(l + bars.left, t + bars.top, r + bars.right, b + maxOf(bars.bottom, ime.bottom))
        WindowInsetsCompat.CONSUMED
    }
}

fun Context.toast(res: Int) = Toast.makeText(this, res, Toast.LENGTH_SHORT).show()
fun Context.toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()

/** 2026/12/04 16:47 — always with Latin digits, like the rest of the app */
fun Context.formatDateTime(t: Long): String =
    java.text.SimpleDateFormat("yyyy/MM/dd HH:mm", java.util.Locale.US).format(Date(t))

/** "6 December 2026" with the month in the app language */
fun Context.formatLongDate(t: Long): String {
    val c = java.util.Calendar.getInstance().apply { timeInMillis = t }
    val months = getString(com.mn.notes.R.string.months).split(',')
    return "${c.get(java.util.Calendar.DAY_OF_MONTH)} ${months[c.get(java.util.Calendar.MONTH)]} ${c.get(java.util.Calendar.YEAR)}"
}

/** "2 days ago" */
fun Context.formatAgo(t: Long): String {
    val d = System.currentTimeMillis() - t
    val min = d / 60_000
    return when {
        min < 1 -> getString(com.mn.notes.R.string.ago_now)
        min < 60 -> getString(com.mn.notes.R.string.ago_min, min.toString())
        min < 60 * 24 -> getString(com.mn.notes.R.string.ago_hour, (min / 60).toString())
        min < 60 * 24 * 30 -> getString(com.mn.notes.R.string.ago_day, (min / (60 * 24)).toString())
        else -> java.text.SimpleDateFormat("yyyy/MM/dd", java.util.Locale.US).format(Date(t))
    }
}

fun Context.formatDate(t: Long) = formatAgo(t)

fun Context.dp(v: Int) = (v * resources.displayMetrics.density).toInt()

fun formatSize(bytes: Long): String = when {
    bytes >= 1L shl 30 -> "%.1f GB".format(bytes / (1L shl 30).toDouble())
    bytes >= 1L shl 20 -> "%.1f MB".format(bytes / (1L shl 20).toDouble())
    else -> "%d KB".format(bytes / 1024)
}
