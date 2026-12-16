package com.ventouxlabs.netlens.widget

import com.ventouxlabs.netlens.core.network.DisplayText
import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.glance.state.GlanceStateDefinition
import com.ventouxlabs.netlens.core.data.preferences.UserPreferencesRepository
import com.ventouxlabs.netlens.core.network.VpnState
import java.io.File

object WidgetStateDefinition : GlanceStateDefinition<Preferences> {

    val SCORE_GRADE = stringPreferencesKey("score_grade")
    val SCORE_COLOR_ARGB = intPreferencesKey("score_color_argb")
    val ISSUE_COUNT = intPreferencesKey("issue_count")
    val TOP_ISSUE = stringPreferencesKey("top_issue")
    val TOP_ISSUE_ID = stringPreferencesKey("top_issue_id")

    val IS_CONNECTED = booleanPreferencesKey("is_connected")
    val SSID = stringPreferencesKey("ssid")
    val ENCRYPTION_TYPE = stringPreferencesKey("encryption_type")
    val IS_ENCRYPTION_SECURE = booleanPreferencesKey("is_encryption_secure")

    val PUBLIC_IP = stringPreferencesKey("public_ip")
    val COUNTRY_FLAG = stringPreferencesKey("country_flag")
    val COUNTRY_NAME = stringPreferencesKey("country_name")
    val COUNTRY_CODE = stringPreferencesKey("country_code")
    val ISP_NAME = stringPreferencesKey("isp_name")
    val ASN_NAME = stringPreferencesKey("asn_name")

    val SPEED_MBPS = floatPreferencesKey("speed_mbps")
    val SPEED_LABEL = stringPreferencesKey("speed_label")
    val SPEED_TIMESTAMP = longPreferencesKey("speed_timestamp")

    val LATENCY_MS = longPreferencesKey("latency_ms")
    val LATENCY_HISTORY = stringPreferencesKey("latency_history")
    val CHIP_ROUTES = stringPreferencesKey("chip_routes")
    val DEVICE_COUNT = intPreferencesKey("device_count")
    val VPN_STATE = stringPreferencesKey("vpn_state")

    val LAST_SCAN_TIMESTAMP = longPreferencesKey("last_scan_timestamp")
    val IS_SCAN_RUNNING = booleanPreferencesKey("is_scan_running")

    val LOCAL_IP = stringPreferencesKey("local_ip")
    val PING_MS = intPreferencesKey("ping_ms")
    val HAS_IPV6 = booleanPreferencesKey("has_ipv6")
    val VPN_INTERFACE_NAME = stringPreferencesKey("vpn_interface_name")
    val RSSI = intPreferencesKey("rssi")
    val RSSI_LEVEL = intPreferencesKey("rssi_level")
    val LINK_SPEED_MBPS = intPreferencesKey("link_speed_mbps")
    val CELL_GENERATION = stringPreferencesKey("cell_generation")
    val IS_METERED = booleanPreferencesKey("is_metered")
    val IS_CAPTIVE_PORTAL = booleanPreferencesKey("is_captive_portal")
    val HAS_PRIVATE_DNS = booleanPreferencesKey("has_private_dns")

    val DNS_SERVERS = stringPreferencesKey("dns_servers")
    val ROUTING_MODE = stringPreferencesKey("routing_mode")
    val IS_DNS_LEAKING = booleanPreferencesKey("is_dns_leaking")
    val LAST_REFRESH_MS = longPreferencesKey("last_refresh_ms")

    private const val DATA_STORE_NAME = "netlens_widget_state"

    private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(
        name = DATA_STORE_NAME,
    )

    override suspend fun getDataStore(
        context: Context,
        fileKey: String,
    ): DataStore<Preferences> = context.dataStore

    override fun getLocation(
        context: Context,
        fileKey: String,
    ): File = context.filesDir.resolve("datastore").resolve("$DATA_STORE_NAME.preferences_pb")
}

fun Preferences.toWidgetState(): WidgetState = WidgetState(
    scoreGrade = this[WidgetStateDefinition.SCORE_GRADE].orEmpty(),
    scoreColorArgb = this[WidgetStateDefinition.SCORE_COLOR_ARGB] ?: 0,
    issueCount = this[WidgetStateDefinition.ISSUE_COUNT] ?: 0,
    topIssue = this[WidgetStateDefinition.TOP_ISSUE].orEmpty(),
    topIssueId = this[WidgetStateDefinition.TOP_ISSUE_ID].orEmpty(),
    isConnected = this[WidgetStateDefinition.IS_CONNECTED] ?: false,
    // Chosen by whoever runs the access point. Cleaned on read, which also covers a stored name.
    // A name with nothing printable still means Wi-Fi: null here is drawn as mobile data.
    ssid = this[WidgetStateDefinition.SSID]?.let { DisplayText.flatten(it) ?: "Wi-Fi" },
    encryptionType = this[WidgetStateDefinition.ENCRYPTION_TYPE].orEmpty(),
    isEncryptionSecure = this[WidgetStateDefinition.IS_ENCRYPTION_SECURE] ?: true,
    publicIp = this[WidgetStateDefinition.PUBLIC_IP].orEmpty(),
    countryFlag = this[WidgetStateDefinition.COUNTRY_FLAG].orEmpty(),
    // These four come from the public IP lookup's reply, so they are cleaned on read too.
    countryName = DisplayText.flatten(this[WidgetStateDefinition.COUNTRY_NAME]).orEmpty(),
    countryCode = DisplayText.flatten(this[WidgetStateDefinition.COUNTRY_CODE]).orEmpty(),
    ispName = DisplayText.flatten(this[WidgetStateDefinition.ISP_NAME]).orEmpty(),
    asnName = DisplayText.flatten(this[WidgetStateDefinition.ASN_NAME]).orEmpty(),
    speedMbps = this[WidgetStateDefinition.SPEED_MBPS] ?: -1f,
    speedLabel = this[WidgetStateDefinition.SPEED_LABEL].orEmpty(),
    speedTimestamp = this[WidgetStateDefinition.SPEED_TIMESTAMP] ?: 0L,
    latencyMs = this[WidgetStateDefinition.LATENCY_MS] ?: -1L,
    latencyHistoryMs = this[WidgetStateDefinition.LATENCY_HISTORY]
        ?.split(",")
        ?.mapNotNull { it.toIntOrNull() }
        .orEmpty(),
    // Pre-first-refresh (CHIP_ROUTES not yet written), fall back to the same default the
    // favoriteToolRoutes repository Flow itself uses — not an empty list — so a widget that
    // renders before doWork() has completed even once shows something rather than nothing.
    chipRoutes = this[WidgetStateDefinition.CHIP_ROUTES]
        ?.split(",")
        ?.filter { it.isNotEmpty() }
        ?: UserPreferencesRepository.DEFAULT_FAVORITES.toList(),
    deviceCount = this[WidgetStateDefinition.DEVICE_COUNT] ?: 0,
    vpnState = VpnState.deserialize(this[WidgetStateDefinition.VPN_STATE]),
    lastScanTimestamp = this[WidgetStateDefinition.LAST_SCAN_TIMESTAMP] ?: 0L,
    isScanRunning = this[WidgetStateDefinition.IS_SCAN_RUNNING] ?: false,
    localIp = this[WidgetStateDefinition.LOCAL_IP].orEmpty(),
    pingMs = this[WidgetStateDefinition.PING_MS] ?: -1,
    hasIpv6 = this[WidgetStateDefinition.HAS_IPV6] ?: false,
    vpnInterfaceName = this[WidgetStateDefinition.VPN_INTERFACE_NAME].orEmpty(),
    rssi = this[WidgetStateDefinition.RSSI] ?: -1000,
    rssiLevel = this[WidgetStateDefinition.RSSI_LEVEL] ?: -1,
    linkSpeedMbps = this[WidgetStateDefinition.LINK_SPEED_MBPS] ?: -1,
    cellGeneration = this[WidgetStateDefinition.CELL_GENERATION].orEmpty(),
    isMetered = this[WidgetStateDefinition.IS_METERED] ?: false,
    isCaptivePortal = this[WidgetStateDefinition.IS_CAPTIVE_PORTAL] ?: false,
    hasPrivateDns = this[WidgetStateDefinition.HAS_PRIVATE_DNS] ?: false,
    dnsServers = this[WidgetStateDefinition.DNS_SERVERS].orEmpty(),
    routingMode = this[WidgetStateDefinition.ROUTING_MODE].orEmpty(),
    isDnsLeaking = this[WidgetStateDefinition.IS_DNS_LEAKING] ?: false,
    lastRefreshMs = this[WidgetStateDefinition.LAST_REFRESH_MS] ?: 0L,
)
