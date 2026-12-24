package id.lelampah.musehub

import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

object Api {
    /** provider: "openai" (OpenAI-compatible) atau "gemini" (Gemini REST). API key milik pengguna, tidak di-hardcode. */
    fun chat(provider: String, baseUrl: String, model: String, apiKey: String, system: String, user: String): String {
        return if (provider == "gemini") gemini(baseUrl, model, apiKey, system, user)
        else openAi(baseUrl, model, apiKey, system, user)
    }

    private fun openAi(baseUrl: String, model: String, apiKey: String, system: String, user: String): String {
        val url = baseUrl.trimEnd('/') + "/chat/completions"
        val body = JSONObject()
            .put("model", model)
            .put("messages", JSONArray()
                .put(JSONObject().put("role", "system").put("content", system))
                .put(JSONObject().put("role", "user").put("content", user)))
        val json = post(url, body.toString(), mapOf("Authorization" to "Bearer $apiKey"))
        return JSONObject(json).getJSONArray("choices").getJSONObject(0)
            .getJSONObject("message").getString("content")
    }

    private fun gemini(baseUrl: String, model: String, apiKey: String, system: String, user: String): String {
        val root = baseUrl.ifBlank { "https://generativelanguage.googleapis.com/v1beta" }.trimEnd('/')
        val url = "$root/models/$model:generateContent"
        val body = JSONObject()
            .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", system))))
            .put("contents", JSONArray().put(JSONObject().put("role", "user")
                .put("parts", JSONArray().put(JSONObject().put("text", user)))))
        val json = post(url, body.toString(), mapOf("x-goog-api-key" to apiKey))
        return JSONObject(json).getJSONArray("candidates").getJSONObject(0)
            .getJSONObject("content").getJSONArray("parts").getJSONObject(0).getString("text")
    }

    private fun post(url: String, body: String, headers: Map<String, String>): String {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.requestMethod = "POST"
        conn.connectTimeout = 30_000
        conn.readTimeout = 120_000
        conn.doOutput = true
        conn.setRequestProperty("Content-Type", "application/json")
        headers.forEach { (k, v) -> conn.setRequestProperty(k, v) }
        conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val text = BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).readText()
        if (code !in 200..299) throw RuntimeException("HTTP $code: ${text.take(300)}")
        return text
    }
}
