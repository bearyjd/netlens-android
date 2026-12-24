package com.ventouxlabs.netlens.feature.tls

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import com.ventouxlabs.netlens.core.data.dao.TlsHistoryDao
import com.ventouxlabs.netlens.core.data.model.TlsHistoryEntry
import com.ventouxlabs.netlens.feature.tls.engine.TlsInspector
import com.ventouxlabs.netlens.feature.tls.engine.isValidTlsHost
import com.ventouxlabs.netlens.feature.tls.model.TlsUiState
import javax.inject.Inject
import com.ventouxlabs.netlens.core.network.DisplayText
import com.ventouxlabs.netlens.core.network.HostName
import com.ventouxlabs.netlens.core.network.LocalTargetAccess
import com.ventouxlabs.netlens.feature.tls.model.TlsInspectResult

@HiltViewModel
class TlsViewModel @Inject constructor(
    private val inspector: TlsInspector,
    private val tlsHistoryDao: TlsHistoryDao,
    private val localTargets: LocalTargetAccess,
) : ViewModel() {

    private val _uiState = MutableStateFlow<TlsUiState>(TlsUiState.Idle)
    val uiState: StateFlow<TlsUiState> = _uiState.asStateFlow()

    private var inspection: Job? = null

    fun buildExportText(): String {
        val sb = StringBuilder()
        val current = _uiState.value
        if (current is TlsUiState.Success) {
            val r = current.result
            sb.appendLine("TLS Inspector for ${HostName.toAuthority(r.host) ?: r.host}:${r.port}:")
            if (!r.namesHost) sb.appendLine("Warning: the certificate is not for ${r.host}")
            sb.appendLine("Protocol: ${r.protocol}")
            sb.appendLine("Cipher: ${r.cipherSuite}")
            r.certificates.forEachIndexed { i, cert ->
                sb.appendLine("--- Certificate ${i + 1} ---")
                sb.appendLine("Subject: ${cert.subjectCN}")
                sb.appendLine("Issuer: ${cert.issuerCN}")
                sb.appendLine("Valid: ${cert.notBefore} to ${cert.notAfter}")
                sb.appendLine("Expired: ${cert.isExpired} (${cert.daysUntilExpiry} days)")
                sb.appendLine("Algorithm: ${cert.signatureAlgorithm}")
            }
        }
        return sb.toString().trimEnd()
    }

    /** Clears the shown result so a saved target can be filled in. False while an inspection runs. */
    fun clearResult(): Boolean {
        if (_uiState.value is TlsUiState.Loading) return false
        _uiState.value = TlsUiState.Idle
        return true
    }

    /** Re-reads access once the user is back from Settings. Only a new inspection can bring the notice up. */
    fun refreshLocalNetworkAccess() {
        if (_uiState.value is TlsUiState.LocalNetworkBlocked && !localTargets.isDenied()) {
            _uiState.value = TlsUiState.Idle
        }
    }

    /** Drops the result and any running inspection, for when the address changes under the screen. */
    fun reset() {
        inspection?.cancel()
        _uiState.value = TlsUiState.Idle
    }

    fun runTarget(host: String, port: Int): Boolean {
        if (_uiState.value is TlsUiState.Loading || port !in 1..65535 ||
            !HostName.canRun(host) ||
            !isValidTlsHost(host)
        ) return false
        inspect(host, port)
        return true
    }

    fun inspect(host: String, port: Int = 443) {
        inspection?.cancel()
        inspection = viewModelScope.launch {
            _uiState.value = TlsUiState.Loading
            try {
                // A refused host is reported as such by the inspector itself.
                if (isValidTlsHost(host) && localTargets.isBlocked(host)) {
                    _uiState.value = TlsUiState.LocalNetworkBlocked
                    return@launch
                }
                val result = inspector.inspect(host, port).flattened()
                _uiState.value = TlsUiState.Success(result)
                saveToHistory(result)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // A handshake failure can quote the certificate it rejected.
                _uiState.value = TlsUiState.Error(
                    DisplayText.flatten(e.localizedMessage) ?: "TLS inspection failed",
                )
            }
        }
    }

    /** The server writes its own certificate, so its names are flattened before any use. */
    private fun TlsInspectResult.flattened() = copy(
        protocol = clean(protocol),
        cipherSuite = clean(cipherSuite),
        certificates = certificates.map { cert ->
            cert.copy(
                subjectCN = clean(cert.subjectCN),
                issuerCN = clean(cert.issuerCN),
                signatureAlgorithm = clean(cert.signatureAlgorithm),
            )
        },
    )

    private fun clean(value: String): String = DisplayText.flatten(value).orEmpty()

    private suspend fun saveToHistory(result: TlsInspectResult) {
        val cert = result.certificates.firstOrNull() ?: return
        tlsHistoryDao.insert(
            TlsHistoryEntry(
                host = result.host,
                port = result.port,
                issuer = cert.issuerCN,
                subject = cert.subjectCN,
                expiresAt = cert.notAfter,
                protocol = result.protocol,
                isValid = !cert.isExpired && result.namesHost,
            ),
        )
    }
}
