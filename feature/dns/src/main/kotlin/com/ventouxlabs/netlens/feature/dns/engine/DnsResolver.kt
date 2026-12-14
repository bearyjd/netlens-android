package com.ventouxlabs.netlens.feature.dns.engine

import com.ventouxlabs.netlens.feature.dns.model.DnsRecordType
import com.ventouxlabs.netlens.feature.dns.model.DnsTypeResult

interface DnsResolver {
    /**
     * One [DnsTypeResult] per requested type, in the order of [types]. A type that gets no reply is
     * a [DnsTypeResult.TransportError]; failure means the lookup as a whole could not be made.
     */
    suspend fun lookup(domain: String, types: Set<DnsRecordType>): Result<List<DnsTypeResult>>
}
