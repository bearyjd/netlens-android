package com.ventouxlabs.netlens.feature.dns.engine

import com.ventouxlabs.netlens.feature.dns.DnsText
import com.ventouxlabs.netlens.feature.dns.R
import com.ventouxlabs.netlens.feature.dns.model.DnsRecordType
import com.ventouxlabs.netlens.feature.dns.summary
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.xbill.DNS.ARecord
import org.xbill.DNS.CAARecord
import org.xbill.DNS.CNAMERecord
import org.xbill.DNS.DClass
import org.xbill.DNS.Flags
import org.xbill.DNS.Message
import org.xbill.DNS.Name
import org.xbill.DNS.Rcode
import org.xbill.DNS.Record
import org.xbill.DNS.SOARecord
import org.xbill.DNS.Section
import org.xbill.DNS.TXTRecord
import java.io.IOException
import java.net.InetAddress
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeoutException

class DnsResponseMapperTest {

    private val name = Name.fromString("www.example.com.")
    private val zone = Name.fromString("example.com.")
    private val edge = Name.fromString("edge.example.net.")

    private fun message(
        rcode: Int = Rcode.NOERROR,
        answers: List<Record> = emptyList(),
        authority: List<Record> = emptyList(),
        flags: List<Byte> = emptyList(),
    ) = Message().apply {
        header.setFlag(Flags.QR.toInt())
        flags.forEach { header.setFlag(it.toInt()) }
        header.rcode = rcode
        answers.forEach { addRecord(it, Section.ANSWER) }
        authority.forEach { addRecord(it, Section.AUTHORITY) }
    }

    private fun map(response: Message, type: DnsRecordType = DnsRecordType.A) =
        DnsResponseMapper.map(type, "192.0.2.53", 7, response)

    private fun a(owner: Name, last: Int) =
        ARecord(owner, DClass.IN, 60, InetAddress.getByAddress(byteArrayOf(192.toByte(), 0, 2, last.toByte())))

    private val soa = SOARecord(zone, DClass.IN, 900, edge, zone, 1, 2, 3, 4, 5)

    @Test
    fun `NXDOMAIN keeps the response code and the SOA that explains it`() {
        val result = map(message(Rcode.NXDOMAIN, authority = listOf(soa)))

        assertEquals("NXDOMAIN", result.rcode)
        assertTrue(result.isAnswered)
        assertEquals("SOA", result.authority.single().typeLabel)
        assertEquals("edge.example.net. example.com. 1 2 3 4 5", result.authority.single().value)
        assertEquals(DnsText(R.string.dns_summary_nxdomain, listOf(7L)), result.summary())
    }

    @Test
    fun `NXDOMAIN behind a CNAME blames the alias target, not the queried name`() {
        val result = map(message(Rcode.NXDOMAIN, answers = listOf(CNAMERecord(name, DClass.IN, 60, edge))))

        assertEquals(DnsText(R.string.dns_summary_alias_nxdomain, listOf(7L)), result.summary())
    }

    @Test
    fun `only a timeout reads as no response`() {
        fun summaryOf(cause: Exception) =
            DnsResponseMapper.transportError(DnsRecordType.A, "192.0.2.53", 7, cause).summary()
        val timeout = DnsText(R.string.dns_summary_no_response, listOf("192.0.2.53", 7L))

        assertEquals(timeout, summaryOf(SocketTimeoutException("Query timed out")))
        assertEquals(timeout, summaryOf(IOException("Timed out while trying to resolve", TimeoutException())))
        val failed = DnsText(R.string.dns_summary_query_failed, listOf(7L))
        assertEquals(failed, summaryOf(UnknownHostException("resolver.invalid")))
        assertEquals(failed, summaryOf(IOException("Error parsing message")))
    }

    @Test
    fun `no data is told apart from NXDOMAIN`() {
        val result = map(message(authority = listOf(soa)))

        assertEquals("NOERROR", result.rcode)
        assertTrue(result.answers.isEmpty())
        assertEquals(DnsText(R.string.dns_summary_no_data, listOf("A", 7L)), result.summary())
    }

    @Test
    fun `a CNAME chain stays visible under each record's own type`() {
        val result = map(message(answers = listOf(CNAMERecord(name, DClass.IN, 60, edge), a(edge, 1))))

        assertEquals(listOf("CNAME", "A"), result.answers.map { it.typeLabel })
        assertEquals("edge.example.net.", result.answers.first().value)
        assertEquals(listOf("192.0.2.1"), result.requestedValues)
        assertEquals(DnsText(R.string.dns_summary_ok, listOf(7L)), result.summary())
    }

    @Test
    fun `a record type NetLens cannot query still gets a label`() {
        val caa = CAARecord(zone, DClass.IN, 60, 0, "issue", "ca.example")
        val record = map(message(answers = listOf(caa))).answers.single()

        assertEquals("CAA", record.typeLabel)
        assertTrue(record.value.contains("ca.example"))
    }

    @Test
    fun `SERVFAIL is a response, not an answer`() {
        val result = map(message(Rcode.SERVFAIL))

        assertEquals("SERVFAIL", result.rcode)
        assertFalse(result.isAnswered)
        assertEquals(DnsText(R.string.dns_summary_rcode, listOf("SERVFAIL", 7L)), result.summary())
    }

    @Test
    fun `header flags are reported without the DNSSEC ones`() {
        val result = map(message(flags = listOf(Flags.TC, Flags.RD, Flags.RA, Flags.AD, Flags.CD)))

        assertEquals(listOf("tc", "rd", "ra"), result.flags)
    }

    @Test
    fun `hostile TXT cannot add a row or reorder text`() {
        val txt = TXTRecord(zone, DClass.IN, 60, "ok\r\nforged\u202Egnp.exe")
        val value = map(message(answers = listOf(txt)), DnsRecordType.TXT).answers.single().value

        assertTrue(value.none { it.isISOControl() || it == '\u202E' }, value)
        assertTrue(value.startsWith("ok"))
    }

    @Test
    fun `each section is capped and counts what it left out`() {
        val cap = DnsResponseMapper.MAX_RECORDS_PER_SECTION
        val many = (0 until cap + 5).map { a(name, it) }
        val result = map(message(answers = many, authority = many))

        assertEquals(cap, result.answers.size)
        assertEquals(5, result.omittedAnswers)
        assertEquals(cap, result.authority.size)
        assertEquals(5, result.omittedAuthority)
        assertEquals(cap + 5, result.requestedValues.size)
    }
}
