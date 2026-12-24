package com.ventouxlabs.netlens.feature.wol

import com.ventouxlabs.netlens.core.network.testing.FakeLocalNetworkAccess
import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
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
import com.ventouxlabs.netlens.core.data.model.WolTarget
import com.ventouxlabs.netlens.core.ui.UiText
import com.ventouxlabs.netlens.feature.wol.dao.FakeWolHistoryDao
import com.ventouxlabs.netlens.feature.wol.dao.FakeWolTargetDao
import com.ventouxlabs.netlens.feature.wol.engine.FakeWolSender
import com.ventouxlabs.netlens.feature.wol.model.WolUiState

@OptIn(ExperimentalCoroutinesApi::class)
class WolViewModelTest {

    private lateinit var dao: FakeWolTargetDao
    private lateinit var sender: FakeWolSender
    private lateinit var viewModel: WolViewModel
    private lateinit var savedState: SavedStateHandle

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        dao = FakeWolTargetDao()
        sender = FakeWolSender()
        savedState = SavedStateHandle()
        viewModel = WolViewModel(sender, dao, FakeWolHistoryDao(), savedState, FakeLocalNetworkAccess())
    }

    /** A fresh ViewModel over the same saved state: what survives process death sees. */
    private fun restoredViewModel() = WolViewModel(
        sender,
        dao,
        FakeWolHistoryDao(),
        SavedStateHandle(savedState.keys().associateWith { savedState.get<Any?>(it) }),
        FakeLocalNetworkAccess(),
    )

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `initial state has defaults`() = runTest {
        viewModel.state.test {
            val state = awaitItem()
            assertEquals(emptyList<WolTarget>(), state.savedTargets)
            assertEquals("", state.macInput)
            assertEquals("255.255.255.255", state.broadcastIp)
            assertEquals(9, state.port)
            assertNull(state.lastSentStatus)
            assertFalse(state.showAddDialog)
            assertEquals("", state.addLabel)
            assertEquals("", state.addMac)
            assertNull(state.editingTarget)
            assertNull(state.error)
        }
    }

    @Test
    fun `onMacInputChanged updates macInput with formatted MAC`() = runTest {
        viewModel.state.test {
            awaitItem() // initial

            viewModel.onMacInputChanged("aabbccddeeff")

            val updated = awaitItem()
            assertEquals("AA:BB:CC:DD:EE:FF", updated.macInput)
        }
    }

    @Test
    fun `a prefilled MAC lands in the field and sends nothing`() = runTest {
        viewModel.prefillMac("AA:BB:CC:DD:EE:10")

        assertEquals("AA:BB:CC:DD:EE:10", viewModel.state.value.macInput)
        assertNull(viewModel.state.value.lastSentStatus)
        assertNull(sender.lastMac)
    }

    @Test
    fun `the same prefill again keeps what was typed, a new one replaces it`() {
        viewModel.prefillMac("AA:BB:CC:DD:EE:10")
        viewModel.onMacInputChanged("112233445566")
        viewModel.prefillMac("AA:BB:CC:DD:EE:10")
        assertEquals("11:22:33:44:55:66", viewModel.state.value.macInput)

        viewModel.prefillMac("AA:BB:CC:DD:EE:20")
        assertEquals("AA:BB:CC:DD:EE:20", viewModel.state.value.macInput)
    }

    @Test
    fun `a wake from History brings its broadcast address, and the next device does not inherit it`() {
        viewModel.prefillMac("AA:BB:CC:DD:EE:10", "192.168.1.255")
        assertEquals("192.168.1.255", viewModel.state.value.broadcastIp)
        assertNull(sender.lastMac)

        // The same device sent to another address is a new prefill.
        assertTrue(viewModel.prefillMac("AA:BB:CC:DD:EE:10", "10.0.0.255"))
        assertEquals("10.0.0.255", viewModel.state.value.broadcastIp)

        viewModel.prefillMac("AA:BB:CC:DD:EE:20")
        assertEquals("255.255.255.255", viewModel.state.value.broadcastIp)
    }

    @Test
    fun `the broadcast address survives process death with its prefill or its edit`() {
        viewModel.prefillMac("AA:BB:CC:DD:EE:10", "192.168.1.255")
        val untouched = restoredViewModel()
        untouched.prefillMac("AA:BB:CC:DD:EE:10", "192.168.1.255")
        assertEquals("192.168.1.255", untouched.state.value.broadcastIp)

        viewModel.onBroadcastIpChanged("10.0.0.255")
        val edited = restoredViewModel()
        edited.prefillMac("AA:BB:CC:DD:EE:10", "192.168.1.255")
        assertEquals("10.0.0.255", edited.state.value.broadcastIp)
    }

    @Test
    fun `an already applied prefill reports nothing to scroll to`() {
        // The screen scrolls to the top on true, so a recreated screen must get false.
        assertTrue(viewModel.prefillMac("AA:BB:CC:DD:EE:10"))
        assertFalse(viewModel.prefillMac("AA:BB:CC:DD:EE:10"))
        assertFalse(restoredViewModel().prefillMac("AA:BB:CC:DD:EE:10"))
        assertTrue(viewModel.prefillMac("AA:BB:CC:DD:EE:20"))
    }

    @Test
    fun `the field survives process death with its prefill or its edit`() {
        viewModel.prefillMac("AA:BB:CC:DD:EE:10")
        val untouched = restoredViewModel()
        untouched.prefillMac("AA:BB:CC:DD:EE:10")
        assertEquals("AA:BB:CC:DD:EE:10", untouched.state.value.macInput)

        viewModel.onMacInputChanged("112233445566")
        val edited = restoredViewModel()
        edited.prefillMac("AA:BB:CC:DD:EE:10")
        assertEquals("11:22:33:44:55:66", edited.state.value.macInput)
    }

    @Test
    fun `onMacInputChanged formats partial input`() = runTest {
        viewModel.state.test {
            awaitItem() // initial

            viewModel.onMacInputChanged("aabb")

            val updated = awaitItem()
            assertEquals("AA:BB", updated.macInput)
        }
    }

    @Test
    fun `onBroadcastIpChanged updates broadcastIp`() = runTest {
        viewModel.state.test {
            awaitItem() // initial

            viewModel.onBroadcastIpChanged("192.168.1.255")

            val updated = awaitItem()
            assertEquals("192.168.1.255", updated.broadcastIp)
        }
    }

    @Test
    fun `onPortChanged updates port`() = runTest {
        viewModel.state.test {
            awaitItem() // initial

            viewModel.onPortChanged(7)

            val updated = awaitItem()
            assertEquals(7, updated.port)
        }
    }

    @Test
    fun `sendWol success shows status message`() = runTest {
        sender.result = Result.success(Unit)

        viewModel.state.test {
            awaitItem() // initial

            viewModel.sendWol("AA:BB:CC:DD:EE:FF", "255.255.255.255", 9)

            val withStatus = awaitItem()
            assertEquals(
                UiText.Resource(R.string.wol_status_sent, listOf("AA:BB:CC:DD:EE:FF")),
                withStatus.lastSentStatus,
            )
            assertNull(withStatus.error)
            cancelAndConsumeRemainingEvents()
        }
    }

    @Test
    fun `sendWol failure shows error`() = runTest {
        sender.result = Result.failure(RuntimeException("Network unreachable"))

        viewModel.state.test {
            awaitItem() // initial

            viewModel.sendWol("AA:BB:CC:DD:EE:FF", "255.255.255.255", 9)

            val errorState = awaitItem()
            assertEquals(UiText.Dynamic("Network unreachable"), errorState.error)
        }
    }

    @Test
    fun `saveTarget adds to DAO and hides dialog`() = runTest {
        viewModel.state.test {
            awaitItem() // initial

            viewModel.saveTarget("Router", "AA:BB:CC:DD:EE:FF", "192.168.1.255", 9)

            // We expect the dialog to be hidden and a target to appear
            // Consume remaining events and check final state
            val events = cancelAndConsumeRemainingEvents()
            val finalState = viewModel.state.value
            assertFalse(finalState.showAddDialog)
            assertEquals(1, finalState.savedTargets.size)
            assertEquals("Router", finalState.savedTargets[0].label)
            assertEquals("AA:BB:CC:DD:EE:FF", finalState.savedTargets[0].macAddress)
            assertEquals("192.168.1.255", finalState.savedTargets[0].broadcastIp)
            assertEquals(9, finalState.savedTargets[0].port)
        }
    }

    @Test
    fun `deleteTarget removes from DAO`() = runTest {
        viewModel.state.test {
            awaitItem() // initial

            viewModel.saveTarget("Router", "AA:BB:CC:DD:EE:FF", "192.168.1.255", 9)

            // Consume until we have the target
            val events1 = cancelAndConsumeRemainingEvents()
        }

        val target = viewModel.state.value.savedTargets[0]

        viewModel.state.test {
            val current = awaitItem()
            assertEquals(1, current.savedTargets.size)

            viewModel.deleteTarget(target)

            val afterDelete = awaitItem()
            assertTrue(afterDelete.savedTargets.isEmpty())
        }
    }

    @Test
    fun `showAddDialog sets showAddDialog to true and clears fields`() = runTest {
        viewModel.state.test {
            awaitItem() // initial

            viewModel.showAddDialog()

            val updated = awaitItem()
            assertTrue(updated.showAddDialog)
            assertEquals("", updated.addLabel)
            assertEquals("", updated.addMac)
            assertNull(updated.editingTarget)
        }
    }

    @Test
    fun `hideAddDialog sets showAddDialog to false and clears fields`() = runTest {
        viewModel.showAddDialog()

        viewModel.state.test {
            val current = awaitItem()
            assertTrue(current.showAddDialog)

            viewModel.hideAddDialog()

            val hidden = awaitItem()
            assertFalse(hidden.showAddDialog)
            assertEquals("", hidden.addLabel)
            assertEquals("", hidden.addMac)
            assertNull(hidden.editingTarget)
        }
    }

    @Test
    fun `editTarget opens dialog with target data`() = runTest {
        val target = WolTarget(
            id = 1,
            label = "Router",
            macAddress = "AA:BB:CC:DD:EE:FF",
            broadcastIp = "192.168.1.255",
            port = 9,
        )

        viewModel.state.test {
            awaitItem() // initial

            viewModel.editTarget(target)

            val editing = awaitItem()
            assertTrue(editing.showAddDialog)
            assertEquals("Router", editing.addLabel)
            assertEquals("AA:BB:CC:DD:EE:FF", editing.addMac)
            assertEquals(target, editing.editingTarget)
        }
    }

    @Test
    fun `renaming a target keeps its broadcast address and port, not the Quick Send ones`() = runTest {
        viewModel.saveTarget("Router", "AA:BB:CC:DD:EE:FF", "192.168.1.255", 7)
        val saved = viewModel.state.value.savedTargets.single()
        viewModel.onBroadcastIpChanged("10.0.0.255")
        viewModel.onPortChanged(4000)

        viewModel.editTarget(saved)
        viewModel.onAddLabelChanged("Office router")
        saveDialog()

        assertEquals(listOf(saved.copy(label = "Office router")), viewModel.state.value.savedTargets)
        assertFalse(viewModel.state.value.showAddDialog)
    }

    /** What the dialog's Update button does. */
    private fun saveDialog() = with(viewModel.state.value) {
        viewModel.updateTarget(addLabel, addMac, addBroadcastIp, addPort.toInt())
    }

    private fun savedRouter(): WolTarget {
        viewModel.saveTarget("Router", "AA:BB:CC:DD:EE:FF", "192.168.1.255", 7)
        viewModel.onBroadcastIpChanged("10.0.0.255")
        viewModel.onPortChanged(4000)
        return viewModel.state.value.savedTargets.single()
    }

    @Test
    fun `editing starts from the target's own address and port and saves changes to both`() {
        val saved = savedRouter()

        viewModel.editTarget(saved)
        assertEquals("192.168.1.255", viewModel.state.value.addBroadcastIp)
        assertEquals("7", viewModel.state.value.addPort)

        viewModel.onAddBroadcastIpChanged("172.16.0.255")
        viewModel.onAddPortChanged("")
        assertEquals("", viewModel.state.value.addPort)
        viewModel.onAddPortChanged("9")
        saveDialog()

        assertEquals(
            listOf(saved.copy(broadcastIp = "172.16.0.255", port = 9)),
            viewModel.state.value.savedTargets,
        )
        assertEquals("10.0.0.255", viewModel.state.value.broadcastIp)
        assertEquals(4000, viewModel.state.value.port)
    }

    @Test
    fun `adding starts from the Quick Send address and port and editing them leaves Quick Send alone`() {
        viewModel.onBroadcastIpChanged("10.0.0.255")
        viewModel.onPortChanged(4000)

        viewModel.showAddDialog()
        assertEquals("10.0.0.255", viewModel.state.value.addBroadcastIp)
        assertEquals("4000", viewModel.state.value.addPort)

        viewModel.onAddBroadcastIpChanged("172.16.0.255")
        viewModel.onAddPortChanged("7")
        assertEquals("10.0.0.255", viewModel.state.value.broadcastIp)
        assertEquals(4000, viewModel.state.value.port)
    }

    @Test
    fun `an address or port the sender would refuse is not saved`() {
        val saved = savedRouter()
        viewModel.editTarget(saved)

        listOf("", "0", "65536", "abc", "99999999999").forEach {
            viewModel.onAddPortChanged(it)
            assertFalse(viewModel.state.value.isAddPortValid, it)
        }
        listOf("1", "65535").forEach {
            viewModel.onAddPortChanged(it)
            assertTrue(viewModel.state.value.isAddPortValid, it)
        }
        listOf("", "router.local", "192.168.1", "192.168.1.256", " 192.168.1.255").forEach {
            viewModel.onAddBroadcastIpChanged(it)
            assertFalse(viewModel.state.value.isAddBroadcastIpValid, it)
        }

        viewModel.updateTarget("Changed", saved.macAddress, "router.local", 9)
        viewModel.updateTarget("Changed", saved.macAddress, "192.168.1.255", 0)
        viewModel.saveTarget("New", saved.macAddress, "192.168.1.256", 9)
        viewModel.saveTarget("New", saved.macAddress, "192.168.1.255", 65536)

        assertEquals(listOf(saved), viewModel.state.value.savedTargets)
    }

    @Test
    fun `cancelling an edit changes nothing`() {
        val saved = savedRouter()
        viewModel.editTarget(saved)
        viewModel.onAddBroadcastIpChanged("172.16.0.255")
        viewModel.onAddPortChanged("9")

        viewModel.hideAddDialog()

        assertEquals(listOf(saved), viewModel.state.value.savedTargets)
        assertEquals("10.0.0.255", viewModel.state.value.broadcastIp)
        assertEquals(4000, viewModel.state.value.port)
    }

    @Test
    fun `clearError clears error`() = runTest {
        sender.result = Result.failure(RuntimeException("fail"))
        viewModel.sendWol("AA:BB:CC:DD:EE:FF", "255.255.255.255", 9)

        viewModel.state.test {
            val current = awaitItem()
            assertEquals(UiText.Dynamic("fail"), current.error)

            viewModel.clearError()

            val cleared = awaitItem()
            assertNull(cleared.error)
        }
    }

    @Test
    fun `clearStatus clears lastSentStatus`() = runTest {
        sender.result = Result.success(Unit)
        viewModel.sendWol("AA:BB:CC:DD:EE:FF", "255.255.255.255", 9)

        viewModel.state.test {
            val current = awaitItem()
            assertEquals(
                UiText.Resource(R.string.wol_status_sent, listOf("AA:BB:CC:DD:EE:FF")),
                current.lastSentStatus,
            )

            viewModel.clearStatus()

            val cleared = awaitItem()
            assertNull(cleared.lastSentStatus)
        }
    }

    @Test
    fun `sendWolToTarget delegates to sendWol with target fields`() = runTest {
        sender.result = Result.success(Unit)

        val target = WolTarget(
            id = 1,
            label = "Router",
            macAddress = "11:22:33:44:55:66",
            broadcastIp = "10.0.0.255",
            port = 7,
        )

        viewModel.state.test {
            awaitItem() // initial

            viewModel.sendWolToTarget(target)

            val withStatus = awaitItem()
            assertEquals(
                UiText.Resource(R.string.wol_status_sent, listOf("11:22:33:44:55:66")),
                withStatus.lastSentStatus,
            )
            cancelAndConsumeRemainingEvents()
        }
    }
}
