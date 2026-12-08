package com.ventouxlabs.netlens.feature.diagnosis

import android.content.Context
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@Config(qualifiers = "w411dp-h891dp")
@RunWith(RobolectricTestRunner::class)
class DiagnosisInteractionTest {
    @get:Rule
    val rule = createComposeRule()

    private val context get() = ApplicationProvider.getApplicationContext<Context>()
    private val network = DefaultNetworkEvidence.NoDefaultNetwork
    private val firstEndpoint = DefaultNetworkProbeResult.Checked(EndpointDns.RESOLVED, EndpointTls.CONNECTED)
    private val state = mutableStateOf<DiagnosisState>(DiagnosisState.Ready)
    private val endpoint = mutableStateOf<DefaultNetworkProbeResult?>(null)
    private val copied = mutableListOf<String>()
    private val shared = mutableListOf<String>()
    private var passiveChecks = 0
    private var endpointChecks = 0

    @Test
    fun endpointIsDisclosedAndRunsOnlyFromItsOwnButton() {
        render()
        val disclosure = context.getString(R.string.diagnosis_endpoint_intro, DefaultNetworkProbe.HOST, DefaultNetworkProbe.PORT)
        rule.onNodeWithText(disclosure).assertIsDisplayed()
        control(R.string.diagnosis_report_preview).assertDoesNotExist()
        rule.runOnIdle {
            assertEquals(0, passiveChecks)
            assertEquals(0, endpointChecks)
        }

        control(R.string.diagnosis_check).performClick()
        rule.runOnIdle {
            assertEquals(1, passiveChecks)
            assertEquals(0, endpointChecks)
        }
        control(R.string.diagnosis_endpoint_action).performClick()
        rule.runOnIdle { assertEquals(1, endpointChecks) }
    }

    @Test
    fun copyAndShareKeepThePreviewedBytesWhenNewEvidenceArrives() {
        state.value = DiagnosisState.Finished(network)
        endpoint.value = firstEndpoint
        val report = requireNotNull(diagnosisReport(network, firstEndpoint, context::getString))
        render()
        control(R.string.diagnosis_report_preview).performScrollTo().performClick()
        rule.onNodeWithText(report).assertIsDisplayed()
        rule.runOnIdle {
            endpoint.value = DefaultNetworkProbeResult.NetworkChanged
            assertTrue(copied.isEmpty())
            assertTrue(shared.isEmpty())
        }

        control(R.string.diagnosis_report_copy).performClick()
        control(R.string.diagnosis_report_share).performClick()
        rule.runOnIdle {
            assertEquals(listOf(report), copied)
            assertEquals(listOf(report), shared)
        }
    }

    @Test
    fun copyRemainsAvailableWithoutShareEntitlement() {
        state.value = DiagnosisState.Finished(network)
        render(shareEnabled = false)
        control(R.string.diagnosis_report_preview).performScrollTo().performClick()
        control(R.string.diagnosis_report_copy).assertIsDisplayed()
        control(R.string.diagnosis_report_share).assertDoesNotExist()
    }

    private fun control(resource: Int) = rule.onNodeWithText(context.getString(resource))

    private fun render(shareEnabled: Boolean = true) {
        rule.setContent {
            DiagnosisContent(
                state = state.value,
                endpoint = endpoint.value,
                probing = false,
                onBack = {},
                onCheck = { passiveChecks++ },
                onCheckEndpoint = { endpointChecks++ },
                onCopyReport = { copied.add(it) },
                onShareReport = if (shareEnabled) ({ shared.add(it) }) else null,
            )
        }
    }
}
