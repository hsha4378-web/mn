package com.fawj3.cardreader.core

/** What the user changed on a person. Applied on top of every re-assembly, so edits survive new pages. */
data class PersonEdit(
    val nid: String,
    val fields: Map<String, String> = emptyMap(),   // name, father, grand, mother, motherFather, birth, sex, issue, expiry
    val role: String? = null,
    val fam: String? = null,                         // move to another family
    val deleted: Boolean = false,
    val mergedInto: String? = null,
)

data class FamilyEdit(
    val key: String,
    val marriageDate: String = "",
    val contractNo: String = "",
    val upn: String = "",
    val mobile: String = "",
    val newlyMarried: Boolean = false,
    /** Roster entry picked by the user when no card NID of the family is on the roster. */
    val rosterNid: String = "",
)

/** Digits only from a contract number such as `351/م.ن/2008` → `351`. */
fun contractDigits(s: String): String =
    Regex("\\d+").find(CardText.asciiDigits(s))?.value ?: ""
