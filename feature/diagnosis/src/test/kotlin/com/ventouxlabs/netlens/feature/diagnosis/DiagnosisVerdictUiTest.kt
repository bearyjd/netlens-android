package com.ventouxlabs.netlens.feature.diagnosis

import android.content.Context
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.ventouxlabs.netlens.core.network.DefaultNetworkEvidence
import com.ventouxlabs.netlens.core.network.DefaultNetworkProbe
import com.ventouxlabs.netlens.core.network.DefaultNetworkProbeResult
import com.ventouxlabs.netlens.core.network.EndpointDns
import com.ventouxlabs.netlens.core.network.EndpointTls
import com.ventouxlabs.netlens.core.network.EvidenceTransport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@Config(qualifiers = "w411dp-h891dp")
@RunWith(RobolectricTestRunner::class)
class DiagnosisVerdictUiTest {
    @get:Rule
    val rule = createComposeRule()

    private val context get() = ApplicationProvider.getApplicationContext<Context>()
    private val state = mutableStateOf<DiagnosisState>(DiagnosisState.Ready)
    private val endpoint = mutableStateOf<DefaultNetworkProbeResult?>(null)
    private val probing = mutableStateOf(false)
    private val opened = mutableListOf<Pair<String, String>>()
    private val unvalidated = DefaultNetworkEvidence.Reported(setOf(EvidenceTransport.WIFI), false, false, false)

    private fun text(resource: Int) = rule.onNodeWithText(context.getString(resource))

    private fun render(addTile: (() -> Unit)? = null) {
        rule.setContent {
            DiagnosisContent(
                state = state.value,
                onAddTile = addTile,
                endpoint = endpoint.value,
                probing = probing.value,
                onBack = {},
                onCheck = {},
                onCheckEndpoint = {},
                onCopyReport = {},
                onShareReport = null,
                onShareCsv = null,
                onNavigateToTool = { route, query -> opened.add(route to query) },
            )
        }
    }

    @Test
    fun offerTheTileOnlyAfterACheckAndOnlyRequestOnTap() {
        var requests = 0
        render { requests++ }
        text(R.string.diagnosis_add_tile).assertDoesNotExist()
        rule.runOnIdle { state.value = DiagnosisState.Finished(unvalidated) }
        text(R.string.diagnosis_add_tile).performScrollTo()
        assertEquals(0, requests)
        text(R.string.diagnosis_add_tile).performClick()
        assertEquals(1, requests)
    }

    @Test
    fun noVerdictBeforeAnyCheck() {
        render()
        text(R.string.diagnosis_v_no_network).assertDoesNotExist()
        text(R.string.diagnosis_details_show).assertDoesNotExist()
    }

    @Test
    fun theVerdictShowsItsHeadlineAndDetailsStartCollapsed() {
        state.value = DiagnosisState.Finished(unvalidated)
        render()
        text(R.string.diagnosis_v_unvalidated).assertIsDisplayed()
        // The raw evidence rows are behind the toggle until asked for.
        text(R.string.diagnosis_validation).assertDoesNotExist()
        text(R.string.diagnosis_details_show).performScrollTo().performClick()
        text(R.string.diagnosis_validation).performScrollTo().assertIsDisplayed()
        text(R.string.diagnosis_details_hide).assertExists()
    }

    @Test
    fun aNextStepChipOpensItsToolWithTheTestHostOnly() {
        state.value = DiagnosisState.Finished(unvalidated)
        render()
        text(R.string.diagnosis_step_ping).performScrollTo().performClick()
        assertEquals(listOf("ping" to DefaultNetworkProbe.HOST), opened)
    }

    @Test
    fun anEndpointFailureOffersAllThreePathTools() {
        state.value = DiagnosisState.Finished(DefaultNetworkEvidence.Reported(setOf(EvidenceTransport.WIFI), false, true, false))
        endpoint.value = DefaultNetworkProbeResult.Checked(EndpointDns.RESOLVED, EndpointTls.FAILED)
        render()
        text(R.string.diagnosis_v_tls_failed).assertIsDisplayed()
        text(R.string.diagnosis_step_traceroute).performScrollTo().performClick()
        text(R.string.diagnosis_step_tls).performScrollTo().performClick()
        assertEquals(listOf("traceroute" to DefaultNetworkProbe.HOST, "tls" to DefaultNetworkProbe.HOST), opened)
    }

    @Test
    fun aSecondaryFindingKeepsItsOwnChip() {
        state.value = DiagnosisState.Finished(DefaultNetworkEvidence.Reported(setOf(EvidenceTransport.WIFI), true, true, false))
        render()
        text(R.string.diagnosis_v_vpn).assertIsDisplayed()
        text(R.string.diagnosis_step_vpn).performScrollTo().performClick()
        assertEquals(listOf("vpnstatus" to ""), opened)
    }

    @Test
    fun theVerdictIsHiddenWhileAnyCheckIsRunning() {
        state.value = DiagnosisState.Finished(unvalidated)
        render()
        text(R.string.diagnosis_v_unvalidated).assertIsDisplayed()
        probing.value = true
        rule.waitForIdle()
        text(R.string.diagnosis_v_unvalidated).assertDoesNotExist()
        probing.value = false
        state.value = DiagnosisState.Checking
        rule.waitForIdle()
        text(R.string.diagnosis_v_unvalidated).assertDoesNotExist()
        assertTrue(opened.isEmpty())
    }

    @Test
    fun theVerdictIsAnnouncedAsALiveRegionAndItsChipsAreClickable() {
        state.value = DiagnosisState.Finished(unvalidated)
        render()
        // A screen reader speaks the headline when a re-check changes it, without moving focus.
        rule.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion)).assertExists()
        text(R.string.diagnosis_step_ping).performScrollTo().assertHasClickAction()
    }

    @Test
    fun noLiveRegionBeforeThereIsAVerdict() {
        render()
        rule.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion)).assertDoesNotExist()
    }

    @Test
    fun theDetailsToggleSurvivesARotation() {
        state.value = DiagnosisState.Finished(unvalidated)
        val restoration = StateRestorationTester(rule)
        restoration.setContent {
            DiagnosisContent(
                state = state.value,
                endpoint = endpoint.value,
                probing = false,
                onBack = {},
                onCheck = {},
                onCheckEndpoint = {},
                onCopyReport = {},
                onShareReport = null,
                onShareCsv = null,
            )
        }
        text(R.string.diagnosis_details_show).performScrollTo().performClick()
        text(R.string.diagnosis_validation).performScrollTo().assertIsDisplayed()

        restoration.emulateSavedInstanceStateRestore()

        text(R.string.diagnosis_details_hide).assertExists()
        text(R.string.diagnosis_validation).performScrollTo().assertIsDisplayed()
    }
}
