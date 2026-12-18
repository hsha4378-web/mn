package com.fawj3.cardreader.ocr

import android.graphics.Bitmap
import android.util.Base64
import com.fawj3.cardreader.core.FrontNames
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * Google Gemini (user's own free API key) for reading the Arabic/Kurdish names.
 * Privacy: only the crop of the name lines is sent (never the photo, NID, MRZ or back),
 * downscaled to ≤ 1000 px.
 */
class Gemini(private val key: String, private val model: String) {
    class RateLimited(val retryAfterSec: Int) : Exception("429")
    class ApiError(val code: Int, msg: String) : Exception(msg)

    private val prompt = """
        Each image is the name block of an Iraqi national ID card (Arabic / Kurdish Sorani script), labelled IMAGE 1, IMAGE 2 …
        For every image return an object {"i": <image number>, "name", "father", "grandfather", "mother", "mother_father", "sex", "confidence": {"name":0-1,"father":0-1,"grandfather":0-1,"mother":0-1}}.
        Lines are labelled الاسم/ناو (name), الأب/باوک (father), الجد/بابیر (grandfather – the first one), الأم/دایک (mother), الجد/بابیر (mother's father – the second one), الجنس (sex: "M" for ذكر, "F" for انثى, "" if not visible).
        Copy the names exactly as printed. Keep Kurdish letters (ە ێ ۆ ڵ ڕ ڤ گ چ پ ژ ک ی) as printed. Do not translate or transliterate. Do not include the labels. Use "" when unreadable.
        Return only a JSON array.
    """.trimIndent()

    fun jpegB64(b: Bitmap): String {
        val s = minOf(1f, 1000f / maxOf(b.width, b.height))
        val sc = if (s < 1f) Bitmap.createScaledBitmap(b, (b.width * s).toInt(), (b.height * s).toInt(), true) else b
        val bos = ByteArrayOutputStream(); sc.compress(Bitmap.CompressFormat.JPEG, 88, bos)
        if (sc !== b) sc.recycle()
        return Base64.encodeToString(bos.toByteArray(), Base64.NO_WRAP)
    }

    /** Reads several crops in one request (legacy, crops of v1 fronts). Returns names in the same order. */
    fun read(crops: List<Bitmap>): List<FrontNames?> {
        val parts = JSONArray().put(JSONObject().put("text", prompt))
        crops.forEachIndexed { i, b ->
            parts.put(JSONObject().put("text", "IMAGE ${i + 1}"))
            parts.put(JSONObject().put("inline_data", JSONObject().put("mime_type", "image/jpeg").put("data", jpegB64(b))))
        }
        return parse(call(parts), crops.size)
    }

    /** What the app already knows about the card, put in the prompt so the model chooses instead of guessing. */
    data class CardContext(
        val mrzName: String = "",
        val sex: String = "",
        val birthYear: String = "",
        val peshmerga: String = "",
        val expectedFather: String = "",
        val expectedGrandfather: String = "",
        val candidates: Map<String, List<String>> = emptyMap(),   // field → top names
    )

    class CardAnswer(val names: FrontNames, val confidence: Map<String, Double>, val unreadable: Set<String>)

    private fun contextText(c: CardContext): String = buildString {
        if (c.mrzName.isNotEmpty()) append("- The Latin MRZ first name of this card is ${c.mrzName} (Iraqi MRZ spelling: X marks a long vowel or ح, KH = ک, SH = ش, OV = ۆ).\n")
        if (c.sex.isNotEmpty()) append("- Sex: ${if (c.sex == "M") "male" else "female"}.\n")
        if (c.birthYear.isNotEmpty()) append("- Born in ${c.birthYear}.\n")
        if (c.peshmerga.isNotEmpty()) append("- The card belongs to the family of the peshmerga «${c.peshmerga}».\n")
        if (c.expectedFather.isNotEmpty()) append("- The father should be «${c.expectedFather}»" + (if (c.expectedGrandfather.isNotEmpty()) " and the grandfather «${c.expectedGrandfather}»" else "") + ".\n")
        for ((f, l) in c.candidates) if (l.isNotEmpty()) append("- Likely spellings for ${f.uppercase()}: ${l.joinToString("، ")}\n")
    }

    /**
     * One card front: the image holds ONLY the name-value crops stacked vertically, tagged
     * [NAME] [FATHER] [GRANDFATHER] [MOTHER] [MOTHER_FATHER]. No photo, number or MRZ is sent.
     */
    fun readCard(stacked: Bitmap, ctx: CardContext): CardAnswer {
        val text = """
            The image shows name fields cut from one Iraqi national ID card (Arabic / Kurdish Sorani script), one under the other, each under a red tag: [NAME], [FATHER], [GRANDFATHER], [MOTHER], [MOTHER_FATHER].
            Copy each value exactly as printed. Keep Kurdish letters ە ێ ۆ ڵ ڕ ڤ گ چ پ ژ ک ی as printed. Do not translate or transliterate. Do not include label words.
            Known context:
            ${contextText(ctx)}
            If unsure, choose a name from the likely spellings ONLY when it matches the image. If a field cannot be read, return "" and list it in "unreadable".
            Return strict JSON: {"name":"","father":"","grandfather":"","mother":"","mother_father":"","confidence":{"name":0-1,"father":0-1,"grandfather":0-1,"mother":0-1,"mother_father":0-1},"unreadable":[]}
        """.trimIndent()
        val parts = JSONArray().put(JSONObject().put("text", text))
            .put(JSONObject().put("inline_data", JSONObject().put("mime_type", "image/jpeg").put("data", jpegB64(stacked))))
        return parseCard(call(parts))
    }

    /** Retry of one field with a larger crop. Returns the value or "" when unreadable. */
    fun readField(crop: Bitmap, field: String, ctx: CardContext): String {
        val text = """
            The image is the ${field.uppercase()} value cut from an Iraqi national ID card (Arabic / Kurdish Sorani script).
            Copy it exactly as printed; keep Kurdish letters; no labels; no translation.
            Known context:
            ${contextText(ctx.copy(candidates = ctx.candidates.filterKeys { it == field }))}
            Return strict JSON: {"value":"","confidence":0-1}
        """.trimIndent()
        val parts = JSONArray().put(JSONObject().put("text", text))
            .put(JSONObject().put("inline_data", JSONObject().put("mime_type", "image/jpeg").put("data", jpegB64(crop))))
        val t = call(parts).trim().removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
        return runCatching { JSONObject(t).optString("value") }.getOrDefault("")
    }

    private fun call(parts: JSONArray): String {
        val body = JSONObject()
            .put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", parts)))
            .put("generationConfig", JSONObject().put("responseMimeType", "application/json").put("temperature", 0))
        val url = URL("https://generativelanguage.googleapis.com/v1beta/models/${model}:generateContent")
        val c = url.openConnection() as HttpURLConnection
        try {
            c.requestMethod = "POST"; c.doOutput = true; c.connectTimeout = 20000; c.readTimeout = 90000
            c.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            c.setRequestProperty("x-goog-api-key", key)
            c.outputStream.use { it.write(body.toString().toByteArray()) }
            val code = c.responseCode
            if (code == 429 || code == 503) throw RateLimited(c.getHeaderField("Retry-After")?.toIntOrNull() ?: 30)
            if (code !in 200..299) {
                val err = c.errorStream?.bufferedReader()?.readText().orEmpty()
                val msg = runCatching { JSONObject(err).getJSONObject("error").getString("message") }.getOrDefault(err.take(200))
                throw ApiError(code, msg)
            }
            val resp = JSONObject(c.inputStream.bufferedReader().readText())
            return resp.getJSONArray("candidates").getJSONObject(0).getJSONObject("content").getJSONArray("parts")
                .let { p -> (0 until p.length()).joinToString("") { p.getJSONObject(it).optString("text") } }
        } finally { c.disconnect() }
    }

    companion object {
        fun parseCard(text: String): CardAnswer {
            val t = text.trim().removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
            val o = if (t.startsWith("[")) JSONArray(t).getJSONObject(0) else JSONObject(t)
            val conf = o.optJSONObject("confidence")
            val cm = conf?.keys()?.asSequence()?.associateWith { conf.optDouble(it, 0.5) } ?: emptyMap()
            val un = o.optJSONArray("unreadable")?.let { a -> (0 until a.length()).map { a.optString(it) }.toSet() } ?: emptySet()
            val n = FrontNames(o.optString("name"), o.optString("father"), o.optString("grandfather"), o.optString("mother"),
                o.optString("mother_father"), null, "gemini", if (cm.isEmpty()) 0.5 else cm.values.average())
            return CardAnswer(n, cm, un)
        }

        fun parse(text: String, n: Int): List<FrontNames?> {
            val t = text.trim().removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
            val arr = if (t.startsWith("{")) JSONArray().put(JSONObject(t)) else JSONArray(t)
            val out = arrayOfNulls<FrontNames>(n)
            for (k in 0 until arr.length()) {
                val o = arr.getJSONObject(k)
                val i = o.optInt("i", k + 1) - 1
                if (i !in 0 until n) continue
                val conf = o.optJSONObject("confidence")
                val c = conf?.let { listOf("name", "father", "grandfather", "mother").map { f -> it.optDouble(f, 0.5) }.average() } ?: 0.5
                out[i] = FrontNames(o.optString("name"), o.optString("father"), o.optString("grandfather"), o.optString("mother"),
                    o.optString("mother_father"), o.optString("sex").takeIf { it == "M" || it == "F" }, "gemini", c)
            }
            return out.toList()
        }
    }
}
