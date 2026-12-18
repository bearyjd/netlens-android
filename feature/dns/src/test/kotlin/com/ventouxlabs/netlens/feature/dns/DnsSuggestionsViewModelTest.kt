package com.ventouxlabs.netlens.feature.dns

import com.ventouxlabs.netlens.core.data.preferences.DnsQueryOptions
import com.ventouxlabs.netlens.core.data.preferences.SavedDnsQuery
import com.ventouxlabs.netlens.core.ui.HostSuggestionSources
import com.ventouxlabs.netlens.core.ui.NamedHost
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DnsSuggestionsViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val last = MutableStateFlow<String?>("example.com")
    private val saved = MutableStateFlow(listOf(query("Mail", "mail.example.org")))

    private fun query(name: String, domain: String, types: Set<String> = setOf("MX")) =
        SavedDnsQuery(id = name, name = name, options = DnsQueryOptions(domain, types))

    @BeforeEach
    fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterEach
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel(
        lastHost: Flow<String?> = last,
        savedQueries: Flow<List<SavedDnsQuery>> = saved,
    ) = DnsSuggestionsViewModel(lastHost, savedQueries)

    @Test
    fun `offers the last domain and saved queries, never a gateway`() = runTest(dispatcher) {
        val vm = viewModel()
        backgroundScope.launch { vm.sources.collect {} }
        assertEquals(
            HostSuggestionSources(null, "example.com", listOf(NamedHost("Mail", "mail.example.org"))),
            vm.sources.value,
        )
        assertNull(vm.sources.value.gateway)
    }

    @Test
    fun `a stored domain that is not a bare host is dropped, not rendered`() = runTest(dispatcher) {
        last.value = "example.com@evil.example"
        saved.value = listOf(
            query("Bad", "evil.example/path"),
            query("Also bad", "a b.example"),
            query("Good", "good.example"),
        )
        val vm = viewModel()
        backgroundScope.launch { vm.sources.collect {} }
        assertNull(vm.sources.value.last)
        assertEquals(listOf(NamedHost("Good", "good.example")), vm.sources.value.saved)
    }

    @Test
    fun `a saved name is flattened and a blank one falls back to the domain`() = runTest(dispatcher) {
        saved.value = listOf(query("Home\u202E\nMail", "mail.local"), query("   ", "blank.local"))
        val vm = viewModel()
        backgroundScope.launch { vm.sources.collect {} }
        assertEquals(
            listOf(NamedHost("Home Mail", "mail.local"), NamedHost("blank.local", "blank.local")),
            vm.sources.value.saved,
        )
    }

    @Test
    fun `record types are ignored, only the domain is offered`() = runTest(dispatcher) {
        saved.value = listOf(query("Zone", "zone.example", types = setOf("TXT", "SOA")))
        val vm = viewModel()
        backgroundScope.launch { vm.sources.collect {} }
        assertEquals(listOf(NamedHost("Zone", "zone.example")), vm.sources.value.saved)
    }

    @Test
    fun `a history storage failure costs only that source`() = runTest(dispatcher) {
        val vm = viewModel(lastHost = flow { throw IOException("history unreadable") })
        backgroundScope.launch { vm.sources.collect {} }
        assertEquals(
            HostSuggestionSources(null, null, listOf(NamedHost("Mail", "mail.example.org"))),
            vm.sources.value,
        )
    }

    @Test
    fun `a saved-query storage failure costs only that source`() = runTest(dispatcher) {
        val vm = viewModel(savedQueries = flow { throw IOException("prefs unreadable") })
        backgroundScope.launch { vm.sources.collect {} }
        assertEquals(HostSuggestionSources(null, "example.com", emptyList()), vm.sources.value)
    }

    @Test
    fun `a label over 63 characters is dropped`() = runTest(dispatcher) {
        val longLabel = "a".repeat(64) + ".example"
        last.value = longLabel
        saved.value = listOf(query("Long label", longLabel), query("Fine", "fine.example"))
        val vm = viewModel()
        backgroundScope.launch { vm.sources.collect {} }
        assertNull(vm.sources.value.last)
        assertEquals(listOf(NamedHost("Fine", "fine.example")), vm.sources.value.saved)
    }

    @Test
    fun `an extremely long domain is dropped without a crash`() = runTest(dispatcher) {
        val chars = "a".repeat(5000)
        val labels = List(300) { "a" }.joinToString(".")
        last.value = chars
        saved.value = listOf(
            query("Chars", chars),
            query("Labels", labels),
            query("Huge", "a.".repeat(500_000)),
            query("Fine", "fine.example"),
        )
        val vm = viewModel()
        backgroundScope.launch { vm.sources.collect {} }
        assertNull(vm.sources.value.last)
        assertEquals(listOf(NamedHost("Fine", "fine.example")), vm.sources.value.saved)
    }

    @Test
    fun `a damaged store that throws something other than an IOException still costs only that source`() =
        runTest(dispatcher) {
            val vm = viewModel(
                lastHost = flow { throw IllegalStateException("corrupt entry") },
                savedQueries = flow { throw android.database.sqlite.SQLiteException("bad row") },
            )
            backgroundScope.launch { vm.sources.collect {} }
            assertEquals(HostSuggestionSources(), vm.sources.value)
        }

    @Test
    fun `one source failing with a non-IO exception leaves the other intact`() = runTest(dispatcher) {
        val vm = viewModel(lastHost = flow { throw IllegalStateException("corrupt entry") })
        backgroundScope.launch { vm.sources.collect {} }
        assertEquals(
            HostSuggestionSources(null, null, listOf(NamedHost("Mail", "mail.example.org"))),
            vm.sources.value,
        )
    }

    @Test
    fun `cancellation is not swallowed as a storage failure`() = runTest(dispatcher) {
        val vm = viewModel(lastHost = flow { throw CancellationException("cancelled") })
        val job = backgroundScope.launch { vm.sources.collect {} }
        assertTrue(vm.sources.value.last == null)
        job.cancel()
    }
}
