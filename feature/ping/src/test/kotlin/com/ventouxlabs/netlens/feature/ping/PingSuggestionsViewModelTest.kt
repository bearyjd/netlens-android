package com.ventouxlabs.netlens.feature.ping

import com.ventouxlabs.netlens.core.data.preferences.PingTargetOptions
import com.ventouxlabs.netlens.core.data.preferences.SavedPingTarget
import com.ventouxlabs.netlens.core.network.NetworkInterfaceInfo
import com.ventouxlabs.netlens.core.ui.HostSuggestionSources
import com.ventouxlabs.netlens.core.ui.NamedHost
import java.io.IOException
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
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PingSuggestionsViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private var gateway: String? = "192.168.1.1"
    private val last = MutableStateFlow<String?>("example.com")
    private val saved = MutableStateFlow(listOf(target("NAS", "nas.local")))

    private fun target(name: String, host: String) =
        SavedPingTarget(id = name, name = name, options = PingTargetOptions(host, 4))

    @BeforeEach
    fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterEach
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel(
        lastHost: kotlinx.coroutines.flow.Flow<String?> = last,
        savedTargets: kotlinx.coroutines.flow.Flow<List<SavedPingTarget>> = saved,
    ) = PingSuggestionsViewModel({ gateway }, lastHost, savedTargets, dispatcher)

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
        saved.value = listOf(target("Home‮\nNAS", "nas.local"), target("   ", "blank.local"))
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
    fun `a VPN route is not offered as the gateway`() {
        fun info(isVpn: Boolean) = NetworkInterfaceInfo("10.0.0.2", 24, "tun0", "VPN", isVpn, gateway = "10.0.0.1")
        assertEquals("10.0.0.1", usableGateway(info(isVpn = false)))
        assertNull(usableGateway(info(isVpn = true)))
        assertNull(usableGateway(null))
    }
}
