package com.sagar.prometheus.data

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow

/** category: important | preference | project | task | knowledge */
@Entity(tableName = "memory")
data class MemoryItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val category: String,
    val content: String,
    val createdAt: Long = System.currentTimeMillis()
)

/** role: user | assistant  (this is the "conversation memory") */
@Entity(tableName = "chat")
data class ChatMsg(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val role: String,
    val text: String,
    val ts: Long = System.currentTimeMillis()
)

@Dao
interface PDao {
    @Insert suspend fun addMemory(m: MemoryItem): Long
    @Query("SELECT * FROM memory ORDER BY createdAt DESC") fun memoryFlow(): Flow<List<MemoryItem>>
    @Query("SELECT * FROM memory ORDER BY createdAt DESC") suspend fun allMemory(): List<MemoryItem>
    @Query("SELECT * FROM memory WHERE category = :c ORDER BY createdAt DESC") suspend fun memoryByCat(c: String): List<MemoryItem>
    @Query("DELETE FROM memory WHERE id = :id") suspend fun deleteMemory(id: Long)
    @Query("DELETE FROM memory") suspend fun clearMemory()

    @Insert suspend fun addChat(c: ChatMsg)
    @Query("SELECT * FROM chat ORDER BY id DESC LIMIT :n") suspend fun recentChat(n: Int): List<ChatMsg>
    @Query("SELECT * FROM chat ORDER BY id DESC LIMIT 150") fun chatFlow(): Flow<List<ChatMsg>>
    @Query("DELETE FROM chat WHERE id = :id") suspend fun deleteChat(id: Long)
    @Query("DELETE FROM chat") suspend fun clearChat()
}

@Database(entities = [MemoryItem::class, ChatMsg::class], version = 1, exportSchema = false)
abstract class AppDb : RoomDatabase() {
    abstract fun dao(): PDao

    companion object {
        @Volatile private var inst: AppDb? = null
        fun get(c: Context): AppDb = inst ?: synchronized(this) {
            inst ?: Room.databaseBuilder(c.applicationContext, AppDb::class.java, "prometheus.db")
                .build().also { inst = it }
        }
    }
}
