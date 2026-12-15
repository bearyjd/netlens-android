package com.ventouxlabs.netlens.feature.httptester.engine

import com.ventouxlabs.netlens.feature.httptester.model.HttpMethod
import com.ventouxlabs.netlens.feature.httptester.model.HttpRequestConfig
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Test

class HttpRequesterImplLookupThreadTest {

    @Test
    fun `the name lookup leaves the calling thread`() = runTest {
        val caller = Thread.currentThread()
        var lookup: Thread? = null
        val subject = HttpRequesterImpl(MockEngine { respond("ok") }) {
            lookup = Thread.currentThread()
            false
        }

        subject.execute(HttpRequestConfig("https://example.com", HttpMethod.GET, emptyMap(), null))

        assertNotNull(lookup)
        assertNotEquals(caller, lookup)
    }
}
