package com.mohamed.dayplanner.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface DayItemDao {

    @Query("SELECT * FROM day_items ORDER BY startAtMillis ASC, id ASC")
    fun getAllFlow(): Flow<List<DayItem>>

    @Query("SELECT * FROM day_items ORDER BY startAtMillis ASC, id ASC")
    suspend fun getAll(): List<DayItem>

    @Query("SELECT * FROM day_items WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): DayItem?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: DayItem): Long

    @Update
    suspend fun update(item: DayItem)

    @Delete
    suspend fun delete(item: DayItem)
}
