package com.mn.ipcamviewer.security

import java.security.MessageDigest

/** PIN hashing and wrong-try waiting (pure Kotlin, unit tested). */
object PinRules {
    const val MIN = 4
    const val MAX = 8

    fun valid(pin: String) = pin.length in MIN..MAX && pin.all { it in '0'..'9' }

    fun hash(salt: String, pin: String): String {
        val md = MessageDigest.getInstance("SHA-256")
        var h = (salt + ":" + pin).toByteArray()
        repeat(10_000) { h = md.digest(h) } // slow to guess from a copied settings file
        return h.joinToString("") { "%02x".format(it) }
    }

    /** seconds to wait before the next try: the first 5 wrong tries are free, then 30 s, 60 s ... up to 10 min */
    fun waitSeconds(wrongTries: Int): Int = if (wrongTries < 5) 0 else minOf(600, 30 * (1 shl minOf(wrongTries - 5, 5)))
}
