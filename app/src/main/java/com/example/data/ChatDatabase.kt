package com.example.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Entity(tableName = "chat_sessions")
data class SessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val moodCode: String = DetectedEmotion.WARM.code,
    val lastSnippet: String = "",
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "chat_messages",
    foreignKeys = [
        ForeignKey(
            entity = SessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("sessionId")]
)
data class MessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val sessionId: Long,
    val isFromUser: Boolean,
    val text: String,
    val emotionCode: String = DetectedEmotion.WARM.code,
    val userEmotionLabel: String? = null,
    val ttsStyleCue: String? = null,
    val imageUri: String? = null,
    val timestamp: Long = System.currentTimeMillis()
)

@Dao
interface ChatDao {
    @Query("SELECT * FROM chat_sessions ORDER BY updatedAt DESC")
    fun observeSessions(): Flow<List<SessionEntity>>

    @Query("SELECT * FROM chat_messages WHERE sessionId = :sessionId ORDER BY timestamp ASC, id ASC")
    fun observeMessages(sessionId: Long): Flow<List<MessageEntity>>

    @Query("SELECT * FROM chat_messages WHERE sessionId = :sessionId ORDER BY timestamp ASC, id ASC")
    suspend fun getMessagesOnce(sessionId: Long): List<MessageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSession(session: SessionEntity): Long

    @Query("UPDATE chat_sessions SET title = :title, moodCode = :moodCode, lastSnippet = :snippet, updatedAt = :updatedAt WHERE id = :sessionId")
    suspend fun updateSessionSummary(
        sessionId: Long,
        title: String,
        moodCode: String,
        snippet: String,
        updatedAt: Long
    )

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessage(message: MessageEntity): Long

    @Query("DELETE FROM chat_sessions WHERE id = :sessionId")
    suspend fun deleteSession(sessionId: Long)

    @Query("DELETE FROM chat_sessions")
    suspend fun clearAllSessions()
}

@Database(
    entities = [SessionEntity::class, MessageEntity::class],
    version = 1,
    exportSchema = false
)
abstract class TaraDatabase : RoomDatabase() {
    abstract fun chatDao(): ChatDao

    companion object {
        @Volatile
        private var INSTANCE: TaraDatabase? = null

        fun getInstance(context: Context): TaraDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    TaraDatabase::class.java,
                    "tara_companion.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}

class ChatRepository(private val chatDao: ChatDao) {

    val sessions: Flow<List<SessionEntity>> = chatDao.observeSessions()

    fun observeMessages(sessionId: Long): Flow<List<ChatMessageUi>> =
        chatDao.observeMessages(sessionId).map { list ->
            list.map { entity ->
                ChatMessageUi(
                    id = entity.id,
                    sessionId = entity.sessionId,
                    isFromUser = entity.isFromUser,
                    text = entity.text,
                    emotion = DetectedEmotion.fromCode(entity.emotionCode),
                    userEmotionLabel = entity.userEmotionLabel,
                    ttsStyleCue = entity.ttsStyleCue,
                    imageUri = entity.imageUri,
                    timestamp = entity.timestamp,
                    isStreaming = false
                )
            }
        }

    suspend fun getMessagesOnce(sessionId: Long): List<ChatMessageUi> =
        chatDao.getMessagesOnce(sessionId).map { entity ->
            ChatMessageUi(
                id = entity.id,
                sessionId = entity.sessionId,
                isFromUser = entity.isFromUser,
                text = entity.text,
                emotion = DetectedEmotion.fromCode(entity.emotionCode),
                userEmotionLabel = entity.userEmotionLabel,
                ttsStyleCue = entity.ttsStyleCue,
                imageUri = entity.imageUri,
                timestamp = entity.timestamp
            )
        }

    suspend fun createSession(title: String = "નવી વાતચીત"): Long {
        return chatDao.insertSession(
            SessionEntity(
                title = title,
                moodCode = DetectedEmotion.WARM.code,
                lastSnippet = "",
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun addMessage(message: ChatMessageUi): Long {
        val insertedId = chatDao.insertMessage(
            MessageEntity(
                sessionId = message.sessionId,
                isFromUser = message.isFromUser,
                text = message.text,
                emotionCode = message.emotion.code,
                userEmotionLabel = message.userEmotionLabel,
                ttsStyleCue = message.ttsStyleCue,
                imageUri = message.imageUri,
                timestamp = message.timestamp
            )
        )
        return insertedId
    }

    suspend fun updateSessionSummary(
        sessionId: Long,
        title: String,
        emotion: DetectedEmotion,
        snippet: String
    ) {
        chatDao.updateSessionSummary(
            sessionId = sessionId,
            title = title,
            moodCode = emotion.code,
            snippet = snippet.take(120),
            updatedAt = System.currentTimeMillis()
        )
    }

    suspend fun deleteSession(sessionId: Long) {
        chatDao.deleteSession(sessionId)
    }

    suspend fun clearAllSessions() {
        chatDao.clearAllSessions()
    }
}
