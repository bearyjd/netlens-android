package com.ventouxlabs.netlens.feature.diagnosis

import com.ventouxlabs.netlens.core.network.DefaultNetworkEvidence
import com.ventouxlabs.netlens.core.network.DefaultNetworkProbe
import com.ventouxlabs.netlens.core.network.DefaultNetworkProbeResult
import com.ventouxlabs.netlens.core.network.EndpointDns
import com.ventouxlabs.netlens.core.network.EndpointTls
import com.ventouxlabs.netlens.core.network.EvidenceTransport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DiagnosisVerdictTest {
    private fun reported(
        validated: Boolean = true,
        portal: Boolean = false,
        vpn: Boolean = false,
    ) = DefaultNetworkEvidence.Reported(setOf(EvidenceTransport.WIFI), vpn, validated, portal)

    private fun checked(dns: EndpointDns, tls: EndpointTls) = DefaultNetworkProbeResult.Checked(dns, tls)

    private fun headline(evidence: DefaultNetworkEvidence?, endpoint: DefaultNetworkProbeResult? = null) =
        diagnose(evidence, endpoint)?.primary?.headline

    @Test
    fun nothingToJudgeGivesNoVerdict() {
        assertNull(diagnose(null, null))
    }

    @Test
    fun passiveHeadlines() {
        assertEquals(R.string.diagnosis_v_no_network, headline(DefaultNetworkEvidence.NoDefaultNetwork))
        assertEquals(R.string.diagnosis_v_changed, headline(DefaultNetworkEvidence.NetworkChanged))
        assertEquals(R.string.diagnosis_v_unavailable, headline(DefaultNetworkEvidence.Unavailable))
        assertEquals(R.string.diagnosis_v_validated, headline(reported()))
        assertEquals(R.string.diagnosis_v_unvalidated, headline(reported(validated = false)))
        assertEquals(R.string.diagnosis_v_portal, headline(reported(validated = false, portal = true)))
    }

    @Test
    fun aPortalOutranksUnvalidatedAndIsNotListedTwice() {
        val verdict = diagnose(reported(validated = false, portal = true), null)!!
        assertEquals(R.string.diagnosis_v_portal, verdict.primary.headline)
        assertTrue(verdict.others.none { it.headline == R.string.diagnosis_v_unvalidated })
    }

    @Test
    fun aVpnIsANoteBesideTheMainFindingNotInsteadOfIt() {
        val verdict = diagnose(reported(vpn = true), null)!!
        assertEquals(R.string.diagnosis_v_vpn, verdict.primary.headline)
        assertEquals(listOf(R.string.diagnosis_v_validated), verdict.others.map { it.headline })
        val problem = diagnose(reported(validated = false, vpn = true), null)!!
        assertEquals(R.string.diagnosis_v_unvalidated, problem.primary.headline)
        assertEquals(listOf(R.string.diagnosis_v_vpn), problem.others.map { it.headline })
    }

    @Test
    fun endpointHeadlinesAndTheirNextTools() {
        fun primary(dns: EndpointDns, tls: EndpointTls) = diagnose(null, checked(dns, tls))!!.primary
        assertEquals(R.string.diagnosis_v_dns_failed, primary(EndpointDns.UNRESOLVED, EndpointTls.SKIPPED_DNS).headline)
        assertEquals(R.string.diagnosis_v_dns_timeout, primary(EndpointDns.TIMED_OUT, EndpointTls.SKIPPED_DNS).headline)
        assertEquals(R.string.diagnosis_v_local_address, primary(EndpointDns.RESOLVED, EndpointTls.SKIPPED_ADDRESS).headline)
        assertEquals(R.string.diagnosis_v_proxy, primary(EndpointDns.RESOLVED, EndpointTls.SKIPPED_PROXY).headline)
        assertEquals(R.string.diagnosis_v_endpoint_ok, primary(EndpointDns.RESOLVED, EndpointTls.CONNECTED).headline)
        val tlsFailed = primary(EndpointDns.RESOLVED, EndpointTls.FAILED)
        assertEquals(R.string.diagnosis_v_tls_failed, tlsFailed.headline)
        assertEquals(listOf("ping", "traceroute", "tls"), tlsFailed.steps.map { it.route })
        assertEquals(listOf("dns"), primary(EndpointDns.UNRESOLVED, EndpointTls.SKIPPED_DNS).steps.map { it.route })
    }

    @Test
    fun anEndpointProblemOutranksAnAndroidOkAndBothStayVisible() {
        val verdict = diagnose(reported(), checked(EndpointDns.UNRESOLVED, EndpointTls.SKIPPED_DNS))!!
        assertEquals(R.string.diagnosis_v_dns_failed, verdict.primary.headline)
        assertEquals(listOf(R.string.diagnosis_v_validated), verdict.others.map { it.headline })
    }

    @Test
    fun onEqualSeverityTheEndpointResultLeads() {
        val problems = diagnose(reported(validated = false), checked(EndpointDns.UNRESOLVED, EndpointTls.SKIPPED_DNS))!!
        assertEquals(R.string.diagnosis_v_dns_failed, problems.primary.headline)
        assertEquals(listOf(R.string.diagnosis_v_unvalidated), problems.others.map { it.headline })
        val oks = diagnose(reported(), checked(EndpointDns.RESOLVED, EndpointTls.CONNECTED))!!
        assertEquals(R.string.diagnosis_v_endpoint_ok, oks.primary.headline)
        assertEquals(listOf(R.string.diagnosis_v_validated), oks.others.map { it.headline })
    }

    @Test
    fun anAndroidProblemOutranksAnEndpointOk() {
        val verdict = diagnose(reported(validated = false), checked(EndpointDns.RESOLVED, EndpointTls.CONNECTED))!!
        assertEquals(R.string.diagnosis_v_unvalidated, verdict.primary.headline)
    }

    @Test
    fun theSameConditionFromBothSourcesIsShownOnce() {
        val verdict = diagnose(DefaultNetworkEvidence.NoDefaultNetwork, DefaultNetworkProbeResult.NoDefaultNetwork)!!
        assertEquals(R.string.diagnosis_v_no_network, verdict.primary.headline)
        assertTrue(verdict.others.isEmpty())
    }

    @Test
    fun theProbeNeverContradictsItselfIntoAVerdict() {
        // SKIPPED_DNS after a resolved lookup cannot come from the probe; it must not read as a success.
        val verdict = diagnose(null, checked(EndpointDns.RESOLVED, EndpointTls.SKIPPED_DNS))!!
        assertEquals(Severity.UNKNOWN, verdict.primary.severity)
    }

    @Test
    fun nextStepsOnlyEverNameTheDisclosedTestHostOrNoHost() {
        val everything = listOf(
            diagnose(reported(validated = false, vpn = true), null),
            diagnose(null, checked(EndpointDns.RESOLVED, EndpointTls.FAILED)),
            diagnose(null, checked(EndpointDns.UNRESOLVED, EndpointTls.SKIPPED_DNS)),
            diagnose(null, checked(EndpointDns.RESOLVED, EndpointTls.SKIPPED_ADDRESS)),
        ).map { assertNotNull(it); it!! }
        val steps = everything.flatMap { listOf(it.primary) + it.others }.flatMap { it.steps }
        assertTrue(steps.isNotEmpty())
        assertTrue(steps.all { it.query == DefaultNetworkProbe.HOST || it.query.isEmpty() })
    }
}
