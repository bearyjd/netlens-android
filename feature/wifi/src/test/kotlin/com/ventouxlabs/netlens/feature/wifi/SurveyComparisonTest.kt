package com.ventouxlabs.netlens.feature.wifi

import com.ventouxlabs.netlens.core.data.dao.WifiSurveySnapshot
import com.ventouxlabs.netlens.core.data.model.WifiSurveyPointEntity
import com.ventouxlabs.netlens.core.data.model.WifiSurveySessionEntity
import com.ventouxlabs.netlens.feature.wifi.engine.ComparedSpot
import com.ventouxlabs.netlens.feature.wifi.engine.SurveyApComparison
import com.ventouxlabs.netlens.feature.wifi.engine.accessPointChanges
import com.ventouxlabs.netlens.feature.wifi.engine.compareSurveys
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class SurveyComparisonTest {
    private val firstAp = "00:11:22:33:44:aa"
    private val secondAp = "00:11:22:33:44:bb"

    @Test
    fun `unique names match after flattening and chronological order determines the sign`() {
        val earlier = snapshot(1, point(1, "Upstairs\n hall", -75, firstAp))
        val later = snapshot(2, point(2, "upstairs hall", -62, secondAp))
        val result = compareSurveys(later, earlier)

        assertEquals(1L, result.earlier.id)
        assertEquals(ComparedSpot("Upstairs hall", -75, -62, SurveyApComparison.DIFFERENT), result.spots.single())
        assertEquals(13, result.spots.single().changeDb)
    }

    @Test
    fun `duplicate names are never guessed and unmatched names are counted separately`() {
        val earlier = snapshot(1, point(1, "Hall"), point(2, "HALL"), point(3, "Garage"))
        val later = snapshot(2, point(4, "Hall"), point(5, "Kitchen"))
        val result = compareSurveys(earlier, later)

        assertEquals(emptyList<ComparedSpot>(), result.spots)
        assertEquals(1, result.ambiguousNames)
        assertEquals(2, result.unmatchedNames)
    }

    @Test
    fun `placeholder and missing APs do not establish a change across a gap`() {
        val points = listOf(
            point(4, "Fourth", bssid = firstAp),
            point(1, "First", bssid = firstAp),
            point(2, "Second", bssid = "02:00:00:00:00:00"),
            point(3, "Third", bssid = secondAp),
            point(5, "Fifth", bssid = firstAp.uppercase()),
        )
        assertEquals(setOf(4L), accessPointChanges(points))
        val comparison = compareSurveys(snapshot(1, points[2]), snapshot(2, points[2].copy(bssid = null)))
        assertEquals(SurveyApComparison.UNKNOWN, comparison.spots.single().servingAp)
    }

    @Test
    fun `only distinct completed surveys with points can be loaded`() = runTest {
        val dao = InMemoryWifiSurveyDao()
        val firstId = dao.insertSession(snapshot(1, point(1, "Hall")).session)
        val secondId = dao.insertSession(snapshot(2, point(2, "Hall")).session.copy(endedAt = null))
        dao.insertPoint(point(1, "Hall").copy(sessionId = firstId))
        dao.insertPoint(point(2, "Hall").copy(sessionId = secondId))

        assertNull(dao.completedPair(firstId, firstId))
        assertNull(dao.completedPair(firstId, secondId))
        dao.endSession(secondId, 200)
        assertNotNull(dao.completedPair(firstId, secondId))
        dao.deleteSession(secondId)
        assertNull(dao.completedPair(firstId, secondId))
    }

    private fun snapshot(id: Long, vararg points: WifiSurveyPointEntity) = WifiSurveySnapshot(
        WifiSurveySessionEntity(id = id, name = "Walk $id", ssid = null, startedAt = id, endedAt = id + 10),
        points.toList(),
    )

    private fun point(id: Long, name: String, rssi: Int = -65, bssid: String? = firstAp) =
        WifiSurveyPointEntity(id, 1, name, id, rssi, rssi, rssi, 5, bssid, 2412, 1, 30)
}
