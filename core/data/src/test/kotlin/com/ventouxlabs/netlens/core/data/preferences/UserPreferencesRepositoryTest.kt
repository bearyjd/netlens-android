package com.ventouxlabs.netlens.core.data.preferences

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import com.ventouxlabs.netlens.core.data.secure.KeyValueStore
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class UserPreferencesRepositoryTest {

    private val testScope = TestScope(UnconfinedTestDispatcher())
    private lateinit var repository: UserPreferencesRepository

    @AfterEach
    fun tearDown() {
        testScope.cancel()
    }

    @BeforeEach
    fun setUp() {
        val dataStore = PreferenceDataStoreFactory.create(
            scope = testScope.backgroundScope,
            produceFile = { File(requireNotNull(sharedTempDir), "test_prefs_${nextDataStoreIndex++}.preferences_pb") },
        )
        val fakeKeyValueStore = object : KeyValueStore {
            private val map = mutableMapOf<String, String>()
            override fun getString(key: String): String? = map[key]?.takeIf { it.isNotBlank() }
            override fun putString(key: String, value: String?) {
                if (value.isNullOrBlank()) map.remove(key) else map[key] = value
            }
        }
        repository = UserPreferencesRepository(dataStore, fakeKeyValueStore)
    }

    @Test
    fun `theme mode defaults to system`() = testScope.runTest {
        assertEquals(UserPreferencesRepository.THEME_MODE_SYSTEM, repository.themeMode.first())
    }

    @Test
    fun `setThemeMode round-trips light and dark`() = testScope.runTest {
        repository.setThemeMode(UserPreferencesRepository.THEME_MODE_DARK)
        assertEquals(UserPreferencesRepository.THEME_MODE_DARK, repository.themeMode.first())

        repository.setThemeMode(UserPreferencesRepository.THEME_MODE_LIGHT)
        assertEquals(UserPreferencesRepository.THEME_MODE_LIGHT, repository.themeMode.first())
    }

    @Test
    fun `setThemeMode rejects unknown values`() = testScope.runTest {
        org.junit.jupiter.api.assertThrows<IllegalArgumentException> {
            repository.setThemeMode("sepia")
        }
        assertEquals(UserPreferencesRepository.THEME_MODE_SYSTEM, repository.themeMode.first())
    }

    @Test
    fun `default favorites are ping, lanscan, dns`() = testScope.runTest {
        val favorites = repository.favoriteToolRoutes.first()
        assertEquals(UserPreferencesRepository.DEFAULT_FAVORITES, favorites)
    }

    @Test
    fun `default recents are empty`() = testScope.runTest {
        val recents = repository.recentToolRoutes.first()
        assertTrue(recents.isEmpty())
    }

    @Test
    fun `setFavorites replaces all favorites`() = testScope.runTest {
        val newFavorites = setOf("whois", "tls")
        repository.setFavorites(newFavorites)
        val favorites = repository.favoriteToolRoutes.first()
        assertEquals(newFavorites, favorites)
    }

    @Test
    fun `toggleFavorite adds when absent`() = testScope.runTest {
        repository.toggleFavorite("whois")
        val favorites = repository.favoriteToolRoutes.first()
        assertTrue("whois" in favorites)
        assertTrue("ping" in favorites)
    }

    @Test
    fun `toggleFavorite removes when present`() = testScope.runTest {
        repository.toggleFavorite("ping")
        val favorites = repository.favoriteToolRoutes.first()
        assertFalse("ping" in favorites)
        assertTrue("lanscan" in favorites)
    }

    @Test
    fun `recordToolUsage adds to recents`() = testScope.runTest {
        repository.recordToolUsage("ping")
        val recents = repository.recentToolRoutes.first()
        assertEquals(listOf("ping"), recents)
    }

    @Test
    fun `recordToolUsage moves duplicate to front`() = testScope.runTest {
        repository.recordToolUsage("ping")
        repository.recordToolUsage("dns")
        repository.recordToolUsage("ping")
        val recents = repository.recentToolRoutes.first()
        assertEquals(listOf("ping", "dns"), recents)
    }

    @Test
    fun `recordToolUsage evicts oldest when exceeding max`() = testScope.runTest {
        repository.recordToolUsage("a")
        repository.recordToolUsage("b")
        repository.recordToolUsage("c")
        repository.recordToolUsage("d")
        repository.recordToolUsage("e")
        repository.recordToolUsage("f")
        val recents = repository.recentToolRoutes.first()
        assertEquals(5, recents.size)
        assertEquals("f", recents.first())
        assertFalse("a" in recents)
    }

    @Test
    fun `watch cadence round-trips and defaults to 60`() = testScope.runTest {
        assertEquals(60, repository.watchCadenceMinutes.first())
        repository.setWatchCadenceMinutes(30)
        assertEquals(30, repository.watchCadenceMinutes.first())
    }

    @Test
    fun `auto merge devices defaults to on and round-trips`() = testScope.runTest {
        assertEquals(UserPreferencesRepository.DEFAULT_AUTO_MERGE_DEVICES, repository.autoMergeDevices.first())
        assertTrue(repository.autoMergeDevices.first())
        repository.setAutoMergeDevices(false)
        assertFalse(repository.autoMergeDevices.first())
        repository.setAutoMergeDevices(true)
        assertTrue(repository.autoMergeDevices.first())
    }

    @Test
    fun `an unreadable data store reads as the default instead of throwing`() = testScope.runTest {
        val broken = object : androidx.datastore.core.DataStore<androidx.datastore.preferences.core.Preferences> {
            override val data = kotlinx.coroutines.flow.flow<androidx.datastore.preferences.core.Preferences> {
                throw java.io.IOException("corrupt")
            }
            override suspend fun updateData(
                transform: suspend (androidx.datastore.preferences.core.Preferences) -> androidx.datastore.preferences.core.Preferences,
            ) = throw java.io.IOException("corrupt")
        }
        val repo = UserPreferencesRepository(broken, object : KeyValueStore {
            override fun getString(key: String): String? = null
            override fun putString(key: String, value: String?) = Unit
        })

        assertEquals(UserPreferencesRepository.DEFAULT_AUTO_MERGE_DEVICES, repo.autoMergeDevices.first())
    }

    @Test
    fun `watch master toggle round-trips and defaults to false`() = testScope.runTest {
        assertEquals(false, repository.watchMasterEnabled.first())
        repository.setWatchMasterEnabled(true)
        assertEquals(true, repository.watchMasterEnabled.first())
    }

    @Test
    fun `dns resolver override defaults to blank and round-trips`() = testScope.runTest {
        assertEquals("", repository.dnsResolverOverride.first())
        repository.setDnsResolverOverride(" 1.1.1.1 ")
        assertEquals("1.1.1.1", repository.dnsResolverOverride.first())
        repository.setDnsResolverOverride("2606:4700:4700::1111")
        assertEquals("2606:4700:4700::1111", repository.dnsResolverOverride.first())
        repository.setDnsResolverOverride("")
        assertEquals("", repository.dnsResolverOverride.first())
    }

    @Test
    fun `dns resolver override rejects non-address values`() = testScope.runTest {
        assertThrows(IllegalArgumentException::class.java) {
            kotlinx.coroutines.runBlocking { repository.setDnsResolverOverride("dns.example.com") }
        }
        assertThrows(IllegalArgumentException::class.java) {
            kotlinx.coroutines.runBlocking { repository.setDnsResolverOverride("999.1.1.1") }
        }
        assertEquals("", repository.dnsResolverOverride.first())
    }

    @Test
    fun `dns resolver override takes an https address and nothing looser`() = testScope.runTest {
        listOf(
            "https://dns.example/dns-query",
            "HTTPS://dns.example:8443/abc123",
            "https://192.168.1.2/dns-query",
            "https://[2001:db8::53]/dns-query",
        ).forEach { ok ->
            repository.setDnsResolverOverride(" $ok ")
            assertEquals(ok, repository.dnsResolverOverride.first())
        }
        repository.setDnsResolverOverride("")
        listOf(
            "http://dns.example/dns-query",
            "https://",
            "https:///dns-query",
            "https:dns.example",
            "https://user:secret@dns.example/dns-query",
            "https://dns.example/dns-query#x",
            "https://dns.example:0/dns-query",
            "https://dns.example:70000/dns-query",
            "https://dns.example/dns query",
            "https://dns.example/\nHost: other",
            "https://dns.example/" + "a".repeat(2_048),
        ).forEach { bad ->
            assertThrows(IllegalArgumentException::class.java, { kotlinx.coroutines.runBlocking { repository.setDnsResolverOverride(bad) } }, bad)
        }
        assertEquals("", repository.dnsResolverOverride.first())
    }

    @Test
    fun `dns resolver override takes a tls server and nothing looser`() = testScope.runTest {
        listOf("tls://dns.example", "TLS://dns.example:8853", "tls://192.168.1.2", "tls://[2001:db8::53]:853").forEach { ok ->
            repository.setDnsResolverOverride(" $ok ")
            assertEquals(ok, repository.dnsResolverOverride.first())
        }
        repository.setDnsResolverOverride("")
        listOf(
            "tls://",
            "tls:dns.example",
            "tls://user:secret@dns.example",
            "tls://dns.example/dns-query",
            "tls://dns.example?x=1",
            "tls://dns.example#x",
            "tls://dns.example:0",
            "tls://dns.example:70000",
            "tls://dns example",
            "ssl://dns.example",
        ).forEach { bad ->
            assertThrows(IllegalArgumentException::class.java, { kotlinx.coroutines.runBlocking { repository.setDnsResolverOverride(bad) } }, bad)
        }
        assertEquals("", repository.dnsResolverOverride.first())
    }

    @Test
    fun `dns resolver override takes a quic server by name only`() = testScope.runTest {
        listOf("quic://dns.example", "QUIC://1dns.example:8853").forEach { ok ->
            repository.setDnsResolverOverride(ok)
            assertEquals(ok, repository.dnsResolverOverride.first())
        }
        repository.setDnsResolverOverride("")
        listOf(
            "quic://",
            "quic://192.168.1.2",
            "quic://[2001:db8::53]",
            "quic://user:secret@dns.example",
            "quic://dns.example/",
            "quic://dns.example?x=1",
            "quic://dns.example#x",
            "quic://dns.example:70000",
        ).forEach { bad ->
            assertThrows(IllegalArgumentException::class.java, { kotlinx.coroutines.runBlocking { repository.setDnsResolverOverride(bad) } }, bad)
        }
        assertEquals("", repository.dnsResolverOverride.first())
    }

    @Test
    fun `dns resolver override rejects malformed ipv6 and unicode digits`() = testScope.runTest {
        listOf(":::", "::::", "abc:", "1:2", "1::2::3", "12345::1", "1:2:3:4:5:6:7:8:9", "\u0661.\u0662.\u0663.\u0664").forEach { bad ->
            assertThrows(IllegalArgumentException::class.java, { kotlinx.coroutines.runBlocking { repository.setDnsResolverOverride(bad) } }, bad)
        }
        listOf("::", "::1", "fe80::1", "1:2:3:4:5:6:7:8", "::ffff:1.2.3.4").forEach { ok ->
            repository.setDnsResolverOverride(ok)
            assertEquals(ok, repository.dnsResolverOverride.first())
        }
    }

    @Test
    fun `a skipped background watch is remembered until cleared`() = testScope.runTest {
        assertFalse(repository.watchSkippedByVpn.first())

        repository.setWatchSkippedByVpn(true)
        assertTrue(repository.watchSkippedByVpn.first())

        repository.setWatchSkippedByVpn(false)
        assertFalse(repository.watchSkippedByVpn.first())
    }

    companion object {
        // DataStore cleanup can outlive an individual test scope; keep the parent directory
        // available for the whole class while each test still receives its own store file.
        @JvmField
        @TempDir
        var sharedTempDir: File? = null
        private var nextDataStoreIndex = 0
    }
}
