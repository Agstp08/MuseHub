package id.lelampah.musehub

import android.content.Context
import androidx.room.*

@Entity(tableName = "accounts")
data class Account(@PrimaryKey(autoGenerate = true) val id: Long = 0, val name: String)

@Entity(tableName = "personas")
data class Persona(@PrimaryKey val name: String, val prompt: String)

@Entity(tableName = "history")
data class HistoryItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val body: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Dao
interface MuseDao {
    @Query("SELECT * FROM accounts ORDER BY id") fun accounts(): List<Account>
    @Insert fun insertAccount(a: Account): Long
    @Update fun updateAccount(a: Account)
    @Delete fun deleteAccount(a: Account)
    @Query("SELECT * FROM personas ORDER BY name") fun personas(): List<Persona>
    @Insert(onConflict = OnConflictStrategy.REPLACE) fun upsertPersona(p: Persona)
    @Query("SELECT * FROM history ORDER BY createdAt DESC") fun history(): List<HistoryItem>
    @Insert fun insertHistory(h: HistoryItem): Long
    @Query("DELETE FROM history") fun clearHistory()
}

@Database(entities = [Account::class, Persona::class, HistoryItem::class], version = 1, exportSchema = false)
abstract class MuseDb : RoomDatabase() {
    abstract fun dao(): MuseDao
    companion object {
        @Volatile private var instance: MuseDb? = null
        fun get(ctx: Context): MuseDb = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(ctx.applicationContext, MuseDb::class.java, "musehub.db")
                .allowMainThreadQueries().build().also { instance = it }
        }
    }
}

val DEFAULT_PERSONAS = listOf(
    Persona("Rumi", "Kamu Rumi. Riset tren, fakta unik, beri 3 opsi hook 3 detik dan kerangka skrip. Bahasa Indonesia, ringkas, berbasis fakta."),
    Persona("Boone", "Kamu Boone. Ubah bahan Rumi jadi naskah siap produksi, arahan visual dan audio, serta caption. Bahasa Indonesia."),
    Persona("Muse", "Kamu Muse. Review QC: anti-duplikat, kejelasan hook, kesesuaian platform. Ringkas paket final siap pakai. Bahasa Indonesia.")
)
