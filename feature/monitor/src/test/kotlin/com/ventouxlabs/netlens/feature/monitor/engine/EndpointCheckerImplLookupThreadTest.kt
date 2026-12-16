package com.ventouxlabs.netlens.feature.monitor.engine

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Test

class EndpointCheckerImplLookupThreadTest {

    @Test
    fun `the name lookup leaves the calling thread`() = runTest {
        val caller = Thread.currentThread()
        var lookup: Thread? = null
        val subject = EndpointCheckerImpl(MockEngine { respond("ok") }) {
            lookup = Thread.currentThread()
            false
        }

        subject.check("https://example.com")

        assertNotNull(lookup)
        assertNotEquals(caller, lookup)
    }
}
