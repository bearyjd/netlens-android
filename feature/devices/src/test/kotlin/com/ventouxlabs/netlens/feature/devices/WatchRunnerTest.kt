package com.ventouxlabs.netlens.feature.devices

import com.ventouxlabs.netlens.core.network.testing.FakeLocalNetworkAccess
import com.ventouxlabs.netlens.core.network.testing.FakeProbeInterceptionDetector
import com.ventouxlabs.netlens.core.scan.network.FakeNetworkIdentity
import com.ventouxlabs.netlens.core.data.model.NetworkKeyAliasEntity
import com.ventouxlabs.netlens.core.data.model.WatchedNetworkEntity
import com.ventouxlabs.netlens.core.scan.engine.DeviceDiscoveryPipelineImpl
import com.ventouxlabs.netlens.core.scan.engine.DeviceFingerprinterImpl
import com.ventouxlabs.netlens.core.scan.engine.FakeArpTableReader
import com.ventouxlabs.netlens.core.scan.engine.FakeLanMdnsScanner
import com.ventouxlabs.netlens.core.scan.engine.FakeNetBiosProber
import com.ventouxlabs.netlens.core.scan.engine.FakeSsdpScanner
import com.ventouxlabs.netlens.core.scan.engine.FakeOuiLookup
import com.ventouxlabs.netlens.core.scan.engine.FakeSubnetScanner
import com.ventouxlabs.netlens.core.scan.model.LanDevice
import com.ventouxlabs.netlens.core.scan.network.NetworkKeyCanonicalizer
import com.ventouxlabs.netlens.core.scan.testing.InventoryFakes
import com.ventouxlabs.netlens.core.scan.testing.RecordingNewDeviceNotifier
import com.ventouxlabs.netlens.core.scan.network.NetworkKey.Kind
import com.ventouxlabs.netlens.core.scan.network.NetworkKey
import com.ventouxlabs.netlens.core.scan.network.NetworkKeys
import androidx.datastore.preferences.core.edit
import com.ventouxlabs.netlens.core.data.preferences.UserPreferencesRepository
import com.ventouxlabs.netlens.core.data.preferences.WatchRunResult
import com.ventouxlabs.netlens.core.data.testing.FakeDataStore
import com.ventouxlabs.netlens.core.data.testing.FakeKeyValueStore
import com.ventouxlabs.netlens.core.scan.engine.LanNetworkBinder
import com.ventouxlabs.netlens.core.scan.engine.SubnetScanner
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class WatchRunnerTest {

    private fun runner(
        identity: FakeNetworkIdentity,
        watchedDao: FakeWatchedNetworkDao,
        subnetScanner: SubnetScanner = FakeSubnetScanner(),
        arp: FakeArpTableReader = FakeArpTableReader(),
        oui: FakeOuiLookup = FakeOuiLookup(),
        repo: RecordingDeviceInventoryRepository = RecordingDeviceInventoryRepository(),
        keys: NetworkKeyCanonicalizer = InventoryFakes().networkKeys,
        interception: FakeProbeInterceptionDetector = FakeProbeInterceptionDetector(),
        preferences: UserPreferencesRepository = preferences(),
        access: FakeLocalNetworkAccess = FakeLocalNetworkAccess(),
    ) = WatchRunner(
        identity,
        watchedDao,
        DeviceDiscoveryPipelineImpl(
            subnetScanner, FakeLanMdnsScanner(), FakeSsdpScanner(), FakeNetBiosProber(), arp, DeviceFingerprinterImpl(oui), oui,
        ),
        repo,
        keys,
        interception,
        preferences,
        access,
    ) to repo

    private fun preferences() = UserPreferencesRepository(FakeDataStore(), FakeKeyValueStore())

    private fun homeIdentity() = FakeNetworkIdentity().apply { gatewayMac = homeMac; subnet = "192.168.1.0/24" }

    private fun oneDevice() = FakeSubnetScanner().apply { devices = listOf(LanDevice(ip = "192.168.1.10")) }

    @Test
    fun `unresolvable gateway is a no-op`() = runTest {
        val identity = FakeNetworkIdentity().apply { gatewayMac = null }
        val (r, repo) = runner(identity, FakeWatchedNetworkDao().also(::watchedHome))
        assertEquals(WatchOutcome.NoGateway, r.run())
        assertTrue(repo.calls.isEmpty())
    }

    @Test
    fun `gateway not in watched set is a no-op`() = runTest {
        val identity = FakeNetworkIdentity().apply { gatewayMac = "AA:BB:CC:DD:EE:FF"; subnet = "192.168.1.0/24" }
        val (r, repo) = runner(identity, FakeWatchedNetworkDao())
        assertEquals(WatchOutcome.NotWatched, r.run())
        assertTrue(repo.calls.isEmpty())
    }

    @Test
    fun `watched network sweep persists tagged devices`() = runTest {
        val identity = FakeNetworkIdentity().apply { gatewayMac = "AA:BB:CC:DD:EE:FF"; subnet = "192.168.1.0/24" }
        val watchedDao = FakeWatchedNetworkDao().apply {
            upsertBlocking(WatchedNetworkEntity(id = 3, displayName = "Home", identityKey = "gw-mac:aabbccddeeff", subnet = "192.168.1.0/24", watchEnabled = true))
        }
        val subnetScanner = FakeSubnetScanner().apply { devices = listOf(LanDevice(ip = "192.168.1.10")) }
        val arp = FakeArpTableReader().apply { table = mapOf("192.168.1.10" to "11:22:33:44:55:66") }
        // Keyed on the OUI prefix, which is what a real vendor database is keyed on. The local
        // copy of this fake matched the whole MAC, so it could not tell whether WatchRunner passed
        // something the real lookup would resolve — any string would do as long as the test echoed
        // it back. Now the assertion on `vendor` below actually means something.
        val oui = FakeOuiLookup().apply { table["11:22:33"] = "Acme" }
        val (r, repo) = runner(identity, watchedDao, subnetScanner, arp, oui)
        val outcome = r.run()
        assertEquals(WatchOutcome.Swept(1), outcome)
        assertEquals(1, repo.calls.size)
        assertEquals(3L, repo.calls.first().networkId)
        assertEquals("11:22:33:44:55:66", repo.calls.first().devices.first().macAddress)
        assertEquals("Acme", repo.calls.first().devices.first().vendor)
    }

    @Test
    fun `watched but disabled network is a no-op`() = runTest {
        val identity = FakeNetworkIdentity().apply { gatewayMac = "AA:BB:CC:DD:EE:FF"; subnet = "192.168.1.0/24" }
        val watchedDao = FakeWatchedNetworkDao().apply {
            upsertBlocking(WatchedNetworkEntity(id = 4, displayName = "Home", identityKey = "gw-mac:aabbccddeeff", subnet = "192.168.1.0/24", watchEnabled = false))
        }
        val (r, repo) = runner(identity, watchedDao)
        assertEquals(WatchOutcome.NotWatched, r.run())
        assertTrue(repo.calls.isEmpty())
    }

    private val homeMac = "AA:BB:CC:DD:EE:00"
    private fun watchedHome(dao: FakeWatchedNetworkDao) = dao.upsertBlocking(
        WatchedNetworkEntity(id = 7, displayName = "Home", identityKey = NetworkKey.gatewayMac(homeMac)!!.key, subnet = "192.168.1.0/24", watchEnabled = true),
    )

    @Test
    fun `a stored key that is not a strong key in the app's spelling matches nothing`() = runTest {
        val l3 = NetworkKeys.build(null, "192.168.1.1", "192.168.1.0/24", emptyList()).single().key
        listOf(l3, "invalid:7", "AA:BB:CC:DD:EE:00", "aa:bb:cc:dd:ee:00", "gw-mac:AABBCCDDEE00", "gw-id:mac_universal:aabbccddee00", "").forEach { planted ->
            val watchedDao = FakeWatchedNetworkDao().apply {
                upsertBlocking(WatchedNetworkEntity(id = 7, displayName = "Home", identityKey = planted, subnet = "192.168.1.0/24", watchEnabled = true))
            }
            val (r, repo) = runner(homeIdentity(), watchedDao, oneDevice())
            assertEquals(WatchOutcome.NotWatched, r.run(), "'$planted'")
            assertTrue(repo.calls.isEmpty())
        }
    }

    @Test
    fun `hotel sharing only the l3 hint is not watched and is not aliased to home`() = runTest {
        val fakes = InventoryFakes()
        val watchedDao = FakeWatchedNetworkDao().also(::watchedHome)
        val home = FakeNetworkIdentity().apply { gatewayMac = homeMac; gatewayIp = "192.168.1.1"; subnet = "192.168.1.0/24" }
        // the foreground scan of home records its keys
        fakes.networkKeys.canonicalize(home.currentNetworkKeys(), now = 1)

        val hotel = FakeNetworkIdentity().apply { gatewayMac = "10:22:33:44:55:66"; gatewayIp = "192.168.1.1"; subnet = "192.168.1.0/24" }
        fakes.networkKeys.canonicalize(hotel.currentNetworkKeys(), now = 2)
        val (r, repo) = runner(hotel, watchedDao, keys = fakes.networkKeys)

        assertEquals(WatchOutcome.NotWatched, r.run())
        assertTrue(repo.calls.isEmpty())
        assertEquals("gw-mac:102233445566", fakes.aliases.canonicalFor("gw-mac:102233445566")) // not aliased to home
    }

    @Test
    fun `an l3-only match is never watched`() = runTest {
        val identity = FakeNetworkIdentity().apply { gatewayIp = "192.168.1.1"; subnet = "192.168.1.0/24" }
        val watchedDao = FakeWatchedNetworkDao().also(::watchedHome)
        // even if an l3 key were somehow recorded as an alias of the watched network, it must not match
        val fakes = InventoryFakes()
        val l3 = identity.currentNetworkKeys().single().key
        fakes.aliases.insertIfNew(NetworkKeyAliasEntity(l3, "gw-mac:aabbccddee00", 1))
        fakes.aliases.insertIfNew(NetworkKeyAliasEntity("gw-mac:aabbccddee00", "gw-mac:aabbccddee00", 1))
        val (r, repo) = runner(identity, watchedDao, keys = fakes.networkKeys)

        assertEquals(WatchOutcome.CouldNotVerify, r.run())
        assertTrue(repo.calls.isEmpty())
    }

    @Test
    fun `recorded aliases cannot identify the current network without a strong observation`() = runTest {
        val fakes = InventoryFakes()
        val watchedDao = FakeWatchedNetworkDao().also(::watchedHome)
        // foreground, ARP readable: the gateway MAC and a proven gateway id are both recorded
        fakes.networkKeys.canonicalize(
            listOf(NetworkKey.gatewayMac(homeMac)!!, NetworkKey(Kind.GATEWAY_ID, "upnp_udn:uuid:router")), now = 1,
        )
        // background lite sweep on the same network, ARP now unreadable: only the l3 hint is left
        val background = FakeNetworkIdentity().apply { gatewayMac = null; gatewayIp = "192.168.1.1"; subnet = "192.168.1.0/24" }
        val subnetScanner = FakeSubnetScanner().apply { devices = listOf(LanDevice(ip = "192.168.1.10")) }
        val (r, repo) = runner(background, watchedDao, subnetScanner, keys = fakes.networkKeys)

        assertEquals(WatchOutcome.CouldNotVerify, r.run())
        assertTrue(repo.calls.isEmpty())
    }

    @Test
    fun `a gateway id shared with home does not make the hotel watched or aliased`() = runTest {
        val fakes = InventoryFakes()
        val watchedDao = FakeWatchedNetworkDao().also(::watchedHome)
        val sharedId = NetworkKey(Kind.GATEWAY_ID, "upnp_udn:uuid:router")
        fakes.networkKeys.canonicalize(listOf(NetworkKey.gatewayMac(homeMac)!!, sharedId), now = 1)
        val hotelMac = NetworkKey.gatewayMac("10:22:33:44:55:66")!!
        assertEquals(hotelMac.key, fakes.networkKeys.canonicalize(listOf(hotelMac, sharedId), now = 2))

        val hotel = FakeNetworkIdentity().apply { gatewayMac = "10:22:33:44:55:66"; gatewayIp = "192.168.1.1"; subnet = "192.168.1.0/24" }
        val (r, repo) = runner(hotel, watchedDao, keys = fakes.networkKeys)

        assertEquals(WatchOutcome.NotWatched, r.run())
        assertTrue(repo.calls.isEmpty())
        assertEquals("gw-mac:aabbccddee00", fakes.aliases.canonicalFor(sharedId.key))
    }

    @Test
    fun `strong keys that resolve to different networks are not watched`() = runTest {
        val fakes = InventoryFakes()
        val watchedDao = FakeWatchedNetworkDao().also(::watchedHome)
        val homeMacKey = NetworkKey.gatewayMac(homeMac)!!
        val otherId = NetworkKey(Kind.GATEWAY_ID, "upnp_udn:uuid:other")
        fakes.networkKeys.canonicalize(listOf(homeMacKey), now = 1)
        fakes.networkKeys.canonicalize(listOf(otherId), now = 1)

        assertEquals(null, fakes.networkKeys.currentIdentity(listOf(homeMacKey, otherId)))
        assertEquals(null, fakes.networkKeys.currentIdentity(listOf(otherId, homeMacKey)))
    }

    private val rangeSamples = listOf("192.168.1.1", "192.168.1.127", "192.168.1.254")

    /** A sweep that records whether it ran, running [during] part-way through. */
    private class RecordingSweep(private val during: () -> Unit = {}) : SubnetScanner {
        var runs = 0
        override fun scan(subnet: String, prefixLength: Int): Flow<LanDevice> = flow {
            runs++
            during()
            emit(LanDevice(ip = "192.168.1.10"))
        }
    }

    @Test
    fun `a sweep records when it checked`() = runTest {
        val watchedDao = FakeWatchedNetworkDao().also(::watchedHome)
        val preferences = preferences()
        val (r, _) = runner(homeIdentity(), watchedDao, oneDevice(), preferences = preferences)
        val before = System.currentTimeMillis()

        assertTrue(r.run() is WatchOutcome.Swept)

        val record = preferences.watchRunRecord.first()
        assertEquals(WatchRunResult.SWEPT, record.lastResult)
        assertTrue(record.lastSweptAt!! >= before)
        assertEquals(record.lastSweptAt, record.lastAttemptAt)
    }

    @Test
    fun `a skipped run moves the attempt but not the last check`() = runTest {
        val watchedDao = FakeWatchedNetworkDao().also(::watchedHome)
        val preferences = preferences().apply { recordWatchRun(WatchRunResult.SWEPT, 1_000L) }
        val interception = FakeProbeInterceptionDetector().apply { intercepted = true }
        val (r, _) = runner(homeIdentity(), watchedDao, RecordingSweep(), interception = interception, preferences = preferences)

        assertEquals(WatchOutcome.SkippedByVpn, r.run())

        val record = preferences.watchRunRecord.first()
        assertEquals(WatchRunResult.SKIPPED_BY_VPN, record.lastResult)
        assertEquals(1_000L, record.lastSweptAt)
        assertTrue(record.lastAttemptAt!! > 1_000L)
    }

    @Test
    fun `a run away from a watched network records that, and keeps the last check`() = runTest {
        val preferences = preferences().apply { recordWatchRun(WatchRunResult.SWEPT, 1_000L) }
        val elsewhere = FakeNetworkIdentity().apply { gatewayMac = "AA:BB:CC:DD:EE:FF"; subnet = "10.0.0.0/24" }
        val (r, _) = runner(elsewhere, FakeWatchedNetworkDao(), preferences = preferences)

        assertEquals(WatchOutcome.NotWatched, r.run())

        val record = preferences.watchRunRecord.first()
        assertEquals(WatchRunResult.NOT_ON_WATCHED_NETWORK, record.lastResult)
        assertEquals(1_000L, record.lastSweptAt)
    }

    @Test
    fun `no gateway records the same as being away`() = runTest {
        val preferences = preferences()
        val (r, _) = runner(FakeNetworkIdentity().apply { gatewayMac = null }, FakeWatchedNetworkDao().also(::watchedHome), preferences = preferences)

        assertEquals(WatchOutcome.NoGateway, r.run())

        assertEquals(WatchRunResult.NOT_ON_WATCHED_NETWORK, preferences.watchRunRecord.first().lastResult)
        assertNull(preferences.watchRunRecord.first().lastSweptAt)
    }

    @Test
    fun `previously stored watch result names remain readable`() = runTest {
        val store = FakeDataStore()
        val preferences = UserPreferencesRepository(store, FakeKeyValueStore())
        val key = androidx.datastore.preferences.core.stringPreferencesKey("watch_last_result")
        mapOf(
            "SWEPT" to WatchRunResult.SWEPT,
            "SKIPPED_BY_VPN" to WatchRunResult.SKIPPED_BY_VPN,
            "NOT_ON_WATCHED_NETWORK" to WatchRunResult.NOT_ON_WATCHED_NETWORK,
            "FAILED" to WatchRunResult.FAILED,
            "COULD_NOT_VERIFY" to WatchRunResult.COULD_NOT_VERIFY,
        ).forEach { (name, result) ->
            store.edit { it[key] = name }
            assertEquals(result, preferences.watchRunRecord.first().lastResult)
        }
    }

    @Test
    fun `a stored result from a newer build reads as nothing recorded`() = runTest {
        val store = FakeDataStore()
        store.edit { it[androidx.datastore.preferences.core.stringPreferencesKey("watch_last_result")] = "SOMETHING_NEW" }
        val record = UserPreferencesRepository(store, FakeKeyValueStore()).watchRunRecord.first()
        assertNull(record.lastResult)
    }

    @Test
    fun `a watch behind a VPN that answers probes is not swept, and says so`() = runTest {
        val watchedDao = FakeWatchedNetworkDao().also(::watchedHome)
        val interception = FakeProbeInterceptionDetector().apply { intercepted = true }
        val sweep = RecordingSweep()
        val preferences = preferences()
        val (r, repo) = runner(homeIdentity(), watchedDao, sweep, interception = interception, preferences = preferences)

        assertEquals(WatchOutcome.SkippedByVpn, r.run())
        assertEquals(0, sweep.runs)
        assertTrue(repo.calls.isEmpty())
        assertEquals(rangeSamples, interception.routeCheckedHosts)
        assertTrue(preferences.watchSkippedByVpn.first())
    }

    @Test
    fun `a watch whose range a VPN carries is not swept, and says so`() = runTest {
        val watchedDao = FakeWatchedNetworkDao().also(::watchedHome)
        val interception = FakeProbeInterceptionDetector().apply { throughVpn = true }
        val sweep = RecordingSweep()
        val preferences = preferences()
        val (r, repo) = runner(homeIdentity(), watchedDao, sweep, interception = interception, preferences = preferences)

        assertEquals(WatchOutcome.SkippedByVpn, r.run())
        assertEquals(0, sweep.runs)
        assertTrue(repo.calls.isEmpty())
        assertEquals(rangeSamples, interception.routeCheckedHosts)
        assertTrue(preferences.watchSkippedByVpn.first())
    }

    @Test
    fun `a skipped run leaves an earlier skipped notice in place`() = runTest {
        val watchedDao = FakeWatchedNetworkDao().also(::watchedHome)
        val interception = FakeProbeInterceptionDetector().apply { throughVpn = true }
        val preferences = preferences().apply { setWatchSkippedByVpn(true) }
        // The far side of the VPN holds nothing, which must not count as having checked the network.
        val (r, repo) = runner(
            homeIdentity(), watchedDao, FakeSubnetScanner(), interception = interception, preferences = preferences,
        )

        assertEquals(WatchOutcome.SkippedByVpn, r.run())
        assertTrue(repo.calls.isEmpty())
        assertTrue(preferences.watchSkippedByVpn.first())
    }

    @Test
    fun `results are discarded when a VPN takes over the range during the sweep`() = runTest {
        val watchedDao = FakeWatchedNetworkDao().also(::watchedHome)
        val interception = FakeProbeInterceptionDetector()
        val sweep = RecordingSweep(during = { interception.intercepted = true })
        val preferences = preferences()
        val (r, repo) = runner(homeIdentity(), watchedDao, sweep, interception = interception, preferences = preferences)

        assertEquals(WatchOutcome.SkippedByVpn, r.run())
        assertEquals(1, sweep.runs)
        assertTrue(repo.calls.isEmpty())
        assertTrue(preferences.watchSkippedByVpn.first())
    }

    @Test
    fun `a sweep that stays off any VPN is attributed to the watched network`() = runTest {
        val watchedDao = FakeWatchedNetworkDao().also(::watchedHome)
        val (r, repo) = runner(homeIdentity(), watchedDao, oneDevice())

        assertEquals(WatchOutcome.Swept(1), r.run())
        assertEquals(7L, repo.calls.single().networkId)
        assertTrue(repo.calls.single().network.keys.isNotEmpty())
    }

    // A binding is process-wide. Taken unprompted it would move whatever else the app is doing,
    // such as a widget refresh or a speed test, out of a VPN that allows bypass.
    @Test
    fun `the background watch cannot bind the process to the LAN`() {
        val dependencies = WatchRunner::class.java.constructors.flatMap { it.parameterTypes.toList() }

        assertFalse(LanNetworkBinder::class.java in dependencies)
    }

    @Test
    fun `a successful sweep clears the skipped notice`() = runTest {
        val watchedDao = FakeWatchedNetworkDao().also(::watchedHome)
        val preferences = preferences().apply { setWatchSkippedByVpn(true) }
        val (r, _) = runner(homeIdentity(), watchedDao, oneDevice(), preferences = preferences)

        assertEquals(WatchOutcome.Swept(1), r.run())
        assertFalse(preferences.watchSkippedByVpn.first())
    }

    @Test
    fun `a run that sweeps nothing leaves the skipped notice alone`() = runTest {
        val preferences = preferences().apply { setWatchSkippedByVpn(true) }
        val (r, _) = runner(homeIdentity(), FakeWatchedNetworkDao(), preferences = preferences)

        assertEquals(WatchOutcome.NotWatched, r.run())
        assertTrue(preferences.watchSkippedByVpn.first())
    }

    // --- watching by gateway certificate (ARP unreadable) ---

    private val tlsKey = NetworkKey(Kind.GATEWAY_ID, "tls_key_sha256:" + "ab".repeat(32))
    private val otherTlsKey = NetworkKey(Kind.GATEWAY_ID, "tls_key_sha256:" + "cd".repeat(32))

    private fun macLess(probe: NetworkKey? = tlsKey, subnet: String = "192.168.1.0/24") = FakeNetworkIdentity().apply {
        gatewayMac = null
        gatewayIp = "192.168.1.1"
        this.subnet = subnet
        gatewayKey = probe
    }

    private fun gwIdRow(
        dao: FakeWatchedNetworkDao,
        key: NetworkKey = tlsKey,
        subnet: String = "192.168.1.0/24",
        enabled: Boolean = true,
    ) = dao.upsertBlocking(WatchedNetworkEntity(id = 9, displayName = "Home", identityKey = key.key, subnet = subnet, watchEnabled = enabled))

    @Test
    fun `a gw-id row matches a MAC-less sweep and the sweep is attributed to it with the gw-id in its keys`() = runTest {
        val dao = FakeWatchedNetworkDao().also { gwIdRow(it) }
        val identity = macLess()
        val (r, repo) = runner(identity, dao, oneDevice())

        assertEquals(WatchOutcome.Swept(1), r.run())
        assertEquals(1, identity.probeCalls)
        val call = repo.calls.single()
        assertEquals(9L, call.networkId)
        assertTrue(tlsKey in call.network.keys)
        assertEquals(1, call.network.keys.count { it.kind == Kind.GATEWAY_ID })
    }

    @Test
    fun `a later matching certificate on the same subnet wins`() = runTest {
        val dao = FakeWatchedNetworkDao().also {
            gwIdRow(it, key = otherTlsKey)
            it.upsertBlocking(WatchedNetworkEntity(id = 10, displayName = "Home", identityKey = tlsKey.key, subnet = "192.168.1.0/24", watchEnabled = true))
        }
        val (r, repo) = runner(macLess(), dao, oneDevice())

        assertEquals(WatchOutcome.Swept(1), r.run())
        assertEquals(10L, repo.calls.single().networkId)
    }

    @Test
    fun `a different certificate on the same subnet records failed verification and keeps the last check`() = runTest {
        val dao = FakeWatchedNetworkDao().also { gwIdRow(it) }
        val preferences = preferences().apply { recordWatchRun(WatchRunResult.SWEPT, 1_000L) }
        val sweep = RecordingSweep()
        val (r, repo) = runner(macLess(probe = otherTlsKey), dao, sweep, preferences = preferences)

        assertEquals(WatchOutcome.CouldNotVerify, r.run())
        val record = preferences.watchRunRecord.first()
        assertEquals(WatchRunResult.COULD_NOT_VERIFY, record.lastResult)
        assertEquals(1_000L, record.lastSweptAt)
        assertTrue(record.lastAttemptAt!! > 1_000L)
        assertEquals(0, sweep.runs)
        assertTrue(repo.calls.isEmpty())
    }

    @Test
    fun `l3 alone with no gw-id row is not watched and never probes`() = runTest {
        val dao = FakeWatchedNetworkDao().also(::watchedHome) // a gw-mac row only
        val identity = macLess()
        val (r, repo) = runner(identity, dao, oneDevice())

        assertEquals(WatchOutcome.CouldNotVerify, r.run())
        assertEquals(0, identity.probeCalls)
        assertTrue(repo.calls.isEmpty())
    }

    @Test
    fun `the same probe key on a different subnet is not watched`() = runTest {
        val dao = FakeWatchedNetworkDao().also { gwIdRow(it) }
        val identity = macLess(subnet = "10.0.0.0/24")
        val (r, repo) = runner(identity, dao, oneDevice())

        assertEquals(WatchOutcome.NotWatched, r.run())
        assertTrue(repo.calls.isEmpty())
    }

    @Test
    fun `a gw-id row whose recorded subnet differs is never granted by the key alone`() = runTest {
        // The probe is made (this subnet has a gw-id row too), but the matching key's row is on another subnet.
        val dao = FakeWatchedNetworkDao().also {
            gwIdRow(it, key = tlsKey, subnet = "172.16.0.0/24")
            it.upsertBlocking(WatchedNetworkEntity(id = 10, displayName = "x", identityKey = otherTlsKey.key, subnet = "192.168.1.0/24", watchEnabled = true))
        }
        val (r, repo) = runner(macLess(), dao, oneDevice())

        assertEquals(WatchOutcome.CouldNotVerify, r.run())
        assertTrue(repo.calls.isEmpty())
    }

    @Test
    fun `a disabled gw-id row is not watched and does not probe`() = runTest {
        val dao = FakeWatchedNetworkDao().also { gwIdRow(it, enabled = false) }
        val identity = macLess()
        val (r, repo) = runner(identity, dao, oneDevice())

        assertEquals(WatchOutcome.NotWatched, r.run())
        assertEquals(0, identity.probeCalls)
        assertTrue(repo.calls.isEmpty())
    }

    @Test
    fun `no enabled rows means no probe and no sweep`() = runTest {
        val identity = macLess()
        val sweep = RecordingSweep()
        val (r, repo) = runner(identity, FakeWatchedNetworkDao(), sweep)

        assertEquals(WatchOutcome.NotWatched, r.run())
        assertEquals(0, identity.probeCalls)
        assertEquals(0, sweep.runs)
        assertTrue(repo.calls.isEmpty())
    }

    @Test
    fun `a readable MAC never probes and a legacy gw-mac row still matches`() = runTest {
        val dao = FakeWatchedNetworkDao().also(::watchedHome)
        val identity = homeIdentity().apply { gatewayKey = tlsKey }
        val (r, repo) = runner(identity, dao, oneDevice())

        assertEquals(WatchOutcome.Swept(1), r.run())
        assertEquals(0, identity.probeCalls)
        assertEquals(7L, repo.calls.single().networkId)
    }

    @Test
    fun `a missing certificate proof reports failed verification without scanning`() = runTest {
        val dao = FakeWatchedNetworkDao().also { gwIdRow(it) }
        val identity = macLess(probe = null)
        val (r, repo) = runner(identity, dao, oneDevice())

        assertEquals(WatchOutcome.CouldNotVerify, r.run())
        assertEquals(1, identity.probeCalls)
        assertTrue(repo.calls.isEmpty())
    }

    @Test
    fun `a VPN carrying the range skips the sweep before any probe is made`() = runTest {
        val dao = FakeWatchedNetworkDao().also { gwIdRow(it) }
        val identity = macLess()
        val sweep = RecordingSweep()
        val interception = FakeProbeInterceptionDetector().apply { throughVpn = true }
        val (r, repo) = runner(identity, dao, sweep, interception = interception)

        assertEquals(WatchOutcome.SkippedByVpn, r.run())
        assertEquals(0, identity.probeCalls)
        assertEquals(0, sweep.runs)
        assertTrue(repo.calls.isEmpty())
    }

    @Test
    fun `a VPN that takes over during a gw-id sweep still discards the results, with one probe`() = runTest {
        val dao = FakeWatchedNetworkDao().also { gwIdRow(it) }
        val identity = macLess()
        val interception = FakeProbeInterceptionDetector()
        val sweep = RecordingSweep(during = { interception.intercepted = true })
        val (r, repo) = runner(identity, dao, sweep, interception = interception)

        assertEquals(WatchOutcome.SkippedByVpn, r.run())
        assertEquals(1, identity.probeCalls)
        assertTrue(repo.calls.isEmpty())
    }

    @Test
    fun `two watched gw-id rows still cost one probe per sweep`() = runTest {
        val dao = FakeWatchedNetworkDao().also {
            gwIdRow(it)
            it.upsertBlocking(WatchedNetworkEntity(id = 10, displayName = "b", identityKey = otherTlsKey.key, subnet = "192.168.1.0/24", watchEnabled = true))
        }
        val identity = macLess()
        val (r, _) = runner(identity, dao, oneDevice())

        r.run()
        assertEquals(1, identity.probeCalls)
    }

    // End to end with the real inventory: the first sweep of a watched network is a silent baseline.
    private fun realRunner(
        fakes: InventoryFakes,
        notifier: RecordingNewDeviceNotifier,
        scanner: FakeSubnetScanner,
        watchedDao: FakeWatchedNetworkDao,
        access: FakeLocalNetworkAccess = FakeLocalNetworkAccess(),
    ): WatchRunner {
        val oui = FakeOuiLookup()
        return WatchRunner(
            homeIdentity(),
            watchedDao,
            DeviceDiscoveryPipelineImpl(
                scanner, FakeLanMdnsScanner(), FakeSsdpScanner(), FakeNetBiosProber(), FakeArpTableReader(), DeviceFingerprinterImpl(oui), oui,
            ),
            fakes.repository(notifier, autoMerge = false),
            fakes.networkKeys,
            FakeProbeInterceptionDetector(),
            preferences(),
            access,
        )
    }

    @Test
    fun `the first sweep is a silent baseline and a later new device alerts once`() = runTest {
        val fakes = InventoryFakes()
        val notifier = RecordingNewDeviceNotifier()
        val scanner = FakeSubnetScanner().apply {
            devices = listOf(LanDevice(ip = "192.168.1.10"), LanDevice(ip = "192.168.1.11"))
        }
        val r = realRunner(fakes, notifier, scanner, FakeWatchedNetworkDao().also(::watchedHome))

        assertEquals(WatchOutcome.Swept(2), r.run())
        assertEquals(2, fakes.known.allDevices.size)
        assertTrue(notifier.batches.isEmpty())
        assertTrue(fakes.known.observeAlerts().first().isEmpty())

        scanner.devices = scanner.devices + LanDevice(ip = "192.168.1.12")
        assertEquals(WatchOutcome.Swept(3), r.run())
        assertEquals(listOf(listOf("192.168.1.12")), notifier.batches.map { b -> b.map { it.ip } })
        assertEquals(1, fakes.known.observeAlerts().first().size)
    }

    @Test
    fun `a sweep that answers nothing does not use up the baseline`() = runTest {
        val fakes = InventoryFakes()
        val notifier = RecordingNewDeviceNotifier()
        val scanner = FakeSubnetScanner()
        val r = realRunner(fakes, notifier, scanner, FakeWatchedNetworkDao().also(::watchedHome))

        assertEquals(WatchOutcome.Swept(0), r.run())
        scanner.devices = listOf(LanDevice(ip = "192.168.1.10"), LanDevice(ip = "192.168.1.11"))
        r.run()

        assertTrue(notifier.batches.isEmpty())
        assertTrue(fakes.known.observeAlerts().first().isEmpty())
    }

    @Test
    fun `removing and watching the network again under a new row id does not flood`() = runTest {
        val fakes = InventoryFakes()
        val notifier = RecordingNewDeviceNotifier()
        val scanner = oneDevice()
        val dao = FakeWatchedNetworkDao().also(::watchedHome)
        realRunner(fakes, notifier, scanner, dao).run()

        dao.delete(7)
        watchedHome(dao) // re-upserted: the fake mints a new row id
        scanner.devices = scanner.devices + LanDevice(ip = "192.168.1.11")
        realRunner(fakes, notifier, scanner, dao).run()

        assertEquals(listOf(listOf("192.168.1.11")), notifier.batches.map { b -> b.map { it.ip } })
    }

    @Test
    fun `a blocked local network is recorded as such and probes nothing`() = runTest {
        val preferences = preferences().apply { recordWatchRun(WatchRunResult.SWEPT, 1_000L) }
        val sweep = RecordingSweep()
        val (r, repo) = runner(
            homeIdentity(), FakeWatchedNetworkDao().also(::watchedHome), sweep,
            preferences = preferences, access = FakeLocalNetworkAccess(denied = true),
        )

        assertEquals(WatchOutcome.LocalNetworkBlocked, r.run())

        assertEquals(0, sweep.runs)
        assertTrue(repo.calls.isEmpty())
        val record = preferences.watchRunRecord.first()
        assertEquals(WatchRunResult.LOCAL_NETWORK_BLOCKED, record.lastResult)
        assertEquals(1_000L, record.lastSweptAt)
        assertTrue(record.lastAttemptAt!! > 1_000L)
    }

    @Test
    fun `a blocked run does not blame the router it could not reach`() = runTest {
        val identity = FakeNetworkIdentity().apply { gatewayMac = null; gatewayIp = "192.168.1.1"; subnet = "192.168.1.0/24" }
        val (r, _) = runner(identity, FakeWatchedNetworkDao().also(::watchedHome), access = FakeLocalNetworkAccess(denied = true))

        assertEquals(WatchOutcome.LocalNetworkBlocked, r.run())
        assertEquals(0, identity.probeCalls)
    }

    @Test
    fun `a sweep that loses access part-way records no devices`() = runTest {
        val access = FakeLocalNetworkAccess()
        val sweep = RecordingSweep(during = { access.denied = true })
        val (r, repo) = runner(homeIdentity(), FakeWatchedNetworkDao().also(::watchedHome), sweep, access = access)

        assertEquals(WatchOutcome.LocalNetworkBlocked, r.run())
        assertEquals(1, sweep.runs)
        assertTrue(repo.calls.isEmpty())
    }

    @Test
    fun `a blocked run changes no inventory or alerts, and the next allowed run checks again`() = runTest {
        val fakes = InventoryFakes()
        val notifier = RecordingNewDeviceNotifier()
        val access = FakeLocalNetworkAccess()
        val scanner = oneDevice()
        val r = realRunner(fakes, notifier, scanner, FakeWatchedNetworkDao().also(::watchedHome), access)
        r.run()
        val before = fakes.known.getAllDevices().first()

        access.denied = true
        scanner.devices = listOf(LanDevice(ip = "192.168.1.99"))
        r.run()

        assertEquals(before, fakes.known.getAllDevices().first())
        assertTrue(fakes.known.observeAlerts().first().isEmpty())
        assertTrue(notifier.batches.isEmpty())

        access.denied = false
        assertEquals(WatchOutcome.Swept(1), r.run())
        assertEquals(listOf(listOf("192.168.1.99")), notifier.batches.map { b -> b.map { it.ip } })
    }
}
