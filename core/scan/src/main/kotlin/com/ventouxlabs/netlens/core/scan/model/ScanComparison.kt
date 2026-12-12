package com.ventouxlabs.netlens.core.scan.model

import com.ventouxlabs.netlens.core.scan.model.identity.MacAddresses

data class SnapshotHost(val ip: String, val macAddress: String? = null)

enum class ScanChange { ADDRESS_CHANGED, SAME_ADDRESS, NEW_IN_LATER, NOT_SEEN, UNCERTAIN }

data class ScanDifference(val change: ScanChange, val earlierIp: String?, val laterIp: String?)

fun compareSnapshotHosts(
    earlier: List<SnapshotHost>,
    later: List<SnapshotHost>,
    earlierComplete: Boolean,
    laterComplete: Boolean,
): List<ScanDifference> {
    val earlierMacs = earlier.map(::strongMac)
    val laterMacs = later.map(::strongMac)
    val earlierByMac = uniqueIndexes(earlierMacs)
    val laterByMac = uniqueIndexes(laterMacs)
    val earlierMacSet = earlierMacs.toHashSet()
    val laterMacSet = laterMacs.toHashSet()
    val earlierByIp = uniqueIndexes(earlier.map { it.ip })
    val laterByIp = uniqueIndexes(later.map { it.ip })
    val matchedEarlier = mutableSetOf<Int>()
    val matchedLater = mutableSetOf<Int>()
    return buildList {
        fun match(earlierIndex: Int, laterIndex: Int) {
            matchedEarlier.add(earlierIndex)
            matchedLater.add(laterIndex)
            val earlierIp = earlier[earlierIndex].ip
            val laterIp = later[laterIndex].ip
            val change = if (earlierIp == laterIp) ScanChange.SAME_ADDRESS else ScanChange.ADDRESS_CHANGED
            add(ScanDifference(change, earlierIp, laterIp))
        }

        for ((mac, earlierIndex) in earlierByMac) {
            laterByMac[mac]?.let { match(earlierIndex, it) }
        }
        for ((ip, earlierIndex) in earlierByIp) {
            val laterIndex = laterByIp[ip] ?: continue
            if (earlierIndex in matchedEarlier || laterIndex in matchedLater) continue
            val earlierMac = observedMac(earlier[earlierIndex])
            val laterMac = observedMac(later[laterIndex])
            if (earlierMac == null || laterMac == null || earlierMac == laterMac) match(earlierIndex, laterIndex)
        }
        earlier.forEachIndexed { index, host ->
            if (index !in matchedEarlier) {
                val mac = earlierMacs[index]
                val distinct = mac != null && earlierByMac[mac] == index && mac !in laterMacSet
                val change = if (distinct && laterComplete) ScanChange.NOT_SEEN else ScanChange.UNCERTAIN
                add(ScanDifference(change, host.ip, null))
            }
        }
        later.forEachIndexed { index, host ->
            if (index !in matchedLater) {
                val mac = laterMacs[index]
                val distinct = mac != null && laterByMac[mac] == index && mac !in earlierMacSet
                val change = if (distinct && earlierComplete) ScanChange.NEW_IN_LATER else ScanChange.UNCERTAIN
                add(ScanDifference(change, null, host.ip))
            }
        }
    }
}

private fun uniqueIndexes(values: List<String?>): Map<String, Int> {
    val indexes = mutableMapOf<String, Int>()
    val duplicates = mutableSetOf<String>()
    values.forEachIndexed { index, value ->
        if (value != null && indexes.put(value, index) != null) duplicates.add(value)
    }
    duplicates.forEach(indexes::remove)
    return indexes
}

private fun observedMac(host: SnapshotHost): String? =
    MacAddresses.normalize(host.macAddress)?.takeUnless(MacAddresses::isMulticast)

private fun strongMac(host: SnapshotHost): String? =
    observedMac(host)?.takeUnless(MacAddresses::isLocallyAdministered)
