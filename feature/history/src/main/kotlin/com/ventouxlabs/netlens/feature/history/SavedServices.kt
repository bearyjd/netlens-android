package com.ventouxlabs.netlens.feature.history

import com.ventouxlabs.netlens.core.network.DisplayText
import kotlinx.serialization.json.Json

/** [detail] is the service type, followed by the address when one was resolved. */
internal data class SavedService(val name: String, val detail: String)

/** Reads the services mDNS saved: one object of "name", "type", "host" and "port" strings for each. */
internal fun savedServices(servicesJson: String): List<SavedService> {
    val services = try {
        Json.decodeFromString<List<Map<String, String>>>(servicesJson)
    } catch (_: IllegalArgumentException) {
        return emptyList()
    }
    return services.map { service ->
        val type = DisplayText.flatten(service["type"]).orEmpty()
        // An unresolved service was saved with an empty host and port 0.
        val address = DisplayText.flatten(service["host"])?.let { host ->
            val shown = if (':' in host) "[$host]" else host
            val port = service["port"]?.toIntOrNull()?.takeIf { it > 0 }
            if (port == null) host else "$shown:$port"
        }
        SavedService(
            name = DisplayText.flatten(service["name"]) ?: "?",
            detail = listOfNotNull(type.ifEmpty { null }, address).joinToString("  "),
        )
    }
}
