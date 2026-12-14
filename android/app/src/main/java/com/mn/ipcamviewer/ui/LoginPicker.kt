package com.mn.ipcamviewer.ui

import android.app.Activity
import android.widget.Toast
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.mn.ipcamviewer.R
import com.mn.ipcamviewer.data.Login
import com.mn.ipcamviewer.data.Logins

/** Choose a saved camera login (passwords are never shown), or remove one. */
object LoginPicker {
    fun show(a: Activity, onPick: (Login) -> Unit) {
        val list = Logins.all(a)
        if (list.isEmpty()) {
            Toast.makeText(a, R.string.no_saved_logins, Toast.LENGTH_LONG).show()
            return
        }
        MaterialAlertDialogBuilder(a)
            .setTitle(R.string.saved_logins)
            .setItems(list.map { EventsActivity.ltr(it.label()) }.toTypedArray()) { _, i -> onPick(list[i]) }
            .setNeutralButton(R.string.remove) { _, _ -> remove(a, onPick) }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun remove(a: Activity, onPick: (Login) -> Unit) {
        val list = Logins.all(a)
        if (list.isEmpty()) return
        MaterialAlertDialogBuilder(a)
            .setTitle(R.string.remove)
            .setItems(list.map { EventsActivity.ltr(it.label()) }.toTypedArray()) { _, i ->
                Logins.remove(a, list[i])
                show(a, onPick)
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }
}
