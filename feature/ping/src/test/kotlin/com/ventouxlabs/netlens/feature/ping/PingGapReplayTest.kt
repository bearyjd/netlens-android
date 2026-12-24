package com.ventouxlabs.netlens.feature.ping

import androidx.lifecycle.SavedStateHandle
import com.ventouxlabs.netlens.core.data.dao.PingHistoryDao
import com.ventouxlabs.netlens.core.data.model.PingHistoryEntry
import com.ventouxlabs.netlens.core.network.testing.FakeProbeInterceptionDetector
import com.ventouxlabs.netlens.core.network.testing.testLocalTargetAccess
import com.ventouxlabs.netlens.feature.ping.engine.FakePinger
import com.ventouxlabs.netlens.feature.ping.model.PingMode
import com.ventouxlabs.netlens.feature.ping.model.PingPause
import com.ventouxlabs.netlens.feature.ping.model.PingResult
import com.ventouxlabs.netlens.feature.ping.model.PingTimelineEntry
import com.ventouxlabs.netlens.feature.ping.model.Recovery
import com.ventouxlabs.netlens.feature.ping.model.TimeoutEvidence
import com.ventouxlabs.netlens.feature.ping.model.pingTimeline
import com.ventouxlabs.netlens.feature.ping.service.PingServiceController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.consumeAsFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

/** Feeds runs to the ViewModel one reply at a time and reads back what the screen would label. */
@OptIn(ExperimentalCoroutinesApi::class)
class PingGapReplayTest {

    private val pinger = FakePinger()
    private val interception = FakeProbeInterceptionDetector()

    /** One channel per ping process: the first run, then one for each resume. */
    private val processes = mutableListOf<Channel<PingResult>>()
    private val notifiedPaused = mutableListOf<Boolean>()
    private val saved = mutableListOf<PingHistoryEntry>()
    private var now = 0L
    private lateinit var viewModel: PingViewModel

    private val history = object : PingHistoryDao {
        override fun getRecent(limit: Int): Flow<List<PingHistoryEntry>> = flowOf(emptyList())
        override fun search(query: String, limit: Int): Flow<List<PingHistoryEntry>> = flowOf(emptyList())
        override suspend fun getById(id: Long): PingHistoryEntry? = null
        override suspend fun insert(entry: PingHistoryEntry) { saved.add(entry) }
        override suspend fun deleteById(id: Long) {}
        override suspend fun deleteOlderThan(before: Long) {}
        override suspend fun deleteAll() {}
    }

    private val service = object : PingServiceController {
        override val stopRequested = MutableStateFlow(false)
        override fun start(host: String) = Unit
        override fun stop() = Unit
        override fun requestStop() = Unit
        override fun updateNotification(host: String, sent: Int, lossPercent: Float, vpnAnswered: Boolean, paused: Boolean) {
            notifiedPaused.add(paused)
        }
    }

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        pinger.continuousRuns = { Channel<PingResult>(Channel.UNLIMITED).also { processes.add(it) }.consumeAsFlow() }
        viewModel = PingViewModel(pinger, history, service, SavedStateHandle(), interception, testLocalTargetAccess())
        viewModel.currentTimeMs = { now }
        viewModel.onModeChanged(PingMode.CONTINUOUS)
    }

    @AfterEach
    fun tearDown() = Dispatchers.resetMain()

    /** The watchdog reschedules itself forever, so a failed assertion must still stop the run. */
    private fun replay(block: suspend TestScope.() -> Unit) = runTest {
        viewModel.startPing("router.local", 4)
        try {
            block()
        } finally {
            viewModel.stopPing()
        }
    }

    private fun answer(seq: Int) {
        processes.last().trySend(PingResult(sequenceNumber = seq, latencyMs = 10f))
    }

    private fun timeline() = viewModel.state.value.let { pingTimeline(it.results, it.pauses) }

    private fun samples() = timeline().filterIsInstance<PingTimelineEntry.Sample>()

    @Test
    fun `a replay labels an inferred timeout, a pause and the first reply after each`() = replay {
        answer(1)
        answer(3)
        viewModel.pausePing()
        now = 12_000
        advanceTimeBy(60_000)
        viewModel.resumePing()
        answer(1)

        assertEquals(
            listOf(
                PingTimelineEntry.Sample(PingResult(1, latencyMs = 10f)),
                PingTimelineEntry.Sample(PingResult(2, isTimeout = true, evidence = TimeoutEvidence.SEQUENCE_GAP)),
                PingTimelineEntry.Sample(PingResult(3, latencyMs = 10f), Recovery.AFTER_NO_REPLY),
                PingTimelineEntry.Unsampled(PingPause(segment = 0, durationMs = 12_000)),
                PingTimelineEntry.Sample(PingResult(1, latencyMs = 10f, segment = 1), Recovery.AFTER_PAUSE),
            ),
            timeline(),
        )
        assertEquals(
            listOf(
                "seq=1 time=10.0ms",
                "seq=2 inferred timeout",
                "seq=3 time=10.0ms (first reply after a gap in replies)",
                "Paused for 12s, no pings sent",
                "seq=1 time=10.0ms (first reply after the pause)",
            ),
            viewModel.buildExportText("vpn").lines().drop(2).take(5),
        )
    }

    @Test
    fun `every label the screen uses is different`() = runTest {
        val labels = TimeoutEvidence.entries.map(::timeoutLabel) +
            Recovery.entries.map(::recoveryLabel) +
            R.string.ping_unsampled_paused + R.string.ping_unsampled_ended + R.string.ping_unsampled_ended_brief

        assertEquals(labels.size, labels.toSet().size)
    }

    @Test
    fun `nothing is sent or inferred while paused`() = replay {
        answer(1)
        viewModel.pausePing()
        val paused = viewModel.state.value
        advanceTimeBy(60_000)

        assertEquals(1, processes.size)
        assertTrue(processes.single().isClosedForSend, "the ping process is still being collected")
        assertEquals(paused.results, viewModel.state.value.results)
        assertEquals(paused.totalSent, viewModel.state.value.totalSent)
        assertTrue(viewModel.state.value.isPinging)
        assertTrue(notifiedPaused.last())

        viewModel.resumePing()
        assertEquals(2, processes.size)
        assertFalse(notifiedPaused.last())
    }

    @Test
    fun `no VPN check runs while paused, and an overdue one runs on resume`() = replay {
        viewModel.pausePing()
        val checksAtPause = interception.checkedHosts.size
        advanceTimeBy(90_000)

        assertEquals(checksAtPause, interception.checkedHosts.size)

        viewModel.resumePing()

        assertEquals(checksAtPause + 1, interception.checkedHosts.size)
    }

    @Test
    fun `a late reply replaces its inferred timeout without a second row`() = replay {
        answer(1)
        answer(3)
        answer(2)

        assertEquals(listOf(1, 2, 3), samples().map { it.result.sequenceNumber })
        assertFalse(samples().any { it.result.isTimeout })
        assertTrue(samples().all { it.recovery == null })
        assertEquals(3, viewModel.state.value.totalSent)
        assertEquals(3, viewModel.state.value.totalReceived)
    }

    @Test
    fun `silence claims no send and no pause until a later reply shows more`() = replay {
        answer(1)
        advanceTimeBy(4_001)

        assertEquals(
            listOf(TimeoutEvidence.SILENCE, TimeoutEvidence.SILENCE),
            samples().drop(1).map { it.result.evidence },
        )
        assertTrue(viewModel.state.value.pauses.isEmpty())
        val text = viewModel.buildExportText("vpn")
        assertTrue("seq=2 no reply seen, send not confirmed" in text, text)
        assertFalse("offline" in text.lowercase(), text)

        answer(3)

        assertEquals(TimeoutEvidence.SEQUENCE_GAP, samples()[1].result.evidence)
        assertFalse(samples()[2].result.isTimeout)
        assertEquals(Recovery.AFTER_NO_REPLY, samples()[2].recovery)
    }

    @Test
    fun `silence after a resume is counted in the new stretch`() = replay {
        answer(1)
        viewModel.pausePing()
        viewModel.resumePing()
        advanceTimeBy(3_001)

        assertEquals(PingResult(1, isTimeout = true, evidence = TimeoutEvidence.SILENCE, segment = 1), samples().last().result)
        assertEquals(2, viewModel.state.value.totalSent)
    }

    @Test
    fun `a pause undone at once still starts a new ping process`() = replay {
        viewModel.pausePing()
        viewModel.resumePing()
        answer(1)

        assertEquals(2, processes.size)
        assertEquals(1, samples().single().result.segment)
    }

    @Test
    fun `stopping while paused closes the pause and saves what was sampled`() = replay {
        answer(1)
        viewModel.pausePing()
        now = 5_000
        viewModel.stopPing()

        val state = viewModel.state.value
        assertFalse(state.isPinging)
        assertFalse(state.isPaused)
        assertEquals(listOf(PingPause(segment = 0, durationMs = 5_000)), state.pauses)
        assertEquals(1, saved.single().sentCount)
    }

    @Test
    fun `a pause leaves the rolling window with the rows around it`() = replay {
        answer(1)
        viewModel.pausePing()
        viewModel.resumePing()
        for (seq in 1..99) answer(seq)

        assertEquals(1, viewModel.state.value.pauses.size)

        answer(100)
        answer(101)

        assertTrue(viewModel.state.value.pauses.isEmpty())
        assertTrue(samples().all { it.recovery == null })
    }

    @Test
    fun `a new run starts with no pauses`() = replay {
        viewModel.pausePing()
        viewModel.stopPing()

        viewModel.startPing("router.local", 4)

        assertTrue(viewModel.state.value.pauses.isEmpty())
        assertFalse(viewModel.state.value.isPaused)
    }

    @Test
    fun `paused time does not count toward the run's length cap`() = replay {
        // Two pauses, each under the pause bound, that together outlast the cap.
        viewModel.pausePing()
        now = 2_400_000
        advanceTimeBy(1_001)
        viewModel.resumePing()
        viewModel.pausePing()
        now += 2_400_000
        advanceTimeBy(1_001)
        assertTrue(viewModel.state.value.isPinging)
        assertEquals(0L, viewModel.state.value.elapsedMs)

        viewModel.resumePing()
        now += 5_000
        advanceTimeBy(1_001)

        assertTrue(viewModel.state.value.isPinging)
        assertEquals(5_000L, viewModel.state.value.elapsedMs)
    }

    @Test
    fun `a run ends once its active time reaches the cap`() = replay {
        viewModel.pausePing()
        now = 600_000
        viewModel.resumePing()
        // Wall time is 600s over the cap, but only 1s of it is active time short of the cap.
        now = 3_600_000 + 600_000 - 1_000
        advanceTimeBy(1_001)
        assertTrue(viewModel.state.value.isPinging)

        now += 1_000
        advanceTimeBy(1_001)

        assertFalse(viewModel.state.value.isPinging)
    }

    @Test
    fun `a pause just under the bound leaves the run paused`() = replay {
        answer(1)
        viewModel.pausePing()
        now = PingViewModel.MAX_PAUSE_MS - 1
        advanceTimeBy(1_001)

        assertTrue(viewModel.state.value.isPinging)
        assertTrue(viewModel.state.value.isPaused)
        assertFalse(viewModel.state.value.endedPausedTooLong)
    }

    @Test
    fun `a pause at the bound ends the run and saves it`() = replay {
        answer(1)
        viewModel.pausePing()
        now = PingViewModel.MAX_PAUSE_MS
        advanceTimeBy(1_001)

        val state = viewModel.state.value
        assertFalse(state.isPinging)
        assertFalse(state.isPaused)
        assertTrue(state.endedPausedTooLong)
        assertEquals(PingViewModel.MAX_PAUSE_MS, state.pauses.single().durationMs)
        assertEquals(1, saved.size)
        assertTrue(viewModel.buildExportText("vpn", "ended paused").lines().contains("ended paused"))
    }

    @Test
    fun `a pause under a second is exported as under one second`() = replay {
        viewModel.pausePing()
        now = 400
        viewModel.resumePing()

        assertTrue(viewModel.buildExportText("vpn").lines().contains("Paused for <1s, no pings sent"))
    }

    @Test
    fun `the default clock is monotonic, not the wall clock`() = runTest {
        val fresh = PingViewModel(pinger, history, service, SavedStateHandle(), interception, testLocalTargetAccess())

        // nanoTime has an arbitrary origin, far from the epoch the wall clock counts from.
        assertTrue(kotlin.math.abs(fresh.currentTimeMs() - System.currentTimeMillis()) > 86_400_000L)
    }

    @Test
    fun `the chart summary counts replies, timeouts and pause gaps`() {
        val slots = listOf(PingResult(1, latencyMs = 5f), PingResult(2, isTimeout = true), null, PingResult(1, latencyMs = 6f))

        assertEquals(ChartSummary(replies = 2, timeouts = 1, pauses = 1), chartSummary(slots))
    }
}
