package com.ventouxlabs.netlens.feature.wifi

import com.ventouxlabs.netlens.core.data.model.WifiSurveySessionEntity
import com.ventouxlabs.netlens.feature.wifi.engine.ComparedSpot
import com.ventouxlabs.netlens.feature.wifi.engine.SurveyApComparison
import com.ventouxlabs.netlens.feature.wifi.engine.SurveyComparison
import com.ventouxlabs.netlens.feature.wifi.model.RefreshStatus
import com.ventouxlabs.netlens.feature.wifi.model.WifiNetwork
import com.ventouxlabs.netlens.feature.wifi.model.WifiUiState
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Test

class WifiReportsTest {
    private val earlier = WifiSurveySessionEntity(1, "Morning", "private", 10, 20)
    private val result = SurveyComparison(
        earlier, earlier.copy(id = 2, name = "\u200b+Evening", startedAt = 30),
        listOf(ComparedSpot("\u2067@Loft\r\nA", -81, -71, SurveyApComparison.DIFFERENT)), 2, 1,
    )

    @Test
    fun `untrusted network cells are quoted flattened and cannot start formulas`() {
        val network = WifiNetwork("\u200B=1,\"yes\"\nnext", "private", 2412, 1, 0, -43, "@x", "private")
        val state = WifiUiState(networks = listOf(network), capturedAtMs = 22, refreshStatus = RefreshStatus.FAILED)
        val csv = networkCsv(state)
        assertEquals(2, csv.lines().size)
        assertEquals("\"'=1,\"\"yes\"\" next\",2412,1,-43,\"'@x\",22,true", csv.substringAfter("\r\n"))
        assertFalse(csv.contains("private"))
        val fresh = state.copy(refreshStatus = RefreshStatus.SUCCEEDED, capturedAtMs = null)
        assertEquals(",false", networkCsv(fresh).takeLast(6))
    }

    @Test
    fun `repeated SSIDs keep separate measurements and hidden names remain empty`() {
        val network = WifiNetwork("Home", "private", 2412, 1, 0, -43, "WPA2", "private")
        val csv = networkCsv(WifiUiState(networks = listOf(network, network.copy(level = -55), network.copy(ssid = ""))))
        assertEquals(4, csv.lines().size)
        assertEquals("\"\",2412,1,-43,\"WPA2\",,true", csv.lines().last())
    }

    @Test
    fun `comparison keeps numeric sign and skips without exporting survey SSIDs`() {
        val csv = comparisonCsv(result)
        assertEquals(2, csv.lines().size)
        assertEquals("\"Morning\",10,\"'+Evening\",30,2,1,\"'@Loft A\",-81,-71,10,DIFFERENT", csv.lines().last())
        assertFalse(csv.contains("private"))
        val empty = comparisonCsv(result.copy(spots = emptyList()))
        assertEquals("\"Morning\",10,\"'+Evening\",30,2,1,,,,,", empty.lines().last())
        assertEquals(empty.lines().first().split(',').size, empty.lines().last().split(',').size)
    }
}
