package com.ventouxlabs.netlens.core.network.testing

import com.ventouxlabs.netlens.core.network.LocalNetworkAccess
import com.ventouxlabs.netlens.core.network.LocalTargetAccess
import com.ventouxlabs.netlens.core.network.ProbeInterceptionDetector
import java.net.InetAddress
import java.net.UnknownHostException
import kotlinx.coroutines.Dispatchers

/**
 * The real target check over fakes, with [names] in place of DNS. A name that is not listed does not
 * resolve, one with several addresses lists them with spaces, and nothing here ever reaches a resolver: only text made of address characters is parsed.
 */
fun testLocalTargetAccess(
    access: LocalNetworkAccess = FakeLocalNetworkAccess(),
    detector: ProbeInterceptionDetector = FakeProbeInterceptionDetector(),
    names: Map<String, String> = emptyMap(),
): LocalTargetAccess = LocalTargetAccess(
    localNetworkAccess = access,
    interceptionDetector = detector,
    resolve = { host ->
        (names[host] ?: host).split(' ').map { literal ->
            if (!ADDRESS_CHARACTERS.matches(literal)) throw UnknownHostException(host)
            InetAddress.getByName(literal)
        }
    },
    dispatcher = Dispatchers.Unconfined,
)

private val ADDRESS_CHARACTERS = Regex("""[0-9.]+|[0-9a-fA-F:.]*:[0-9a-fA-F:.]*""")
