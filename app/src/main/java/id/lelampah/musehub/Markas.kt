package id.lelampah.musehub

import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.net.HttpURLConnection
import java.net.URL

/**
 * Klien Grup Markas: kirim topik ke room Markas Lelampah dan baca balasan
 * Rumi, Boone, dan Muse saja (3 anggota) — tanpa API key.
 *
 * Keamanan: PIN diisi pengguna di HP, hanya dipakai sekali untuk login ke
 * server Markas resmi, dan TIDAK disimpan. Yang disimpan lokal terenkripsi
 * hanya token sesi Markas. Tidak ada PIN/token yang di-hardcode.
 */
class Markas(private val baseUrl: String = "https://markas.lelampah.my.id") {

    data class Msg(val id: Long, val memberId: String, val body: String)

    @Volatile private var connection: HttpURLConnection? = null

    fun cancel() {
        try { connection?.disconnect() } catch (_: Exception) {}
    }

    private fun post(path: String, body: JSONObject, token: String? = null): JSONObject {
        val conn = (URL(baseUrl + path).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 20000
            readTimeout = 30000
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("User-Agent", "MuseHub-Android")
            if (!token.isNullOrBlank()) setRequestProperty("Authorization", "Bearer $token")
        }
        connection = conn
        try {
            conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader()?.use(BufferedReader::readText) ?: ""
            val json = try { JSONObject(text) } catch (_: Exception) { JSONObject() }
            if (code !in 200..299) {
                throw RuntimeException(
                    json.optString("error").ifBlank { "Markas menolak (HTTP $code)" }
                )
            }
            return json
        } finally {
            connection = null
            conn.disconnect()
        }
    }

    /** Login PIN pemilik (member "chen" / Maspe). PIN tidak disimpan di mana pun. */
    fun login(pin: String): String {
        val json = post(
            "/api/login",
            JSONObject().put("member_id", "chen").put("pin", pin)
        )
        val token = json.optString("token")
        if (token.isBlank()) throw RuntimeException("Login Markas gagal: token kosong")
        return token
    }

    /** Pesan room terakhir, untuk menampilkan konteks balasan tim. */
    fun recentMessages(token: String, limit: Int = 15): List<Msg> {
        val json = post("/api/board", JSONObject(), token)
        val arr: JSONArray = json.optJSONArray("messages") ?: JSONArray()
        val all = (0 until arr.length()).map { parseMsg(arr.getJSONObject(it)) }
        return all.takeLast(limit)
    }

    /** Kirim topik ke room, menyebut semua agen. Mengembalikan id pesan. */
    fun sendTopic(
        token: String, topic: String,
        attachmentKind: String? = null, attachmentMime: String? = null,
        attachmentName: String? = null, attachmentBase64: String? = null
    ): Long {
        val text = "@rumi @boone @muse [Grup MuseHub] $topic\n" +
            "Saling balas otomatis berurutan di room ini: Rumi mulai, lalu sebut " +
            "@boone; Boone lanjutkan membaca balasan Rumi, lalu sebut @muse; " +
            "Muse review dan ringkas hasil final. Tanpa menunggu perintah lagi."
        val payload = JSONObject().put("body", text.take(2000))
        if (attachmentKind != null && !attachmentBase64.isNullOrBlank()) {
            payload.put("attachment", JSONObject()
                .put("kind", attachmentKind)
                .put("mime", attachmentMime ?: "")
                .put("name", attachmentName ?: attachmentKind)
                .put("data", attachmentBase64))
        }
        val json = post("/api/message", payload, token)
        return json.optLong("id")
    }

    /** Pesan room baru sejak id tertentu. */
    fun poll(token: String, sinceId: Long): List<Msg> {
        val json = post("/api/poll", JSONObject().put("since", sinceId), token)
        val arr: JSONArray = json.optJSONArray("messages") ?: JSONArray()
        return (0 until arr.length()).map { parseMsg(arr.getJSONObject(it)) }
    }

    private fun parseMsg(o: JSONObject): Msg = Msg(
        id = o.optLong("id"),
        memberId = o.optString("member_id"),
        body = o.optString("body")
    )

    companion object {
        fun displayName(memberId: String): String = when (memberId) {
            "chen" -> "Anda"
            "rumi" -> "Rumi"
            "boone" -> "Boone"
            "muse" -> "Muse"
            else -> memberId.replaceFirstChar { it.uppercase() }
        }
    }
}
