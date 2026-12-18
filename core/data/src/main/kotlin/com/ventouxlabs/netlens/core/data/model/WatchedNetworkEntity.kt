package com.ventouxlabs.netlens.core.data.model

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "watched_networks",
    indices = [Index(value = ["identityKey"], unique = true)],
)
data class WatchedNetworkEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    // SSID captured in the foreground for display only; identity is [identityKey].
    val displayName: String?,
    /**
     * The strong network key text this network is recognised by, as `NetworkKey.key` writes it
     * (`gw-mac:<12 hex>` or `gw-id:<kind>:<value>`). Read it back only through `NetworkKey.parse`: a
     * stored value is not trusted, and one that does not parse matches no network. Never shown to the user.
     */
    val identityKey: String,
    val subnet: String,
    val watchEnabled: Boolean = true,
    val addedAt: Long = System.currentTimeMillis(),
)
