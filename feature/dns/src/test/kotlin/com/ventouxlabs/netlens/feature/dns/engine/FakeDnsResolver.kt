package com.ventouxlabs.netlens.feature.dns.engine

import com.ventouxlabs.netlens.feature.dns.model.DnsRecordType
import com.ventouxlabs.netlens.feature.dns.model.DnsTypeResult

class FakeDnsResolver : DnsResolver {
    /** Unset, every requested type is answered with no records, as the real resolver would. */
    var result: Result<List<DnsTypeResult>>? = null
    var lastDomain: String? = null
    var lastTypes: Set<DnsRecordType>? = null

    override suspend fun lookup(domain: String, types: Set<DnsRecordType>): Result<List<DnsTypeResult>> {
        lastDomain = domain
        lastTypes = types
        return result ?: Result.success(types.map { DnsTypeResult.Response(it, "8.8.8.8", 1, "NOERROR") })
    }
}
