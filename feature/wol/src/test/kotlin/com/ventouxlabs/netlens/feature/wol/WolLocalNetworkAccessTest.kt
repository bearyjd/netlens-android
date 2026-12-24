package com.ventouxlabs.netlens.feature.wol

import androidx.lifecycle.SavedStateHandle
import com.ventouxlabs.netlens.core.data.dao.WolHistoryDao
import com.ventouxlabs.netlens.core.data.model.WolHistoryEntry
import com.ventouxlabs.netlens.core.data.model.WolTarget
import com.ventouxlabs.netlens.core.network.testing.FakeLocalNetworkAccess
import com.ventouxlabs.netlens.feature.wol.dao.FakeWolHistoryDao
import com.ventouxlabs.netlens.feature.wol.dao.FakeWolTargetDao
import com.ventouxlabs.netlens.feature.wol.engine.FakeWolSender
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class WolLocalNetworkAccessTest {

    private val sender = FakeWolSender()
    private val access = FakeLocalNetworkAccess(denied = true)
    private val saved = mutableListOf<WolHistoryEntry>()
    private val history = object : WolHistoryDao by FakeWolHistoryDao() {
        override suspend fun insert(entry: WolHistoryEntry) {
            saved += entry
        }
    }

    @BeforeEach
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterEach
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel() = WolViewModel(sender, FakeWolTargetDao(), history, SavedStateHandle(), access)

    private fun assertBlocked(viewModel: WolViewModel) {
        assertNull(sender.lastMac)
        assertTrue(saved.isEmpty())
        assertTrue(viewModel.state.value.localNetworkBlocked)
        assertNull(viewModel.state.value.lastSentStatus)
        assertNull(viewModel.state.value.error)
    }

    @Test
    fun `while blocked Quick Send sends nothing and saves nothing`() {
        val viewModel = viewModel()

        viewModel.sendWol(MAC, "255.255.255.255", 9)

        assertBlocked(viewModel)
    }

    @Test
    fun `while blocked a saved target sends nothing and saves nothing`() {
        val viewModel = viewModel()

        viewModel.sendWolToTarget(WolTarget(label = "nas", macAddress = MAC, broadcastIp = "192.168.1.255", port = 9))

        assertBlocked(viewModel)
    }

    @Test
    fun `while blocked a prefilled device sends nothing and saves nothing`() {
        val viewModel = viewModel()
        viewModel.prefillMac(MAC, "192.168.1.255")
        // Filling the form is not a send, so there is nothing to explain yet.
        assertFalse(viewModel.state.value.localNetworkBlocked)

        val state = viewModel.state.value
        viewModel.sendWol(state.macInput, state.broadcastIp, state.port)

        assertBlocked(viewModel)
    }

    @Test
    fun `access returning clears the notice and allows the send`() {
        val viewModel = viewModel()
        viewModel.sendWol(MAC, "255.255.255.255", 9)

        viewModel.refreshLocalNetworkAccess()
        assertTrue(viewModel.state.value.localNetworkBlocked)

        access.denied = false
        viewModel.refreshLocalNetworkAccess()
        assertFalse(viewModel.state.value.localNetworkBlocked)

        viewModel.sendWol(MAC, "255.255.255.255", 9)
        assertEquals(MAC, sender.lastMac)
        assertEquals(MAC, saved.single().mac)
        assertNotNull(viewModel.state.value.lastSentStatus)
    }

    @Test
    fun `a send after access returns drops the notice without a refresh`() {
        val viewModel = viewModel()
        viewModel.sendWol(MAC, "255.255.255.255", 9)

        access.denied = false
        viewModel.sendWol(MAC, "255.255.255.255", 9)

        assertFalse(viewModel.state.value.localNetworkBlocked)
        assertEquals(1, saved.size)
    }

    private companion object {
        const val MAC = "AA:BB:CC:DD:EE:10"
    }
}
