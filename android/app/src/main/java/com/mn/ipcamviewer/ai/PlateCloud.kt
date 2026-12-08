package com.mn.ipcamviewer.ai

import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

/**
 * Optional online recognition through Plate Recognizer (platerecognizer.com, the user's own API token):
 * plate text plus, when the user's plan includes it, the vehicle's make, model and colour.
 */
object PlateCloud {
    data class Result(val plate: String, val score: Float, val make: String, val model: String, val color: String, val type: String)

    fun recognize(token: String, jpeg: ByteArray, region: String = ""): Result? {
        val boundary = "----ipcam" + UUID.randomUUID().toString().replace("-", "")
        val body = ByteArrayOutputStream().apply {
            fun field(name: String, value: String) =
                write("--$boundary\r\nContent-Disposition: form-data; name=\"$name\"\r\n\r\n$value\r\n".toByteArray())
            field("mmc", "true")
            if (region.isNotEmpty()) field("regions", region)
            write("--$boundary\r\nContent-Disposition: form-data; name=\"upload\"; filename=\"car.jpg\"\r\nContent-Type: image/jpeg\r\n\r\n".toByteArray())
            write(jpeg)
            write("\r\n--$boundary--\r\n".toByteArray())
        }.toByteArray()
        val con = URL(URL).openConnection() as HttpURLConnection
        try {
            con.requestMethod = "POST"
            con.connectTimeout = 10_000
            con.readTimeout = 20_000
            con.doOutput = true
            con.setRequestProperty("Authorization", "Token $token")
            con.setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
            con.outputStream.use { it.write(body) }
            val code = con.responseCode
            val text = (if (code in 200..299) con.inputStream else con.errorStream)?.bufferedReader()?.readText() ?: ""
            if (code !in 200..299) throw java.io.IOException("Plate Recognizer HTTP $code ${text.take(120)}")
            return parse(text)
        } finally {
            con.disconnect()
        }
    }

    /** Parses the plate-reader JSON answer; takes the plate with the best score. */
    fun parse(json: String): Result? {
        val results = JSONObject(json).optJSONArray("results") ?: return null
        var best: JSONObject? = null
        for (i in 0 until results.length()) {
            val r = results.getJSONObject(i)
            if (best == null || r.optDouble("score") > best.optDouble("score")) best = r
        }
        val r = best ?: return null
        val mm = r.optJSONArray("model_make")?.optJSONObject(0)
        val color = r.optJSONArray("color")?.optJSONObject(0)
        return Result(
            plate = r.optString("plate").uppercase(),
            score = r.optDouble("score", 0.0).toFloat(),
            make = mm?.optString("make").orEmpty(),
            model = mm?.optString("model").orEmpty(),
            color = color?.optString("color").orEmpty(),
            type = r.optJSONObject("vehicle")?.optString("type").orEmpty(),
        )
    }

    private const val URL = "https://api.platerecognizer.com/v1/plate-reader/"
}
