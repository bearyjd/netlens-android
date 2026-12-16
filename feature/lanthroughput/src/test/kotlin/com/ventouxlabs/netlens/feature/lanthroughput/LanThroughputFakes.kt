package com.ventouxlabs.netlens.feature.lanthroughput

import com.ventouxlabs.netlens.core.data.dao.LanThroughputHistoryDao
import com.ventouxlabs.netlens.core.data.model.LanThroughputHistoryEntry
import com.ventouxlabs.netlens.core.iperf.ThroughputOutcome
import com.ventouxlabs.netlens.core.iperf.ThroughputRequest
import com.ventouxlabs.netlens.core.iperf.ThroughputResult
import com.ventouxlabs.netlens.core.iperf.ThroughputRunner
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

internal class FakeRunner(override val isSupported: Boolean = true) : ThroughputRunner {
    val requests = mutableListOf<ThroughputRequest>()
    var result: ThroughputResult =
        ThroughputResult.Finished(ThroughputOutcome.Completed(bytes = 117_964_800, bitsPerSecond = 187_300_000.0, seconds = 5.04))
    var gate: CompletableDeferred<Unit>? = null
    var sawCancellation = false

    override suspend fun measure(request: ThroughputRequest): ThroughputResult {
        requests += request
        try {
            gate?.await()
        } catch (cancel: CancellationException) {
            sawCancellation = true
            throw cancel
        }
        return result
    }
}

internal class FakeHistoryDao : LanThroughputHistoryDao {
    val inserted = mutableListOf<LanThroughputHistoryEntry>()
    var failOnInsert = false

    override suspend fun insert(entry: LanThroughputHistoryEntry) {
        if (failOnInsert) error("disk full")
        inserted += entry
    }

    override fun getRecent(limit: Int): Flow<List<LanThroughputHistoryEntry>> = emptyFlow()
    override fun search(query: String, limit: Int): Flow<List<LanThroughputHistoryEntry>> = emptyFlow()
    override suspend fun getById(id: Long): LanThroughputHistoryEntry? = null
    override suspend fun deleteById(id: Long) = Unit
    override suspend fun deleteOlderThan(before: Long) = Unit
    override suspend fun deleteAll() = Unit
}
