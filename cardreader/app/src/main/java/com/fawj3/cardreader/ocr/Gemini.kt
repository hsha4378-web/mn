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

    /** Reads several crops in one request (saves the free quota). Returns names in the same order. */
    fun read(crops: List<Bitmap>): List<FrontNames?> {
        val parts = JSONArray().put(JSONObject().put("text", prompt))
        crops.forEachIndexed { i, b ->
            parts.put(JSONObject().put("text", "IMAGE ${i + 1}"))
            parts.put(JSONObject().put("inline_data", JSONObject().put("mime_type", "image/jpeg").put("data", jpegB64(b))))
        }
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
            val text = resp.getJSONArray("candidates").getJSONObject(0).getJSONObject("content").getJSONArray("parts")
                .let { p -> (0 until p.length()).joinToString("") { p.getJSONObject(it).optString("text") } }
            return parse(text, crops.size)
        } finally { c.disconnect() }
    }

    companion object {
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
