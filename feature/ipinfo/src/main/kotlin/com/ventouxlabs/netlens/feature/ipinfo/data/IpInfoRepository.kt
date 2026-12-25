package com.ventouxlabs.netlens.feature.ipinfo.data

import com.ventouxlabs.netlens.feature.ipinfo.model.IpInfoResponse

interface IpInfoRepository {
    /** The address the internet sees for IPv4 connections. */
    suspend fun fetchIpInfo(): Result<IpInfoResponse>

    /** The address the internet sees for IPv6 connections. Fails when the network has no working IPv6. */
    suspend fun fetchIpv6Info(): Result<IpInfoResponse>
}
