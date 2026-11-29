package com.mori.downloader.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface HistoryDao {
    @Query("SELECT * FROM download_history ORDER BY favorite DESC, CASE WHEN favorite = 1 THEN favTimestamp ELSE timestamp END DESC")
    fun observeAll(): Flow<List<HistoryEntity>>

    @Query("SELECT * FROM download_history ORDER BY favorite DESC, timestamp DESC")
    suspend fun getAll(): List<HistoryEntity>

    @Query("SELECT * FROM download_history WHERE cleanUrlKey = :key LIMIT 1")
    suspend fun findByKey(key: String): HistoryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: HistoryEntity)

    @Query("DELETE FROM download_history WHERE cleanUrlKey = :key")
    suspend fun deleteByKey(key: String)

    @Query("DELETE FROM download_history")
    suspend fun clearAll()

    @Query("DELETE FROM download_history WHERE favorite = 0 AND timestamp < :cutoffTimestamp")
    suspend fun deleteOlderThan(cutoffTimestamp: Long)

    @Query("UPDATE download_history SET favorite = :fav, favTimestamp = :favTs WHERE cleanUrlKey = :key")
    suspend fun updateFavorite(key: String, fav: Boolean, favTs: Long)
}
