package com.haven.app.data.local.db

import androidx.room.Database
import androidx.room.RoomDatabase
import com.haven.app.data.local.db.dao.ConversationDao
import com.haven.app.data.local.db.dao.GhostMemoryDao
import com.haven.app.data.local.db.dao.MessageDao
import com.haven.app.data.local.db.dao.NewsTopicsDao
import com.haven.app.data.local.db.dao.StocksDao
import com.haven.app.data.local.db.entity.ConversationEntity
import com.haven.app.data.local.db.entity.GhostMemoryEntity
import com.haven.app.data.local.db.entity.MessageEntity
import com.haven.app.data.local.db.entity.NewsTopicEntity
import com.haven.app.data.local.db.entity.StockEntity

@Database(
    entities = [
        StockEntity::class,
        NewsTopicEntity::class,
        ConversationEntity::class,
        MessageEntity::class,
        GhostMemoryEntity::class
    ],
    version = 3,
    exportSchema = true
)
abstract class HavenDatabase : RoomDatabase() {
    abstract fun stocksDao(): StocksDao
    abstract fun newsTopicsDao(): NewsTopicsDao
    abstract fun conversationDao(): ConversationDao
    abstract fun messageDao(): MessageDao
    abstract fun ghostMemoryDao(): GhostMemoryDao
}
