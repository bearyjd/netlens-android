package com.ventouxlabs.netlens.core.scan.model

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class ScanComparisonTest {
    private val first = SnapshotHost("192.168.1.10", "00:11:22:33:44:55")
    private val second = SnapshotHost("192.168.1.11", "00:11:22:33:44:66")

    @Test
    fun `unique universal MAC wins over reused IP`() {
        val moved = first.copy(ip = second.ip, macAddress = "001122334455")
        val reused = second.copy(ip = first.ip)
        val changes = compareSnapshotHosts(listOf(first, second), listOf(moved, reused), true, true)
        assertEquals(
            setOf(
                ScanDifference(ScanChange.ADDRESS_CHANGED, first.ip, moved.ip),
                ScanDifference(ScanChange.ADDRESS_CHANGED, second.ip, reused.ip),
            ),
            changes.toSet(),
        )
    }

    @Test
    fun `an incomplete scan does not establish absence`() {
        val earlier = listOf(first)
        val later = listOf(second)
        val changes = compareSnapshotHosts(earlier, later, earlierComplete = true, laterComplete = false)
        assertEquals(listOf(ScanChange.UNCERTAIN, ScanChange.NEW_IN_LATER), changes.map { it.change })
        val reverse = compareSnapshotHosts(earlier, later, earlierComplete = false, laterComplete = true)
        assertEquals(listOf(ScanChange.NOT_SEEN, ScanChange.UNCERTAIN), reverse.map { it.change })
    }

    @Test
    fun `a duplicate identifier cannot establish a move or an absent device`() {
        val duplicate = first.copy(ip = "192.168.1.12")
        val changes = compareSnapshotHosts(listOf(first, duplicate), listOf(first.copy(ip = second.ip)), true, true)
        assertEquals(List(3) { ScanChange.UNCERTAIN }, changes.map { it.change })
    }

    @Test
    fun `same IP is tentative and differing MACs contradict it`() {
        val addressOnly = compareSnapshotHosts(listOf(first), listOf(first.copy(macAddress = null)), true, true)
        assertEquals(listOf(ScanChange.SAME_ADDRESS), addressOnly.map { it.change })
        val differentMac = compareSnapshotHosts(listOf(first), listOf(second.copy(ip = first.ip)), true, true)
        assertEquals(listOf(ScanChange.NOT_SEEN, ScanChange.NEW_IN_LATER), differentMac.map { it.change })
    }

    @Test
    fun `locally administered and multicast MACs do not establish identity`() {
        for (mac in listOf("02:11:22:33:44:55", "01:11:22:33:44:55", null)) {
            val changes = compareSnapshotHosts(
                listOf(first.copy(macAddress = mac)), listOf(second.copy(macAddress = mac)), true, true,
            )
            assertEquals(List(2) { ScanChange.UNCERTAIN }, changes.map { it.change })
        }
    }
}
