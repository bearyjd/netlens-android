package com.ventouxlabs.netlens.core.network

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class DefaultNetworkEvidenceTest {
    private val portalOverVpn = DefaultNetworkEvidence.Reported(
        transports = setOf(EvidenceTransport.WIFI, EvidenceTransport.CELLULAR),
        usesVpn = true,
        internetValidated = false,
        captivePortalDetected = true,
    )

    @Test
    fun `stable reads preserve reported transports VPN context and independent capabilities`() {
        assertEquals(
            portalOverVpn,
            readStableDefaultNetwork(activeNetwork = { "default" }, readCapabilities = { portalOverVpn }),
        )
        val unknown = portalOverVpn.copy(transports = emptySet(), captivePortalDetected = false)
        assertEquals(unknown, readStableDefaultNetwork({ "default" }) { unknown })
    }

    @Test
    fun `a changed or lost default discards the earlier capabilities`() {
        for (after in listOf("new", null)) {
            val networks = listOf("original", after).iterator()
            assertEquals(
                DefaultNetworkEvidence.NetworkChanged,
                readStableDefaultNetwork(networks::next) { portalOverVpn },
            )
        }
    }

    @Test
    fun `no default is not the same as missing capabilities or permission`() {
        assertEquals(
            DefaultNetworkEvidence.NoDefaultNetwork,
            readStableDefaultNetwork<String>({ null }) { error("No network to read") },
        )
        assertEquals(DefaultNetworkEvidence.Unavailable, readStableDefaultNetwork({ "default" }) { null })
        assertEquals(
            DefaultNetworkEvidence.Unavailable,
            readStableDefaultNetwork({ "default" }) { throw SecurityException() },
        )
    }

    @Test
    fun `a newly appeared default returns changed instead of no network`() {
        val networks = listOf(null, "new").iterator()
        assertEquals(
            DefaultNetworkEvidence.NetworkChanged,
            readStableDefaultNetwork(networks::next) { error("No initial network to read") },
        )
    }
}
