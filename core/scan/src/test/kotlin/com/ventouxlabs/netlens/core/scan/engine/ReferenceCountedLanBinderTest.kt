package com.ventouxlabs.netlens.core.scan.engine

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ReferenceCountedLanBinderTest {

    /** As strict as the platform: binding to a network that no longer exists fails and changes nothing. */
    private class FakeProcessNetworks : ProcessNetworks<String> {
        @Volatile var bound: String? = null
        val existing = mutableSetOf(ORIGINAL, WIFI)
        val lanNetworks = mutableListOf(WIFI)

        /** A network that is found but goes invalid before it can be bound. */
        var refuseBind = false
        val bindCalls = mutableListOf<String?>()

        fun drop(network: String) {
            existing.remove(network)
            lanNetworks.remove(network)
        }

        fun add(network: String) {
            existing.add(network)
            lanNetworks.add(network)
        }

        override fun findLanNetwork(): String? = lanNetworks.firstOrNull()

        override fun isLanNetwork(network: String): Boolean = network in lanNetworks

        override fun boundNetwork(): String? = bound

        override fun bind(network: String?): Boolean {
            bindCalls.add(network)
            if (network != null && (refuseBind || network !in existing)) return false
            bound = network
            return true
        }
    }

    private val networks = FakeProcessNetworks()
    private val binder = ReferenceCountedLanBinder(networks)

    /** A block that stays inside the binder until [leave] is called. */
    private inner class Holder(scope: TestScope) {
        private val gate = CompletableDeferred<Unit>()
        var told: Boolean? = null
            private set
        val job = scope.launch(UnconfinedTestDispatcher(scope.testScheduler)) {
            binder.withLanNetwork { bound ->
                told = bound
                gate.await()
            }
        }

        fun leave() {
            gate.complete(Unit)
        }
    }

    @Test
    fun `one caller is bound while it runs and the original binding comes back`() = runTest {
        networks.bound = ORIGINAL

        val inside = binder.withLanNetwork { bound -> bound to networks.bound }

        assertEquals(true to WIFI, inside)
        assertEquals(ORIGINAL, networks.bound)
    }

    @Test
    fun `an unbound process is unbound again afterwards`() = runTest {
        binder.withLanNetwork { }

        assertNull(networks.bound)
    }

    @Test
    fun `the first caller leaving does not unbind the second`() = runTest {
        val first = Holder(this)
        val second = Holder(this)

        first.leave()

        assertEquals(true, second.told)
        assertEquals(WIFI, networks.bound)
        second.leave()
    }

    @Test
    fun `the original binding is restored when callers leave in arrival order`() = runTest {
        networks.bound = ORIGINAL
        val first = Holder(this)
        val second = Holder(this)

        first.leave()
        second.leave()

        assertEquals(ORIGINAL, networks.bound)
    }

    @Test
    fun `the original binding is restored when the later caller leaves first`() = runTest {
        networks.bound = ORIGINAL
        val first = Holder(this)
        val second = Holder(this)

        second.leave()
        assertEquals(WIFI, networks.bound)
        first.leave()

        assertEquals(ORIGINAL, networks.bound)
    }

    @Test
    fun `a caller joining a held binding does not switch to another local network`() = runTest {
        val first = Holder(this)
        networks.lanNetworks.add(0, ETHERNET)
        networks.existing.add(ETHERNET)

        val second = Holder(this)

        assertEquals(true, second.told)
        assertEquals(WIFI, networks.bound)
        first.leave()
        second.leave()
    }

    @Test
    fun `with no local network the block runs unbound and nothing is touched`() = runTest {
        networks.lanNetworks.clear()
        networks.bound = ORIGINAL

        val told = binder.withLanNetwork { it }

        assertEquals(false, told)
        assertTrue(networks.bindCalls.isEmpty())
        assertEquals(ORIGINAL, networks.bound)
    }

    @Test
    fun `a caller arriving after a failed bind tries again`() = runTest {
        networks.bound = ORIGINAL
        networks.refuseBind = true
        val first = Holder(this)
        networks.refuseBind = false

        val second = Holder(this)

        assertEquals(false, first.told)
        assertEquals(true, second.told)
        assertEquals(WIFI, networks.bound)

        first.leave()
        assertEquals(WIFI, networks.bound)
        second.leave()
        assertEquals(ORIGINAL, networks.bound)
    }

    @Test
    fun `a caller that failed to bind does not release the binding of one that succeeded`() = runTest {
        networks.refuseBind = true
        val failed = Holder(this)
        networks.refuseBind = false
        val holder = Holder(this)
        val later = Holder(this)

        failed.leave()
        later.leave()

        assertEquals(WIFI, networks.bound)
        holder.leave()
        assertNull(networks.bound)
    }

    @Test
    fun `a caller is not told it is bound to a network that has gone`() = runTest {
        networks.bound = ORIGINAL
        val first = Holder(this)
        networks.drop(WIFI)

        val second = Holder(this)

        assertEquals(false, second.told)
        second.leave()
        first.leave()
        assertEquals(ORIGINAL, networks.bound)
    }

    @Test
    fun `a caller arriving after the held network was replaced binds the new one`() = runTest {
        networks.bound = ORIGINAL
        val first = Holder(this)
        networks.drop(WIFI)
        networks.add(ETHERNET)

        val second = Holder(this)

        assertEquals(true, second.told)
        assertEquals(ETHERNET, networks.bound)
        first.leave()
        assertEquals(ETHERNET, networks.bound)
        second.leave()
        assertEquals(ORIGINAL, networks.bound)
    }

    @Test
    fun `a caller arriving after the binding was removed from outside binds again`() = runTest {
        val first = Holder(this)
        networks.bound = null

        val second = Holder(this)

        assertEquals(true, second.told)
        assertEquals(WIFI, networks.bound)
        first.leave()
        second.leave()
    }

    @Test
    fun `an original network that has gone leaves the process unbound, not pinned to the LAN`() = runTest {
        networks.bound = ORIGINAL

        binder.withLanNetwork { networks.drop(ORIGINAL) }

        assertNull(networks.bound)
    }

    @Test
    fun `a block that throws releases its binding`() = runTest {
        val result = runCatching { binder.withLanNetwork<Unit> { error("scan failed") } }

        assertTrue(result.exceptionOrNull() is IllegalStateException)
        assertNull(networks.bound)
    }

    @Test
    fun `a cancelled caller releases its binding`() = runTest {
        val first = Holder(this)
        val second = Holder(this)

        first.job.cancelAndJoin()
        assertEquals(WIFI, networks.bound)
        second.job.cancelAndJoin()

        assertNull(networks.bound)
    }

    @Test
    fun `callers on many threads stay bound and leave the original binding behind`() = runTest {
        networks.bound = ORIGINAL

        val seen = coroutineScope {
            List(200) {
                async(Dispatchers.Default) {
                    binder.withLanNetwork { bound ->
                        val before = networks.bound
                        yield()
                        Triple(bound, before, networks.bound)
                    }
                }
            }.awaitAll()
        }

        assertEquals(setOf(Triple(true, WIFI, WIFI)), seen.toSet())
        assertEquals(ORIGINAL, networks.bound)
    }

    private companion object {
        const val ORIGINAL = "original"
        const val WIFI = "wifi"
        const val ETHERNET = "ethernet"
    }
}
