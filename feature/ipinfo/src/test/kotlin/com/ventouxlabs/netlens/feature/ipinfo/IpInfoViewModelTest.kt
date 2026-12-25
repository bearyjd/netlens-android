package com.ventouxlabs.netlens.feature.ipinfo

import app.cash.turbine.test
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import com.ventouxlabs.netlens.core.data.testing.FakeDataStore
import com.ventouxlabs.netlens.core.data.testing.FakeKeyValueStore
import com.ventouxlabs.netlens.core.data.dao.IpInfoHistoryDao
import com.ventouxlabs.netlens.core.data.model.IpInfoHistoryEntry
import com.ventouxlabs.netlens.core.data.preferences.UserPreferencesRepository
import com.ventouxlabs.netlens.feature.ipinfo.data.FakeIpInfoRepository
import com.ventouxlabs.netlens.feature.ipinfo.data.ReputationClient
import com.ventouxlabs.netlens.feature.ipinfo.model.IpInfoResponse
import com.ventouxlabs.netlens.feature.ipinfo.model.IpInfoUiState
import com.ventouxlabs.netlens.feature.ipinfo.model.Ipv6Status
import kotlinx.coroutines.CompletableDeferred

@OptIn(ExperimentalCoroutinesApi::class)
class IpInfoViewModelTest {

    private lateinit var fakeRepository: FakeIpInfoRepository
    private lateinit var viewModel: IpInfoViewModel
    private lateinit var fakeDataStore: FakeDataStore
    private lateinit var userPreferencesRepository: UserPreferencesRepository

    // Never invoked by these tests: fetchReputation() returns early while the
    // AbuseIPDB API key is blank, so the MockEngine handler is never reached.
    private val reputationClient = ReputationClient(HttpClient(MockEngine { respond("") }))

    private val fakeIpInfoHistoryDao = object : IpInfoHistoryDao {
        override fun getRecent(limit: Int): Flow<List<IpInfoHistoryEntry>> = flowOf(emptyList())
        override fun search(query: String, limit: Int): Flow<List<IpInfoHistoryEntry>> = flowOf(emptyList())
        override suspend fun getById(id: Long): IpInfoHistoryEntry? = null
        override suspend fun insert(entry: IpInfoHistoryEntry) {}
        override suspend fun deleteById(id: Long) {}
        override suspend fun deleteOlderThan(before: Long) {}
        override suspend fun deleteAll() {}
    }

    private val testIpData = IpInfoResponse(
        ip = "203.0.113.1",
        hostname = "example.com",
        city = "San Francisco",
        region = "California",
        country = "US",
        loc = "37.7749,-122.4194",
        org = "AS13335 Cloudflare, Inc.",
        postal = "94107",
        timezone = "America/Los_Angeles",
    )

    private fun loaded(data: IpInfoResponse) = IpInfoUiState.Success(data, Ipv6Status.NotFound)

    private val testIpv6Data = testIpData.copy(ip = "2001:db8::7", hostname = "six.example.com")

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        fakeRepository = FakeIpInfoRepository()
        fakeDataStore = FakeDataStore()
        userPreferencesRepository = UserPreferencesRepository(fakeDataStore, FakeKeyValueStore())
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `text from the lookup service is flattened on screen and in shared text`() = runTest {
        fakeRepository.result = Result.success(
            testIpData.copy(
                hostname = "host\u202E.example",
                city = "City\nOrg: forged",
                org = "AS1 Evil\u2066 ISP",
            ),
        )
        viewModel = IpInfoViewModel(fakeRepository, reputationClient, fakeIpInfoHistoryDao, userPreferencesRepository)

        viewModel.grantConsent()

        val data = (viewModel.uiState.value as IpInfoUiState.Success).data
        assertEquals("host.example", data.hostname)
        assertEquals("City Org: forged", data.city)
        assertEquals("Evil ISP", data.orgName)
        assertEquals(1, viewModel.buildExportText().lines().count { it.startsWith("Org:") })
    }

    @Test
    fun `a parse error that quotes the response is flattened`() = runTest {
        fakeRepository.result = Result.failure(IllegalStateException("JSON input: {\u202E\n}"))
        viewModel = IpInfoViewModel(fakeRepository, reputationClient, fakeIpInfoHistoryDao, userPreferencesRepository)

        viewModel.grantConsent()

        assertEquals(IpInfoUiState.Error("JSON input: { }"), viewModel.uiState.value)
    }

    @Test
    fun `init shows ConsentRequired when consent not granted`() = runTest {
        // consent not granted (default false)
        viewModel = IpInfoViewModel(fakeRepository, reputationClient, fakeIpInfoHistoryDao, userPreferencesRepository)

        viewModel.uiState.test {
            assertEquals(IpInfoUiState.ConsentRequired, awaitItem())
        }
    }

    @Test
    fun `grantConsent transitions from ConsentRequired to Success`() = runTest {
        fakeRepository.result = Result.success(testIpData)
        viewModel = IpInfoViewModel(fakeRepository, reputationClient, fakeIpInfoHistoryDao, userPreferencesRepository)

        viewModel.uiState.test {
            assertEquals(IpInfoUiState.ConsentRequired, awaitItem())
            viewModel.grantConsent()
            assertEquals(loaded(testIpData), expectMostRecentItem())
        }
    }

    @Test
    fun `init auto-loads data and shows Success when consent already granted`() = runTest {
        userPreferencesRepository.setIpInfoConsent(true)
        fakeRepository.result = Result.success(testIpData)
        viewModel = IpInfoViewModel(fakeRepository, reputationClient, fakeIpInfoHistoryDao, userPreferencesRepository)

        viewModel.uiState.test {
            assertEquals(loaded(testIpData), expectMostRecentItem())
        }
    }

    @Test
    fun `init shows Loading while fetching when consent granted`() = runTest {
        userPreferencesRepository.setIpInfoConsent(true)
        fakeRepository.result = Result.success(testIpData)
        fakeRepository.enableSuspend()
        viewModel = IpInfoViewModel(fakeRepository, reputationClient, fakeIpInfoHistoryDao, userPreferencesRepository)

        viewModel.uiState.test {
            assertEquals(IpInfoUiState.Loading, awaitItem())
            fakeRepository.resume()
            assertEquals(loaded(testIpData), expectMostRecentItem())
        }
    }

    @Test
    fun `init auto-loads data and shows Error on failure when consent granted`() = runTest {
        userPreferencesRepository.setIpInfoConsent(true)
        fakeRepository.result = Result.failure(RuntimeException("Network error"))
        viewModel = IpInfoViewModel(fakeRepository, reputationClient, fakeIpInfoHistoryDao, userPreferencesRepository)

        viewModel.uiState.test {
            assertEquals(IpInfoUiState.Error("Network error"), awaitItem())
        }
    }

    @Test
    fun `refresh with success shows Success state`() = runTest {
        userPreferencesRepository.setIpInfoConsent(true)
        fakeRepository.result = Result.success(testIpData)
        viewModel = IpInfoViewModel(fakeRepository, reputationClient, fakeIpInfoHistoryDao, userPreferencesRepository)

        val updatedData = testIpData.copy(ip = "198.51.100.1", city = "New York")
        fakeRepository.result = Result.success(updatedData)

        viewModel.uiState.test {
            awaitItem() // current state from init
            viewModel.refresh()
            assertEquals(loaded(updatedData), expectMostRecentItem())
        }
    }

    @Test
    fun `refresh with failure shows Error state`() = runTest {
        userPreferencesRepository.setIpInfoConsent(true)
        fakeRepository.result = Result.success(testIpData)
        viewModel = IpInfoViewModel(fakeRepository, reputationClient, fakeIpInfoHistoryDao, userPreferencesRepository)

        fakeRepository.result = Result.failure(RuntimeException("Timeout"))

        viewModel.uiState.test {
            awaitItem() // current Success state from init
            viewModel.refresh()
            assertEquals(IpInfoUiState.Error("Timeout"), expectMostRecentItem())
        }
    }

    @Test
    fun `refresh with failure and null message shows default error`() = runTest {
        userPreferencesRepository.setIpInfoConsent(true)
        fakeRepository.result = Result.success(testIpData)
        viewModel = IpInfoViewModel(fakeRepository, reputationClient, fakeIpInfoHistoryDao, userPreferencesRepository)

        fakeRepository.result = Result.failure(RuntimeException())

        viewModel.uiState.test {
            awaitItem() // current Success state from init
            viewModel.refresh()
            assertEquals(IpInfoUiState.Error("Unknown error"), expectMostRecentItem())
        }
    }

    @Test
    fun `refresh after error recovers to Success`() = runTest {
        userPreferencesRepository.setIpInfoConsent(true)
        fakeRepository.result = Result.failure(RuntimeException("fail"))
        viewModel = IpInfoViewModel(fakeRepository, reputationClient, fakeIpInfoHistoryDao, userPreferencesRepository)

        fakeRepository.result = Result.success(testIpData)

        viewModel.uiState.test {
            awaitItem() // current Error state from init
            viewModel.refresh()
            assertEquals(loaded(testIpData), expectMostRecentItem())
        }
    }

    private fun consentedViewModel(): IpInfoViewModel =
        IpInfoViewModel(fakeRepository, reputationClient, fakeIpInfoHistoryDao, userPreferencesRepository)
            .also { it.grantConsent() }

    @Test
    fun `the IPv4 result does not wait for a slow IPv6 lookup`() = runTest {
        val gate = CompletableDeferred<Unit>()
        fakeRepository.ipv6Gate = gate
        fakeRepository.result = Result.success(testIpData)
        fakeRepository.ipv6Result = Result.success(testIpv6Data)

        viewModel = consentedViewModel()

        assertEquals(IpInfoUiState.Success(testIpData, Ipv6Status.Checking), viewModel.uiState.value)
        gate.complete(Unit)
        assertEquals(IpInfoUiState.Success(testIpData, Ipv6Status.Found("2001:db8::7")), viewModel.uiState.value)
        assertEquals(1, viewModel.buildExportText().lines().count { it == "IPv6: 2001:db8::7" })
    }

    @Test
    fun `the IPv6 result is shown when only IPv6 works`() = runTest {
        fakeRepository.result = Result.failure(RuntimeException("no IPv4"))
        fakeRepository.ipv6Result = Result.success(testIpv6Data)

        viewModel = consentedViewModel()

        assertEquals(IpInfoUiState.Success(testIpv6Data, ipv6 = null), viewModel.uiState.value)
    }

    @Test
    fun `an answer from an earlier refresh does not reach the next result`() = runTest {
        val gate = CompletableDeferred<Unit>()
        fakeRepository.ipv6Gate = gate
        fakeRepository.result = Result.success(testIpData)
        fakeRepository.ipv6Result = Result.success(testIpv6Data)
        viewModel = consentedViewModel()

        fakeRepository.ipv6Gate = null
        fakeRepository.ipv6Result = Result.failure(RuntimeException("no IPv6 here"))
        viewModel.refresh()
        fakeRepository.ipv6Result = Result.success(testIpv6Data)
        gate.complete(Unit)

        assertEquals(loaded(testIpData), viewModel.uiState.value)
    }
}
