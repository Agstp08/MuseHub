package id.lelampah.musehub

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

data class Account(val id: Long, val name: String)
data class HistoryItem(val id: Long, val createdAt: Long, val mode: String, val prompt: String, val result: String)

/** SQLite lokal: akun, system prompt persona, riwayat grup. Tanpa cookie, tanpa API key. */
class Db(context: Context) : SQLiteOpenHelper(context, "musehub.db", null, 1) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE accounts(id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL)")
        db.execSQL("CREATE TABLE personas(name TEXT PRIMARY KEY, prompt TEXT NOT NULL)")
        db.execSQL(
            "CREATE TABLE history(id INTEGER PRIMARY KEY AUTOINCREMENT, created_at INTEGER NOT NULL," +
                " mode TEXT NOT NULL, prompt TEXT NOT NULL, result TEXT NOT NULL)"
        )
        listOf("Rumi", "Boone", "Muse").forEach {
            db.insert("accounts", null, ContentValues().apply { put("name", it) })
        }
        DEFAULT_PERSONAS.forEach { (name, prompt) ->
            db.insert("personas", null, ContentValues().apply { put("name", name); put("prompt", prompt) })
        }
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    fun accounts(): List<Account> {
        val out = mutableListOf<Account>()
        readableDatabase.query("accounts", arrayOf("id", "name"), null, null, null, null, "id").use { c ->
            while (c.moveToNext()) out += Account(c.getLong(0), c.getString(1))
        }
        return out
    }

    fun addAccount(name: String): Long =
        writableDatabase.insert("accounts", null, ContentValues().apply { put("name", name) })

    fun renameAccount(id: Long, name: String) {
        writableDatabase.update("accounts", ContentValues().apply { put("name", name) }, "id=?", arrayOf(id.toString()))
    }

    fun deleteAccount(id: Long) {
        writableDatabase.delete("accounts", "id=?", arrayOf(id.toString()))
    }

    fun personas(): LinkedHashMap<String, String> {
        val out = LinkedHashMap<String, String>()
        readableDatabase.query("personas", arrayOf("name", "prompt"), null, null, null, null, null).use { c ->
            while (c.moveToNext()) out[c.getString(0)] = c.getString(1)
        }
        // Urutan tetap Rumi -> Boone -> Muse
        val ordered = LinkedHashMap<String, String>()
        DEFAULT_PERSONAS.keys.forEach { k -> out[k]?.let { ordered[k] = it } }
        out.forEach { (k, v) -> if (!ordered.containsKey(k)) ordered[k] = v }
        return ordered
    }

    fun savePersona(name: String, prompt: String) {
        writableDatabase.insertWithOnConflict(
            "personas", null,
            ContentValues().apply { put("name", name); put("prompt", prompt) },
            SQLiteDatabase.CONFLICT_REPLACE
        )
    }

    fun deletePersona(name: String) {
        writableDatabase.delete("personas", "name=?", arrayOf(name))
    }

    fun renamePersona(oldName: String, newName: String, prompt: String) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete("personas", "name=?", arrayOf(oldName))
            db.insertWithOnConflict(
                "personas", null,
                ContentValues().apply { put("name", newName); put("prompt", prompt) },
                SQLiteDatabase.CONFLICT_REPLACE
            )
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun addHistory(mode: String, prompt: String, result: String) {
        writableDatabase.insert("history", null, ContentValues().apply {
            put("created_at", System.currentTimeMillis()); put("mode", mode)
            put("prompt", prompt); put("result", result)
        })
    }

    fun history(): List<HistoryItem> {
        val out = mutableListOf<HistoryItem>()
        readableDatabase.query(
            "history", arrayOf("id", "created_at", "mode", "prompt", "result"),
            null, null, null, null, "id DESC"
        ).use { c ->
            while (c.moveToNext()) out += HistoryItem(c.getLong(0), c.getLong(1), c.getString(2), c.getString(3), c.getString(4))
        }
        return out
    }

    fun replaceAll(accounts: List<String>, personas: Map<String, String>, history: List<HistoryItem>) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete("accounts", null, null)
            db.delete("personas", null, null)
            db.delete("history", null, null)
            accounts.forEach { db.insert("accounts", null, ContentValues().apply { put("name", it) }) }
            personas.forEach { (n, p) ->
                db.insert("personas", null, ContentValues().apply { put("name", n); put("prompt", p) })
            }
            history.forEach { h ->
                db.insert("history", null, ContentValues().apply {
                    put("created_at", h.createdAt); put("mode", h.mode)
                    put("prompt", h.prompt); put("result", h.result)
                })
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    companion object {
        val DEFAULT_PERSONAS: LinkedHashMap<String, String> = linkedMapOf(
            "Rumi" to "Kamu Rumi, periset. Beri riset tren dan fakta unik yang akurat, lalu 3 opsi hook 3 detik dan kerangka skrip singkat. Bahasa Indonesia, jujur soal batas data, jangan mengarang angka.",
            "Boone" to "Kamu Boone, produser visual. Ubah bahan dari Rumi menjadi naskah siap produksi: arahan visual dan audio per adegan bergerak, teks layar, dan caption. Bahasa Indonesia.",
            "Muse" to "Kamu Muse, reviewer QC. Periksa anti-duplikat, kejelasan hook, dan kesesuaian platform. Perbaiki yang lemah, lalu ringkas paket final siap posting. Bahasa Indonesia."
        )
    }
}
