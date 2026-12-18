package com.ventouxlabs.netlens.core.scan.network

import com.ventouxlabs.netlens.core.network.DisplayText
import com.ventouxlabs.netlens.core.scan.identity.lan
import com.ventouxlabs.netlens.core.scan.identity.universalMac
import com.ventouxlabs.netlens.core.scan.model.LanDevice
import com.ventouxlabs.netlens.core.scan.model.identity.DeviceIdentifier
import com.ventouxlabs.netlens.core.scan.model.identity.IdentifierKind
import com.ventouxlabs.netlens.core.scan.model.identity.ObservationSource
import com.ventouxlabs.netlens.core.scan.network.NetworkKey.Kind
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class NetworkKeysTest {
    private fun udn(value: String, proven: Boolean = true) = DeviceIdentifier(IdentifierKind.UPNP_UDN, value, ObservationSource.SSDP, proven)
    private fun smb(value: String, proven: Boolean = true) = DeviceIdentifier(IdentifierKind.SMB_SERVER_GUID, value, ObservationSource.SMB, proven)
    private val gw = lan("192.168.1.1", null, udn("uuid:ROUTER-1"))

    @Test
    fun `keys come strongest first and a gateway MAC is normalised`() {
        val keys = NetworkKeys.build("AA:BB:CC:DD:EE:00", "192.168.1.1", "192.168.1.0/24", listOf(gw))
        assertEquals(listOf(Kind.GATEWAY_MAC, Kind.GATEWAY_ID, Kind.L3), keys.map { it.kind })
        assertEquals("gw-mac:aabbccddee00", keys[0].key)
        assertEquals("gw-id:upnp_udn:uuid:router-1", keys[1].key)
        assertTrue(keys[2].key.startsWith("l3:") && keys[2].key.length == 3 + 64)
    }

    @Test
    fun `different spellings of one gateway MAC give one key`() {
        val a = NetworkKeys.build("AA:BB:CC:DD:EE:00", null, null, emptyList())
        assertEquals(a, NetworkKeys.build("aa-bb-cc-dd-ee-00", null, null, emptyList()))
        assertEquals("gw-mac:aabbccddee00", a.single().key)
    }

    @Test
    fun `without ARP or a gateway device only the l3 hint remains`() {
        val keys = NetworkKeys.build(null, "192.168.1.1", "192.168.1.0/24", emptyList())
        assertEquals(listOf(Kind.L3), keys.map { it.kind })
        assertFalse(keys.single().isStrong)
    }

    @Test
    fun `no gateway and no subnet means no keys at all`() {
        assertEquals(emptyList<NetworkKey>(), NetworkKeys.build(null, null, null, listOf(gw)))
    }

    @Test
    fun `l3 depends on both the gateway IP and the subnet`() {
        val a = NetworkKeys.build(null, "192.168.1.1", "192.168.1.0/24", emptyList()).single()
        assertEquals(a, NetworkKeys.build(null, "192.168.1.1", "192.168.1.0/24", emptyList()).single())
        assertTrue(a != NetworkKeys.build(null, "192.168.1.254", "192.168.1.0/24", emptyList()).single())
        assertTrue(a != NetworkKeys.build(null, "192.168.1.1", "192.168.1.0/25", emptyList()).single())
    }

    @Test
    fun `the gateway id comes only from the device at the gateway IP`() {
        val other = lan("192.168.1.50", null, udn("uuid:printer"))
        assertEquals(emptyList<NetworkKey>(), NetworkKeys.build(null, "192.168.1.1", null, listOf(other)))
    }

    private fun tls(value: String, proven: Boolean = true) = DeviceIdentifier(IdentifierKind.TLS_KEY_SHA256, value, ObservationSource.TLS, proven)

    @Test
    fun `the shared predicate accepts only a proven strong non-MAC identifier`() {
        val hash = "ab".repeat(32)
        assertEquals("gw-id:tls_key_sha256:$hash", NetworkKeys.gatewayIdFrom(tls(hash))?.key)
        assertNull(NetworkKeys.gatewayIdFrom(tls(hash, proven = false)))
        assertNull(NetworkKeys.gatewayIdFrom(DeviceIdentifier(IdentifierKind.MAC_UNIVERSAL, "aabbccddeeff", ObservationSource.ARP, true)))
        assertNull(NetworkKeys.gatewayIdFrom(DeviceIdentifier(IdentifierKind.MAC_LOCAL, "02bbccddeeff", ObservationSource.ARP, true)))
        // a randomised-looking medium-strength kind never names a network
        assertNull(NetworkKeys.gatewayIdFrom(DeviceIdentifier(IdentifierKind.MAC_LOCAL, "x", ObservationSource.ARP, true)))
        assertNull(NetworkKeys.gatewayIdFrom(tls("ab\u202Ecd")))
        assertNull(NetworkKeys.gatewayIdFrom(tls("")))
    }

    @Test
    fun `the scanned path and the shared predicate agree on every key`() {
        val gateway = lan("192.168.1.1", null, tls("cd".repeat(32)), udn("uuid:ROUTER-1"))
        // the lowest kind wins (UPNP_UDN before TLS_KEY_SHA256), as before the predicate was extracted
        assertEquals(
            NetworkKeys.gatewayIdFrom(udn("uuid:ROUTER-1")),
            NetworkKeys.build(null, "192.168.1.1", null, listOf(gateway)).single { it.kind == Kind.GATEWAY_ID },
        )
    }

    // The same spellings and key texts as core:data's MigrationTest `23 to 24`, whose SQL backfill must agree byte for byte.
    @Test
    fun `gatewayMac writes the key texts the 23 to 24 migration backfills`() {
        mapOf(
            "AA:BB:CC:DD:EE:FF" to "gw-mac:aabbccddeeff",
            "aa-bb-cc-dd-ee-00" to "gw-mac:aabbccddee00",
            "aabb.ccdd.ee11" to "gw-mac:aabbccddee11",
            " 001122334455 " to "gw-mac:001122334455",
        ).forEach { (spelling, key) -> assertEquals(key, NetworkKey.gatewayMac(spelling)?.key, spelling) }
        listOf("not a mac", "00:00:00:00:00:00", "ff:ff:ff:ff:ff:ff", "aa:bb:cc:dd:ee", "zz:bb:cc:dd:ee:ff", "aa:bb:cc:dd:ee:ff;DROP")
            .forEach { assertNull(NetworkKey.gatewayMac(it), it) }
    }

    @Test
    fun `parse reads back every key the builders write`() {
        val keys = listOf(
            NetworkKey.gatewayMac("AA:BB:CC:DD:EE:00")!!,
            NetworkKeys.gatewayIdFrom(tls("ef".repeat(32)))!!,
            NetworkKeys.gatewayIdFrom(udn("uuid:Router-1"))!!,
        )
        keys.forEach { assertEquals(it, NetworkKey.parse(it.key), it.key) }
    }

    @Test
    fun `parse never yields l3 or an unknown or empty key`() {
        val l3 = NetworkKeys.build(null, "192.168.1.1", "192.168.1.0/24", emptyList()).single()
        assertEquals(Kind.L3, l3.kind)
        assertNull(NetworkKey.parse(l3.key))
        listOf(null, "", "gw-mac:", "gw-id:", "gw-id:tls_key_sha256:", "ssid:home", "GW-MAC:aabbccddee00", " gw-mac:aabbccddee00")
            .forEach { assertNull(NetworkKey.parse(it), "'$it'") }
    }

    @Test
    fun `parse rejects a MAC that is not spelt the way the app writes it`() {
        assertEquals("gw-mac:aabbccddee00", NetworkKey.parse("gw-mac:aabbccddee00")?.key)
        listOf("gw-mac:AABBCCDDEE00", "gw-mac:aa:bb:cc:dd:ee:00", "gw-mac:ffffffffffff", "gw-mac:01bbccddee00", "gw-mac:zz")
            .forEach { assertNull(NetworkKey.parse(it), it) }
    }

    @Test
    fun `parse rejects a gateway id that the producers would not write`() {
        val hash = "ab".repeat(32)
        assertEquals("gw-id:tls_key_sha256:$hash", NetworkKey.parse("gw-id:tls_key_sha256:$hash")?.key)
        listOf(
            "gw-id:mac_universal:aabbccddeeff", // a MAC kind is the gw-mac key
            "gw-id:mac_local:02bbccddeeff",
            "gw-id:hostname:router", // not a kind
            "gw-id:tls_key_sha256:${hash.uppercase()}", // not lower-case
            "gw-id:tls_key_sha256:ab\u202Ecd", // bidi control
            "gw-id:tls_key_sha256:ab\u0000cd", // control character
            "gw-id:tls_key_sha256:ab\u200Bcd", // invisible
            "gw-id:tls_key_sha256:${"a".repeat(129)}", // over the cap
            "gw-id:${"a".repeat(400)}", // overlong text
            "gw-id:tls_key_sha256", // no value
            "gw-id::value", // no kind
        ).forEach { assertNull(NetworkKey.parse(it), it.take(40)) }
    }

    @Test
    fun `an unproven identifier is never a gw-id`() {
        // a UDN is announced, not authenticated: any host can claim another router's
        val spoofed = lan("192.168.1.1", null, udn("uuid:router-1", proven = false))
        assertEquals(emptyList<NetworkKey>(), NetworkKeys.build(null, "192.168.1.1", null, listOf(spoofed)))
    }

    @Test
    fun `a device merely listing the gateway IP as an extra address does not beat the device at that IP`() {
        val impostor = LanDevice(ip = "192.168.1.66", additionalIps = setOf("192.168.1.1"), identifiers = setOf(udn("uuid:impostor")))
        val real = lan("192.168.1.1", null, udn("uuid:real"))
        val key = NetworkKeys.build(null, "192.168.1.1", null, listOf(impostor, real)).single().key
        assertEquals("gw-id:upnp_udn:uuid:real", key)
    }

    @Test
    fun `an additional address is used only when no device sits at the gateway IP`() {
        val multiHomed = LanDevice(ip = "192.168.1.66", additionalIps = setOf("192.168.1.1"), identifiers = setOf(udn("uuid:multi")))
        assertEquals("gw-id:upnp_udn:uuid:multi", NetworkKeys.build(null, "192.168.1.1", null, listOf(multiHomed)).single().key)
    }

    @Test
    fun `a MAC identifier of the gateway is not a gw-id`() {
        val macOnly = lan("192.168.1.1", null, universalMac("00bbcc000001").copy(proven = true))
        assertEquals(emptyList<NetworkKey>(), NetworkKeys.build(null, "192.168.1.1", null, listOf(macOnly)))
    }

    @Test
    fun `the gateway id is the lowest kind first whatever the offering order`() {
        val one = lan("192.168.1.1", null, smb("guid-b"), udn("uuid:a"))
        val two = lan("192.168.1.1", null, udn("uuid:a"), smb("guid-b"))
        assertEquals("gw-id:upnp_udn:uuid:a", NetworkKeys.build(null, "192.168.1.1", null, listOf(one)).single().key)
        assertEquals("gw-id:upnp_udn:uuid:a", NetworkKeys.build(null, "192.168.1.1", null, listOf(two)).single().key)
    }

    @Test
    fun `a gateway identifier that flattening would change is rejected, not normalised`() {
        // Normalising would let a hostile value collapse onto another device's key material.
        val hostile = lan("192.168.1.1", null, udn("uuid:\n\u0000EVIL\tX"))
        assertEquals(emptyList<NetworkKey>(), NetworkKeys.build(null, "192.168.1.1", null, listOf(hostile)))
    }

    @Test
    fun `a long gateway identifier is clamped`() {
        val long = lan("192.168.1.1", null, udn("uuid:" + "z".repeat(10_000)))
        val key = NetworkKeys.build(null, "192.168.1.1", null, listOf(long)).single().key
        assertEquals("gw-id:upnp_udn:".length + NetworkKeys.MAX_GATEWAY_ID_LENGTH, key.length)
    }

    @Test
    fun `identifiers differing only by invisible characters cannot collide on one key`() {
        for (invisible in listOf("\u2060", "\u200B", "\u202E", "\u00AD", "\u200D")) {
            val spoof = lan("192.168.1.1", null, udn("uuid:a" + invisible + "b"))
            assertEquals(emptyList<NetworkKey>(), NetworkKeys.build(null, "192.168.1.1", null, listOf(spoof)), "U+" + invisible)
        }
        val real = lan("192.168.1.1", null, udn("uuid:ab"))
        assertEquals("gw-id:upnp_udn:uuid:ab", NetworkKeys.build(null, "192.168.1.1", null, listOf(real)).single().key)
    }

    @Test
    fun `a gateway identifier that flattens to nothing yields no key`() {
        val blank = lan("192.168.1.1", null, udn(" \n\t "))
        assertEquals(emptyList<NetworkKey>(), NetworkKeys.build(null, "192.168.1.1", null, listOf(blank)))
    }

    @Test
    fun `a multicast or junk gateway MAC is no key`() {
        assertNull(NetworkKey.gatewayMac("01:00:5e:00:00:01"))
        assertNull(NetworkKey.gatewayMac("not a mac"))
        assertNull(NetworkKey.gatewayMac(null))
    }

    @Test
    fun `the label is the SSID when known, else the subnet, flattened`() {
        assertEquals("Home", NetworkKeys.label("Home", "192.168.1.0/24"))
        assertEquals("192.168.1.0/24", NetworkKeys.label(null, "192.168.1.0/24"))
        assertEquals("a b", NetworkKeys.label("a\nb", null))
        assertNull(NetworkKeys.label(null, null))
    }

    @Test
    fun `the label is clamped by code point without splitting a surrogate pair`() {
        val label = NetworkKeys.label("😀".repeat(500), null)!!
        assertEquals(NetworkKeys.MAX_LABEL_LENGTH, label.codePointCount(0, label.length))
        assertTrue(label.none { Character.isSurrogate(it) } || label.length == 2 * NetworkKeys.MAX_LABEL_LENGTH)
        assertEquals("a".repeat(NetworkKeys.MAX_LABEL_LENGTH), NetworkKeys.label("a".repeat(500), null))
    }

    @Test
    fun `legitimate joiners survive in a label and stray ones do not`() {
        val family = "\uD83D\uDC68\u200D\uD83D\uDC69"
        assertEquals("Wi-Fi " + family, NetworkKeys.label("Wi-Fi " + family, null))
        assertEquals("admin", NetworkKeys.label("ad\u200Dmin", null))
        assertNull(NetworkKeys.label("\u200D", null))
    }

    @Test
    fun `bidi and invisible format characters are stripped from the label`() {
        val hostile = "Ho\u202Eme\u200B\u200F\u2066Wi\u2069Fi\u202A"
        assertEquals("HomeWiFi", NetworkKeys.label(hostile, null))
        assertNull(NetworkKeys.label("\u200B\u202E", null))
    }

    @Test
    fun `the gateway identifier clamp never splits a surrogate pair`() {
        val value = "a".repeat(127) + "\uD83D\uDE00" + "b".repeat(126) // 255 chars, 128th unit is a high surrogate
        val key = NetworkKeys.build(null, "192.168.1.1", null, listOf(lan("192.168.1.1", null, udn(value)))).single().key
        assertEquals("gw-id:upnp_udn:" + "a".repeat(127) + "\uD83D\uDE00", key)
    }

    @Test
    fun `a gateway identifier whose clamp would end on a joiner is rejected`() {
        val value = "\u00E9".repeat(127) + "\u200D" + "\u00E9"
        assertEquals(value, DisplayText.flatten(value)) // valid as a whole: the joiner has non-ASCII neighbours
        assertEquals(emptyList<NetworkKey>(), NetworkKeys.build(null, "192.168.1.1", null, listOf(lan("192.168.1.1", null, udn(value)))))
    }

    @Test
    fun `lowercasing that adds a combining mark past the cap is rejected`() {
        val value = "\u0130" + "\u0301".repeat(4) // valid: one base and four marks; lowercase gives i + U+0307 + four marks
        assertEquals(value, DisplayText.flatten(value))
        assertEquals(emptyList<NetworkKey>(), NetworkKeys.build(null, "192.168.1.1", null, listOf(lan("192.168.1.1", null, udn(value)))))
    }

    private val probe = NetworkKey(Kind.GATEWAY_ID, "tls_key_sha256:" + "ab".repeat(32))

    @Test
    fun `a probe proof names a MAC-less network, strongest first before l3`() {
        val keys = NetworkKeys.build(null, "192.168.1.1", "192.168.1.0/24", emptyList(), probe)
        assertEquals(listOf(Kind.GATEWAY_ID, Kind.L3), keys.map { it.kind })
        assertEquals(probe, keys[0])
    }

    @Test
    fun `a scanned gateway id wins over the probe proof so one network never carries two gateway ids`() {
        val keys = NetworkKeys.build(null, "192.168.1.1", "192.168.1.0/24", listOf(gw), probe)
        assertEquals(listOf("gw-id:upnp_udn:uuid:router-1"), keys.filter { it.kind == Kind.GATEWAY_ID }.map { it.key })
    }

    @Test
    fun `a probe proof that is not a well-formed gateway id is dropped`() {
        listOf(
            NetworkKey(Kind.L3, "ab".repeat(32)),
            NetworkKey(Kind.GATEWAY_MAC, "aabbccddeeff"),
            NetworkKey(Kind.GATEWAY_ID, "mac_universal:aabbccddeeff"),
            NetworkKey(Kind.GATEWAY_ID, "tls_key_sha256:AB\u202ECD"),
            NetworkKey(Kind.GATEWAY_ID, ""),
        ).forEach { bad ->
            val keys = NetworkKeys.build(null, "192.168.1.1", "192.168.1.0/24", emptyList(), bad)
            assertEquals(listOf(Kind.L3), keys.map { it.kind }, bad.key)
        }
    }

    @Test
    fun `a proof alone with no gateway ip still names the network, and l3 alone never does`() {
        assertEquals(listOf(probe), NetworkKeys.build(null, null, null, emptyList(), probe))
        assertTrue(NetworkKeys.build(null, "192.168.1.1", "192.168.1.0/24", emptyList()).none { it.isStrong })
    }
}
