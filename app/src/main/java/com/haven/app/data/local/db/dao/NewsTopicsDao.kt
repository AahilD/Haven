package com.haven.app.data.local.db.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.haven.app.data.local.db.entity.NewsTopicEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface NewsTopicsDao {
    @Query("SELECT * FROM news_topics ORDER BY label ASC")
    fun getAll(): Flow<List<NewsTopicEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(topic: NewsTopicEntity)

    @Delete
    suspend fun delete(topic: NewsTopicEntity)

    @Query("DELETE FROM news_topics WHERE `query` = :query")
    suspend fun deleteByQuery(query: String)
}
