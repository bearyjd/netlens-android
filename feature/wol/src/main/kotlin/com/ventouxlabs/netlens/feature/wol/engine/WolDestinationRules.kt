package com.ventouxlabs.netlens.feature.wol.engine

/*
 * Where a magic packet may be sent. The sender refuses anything else, and the target dialog asks the
 * same two questions before it saves, so a saved target is never one that cannot be sent to.
 */

private const val MAX_PORT = 65535
private val IPV4_PATTERN =
    Regex("^((25[0-5]|2[0-4]\\d|1\\d{2}|[1-9]\\d|\\d)\\.){3}(25[0-5]|2[0-4]\\d|1\\d{2}|[1-9]\\d|\\d)$")

internal fun isValidWolPort(port: Int): Boolean = port in 1..MAX_PORT

internal fun isValidBroadcastIp(ip: String): Boolean = IPV4_PATTERN.matches(ip)
