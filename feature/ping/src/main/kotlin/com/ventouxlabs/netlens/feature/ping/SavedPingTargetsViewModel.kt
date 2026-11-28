package com.ventouxlabs.netlens.feature.ping

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ventouxlabs.netlens.core.data.preferences.PingTargetOptions
import com.ventouxlabs.netlens.core.data.preferences.SavedPingTarget
import com.ventouxlabs.netlens.core.data.preferences.SavedPingTargetRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.IOException
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal data class SavedPingTargetsState(
    val targets: List<SavedPingTarget>? = null,
    val readFailed: Boolean = false,
    val draft: PingTargetOptions? = null,
    val pendingSave: SavedPingTarget? = null,
    val saving: Boolean = false,
    val removing: Set<String> = emptySet(),
    val failedRemovals: Set<String> = emptySet(),
)

@HiltViewModel
class SavedPingTargetsViewModel @Inject constructor(
    private val repository: SavedPingTargetRepository,
    private val savedState: SavedStateHandle,
) : ViewModel() {
    private val _state = MutableStateFlow(
        SavedPingTargetsState().let { initial ->
            val request = restorePendingSave()
            initial.copy(draft = request?.options, pendingSave = request)
        },
    )
    internal val state = _state.asStateFlow()
    private var observer: Job? = null

    fun refresh() {
        observer?.cancel()
        _state.update { it.copy(targets = null, readFailed = false) }
        observer = viewModelScope.launch {
            repository.targets
                .catch { error ->
                    if (error !is IOException) throw error
                    _state.update { it.copy(targets = null, readFailed = true) }
                }
                .collect { targets ->
                    val ids = targets.map { it.id }.toSet()
                    _state.update {
                        it.copy(
                            targets = targets,
                            removing = it.removing intersect ids,
                            failedRemovals = it.failedRemovals intersect ids,
                        )
                    }
                }
        }
    }

    fun targetToOpen(id: String): PingTargetOptions? {
        val current = _state.value
        if (id in current.removing) return null
        return current.targets.orEmpty().firstOrNull { it.id == id }?.options
    }

    fun beginSave(options: PingTargetOptions) {
        if (_state.value.draft != null) return
        _state.update { it.copy(draft = options) }
    }

    fun dismissSave() {
        if (_state.value.saving) return
        savedState.remove<ArrayList<String>>(PENDING_SAVE)
        _state.update { it.copy(draft = null, pendingSave = null) }
    }

    fun save(name: String) {
        val current = _state.value
        val draft = current.draft ?: return
        if (current.saving || name.isBlank()) return
        val request = current.pendingSave ?: SavedPingTarget(UUID.randomUUID().toString(), name.trim(), draft)
        savedState[PENDING_SAVE] = arrayListOf(
            request.id, request.name, request.options.host, request.options.packetCount?.toString().orEmpty(),
        )
        _state.update { it.copy(pendingSave = request, saving = true) }
        viewModelScope.launch {
            try {
                repository.save(request)
                savedState.remove<ArrayList<String>>(PENDING_SAVE)
                _state.update { it.copy(draft = null, pendingSave = null, saving = false) }
            } catch (_: IOException) {
                _state.update { it.copy(saving = false) }
            }
        }
    }

    fun remove(id: String) {
        val current = _state.value
        if (id in current.removing || current.targets.orEmpty().none { it.id == id }) return
        _state.update { it.copy(removing = it.removing + id, failedRemovals = it.failedRemovals - id) }
        viewModelScope.launch {
            try {
                // Keep the row disabled until the observer receives a list without this ID.
                repository.remove(id)
            } catch (_: IOException) {
                _state.update {
                    it.copy(removing = it.removing - id, failedRemovals = it.failedRemovals + id)
                }
            }
        }
    }

    private fun restorePendingSave(): SavedPingTarget? {
        val values = savedState.get<ArrayList<String>>(PENDING_SAVE) ?: return null
        val (id, name, host, count) = values
        return SavedPingTarget(id, name, PingTargetOptions(host, count.toIntOrNull()))
    }

    private companion object {
        const val PENDING_SAVE = "pending_ping_target_save"
    }
}
