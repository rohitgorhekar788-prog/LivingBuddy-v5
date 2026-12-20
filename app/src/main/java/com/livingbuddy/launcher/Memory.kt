package com.livingbuddy.launcher

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase

@Entity(tableName = "memory")
data class MemoryItem(@PrimaryKey val mkey: String, val mvalue: String)

@Entity(tableName = "chat")
data class ChatMsg(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val buddyId: String,
    val role: String,
    val text: String,
    val ts: Long,
)

@Dao
interface MemoryDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(item: MemoryItem)

    @Query("SELECT mvalue FROM memory WHERE mkey = :k")
    suspend fun get(k: String): String?

    @Query("DELETE FROM memory")
    suspend fun clearMemory()

    @Insert
    suspend fun addChat(m: ChatMsg)

    @Query("SELECT * FROM chat WHERE buddyId = :b ORDER BY ts DESC LIMIT :n")
    suspend fun recent(b: String, n: Int): List<ChatMsg>

    @Query("DELETE FROM chat")
    suspend fun clearChats()

    @Query("DELETE FROM chat WHERE id NOT IN (SELECT id FROM chat ORDER BY ts DESC LIMIT :keep)")
    suspend fun trim(keep: Int)
}

@Database(entities = [MemoryItem::class, ChatMsg::class], version = 1, exportSchema = false)
abstract class BuddyDb : RoomDatabase() {
    abstract fun dao(): MemoryDao

    companion object {
        @Volatile private var inst: BuddyDb? = null
        fun get(ctx: Context): BuddyDb = inst ?: synchronized(this) {
            inst ?: Room.databaseBuilder(ctx.applicationContext, BuddyDb::class.java, "buddy.db").build().also { inst = it }
        }
    }
}

/** Only harmless preferences are remembered (a preferred name). Nothing sensitive is extracted. */
object MemoryRules {
    private val patterns = listOf(
        Regex("""(?:माझं|माझे|माझ)\s*नाव\s+([\p{L}]{2,20})"""),
        Regex("""मला\s+([\p{L}]{2,20})\s+म्हणा"""),
        Regex("""मेरा\s+नाम\s+([\p{L}]{2,20})"""),
        Regex("""(?i)my\s+name\s+is\s+([A-Za-z]{2,20})"""),
        Regex("""(?i)call\s+me\s+([A-Za-z]{2,20})"""),
        Regex("""(?i)(?:maze|majha|mera)\s+nav(?:a)?\s+([A-Za-z]{2,20})"""),
    )

    fun extractName(text: String): String? {
        for (p in patterns) {
            val m = p.find(text) ?: continue
            return m.groupValues[1]
        }
        return null
    }
}
