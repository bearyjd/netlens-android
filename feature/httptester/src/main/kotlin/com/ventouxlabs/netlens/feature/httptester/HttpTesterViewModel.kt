package com.ventouxlabs.netlens.feature.httptester

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import com.ventouxlabs.netlens.core.data.dao.HttpTesterHistoryDao
import com.ventouxlabs.netlens.core.data.model.HttpTesterHistoryEntry
import com.ventouxlabs.netlens.feature.httptester.engine.HttpRequester
import com.ventouxlabs.netlens.feature.httptester.model.HttpRequestConfig
import com.ventouxlabs.netlens.feature.httptester.model.HttpResponseResult
import com.ventouxlabs.netlens.feature.httptester.model.HttpTesterUiState
import javax.inject.Inject
import com.ventouxlabs.netlens.core.network.DisplayText

@HiltViewModel
class HttpTesterViewModel @Inject constructor(
    private val httpRequester: HttpRequester,
    private val httpTesterHistoryDao: HttpTesterHistoryDao,
) : ViewModel() {

    private val _state = MutableStateFlow<HttpTesterUiState>(HttpTesterUiState.Idle)
    val state: StateFlow<HttpTesterUiState> = _state.asStateFlow()

    private var request: Job? = null

    fun buildExportText(): String {
        val sb = StringBuilder()
        val current = _state.value
        if (current is HttpTesterUiState.Success) {
            sb.appendLine("HTTP ${current.requestMethod} ${current.requestUrl}:")
            val r = current.response
            sb.appendLine("Status: ${r.statusCode} ${r.statusDescription}")
            sb.appendLine("Latency: ${r.latencyMs}ms")
            r.contentLength?.let { sb.appendLine("Content-Length: $it") }
            sb.appendLine("--- Headers ---")
            r.headers.forEach { (k, v) -> sb.appendLine("$k: ${v.joinToString(", ")}") }
            sb.appendLine("--- Body ---")
            sb.appendLine(r.body.take(2000))
        }
        return sb.toString().trimEnd()
    }

    /** Drops the response and stops waiting for one, for when the URL changes under the screen. */
    fun reset() {
        request?.cancel()
        _state.value = HttpTesterUiState.Idle
    }

    fun sendRequest(config: HttpRequestConfig) {
        request?.cancel()
        _state.value = HttpTesterUiState.Loading

        request = viewModelScope.launch {
            try {
                val result = httpRequester.execute(config)
                _state.value = HttpTesterUiState.Success(
                    response = result,
                    requestMethod = config.method.name,
                    requestUrl = config.url,
                )
                saveToHistory(config, result)
            } catch (e: CancellationException) {
                throw e
            } catch (e: IllegalArgumentException) {
                _state.value = HttpTesterUiState.Error(DisplayText.flatten(e.message) ?: "Invalid request")
            } catch (e: Exception) {
                // A parse failure can quote the line the server sent.
                _state.value = HttpTesterUiState.Error(
                    DisplayText.flatten(e.message) ?: "Request failed",
                )
            }
        }
    }

    private suspend fun saveToHistory(config: HttpRequestConfig, result: HttpResponseResult) {
        httpTesterHistoryDao.insert(
            HttpTesterHistoryEntry(
                url = config.url,
                method = config.method.name,
                statusCode = result.statusCode,
                durationMs = result.latencyMs,
                responseSize = result.contentLength ?: result.receivedChars.toLong(),
            ),
        )
    }
}
