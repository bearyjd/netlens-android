package com.ventouxlabs.netlens.core.scan.network

/** For tests of what sits above [GatewayIdentityProbe]; the probe's own behaviour has its own tests. */
class FakeGatewayIdentityProbe(var key: NetworkKey? = null) : GatewayIdentityProbe {
    var calls = 0
        private set

    override suspend fun probe(): NetworkKey? {
        calls++
        return key
    }
}
