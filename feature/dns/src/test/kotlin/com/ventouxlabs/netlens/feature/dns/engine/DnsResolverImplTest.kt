package com.ventouxlabs.netlens.feature.dns.engine

import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import com.ventouxlabs.netlens.feature.dns.model.DnsRecordType
import com.ventouxlabs.netlens.feature.dns.model.DnsTypeResult
import org.xbill.DNS.Flags
import org.xbill.DNS.Message
import org.xbill.DNS.Type
import java.net.SocketTimeoutException

class DnsResolverImplTest {

    @Test
    fun `blank override keeps the default resolver`() {
        assertEquals("8.8.8.8", DnsResolverImpl.serverFor(""))
    }

    @Test
    fun `non-blank override replaces the default resolver`() {
        assertEquals("1.1.1.1", DnsResolverImpl.serverFor("1.1.1.1"))
    }

    private val resolver = DnsResolverImpl { "" }

    @Test
    fun `a transport error for one type keeps the others`() = runTest {
        val isolated = DnsResolverImpl(
            send = { _, query ->
                if (query.question.type == Type.AAAA) throw SocketTimeoutException("Timed out\nforged")
                Message(query.header.id).apply { header.setFlag(Flags.QR.toInt()) }
            },
            resolverOverride = { "192.0.2.53" },
        )

        val results = isolated.lookup(
            "example.com",
            linkedSetOf(DnsRecordType.A, DnsRecordType.AAAA, DnsRecordType.MX),
        ).getOrThrow()

        assertEquals(listOf(DnsRecordType.A, DnsRecordType.AAAA, DnsRecordType.MX), results.map { it.type })
        assertTrue(results[0] is DnsTypeResult.Response)
        assertEquals("Timed out forged", (results[1] as DnsTypeResult.TransportError).message)
        assertEquals("192.0.2.53", results[1].server)
        assertTrue(results[2] is DnsTypeResult.Response)
    }

    @Test
    fun `empty domain returns failure`() = runTest {
        val result = resolver.lookup("", setOf(DnsRecordType.A))
        assertTrue(result.isFailure)
    }

    @Test
    fun `valid nonexistent domain returns success with no records`() = runTest {
        val result = resolver.lookup(
            "this.domain.does.not.exist.invalid",
            setOf(DnsRecordType.A),
        )
        assertTrue(result.isSuccess)
        val records = result.getOrThrow().filterIsInstance<DnsTypeResult.Response>().flatMap { it.requestedRecords }
        assertTrue(records.isEmpty())
    }

    @Test
    fun `empty record types returns success with empty list`() = runTest {
        val result = resolver.lookup("example.com", emptySet())
        assertTrue(result.isSuccess)
        assertTrue(result.getOrThrow().isEmpty())
    }

    @Test
    fun `root domain is valid and returns success`() = runTest {
        val result = resolver.lookup(".", setOf(DnsRecordType.A))
        assertTrue(result.isSuccess)
    }
}
