package com.ventouxlabs.netlens.core.network

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class NetworkAddressTest {

    @Test
    fun `slash 24 masks to network boundary`() {
        assertEquals("192.168.1.0", calculateNetworkAddress("192.168.1.100", 24))
    }

    @Test
    fun `slash 24 with zero host`() {
        assertEquals("192.168.1.0", calculateNetworkAddress("192.168.1.0", 24))
    }

    @Test
    fun `slash 8 masks to class A boundary`() {
        assertEquals("10.0.0.0", calculateNetworkAddress("10.0.0.5", 8))
    }

    @Test
    fun `slash 16 masks to class B boundary`() {
        assertEquals("172.16.0.0", calculateNetworkAddress("172.16.5.130", 16))
    }

    @Test
    fun `slash 28 masks to non-octet boundary`() {
        assertEquals("172.16.5.128", calculateNetworkAddress("172.16.5.130", 28))
    }

    @Test
    fun `slash 32 returns same address`() {
        assertEquals("192.168.1.1", calculateNetworkAddress("192.168.1.1", 32))
    }

    @Test
    fun `slash 0 returns all zeros`() {
        assertEquals("0.0.0.0", calculateNetworkAddress("192.168.1.1", 0))
    }

    @Test
    fun `invalid ip returns input unchanged`() {
        assertEquals("not-an-ip", calculateNetworkAddress("not-an-ip", 24))
    }

    @Test
    fun `slash 20 masks correctly`() {
        assertEquals("10.0.16.0", calculateNetworkAddress("10.0.31.254", 20))
    }

    @Test
    fun `spread host addresses are the first, middle and last hosts of the range`() {
        assertEquals(listOf("192.168.1.1", "192.168.1.127", "192.168.1.254"), spreadHostAddresses("192.168.1.20", 24))
        assertEquals(listOf("10.4.0.1", "10.4.127.255", "10.4.255.254"), spreadHostAddresses("10.4.9.9", 16))
        assertEquals(listOf("172.16.5.129", "172.16.5.135", "172.16.5.142"), spreadHostAddresses("172.16.5.130", 28))
    }

    @Test
    fun `the last range of the address space does not overflow`() {
        assertEquals(
            listOf("255.255.255.1", "255.255.255.127", "255.255.255.254"),
            spreadHostAddresses("255.255.255.255", 24),
        )
    }

    @Test
    fun `a range with two hosts lists each once`() {
        assertEquals(listOf("192.168.1.9", "192.168.1.10"), spreadHostAddresses("192.168.1.9", 30))
    }

    @Test
    fun `an address with no range to spread over stands for itself`() {
        assertEquals(listOf("192.168.1.9"), spreadHostAddresses("192.168.1.9", 32))
        assertEquals(listOf("192.168.1.9"), spreadHostAddresses("192.168.1.9", 31))
        assertEquals(listOf("nas"), spreadHostAddresses("nas", 24))
        assertEquals(listOf("192.168.1.999"), spreadHostAddresses("192.168.1.999", 24))
    }
}
