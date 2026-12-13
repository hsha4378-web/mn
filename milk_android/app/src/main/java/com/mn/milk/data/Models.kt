package com.mn.milk.data

enum class Session { AM, PM }
enum class EntryMode { COW, ALL }
enum class RangeType { DAY, WEEK, MONTH }
enum class ThemeMode { SYSTEM, LIGHT, DARK }

inline fun <reified T : Enum<T>> enumOr(s: String?, d: T): T = runCatching { enumValueOf<T>(s!!) }.getOrDefault(d)

enum class CowStatus(val label: String) { MILKING("دۆشراو"), DRY("وشک"), HEIFER("نەزاو"), CALF("گوێرەکە") }

data class Cow(
    val id: Long,
    val name: String,
    val active: Boolean = true,
    val tag: String = "",
    val birth: String = "",
    val mother: String = "",
    val status: CowStatus = CowStatus.MILKING,
    val photo: String = "",
    val note: String = "",
    /** Calvings before the app was used; added to the recorded ones. */
    val calvings0: Int = 0,
)

enum class HealthType(val label: String) { SICK("نەخۆشی"), VACCINE("ڤاکسین"), CHECK("پشکنین / چارەسەر") }

data class Health(
    val id: Long = 0,
    val cowId: Long,
    val date: String,
    val type: HealthType,
    val title: String,
    val medicine: String = "",
    val cost: Double = 0.0,
    val vet: String = "",
    val withdrawUntil: String = "",
    val nextDue: String = "",
    val healed: Boolean = false,
    val note: String = "",
)

enum class BreedType(val label: String) { INSEM("تۆوکردن"), CALVING("زان"), DRY("وشککردنەوە") }

enum class InsemResult(val label: String) { PENDING("چاوەڕێی پشکنین"), PREGNANT("سکپڕ (دڵنیاکراوە)"), FAILED("سەرنەکەوتوو") }

data class Breeding(
    val id: Long = 0, val cowId: Long, val date: String, val type: BreedType, val note: String = "",
    val result: InsemResult = InsemResult.PENDING,
)

/** Average cattle gestation. */
const val GESTATION_DAYS = 283L

enum class ExpenseCat(val label: String) {
    FEED("ئالیک"), HAY("کا"), COW("کڕینی مانگا"), VET("دەرمان و دکتۆر"),
    SUPPLY("پێداویستی"), LABOR("کرێی کار"), OTHER("تر"),
}

data class Expense(
    val id: Long = 0,
    val date: String,
    val cat: ExpenseCat,
    val amount: Double,
    val qty: Double = 0.0,
    val unit: String = "",
    val note: String = "",
    val photo: String = "",
)

data class StockItem(val id: Long = 0, val name: String, val unit: String = "کیلۆ", val cat: ExpenseCat = ExpenseCat.FEED)

enum class MoveKind { BUY, ADJUST }

/** BUY: bought [qty] for [cost]. ADJUST: stock-take correction (qty may be negative, no cost). */
data class StockMove(
    val id: Long = 0, val itemId: Long, val date: String, val qty: Double, val cost: Double = 0.0,
    val kind: MoveKind = MoveKind.BUY, val note: String = "",
)

/** Milk taken out of the milk stock without a sale: home use, spoiled, given away. */
data class MilkAdj(val id: Long = 0, val date: String, val liters: Double, val note: String = "")

data class Sale(
    val id: Long = 0,
    val date: String,
    val buyer: String,
    val liters: Double,
    val price: Double,
    val paid: Double,
    val note: String = "",
) {
    val amount get() = liters * price
    val debt get() = (amount - paid).coerceAtLeast(0.0)
}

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
    val feed: Map<Long, Double> = emptyMap(),
) {
    fun total(s: Session) = if (s == Session.AM) am.values.sum() + amAll else pm.values.sum() + pmAll
    val total get() = total(Session.AM) + total(Session.PM)
    val bulk get() = amAll + pmAll
    val photos get() = media.count { it.isPhoto }
    val audios get() = media.count { !it.isPhoto }
    fun cow(id: Long): Double? = if (id in am || id in pm) (am[id] ?: 0.0) + (pm[id] ?: 0.0) else null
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

/** Money input: digits only, grouping commas ignored. */
fun parseMoney(s: String): Double = parseLiters(s.filter { it != ',' && it != '،' && it != ' ' })
