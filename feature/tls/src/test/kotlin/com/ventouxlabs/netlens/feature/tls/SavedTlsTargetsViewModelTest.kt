package com.ventouxlabs.netlens.feature.tls

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.ventouxlabs.netlens.core.network.testing.testLocalTargetAccess
import com.ventouxlabs.netlens.core.data.preferences.TlsTargetOptions
import com.ventouxlabs.netlens.core.data.dao.TlsHistoryDao
import com.ventouxlabs.netlens.core.data.model.TlsHistoryEntry
import com.ventouxlabs.netlens.feature.tls.engine.FakeTlsInspector
import com.ventouxlabs.netlens.feature.tls.model.TlsInspectResult
import com.ventouxlabs.netlens.feature.tls.model.TlsUiState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import com.ventouxlabs.netlens.core.data.preferences.SavedTlsTarget
import com.ventouxlabs.netlens.core.data.preferences.SavedTlsTargetRepository
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

@OptIn(ExperimentalCoroutinesApi::class)
class SavedTlsTargetsViewModelTest {
    @TempDir lateinit var directory: File

    @Test
    fun `the removed ID stays blocked until the list observes the deletion`() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val store = PreferenceDataStoreFactory.create(scope = backgroundScope) {
            directory.resolve("user_preferences.preferences_pb")
        }
        val repository = SavedTlsTargetRepository(store)
        val first = SavedTlsTarget("first", "Office", TlsTargetOptions("example.com", 8443))
        val second = first.copy(id = "second")
        repository.save(first)
        repository.save(second)
        val displayedPreferences = MutableStateFlow(store.data.first())
        val delayedReads = SavedTlsTargetRepository(object : DataStore<Preferences> by store {
            override val data = displayedPreferences
        })
        val viewModel = SavedTlsTargetsViewModel(delayedReads, SavedStateHandle())

        try {
            viewModel.refresh()
            testScheduler.runCurrent()
            assertEquals(first.options, viewModel.targetToOpen(first.id))

            viewModel.remove(first.id)
            assertNull(viewModel.targetToOpen(first.id))
            assertEquals(second.options, viewModel.targetToOpen(second.id))
            repository.targets.first { targets -> targets.none { it.id == first.id } }
            testScheduler.runCurrent()
            assertTrue(first in viewModel.state.value.targets.orEmpty())
            assertNull(viewModel.targetToOpen(first.id))

            displayedPreferences.value = store.data.first()
            testScheduler.runCurrent()
            assertEquals(listOf(second), viewModel.state.value.targets)
            assertTrue(viewModel.state.value.removing.isEmpty())
        } finally {
            viewModel.viewModelScope.cancel()
            Dispatchers.resetMain()
        }
    }

    @Test
    fun `a restored retry uses the submitted identity name and options`() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val store = PreferenceDataStoreFactory.create(scope = backgroundScope) {
            directory.resolve("user_preferences.preferences_pb")
        }
        val repository = SavedTlsTargetRepository(store)
        val interrupted = SavedTlsTargetRepository(object : DataStore<Preferences> by store {
            override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences {
                store.updateData(transform)
                throw IOException("Write committed before acknowledgement was lost")
            }
        })
        val savedState = SavedStateHandle()
        val original = SavedTlsTargetsViewModel(interrupted, savedState)
        val options = TlsTargetOptions("example.org", 993)
        try {
            original.beginSave(options)
            original.save("Office")
            original.save("Duplicate tap")
            val committed = repository.targets.first { it.isNotEmpty() }.single()
            testScheduler.runCurrent()
            assertEquals(committed, original.state.value.pendingSave)
            assertEquals("Office", committed.name)

            val restored = SavedTlsTargetsViewModel(repository, savedState)
            try {
                assertNotNull(restored.state.value.pendingSave)
                restored.save("Different text")
                restored.state.first { it.draft == null }
                assertEquals(listOf(committed), repository.targets.first())
            } finally {
                restored.viewModelScope.cancel()
            }
        } finally {
            original.viewModelScope.cancel()
            Dispatchers.resetMain()
        }
    }

    @Test
    fun `opening fills both fields and clears the result without inspecting`() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val store = PreferenceDataStoreFactory.create(scope = backgroundScope) {
            directory.resolve("user_preferences.preferences_pb")
        }
        val repository = SavedTlsTargetRepository(store)
        repository.save(SavedTlsTarget("first", "Mail", TlsTargetOptions("mail.example", 993)))
        val saved = SavedTlsTargetsViewModel(repository, SavedStateHandle())
        val inspector = FakeTlsInspector()
        inspector.result = TlsInspectResult("a.example", 443, "TLSv1.3", "cipher", emptyList(), namesHost = true)
        val viewModel = TlsViewModel(inspector, NoHistory, testLocalTargetAccess())
        try {
            saved.refresh()
            saved.state.first { it.targets != null }
            viewModel.inspect("a.example")
            testScheduler.runCurrent()
            inspector.error = IllegalStateException("opening must not inspect")

            assertNull(openSavedTlsTarget("missing", saved, viewModel))
            assertTrue(viewModel.uiState.value is TlsUiState.Success)

            assertEquals(TlsForm("mail.example", "993"), openSavedTlsTarget("first", saved, viewModel))
            testScheduler.runCurrent()
            assertEquals(TlsUiState.Idle, viewModel.uiState.value)
        } finally {
            saved.viewModelScope.cancel()
            viewModel.viewModelScope.cancel()
            Dispatchers.resetMain()
        }
    }

    @Test
    fun `names are trimmed and a finished or cancelled save is not restored`() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val store = PreferenceDataStoreFactory.create(scope = backgroundScope) {
            directory.resolve("user_preferences.preferences_pb")
        }
        val repository = SavedTlsTargetRepository(store)
        val failing = SavedTlsTargetRepository(object : DataStore<Preferences> by store {
            override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences =
                throw IOException("disk full")
        })
        val options = TlsTargetOptions("mail.example", 993)
        val finishedState = SavedStateHandle()
        val cancelledState = SavedStateHandle()
        val finished = SavedTlsTargetsViewModel(repository, finishedState)
        val cancelled = SavedTlsTargetsViewModel(failing, cancelledState)
        try {
            finished.beginSave(options)
            finished.save("  Mail  ")
            finished.state.first { it.draft == null }
            assertEquals("Mail", repository.targets.first().single().name)
            assertNull(SavedTlsTargetsViewModel(repository, finishedState).state.value.draft)

            cancelled.beginSave(options)
            cancelled.save("Other")
            cancelled.dismissSave()
            assertNotNull(cancelled.state.value.draft, "a save in flight cannot be dismissed")
            testScheduler.runCurrent()
            cancelled.dismissSave()
            assertNull(SavedTlsTargetsViewModel(repository, cancelledState).state.value.draft)
        } finally {
            finished.viewModelScope.cancel()
            cancelled.viewModelScope.cancel()
            Dispatchers.resetMain()
        }
    }
}

private object NoHistory : TlsHistoryDao {
    override fun getRecent(limit: Int): Flow<List<TlsHistoryEntry>> = flowOf(emptyList())
    override fun search(query: String, limit: Int): Flow<List<TlsHistoryEntry>> = flowOf(emptyList())
    override suspend fun getById(id: Long): TlsHistoryEntry? = null
    override suspend fun insert(entry: TlsHistoryEntry) {}
    override suspend fun deleteById(id: Long) {}
    override suspend fun deleteOlderThan(before: Long) {}
    override suspend fun deleteAll() {}
}
