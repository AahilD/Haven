package com.haven.app.data.local.db

import androidx.room.Database
import androidx.room.RoomDatabase
import com.haven.app.data.local.db.dao.NewsTopicsDao
import com.haven.app.data.local.db.dao.StocksDao
import com.haven.app.data.local.db.entity.NewsTopicEntity
import com.haven.app.data.local.db.entity.StockEntity

@Database(
    entities = [StockEntity::class, NewsTopicEntity::class],
    version = 1,
    exportSchema = false
)
abstract class HavenDatabase : RoomDatabase() {
    abstract fun stocksDao(): StocksDao
    abstract fun newsTopicsDao(): NewsTopicsDao
}
