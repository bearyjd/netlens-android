package com.ventouxlabs.netlens.widget

import androidx.datastore.preferences.core.mutablePreferencesOf
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class WidgetIpTextTest {

    @Test
    fun `text from the IP lookup cannot break a line or reorder text`() {
        val crafted = "Example\n\u202ENet"
        val state = mutablePreferencesOf(
            WidgetStateDefinition.ISP_NAME to crafted,
            WidgetStateDefinition.ASN_NAME to crafted,
            WidgetStateDefinition.COUNTRY_NAME to crafted,
            WidgetStateDefinition.COUNTRY_CODE to crafted,
        ).toWidgetState()

        assertEquals(
            List(4) { "Example Net" },
            listOf(state.ispName, state.asnName, state.countryName, state.countryCode),
        )
    }
}
