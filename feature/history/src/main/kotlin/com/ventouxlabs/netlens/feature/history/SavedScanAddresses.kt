package com.ventouxlabs.netlens.feature.history

import com.ventouxlabs.netlens.core.network.DisplayText
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * The addresses in a saved scan's device list: objects with an `ip`, or plain strings in old rows.
 * Nothing for text that is neither. The other fields come off the network and are not shown.
 */
internal fun savedScanAddresses(devicesJson: String): List<String> {
    val devices = runCatching { Json.parseToJsonElement(devicesJson) }.getOrNull() as? JsonArray ?: return emptyList()
    return devices.mapNotNull { device ->
        val address = if (device is JsonObject) device["ip"] else device
        DisplayText.flatten((address as? JsonPrimitive)?.contentOrNull)
    }
}
