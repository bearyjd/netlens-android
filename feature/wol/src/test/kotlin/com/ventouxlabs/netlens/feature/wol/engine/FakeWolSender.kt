package com.ventouxlabs.netlens.feature.wol.engine

class FakeWolSender : WolSender {
    var result: Result<Unit> = Result.success(Unit)
    var lastMac: String? = null

    override suspend fun sendMagicPacket(macAddress: String, broadcastIp: String, port: Int): Result<Unit> {
        lastMac = macAddress
        return result
    }
}
