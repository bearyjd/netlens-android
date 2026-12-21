package com.ventouxlabs.netlens.feature.diagnosis

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalContext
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
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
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

    @Test
    fun cancellingTheCsvPreviewCreatesNoFileAndRunsNoCheck() {
        state.value = DiagnosisState.Finished(network)
        endpoint.value = firstEndpoint
        render()

        control(R.string.diagnosis_csv_preview).performScrollTo().performClick()
        control(R.string.diagnosis_report_close).performClick()

        rule.runOnIdle {
            assertTrue(reportFiles().isEmpty())
            assertTrue(copied.isEmpty())
            assertTrue(shared.isEmpty())
            assertEquals(0, passiveChecks)
            assertEquals(0, endpointChecks)
        }
    }

    @Test
    @Suppress("DEPRECATION") // The typed getters need API 33, above the Robolectric SDK here.
    fun csvCopyAndSharedFileMatchThePreviewWhenNewEvidenceArrives() {
        state.value = DiagnosisState.Finished(network)
        endpoint.value = firstEndpoint
        val csv = requireNotNull(diagnosisCsv(network, firstEndpoint, context::getString))
        render()
        control(R.string.diagnosis_csv_preview).performScrollTo().performClick()
        rule.onNodeWithText(csv).assertExists()
        rule.runOnIdle {
            endpoint.value = DefaultNetworkProbeResult.NetworkChanged
            assertTrue(reportFiles().isEmpty())
        }

        control(R.string.diagnosis_report_copy).performClick()
        control(R.string.diagnosis_report_share).performClick()

        rule.runOnIdle {
            assertEquals(listOf(csv), copied)
            val file = reportFiles().single()
            assertEquals("csv", file.extension)
            assertEquals(csv, file.readText())

            val chooser = requireNotNull(shadowOf(context as Application).nextStartedActivity)
            val send = requireNotNull(chooser.getParcelableExtra<Intent>(Intent.EXTRA_INTENT))
            assertEquals("text/csv", send.type)
            assertTrue(send.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
            val uri = requireNotNull(send.getParcelableExtra<Uri>(Intent.EXTRA_STREAM))
            assertEquals("${context.packageName}.diagnosis.reports", uri.authority)
            assertEquals(file.name, uri.lastPathSegment)
            assertEquals(0, passiveChecks)
            assertEquals(0, endpointChecks)
        }
    }

    @Test
    fun csvCanBeCopiedButNotSharedWithoutShareEntitlement() {
        state.value = DiagnosisState.Finished(network)
        render(shareEnabled = false)
        control(R.string.diagnosis_csv_preview).performScrollTo().performClick()
        control(R.string.diagnosis_report_copy).assertIsDisplayed()
        control(R.string.diagnosis_report_share).assertDoesNotExist()
    }

    private fun reportFiles() = File(context.cacheDir, DIAGNOSIS_REPORT_DIR).listFiles().orEmpty().toList()

    private fun control(resource: Int) = rule.onNodeWithText(context.getString(resource))

    @Test
    fun historyIsReadOnlyOnRequestAndThePreviewIsFrozen() {
        state.value = DiagnosisState.Finished(network)
        var reads = 0
        render {
            reads++
            SavedResults(trace = SavedResults.Trace(1, listOf(1, 2, 3)))
        }
        rule.runOnIdle { assertEquals(0, reads) }
        control(R.string.diagnosis_summary_preview).performScrollTo().performClick()
        rule.onNodeWithText("1, 2, 3", substring = true).assertExists()
        rule.runOnIdle {
            assertTrue(shared.isEmpty())
            assertTrue(copied.isEmpty())
            endpoint.value = firstEndpoint
        }
        control(R.string.diagnosis_report_copy).performClick()
        control(R.string.diagnosis_report_share).performClick()
        rule.runOnIdle {
            assertEquals(1, reads)
            assertEquals(copied.single(), shared.single())
            assertTrue(shared.single().contains("1, 2, 3"))
            assertTrue(shared.single().contains(context.getString(R.string.diagnosis_saved_timing)))
        }
    }

    @Test
    fun summaryCopyIsAvailableWithoutShareEntitlement() {
        state.value = DiagnosisState.Finished(network)
        render(shareEnabled = false)
        control(R.string.diagnosis_summary_preview).performScrollTo().performClick()
        control(R.string.diagnosis_report_copy).assertIsDisplayed()
        control(R.string.diagnosis_report_share).assertDoesNotExist()
    }

    private fun render(shareEnabled: Boolean = true, readSaved: suspend () -> SavedResults = { SavedResults() }) {
        rule.setContent {
            // The share sheet needs the activity context the screen uses, not the application one.
            val activity = LocalContext.current
            DiagnosisContent(
                state = state.value,
                readSaved = readSaved,
                endpoint = endpoint.value,
                probing = false,
                onBack = {},
                onCheck = { passiveChecks++ },
                onCheckEndpoint = { endpointChecks++ },
                onCopyReport = { copied.add(it) },
                onShareReport = if (shareEnabled) ({ shared.add(it) }) else null,
                onShareCsv = if (shareEnabled) ({ csv ->
                    shared.add(csv)
                    shareDiagnosisCsv(activity, context.getString(R.string.diagnosis_report_title), csv)
                }) else null,
            )
        }
    }
}
