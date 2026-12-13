package com.mn.milk.data

enum class Session { AM, PM }
enum class EntryMode { COW, ALL }
enum class RangeType { DAY, WEEK, MONTH }

data class Cow(val id: Long, val name: String, val active: Boolean)

data class Media(val id: Long, val date: String, val type: String, val file: String) {
    val isPhoto get() = type == PHOTO

    companion object {
        const val PHOTO = "photo"
        const val AUDIO = "audio"
    }
}

/** One day: morning and evening milking kept together in a single record. */
data class DayRecord(
    val date: String,
    val am: Map<Long, Double> = emptyMap(),
    val pm: Map<Long, Double> = emptyMap(),
    val amAll: Double = 0.0,
    val pmAll: Double = 0.0,
    val note: String = "",
    val media: List<Media> = emptyList(),
) {
    fun total(s: Session) = if (s == Session.AM) am.values.sum() + amAll else pm.values.sum() + pmAll
    val total get() = total(Session.AM) + total(Session.PM)
    val bulk get() = amAll + pmAll
    val photos get() = media.count { it.isPhoto }
    val audios get() = media.count { !it.isPhoto }
}

/** Accepts 5.5, 5,5, ٥٫٥ and ۵.۵; anything else counts as 0. */
fun parseLiters(s: String): Double {
    val b = StringBuilder()
    for (c in s.trim()) b.append(
        when (c) {
            in '٠'..'٩' -> '0' + (c - '٠')
            in '۰'..'۹' -> '0' + (c - '۰')
            ',', '٫', '،' -> '.'
            else -> c
        }
    )
    val v = b.toString().toDoubleOrNull() ?: return 0.0
    return if (v.isFinite() && v > 0) v else 0.0
}
