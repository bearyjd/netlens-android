package com.ventouxlabs.netlens.feature.traceroute

import com.ventouxlabs.netlens.core.network.IpVersion
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelStore
import app.cash.turbine.test
import app.cash.turbine.TurbineTestContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import com.ventouxlabs.netlens.core.data.dao.TracerouteHistoryDao
import com.ventouxlabs.netlens.core.data.model.TracerouteHistoryEntry
import com.ventouxlabs.netlens.core.network.LocalTargetAccess
import com.ventouxlabs.netlens.core.network.ProbeInterceptionDetector
import com.ventouxlabs.netlens.core.network.UNUSED_IPV4_HOSTS
import com.ventouxlabs.netlens.core.network.testing.FakeProbeInterceptionDetector
import com.ventouxlabs.netlens.core.network.testing.FakeLocalNetworkAccess
import com.ventouxlabs.netlens.core.network.testing.testLocalTargetAccess
import kotlinx.coroutines.CompletableDeferred
import com.ventouxlabs.netlens.feature.traceroute.engine.FakeTracer
import com.ventouxlabs.netlens.feature.traceroute.engine.HopGeolocator
import com.ventouxlabs.netlens.feature.traceroute.engine.PingFailedException
import com.ventouxlabs.netlens.feature.traceroute.engine.TtlAnswer
import com.ventouxlabs.netlens.feature.traceroute.model.HopLocation
import com.ventouxlabs.netlens.feature.traceroute.model.MAX_LATER_ADDRESSES_PER_HOP
import com.ventouxlabs.netlens.feature.traceroute.model.MAX_LATER_ADDRESSES_PER_TRACE
import com.ventouxlabs.netlens.feature.traceroute.model.MAX_ROUNDS
import com.ventouxlabs.netlens.feature.traceroute.model.TracerouteHop
import com.ventouxlabs.netlens.feature.traceroute.model.TracerouteUiState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

@OptIn(ExperimentalCoroutinesApi::class)
class TracerouteViewModelTest {

    private lateinit var fakeTracer: FakeTracer
    private lateinit var viewModel: TracerouteViewModel
    private lateinit var detector: FakeProbeInterceptionDetector
    private lateinit var historyDao: FakeTracerouteHistoryDao
    private lateinit var geolocator: FakeHopGeolocator
    private val localAccess = FakeLocalNetworkAccess()
    private lateinit var localTargets: LocalTargetAccess

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        fakeTracer = FakeTracer()
        localTargets = testLocalTargetAccess(localAccess, names = NAMES)
        detector = FakeProbeInterceptionDetector()
        historyDao = FakeTracerouteHistoryDao()
        geolocator = FakeHopGeolocator()
        viewModel = TracerouteViewModel(fakeTracer, historyDao, geolocator, detector, SavedStateHandle(), localTargets)
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `initial state has defaults`() = runTest {
        viewModel.state.test {
            val state = awaitItem()
            assertEquals(TracerouteUiState(), state)
            assertEquals("", state.host)
            assertEquals(emptyList<TracerouteHop>(), state.hops)
            assertFalse(state.isTracing)
            assertNull(state.error)
        }
    }

    @Test
    fun `only a finished trace offers its own host for saving`() = runTest {
        fakeTracer.hops = listOf(TracerouteHop(hopNumber = 1, ip = "192.168.1.1", rttMs = listOf(1f)))
        assertNull(viewModel.state.value.completedHost)

        viewModel.startTrace("example.com")
        viewModel.onHostChange("typed.afterwards")
        assertEquals("example.com", viewModel.state.value.completedHost)

        fakeTracer.error = RuntimeException("Host not found")
        viewModel.startTrace("nonexistent.host")
        assertNull(viewModel.state.value.completedHost)
    }

    @Test
    fun `spaces typed after dots are removed before tracing`() = runTest {
        fakeTracer.hops = listOf(TracerouteHop(hopNumber = 1, ip = "192.168.1.1", rttMs = listOf(1f)))
        viewModel.onHostChange("example. com ")

        viewModel.startTrace(viewModel.state.value.host)

        assertEquals("example.com", viewModel.state.value.host)
        assertEquals("example.com", viewModel.state.value.completedHost)
        assertEquals(listOf("example.com"), historyDao.inserted.map { it.host })
    }

    @Test
    fun `run target validates before tracing`() = runTest {
        assertFalse(viewModel.runTarget("a@b"))
        assertTrue(historyDao.inserted.isEmpty())
        fakeTracer.hops = listOf(TracerouteHop(hopNumber = 1, ip = "192.168.1.1", rttMs = listOf(1f)))
        assertTrue(viewModel.runTarget("example.com"))
        assertEquals(listOf("example.com"), historyDao.inserted.map { it.host })
    }

    @Test
    fun `opening a target fills the host without tracing`() = runTest {
        fakeTracer.hops = listOf(TracerouteHop(hopNumber = 1, ip = "192.168.1.1", rttMs = listOf(1f)))
        viewModel.startTrace("example.com")

        assertTrue(viewModel.openTarget("router.local"))

        assertEquals(TracerouteUiState(host = "router.local"), viewModel.state.value)
        assertEquals(1, historyDao.inserted.size)
    }

    @Test
    fun `an opened target survives recreation with the same initial host`() = runTest {
        val savedState = SavedStateHandle()
        val original = TracerouteViewModel(fakeTracer, historyDao, geolocator, detector, savedState, localTargets)
        original.applyInitialHost("handed.off")
        original.openTarget("router.local")
        original.applyInitialHost("handed.off")
        assertEquals("router.local", original.state.value.host)

        val restored = TracerouteViewModel(fakeTracer, historyDao, geolocator, detector, savedState, localTargets)
        restored.applyInitialHost("handed.off")
        assertEquals("router.local", restored.state.value.host)

        restored.applyInitialHost("another.handoff")
        assertEquals("another.handoff", restored.state.value.host)
    }

    @Test
    fun `a trace that fails after its first hop is not offered for saving`() = runTest {
        fakeTracer.hops = listOf(TracerouteHop(hopNumber = 1, ip = "192.168.1.1", rttMs = listOf(1f)))
        fakeTracer.beforeCompletion = { throw RuntimeException("stream closed") }

        viewModel.startTrace("example.com")

        assertEquals("stream closed", viewModel.state.value.error)
        assertNull(viewModel.state.value.completedHost)
    }

    @Test
    fun `a target cannot be opened until the final check of a run has ended`() = runTest {
        fakeTracer.hops = listOf(TracerouteHop(hopNumber = 1, ip = "192.168.1.1", rttMs = listOf(1f)))
        val finalCheck = CompletableDeferred<Unit>()
        fakeTracer.beforeCompletion = { detector.gate = finalCheck }

        viewModel.startTrace("example.com")
        assertTrue(viewModel.state.value.isTracing)
        assertTrue(viewModel.state.value.isBusy)
        assertFalse(viewModel.openTarget("router.local"))

        finalCheck.complete(Unit)
        assertFalse(viewModel.state.value.isBusy)
        assertTrue(viewModel.openTarget("router.local"))
    }

    @Test
    fun `an edit made after opening a target survives recreation`() = runTest {
        val savedState = SavedStateHandle()
        val original = TracerouteViewModel(fakeTracer, historyDao, geolocator, detector, savedState, localTargets)
        original.openTarget("router.local")
        original.onHostChange("router.lan")

        val restored = TracerouteViewModel(fakeTracer, historyDao, geolocator, detector, savedState, localTargets)
        assertEquals("router.lan", restored.state.value.host)
    }

    @Test
    fun `onHostChange updates host`() = runTest {
        viewModel.state.test {
            awaitItem() // initial state

            viewModel.onHostChange("google.com")
            assertEquals("google.com", awaitItem().host)

            viewModel.onHostChange("example.org")
            assertEquals("example.org", awaitItem().host)
        }
    }

    @Test
    fun `startTrace collects hops from flow`() = runTest {
        val hop1 = TracerouteHop(hopNumber = 1, ip = "192.168.1.1", rttMs = listOf(1.5f))
        val hop2 = TracerouteHop(hopNumber = 2, ip = "10.0.0.1", rttMs = listOf(5.2f))
        val hop3 = TracerouteHop(hopNumber = 3, ip = "8.8.8.8", rttMs = listOf(10.0f))
        fakeTracer.hops = listOf(hop1, hop2, hop3)

        viewModel.state.test {
            awaitItem() // initial state

            viewModel.startTrace("8.8.8.8")

            // With UnconfinedTestDispatcher the flow completes eagerly.
            val finalState = awaitStateWhere { !it.isTracing }

            assertFalse(finalState.isTracing)
            assertEquals(3, finalState.hops.size)
            assertEquals(hop1, finalState.hops[0])
            assertEquals(hop2, finalState.hops[1])
            assertEquals(hop3, finalState.hops[2])
            assertNull(finalState.error)
        }
    }

    @Test
    fun `startTrace with error shows error and clears isTracing`() = runTest {
        fakeTracer.error = RuntimeException("Host not found")

        viewModel.state.test {
            awaitItem() // initial state

            viewModel.startTrace("nonexistent.host")

            val finalState = awaitStateWhere { !it.isTracing }
            assertFalse(finalState.isTracing)
            assertEquals("Host not found", finalState.error)
            assertTrue(finalState.hops.isEmpty())
        }
    }

    @Test
    fun `stopTrace sets isTracing to false`() = runTest {
        // After startTrace completes eagerly, isTracing is already false from onCompletion.
        // Calling stopTrace again produces the same state values, so StateFlow may not
        // re-emit (it deduplicates equal values). Verify via state.value instead.
        fakeTracer.hops = listOf(
            TracerouteHop(hopNumber = 1, ip = "192.168.1.1", rttMs = listOf(1.0f)),
        )

        viewModel.startTrace("8.8.8.8")

        // Flow completed eagerly -- verify post-completion state
        assertFalse(viewModel.state.value.isTracing)
        assertEquals(1, viewModel.state.value.hops.size)

        // stopTrace should be safe to call even after completion
        viewModel.stopTrace()
        assertFalse(viewModel.state.value.isTracing)
    }

    @Test
    fun `startTrace resets previous hops and error`() = runTest {
        fakeTracer.error = RuntimeException("First failure")

        viewModel.state.test {
            awaitItem() // initial state

            viewModel.startTrace("bad.host")
            awaitStateWhere { !it.isTracing } // error state

            // Configure success for second run
            fakeTracer.error = null
            fakeTracer.hops = listOf(
                TracerouteHop(hopNumber = 1, ip = "10.0.0.1", rttMs = listOf(2.0f)),
            )

            viewModel.startTrace("10.0.0.1")

            val finalState = awaitStateWhere { !it.isTracing }
            assertNull(finalState.error)
            assertEquals(1, finalState.hops.size)
        }
    }

    @Test
    fun `startTrace with timeout hops includes them in results`() = runTest {
        fakeTracer.hops = listOf(
            TracerouteHop(hopNumber = 1, ip = "192.168.1.1", rttMs = listOf(1.0f)),
            TracerouteHop(hopNumber = 2, isTimeout = true),
            TracerouteHop(hopNumber = 3, ip = "8.8.8.8", rttMs = listOf(10.0f)),
        )

        viewModel.state.test {
            awaitItem() // initial state

            viewModel.startTrace("8.8.8.8")

            val finalState = awaitStateWhere { !it.isTracing }
            assertEquals(3, finalState.hops.size)
            assertFalse(finalState.hops[0].isTimeout)
            assertTrue(finalState.hops[1].isTimeout)
            assertFalse(finalState.hops[2].isTimeout)
        }
    }

    private val arrival = TracerouteHop(hopNumber = 1, ip = "93.184.216.34", rttMs = listOf(0.4f))

    @Test
    fun `a new trace during the location lookup keeps the finished run`() = runTest {
        fakeTracer.hops = listOf(TracerouteHop(hopNumber = 1, ip = "203.0.113.7", rttMs = listOf(1f)))
        geolocator.gate = CompletableDeferred()
        viewModel.startTrace("first.example")
        assertTrue(viewModel.state.value.isGeoLoading)

        geolocator.gate = null
        viewModel.startTrace("second.example")

        assertEquals(listOf("first.example", "second.example"), historyDao.inserted.map { it.host })
    }

    @Test
    fun `leaving during the location lookup keeps the finished run`() = runTest {
        fakeTracer.hops = listOf(TracerouteHop(hopNumber = 1, ip = "203.0.113.7", rttMs = listOf(1f)))
        geolocator.gate = CompletableDeferred()
        viewModel.startTrace("example.com")

        ViewModelStore().apply { put("traceroute", viewModel) }.clear()

        assertEquals(listOf("example.com"), historyDao.inserted.map { it.host })
    }

    @Test
    fun `leaving while the run is being written still writes it`() = runTest {
        fakeTracer.hops = listOf(TracerouteHop(hopNumber = 1, ip = "203.0.113.7", rttMs = listOf(1f)))
        val write = CompletableDeferred<Unit>()
        historyDao.gate = write
        viewModel.startTrace("example.com")

        ViewModelStore().apply { put("traceroute", viewModel) }.clear()
        write.complete(Unit)

        assertEquals(listOf("example.com"), historyDao.inserted.map { it.host })
    }

    @Test
    fun `nothing is traced through a VPN that answers probes`() = runTest {
        detector.intercepted = true
        fakeTracer.hops = listOf(arrival)

        viewModel.startTrace("example.com")

        val state = viewModel.state.value
        assertTrue(state.vpnAnswering)
        assertFalse(state.isTracing)
        assertTrue(state.hops.isEmpty())
        assertTrue(fakeTracer.tracedHosts.isEmpty())
        assertTrue(historyDao.inserted.isEmpty())
        assertEquals(listOf("example.com"), detector.checkedHosts)
    }

    @Test
    fun `an honest trace is shown, located and saved`() = runTest {
        fakeTracer.hops = listOf(arrival)

        viewModel.startTrace("example.com")

        assertFalse(viewModel.state.value.vpnAnswering)
        assertEquals(listOf(arrival), viewModel.state.value.hops)
        assertEquals(1, historyDao.inserted.size)
        assertEquals(1, geolocator.lookups)
    }

    @Test
    fun `a VPN turned on during a trace discards its hops`() = runTest {
        fakeTracer.hops = listOf(arrival)
        fakeTracer.beforeCompletion = { detector.intercepted = true }

        viewModel.startTrace("example.com")

        val state = viewModel.state.value
        assertTrue(state.vpnAnswering)
        assertFalse(state.isTracing)
        assertTrue(state.hops.isEmpty())
        assertTrue(historyDao.inserted.isEmpty())
        assertEquals(0, geolocator.lookups)
    }

    @Test
    fun `a trace waits for the verdict and stopping it then runs nothing`() = runTest {
        val gate = CompletableDeferred<Unit>()
        detector.gate = gate
        fakeTracer.hops = listOf(arrival)

        viewModel.startTrace("example.com")
        assertTrue(viewModel.state.value.isTracing)
        assertTrue(fakeTracer.tracedHosts.isEmpty())

        viewModel.stopTrace()
        gate.complete(Unit)

        assertFalse(viewModel.state.value.isTracing)
        assertTrue(fakeTracer.tracedHosts.isEmpty())
    }

    @Test
    fun `nothing is traced through a VPN that only makes up ping replies`() = runTest {
        detector.throughVpn = true
        fakeTracer.answering = UNUSED_IPV4_HOSTS.toSet()
        fakeTracer.hops = listOf(arrival)

        viewModel.startTrace("example.com")

        assertTrue(viewModel.state.value.vpnAnswering)
        assertTrue(fakeTracer.tracedHosts.isEmpty())
        assertTrue(historyDao.inserted.isEmpty())
    }

    @Test
    fun `a VPN that leaves one reserved address unanswered is traced through`() = runTest {
        detector.throughVpn = true
        fakeTracer.answering = setOf(UNUSED_IPV4_HOSTS.first())
        fakeTracer.hops = listOf(arrival)

        viewModel.startTrace("example.com")

        assertFalse(viewModel.state.value.vpnAnswering)
        assertEquals(1, historyDao.inserted.size)
    }

    @Test
    fun `no address is pinged for a target outside a VPN`() = runTest {
        fakeTracer.answering = UNUSED_IPV4_HOSTS.toSet()
        fakeTracer.hops = listOf(arrival)

        viewModel.startTrace("example.com")

        assertTrue(fakeTracer.pingedAddresses.isEmpty())
        assertEquals(1, historyDao.inserted.size)
    }

    @Test
    fun `made-up replies that start during a trace discard its hops`() = runTest {
        detector.throughVpn = true
        fakeTracer.hops = listOf(arrival)
        fakeTracer.beforeCompletion = { fakeTracer.answering = UNUSED_IPV4_HOSTS.toSet() }

        viewModel.startTrace("example.com")

        assertTrue(viewModel.state.value.vpnAnswering)
        assertTrue(viewModel.state.value.hops.isEmpty())
        assertTrue(historyDao.inserted.isEmpty())
        assertEquals(0, geolocator.lookups)
    }

    @Test
    fun `leaving during the final VPN check keeps the finished run`() = runTest {
        fakeTracer.hops = listOf(arrival)
        val finalCheck = CompletableDeferred<Unit>()
        fakeTracer.beforeCompletion = { detector.gate = finalCheck }
        viewModel.startTrace("example.com")

        ViewModelStore().apply { put("traceroute", viewModel) }.clear()
        finalCheck.complete(Unit)

        assertEquals(listOf("example.com"), historyDao.inserted.map { it.host })
        assertEquals(0, geolocator.lookups)
    }

    @Test
    fun `a new trace during the final VPN check keeps the finished run and its own state`() = runTest {
        fakeTracer.hops = listOf(arrival)
        val finalCheck = CompletableDeferred<Unit>()
        fakeTracer.beforeCompletion = { detector.gate = finalCheck }
        viewModel.startTrace("first.example")

        // The second run stays at its first check while the first one finishes.
        detector.gate = CompletableDeferred()
        viewModel.startTrace("second.example")
        detector.gate = null
        finalCheck.complete(Unit)

        assertEquals(listOf("first.example"), historyDao.inserted.map { it.host })
        assertNull(viewModel.state.value.completedHost)
        assertTrue(viewModel.state.value.hops.isEmpty())
        assertTrue(viewModel.state.value.isTracing)
        assertEquals(0, geolocator.lookups)
    }

    @Test
    fun `a host ping cannot probe shows that instead of hops`() = runTest {
        fakeTracer.error = PingFailedException("ping: unknown host nonexistent.host")

        viewModel.startTrace("nonexistent.host")

        assertTrue(viewModel.state.value.pingFailed)
        assertNull(viewModel.state.value.error)
        assertFalse(viewModel.state.value.isTracing)
        assertTrue(historyDao.inserted.isEmpty())

        fakeTracer.error = null
        fakeTracer.hops = listOf(arrival)
        viewModel.startTrace("example.com")
        assertFalse(viewModel.state.value.pingFailed)
    }

    @Test
    fun `a ping that fails after Stop neither shows an error nor saves the run`() = runTest {
        // Queued, so that the trace's job exists by the time Stop is tapped.
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val stopped = TracerouteViewModel(fakeTracer, historyDao, geolocator, detector, SavedStateHandle(), localTargets)
        fakeTracer.hops = listOf(TracerouteHop(hopNumber = 1, ip = "192.168.1.1"))
        fakeTracer.beforeCompletion = {
            stopped.stopTrace()
            throw PingFailedException("ping: unknown host slow.example")
        }

        stopped.startTrace("slow.example")
        advanceUntilIdle()

        assertFalse(stopped.state.value.pingFailed)
        assertTrue(historyDao.inserted.isEmpty())
    }

    @Test
    fun `copied text says which hop reported the destination unreachable`() = runTest {
        fakeTracer.hops = listOf(
            TracerouteHop(hopNumber = 1, ip = "192.168.1.1"),
            TracerouteHop(hopNumber = 2, ip = "203.0.113.7", isUnreachable = true),
        )
        viewModel.onHostChange("example.com")

        viewModel.startTrace("example.com")

        assertEquals(
            "Traceroute to example.com:\n1  192.168.1.1  \n2  203.0.113.7  destination unreachable",
            viewModel.buildExportText(),
        )
    }

    @Test
    fun `a new trace clears the VPN warning`() = runTest {
        detector.intercepted = true
        viewModel.startTrace("example.com")

        detector.intercepted = false
        fakeTracer.hops = listOf(arrival)
        viewModel.startTrace("example.com")

        assertFalse(viewModel.state.value.vpnAnswering)
        assertEquals(1, viewModel.state.value.hops.size)
    }

    private val routerHop = TracerouteHop(hopNumber = 1, ip = "192.0.2.1")

    private fun traced() {
        fakeTracer.hops = listOf(routerHop, TracerouteHop(hopNumber = 2, isTimeout = true), arrival)
        viewModel.startTrace("example.com")
    }

    @Test
    fun `a round pings each hop address once and adds statistics`() = runTest {
        traced()
        fakeTracer.roundTrips["192.0.2.1"] = ArrayDeque(listOf(4f, null))
        fakeTracer.roundTrips["93.184.216.34"] = ArrayDeque(listOf(20f, 30f))

        viewModel.measureHops()
        viewModel.measureHops()

        val state = viewModel.state.value
        assertEquals(2, state.rounds)
        assertFalse(state.isMeasuring)
        assertEquals(
            setOf("192.0.2.1", "93.184.216.34"),
            fakeTracer.measuredAddresses.toSet(),
        )
        assertEquals(4, fakeTracer.measuredAddresses.size)
        val router = state.hops[0].stats!!
        assertEquals(2, router.sent)
        assertEquals(1, router.received)
        assertEquals(50, router.lossPercent)
        assertNull(state.hops[1].stats)
        assertEquals(25f, state.hops[2].stats!!.avgMs)
    }

    @Test
    fun `a link-local IPv6 hop is not pinged and keeps no statistics`() = runTest {
        val linkLocal = TracerouteHop(hopNumber = 1, ip = "fe80::1")
        fakeTracer.hops = listOf(linkLocal, arrival.copy(hopNumber = 2))
        viewModel.startTrace("example.com")
        fakeTracer.roundTrips["93.184.216.34"] = ArrayDeque(listOf(20f))

        viewModel.measureHops()

        assertEquals(listOf("93.184.216.34"), fakeTracer.measuredAddresses)
        assertNull(viewModel.state.value.hops[0].stats)
        assertEquals(1, viewModel.state.value.hops[1].stats!!.received)
        assertEquals(1, viewModel.state.value.rounds)
    }

    @Test
    fun `stopping during the verdict and save saves the run once and leaves a new run alone`() = runTest {
        fakeTracer.hops = listOf(routerHop, arrival.copy(hopNumber = 2))
        val write = CompletableDeferred<Unit>()
        historyDao.gate = write
        viewModel.startTrace("first.example")
        // The first run is now inside its uncancellable save.

        viewModel.stopTrace()
        detector.gate = CompletableDeferred()
        viewModel.startTrace("second.example")
        write.complete(Unit)

        assertEquals(listOf("first.example"), historyDao.inserted.map { it.host })
        assertEquals(2, historyDao.inserted.single().hopCount)
        assertTrue(historyDao.inserted.single().hopsJson.contains("192.0.2.1"))
        val state = viewModel.state.value
        assertTrue(state.isTracing)
        assertTrue(state.hops.isEmpty())
        assertNull(state.completedHost)
        assertEquals(0, geolocator.lookups)
    }

    @Test
    fun `an address repeated in the path is pinged once per round`() = runTest {
        fakeTracer.hops = listOf(routerHop, routerHop.copy(hopNumber = 2), arrival)
        viewModel.startTrace("example.com")
        fakeTracer.roundTrips["192.0.2.1"] = ArrayDeque(listOf(4f))

        viewModel.measureHops()

        assertEquals(1, fakeTracer.measuredAddresses.count { it == "192.0.2.1" })
        assertEquals(1, viewModel.state.value.hops[0].stats!!.received)
        assertEquals(1, viewModel.state.value.hops[1].stats!!.received)
    }

    @Test
    fun `rounds stop at the limit`() = runTest {
        traced()

        repeat(MAX_ROUNDS + 3) { viewModel.measureHops() }

        assertEquals(MAX_ROUNDS, viewModel.state.value.rounds)
        assertEquals(MAX_ROUNDS * 2, fakeTracer.measuredAddresses.size)
    }

    @Test
    fun `nothing is measured before a trace has finished`() = runTest {
        viewModel.measureHops()

        assertTrue(fakeTracer.measuredAddresses.isEmpty())
        assertEquals(0, viewModel.state.value.rounds)
    }

    @Test
    fun `a VPN that appears during a round discards the hops and the round`() = runTest {
        traced()
        fakeTracer.roundTrips["192.0.2.1"] = ArrayDeque(listOf(4f))
        fakeTracer.onRoundTrip = { detector.intercepted = true }

        viewModel.measureHops()

        val state = viewModel.state.value
        assertTrue(state.vpnAnswering)
        assertTrue(state.hops.isEmpty())
        assertEquals(0, state.rounds)
        assertNull(state.completedHost)
        assertFalse(state.isMeasuring)
    }

    @Test
    fun `a VPN that is already up stops a round before any ping`() = runTest {
        traced()
        detector.intercepted = true

        viewModel.measureHops()

        assertTrue(fakeTracer.measuredAddresses.isEmpty())
        assertTrue(viewModel.state.value.vpnAnswering)
    }

    @Test
    fun `stopping ends a round without adding its statistics`() = runTest {
        traced()
        val gate = CompletableDeferred<Unit>()
        detector.gate = gate

        viewModel.measureHops()
        assertTrue(viewModel.state.value.isMeasuring)
        viewModel.stopTrace()
        gate.complete(Unit)

        assertFalse(viewModel.state.value.isMeasuring)
        assertEquals(0, viewModel.state.value.rounds)
        assertNull(viewModel.state.value.hops[0].stats)
    }

    @Test
    fun `a new trace clears the statistics and rounds`() = runTest {
        traced()
        viewModel.measureHops()

        viewModel.startTrace("example.com")

        assertEquals(0, viewModel.state.value.rounds)
        assertNull(viewModel.state.value.hops[0].stats)
    }

    @Test
    fun `copied text carries the statistics and says they time the address`() = runTest {
        traced()
        fakeTracer.roundTrips["192.0.2.1"] = ArrayDeque(listOf(4f))
        viewModel.measureHops()

        val text = viewModel.buildExportText()

        assertTrue(text.contains("echo to this address: sent 1, received 1, loss 0%, min/avg/max 4.0/4.0/4.0 ms"), text)
    }

    @Test
    fun `a hop that never answers is exported as no reply`() = runTest {
        traced()
        viewModel.measureHops()

        assertTrue(viewModel.buildExportText().contains("sent 1, received 0, loss 100%, no reply"))
    }

    @Test
    fun `opening a target during a round leaves the fresh state alone`() = runTest {
        traced()
        val gate = CompletableDeferred<Unit>()
        fakeTracer.roundTripGate = gate
        viewModel.measureHops()
        assertTrue(viewModel.state.value.isMeasuring)

        assertTrue(viewModel.openTarget("other.example"))
        gate.complete(Unit)

        assertEquals(TracerouteUiState(host = "other.example"), viewModel.state.value)
        assertTrue(fakeTracer.cancelledRoundTrips > 0)
    }

    @Test
    fun `a second round cannot start while one is running`() = runTest {
        traced()
        val gate = CompletableDeferred<Unit>()
        fakeTracer.roundTripGate = gate

        viewModel.measureHops()
        viewModel.measureHops()
        gate.complete(Unit)

        assertEquals(2, fakeTracer.measuredAddresses.size)
        assertEquals(1, viewModel.state.value.rounds)
        assertEquals(1, viewModel.state.value.hops[0].stats!!.sent)
    }

    @Test
    fun `stopping cancels pings that are in flight`() = runTest {
        traced()
        val gate = CompletableDeferred<Unit>()
        fakeTracer.roundTripGate = gate
        viewModel.measureHops()
        assertEquals(2, fakeTracer.measuredAddresses.size)

        viewModel.stopTrace()
        gate.complete(Unit)

        assertEquals(2, fakeTracer.cancelledRoundTrips)
        assertEquals(0, viewModel.state.value.rounds)
        assertFalse(viewModel.state.value.isMeasuring)
        assertNull(viewModel.state.value.hops[0].stats)
    }

    @Test
    fun `a round replaced by a new trace adds nothing to it`() = runTest {
        val stubborn = StubbornDetector()
        val vm = TracerouteViewModel(fakeTracer, historyDao, geolocator, stubborn, SavedStateHandle(), localTargets)
        fakeTracer.hops = listOf(routerHop, arrival)
        vm.startTrace("example.com")
        val release = CompletableDeferred<Unit>()
        // The second check of the round is held, and ignores cancellation.
        fakeTracer.onRoundTrip = { stubborn.holdNext = release }
        vm.measureHops()
        assertTrue(vm.state.value.isMeasuring)

        vm.startTrace("example.com")
        release.complete(Unit)

        val state = vm.state.value
        assertEquals(0, state.rounds)
        assertEquals(2, state.hops.size)
        assertTrue(state.hops.all { it.stats == null })
        assertFalse(state.isMeasuring)
    }

    @Test
    fun `a replaced round that sees a VPN does not discard the newer trace`() = runTest {
        val stubborn = StubbornDetector()
        val vm = TracerouteViewModel(fakeTracer, historyDao, geolocator, stubborn, SavedStateHandle(), localTargets)
        fakeTracer.hops = listOf(routerHop, arrival)
        vm.startTrace("example.com")
        val release = CompletableDeferred<Unit>()
        fakeTracer.onRoundTrip = { stubborn.holdNext = release }
        vm.measureHops()

        vm.startTrace("example.com")
        stubborn.intercepted = true
        release.complete(Unit)

        val state = vm.state.value
        assertFalse(state.vpnAnswering)
        assertEquals(2, state.hops.size)
        assertEquals("example.com", state.completedHost)
    }

    private val target = "93.184.216.34"

    /** A finished trace whose probes were all sent to [target]. */
    private fun tracedWithTarget() {
        fakeTracer.hops = listOf(routerHop, TracerouteHop(hopNumber = 2, isTimeout = true), arrival.copy(hopNumber = 3))
            .map { it.copy(probedIp = target) }
        viewModel.startTrace("example.com")
    }

    private fun answer(ttl: Int, vararg ips: String?) {
        fakeTracer.ttlAnswers[ttl] = ArrayDeque(ips.map { ip -> ip?.let { TtlAnswer(it, arrived = it == target) } })
    }

    @Test
    fun `a round repeats each TTL once, towards the traced address and not the name`() = runTest {
        tracedWithTarget()

        viewModel.measureHops()

        assertEquals(listOf(target to 1, target to 2, target to 3), fakeTracer.probes)
    }

    @Test
    fun `another address at a TTL is kept beside the first with its own statistics`() = runTest {
        tracedWithTarget()
        answer(1, "203.0.113.7", "192.0.2.1")
        fakeTracer.roundTrips["192.0.2.1"] = ArrayDeque(listOf(4f, 6f))
        fakeTracer.roundTrips["203.0.113.7"] = ArrayDeque(listOf(40f, null))

        viewModel.measureHops()
        viewModel.measureHops()

        val hop = viewModel.state.value.hops[0]
        assertEquals("192.0.2.1", hop.ip)
        assertEquals(5f, hop.stats!!.avgMs)
        val later = hop.laterAddresses.single()
        assertEquals("203.0.113.7", later.ip)
        assertEquals(2, later.stats!!.sent)
        assertEquals(1, later.stats!!.received)
        assertEquals(40f, later.stats!!.maxMs)
    }

    @Test
    fun `an address found later is counted only from the round that found it`() = runTest {
        tracedWithTarget()
        answer(1, null, "203.0.113.7")

        viewModel.measureHops()
        viewModel.measureHops()

        val hop = viewModel.state.value.hops[0]
        assertEquals(2, hop.stats!!.sent)
        assertEquals(1, hop.laterAddresses.single().stats!!.sent)
    }

    @Test
    fun `a hop that timed out in the trace can show an address, and silence removes none`() = runTest {
        tracedWithTarget()
        answer(2, "203.0.113.7", null)

        viewModel.measureHops()
        viewModel.measureHops()

        val hop = viewModel.state.value.hops[1]
        assertTrue(hop.isTimeout)
        assertNull(hop.stats)
        assertEquals(listOf("203.0.113.7"), hop.laterAddresses.map { it.ip })
        assertEquals("192.0.2.1", viewModel.state.value.hops[0].ip)
    }

    @Test
    fun `the destination is shown only at the lowest TTL that reached it`() = runTest {
        fakeTracer.hops = (1..5).map { TracerouteHop(hopNumber = it, ip = "192.0.2.$it", probedIp = target) }
        viewModel.startTrace("example.com")
        (3..5).forEach { answer(it, target) }

        viewModel.measureHops()

        assertEquals(
            listOf(3),
            viewModel.state.value.hops.filter { it.laterAddresses.isNotEmpty() }.map { it.hopNumber },
        )
    }

    @Test
    fun `later addresses are capped per hop and per trace`() = runTest {
        fakeTracer.hops = (1..30).map { TracerouteHop(hopNumber = it, ip = "192.0.2.$it", probedIp = target) }
        viewModel.startTrace("example.com")
        answer(1, *(1..MAX_ROUNDS).map { "203.0.113.$it" }.toTypedArray())
        repeat(MAX_LATER_ADDRESSES_PER_HOP + 1) { viewModel.measureHops() }
        assertEquals(MAX_LATER_ADDRESSES_PER_HOP, viewModel.state.value.hops[0].laterAddresses.size)

        (2..30).forEach { answer(it, "198.51.100.$it") }
        viewModel.measureHops()

        assertEquals(MAX_LATER_ADDRESSES_PER_TRACE, viewModel.state.value.hops.sumOf { it.laterAddresses.size })
        assertEquals(30 * viewModel.state.value.rounds, fakeTracer.probes.size)
    }

    @Test
    fun `few repeated probes run at once`() = runTest {
        fakeTracer.hops = (1..30).map { TracerouteHop(hopNumber = it, ip = "192.0.2.$it", probedIp = target) }
        viewModel.startTrace("example.com")
        val gate = CompletableDeferred<Unit>()
        fakeTracer.probeGate = gate

        viewModel.measureHops()
        gate.complete(Unit)

        assertEquals(4, fakeTracer.mostOpenProbes)
        assertEquals(30, fakeTracer.probes.size)
    }

    @Test
    fun `an address that may not be pinged is listed without statistics`() = runTest {
        tracedWithTarget()
        answer(1, "169.254.7.7")
        answer(2, "fe80::1")

        viewModel.measureHops()

        assertEquals(setOf("192.0.2.1", target), fakeTracer.measuredAddresses.toSet())
        assertNull(viewModel.state.value.hops[0].laterAddresses.single().stats)
        assertNull(viewModel.state.value.hops[1].laterAddresses.single().stats)
    }

    @Test
    fun `a trace to this phone is not repeated`() = runTest {
        fakeTracer.hops = listOf(TracerouteHop(hopNumber = 1, ip = "127.0.0.1", probedIp = "127.0.0.1"))
        viewModel.startTrace("localhost")

        viewModel.measureHops()

        assertTrue(fakeTracer.probes.isEmpty())
        assertEquals(0, viewModel.state.value.rounds)
    }

    @Test
    fun `a VPN that appears while the route is probed discards the new addresses`() = runTest {
        tracedWithTarget()
        answer(1, "203.0.113.7")
        fakeTracer.onProbe = { detector.intercepted = true }
        val lookups = geolocator.lookups

        viewModel.measureHops()

        assertTrue(viewModel.state.value.vpnAnswering)
        assertTrue(viewModel.state.value.hops.isEmpty())
        assertEquals(lookups, geolocator.lookups)
    }

    @Test
    fun `a VPN that carries only the traced address and makes up its replies stops a round`() = runTest {
        tracedWithTarget()
        detector.throughVpn = true
        detector.outsideVpn = setOf("example.com")
        fakeTracer.answering = UNUSED_IPV4_HOSTS.toSet()

        viewModel.measureHops()

        assertTrue(fakeTracer.probes.isEmpty())
        assertTrue(viewModel.state.value.vpnAnswering)
    }

    @Test
    fun `a VPN that answers only for a traced address stops a round`() = runTest {
        // The name and the first address probed are outside the VPN; only the second is inside.
        fakeTracer.hops = listOf(
            routerHop.copy(probedIp = "93.184.216.35"),
            arrival.copy(probedIp = target),
        )
        viewModel.startTrace("example.com")
        detector.outsideVpn = setOf("example.com", "93.184.216.35")
        detector.intercepted = true

        viewModel.measureHops()

        assertTrue(fakeTracer.probes.isEmpty())
        assertTrue(viewModel.state.value.vpnAnswering)
    }

    @Test
    fun `a VPN that comes up mid-round and answers only for the traced address discards it`() = runTest {
        tracedWithTarget()
        answer(1, "203.0.113.7")
        detector.outsideVpn = setOf("example.com")
        fakeTracer.onProbe = { detector.intercepted = true }
        val lookups = geolocator.lookups

        viewModel.measureHops()

        assertEquals(3, fakeTracer.probes.size)
        assertTrue(viewModel.state.value.vpnAnswering)
        assertTrue(viewModel.state.value.hops.isEmpty())
        assertEquals(lookups, geolocator.lookups)
    }

    @Test
    fun `the VPN test connections of a round do not grow with the traced addresses`() = runTest {
        fakeTracer.hops = (1..30).map {
            val probed = if (it % 2 == 0) "2001:db8::$it" else "198.51.100.$it"
            TracerouteHop(hopNumber = it, ip = "192.0.2.$it", probedIp = probed)
        }
        viewModel.startTrace("example.com")
        detector.throughVpn = true
        detector.checkedHosts.clear()

        viewModel.measureHops()

        // Before and after the round: the name, and one address of each family.
        val once = listOf("example.com", "198.51.100.1", "2001:db8::2")
        assertEquals(once + once, detector.checkedHosts)
        assertEquals(1, viewModel.state.value.rounds)
    }

    @Test
    fun `no round can start while a new address is being located`() = runTest {
        geolocator.locations = mapOf("203.0.113.7" to HopLocation(city = "Paris"))
        tracedWithTarget()
        answer(1, "203.0.113.7")
        val gate = CompletableDeferred<Unit>()
        geolocator.gate = gate
        viewModel.measureHops()
        assertTrue(viewModel.state.value.isBusy)

        viewModel.measureHops()
        gate.complete(Unit)

        val state = viewModel.state.value
        assertEquals(1, state.rounds)
        assertEquals("Paris", state.hops[0].laterAddresses.single().location!!.city)
        assertFalse(state.isBusy)
    }

    @Test
    fun `a failed lookup keeps the round and its new address`() = runTest {
        tracedWithTarget()
        answer(1, "203.0.113.7")
        geolocator.error = IllegalStateException("lookup failed")

        viewModel.measureHops()

        val state = viewModel.state.value
        assertEquals(1, state.rounds)
        val later = state.hops[0].laterAddresses.single()
        assertEquals("203.0.113.7", later.ip)
        assertNull(later.location)
        assertFalse(state.isBusy)
        assertFalse(state.isGeoLoading)
    }

    @Test
    fun `a round ended while the route is probed writes nothing`() = runTest {
        val endings = listOf<() -> Unit>(
            { viewModel.stopTrace() },
            { viewModel.startTrace("example.com") },
            { assertTrue(viewModel.openTarget("other.example")) },
        )
        endings.forEach { end ->
            fakeTracer.probeGate = null
            tracedWithTarget()
            answer(1, "203.0.113.7")
            val gate = CompletableDeferred<Unit>()
            fakeTracer.probeGate = gate
            viewModel.measureHops()
            assertTrue(viewModel.state.value.isMeasuring)

            end()
            val after = viewModel.state.value
            gate.complete(Unit)

            assertEquals(after, viewModel.state.value)
            assertFalse(after.isMeasuring)
            assertEquals(0, after.rounds)
            assertTrue(after.hops.all { it.laterAddresses.isEmpty() && it.stats == null })
        }
        assertTrue(fakeTracer.measuredAddresses.isEmpty())
    }

    @Test
    fun `each address is looked up once per trace`() = runTest {
        geolocator.locations = mapOf(
            "192.0.2.1" to HopLocation(city = "Lyon"),
            "203.0.113.7" to HopLocation(city = "Paris"),
        )
        tracedWithTarget()
        // The third round finds a known address at another hop.
        answer(1, "203.0.113.7", "203.0.113.7", "203.0.113.7")
        answer(2, null, null, "192.0.2.1")

        repeat(3) { viewModel.measureHops() }

        assertEquals(listOf(listOf("192.0.2.1", null, target), listOf("203.0.113.7")), geolocator.asked)
        val hops = viewModel.state.value.hops
        assertEquals("Paris", hops[0].laterAddresses.single().location!!.city)
        assertEquals("Lyon", hops[1].laterAddresses.single().location!!.city)
        assertFalse(viewModel.state.value.isBusy)
        assertFalse(viewModel.state.value.isGeoLoading)
    }

    @Test
    fun `a new trace during the lookup of a later address is left alone`() = runTest {
        tracedWithTarget()
        answer(1, "203.0.113.7")
        val gate = CompletableDeferred<Unit>()
        geolocator.gate = gate
        viewModel.measureHops()
        assertTrue(viewModel.state.value.isGeoLoading)
        assertEquals(1, viewModel.state.value.rounds)

        geolocator.gate = null
        viewModel.startTrace("example.com")
        val after = viewModel.state.value
        gate.complete(Unit)

        assertEquals(after, viewModel.state.value)
        assertTrue(after.hops.all { it.laterAddresses.isEmpty() })
        assertFalse(after.isGeoLoading)
    }

    @Test
    fun `copied text lists a later address and its statistics on their own lines`() = runTest {
        geolocator.locations = mapOf("203.0.113.7" to HopLocation(city = "Paris\n9  9.9.9.9"))
        tracedWithTarget()
        answer(2, "203.0.113.7")
        fakeTracer.roundTrips["203.0.113.7"] = ArrayDeque(listOf(8f))

        viewModel.measureHops()

        val lines = viewModel.buildExportText().lines()
        val row = lines.indexOf("2  *")
        assertEquals("    answered at this hop in a measuring round: 203.0.113.7 [Paris 9 9.9.9.9]", lines[row + 1])
        assertEquals(
            "        echo to this address: sent 1, received 1, loss 0%, min/avg/max 8.0/8.0/8.0 ms",
            lines[row + 2],
        )
    }

    @Test
    fun `rounds leave History as the trace saved it`() = runTest {
        tracedWithTarget()
        answer(1, "203.0.113.7")

        viewModel.measureHops()

        assertFalse(historyDao.inserted.single().hopsJson.contains("203.0.113.7"))
    }

    @Test
    fun `copied text flattens a hostile location`() = runTest {
        fakeTracer.hops = listOf(routerHop)
        geolocator.locations = mapOf(
            "192.0.2.1" to HopLocation(city = "Paris\n9  9.9.9.9  1.0 ms", country = "Fr\u0007ance\r\n"),
        )
        viewModel.startTrace("example.com")

        val text = viewModel.buildExportText()

        assertEquals(2, text.lines().size, text)
        assertTrue(text.contains("[Paris 9 9.9.9.9 1.0 ms, Fr ance]"), text)
    }

    @Test
    fun `a local target is not traced while Android blocks the local network`() = runTest {
        localAccess.denied = true
        fakeTracer.hops = listOf(TracerouteHop(hopNumber = 1, ip = null, isTimeout = true))

        LOCAL_TARGETS.forEach { target ->
            viewModel.startTrace(target)

            val state = viewModel.state.value
            assertTrue(state.localNetworkBlocked, target)
            assertTrue(state.hops.isEmpty(), target)
            assertFalse(state.isTracing || state.isBusy, target)
            assertFalse(state.pingFailed, target)
            assertNull(state.completedHost, target)
        }
        assertTrue(fakeTracer.tracedHosts.isEmpty())
        assertTrue(historyDao.inserted.isEmpty())
    }

    @Test
    fun `a trace runs with the chosen IP version, and an opened target goes back to Automatic`() = runTest {
        viewModel.onIpVersionChange(IpVersion.IPV6)
        viewModel.startTrace("example.com")
        viewModel.openTarget("example.com")
        viewModel.startTrace("example.com")

        assertEquals(listOf(IpVersion.IPV6, IpVersion.AUTOMATIC), fakeTracer.tracedVersions)
    }

    @Test
    fun `a name without an address of the chosen version is not traced`() = runTest {
        fakeTracer.lacking = setOf("example.com")
        viewModel.onIpVersionChange(IpVersion.IPV6)

        viewModel.startTrace("example.com")

        val state = viewModel.state.value
        assertEquals(IpVersion.IPV6, state.noAddressFor)
        assertFalse(state.isTracing || state.isBusy)
        assertTrue(fakeTracer.tracedHosts.isEmpty())
        assertTrue(historyDao.inserted.isEmpty())

        fakeTracer.lacking = emptySet()
        viewModel.startTrace("example.com")
        assertNull(viewModel.state.value.noAddressFor)
    }

    @Test
    fun `an address the tracer refuses is left to it while blocked`() = runTest {
        localAccess.denied = true
        fakeTracer.error = IllegalArgumentException("Invalid host")

        listOf("fe80::1", "ff02::1").forEach { target ->
            viewModel.startTrace(target)

            assertFalse(viewModel.state.value.localNetworkBlocked, target)
            assertEquals("Invalid host", viewModel.state.value.error, target)
        }
        assertTrue(historyDao.inserted.isEmpty())
    }

    @Test
    fun `public targets are traced while blocked, and local ones while allowed`() = runTest {
        fakeTracer.hops = listOf(TracerouteHop(hopNumber = 1, ip = "192.168.1.1", rttMs = listOf(1f)))
        val public = listOf("8.8.8.8", "example.com")

        localAccess.denied = true
        public.forEach { viewModel.startTrace(it) }
        assertFalse(viewModel.state.value.localNetworkBlocked)
        localAccess.denied = false
        LOCAL_TARGETS.forEach { viewModel.startTrace(it) }

        assertFalse(viewModel.state.value.localNetworkBlocked)
        assertEquals(public + LOCAL_TARGETS, historyDao.inserted.map { it.host })
    }

    @Test
    fun `a round leaves out the private hops of a public route while blocked`() = runTest {
        localAccess.denied = true
        fakeTracer.hops = listOf(
            TracerouteHop(hopNumber = 1, ip = "192.168.1.1"),
            TracerouteHop(hopNumber = 2, ip = "8.8.8.8", rttMs = listOf(5f)),
        )
        fakeTracer.roundTrips["8.8.8.8"] = ArrayDeque(listOf(5f))
        viewModel.startTrace("8.8.8.8")

        viewModel.measureHops()

        val state = viewModel.state.value
        assertEquals(listOf("8.8.8.8"), fakeTracer.measuredAddresses)
        assertEquals(setOf("192.168.1.1"), state.blockedHops)
        assertNull(state.hops[0].stats)
        assertEquals(1, state.hops[1].stats?.received)
        assertFalse(state.localNetworkBlocked)
        val note = "not measured in the last round: Android was blocking this app from the local network"
        val lines = viewModel.buildExportText().lines()
        assertEquals("    $note", lines[lines.indexOfFirst { it.startsWith("1  192.168.1.1") } + 1])
        assertEquals(1, lines.count { note in it })

        localAccess.denied = false
        viewModel.measureHops()
        assertTrue(viewModel.state.value.blockedHops.isEmpty())
        assertEquals(1, viewModel.state.value.hops[0].stats?.sent)
        assertFalse(note in viewModel.buildExportText())
    }

    private fun tracedOverAPrivateHop() {
        fakeTracer.hops = listOf(TracerouteHop(hopNumber = 1, ip = "192.168.1.1"))
        viewModel.startTrace("8.8.8.8")
    }

    @Test
    fun `left-out hops stop asking for access once it is back, and not before`() = runTest {
        localAccess.denied = true
        tracedOverAPrivateHop()
        viewModel.measureHops()

        viewModel.refreshLocalNetworkAccess()
        assertFalse(viewModel.state.value.localAccessRestored)

        localAccess.denied = false
        viewModel.refreshLocalNetworkAccess()
        assertTrue(viewModel.state.value.localAccessRestored)
        assertEquals(setOf("192.168.1.1"), viewModel.state.value.blockedHops)

        viewModel.measureHops()
        assertTrue(viewModel.state.value.blockedHops.isEmpty())
        assertFalse(viewModel.state.value.localAccessRestored)
    }

    @Test
    fun `access that comes back during a round counts as back when it ends`() = runTest {
        localAccess.denied = true
        fakeTracer.hops = listOf(
            TracerouteHop(hopNumber = 1, ip = "192.168.1.1"),
            TracerouteHop(hopNumber = 2, ip = "8.8.8.8", rttMs = listOf(5f)),
        )
        viewModel.startTrace("8.8.8.8")
        fakeTracer.onRoundTrip = { localAccess.denied = false }

        viewModel.measureHops()

        assertEquals(setOf("192.168.1.1"), viewModel.state.value.blockedHops)
        assertTrue(viewModel.state.value.localAccessRestored)
    }

    @Test
    fun `the notice goes once access is back, and not before`() = runTest {
        localAccess.denied = true
        viewModel.startTrace("192.168.1.1")

        viewModel.refreshLocalNetworkAccess()
        assertTrue(viewModel.state.value.localNetworkBlocked)

        localAccess.denied = false
        viewModel.refreshLocalNetworkAccess()
        assertFalse(viewModel.state.value.localNetworkBlocked)
    }

    private companion object {
        val NAMES = mapOf(
            "nas.home" to "192.168.1.20",
            "ula.home" to "fd00::20",
            "linklocal.home" to "fe80::20",
            "example.com" to "93.184.216.34",
        )
        val LOCAL_TARGETS = listOf("192.168.1.1", "nas.home", "ula.home", "linklocal.home")
    }
}

/** A detector whose next check, when armed, waits for [holdNext] and ignores cancellation. */
private class StubbornDetector : ProbeInterceptionDetector {
    var intercepted = false
    var holdNext: CompletableDeferred<Unit>? = null

    override suspend fun isIntercepted(host: String): Boolean {
        val hold = holdNext
        holdNext = null
        if (hold != null) withContext(NonCancellable) { hold.await() }
        return intercepted
    }

    override suspend fun routesThroughVpn(host: String): Boolean = false

    override suspend fun staysOnThePhone(address: String): Boolean = false
}

/** Awaits the first emitted traceroute state satisfying [predicate]. */
private suspend fun TurbineTestContext<TracerouteUiState>.awaitStateWhere(
    predicate: (TracerouteUiState) -> Boolean,
): TracerouteUiState {
    var item = awaitItem()
    while (!predicate(item)) item = awaitItem()
    return item
}

internal class FakeHopGeolocator : HopGeolocator {
    var lookups = 0
    val asked = mutableListOf<List<String?>>()
    var gate: CompletableDeferred<Unit>? = null
    var locations: Map<String, HopLocation> = emptyMap()
    var error: Exception? = null

    override suspend fun lookupAll(ips: List<String?>): Map<String, HopLocation> {
        lookups++
        asked += ips
        gate?.await()
        error?.let { throw it }
        return locations
    }
}

internal class FakeTracerouteHistoryDao : TracerouteHistoryDao {
    val inserted = mutableListOf<TracerouteHistoryEntry>()
    var gate: CompletableDeferred<Unit>? = null
    override fun getRecent(limit: Int): Flow<List<TracerouteHistoryEntry>> = flowOf(emptyList())
    override fun search(query: String, limit: Int): Flow<List<TracerouteHistoryEntry>> = flowOf(emptyList())
    override suspend fun getById(id: Long): TracerouteHistoryEntry? = null
    override suspend fun insert(entry: TracerouteHistoryEntry) {
        gate?.await()
        inserted.add(entry)
    }
    override suspend fun deleteById(id: Long) {}
    override suspend fun deleteOlderThan(before: Long) {}
    override suspend fun deleteAll() {}
}
