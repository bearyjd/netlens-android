package com.ventouxlabs.netlens.feature.ping.engine

import kotlinx.coroutines.flow.Flow
import com.ventouxlabs.netlens.core.network.IpVersion
import com.ventouxlabs.netlens.feature.ping.model.PingResult

interface Pinger {
    fun ping(host: String, count: Int = 4, version: IpVersion = IpVersion.AUTOMATIC): Flow<PingResult>
    fun pingContinuous(host: String, version: IpVersion = IpVersion.AUTOMATIC): Flow<PingResult>

    /** Whether [host] is a name with no address of the chosen [version], so a run could only fail. */
    suspend fun lacksAddress(host: String, version: IpVersion): Boolean
}
