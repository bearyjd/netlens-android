package com.ventouxlabs.netlens.feature.history

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class SavedScanAddressesTest {

    @Test
    fun `only the addresses of saved device objects are listed`() {
        val json = """[{"ip":"10.0.0.2","hostname":"a,b","identifiers":[{"kind":"UPNP_UDN","value":"uuid:x"}]},{"ip":"10.0.0.3"}]"""

        assertEquals(listOf("10.0.0.2", "10.0.0.3"), savedScanAddresses(json))
    }

    @Test
    fun `old rows of plain addresses still list`() {
        assertEquals(listOf("10.0.0.1"), savedScanAddresses("""["10.0.0.1"]"""))
    }

    @Test
    fun `a hostile address cannot add a line and broken text lists nothing`() {
        assertEquals(1, savedScanAddresses("""[{"ip":"10.0.0.1\n10.0.0.99"}]""").single().lines().size)
        assertEquals(emptyList<String>(), savedScanAddresses("not json"))
    }
}
