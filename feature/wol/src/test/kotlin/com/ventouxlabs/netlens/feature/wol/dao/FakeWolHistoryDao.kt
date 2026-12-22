package com.ventouxlabs.netlens.feature.wol.dao

import com.ventouxlabs.netlens.core.data.dao.WolHistoryDao
import com.ventouxlabs.netlens.core.data.model.WolHistoryEntry
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

class FakeWolHistoryDao : WolHistoryDao {
    override fun getRecent(limit: Int): Flow<List<WolHistoryEntry>> = flowOf(emptyList())
    override fun search(query: String, limit: Int): Flow<List<WolHistoryEntry>> = flowOf(emptyList())
    override suspend fun getById(id: Long): WolHistoryEntry? = null
    override suspend fun insert(entry: WolHistoryEntry) {}
    override suspend fun deleteById(id: Long) {}
    override suspend fun deleteOlderThan(before: Long) {}
    override suspend fun deleteAll() {}
}
