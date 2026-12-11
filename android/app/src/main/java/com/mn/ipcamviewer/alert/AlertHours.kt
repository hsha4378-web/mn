package com.mn.ipcamviewer.alert

/** Which alerts are on, and the hours they are sent in (pure Kotlin, unit tested). */
object AlertHours {
    /** from == -1: all day. from > to: the hours run past midnight, e.g. 20..6 = 20:00 to 05:59 */
    fun inside(hour: Int, from: Int, to: Int): Boolean = when {
        from < 0 || from == to -> true
        from < to -> hour in from until to
        else -> hour >= from || hour < to
    }
}
