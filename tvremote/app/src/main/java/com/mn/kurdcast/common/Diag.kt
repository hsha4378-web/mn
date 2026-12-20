package com.mn.kurdcast.common

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** In-memory log for the diagnostics screen (no passwords or tokens are logged). */
object Diag {
    private val lines = ArrayDeque<String>()
    private val fmt = SimpleDateFormat("HH:mm:ss", Locale.ROOT)

    @Synchronized fun log(tag: String, msg: String) {
        lines.addLast(fmt.format(Date()) + " [" + tag + "] " + msg.replace(Regex("(?i)(token|t)=[0-9a-f-]{8,}"), "$1=***"))
        while (lines.size > 300) lines.removeFirst()
    }

    @Synchronized fun dump(): String = lines.joinToString("\n")
}
