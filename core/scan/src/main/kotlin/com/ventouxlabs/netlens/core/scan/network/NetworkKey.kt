package com.ventouxlabs.netlens.core.scan.network

import com.ventouxlabs.netlens.core.network.DisplayText
import com.ventouxlabs.netlens.core.scan.model.LanDevice
import com.ventouxlabs.netlens.core.scan.model.identity.DeviceIdentifier
import com.ventouxlabs.netlens.core.scan.model.identity.IdentifierKind
import com.ventouxlabs.netlens.core.scan.model.identity.MacAddresses
import com.ventouxlabs.netlens.core.scan.model.identity.Strength
import java.security.MessageDigest

/**
 * One way of recognising a network. Only [STRONG] kinds identify it across scans: `l3` (gateway IP +
 * subnet) is shared by countless home and hotel networks, so it is a same-session fallback hint and
 * never takes part in alias lookup, alias registration or background matching. BSSID and SSID are
 * labels only: they need the foreground and location permission, so a key built from them would
 * differ between a foreground scan and a background watch of the same network.
 */
data class NetworkKey(val kind: Kind, val value: String) {
    enum class Kind(val prefix: String, val strong: Boolean) {
        GATEWAY_MAC("gw-mac:", true),
        GATEWAY_ID("gw-id:", true),
        L3("l3:", false),
    }

    val key: String get() = kind.prefix + value
    val isStrong: Boolean get() = kind.strong

    companion object {
        /** The `gw-mac:` key for a gateway MAC as ARP or `watched_networks` spells it; null for junk or multicast. */
        fun gatewayMac(raw: String?): NetworkKey? {
            val mac = MacAddresses.normalize(raw)?.takeUnless(MacAddresses::isMulticast) ?: return null
            return NetworkKey(Kind.GATEWAY_MAC, mac)
        }

        /**
         * Reads a key back from its text (`key`), for a stored value that must not be trusted: a database
         * row can hold anything. Accepts only `gw-mac:` and `gw-id:` keys in the exact spelling this class
         * writes and re-applies the rules that produced them, so a stored key is never weaker than a fresh
         * one. Null for `l3:` (never an identity), an unknown prefix, empty or overlong text, a MAC that is
         * not spelt as [gatewayMac] spells it, and a gateway id whose kind is not a strong non-MAC kind or
         * whose value flattening, lower-casing or the length cap would change.
         */
        fun parse(raw: String?): NetworkKey? {
            if (raw == null || raw.length > MAX_RAW_LENGTH) return null
            return when {
                raw.startsWith(Kind.GATEWAY_MAC.prefix) -> gatewayMac(raw.removePrefix(Kind.GATEWAY_MAC.prefix))?.takeIf { it.key == raw }
                raw.startsWith(Kind.GATEWAY_ID.prefix) -> parseGatewayId(raw.removePrefix(Kind.GATEWAY_ID.prefix))
                else -> null
            }
        }

        private fun parseGatewayId(body: String): NetworkKey? {
            val colon = body.indexOf(':')
            if (colon <= 0) return null
            val kind = IdentifierKind.entries.firstOrNull { it.name.lowercase() == body.substring(0, colon) } ?: return null
            if (kind.strength != Strength.STRONG || kind.isMac()) return null
            val value = body.substring(colon + 1)
            if (value.isEmpty() || value.codePointCount(0, value.length) > NetworkKeys.MAX_GATEWAY_ID_LENGTH) return null
            if (DisplayText.flatten(value) != value || value.lowercase() != value) return null
            return NetworkKey(Kind.GATEWAY_ID, body)
        }

        /** Generous: a clamped value is at most 128 code points of up to two chars, plus prefix and kind. */
        private const val MAX_RAW_LENGTH = 320
    }
}

/** What persistScan needs to know about the network a scan ran on. */
data class NetworkContext(val keys: List<NetworkKey> = emptyList(), val label: String? = null) {
    companion object {
        val NONE = NetworkContext()
    }
}

/** Builds the keys and label from what the platform reports. Pure: every input is untrusted text. */
object NetworkKeys {
    const val MAX_GATEWAY_ID_LENGTH = 128
    const val MAX_LABEL_LENGTH = 64

    /**
     * Strongest first: `gw-mac`, `gw-id`, `l3`. [scanned] is searched for the device at the gateway IP.
     *
     * [gatewayProof] is a `gw-id` proven by a handshake with the gateway (see
     * `NetworkIdentity.probeGatewayKey`). It is used only when no scanned gateway id exists, so one
     * rule holds in the foreground and the background: a scanned proven gateway id wins, else the
     * probe key. The two are never both present, so one network never carries two gateway ids. It is
     * re-read through [NetworkKey.parse]: anything that is not a gateway id in this app's spelling is dropped.
     */
    fun build(
        gatewayMac: String?,
        gatewayIp: String?,
        subnet: String?,
        scanned: List<LanDevice>,
        gatewayProof: NetworkKey? = null,
    ): List<NetworkKey> = listOfNotNull(
        NetworkKey.gatewayMac(gatewayMac),
        gatewayId(gatewayIp, scanned) ?: proof(gatewayProof),
        layer3(gatewayIp, subnet),
    )

    private fun proof(key: NetworkKey?): NetworkKey? =
        key?.takeIf { it.kind == NetworkKey.Kind.GATEWAY_ID }?.let { NetworkKey.parse(it.key) }

    /**
     * The SSID when the platform will tell us, else the subnet. Both are attacker-influenced, so they
     * follow the shared [DisplayText.flatten] rule (control, bidi and invisible characters removed; a
     * legitimate ZWJ/ZWNJ between non-ASCII characters is kept) and are capped by code point so a
     * surrogate pair is never split. The capped text is flattened again so the cut cannot leave a
     * dangling joiner.
     */
    fun label(ssid: String?, subnet: String?): String? = clean(ssid) ?: clean(subnet)

    private fun clean(raw: String?): String? {
        val flat = DisplayText.flatten(raw) ?: return null
        val end = if (flat.codePointCount(0, flat.length) <= MAX_LABEL_LENGTH) flat.length
        else flat.offsetByCodePoints(0, MAX_LABEL_LENGTH)
        return DisplayText.flatten(flat.substring(0, end))
    }

    private fun gatewayId(gatewayIp: String?, scanned: List<LanDevice>): NetworkKey? {
        if (gatewayIp == null) return null
        // The device AT the gateway IP, not whoever lists it as an extra address: that is a claim any host can make.
        val gateway = scanned.firstOrNull { it.ip == gatewayIp }
            ?: scanned.firstOrNull { gatewayIp in it.additionalIps }
            ?: return null
        return gateway.identifiers
            .sortedWith(compareBy({ it.kind.ordinal }, { it.value }))
            .firstNotNullOfOrNull(::gatewayIdFrom)
    }

    /**
     * The one rule for what may name a network by gateway id; every producer (a scanned gateway device,
     * a handshake with the gateway) must go through it. A MAC is already the `gw-mac` key. Any other
     * identifier is announced, not authenticated: only a proven one (key possession shown) may name a
     * network, or a hostile host could claim the home router's. Null when [id] does not qualify.
     */
    fun gatewayIdFrom(id: DeviceIdentifier): NetworkKey? {
        if (!id.proven || id.kind.strength != Strength.STRONG || id.kind.isMac()) return null
        return id.clean()?.let { NetworkKey(NetworkKey.Kind.GATEWAY_ID, it) }
    }

    /**
     * Rejects, rather than normalises, a value that flattening would change (the same rule as
     * `IdentityPolicy.sanitizeIdentifiers`): normalising would let `uuid:a<WJ>b` and `uuid:ab` collide
     * on one key. The check runs on the value as given and again on the exact text that becomes key
     * material (lower-cased, then clamped by code point), because lower-casing can add a combining
     * mark (U+0130) and a clamp can leave a dangling joiner.
     */
    private fun DeviceIdentifier.clean(): String? {
        if (DisplayText.flatten(value) != value) return null
        val lower = value.lowercase()
        val end = if (lower.codePointCount(0, lower.length) <= MAX_GATEWAY_ID_LENGTH) lower.length
        else lower.offsetByCodePoints(0, MAX_GATEWAY_ID_LENGTH)
        val cut = lower.substring(0, end)
        if (DisplayText.flatten(cut) != cut) return null
        return "${kind.name.lowercase()}:$cut"
    }

    private fun layer3(gatewayIp: String?, subnet: String?): NetworkKey? {
        if (gatewayIp == null || subnet == null) return null
        val digest = MessageDigest.getInstance("SHA-256").digest("$gatewayIp|$subnet".toByteArray(Charsets.UTF_8))
        return NetworkKey(NetworkKey.Kind.L3, digest.joinToString("") { "%02x".format(it) })
    }
}

private fun IdentifierKind.isMac() = this == IdentifierKind.MAC_UNIVERSAL || this == IdentifierKind.MAC_LOCAL
