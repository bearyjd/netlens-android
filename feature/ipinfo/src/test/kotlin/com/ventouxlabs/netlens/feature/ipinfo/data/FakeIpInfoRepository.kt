package com.ventouxlabs.netlens.feature.ipinfo.data

import kotlinx.coroutines.CompletableDeferred
import com.ventouxlabs.netlens.feature.ipinfo.model.IpInfoResponse

class FakeIpInfoRepository : IpInfoRepository {
    var result: Result<IpInfoResponse> = Result.failure(IllegalStateException("No result configured"))
    var ipv6Result: Result<IpInfoResponse> = Result.failure(IllegalStateException("No IPv6"))

    /** While set, the IPv6 lookup waits for it. */
    var ipv6Gate: CompletableDeferred<Unit>? = null
    private var gate: CompletableDeferred<Unit>? = null

    fun enableSuspend() { gate = CompletableDeferred() }
    fun resume() { gate?.complete(Unit) }

    override suspend fun fetchIpInfo(): Result<IpInfoResponse> {
        gate?.await()
        return result
    }

    override suspend fun fetchIpv6Info(): Result<IpInfoResponse> {
        ipv6Gate?.await()
        return ipv6Result
    }
}
