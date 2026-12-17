package com.ventouxlabs.netlens.core.ui

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect

/** Where a runtime permission stands, as far as the screen can tell. */
enum class PermissionStatus {
    GRANTED,

    /** Asking may still show the system dialog (never asked, or denied once). */
    REQUESTABLE,

    /** Android will no longer show the dialog; only the app settings can grant it. */
    BLOCKED,
}

/**
 * Decides the status from three facts. Android reports `showRationale == false` both before the first
 * request and after a permanent denial, so "blocked" needs proof that this screen already asked:
 * [requestedBefore] is that proof. After an app restart the proof is lost, so one request is spent
 * (the system returns denied without a dialog) and the status then becomes [PermissionStatus.BLOCKED].
 */
internal fun permissionStatus(
    granted: Boolean,
    requestedBefore: Boolean,
    showRationale: Boolean,
): PermissionStatus = when {
    granted -> PermissionStatus.GRANTED
    requestedBefore && !showRationale -> PermissionStatus.BLOCKED
    else -> PermissionStatus.REQUESTABLE
}

/** A permission's current status plus the two things a screen can do about it. */
class PermissionGate(
    val status: PermissionStatus,
    val request: () -> Unit,
    val openSettings: () -> Unit,
)

/**
 * One runtime permission as screen state. Re-reads the grant on resume, so coming back from the app
 * settings picks up a change. [onResult] gets the answer of each system dialog.
 */
@Composable
fun rememberPermissionGate(
    permission: String,
    onResult: (Boolean) -> Unit = {},
): PermissionGate {
    val context = LocalContext.current
    var requestedBefore by rememberSaveable(permission) { mutableStateOf(false) }
    var refresh by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { refresh++ }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        requestedBefore = true
        refresh++
        onResult(granted)
    }
    // Reading refresh makes this recompute after a resume or an answer.
    val status = remember(refresh, requestedBefore, permission) {
        permissionStatus(
            granted = ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED,
            requestedBefore = requestedBefore,
            showRationale = context.findActivity()
                ?.let { ActivityCompat.shouldShowRequestPermissionRationale(it, permission) } ?: false,
        )
    }
    return remember(status, permission) {
        PermissionGate(
            status = status,
            request = { launcher.launch(permission) },
            openSettings = { context.openAppSettings() },
        )
    }
}

/**
 * Opens this app's system settings page, or the top-level settings where a build has no such page.
 * From an Activity the page opens in the same task, so Back returns to the screen that asked; a task
 * flag is added only for a context with no Activity behind it.
 */
fun Context.openAppSettings() {
    val newTask = findActivity() == null
    fun Intent.launchable() = apply { if (newTask) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
    val details = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))
    try {
        startActivity(details.launchable())
    } catch (e: ActivityNotFoundException) {
        Log.w("PermissionGate", "App settings page not handled", e)
        try {
            startActivity(Intent(Settings.ACTION_SETTINGS).launchable())
        } catch (e2: ActivityNotFoundException) {
            Log.w("PermissionGate", "Settings not handled", e2)
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
