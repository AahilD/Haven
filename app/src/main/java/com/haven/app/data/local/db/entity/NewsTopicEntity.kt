package com.haven.app.data.local.db.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "news_topics")
data class NewsTopicEntity(
    @PrimaryKey val query: String,  // e.g. "artificial intelligence"
    val label: String               // display name e.g. "AI"
)
