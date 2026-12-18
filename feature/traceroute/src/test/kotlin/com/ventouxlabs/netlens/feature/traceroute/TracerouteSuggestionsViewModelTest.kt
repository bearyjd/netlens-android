package com.ventouxlabs.netlens.feature.traceroute

import com.ventouxlabs.netlens.core.data.preferences.SavedTracerouteTarget
import com.ventouxlabs.netlens.core.network.NetworkInterfaceInfo
import com.ventouxlabs.netlens.core.ui.HostSuggestionSources
import com.ventouxlabs.netlens.core.ui.NamedHost
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
class TracerouteSuggestionsViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private var gateway: String? = "192.168.1.1"
    private val last = MutableStateFlow<String?>("example.com")
    private val saved = MutableStateFlow(listOf(target("NAS", "nas.local")))

    private fun target(name: String, host: String) =
        SavedTracerouteTarget(id = name, name = name, host = host)

    @BeforeEach
    fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterEach
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel(
        lastHost: kotlinx.coroutines.flow.Flow<String?> = last,
        savedTargets: kotlinx.coroutines.flow.Flow<List<SavedTracerouteTarget>> = saved,
    ) = TracerouteSuggestionsViewModel({ gateway }, lastHost, savedTargets, dispatcher)

    @Test
    fun `offers the gateway, the last target and saved targets`() = runTest(dispatcher) {
        val vm = viewModel()
        backgroundScope.launch { vm.sources.collect {} }
        vm.refreshGateway()
        assertEquals(
            HostSuggestionSources("192.168.1.1", "example.com", listOf(NamedHost("NAS", "nas.local"))),
            vm.sources.value,
        )
    }

    @Test
    fun `no gateway is offered until one is read`() = runTest(dispatcher) {
        val vm = viewModel()
        backgroundScope.launch { vm.sources.collect {} }
        assertNull(vm.sources.value.gateway)
        gateway = null
        vm.refreshGateway()
        assertNull(vm.sources.value.gateway)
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
        saved.value = listOf(target("Home\u202E\nNAS", "nas.local"), target("   ", "blank.local"))
        val vm = viewModel()
        backgroundScope.launch { vm.sources.collect {} }
        assertEquals(
            listOf(NamedHost("Home NAS", "nas.local"), NamedHost("blank.local", "blank.local")),
            vm.sources.value.saved,
        )
    }

    @Test
    fun `a storage failure costs only that source`() = runTest(dispatcher) {
        val vm = viewModel(
            lastHost = flow { throw IOException("history unreadable") },
            savedTargets = saved,
        )
        backgroundScope.launch { vm.sources.collect {} }
        vm.refreshGateway()
        assertEquals(
            HostSuggestionSources("192.168.1.1", null, listOf(NamedHost("NAS", "nas.local"))),
            vm.sources.value,
        )
    }

    @Test
    fun `only the router of a Wi-Fi or Ethernet network is offered as the gateway`() {
        fun info(isVpn: Boolean = false, isLan: Boolean = true, gateway: String? = "10.0.0.1") =
            NetworkInterfaceInfo("10.0.0.2", 24, "if0", "Network", isVpn, gateway = gateway, isLan = isLan)
        assertEquals("10.0.0.1", usableGateway(info()))
        assertNull(usableGateway(info(isVpn = true, isLan = false)), "a VPN route")
        assertNull(usableGateway(info(isLan = false)), "a mobile network's next hop")
        assertNull(usableGateway(info(gateway = "0.0.0.0")), "an unspecified address would trace the phone itself")
        assertNull(usableGateway(info(gateway = "::")))
        assertNull(usableGateway(info(gateway = null)))
        assertNull(usableGateway(null))
    }

    @Test
    fun `the gateway follows the network, so a stale one is replaced and then cleared`() = runTest(dispatcher) {
        val vm = viewModel()
        backgroundScope.launch { vm.sources.collect {} }
        vm.refreshGateway()
        assertEquals("192.168.1.1", vm.sources.value.gateway)
        gateway = "10.0.0.1"
        vm.refreshGateway()
        assertEquals("10.0.0.1", vm.sources.value.gateway)
        gateway = null
        vm.refreshGateway()
        assertNull(vm.sources.value.gateway)
    }

    @Test
    fun `a hostile gateway string is dropped`() = runTest(dispatcher) {
        gateway = "192.168.1.1@evil.example"
        val vm = viewModel()
        backgroundScope.launch { vm.sources.collect {} }
        vm.refreshGateway()
        assertNull(vm.sources.value.gateway)
    }

    @Test
    fun `a host Traceroute would refuse is not offered even though it is a valid name`() = runTest(dispatcher) {
        gateway = "fe80::1"
        last.value = "1.2.3.4:80"
        saved.value = listOf(
            target("Port", "1.2.3.4:80"),
            target("Underscore", "my_nas"),
            target("Dash", "-oProxyCommand"),
            target("Fine", "fine.example"),
        )
        val vm = viewModel()
        backgroundScope.launch { vm.sources.collect {} }
        vm.refreshGateway()
        assertNull(vm.sources.value.gateway)
        assertNull(vm.sources.value.last)
        assertEquals(listOf(NamedHost("Fine", "fine.example")), vm.sources.value.saved)
    }

    @Test
    fun `a very long stored host is dropped without being parsed`() = runTest(dispatcher) {
        last.value = "a".repeat(100_000)
        saved.value = listOf(target("Huge", "b".repeat(254)), target("Fine", "fine.example"))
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
                savedTargets = flow { throw android.database.sqlite.SQLiteException("bad row") },
            )
            backgroundScope.launch { vm.sources.collect {} }
            vm.refreshGateway()
            assertEquals(HostSuggestionSources("192.168.1.1", null, emptyList()), vm.sources.value)
        }

    @Test
    fun `of two overlapping gateway reads only the latest writes`() = runTest(dispatcher) {
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val calls = AtomicInteger()
        val vm = TracerouteSuggestionsViewModel(
            readGateway = {
                if (calls.getAndIncrement() == 0) {
                    entered.countDown()
                    release.await(5, TimeUnit.SECONDS)
                    "192.168.1.1" // the network the phone has already left
                } else {
                    "10.0.0.1"
                }
            },
            lastHost = last,
            saved = saved,
            io = Dispatchers.Default,
        )
        backgroundScope.launch { vm.sources.collect {} }
        vm.refreshGateway()
        assertTrue(entered.await(5, TimeUnit.SECONDS))
        vm.refreshGateway()
        val deadline = System.nanoTime() + 5_000_000_000L
        while (vm.sources.value.gateway != "10.0.0.1" && System.nanoTime() < deadline) Thread.sleep(10)
        release.countDown() // the slow, older read finishes last
        Thread.sleep(300)
        assertEquals("10.0.0.1", vm.sources.value.gateway)
    }
}
