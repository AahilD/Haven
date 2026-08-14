package com.haven.app.data.local.db.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "messages",
    foreignKeys = [
        ForeignKey(
            entity = ConversationEntity::class,
            parentColumns = ["id"],
            childColumns = ["conversationId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("conversationId")]
)
data class MessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val conversationId: Long,
    val role: String,              // "user" | "assistant" — only visible turns are persisted
    val content: String,
    val providerName: String?,     // e.g. "Claude" | "Gemini", null for user messages
    val timestamp: Long,
    val durationMs: Long? = null,  // wall-clock time to generate this message, null for user messages
    val source: String? = null,    // "Search" | "Wiki" | "Model" | tool domain — shown beside the timing
    val citations: String? = null  // JSON array of sources consulted (see Citation)
)
