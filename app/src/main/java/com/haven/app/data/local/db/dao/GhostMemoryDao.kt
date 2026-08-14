package com.haven.app.data.local.db.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import com.haven.app.data.local.db.entity.GhostMemoryEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface GhostMemoryDao {
    @Query("SELECT * FROM ghost_memory ORDER BY createdAt ASC")
    fun getAll(): Flow<List<GhostMemoryEntity>>

    @Insert
    suspend fun insert(memory: GhostMemoryEntity): Long

    @Delete
    suspend fun delete(memory: GhostMemoryEntity)

    @Query("DELETE FROM ghost_memory WHERE id = :id")
    suspend fun deleteById(id: Long)
}
