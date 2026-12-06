package com.mn.notes.ui

import android.content.Context
import android.text.format.DateFormat
import android.text.format.DateUtils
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

fun Context.formatDate(t: Long): String =
    if (DateUtils.isToday(t)) DateFormat.getTimeFormat(this).format(Date(t))
    else DateFormat.getMediumDateFormat(this).format(Date(t))

fun Context.formatDateTime(t: Long): String =
    DateFormat.getMediumDateFormat(this).format(Date(t)) + "  " + DateFormat.getTimeFormat(this).format(Date(t))

fun Context.dp(v: Int) = (v * resources.displayMetrics.density).toInt()

fun formatSize(bytes: Long): String = when {
    bytes >= 1L shl 30 -> "%.1f GB".format(bytes / (1L shl 30).toDouble())
    bytes >= 1L shl 20 -> "%.1f MB".format(bytes / (1L shl 20).toDouble())
    else -> "%d KB".format(bytes / 1024)
}
