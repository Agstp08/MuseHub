package id.lelampah.musehub

import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

/**
 * Klien API resmi saja: OpenAI-compatible Chat Completions atau Gemini REST.
 * API key diisi pengguna sendiri, disimpan terenkripsi lokal, tidak pernah di-hardcode.
 */
class Api(
    private val provider: String, // "openai" atau "gemini"
    private val baseUrl: String,
    private val model: String,
    private val apiKey: String
) {
    @Volatile var cancelled = false
    @Volatile private var connection: HttpURLConnection? = null

    fun cancel() {
        cancelled = true
        try { connection?.disconnect() } catch (_: Exception) {}
    }

    fun chat(systemPrompt: String, userPrompt: String): String {
        if (cancelled) throw InterruptedException("Dibatalkan")
        return if (provider == "gemini") chatGemini(systemPrompt, userPrompt)
        else chatOpenAi(systemPrompt, userPrompt)
    }

    private fun post(url: String, headers: Map<String, String>, body: JSONObject): JSONObject {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 30_000
            readTimeout = 120_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            headers.forEach { (k, v) -> setRequestProperty(k, v) }
        }
        connection = conn
        try {
            conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
            if (cancelled) throw InterruptedException("Dibatalkan")
            if (code !in 200..299) throw RuntimeException("HTTP $code: ${text.take(300)}")
            return JSONObject(text)
        } finally {
            connection = null
            conn.disconnect()
        }
    }

    private fun chatOpenAi(systemPrompt: String, userPrompt: String): String {
        val base = baseUrl.trim().trimEnd('/').ifBlank { "https://api.openai.com/v1" }
        val body = JSONObject().apply {
            put("model", model)
            put("messages", JSONArray().apply {
                put(JSONObject().apply { put("role", "system"); put("content", systemPrompt) })
                put(JSONObject().apply { put("role", "user"); put("content", userPrompt) })
            })
        }
        val json = post("$base/chat/completions", mapOf("Authorization" to "Bearer $apiKey"), body)
        return json.getJSONArray("choices").getJSONObject(0)
            .getJSONObject("message").getString("content").trim()
    }

    private fun chatGemini(systemPrompt: String, userPrompt: String): String {
        val base = baseUrl.trim().trimEnd('/')
            .ifBlank { "https://generativelanguage.googleapis.com/v1beta" }
        val body = JSONObject().apply {
            put("systemInstruction", JSONObject().apply {
                put("parts", JSONArray().put(JSONObject().apply { put("text", systemPrompt) }))
            })
            put("contents", JSONArray().put(JSONObject().apply {
                put("role", "user")
                put("parts", JSONArray().put(JSONObject().apply { put("text", userPrompt) }))
            }))
        }
        val json = post(
            "$base/models/$model:generateContent",
            mapOf("x-goog-api-key" to apiKey), body
        )
        val parts = json.getJSONArray("candidates").getJSONObject(0)
            .getJSONObject("content").getJSONArray("parts")
        val sb = StringBuilder()
        for (i in 0 until parts.length()) sb.append(parts.getJSONObject(i).optString("text"))
        return sb.toString().trim()
    }
}
