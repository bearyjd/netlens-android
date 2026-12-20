package com.ventouxlabs.netlens.feature.devices

import com.ventouxlabs.netlens.core.data.dao.WatchedNetworkDao
import com.ventouxlabs.netlens.core.data.model.WatchedNetworkEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

class FakeWatchedNetworkDao : WatchedNetworkDao {
    val networks = mutableListOf<WatchedNetworkEntity>()
    private val flow = MutableStateFlow<List<WatchedNetworkEntity>>(emptyList())
    private var nextId = 1L

    override fun observeAll(): Flow<List<WatchedNetworkEntity>> = flow

    override suspend fun getAll(): List<WatchedNetworkEntity> = networks.toList()

    override suspend fun getByIdentityKey(identityKey: String): WatchedNetworkEntity? =
        networks.find { it.identityKey == identityKey }

    // Mirrors the real DAO's @Insert(onConflict = REPLACE) on the unique identityKey
    // index: re-upserting an existing network mints a NEW id, it does not preserve
    // the old one.
    override suspend fun upsert(network: WatchedNetworkEntity): Long {
        networks.removeAll { it.identityKey == network.identityKey }
        val id = nextId++
        networks.add(network.copy(id = id))
        flow.value = networks.toList()
        return id
    }

    override suspend fun changeIdentity(id: Long, key: String) {
        val index = networks.indexOfFirst { it.id == id }
        networks[index] = networks[index].copy(identityKey = key)
        flow.value = networks.toList()
    }

    override suspend fun setWatchEnabled(id: Long, enabled: Boolean) {
        val i = networks.indexOfFirst { it.id == id }
        if (i >= 0) { networks[i] = networks[i].copy(watchEnabled = enabled); flow.value = networks.toList() }
    }

    override suspend fun delete(id: Long) {
        networks.removeAll { it.id == id }
        flow.value = networks.toList()
    }

    /** Synchronous seeding helper for tests that don't need the upsert-replace semantics. */
    fun upsertBlocking(network: WatchedNetworkEntity) {
        networks.add(network)
    }
}
