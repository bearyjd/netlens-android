package com.ventouxlabs.netlens.feature.ipinfo.data

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.ventouxlabs.netlens.feature.ipinfo.di.IpInfoHttpClient
import com.ventouxlabs.netlens.feature.ipinfo.model.IpInfoResponse
import com.ventouxlabs.netlens.core.network.isIpv6Target
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject

class IpInfoRepositoryImpl @Inject constructor(
    @IpInfoHttpClient private val client: HttpClient,
    private val activeNetwork: ActiveNetwork,
) : IpInfoRepository {

    private class Cached(val response: IpInfoResponse, val networkId: Long, val at: Long)

    private val cache = ConcurrentHashMap<String, Cached>()

    override suspend fun fetchIpInfo(): Result<IpInfoResponse> = fetch(IPINFO_URL)

    override suspend fun fetchIpv6Info(): Result<IpInfoResponse> = fetch(IPINFO_V6_URL) { response ->
        // Something on the way (a proxy, a rewritten DNS answer) can turn this into an IPv4 connection.
        check(isIpv6Target(response.ip)) { "The answer has no IPv6 address" }
    }

    private suspend fun fetch(url: String, validate: (IpInfoResponse) -> Unit = {}): Result<IpInfoResponse> {
        val networkId = activeNetwork.id()
        cache[url]?.let {
            if (it.networkId == networkId && System.currentTimeMillis() - it.at < CACHE_TTL_MS) {
                return Result.success(it.response)
            }
        }
        return try {
            val response = withContext(Dispatchers.IO) {
                val reply = client.get(url)
                // An error reply is JSON too, and would be read as a result without an address.
                check(reply.status.isSuccess()) { "IPinfo answered with HTTP ${reply.status.value}" }
                reply.body<IpInfoResponse>()
            }
            validate(response)
            // After a change in the middle of the request, nobody knows which network it describes.
            if (networkId != null && activeNetwork.id() == networkId) {
                cache[url] = Cached(response, networkId, System.currentTimeMillis())
            }
            Result.success(response)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private companion object {
        const val IPINFO_URL = "https://ipinfo.io/json"

        // Has only an IPv6 address, so a reply always describes an IPv6 connection. IPinfo's newer
        // v6.api.ipinfo.io refuses requests without an account token.
        const val IPINFO_V6_URL = "https://v6.ipinfo.io/json"
        const val CACHE_TTL_MS = 60 * 60 * 1000L // 1 hour
    }
}
