package com.ventouxlabs.netlens.feature.devices

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.ventouxlabs.netlens.core.data.preferences.UserPreferencesRepository
import com.ventouxlabs.netlens.core.data.preferences.WatchRunResult
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent

class DeviceWatchWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface WorkerEntryPoint {
        fun watchRunner(): WatchRunner
        fun userPreferences(): UserPreferencesRepository
    }

    override suspend fun doWork(): Result {
        return try {
            val entryPoint = EntryPointAccessors.fromApplication(
                applicationContext,
                WorkerEntryPoint::class.java,
            )
            when (entryPoint.watchRunner().run()) {
                is WatchOutcome.NoGateway,
                is WatchOutcome.CouldNotVerify,
                is WatchOutcome.NotWatched,
                is WatchOutcome.Swept,
                is WatchOutcome.SkippedByVpn,
                is WatchOutcome.LocalNetworkBlocked,
                -> Result.success()
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            // Transient failure: back off, WorkManager caps attempts; give up after 3.
            // runAttemptCount is 0-indexed (0, 1, 2 = 3 attempts), so use MAX_ATTEMPTS - 1
            if (runAttemptCount < MAX_ATTEMPTS - 1) {
                Result.retry()
            } else {
                recordFailure()
                Result.success()
            }
        }
    }

    /** The last retry gave up: say so, or the screen would keep showing the previous success. */
    private suspend fun recordFailure() {
        try {
            EntryPointAccessors.fromApplication(applicationContext, WorkerEntryPoint::class.java)
                .userPreferences()
                .recordWatchRun(WatchRunResult.FAILED, System.currentTimeMillis())
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            // Nothing more to do: the status line just keeps its previous text.
        }
    }

    companion object {
        const val UNIQUE_WORK_NAME = "device_watch"
        private const val MAX_ATTEMPTS = 3
    }
}
