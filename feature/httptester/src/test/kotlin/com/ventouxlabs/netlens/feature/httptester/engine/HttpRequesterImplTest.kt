package com.ventouxlabs.netlens.feature.httptester.engine

import com.ventouxlabs.netlens.core.network.testing.SsrfRedirectProbe
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import com.ventouxlabs.netlens.feature.httptester.model.HttpMethod
import com.ventouxlabs.netlens.feature.httptester.model.HttpRequestConfig
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class HttpRequesterImplTest {

    @Test
    fun `normal 200 response flows through execute correctly`() = runTest {
        val engine = MockEngine { request ->
            assertEquals("example.com", request.url.host)
            respond(
                content = """{"ok":true}""",
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }

        val requester = HttpRequesterImpl(engine)
        val result = requester.execute(
            HttpRequestConfig(
                url = "https://example.com/status",
                method = HttpMethod.GET,
                headers = emptyMap(),
                body = null,
            ),
        )

        assertEquals(HttpStatusCode.OK.value, result.statusCode)
        assertEquals("""{"ok":true}""", result.body)
        assertTrue(result.headers[HttpHeaders.ContentType]?.contains("application/json") == true)
    }

    @Test
    fun `does not follow redirect into private address`() = runTest {
        val probe = SsrfRedirectProbe()

        val requester = HttpRequesterImpl(probe.engine)
        val result = requester.execute(
            HttpRequestConfig(
                url = "https://example.com/redirect",
                method = HttpMethod.GET,
                headers = emptyMap(),
                body = null,
            ),
        )

        probe.assertPrivateHostNotContacted()
        assertEquals(HttpStatusCode.Found.value, result.statusCode)
        assertEquals(listOf(probe.location), result.headers[HttpHeaders.Location])
    }

    @Test
    fun `headers and body from the server are stripped and the body keeps its lines`() = runTest {
        val sent = "{\n  \"a\": \"x\u202Ey\"\n}\u001B[0m"
        val requester = HttpRequesterImpl(
            MockEngine { respond(content = sent, headers = headersOf("X-Note", "safe\u202Etxt")) },
        )

        val result = requester.execute(
            HttpRequestConfig("https://example.com/", HttpMethod.GET, emptyMap(), null),
        )

        assertEquals("{\n  \"a\": \"xy\"\n} [0m", result.body)
        assertEquals(listOf("safetxt"), result.headers["X-Note"])
        assertEquals(sent.length, result.receivedChars)
    }
}
