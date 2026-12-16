package com.ventouxlabs.netlens.feature.tls

import com.ventouxlabs.netlens.core.data.preferences.TlsTargetOptions
import com.ventouxlabs.netlens.feature.tls.model.TlsInspectResult
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class TlsTargetFormTest {

    @Test
    fun `a numeric port is used as typed`() {
        assertEquals(8443, inspectionPort("8443"))
        assertEquals(0, inspectionPort("0"))
        assertEquals(70000, inspectionPort("70000"))
    }

    @Test
    fun `an empty or oversized port falls back to 443`() {
        assertEquals(443, inspectionPort(""))
        assertEquals(443, inspectionPort("99999999999"))
    }

    @Test
    fun `save offers the inspected host and port`() {
        val result = TlsInspectResult("a.example", 8443, "TLSv1.3", "cipher", emptyList(), namesHost = true)

        assertEquals(TlsTargetOptions("a.example", 8443), result.toTargetOptions())
    }
}
