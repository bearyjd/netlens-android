package com.ventouxlabs.netlens.feature.ipinfo.data

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class IpInfoRepositoryImplTest {

    private var networkId: Long? = 1L
    private val requested = mutableListOf<String>()
    private var status = HttpStatusCode.OK
    private var ipv6Answer = "2001:db8::7"
    private var duringRequest: () -> Unit = {}

    private val client = HttpClient(
        MockEngine { request ->
            requested += request.url.toString()
            duringRequest()
            val ip = if (request.url.host == "v6.ipinfo.io") ipv6Answer else "203.0.113.1"
            respond(
                if (status == HttpStatusCode.OK) """{"ip":"$ip","readme":"x"}""" else """{"status":429}""",
                status,
                headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
            )
        },
    ) {
        install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
    }
    private val repository = IpInfoRepositoryImpl(client, { networkId })

    @Test
    fun `each version is asked at its own address and kept separately`() = runTest {
        repeat(2) {
            assertEquals("203.0.113.1", repository.fetchIpInfo().getOrThrow().ip)
            assertEquals("2001:db8::7", repository.fetchIpv6Info().getOrThrow().ip)
        }
        assertEquals(listOf("https://ipinfo.io/json", "https://v6.ipinfo.io/json"), requested)
    }

    @Test
    fun `another network is looked up again`() = runTest {
        repository.fetchIpInfo()
        networkId = 2L
        repository.fetchIpInfo()
        assertEquals(2, requested.size)
    }

    @Test
    fun `an answer is not kept when the network changed during the request`() = runTest {
        duringRequest = { networkId = 2L }
        repository.fetchIpInfo()
        repository.fetchIpInfo()
        assertEquals(2, requested.size)
    }

    @Test
    fun `anything but an IPv6 address is refused as the IPv6 result and not kept`() = runTest {
        for (answer in listOf("203.0.113.1", "::ffff:203.0.113.1", "fe80::1", "v6.example", "")) {
            ipv6Answer = answer
            assertTrue(repository.fetchIpv6Info().isFailure, answer)
        }
        assertEquals(5, requested.size)
    }

    @Test
    fun `an error reply is a failure, not a result without an address`() = runTest {
        status = HttpStatusCode.TooManyRequests
        assertEquals("IPinfo answered with HTTP 429", repository.fetchIpInfo().exceptionOrNull()?.message)
    }
}
