package com.ventouxlabs.netlens.feature.devices.model

import com.ventouxlabs.netlens.core.data.preferences.WatchRunRecord
import com.ventouxlabs.netlens.core.data.preferences.WatchRunResult

/**
 * Why the latest run did not check, or null when it did (or nothing is recorded). A run that checked
 * needs no excuse: the "last checked" time already says so. A result with no attempt time is not
 * said, since the line could not tell when it happened.
 */
internal fun WatchRunRecord.shownReason(): WatchRunResult? =
    lastResult?.takeIf { it != WatchRunResult.SWEPT && lastAttemptAt != null }
