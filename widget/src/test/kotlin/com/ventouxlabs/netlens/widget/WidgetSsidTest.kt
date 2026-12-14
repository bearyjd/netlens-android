package com.ventouxlabs.netlens.widget

import androidx.datastore.preferences.core.mutablePreferencesOf
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class WidgetSsidTest {

    private fun shownSsid(stored: String) =
        mutablePreferencesOf(WidgetStateDefinition.SSID to stored).toWidgetState().ssid

    @Test
    fun `a stored network name cannot break a line or reorder text`() {
        assertEquals("home gnp", shownSsid("home\n\u202Egnp"))
    }

    @Test
    fun `an ordinary name is shown as it is`() {
        assertEquals("HomeWiFi", shownSsid("HomeWiFi"))
    }

    @Test
    fun `a name with nothing visible reads as no name`() {
        assertNull(shownSsid("\u202E\n"))
    }
}
