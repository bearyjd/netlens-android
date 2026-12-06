package com.ventouxlabs.netlens.feature.tls

import com.ventouxlabs.netlens.core.data.preferences.TlsTargetOptions
import com.ventouxlabs.netlens.feature.tls.model.TlsInspectResult

private const val DEFAULT_PORT = 443

/** The two form fields, as text. */
internal data class TlsForm(val host: String, val portText: String)

/** The port Inspect uses; text that is not a number falls back to the HTTPS port. */
internal fun inspectionPort(portText: String): Int = portText.toIntOrNull() ?: DEFAULT_PORT

/** What Save offers: what was inspected, whatever the fields say now. */
internal fun TlsInspectResult.toTargetOptions() = TlsTargetOptions(host, port)

/**
 * The form for a saved target, after clearing the shown result. Null, changing nothing, when the
 * target is gone or being removed, or an inspection is running. Never starts an inspection.
 */
internal fun openSavedTlsTarget(
    id: String,
    savedTargets: SavedTlsTargetsViewModel,
    viewModel: TlsViewModel,
): TlsForm? {
    val target = savedTargets.targetToOpen(id) ?: return null
    if (!viewModel.clearResult()) return null
    return TlsForm(target.host, target.port.toString())
}
