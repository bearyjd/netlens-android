package com.ventouxlabs.netlens.feature.traceroute.engine

import com.ventouxlabs.netlens.core.network.parseIpLiteral
import com.ventouxlabs.netlens.core.network.SsrfGuard
import com.ventouxlabs.netlens.feature.traceroute.model.HopLocation
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URL
import javax.inject.Inject
import com.ventouxlabs.netlens.core.network.DisplayText
import kotlinx.serialization.json.JsonObject

interface HopGeolocator {
    suspend fun lookupAll(ips: List<String?>): Map<String, HopLocation>
}

class HopGeolocatorImpl @Inject constructor() : HopGeolocator {

    private val json = Json { ignoreUnknownKeys = true }
    private val semaphore = Semaphore(MAX_CONCURRENT)

    override suspend fun lookupAll(ips: List<String?>): Map<String, HopLocation> {
        val uniqueIps = ips.filterNotNull()
            .filter { it.isNotBlank() && isLookupAllowed(it) }
            .distinct()

        if (uniqueIps.isEmpty()) return emptyMap()

        return coroutineScope {
            uniqueIps.map { ip ->
                async {
                    semaphore.withPermit { ip to lookupSingle(ip) }
                }
            }.awaitAll()
                .mapNotNull { (ip, location) -> location?.let { ip to it } }
                .toMap()
        }
    }

    /** Null when the service reports no result. Its text is flattened here, at the source. */
    internal fun parseLocation(body: String): HopLocation? {
        val obj = json.parseToJsonElement(body).jsonObject

        val success = obj["success"]?.jsonPrimitive?.boolean ?: false
        if (!success) return null

        fun text(source: JsonObject?, key: String): String =
            DisplayText.flatten(source?.get(key)?.jsonPrimitive?.content).orEmpty()

        return HopLocation(
            city = text(obj, "city"),
            country = text(obj, "country"),
            countryCode = text(obj, "country_code"),
            latitude = obj["latitude"]?.jsonPrimitive?.double ?: 0.0,
            longitude = obj["longitude"]?.jsonPrimitive?.double ?: 0.0,
            org = text(obj["connection"]?.jsonObject, "org"),
        )
    }

    private suspend fun lookupSingle(ip: String): HopLocation? = withContext(Dispatchers.IO) {
        try {
            // SSRF note: BASE_URL is a fixed, hardcoded host (ipwho.is); only the
            // already-validated public IP literal appears in the path, never in the host or
            // scheme, so there is no user-controlled redirect/host-injection surface here.
            val url = URL("$BASE_URL/$ip")
            val conn = url.openConnection() as HttpURLConnection
            conn.connectTimeout = TIMEOUT_MS
            conn.readTimeout = TIMEOUT_MS
            conn.setRequestProperty("Accept", "application/json")

            try {
                if (conn.responseCode != 200) return@withContext null

                // A legit ipwho.is response is well under 2 KB; cap the read so a hostile
                // or misbehaving host cannot stream an unbounded body into memory.
                val body = conn.inputStream.bufferedReader().use { reader ->
                    val buffer = CharArray(8192)
                    val sb = StringBuilder()
                    while (sb.length < MAX_RESPONSE_BYTES) {
                        val maxToRead = minOf(buffer.size, MAX_RESPONSE_BYTES - sb.length)
                        val read = reader.read(buffer, 0, maxToRead)
                        if (read == -1) break
                        sb.append(buffer, 0, read)
                    }
                    sb.toString()
                }
                parseLocation(body)
            } finally {
                conn.disconnect()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    internal companion object {
        private const val BASE_URL = "https://ipwho.is"
        private const val TIMEOUT_MS = 5_000
        private const val MAX_CONCURRENT = 5
        private const val MAX_RESPONSE_BYTES = 64 * 1024

        fun isLookupAllowed(ip: String): Boolean {
            val addr = parseIpLiteral(ip) ?: return false
            // A literal needs no resolution, so SsrfGuard only classifies it (it also covers ULA).
            return !addr.isAnyLocalAddress &&
                !addr.isMulticastAddress &&
                !isCarrierGradeNat(addr) &&
                SsrfGuard.resolveIfPublic(ip) != null
        }

        // 100.64.0.0/10 (RFC 6598), the shared space inside a carrier's network.
        private fun isCarrierGradeNat(addr: InetAddress): Boolean {
            val bytes = addr.address
            return bytes.size == 4 && bytes[0].toInt() == 100 && (bytes[1].toInt() and 0xC0) == 0x40
        }
    }
}
