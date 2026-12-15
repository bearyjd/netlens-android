package com.ventouxlabs.netlens.feature.history

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class SavedServicesTest {

    @Test
    fun `reads the objects mDNS saves`() {
        val json = """[{"name":"nas","type":"_http._tcp.","host":"192.168.1.5","port":"80"},""" +
            """{"name":"tv","type":"_airplay._tcp.","host":"fe80::1","port":"7000"},""" +
            """{"name":"printer","type":"_ipp._tcp.","host":"","port":"0"}]"""

        assertEquals(
            listOf(
                SavedService("nas", "_http._tcp.  192.168.1.5:80"),
                SavedService("tv", "_airplay._tcp.  [fe80::1]:7000"),
                SavedService("printer", "_ipp._tcp."),
            ),
            savedServices(json),
        )
    }

    @Test
    fun `a saved name cannot add a line`() {
        val service = savedServices("""[{"name":"a\nb","type":"_http._tcp."}]""").single()

        assertEquals("a b", service.name)
    }

    @Test
    fun `text that is not a saved service list gives no rows`() {
        assertEquals(emptyList<SavedService>(), savedServices("not json"))
        assertEquals(emptyList<SavedService>(), savedServices("""{"name":"nas"}"""))
    }
}
