package com.mn.ipcamviewer.net

/**
 * Cleans typed usernames / passwords. A Kurdish or Arabic keyboard types "١٢٣" (looks like 123 but is a
 * different password for the camera), and right-to-left keyboards can add invisible direction marks.
 * Camera passwords are plain ASCII, so these are converted / removed.
 */
object Creds {
    private const val ARABIC = "٠١٢٣٤٥٦٧٨٩"
    private const val PERSIAN = "۰۱۲۳۴۵۶۷۸۹"
    private val invisible = Regex("[\\u200B-\\u200F\\u202A-\\u202E\\u2066-\\u2069\\uFEFF\\u061C]")

    fun clean(s: String): String {
        val sb = StringBuilder()
        for (ch in invisible.replace(s, "")) {
            val a = ARABIC.indexOf(ch)
            val p = PERSIAN.indexOf(ch)
            sb.append(if (a >= 0) '0' + a else if (p >= 0) '0' + p else ch)
        }
        return sb.toString().trim()
    }

    /** true when the text had something that was changed by [clean] */
    fun needsCleaning(s: String) = clean(s) != s
}
