package com.ventouxlabs.netlens.core.network

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/**
 * Whether Android 17's local network protection keeps this app off the LAN.
 *
 * While it does, a TCP connection to a LAN host simply times out, as it does for a host that is down,
 * so the answer cannot be read from a failed probe. Ask here before probing the LAN, and again before
 * saving what a long run found.
 */
interface LocalNetworkAccess {
    /** True only when Android is known to block the LAN; false whenever that cannot be told. */
    fun isDenied(): Boolean
}

/**
 * Never declare or request [ACCESS_LOCAL_NETWORK] while the app targets SDK 36 or lower. Android 17
 * adds it implicitly, already granted, and an update to a build that declares it takes that grant away.
 */
class LocalNetworkAccessImpl @Inject constructor(
    @ApplicationContext private val context: Context,
) : LocalNetworkAccess {

    override fun isDenied(): Boolean = isLocalNetworkDenied(
        sdkInt = Build.VERSION.SDK_INT,
        requestedPermissions = ::requestedPermissions,
        isGranted = { context.checkSelfPermission(ACCESS_LOCAL_NETWORK) == PackageManager.PERMISSION_GRANTED },
    )

    private fun requestedPermissions(): List<String> = try {
        context.packageManager
            .getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
            .requestedPermissions?.toList().orEmpty()
    } catch (e: PackageManager.NameNotFoundException) {
        Log.w("LocalNetworkAccess", "Own package not found", e)
        emptyList()
    }
}

/** The literal, because compileSdk 35 has no constant for it. */
internal const val ACCESS_LOCAL_NETWORK = "android.permission.ACCESS_LOCAL_NETWORK"

private const val ANDROID_17 = 37

/**
 * Without the permission's implicit entry in the package, "not granted" says nothing about the LAN,
 * so that reads as not denied. Below Android 17 nothing is looked up at all.
 */
internal fun isLocalNetworkDenied(
    sdkInt: Int,
    requestedPermissions: () -> List<String>,
    isGranted: () -> Boolean,
): Boolean = sdkInt >= ANDROID_17 && ACCESS_LOCAL_NETWORK in requestedPermissions() && !isGranted()
