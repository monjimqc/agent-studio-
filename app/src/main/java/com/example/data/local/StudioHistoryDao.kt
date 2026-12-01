package com.example.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface StudioHistoryDao {
    @Query("SELECT * FROM studio_history ORDER BY timestamp DESC")
    fun getAllHistory(): Flow<List<StudioHistoryEntity>>

    @Query("SELECT * FROM studio_history WHERE featureType = :type ORDER BY timestamp DESC")
    fun getHistoryByType(type: String): Flow<List<StudioHistoryEntity>>

    @Query("SELECT * FROM studio_history WHERE isFavorite = 1 ORDER BY timestamp DESC")
    fun getFavoriteHistory(): Flow<List<StudioHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertItem(item: StudioHistoryEntity): Long

    @Update
    suspend fun updateItem(item: StudioHistoryEntity)

    @Delete
    suspend fun deleteItem(item: StudioHistoryEntity)

    @Query("DELETE FROM studio_history")
    suspend fun clearAll()

    @Query("SELECT COUNT(*) FROM studio_history")
    suspend fun getCount(): Int
}
