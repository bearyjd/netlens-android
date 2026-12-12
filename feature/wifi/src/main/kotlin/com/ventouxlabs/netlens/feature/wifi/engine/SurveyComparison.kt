package com.ventouxlabs.netlens.feature.wifi.engine

import com.ventouxlabs.netlens.core.data.dao.WifiSurveySnapshot
import com.ventouxlabs.netlens.core.data.model.WifiSurveyPointEntity
import com.ventouxlabs.netlens.core.data.model.WifiSurveySessionEntity
import com.ventouxlabs.netlens.core.network.DisplayText
import java.util.Locale

internal enum class SurveyApComparison { SAME, DIFFERENT, UNKNOWN }

internal data class ComparedSpot(
    val label: String,
    val earlierRssi: Int,
    val laterRssi: Int,
    val servingAp: SurveyApComparison,
) {
    val changeDb: Int get() = laterRssi - earlierRssi
}

internal data class SurveyComparison(
    val earlier: WifiSurveySessionEntity,
    val later: WifiSurveySessionEntity,
    val spots: List<ComparedSpot>,
    val ambiguousNames: Int,
    val unmatchedNames: Int,
)

internal fun compareSurveys(first: WifiSurveySnapshot, second: WifiSurveySnapshot): SurveyComparison {
    val (earlier, later) = listOf(first, second).sortedWith(compareBy({ it.session.startedAt }, { it.session.id }))
    val earlierByName = groupSpots(earlier.points)
    val laterByName = groupSpots(later.points)
    val matched = mutableListOf<ComparedSpot>()
    var ambiguous = 0
    var unmatched = 0
    for (name in earlierByName.keys + laterByName.keys) {
        val earlierSpots = earlierByName[name].orEmpty()
        val laterSpots = laterByName[name].orEmpty()
        when {
            earlierSpots.size > 1 || laterSpots.size > 1 -> ambiguous++
            earlierSpots.isEmpty() || laterSpots.isEmpty() -> unmatched++
            else -> {
                val before = earlierSpots.single()
                val after = laterSpots.single()
                matched += ComparedSpot(
                    label = DisplayText.flatten(before.label).orEmpty(),
                    earlierRssi = before.avgRssi,
                    laterRssi = after.avgRssi,
                    servingAp = compareAccessPoints(before, after),
                )
            }
        }
    }
    return SurveyComparison(earlier.session, later.session, matched, ambiguous, unmatched)
}

internal fun accessPointChanges(points: List<WifiSurveyPointEntity>): Set<Long> =
    points.sortedWith(compareBy({ it.capturedAt }, { it.id }))
        .zipWithNext()
        .mapNotNull { (before, after) -> after.id.takeIf { compareAccessPoints(before, after) == SurveyApComparison.DIFFERENT } }
        .toSet()

private fun groupSpots(points: List<WifiSurveyPointEntity>): Map<String, List<WifiSurveyPointEntity>> =
    points.mapNotNull { point ->
        DisplayText.flatten(point.label)?.lowercase(Locale.ROOT)?.let { it to point }
    }.groupBy({ it.first }, { it.second })

private fun compareAccessPoints(before: WifiSurveyPointEntity, after: WifiSurveyPointEntity): SurveyApComparison {
    val first = usableBssid(before.bssid) ?: return SurveyApComparison.UNKNOWN
    val second = usableBssid(after.bssid) ?: return SurveyApComparison.UNKNOWN
    return if (first == second) SurveyApComparison.SAME else SurveyApComparison.DIFFERENT
}

private fun usableBssid(raw: String?): String? = raw?.lowercase(Locale.ROOT)?.takeIf {
    BSSID_PATTERN.matches(it) && it !in UNAVAILABLE_BSSIDS && it[1].digitToInt(16) % 2 == 0
}

private val BSSID_PATTERN = Regex("[0-9a-f]{2}(:[0-9a-f]{2}){5}")
private val UNAVAILABLE_BSSIDS = setOf("02:00:00:00:00:00", "00:00:00:00:00:00")
