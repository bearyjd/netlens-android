package com.ventouxlabs.netlens.feature.history

import com.ventouxlabs.netlens.core.data.model.HistoryDetailData
import com.ventouxlabs.netlens.core.network.DisplayText
import com.ventouxlabs.netlens.feature.history.model.HistoryItem
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

// Saved rows can hold network text as it was received, so it is flattened on the way out of the
// database. A saved scan's SSID and saved traceroute hops are not handled here.

internal fun HistoryItem.flattened(): HistoryItem = copy(
    primaryLabel = clean(primaryLabel),
    secondarySummary = clean(secondarySummary),
)

internal fun HistoryDetailData.flattened(): HistoryDetailData = when (this) {
    is HistoryDetailData.Dns -> HistoryDetailData.Dns(
        entry.copy(query = clean(entry.query), resultsJson = cleanJson(entry.resultsJson)),
    )
    is HistoryDetailData.Whois -> HistoryDetailData.Whois(
        entry.copy(query = clean(entry.query), rawResponse = DisplayText.flattenLines(entry.rawResponse)),
    )
    is HistoryDetailData.IpInfo -> HistoryDetailData.IpInfo(
        entry.copy(
            ip = clean(entry.ip),
            isp = DisplayText.flatten(entry.isp),
            org = DisplayText.flatten(entry.org),
            countryCode = DisplayText.flatten(entry.countryCode),
            city = DisplayText.flatten(entry.city),
        ),
    )
    is HistoryDetailData.Tls -> HistoryDetailData.Tls(
        entry.copy(
            issuer = clean(entry.issuer),
            subject = clean(entry.subject),
            expiresAt = clean(entry.expiresAt),
            protocol = clean(entry.protocol),
        ),
    )
    is HistoryDetailData.Mdns -> HistoryDetailData.Mdns(
        entry.copy(servicesJson = cleanJson(entry.servicesJson)),
    )
    else -> this
}

private fun clean(value: String): String = DisplayText.flatten(value).orEmpty()

/** Flattens every string inside saved JSON. Text that is not JSON keeps only its line breaks. */
private fun cleanJson(json: String): String {
    val parsed = runCatching { Json.parseToJsonElement(json) }.getOrNull()
    return if (parsed is JsonArray || parsed is JsonObject) {
        cleanElement(parsed).toString()
    } else {
        DisplayText.flattenLines(json)
    }
}

private fun cleanElement(element: JsonElement): JsonElement = when (element) {
    is JsonArray -> JsonArray(element.map(::cleanElement))
    is JsonObject -> JsonObject(element.entries.associate { (key, value) -> clean(key) to cleanElement(value) })
    JsonNull -> JsonNull
    is JsonPrimitive -> if (element.isString) JsonPrimitive(clean(element.content)) else element
}
