package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface LocalCountdownDao {
    @Query("SELECT * FROM local_countdown_events ORDER BY targetEpochMillis ASC")
    fun observeAll(): Flow<List<LocalCountdownEventEntity>>

    @Query("SELECT * FROM local_countdown_events ORDER BY targetEpochMillis ASC")
    suspend fun getAllOnce(): List<LocalCountdownEventEntity>

    @Query("SELECT * FROM local_countdown_events WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): LocalCountdownEventEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: LocalCountdownEventEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<LocalCountdownEventEntity>)

    @Query("DELETE FROM local_countdown_events WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM local_countdown_events")
    suspend fun deleteAll()
}
