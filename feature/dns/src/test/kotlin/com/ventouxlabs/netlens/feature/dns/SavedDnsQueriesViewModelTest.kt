package com.ventouxlabs.netlens.feature.dns

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.ventouxlabs.netlens.core.data.preferences.DnsQueryOptions
import com.ventouxlabs.netlens.core.data.preferences.SavedDnsQuery
import com.ventouxlabs.netlens.core.data.preferences.SavedDnsQueryRepository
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
class SavedDnsQueriesViewModelTest {
    @TempDir lateinit var directory: File

    @Test
    fun `the removed ID stays blocked until the list observes the deletion`() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val store = PreferenceDataStoreFactory.create(scope = backgroundScope) {
            directory.resolve("user_preferences.preferences_pb")
        }
        val repository = SavedDnsQueryRepository(store)
        val first = SavedDnsQuery("first", "Office", DnsQueryOptions("example.com", setOf("A", "MX")))
        val second = first.copy(id = "second")
        repository.save(first)
        repository.save(second)
        val displayedPreferences = MutableStateFlow(store.data.first())
        val delayedReads = SavedDnsQueryRepository(object : DataStore<Preferences> by store {
            override val data = displayedPreferences
        })
        val viewModel = SavedDnsQueriesViewModel(delayedReads, SavedStateHandle())

        try {
            viewModel.refresh()
            testScheduler.runCurrent()
            assertEquals(first.options, viewModel.targetToOpen(first.id))

            viewModel.remove(first.id)
            assertNull(viewModel.targetToOpen(first.id))
            assertEquals(second.options, viewModel.targetToOpen(second.id))
            repository.queries.first { targets -> targets.none { it.id == first.id } }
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
        val repository = SavedDnsQueryRepository(store)
        val interrupted = SavedDnsQueryRepository(object : DataStore<Preferences> by store {
            override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences {
                store.updateData(transform)
                throw IOException("Write committed before acknowledgement was lost")
            }
        })
        val savedState = SavedStateHandle()
        val original = SavedDnsQueriesViewModel(interrupted, savedState)
        val options = DnsQueryOptions("example.org", setOf("AAAA", "TXT"))
        try {
            original.beginSave(options)
            original.save("Office")
            original.save("Duplicate tap")
            val committed = repository.queries.first { it.isNotEmpty() }.single()
            testScheduler.runCurrent()
            assertEquals(committed, original.state.value.pendingSave)
            assertEquals("Office", committed.name)

            val restored = SavedDnsQueriesViewModel(repository, savedState)
            try {
                assertNotNull(restored.state.value.pendingSave)
                restored.save("Different text")
                restored.state.first { it.draft == null }
                assertEquals(listOf(committed), repository.queries.first())
            } finally {
                restored.viewModelScope.cancel()
            }
        } finally {
            original.viewModelScope.cancel()
            Dispatchers.resetMain()
        }
    }
}
