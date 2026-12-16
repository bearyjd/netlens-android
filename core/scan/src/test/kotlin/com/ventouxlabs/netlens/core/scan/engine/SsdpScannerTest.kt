package com.ventouxlabs.netlens.core.scan.engine

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import com.ventouxlabs.netlens.core.scan.model.SsdpDevice

class SsdpScannerTest {

    @Test
    fun `parse LOCATION from valid response`() {
        val response = buildString {
            appendLine("HTTP/1.1 200 OK")
            appendLine("CACHE-CONTROL: max-age=1800")
            appendLine("LOCATION: http://192.168.1.100:49152/desc.xml")
            appendLine("SERVER: Linux UPnP/1.0")
            appendLine("ST: ssdp:all")
        }
        val location = SsdpScannerImpl.parseLocation(response)
        assertEquals("http://192.168.1.100:49152/desc.xml", location)
    }

    @Test
    fun `parse LOCATION case insensitive`() {
        val response = "location: http://10.0.0.1:80/rootDesc.xml\r\n"
        val location = SsdpScannerImpl.parseLocation(response)
        assertEquals("http://10.0.0.1:80/rootDesc.xml", location)
    }

    @Test
    fun `parse LOCATION returns null when missing`() {
        val response = "HTTP/1.1 200 OK\r\nST: ssdp:all\r\n"
        val location = SsdpScannerImpl.parseLocation(response)
        assertNull(location)
    }

    @Test
    fun `parse device XML extracts all fields`() {
        val xml = """
            <?xml version="1.0"?>
            <root>
                <device>
                    <friendlyName>Living Room TV</friendlyName>
                    <manufacturer>Samsung</manufacturer>
                    <modelName>UN55KS8000</modelName>
                    <deviceType>urn:schemas-upnp-org:device:MediaRenderer:1</deviceType>
                </device>
            </root>
        """.trimIndent()
        val device = SsdpScannerImpl.parseDeviceXml("192.168.1.100", xml)
        assertEquals("192.168.1.100", device.ip)
        assertEquals("Living Room TV", device.friendlyName)
        assertEquals("Samsung", device.manufacturer)
        assertEquals("UN55KS8000", device.modelName)
        assertEquals("urn:schemas-upnp-org:device:MediaRenderer:1", device.deviceType)
    }

    @Test
    fun `parse device XML handles missing tags`() {
        val xml = """
            <?xml version="1.0"?>
            <root>
                <device>
                    <friendlyName>Router</friendlyName>
                </device>
            </root>
        """.trimIndent()
        val device = SsdpScannerImpl.parseDeviceXml("10.0.0.1", xml)
        assertEquals("10.0.0.1", device.ip)
        assertEquals("Router", device.friendlyName)
        assertNull(device.manufacturer)
        assertNull(device.modelName)
        assertNull(device.deviceType)
    }

    @Test
    fun `parse device XML handles empty XML`() {
        val device = SsdpScannerImpl.parseDeviceXml("10.0.0.1", "")
        assertEquals("10.0.0.1", device.ip)
        assertNull(device.friendlyName)
    }

    @Test
    fun `readCapped returns full content when below cap`() {
        val content = "<root><friendlyName>Router</friendlyName></root>"
        val result = SsdpScannerImpl.readCapped(content.reader().buffered(), 1024)
        assertEquals(content, result)
    }

    @Test
    fun `readCapped truncates content that exceeds cap`() {
        val content = "a".repeat(5000)
        val result = SsdpScannerImpl.readCapped(content.reader().buffered(), 1000)
        assertEquals(1000, result.length)
    }

    // Ingestion-level flattening: every tag is device-controlled, and before 2026-08-17 a newline
    // in a friendlyName reached Compose, the notification and Room as-is — the exact forged-row
    // payload DisplayText's doc describes reached every sink that didn't flatten for itself.
    @Test
    fun `parseDeviceXml flattens control characters in device-supplied tags`() {
        val xml = "<friendlyName>nas)\n192.168.1.1 (Router</friendlyName>" +
            "<manufacturer>Acme\u0000Corp</manufacturer>"

        val device = SsdpScannerImpl.parseDeviceXml("10.0.0.9", xml)

        assertEquals("nas) 192.168.1.1 (Router", device.friendlyName)
        assertEquals("Acme Corp", device.manufacturer)
    }

    @Test
    fun `parseDeviceXml treats a tag of pure control characters as absent`() {
        val device = SsdpScannerImpl.parseDeviceXml("10.0.0.9", "<friendlyName>\u0001\u0002</friendlyName>")

        assertNull(device.friendlyName)
    }

    @Test
    fun `admitResponder accepts each IP once and stops at the cap`() {
        val admitted = mutableSetOf<String>()

        assertEquals(true, SsdpScannerImpl.admitResponder(admitted, "10.0.0.1", cap = 2))
        assertEquals(false, SsdpScannerImpl.admitResponder(admitted, "10.0.0.1", cap = 2))
        assertEquals(true, SsdpScannerImpl.admitResponder(admitted, "10.0.0.2", cap = 2))
        assertEquals(false, SsdpScannerImpl.admitResponder(admitted, "10.0.0.3", cap = 2))
        assertEquals(setOf("10.0.0.1", "10.0.0.2"), admitted)
    }

    @Test
    fun `a flood of distinct forged sources is bounded by MAX_RESPONDERS`() {
        val admitted = mutableSetOf<String>()

        val accepted = (1..10_000).count { SsdpScannerImpl.admitResponder(admitted, "172.16.${it / 256}.${it % 256}") }

        assertEquals(SsdpScannerImpl.MAX_RESPONDERS, accepted)
    }
}
