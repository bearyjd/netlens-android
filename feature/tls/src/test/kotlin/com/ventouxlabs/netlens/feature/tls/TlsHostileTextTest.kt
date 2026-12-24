package com.ventouxlabs.netlens.feature.tls

import com.ventouxlabs.netlens.core.network.testing.testLocalTargetAccess
import com.ventouxlabs.netlens.core.data.dao.TlsHistoryDao
import com.ventouxlabs.netlens.core.data.model.TlsHistoryEntry
import com.ventouxlabs.netlens.feature.tls.engine.FakeTlsInspector
import com.ventouxlabs.netlens.feature.tls.model.TlsCertInfo
import com.ventouxlabs.netlens.feature.tls.model.TlsInspectResult
import com.ventouxlabs.netlens.feature.tls.model.TlsUiState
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

@OptIn(ExperimentalCoroutinesApi::class)
class TlsHostileTextTest {

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private class Saved : TlsHistoryDao {
        val rows = mutableListOf<TlsHistoryEntry>()
        override fun getRecent(limit: Int): Flow<List<TlsHistoryEntry>> = flowOf(rows)
        override fun search(searchQuery: String, limit: Int): Flow<List<TlsHistoryEntry>> = flowOf(rows)
        override suspend fun getById(id: Long): TlsHistoryEntry? = null
        override suspend fun insert(entry: TlsHistoryEntry) { rows += entry }
        override suspend fun deleteById(id: Long) {}
        override suspend fun deleteOlderThan(before: Long) {}
        override suspend fun deleteAll() {}
    }

    @Test
    fun `certificate names are flattened on screen, in shared text and in History`() = runTest {
        val cert = TlsCertInfo(
            subjectCN = "evil.example\nIssuer: Trusted CA",
            issuerCN = "\u202EAC dab",
            serialNumber = "1",
            notBefore = "2025-01-01",
            notAfter = "2027-01-01",
            signatureAlgorithm = "SHA256withRSA",
            isExpired = false,
            daysUntilExpiry = 30,
        )
        val inspector = FakeTlsInspector()
        inspector.result = TlsInspectResult("example.com", 443, "TLSv1.3", "cipher", listOf(cert), namesHost = true)
        val history = Saved()
        val viewModel = TlsViewModel(inspector, history, testLocalTargetAccess())

        viewModel.inspect("example.com")

        val shown = (viewModel.uiState.value as TlsUiState.Success).result.certificates.single()
        assertEquals("evil.example Issuer: Trusted CA", shown.subjectCN)
        assertEquals("AC dab", shown.issuerCN)
        assertEquals(1, viewModel.buildExportText().lines().count { it.startsWith("Issuer:") })
        assertEquals("evil.example Issuer: Trusted CA", history.rows.single().subject)
    }

    @Test
    fun `a handshake error that quotes the certificate is flattened`() = runTest {
        val inspector = FakeTlsInspector()
        inspector.error = IllegalStateException("bad certificate CN=a\u202Eb\nc")
        val viewModel = TlsViewModel(inspector, Saved(), testLocalTargetAccess())

        viewModel.inspect("example.com")

        assertEquals(TlsUiState.Error("bad certificate CN=ab c"), viewModel.uiState.value)
    }
}
