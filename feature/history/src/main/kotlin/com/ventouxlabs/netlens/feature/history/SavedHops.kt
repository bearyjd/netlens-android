package com.ventouxlabs.netlens.feature.history

import com.ventouxlabs.netlens.core.network.DisplayText
import kotlinx.serialization.json.Json

internal data class SavedHop(val number: String, val address: String, val rttMs: String?)

/** Reads the hops Traceroute saved: one object of "hop", "ip" and "rtt" strings for each. */
internal fun savedHops(hopsJson: String): List<SavedHop> {
    val hops = try {
        Json.decodeFromString<List<Map<String, String>>>(hopsJson)
    } catch (_: IllegalArgumentException) {
        return emptyList()
    }
    return hops.map { hop ->
        SavedHop(
            number = DisplayText.flatten(hop["hop"]) ?: "?",
            // A hop that did not answer was saved as "*".
            address = DisplayText.flatten(hop["ip"]) ?: "*",
            // Written as the Traceroute screen writes it.
            rttMs = hop["rtt"]?.toFloatOrNull()?.let { "%.1f".format(it) },
        )
    }
}
