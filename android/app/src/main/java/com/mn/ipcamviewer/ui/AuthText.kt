package com.mn.ipcamviewer.ui

import android.content.Context
import com.mn.ipcamviewer.R
import com.mn.ipcamviewer.net.FindResult
import com.mn.ipcamviewer.net.Hikvision

/** Human explanation of a refused login, using what a Hikvision camera says about itself. */
object AuthText {
    fun explain(c: Context, r: FindResult): String? {
        val h = r.hik ?: return null
        return when (h.login) {
            Hikvision.Login.LOCKED -> c.getString(R.string.hik_locked, h.unlockMinutes.coerceAtLeast(1))
            Hikvision.Login.NOT_ACTIVATED -> c.getString(R.string.hik_not_activated)
            Hikvision.Login.WRONG -> c.getString(R.string.hik_wrong) +
                (if (h.triesLeft >= 0) "\n" + c.getString(R.string.hik_tries_left, h.triesLeft) else "") +
                "\n" + c.getString(R.string.hik_password_tips)
            else -> null
        }
    }
}
