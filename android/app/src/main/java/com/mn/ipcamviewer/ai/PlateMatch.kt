package com.mn.ipcamviewer.ai

enum class PlateList { BLACK, WHITE }

/** Which list a plate is on (pure Kotlin, unit tested). "12 A 345", "12a345" and "١٢ A ٣٤٥" are the same plate. */
object PlateMatch {
    fun key(plate: String) = Plates.key(Plates.normalize(plate))

    /** the black list wins when a plate is on both lists */
    fun find(plate: String, black: Collection<String>, white: Collection<String>): PlateList? {
        val k = key(plate)
        if (k.isEmpty()) return null
        return when {
            black.any { key(it) == k } -> PlateList.BLACK
            white.any { key(it) == k } -> PlateList.WHITE
            else -> null
        }
    }
}
