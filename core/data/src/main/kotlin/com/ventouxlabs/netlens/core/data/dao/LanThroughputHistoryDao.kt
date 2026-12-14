package com.ventouxlabs.netlens.core.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.ventouxlabs.netlens.core.data.model.LanThroughputHistoryEntry
import kotlinx.coroutines.flow.Flow

@Dao
interface LanThroughputHistoryDao {
    @Query("SELECT * FROM history_lan_throughput ORDER BY timestamp DESC LIMIT :limit")
    fun getRecent(limit: Int = 50): Flow<List<LanThroughputHistoryEntry>>

    @Query("SELECT * FROM history_lan_throughput WHERE host LIKE '%' || :query || '%' ORDER BY timestamp DESC LIMIT :limit")
    fun search(query: String, limit: Int = 50): Flow<List<LanThroughputHistoryEntry>>

    @Query("SELECT * FROM history_lan_throughput WHERE id = :id")
    suspend fun getById(id: Long): LanThroughputHistoryEntry?

    @Insert
    suspend fun insert(entry: LanThroughputHistoryEntry)

    @Query("DELETE FROM history_lan_throughput WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM history_lan_throughput WHERE timestamp < :before")
    suspend fun deleteOlderThan(before: Long)

    @Query("DELETE FROM history_lan_throughput")
    suspend fun deleteAll()
}
