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
            HostSuggestionSources(null, "example.com", listOf(NamedHost("Site", "site.example", 8443))),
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
        assertEquals(listOf(NamedHost("Good", "good.example", 443)), vm.sources.value.saved)
    }

    @Test
    fun `a saved name is flattened and a blank one falls back to the host`() = runTest(dispatcher) {
        saved.value = listOf(target("Home\u202E\nSite", "site.local"), target("   ", "blank.local"))
        val vm = viewModel()
        backgroundScope.launch { vm.sources.collect {} }
        assertEquals(
            listOf(NamedHost("Home Site", "site.local", 443), NamedHost("blank.local", "blank.local", 443)),
            vm.sources.value.saved,
        )
    }

    @Test
    fun `a storage failure costs only that source`() = runTest(dispatcher) {
        val vm = viewModel(lastHost = flow { throw IOException("history unreadable") })
        backgroundScope.launch { vm.sources.collect {} }
        assertEquals(
            HostSuggestionSources(null, null, listOf(NamedHost("Site", "site.example", 8443))),
            vm.sources.value,
        )

        val vm2 = viewModel(savedTargets = flow { throw IOException("targets unreadable") })
        backgroundScope.launch { vm2.sources.collect {} }
        assertEquals(HostSuggestionSources(null, "example.com", emptyList()), vm2.sources.value)
    }

    @Test
    fun `hosts the inspector would refuse are not offered even though they are valid names`() =
        runTest(dispatcher) {
            last.value = "1.2.3.4:80"
            saved.value = listOf(
                target("Port", "1.2.3.4:80"),
                target("Underscore", "my_nas"),
                target("Dash", "-oProxyCommand"),
                target("V6", "fe80::1"),
                target("Fine", "fine.example", 8443),
                target("Fine V6", "2001:db8::1", 8443),
            )
            val vm = viewModel()
            backgroundScope.launch { vm.sources.collect {} }
            assertNull(vm.sources.value.last)
            assertEquals(
                listOf(NamedHost("Fine", "fine.example", 8443), NamedHost("Fine V6", "2001:db8::1", 8443)),
                vm.sources.value.saved,
            )
        }

    @Test
    fun `an overlong value is dropped without being parsed and a bad port drops the target`() =
        runTest(dispatcher) {
            val long = "a".repeat(63) + "." + "b".repeat(63) + "." + "c".repeat(63) + "." + "d".repeat(63)
            last.value = long + ".example"
            saved.value = listOf(
                target("Long", long + ".example"),
                target("Zero", "zero.example", 0),
                target("Huge", "huge.example", 70_000),
                target("Edge", "edge.example", 65_535),
            )
            val vm = viewModel()
            backgroundScope.launch { vm.sources.collect {} }
            assertNull(vm.sources.value.last)
            assertEquals(listOf(NamedHost("Edge", "edge.example", 65_535)), vm.sources.value.saved)
        }

    @Test
    fun `a damaged store that throws something other than an IOException still costs only that source`() =
        runTest(dispatcher) {
            val vm = viewModel(
                lastHost = flow { throw IllegalStateException("corrupt entry") },
                savedTargets = flow { throw android.database.sqlite.SQLiteException("bad row") },
            )
            backgroundScope.launch { vm.sources.collect {} }
            assertEquals(HostSuggestionSources(), vm.sources.value)

            val vm2 = viewModel(lastHost = flow { throw IllegalStateException("corrupt entry") })
            backgroundScope.launch { vm2.sources.collect {} }
            assertEquals(
                HostSuggestionSources(null, null, listOf(NamedHost("Site", "site.example", 8443))),
                vm2.sources.value,
            )
        }
}
