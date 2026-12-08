package com.ventouxlabs.netlens.core.network

import java.net.InetAddress
import javax.net.ssl.SSLHandshakeException
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class DefaultNetworkProbeTest {
    private val address = InetAddress.getByAddress(byteArrayOf(8, 8, 8, 8))

    @Test
    fun `connect uses the original network and resolved address`() = runBlocking {
        val result = checkEndpoint({ "vpn" }, { listOf(address) }, { false }) { network, selected ->
            assertEquals("vpn", network)
            assertEquals(address, selected)
        }
        assertEquals(DefaultNetworkProbeResult.Checked(EndpointDns.RESOLVED, EndpointTls.CONNECTED), result)
    }

    @Test
    fun `DNS timeout and empty answers never attempt TLS`() = runBlocking {
        val timeout = checkEndpoint({ "wifi" }, { null }, { false }) { _, _ -> error("Unexpected TLS") }
        val empty = checkEndpoint({ "wifi" }, { emptyList() }, { false }) { _, _ -> error("Unexpected TLS") }
        assertEquals(DefaultNetworkProbeResult.Checked(EndpointDns.TIMED_OUT, EndpointTls.SKIPPED_DNS), timeout)
        assertEquals(DefaultNetworkProbeResult.Checked(EndpointDns.UNRESOLVED, EndpointTls.SKIPPED_DNS), empty)
    }

    @Test
    fun `mixed public and local answers and a configured proxy block direct TLS`() = runBlocking {
        val loopback = InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1))
        val shared = InetAddress.getByAddress(byteArrayOf(100, 64, 0, 1))
        for (local in listOf(loopback, shared)) {
            val mixed = checkEndpoint({ "wifi" }, { listOf(address, local) }, { false }) { _, _ -> error("Unexpected TLS") }
            assertEquals(DefaultNetworkProbeResult.Checked(EndpointDns.RESOLVED, EndpointTls.SKIPPED_ADDRESS), mixed)
        }
        val proxy = checkEndpoint({ "wifi" }, { listOf(address) }, { true }) { _, _ -> error("Unexpected TLS") }
        assertEquals(DefaultNetworkProbeResult.Checked(EndpointDns.RESOLVED, EndpointTls.SKIPPED_PROXY), proxy)
    }

    @Test
    fun `a failed handshake does not erase successful DNS evidence`() = runBlocking {
        val result = checkEndpoint({ "wifi" }, { listOf(address) }, { false }) { _, _ -> throw SSLHandshakeException("failure") }
        assertEquals(DefaultNetworkProbeResult.Checked(EndpointDns.RESOLVED, EndpointTls.FAILED), result)
    }

    @Test
    fun `network changes prevent or discard a connection without a retry`() = runBlocking {
        val beforeTls = listOf("wifi", "vpn").iterator()
        val duringTls = listOf("wifi", "wifi", "vpn").iterator()
        assertEquals(
            DefaultNetworkProbeResult.NetworkChanged,
            checkEndpoint(beforeTls::next, { listOf(address) }, { false }) { _, _ -> error("Unexpected TLS") },
        )
        assertEquals(
            DefaultNetworkProbeResult.NetworkChanged,
            checkEndpoint(duringTls::next, { listOf(address) }, { false }) { _, _ -> },
        )
    }

    @Test
    fun `without a default network no lookup is sent`() = runBlocking {
        val result = checkEndpoint<String>({ null }, { error("Unexpected DNS") }, { false }) { _, _ -> error("Unexpected TLS") }
        assertEquals(DefaultNetworkProbeResult.NoDefaultNetwork, result)
    }
}
