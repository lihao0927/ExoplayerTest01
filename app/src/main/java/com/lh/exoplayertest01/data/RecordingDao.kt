package com.lh.exoplayertest01.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface RecordingDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(recording: RecordingEntity)

    @Update
    suspend fun update(recording: RecordingEntity)

    @Query("SELECT * FROM recordings ORDER BY createdAt DESC")
    fun getAll(): Flow<List<RecordingEntity>>

    @Query("SELECT * FROM recordings WHERE id = :id")
    suspend fun getById(id: Long): RecordingEntity?

    @Query("SELECT * FROM recordings WHERE path = :path LIMIT 1")
    suspend fun findByPath(path: String): RecordingEntity?

    @Delete
    suspend fun delete(recording: RecordingEntity)

    @Query("DELETE FROM recordings")
    suspend fun deleteAll()
}