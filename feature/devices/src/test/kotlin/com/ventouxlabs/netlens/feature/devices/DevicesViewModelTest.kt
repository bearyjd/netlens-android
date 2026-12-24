package com.ventouxlabs.netlens.feature.devices

import com.ventouxlabs.netlens.core.network.testing.FakeLocalNetworkAccess
import com.ventouxlabs.netlens.core.scan.network.FakeNetworkIdentity
import com.ventouxlabs.netlens.core.scan.network.NetworkKey
import com.ventouxlabs.netlens.feature.devices.model.WatchConfirm
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.ViewModelStore
import app.cash.turbine.test
import app.cash.turbine.TurbineTestContext
import com.ventouxlabs.netlens.core.data.dao.KnownDeviceDao
import com.ventouxlabs.netlens.core.data.model.DeviceAlertEntity
import com.ventouxlabs.netlens.core.data.model.DeviceAlertKind
import com.ventouxlabs.netlens.core.data.model.KnownDeviceEntity
import com.ventouxlabs.netlens.core.data.model.MergeKind
import com.ventouxlabs.netlens.core.data.model.WatchedNetworkEntity
import com.ventouxlabs.netlens.core.data.preferences.UserPreferencesRepository
import com.ventouxlabs.netlens.core.data.secure.KeyValueStore
import com.ventouxlabs.netlens.core.scan.testing.InventoryFakes
import com.ventouxlabs.netlens.feature.devices.model.WatchCadence
import com.ventouxlabs.netlens.feature.devices.model.DevicesUiState
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import com.ventouxlabs.netlens.core.data.testing.FakeKnownDeviceDao

@OptIn(ExperimentalCoroutinesApi::class)
class DevicesViewModelTest {

    @TempDir
    lateinit var tempDir: File

    private lateinit var knownDao: FakeKnownDeviceDao
    private lateinit var watchedDao: FakeWatchedNetworkDao
    private lateinit var identity: FakeNetworkIdentity
    private lateinit var fakes: InventoryFakes
    private lateinit var userPreferences: UserPreferencesRepository
    private lateinit var scheduler: RecordingWatchScheduler
    private lateinit var viewModel: DevicesViewModel

    private val access = FakeLocalNetworkAccess()
    private val viewModelStore = ViewModelStore()
    private val dataStoreScopes = mutableListOf<CoroutineScope>()

    /**
     * A DataStore keeps a collector alive on whatever scope it was built with, and this scope
     * captures the *delegating* `Dispatchers.Main`. Left uncancelled, that collector resumes on a
     * later test's dispatcher and any failure surfaces there as "uncaught exceptions before the
     * test started" — a flake in a test that did nothing wrong. Tracked so tearDown can close it.
     */
    private fun trackedDataStoreScope(): CoroutineScope =
        CoroutineScope(Dispatchers.Main + SupervisorJob()).also { dataStoreScopes += it }

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        knownDao = FakeKnownDeviceDao()
        watchedDao = FakeWatchedNetworkDao()
        identity = FakeNetworkIdentity()
        fakes = InventoryFakes()
        val dataStore = PreferenceDataStoreFactory.create(
            scope = trackedDataStoreScope(),
            produceFile = { File(tempDir, "test_prefs.preferences_pb") },
        )
        val fakeKeyValueStore = object : KeyValueStore {
            private val map = mutableMapOf<String, String>()
            override fun getString(key: String): String? = map[key]?.takeIf { it.isNotBlank() }
            override fun putString(key: String, value: String?) {
                if (value.isNullOrBlank()) map.remove(key) else map[key] = value
            }
        }
        userPreferences = UserPreferencesRepository(dataStore, fakeKeyValueStore)
        scheduler = RecordingWatchScheduler()
        viewModel = newViewModel()
        viewModelStore.put("devices", viewModel)
    }

    private fun newViewModel() = DevicesViewModel(
        knownDao, watchedDao, identity, userPreferences,
        RecordingDeviceInventoryRepository(), scheduler, fakes.networkKeys,
        UnconfinedTestDispatcher(),
        transactions = com.ventouxlabs.netlens.core.data.testing.FakeTransactionRunner(),
        localNetworkAccess = access,
    )

    @AfterEach
    fun tearDown() {
        // Order matters: cancel while Main is still this test's dispatcher, so the collectors
        // wind down here instead of in whichever test runs next.
        viewModelStore.clear()
        dataStoreScopes.forEach { it.cancel() }
        dataStoreScopes.clear()
        Dispatchers.resetMain()
    }

    @Test
    fun `search filters by display name`() = runTest {
        knownDao.seed(KnownDeviceEntity(macAddress = "M1", hostname = "printer", ip = "192.168.1.2", vendor = null))
        knownDao.seed(KnownDeviceEntity(macAddress = "M2", hostname = "laptop", ip = "192.168.1.3", vendor = null))
        viewModel.setSearchQuery("print")
        viewModel.uiState.test {
            val state = awaitStateWhere {
                it.searchQuery == "print" && it.devices.singleOrNull()?.hostname == "printer"
            }
            assertEquals(1, state.devices.size)
            assertEquals("printer", state.devices.first().hostname)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `a skipped background check is shown while a watch looks on, and survives a search`() = runTest {
        identity.gatewayMac = "AA:BB:CC:DD:EE:FF"
        identity.subnet = "192.168.1.0/24"
        viewModel.watchCurrentNetwork()
        viewModel.confirmWatch()
        userPreferences.setWatchMasterEnabled(true)

        viewModel.uiState.test {
            awaitStateWhere { it.masterWatchEnabled && it.watchedNetworks.isNotEmpty() }

            userPreferences.setWatchSkippedByVpn(true)
            awaitStateWhere { it.showWatchSkippedByVpn }

            viewModel.setSearchQuery("print")
            assertTrue(awaitStateWhere { it.searchQuery == "print" }.showWatchSkippedByVpn)

            userPreferences.setWatchSkippedByVpn(false)
            awaitStateWhere { !it.showWatchSkippedByVpn }
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `a skipped background check is not shown once no watch is on`() {
        val watched = WatchedNetworkEntity(displayName = "Home", identityKey = "gw-mac:aabbccddeeff", subnet = "192.168.1.0/24", watchEnabled = true)
        val skipped = DevicesUiState(watchSkippedByVpn = true, masterWatchEnabled = true, watchedNetworks = listOf(watched))

        assertTrue(skipped.showWatchSkippedByVpn)
        val latest = com.ventouxlabs.netlens.core.data.preferences.WatchRunRecord(
            lastResult = com.ventouxlabs.netlens.core.data.preferences.WatchRunResult.COULD_NOT_VERIFY,
            lastAttemptAt = 1_000L,
        )
        assertFalse(skipped.copy(watchRun = latest).showWatchSkippedByVpn)
        assertFalse(skipped.copy(masterWatchEnabled = false).showWatchSkippedByVpn)
        assertFalse(skipped.copy(watchedNetworks = listOf(watched.copy(watchEnabled = false))).showWatchSkippedByVpn)
        assertFalse(skipped.copy(watchedNetworks = emptyList()).showWatchSkippedByVpn)
        assertFalse(skipped.copy(watchSkippedByVpn = false).showWatchSkippedByVpn)
    }

    @Test
    fun `toggleKnown flips the flag`() = runTest {
        knownDao.seed(KnownDeviceEntity(id = 7, macAddress = "M1", hostname = "h", ip = "192.168.1.2", vendor = null, isKnown = false))
        viewModel.toggleKnown(7)
        assertTrue(knownDao.byId(7)?.isKnown == true)
    }

    @Test
    fun `opening an alert after a merge selects the surviving device`() = runTest {
        val loser = device(7)
        val survivor = device(8)
        knownDao.seed(loser, survivor)
        val alert = DeviceAlertEntity(
            deviceId = loser.id, occurredAt = 100, kind = DeviceAlertKind.NEW_DEVICE,
            name = "Before merge", ip = loser.ip, vendor = null,
        )
        assertTrue(knownDao.recordAlert(alert))
        val alertId = knownDao.observeAlerts().first().single().id
        assertTrue(InventoryFakes(knownDao).identity.mergeDevices(survivor.id, loser.id, false, MergeKind.USER))

        val (vm, _) = buildViewModelOnStandardDispatcher()
        vm.selectAlertDevice(alertId)
        advanceUntilIdle()
        assertEquals(survivor.id, vm.uiState.value.selectedDevice?.id)
    }

    @Test
    fun `a newer alert tap cancels the older lookup`() = runTest {
        knownDao.seed(device(7), device(8))
        val earlierLookup = CompletableDeferred<Long?>()
        val laterLookup = CompletableDeferred<Long?>()
        val lookupIds = mutableListOf<Long>()
        val delayedDao = object : KnownDeviceDao by knownDao {
            override suspend fun deviceIdForAlert(id: Long): Long? {
                lookupIds += id
                return if (id == 21L) earlierLookup.await() else laterLookup.await()
            }
        }
        val (vm, _) = buildViewModelOnStandardDispatcher(delayedDao)
        vm.selectAlertDevice(21)
        runCurrent()
        vm.selectAlertDevice(22)
        runCurrent()
        assertEquals(listOf(21L, 22L), lookupIds)

        earlierLookup.complete(7)
        runCurrent()
        assertNull(vm.uiState.value.selectedDevice)

        laterLookup.complete(8)
        advanceUntilIdle()
        assertEquals(8L, vm.uiState.value.selectedDevice?.id)
    }

    @Test
    fun `an alert lookup cannot override a newer manual selection`() = runTest {
        knownDao.seed(device(7), device(8))
        val pending = CompletableDeferred<Long?>()
        val delayedDao = object : KnownDeviceDao by knownDao {
            override suspend fun deviceIdForAlert(id: Long): Long? = pending.await()
        }
        val (vm, _) = buildViewModelOnStandardDispatcher(delayedDao)

        vm.selectAlertDevice(21)
        runCurrent()
        vm.selectDevice(8)
        pending.complete(7)
        advanceUntilIdle()
        assertEquals(8L, vm.uiState.value.selectedDevice?.id)
    }

    private fun device(id: Long) =
        KnownDeviceEntity(id = id, macAddress = null, hostname = "Device $id", ip = "192.168.1.$id", vendor = null)

    @Test
    fun `watchCurrentNetwork captures gateway identity into a watched network`() = runTest {
        identity.gatewayMac = "AA:BB:CC:DD:EE:FF"
        identity.subnet = "192.168.1.0/24"
        identity.ssid = "HomeWiFi"
        viewModel.watchCurrentNetwork()
        viewModel.confirmWatch()
        val watched = watchedDao.getByIdentityKey("gw-mac:aabbccddeeff")
        assertEquals("HomeWiFi", watched?.displayName)
        assertEquals("192.168.1.0/24", watched?.subnet)
    }

    @Test
    fun `watchCurrentNetwork stores a sanitised SSID as the display name`() = runTest {
        identity.gatewayMac = "AA:BB:CC:DD:EE:FF"
        identity.subnet = "192.168.1.0/24"
        identity.ssid = "Home\u202EWi\u200BFi\n"
        viewModel.watchCurrentNetwork()
        viewModel.confirmWatch()
        assertEquals("HomeWiFi", watchedDao.getByIdentityKey("gw-mac:aabbccddeeff")?.displayName)
    }

    @Test
    fun `watchCurrentNetwork is a no-op when gateway is unresolvable`() = runTest {
        identity.gatewayMac = null
        viewModel.watchCurrentNetwork()
        assertTrue(watchedDao.networks.isEmpty())
    }

    @Test
    fun `watchCurrentNetwork stores the key whatever way the gateway MAC is spelt`() = runTest {
        identity.gatewayMac = "aa-bb-cc-dd-ee-ff"
        identity.subnet = "192.168.1.0/24"
        viewModel.watchCurrentNetwork()
        viewModel.confirmWatch()
        assertEquals(listOf("gw-mac:aabbccddeeff"), watchedDao.networks.map { it.identityKey })
    }

    @Test
    fun `watchCurrentNetwork refuses a gateway MAC the key rules refuse`() = runTest {
        listOf("ff:ff:ff:ff:ff:ff", "00:00:00:00:00:00", "01:00:5e:00:00:01", "junk").forEach { mac ->
            identity.gatewayMac = mac
            identity.subnet = "192.168.1.0/24"
            viewModel.clearWatchError()
            viewModel.watchCurrentNetwork()
            advanceUntilIdle()
            assertEquals(R.string.devices_watch_unresolved, viewModel.uiState.value.watchError, mac)
        }
        assertTrue(watchedDao.networks.isEmpty())
    }

    @Test
    fun `watchCurrentNetwork surfaces an error when network is unresolvable`() = runTest {
        identity.gatewayMac = null
        identity.subnet = null
        viewModel.watchCurrentNetwork()
        advanceUntilIdle()
        assertEquals(R.string.devices_watch_unresolved, viewModel.uiState.value.watchError)
        assertTrue(watchedDao.networks.isEmpty())
    }

    private val legacy = WatchedNetworkEntity(
        id = 7, displayName = "Old home", identityKey = "gw-mac:aabbccddeeff", subnet = "192.168.1.0/24",
    )

    @Test
    fun `only confirmation replaces the MAC and keeps the watch and sightings key`() = runTest {
        watchedDao.upsertBlocking(legacy)
        macLessNetwork()
        viewModel.rewatch(legacy)
        assertEquals("Old home", viewModel.uiState.value.watchConfirm?.previousLabel)
        assertEquals("HomeWiFi", viewModel.uiState.value.watchConfirm?.label)
        viewModel.cancelWatch()
        viewModel.confirmWatch()
        assertEquals(legacy, watchedDao.networks.single())
        assertEquals(tlsKey.key, fakes.networkKeys.canonicalForKey(tlsKey.key))

        viewModel.rewatch(legacy)
        viewModel.confirmWatch()
        assertEquals(legacy.copy(identityKey = tlsKey.key), watchedDao.networks.single())
        assertEquals(legacy.identityKey, fakes.networkKeys.canonicalForKey(tlsKey.key))
    }

    @Test
    fun `rewatch refuses a changed proof or a removed watch without linking history`() = runTest {
        watchedDao.upsertBlocking(legacy)
        macLessNetwork()
        viewModel.rewatch(legacy)
        identity.gatewayKey = null
        viewModel.confirmWatch()
        assertEquals(legacy, watchedDao.networks.single())
        macLessNetwork()
        viewModel.rewatch(legacy)
        watchedDao.delete(legacy.id)
        viewModel.confirmWatch()
        assertTrue(watchedDao.networks.isEmpty())
        assertEquals(tlsKey.key, fakes.networkKeys.canonicalForKey(tlsKey.key))
    }

    @Test
    fun `rewatch cannot take a certificate from an existing network`() = runTest {
        watchedDao.upsertBlocking(legacy)
        macLessNetwork()
        fakes.networkKeys.canonicalize(listOf(tlsKey), 1L)
        viewModel.rewatch(legacy)
        viewModel.confirmWatch()
        assertEquals(R.string.devices_rewatch_conflict, viewModel.uiState.value.watchError)
        assertEquals(legacy, watchedDao.networks.single())
        assertEquals(tlsKey.key, fakes.networkKeys.canonicalForKey(tlsKey.key))
    }

    @Test
    fun `rewatch refuses a different subnet before probing`() = runTest {
        watchedDao.upsertBlocking(legacy)
        macLessNetwork()
        identity.subnet = "10.0.0.0/24"
        viewModel.rewatch(legacy)
        assertNull(viewModel.uiState.value.watchConfirm)
        assertEquals(0, identity.probeCalls)
    }

    private val tlsKey = NetworkKey(NetworkKey.Kind.GATEWAY_ID, "tls_key_sha256:" + "ab".repeat(32))

    private fun macLessNetwork(probe: NetworkKey? = tlsKey) {
        identity.gatewayMac = null
        identity.gatewayIp = "192.168.1.1"
        identity.subnet = "192.168.1.0/24"
        identity.ssid = "HomeWiFi"
        identity.gatewayKey = probe
    }

    @Test
    fun `a readable MAC stores a gw-mac row, asks first, and never probes`() = runTest {
        identity.gatewayMac = "AA:BB:CC:DD:EE:FF"
        identity.gatewayIp = "192.168.1.1"
        identity.subnet = "192.168.1.0/24"
        identity.ssid = "HomeWiFi"
        identity.gatewayKey = tlsKey
        viewModel.watchCurrentNetwork()
        assertTrue(watchedDao.networks.isEmpty())
        assertEquals(WatchConfirm("HomeWiFi", viaCertificate = false), viewModel.uiState.value.watchConfirm)
        viewModel.confirmWatch()
        assertEquals(listOf("gw-mac:aabbccddeeff"), watchedDao.networks.map { it.identityKey })
        assertEquals(0, identity.probeCalls)
        assertNull(viewModel.uiState.value.watchConfirm)
    }

    @Test
    fun `without a MAC the probe key is stored as a gw-id with no prior scan, and its alias is registered`() = runTest {
        macLessNetwork()
        viewModel.watchCurrentNetwork()
        assertTrue(watchedDao.networks.isEmpty())
        assertTrue(fakes.aliases.all.isEmpty())
        assertEquals(WatchConfirm("HomeWiFi", viaCertificate = true), viewModel.uiState.value.watchConfirm)
        viewModel.confirmWatch()
        val row = watchedDao.networks.single()
        assertEquals(tlsKey.key, row.identityKey)
        assertEquals("192.168.1.0/24", row.subnet)
        assertTrue(row.watchEnabled)
        assertEquals(tlsKey.key, fakes.aliases.canonicalFor(tlsKey.key))
        assertEquals(1, identity.probeCalls)
        assertEquals(tlsKey.key, fakes.networkKeys.canonicalForKey(row.identityKey))
    }

    @Test
    fun `with the local network blocked the router is not probed or blamed`() = runTest {
        macLessNetwork(probe = null)
        access.denied = true
        viewModel.watchCurrentNetwork()
        assertEquals(R.string.devices_watch_local_network_blocked, viewModel.uiState.value.watchError)
        assertEquals(0, identity.probeCalls)
        assertNull(viewModel.uiState.value.watchConfirm)
    }

    @Test
    fun `opening the screen while access is denied shows the blocked state`() = runTest {
        access.denied = true

        val opened = newViewModel().also { viewModelStore.put("devices-denied", it) }

        assertTrue(opened.uiState.value.localNetworkDenied)
    }

    @Test
    fun `the blocked state survives a search and clears when read again after access returns`() = runTest {
        access.denied = true
        viewModel.refreshLocalNetworkAccess()
        viewModel.setSearchQuery("print")
        assertTrue(viewModel.uiState.value.localNetworkDenied)

        access.denied = false
        viewModel.refreshLocalNetworkAccess()
        assertFalse(viewModel.uiState.value.localNetworkDenied)
    }

    @Test
    fun `without a MAC and without a proven key nothing is watched and the user is told why`() = runTest {
        macLessNetwork(probe = null)
        viewModel.watchCurrentNetwork()
        assertEquals(R.string.devices_watch_no_gateway_proof, viewModel.uiState.value.watchError)
        assertNull(viewModel.uiState.value.watchConfirm)
        viewModel.confirmWatch()
        assertTrue(watchedDao.networks.isEmpty())
        assertTrue(fakes.aliases.all.isEmpty())
    }

    @Test
    fun `no subnet is refused as unresolved before any probe`() = runTest {
        macLessNetwork()
        identity.subnet = null
        viewModel.watchCurrentNetwork()
        assertEquals(R.string.devices_watch_unresolved, viewModel.uiState.value.watchError)
        assertEquals(0, identity.probeCalls)
        assertTrue(watchedDao.networks.isEmpty())
    }

    @Test
    fun `cancelling the confirm dialog writes nothing`() = runTest {
        macLessNetwork()
        viewModel.watchCurrentNetwork()
        viewModel.cancelWatch()
        assertNull(viewModel.uiState.value.watchConfirm)
        viewModel.confirmWatch()
        assertTrue(watchedDao.networks.isEmpty())
        assertTrue(fakes.aliases.all.isEmpty())
    }

    @Test
    fun `the confirm dialog names the network with hostile characters flattened`() = runTest {
        macLessNetwork()
        identity.ssid = "Home\u202EWi\u200BFi\n\u0007"
        viewModel.watchCurrentNetwork()
        val label = viewModel.uiState.value.watchConfirm?.label
        assertEquals("HomeWiFi", label)
        assertEquals(label, com.ventouxlabs.netlens.core.network.DisplayText.flatten(label))
    }

    @Test
    fun `the dialog falls back to the subnet when there is no SSID`() = runTest {
        macLessNetwork()
        identity.ssid = null
        viewModel.watchCurrentNetwork()
        assertEquals("192.168.1.0/24", viewModel.uiState.value.watchConfirm?.label)
    }

    @Test
    fun `watching the same network again leaves one row and one alias`() = runTest {
        macLessNetwork()
        repeat(2) {
            viewModel.watchCurrentNetwork()
            viewModel.confirmWatch()
        }
        assertEquals(listOf(tlsKey.key), watchedDao.networks.map { it.identityKey })
        assertEquals(1, fakes.aliases.all.count { it.aliasKey == tlsKey.key })
    }

    @Test
    fun `clearWatchError resets the transient error`() = runTest {
        identity.gatewayMac = null
        identity.subnet = null
        viewModel.watchCurrentNetwork()
        advanceUntilIdle()
        assertEquals(R.string.devices_watch_unresolved, viewModel.uiState.value.watchError)
        viewModel.clearWatchError()
        advanceUntilIdle()
        assertNull(viewModel.uiState.value.watchError)
    }

    @Test
    fun `setCadence persists the cadence`() = runTest {
        viewModel.setCadence(WatchCadence.SIX_HOURS, isPro = false)
        assertEquals(360, userPreferences.watchCadenceMinutes.first())
    }

    @Test
    fun `auto merge is unknown until the preference loads, then the persisted value, then follows toggles`() = runTest {
        assertNull(DevicesUiState().autoMergeEnabled)

        // The default-on repository value arrives with the first preferences emission.
        assertEquals(true, viewModel.uiState.value.autoMergeEnabled)

        viewModel.setAutoMergeDevices(false)
        assertEquals(false, userPreferences.autoMergeDevices.first())
        assertEquals(false, viewModel.uiState.value.autoMergeEnabled)

        viewModel.setAutoMergeDevices(true)
        assertEquals(true, viewModel.uiState.value.autoMergeEnabled)
    }

    @Test
    fun `auto merge reads as loading, never on, before the first preferences emission`() = runTest {
        val (vm, _) = buildViewModelOnStandardDispatcher()
        vm.setAutoMergeDevices(false)

        assertNull(vm.uiState.value.autoMergeEnabled) // nothing has run: neither on nor off
        advanceUntilIdle()
        assertEquals(false, vm.uiState.value.autoMergeEnabled)
    }

    @Test
    fun `first toggle waits for confirmation before adding a network and scheduling`() = runTest {
        macLessNetwork()
        viewModel.toggleWatch(true, isPro = true)
        assertEquals("HomeWiFi", viewModel.uiState.value.watchConfirm?.label)
        assertTrue(watchedDao.networks.isEmpty())
        assertTrue(scheduler.calls.isEmpty())
        viewModel.cancelWatch()
        assertFalse(userPreferences.watchMasterEnabled.first())
        scheduler.beforeApply = { assertEquals(tlsKey.key, watchedDao.networks.single().identityKey) }
        viewModel.toggleWatch(true, isPro = true)
        viewModel.confirmWatch()
        advanceUntilIdle()
        assertEquals(tlsKey.key, watchedDao.networks.single().identityKey)
        assertTrue(userPreferences.watchMasterEnabled.first())
        assertEquals(WatchCadence.ONE_HOUR, scheduler.calls.single().cadence)
    }

    @Test
    fun `first toggle re-enables a disabled matching row in place`() = runTest {
        val saved = legacy.copy(identityKey = tlsKey.key, watchEnabled = false)
        watchedDao.upsertBlocking(saved)
        macLessNetwork()
        viewModel.toggleWatch(true, isPro = true)
        assertTrue(scheduler.calls.isEmpty())
        viewModel.confirmWatch()
        advanceUntilIdle()
        assertEquals(saved.copy(watchEnabled = true), watchedDao.networks.single())
        assertTrue(scheduler.calls.single().masterEnabled)
    }

    @Test
    fun `resuming a saved watch does not probe or add the current network`() = runTest {
        watchedDao.upsertBlocking(legacy)
        macLessNetwork()
        viewModel.toggleWatch(true, isPro = true)
        advanceUntilIdle()
        assertEquals(0, identity.probeCalls)
        assertEquals(legacy, watchedDao.networks.single())
        assertTrue(scheduler.calls.single().masterEnabled)
    }

    @Test
    fun `free toggle and missing proof leave watch off`() = runTest {
        macLessNetwork(null)
        viewModel.toggleWatch(true, isPro = false)
        assertEquals(0, identity.probeCalls)
        viewModel.toggleWatch(true, isPro = true)
        assertEquals(R.string.devices_watch_no_gateway_proof, viewModel.uiState.value.watchError)
        assertFalse(userPreferences.watchMasterEnabled.first())
        assertTrue(scheduler.calls.isEmpty())
    }

    @Test
    fun `setMasterWatch enqueues only when pro and master enabled`() = runTest {
        viewModel.setMasterWatch(enabled = true, isPro = true)
        assertTrue(scheduler.calls.any { it.isPro && it.masterEnabled })
    }

    @Test
    fun `setMasterWatch schedules with the newly-set value, not a stale uiState read`() = runTest {
        // A dispatcher that does NOT run launched coroutines inline (unlike UnconfinedTestDispatcher
        // used by the other tests in this class) so the persist-then-schedule ordering is actually
        // exercised, the same way it would run on a real Android main-thread dispatcher.
        val (vm, standardScheduler) = buildViewModelOnStandardDispatcher()

        vm.setMasterWatch(enabled = true, isPro = true)

        // Nothing has run yet: proves the schedule call is not observable until the coroutine
        // that persists AND schedules actually executes.
        assertTrue(standardScheduler.calls.isEmpty())

        advanceUntilIdle()

        // The scheduler call must reflect the value just set (true), never a re-read of the
        // pre-update uiState (which would still report false at this point).
        assertEquals(1, standardScheduler.calls.size)
        assertTrue(standardScheduler.calls.single().masterEnabled)
    }

    @Test
    fun `setCadence schedules with the newly-set cadence, not a stale uiState read`() = runTest {
        val (vm, standardScheduler) = buildViewModelOnStandardDispatcher()

        vm.setCadence(WatchCadence.SIX_HOURS, isPro = true)
        assertTrue(standardScheduler.calls.isEmpty())

        advanceUntilIdle()

        assertEquals(1, standardScheduler.calls.size)
        assertEquals(WatchCadence.SIX_HOURS, standardScheduler.calls.single().cadence)
    }

    private fun kotlinx.coroutines.test.TestScope.buildViewModelOnStandardDispatcher(dao: KnownDeviceDao = knownDao):
        Pair<DevicesViewModel, RecordingWatchScheduler> {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val dataStore = PreferenceDataStoreFactory.create(
            scope = trackedDataStoreScope(),
            produceFile = { File(tempDir, "standard_prefs_${System.nanoTime()}.preferences_pb") },
        )
        val fakeKeyValueStore = object : KeyValueStore {
            private val map = mutableMapOf<String, String>()
            override fun getString(key: String): String? = map[key]?.takeIf { it.isNotBlank() }
            override fun putString(key: String, value: String?) {
                if (value.isNullOrBlank()) map.remove(key) else map[key] = value
            }
        }
        val prefs = UserPreferencesRepository(dataStore, fakeKeyValueStore)
        val standardScheduler = RecordingWatchScheduler()
        val vm = DevicesViewModel(
            dao, watchedDao, identity, prefs,
            RecordingDeviceInventoryRepository(), standardScheduler, InventoryFakes().networkKeys,
            StandardTestDispatcher(testScheduler),
            transactions = com.ventouxlabs.netlens.core.data.testing.FakeTransactionRunner(),
            localNetworkAccess = FakeLocalNetworkAccess(),
        )
        viewModelStore.put("devices-standard", vm)
        return vm to standardScheduler
    }
}

/** Awaits the first emitted devices state satisfying [predicate]. */
private suspend fun TurbineTestContext<DevicesUiState>.awaitStateWhere(
    predicate: (DevicesUiState) -> Boolean,
): DevicesUiState {
    var item = awaitItem()
    while (!predicate(item)) item = awaitItem()
    return item
}
