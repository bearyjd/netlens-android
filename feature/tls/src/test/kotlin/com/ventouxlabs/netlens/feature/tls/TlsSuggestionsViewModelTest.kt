package com.ventouxlabs.netlens.feature.tls

import com.ventouxlabs.netlens.core.data.preferences.SavedTlsTarget
import com.ventouxlabs.netlens.core.data.preferences.TlsTargetOptions
import com.ventouxlabs.netlens.core.ui.HostSuggestionSources
import com.ventouxlabs.netlens.core.ui.NamedHost
import java.io.IOException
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
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TlsSuggestionsViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val last = MutableStateFlow<String?>("example.com")
    private val saved = MutableStateFlow(listOf(target("Site", "site.example", 8443)))

    private fun target(name: String, host: String, port: Int = 443) =
        SavedTlsTarget(id = name, name = name, options = TlsTargetOptions(host, port))

    @BeforeEach
    fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterEach
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel(
        lastHost: Flow<String?> = last,
        savedTargets: Flow<List<SavedTlsTarget>> = saved,
    ) = TlsSuggestionsViewModel(lastHost, savedTargets)

    @Test
    fun `offers the last host and saved targets, and never a gateway`() = runTest(dispatcher) {
        val vm = viewModel()
        backgroundScope.launch { vm.sources.collect {} }
        assertEquals(
            HostSuggestionSources(null, "example.com", listOf(NamedHost("Site", "site.example"))),
            vm.sources.value,
        )
    }

    @Test
    fun `a stored host that is not a bare host is dropped, not rendered`() = runTest(dispatcher) {
        last.value = "192.168.1.1@evil.example"
        saved.value = listOf(
            target("Bad", "evil.example/path"),
            target("Also bad", "a b.example"),
            target("Good", "good.example"),
        )
        val vm = viewModel()
        backgroundScope.launch { vm.sources.collect {} }
        assertNull(vm.sources.value.last)
        assertEquals(listOf(NamedHost("Good", "good.example")), vm.sources.value.saved)
    }

    @Test
    fun `a saved name is flattened and a blank one falls back to the host`() = runTest(dispatcher) {
        saved.value = listOf(target("Home‮\nSite", "site.local"), target("   ", "blank.local"))
        val vm = viewModel()
        backgroundScope.launch { vm.sources.collect {} }
        assertEquals(
            listOf(NamedHost("Home Site", "site.local"), NamedHost("blank.local", "blank.local")),
            vm.sources.value.saved,
        )
    }

    @Test
    fun `a storage failure costs only that source`() = runTest(dispatcher) {
        val vm = viewModel(lastHost = flow { throw IOException("history unreadable") })
        backgroundScope.launch { vm.sources.collect {} }
        assertEquals(
            HostSuggestionSources(null, null, listOf(NamedHost("Site", "site.example"))),
            vm.sources.value,
        )

        val vm2 = viewModel(savedTargets = flow { throw IOException("targets unreadable") })
        backgroundScope.launch { vm2.sources.collect {} }
        assertEquals(HostSuggestionSources(null, "example.com", emptyList()), vm2.sources.value)
    }
}
