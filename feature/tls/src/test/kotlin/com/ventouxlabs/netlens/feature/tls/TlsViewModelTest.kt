package com.ventouxlabs.netlens.feature.tls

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
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import com.ventouxlabs.netlens.core.network.testing.FakeLocalNetworkAccess
import com.ventouxlabs.netlens.core.network.testing.testLocalTargetAccess
import com.ventouxlabs.netlens.core.data.dao.TlsHistoryDao
import com.ventouxlabs.netlens.core.data.model.TlsHistoryEntry
import com.ventouxlabs.netlens.feature.tls.engine.FakeTlsInspector
import com.ventouxlabs.netlens.feature.tls.model.TlsCertInfo
import com.ventouxlabs.netlens.feature.tls.model.TlsInspectResult
import com.ventouxlabs.netlens.feature.tls.model.TlsUiState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

@OptIn(ExperimentalCoroutinesApi::class)
class TlsViewModelTest {

    private lateinit var fakeInspector: FakeTlsInspector
    private lateinit var viewModel: TlsViewModel
    private val localAccess = FakeLocalNetworkAccess()
    private val localTargets = testLocalTargetAccess(localAccess, names = mapOf("nas.home" to "192.168.1.20"))

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        fakeInspector = FakeTlsInspector()
        viewModel = TlsViewModel(fakeInspector, FakeTlsHistoryDao(), localTargets)
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `a result is cleared for a saved target only when no inspection is running`() = runTest {
        fakeInspector.result = TlsInspectResult("example.com", 8443, "TLSv1.3", "cipher", emptyList(), namesHost = true)
        fakeInspector.enableSuspend()
        viewModel.inspect("example.com", 8443)

        assertFalse(viewModel.clearResult())
        assertEquals(TlsUiState.Loading, viewModel.uiState.value)

        fakeInspector.resume()
        assertTrue(viewModel.clearResult())
        assertEquals(TlsUiState.Idle, viewModel.uiState.value)
    }

    @Test
    fun `reset drops a running inspection so its result cannot land under a new address`() = runTest {
        fakeInspector.result = TlsInspectResult("example.com", 443, "TLSv1.3", "cipher", emptyList(), namesHost = true)
        fakeInspector.enableSuspend()
        viewModel.inspect("example.com")

        viewModel.reset()
        fakeInspector.resume()

        assertEquals(TlsUiState.Idle, viewModel.uiState.value)
    }

    @Test
    fun `initial state is Idle`() = runTest {
        viewModel.uiState.test {
            assertEquals(TlsUiState.Idle, awaitItem())
        }
    }

    @Test
    fun `inspect success transitions to Success`() = runTest {
        val cert = TlsCertInfo(
            subjectCN = "example.com",
            issuerCN = "Let's Encrypt",
            serialNumber = "ABC123",
            notBefore = "2025-01-01",
            notAfter = "2026-01-01",
            signatureAlgorithm = "SHA256withRSA",
            isExpired = false,
            daysUntilExpiry = 365,
        )
        val expectedResult = TlsInspectResult(
            host = "example.com",
            port = 443,
            protocol = "TLSv1.3",
            cipherSuite = "TLS_AES_256_GCM_SHA384",
            certificates = listOf(cert), namesHost = true
        )
        fakeInspector.result = expectedResult

        viewModel.uiState.test {
            assertEquals(TlsUiState.Idle, awaitItem())
            viewModel.inspect("example.com")
            assertEquals(TlsUiState.Success(expectedResult), awaitItem())
        }
    }

    @Test
    fun `inspect emits Loading before Success`() = runTest {
        val expectedResult = TlsInspectResult(
            host = "example.com",
            port = 443,
            protocol = "TLSv1.3",
            cipherSuite = "TLS_AES_256_GCM_SHA384",
            certificates = emptyList(), namesHost = true
        )
        fakeInspector.result = expectedResult
        fakeInspector.enableSuspend()

        viewModel.uiState.test {
            assertEquals(TlsUiState.Idle, awaitItem())
            viewModel.inspect("example.com")
            assertEquals(TlsUiState.Loading, awaitItem())
            fakeInspector.resume()
            assertEquals(TlsUiState.Success(expectedResult), awaitItem())
        }
    }

    @Test
    fun `inspect failure transitions to Error`() = runTest {
        fakeInspector.error = RuntimeException("Connection refused")

        viewModel.uiState.test {
            assertEquals(TlsUiState.Idle, awaitItem())
            viewModel.inspect("example.com")
            assertEquals(TlsUiState.Error("Connection refused"), awaitItem())
        }
    }

    @Test
    fun `inspect failure with null message shows default error`() = runTest {
        fakeInspector.error = RuntimeException()

        viewModel.uiState.test {
            assertEquals(TlsUiState.Idle, awaitItem())
            viewModel.inspect("example.com")
            assertEquals(TlsUiState.Error("TLS inspection failed"), awaitItem())
        }
    }

    @Test
    fun `automatic inspection refuses invalid ports and hosts`() = runTest {
        assertFalse(viewModel.runTarget("a@b", 443))
        assertFalse(viewModel.runTarget("example.com", 65536))
        assertEquals(TlsUiState.Idle, viewModel.uiState.value)
    }

    @Test
    fun `inspect uses custom port`() = runTest {
        val expectedResult = TlsInspectResult(
            host = "example.com",
            port = 8443,
            protocol = "TLSv1.3",
            cipherSuite = "TLS_AES_256_GCM_SHA384",
            certificates = emptyList(), namesHost = true
        )
        fakeInspector.result = expectedResult

        viewModel.uiState.test {
            assertEquals(TlsUiState.Idle, awaitItem())
            viewModel.inspect("example.com", port = 8443)
            assertEquals(TlsUiState.Success(expectedResult), awaitItem())
        }
    }
    @Test
    fun `buildExportText formats certificate details`() = runTest {
        val cert = TlsCertInfo(
            subjectCN = "example.com",
            issuerCN = "Let's Encrypt",
            serialNumber = "ABC123",
            notBefore = "2025-01-01",
            notAfter = "2026-01-01",
            signatureAlgorithm = "SHA256withRSA",
            isExpired = false,
            daysUntilExpiry = 365,
        )
        val result = TlsInspectResult(
            host = "example.com",
            port = 443,
            protocol = "TLSv1.3",
            cipherSuite = "TLS_AES_256_GCM_SHA384",
            certificates = listOf(cert), namesHost = true
        )
        fakeInspector.result = result
        viewModel.inspect("example.com")

        val text = viewModel.buildExportText()
        assertTrue(text.contains("TLS Inspector for example.com:443:"))
        assertTrue(text.contains("Protocol: TLSv1.3"))
        assertTrue(text.contains("Cipher: TLS_AES_256_GCM_SHA384"))
        assertTrue(text.contains("--- Certificate 1 ---"))
        assertTrue(text.contains("Subject: example.com"))
        assertTrue(text.contains("Issuer: Let's Encrypt"))
        assertTrue(text.contains("Valid: 2025-01-01 to 2026-01-01"))
        assertTrue(text.contains("Algorithm: SHA256withRSA"))
    }

    @Test
    fun `a certificate for another name is warned about and not recorded as valid`() = runTest {
        val cert = TlsCertInfo("other.example", "CA", "1", "2025-01-01", "2027-01-01", "SHA256withRSA", false, 365)
        val history = FakeTlsHistoryDao()
        val model = TlsViewModel(fakeInspector, history, localTargets)
        fakeInspector.result =
            TlsInspectResult("example.com", 443, "TLSv1.3", "cipher", listOf(cert), namesHost = false)

        model.inspect("example.com")

        assertTrue(model.buildExportText().contains("Warning: the certificate is not for example.com"))
        assertFalse(history.inserted.single().isValid)
    }

    @Test
    fun `buildExportText returns empty when not Success`() = runTest {
        val text = viewModel.buildExportText()
        assertEquals("", text)
    }

    @Test
    fun `an address the inspector refuses is left to it while blocked`() = runTest {
        localAccess.denied = true
        fakeInspector.error = IllegalArgumentException("Invalid host")

        listOf("fe80::1", "ff02::1").forEach {
            viewModel.inspect(it)
            assertEquals(TlsUiState.Error("Invalid host"), viewModel.uiState.value, it)
        }
    }

    @Test
    fun `a local target is not inspected while Android blocks the local network`() = runTest {
        fakeInspector.result = TlsInspectResult("host", 443, "TLSv1.3", "cipher", emptyList(), namesHost = true)
        localAccess.denied = true

        listOf("192.168.1.1", "nas.home", "fd00::1").forEach {
            viewModel.inspect(it)
            assertEquals(TlsUiState.LocalNetworkBlocked, viewModel.uiState.value, it)
        }
        viewModel.refreshLocalNetworkAccess()
        assertEquals(TlsUiState.LocalNetworkBlocked, viewModel.uiState.value)

        viewModel.inspect("8.8.8.8")
        assertTrue(viewModel.uiState.value is TlsUiState.Success)

        viewModel.inspect("nas.home")
        localAccess.denied = false
        viewModel.refreshLocalNetworkAccess()
        assertEquals(TlsUiState.Idle, viewModel.uiState.value)
        viewModel.inspect("nas.home")
        assertTrue(viewModel.uiState.value is TlsUiState.Success)
    }
}

private class FakeTlsHistoryDao : TlsHistoryDao {
    override fun getRecent(limit: Int): Flow<List<TlsHistoryEntry>> = flowOf(emptyList())
    override fun search(query: String, limit: Int): Flow<List<TlsHistoryEntry>> = flowOf(emptyList())
    override suspend fun getById(id: Long): TlsHistoryEntry? = null
    val inserted = mutableListOf<TlsHistoryEntry>()
    override suspend fun insert(entry: TlsHistoryEntry) {
        inserted.add(entry)
    }
    override suspend fun deleteById(id: Long) {}
    override suspend fun deleteOlderThan(before: Long) {}
    override suspend fun deleteAll() {}
}
