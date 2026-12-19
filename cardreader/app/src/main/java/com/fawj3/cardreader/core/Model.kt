package com.fawj3.cardreader.core

/** Axis-aligned box in page pixels. */
data class Box(val x0: Int, val y0: Int, val x1: Int, val y1: Int) {
    val w get() = x1 - x0
    val h get() = y1 - y0
    val cx get() = (x0 + x1) / 2
    val cy get() = (y0 + y1) / 2
    fun pad(px: Int, py: Int, maxW: Int, maxH: Int) =
        Box(maxOf(0, x0 - px), maxOf(0, y0 - py), minOf(maxW, x1 + px), minOf(maxH, y1 + py))
    fun encode() = "$x0,$y0,$x1,$y1"
    companion object {
        fun decode(s: String?): Box? = s?.split(',')?.mapNotNull { it.trim().toIntOrNull() }
            ?.takeIf { it.size == 4 }?.let { Box(it[0], it[1], it[2], it[3]) }
    }
}

/** One OCR text line with its box, as returned by any OCR engine. */
data class OcrLine(val text: String, val box: Box)

/** A card back found on a page. */
data class BackRead(
    val mrz: Mrz,
    val dates: List<String>,     // dates read above the MRZ, top to bottom
    val fam: String?,            // family number (18 chars)
    val mrzBox: Box,             // box around the 3 MRZ lines
    val cardBox: Box,            // estimated whole card
    val mrzText: String,
    /** Dates read from their own regions (v2 region reading); null when not read. */
    val issueTxt: String? = null,
    val expiryTxt: String? = null,
    val birthTxt: String? = null,
    /** Extra issue-date readings (2× re-OCR of the issue region). */
    val issueAlts: List<String> = emptyList(),
    /** How this back was found: "card" (detected + warped card) or "page" (anchors on the whole page). */
    val via: String = "page",
)

/** Names read from the front (Arabic script). */
data class FrontNames(
    val name: String = "",
    val father: String = "",
    val grand: String = "",
    val mother: String = "",
    val motherFather: String = "",
    val sex: String? = null,
    val engine: String = "",               // "tesseract" | "gemini" | "user"
    val confidence: Double = 0.0,
)

/** A card front found on a page (anchored on its big 12-digit number). */
data class FrontRead(
    val nid: String,
    val nidBox: Box,
    val nameBox: Box,            // region with the labelled name lines (crop sent to OCR / Gemini)
    val cardBox: Box,
    val names: FrontNames? = null,      // offline engine (Tesseract)
    val namesAi: FrontNames? = null,    // online engine (Gemini), filled later in the background
    val rawText: String = "",
    /** Document number printed bottom-left (e.g. AL7279172) — equals the doc number in MRZ line 1. */
    val docNo: String? = null,
    val via: String = "page",
    /** Per-field Gemini answer status: field → "ok" | "retry" | "fail". */
    val aiStatus: Map<String, String> = emptyMap(),
)

data class PageResult(
    val page: Int,
    val backs: List<BackRead>,
    val fronts: List<FrontRead>,
    val lineCount: Int,
    val rawText: String = "",
    val rotation: Int = 0,
    /** Card shapes found by colour detection on the page. */
    val cards: Int = 0,
)

enum class Severity { INFO, WARN, ERROR }

data class Flag(val code: String, val message: String, val severity: Severity = Severity.WARN,
                val field: String? = null, val suggestion: String? = null,
                /** More suggestions, shown as chips (e.g. top-3 dictionary names). */
                val alts: List<String> = emptyList())

enum class Role(val code: String) {
    PESHMERGA("s"), WIFE("w"), CHILD("c");
    companion object { fun of(c: String?) = entries.firstOrNull { it.code == c } }
}

/** One person after merging front + back and applying the user's edits. */
data class Person(
    val nid: String,
    var birth: String = "",
    var sex: String = "",
    var expiry: String = "",
    var issue: String = "",
    var issueFlag: String = "",
    var fam: String = "",
    var famRead: String = "",          // family number exactly as read (before vote/correction)
    var mrzName: String = "",
    var name: String = "",
    var father: String = "",
    var grand: String = "",
    var mother: String = "",
    var motherFather: String = "",
    var nameEngine: String = "",
    var role: Role = Role.CHILD,
    var hasBack: Boolean = false,
    var hasFront: Boolean = false,
    var frontNid: String? = null,
    var backPage: Int = -1, var backBox: Box? = null, var mrzBox: Box? = null,
    var frontPage: Int = -1, var frontBox: Box? = null, var nameBox: Box? = null,
    var mrzOk: Boolean = true,
    var docNo: String = "",
    var birthTxt: String = "",
    var expiryTxt: String = "",
    var frontDocNo: String = "",
    /** Name check per field: name/father/grand/mother → '✔' | '⚠' | '✘'. */
    val nameStatus: MutableMap<String, Char> = mutableMapOf(),
    /** Check per child field: nid/birth/issue/expiry → '✔' | '⚠' | '✘'. */
    val fieldStatus: MutableMap<String, Char> = mutableMapOf(),
    /** False for children not counted for the allowance (boys born before 2009, beyond the 4th child). */
    var counted: Boolean = true,
    var notCountedReason: String = "",
    /** Names as OCR read them, when the roster / family rules replaced them. */
    var ocrName: String = "",
    val flags: MutableList<Flag> = mutableListOf(),
    val edited: MutableSet<String> = mutableSetOf(),
) {
    val age: Int? get() = Dates.ageOn(birth)
    val needsReview get() = flags.any { it.severity != Severity.INFO }
    val firstName get() = name.trim().split(' ').firstOrNull().orEmpty()
}

data class Family(
    val key: String,                  // family number or "?<nid>"
    val members: MutableList<Person>,
    var marriageDate: String = "",
    var contractNo: String = "",
    var upn: String = "",
    var mobile: String = "",
    var newlyMarried: Boolean = false,
    val flags: MutableList<Flag> = mutableListOf(),
    /** The peshmerga's row in the imported list (name, UPN, NID, group …), when matched. */
    var info: com.fawj3.cardreader.export.UpnInfo? = null,
    /** True when the roster entry was picked by the user (no card NID matched). */
    var infoPicked: Boolean = false,
) {
    /** Shown name of the family: the peshmerga's name from the list, else the name read from the card. */
    val title: String get() = info?.name?.takeIf { it.isNotBlank() }
        ?: peshmerga?.let { listOf(it.name, it.father, it.grand).filter { s -> s.isNotBlank() }.joinToString(" ") }.orEmpty()
    val peshmerga get() = members.firstOrNull { it.role == Role.PESHMERGA }
    val wife get() = members.firstOrNull { it.role == Role.WIFE }
    val children get() = members.filter { it.role == Role.CHILD }
    val needsReview get() = flags.any { it.severity != Severity.INFO } || members.any { it.needsReview }
}
