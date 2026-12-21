package com.ventouxlabs.netlens.feature.wifi

import android.app.Activity
import android.app.Application
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.ventouxlabs.netlens.core.billing.LocalProStatus
import com.ventouxlabs.netlens.core.billing.ProStatus
import com.ventouxlabs.netlens.core.data.model.WifiSurveySessionEntity
import com.ventouxlabs.netlens.feature.wifi.engine.ComparedSpot
import com.ventouxlabs.netlens.feature.wifi.engine.SurveyApComparison
import com.ventouxlabs.netlens.feature.wifi.engine.SurveyComparison
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class WifiReportDialogTest {
    @get:Rule val rule = createComposeRule()
    private val context get() = ApplicationProvider.getApplicationContext<Context>()
    private fun button(id: Int) = rule.onNodeWithText(context.getString(id))

    @Test
    fun comparisonNamesAreFlattenedAndIsolatedWithoutServingIdentifiers() {
        val older = WifiSurveySessionEntity(1, "Office\n\u202eEast", "secret", 10, 20)
        val comparison = SurveyComparison(
            older, older.copy(id = 2, name = "Later", startedAt = 30),
            listOf(ComparedSpot("Step\nOne", -61, -68, SurveyApComparison.UNKNOWN)), 1, 2,
        )
        val report = comparisonText(context.resources, comparison)
        assertTrue(report.contains("\u2068Office East\u2069"))
        assertTrue(report.lines().contains("Step One"))
        assertTrue(report.contains(context.getString(R.string.wifi_survey_compare_signal, -61, -68, -7)))
        assertTrue(report.contains(context.getString(R.string.wifi_survey_compare_unknown_ap)))
        assertTrue(report.contains(context.resources.getQuantityString(R.plurals.wifi_survey_compare_duplicates, 1, 1)))
        assertTrue(report.contains(context.resources.getQuantityString(R.plurals.wifi_survey_compare_unmatched, 2, 2)))
        assertFalse(report.contains("secret"))
    }

    @Test
    fun copyUsesSelectedPreviewWithoutWritingAFileOrOfferingFreeShare() {
        val csv = "a,b\r\n1,2"
        rule.setContent { WifiReportDialog("Preview", csv, "Plain text") {} }
        rule.onNodeWithText("Plain text").assertExists()
        button(R.string.wifi_report_share).assertDoesNotExist()
        button(R.string.wifi_export_show_csv).performClick()
        rule.onNodeWithText(csv).assertExists()
        button(R.string.wifi_report_copy).performClick()
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        assertEquals(csv, clipboard.primaryClip!!.getItemAt(0).text.toString())
        assertTrue(File(context.cacheDir, "wifi-reports").listFiles().isNullOrEmpty())
    }

    @Test
    @Suppress("DEPRECATION")
    fun proShareUsesThePreviewedCsv() {
        val entitlement = object : ProStatus {
            override val isPro = MutableStateFlow(true)
            override fun launchPurchase(activity: Activity) = Unit
        }
        val csv = "ssid,dbm\r\nCafé,-60"
        rule.setContent {
            CompositionLocalProvider(LocalProStatus provides entitlement) {
                WifiReportDialog("Wi-Fi", csv) {}
            }
        }
        rule.onNodeWithText(csv).assertExists()
        button(R.string.wifi_report_share).performClick()
        val application = shadowOf(context as Application)
        rule.waitUntil(5_000) { application.peekNextStartedActivity() != null }
        val chooser = application.nextStartedActivity
        val send = requireNotNull(chooser.getParcelableExtra<Intent>(Intent.EXTRA_INTENT))
        assertEquals(Intent.ACTION_SEND, send.action)
        assertEquals("text/csv", send.type)
        assertEquals(Intent.FLAG_GRANT_READ_URI_PERMISSION, send.flags)
        val uri = send.clipData!!.getItemAt(0).uri!!
        assertEquals("content", uri.scheme)
        assertEquals("${context.packageName}.wifi.reports", uri.authority)
        assertEquals(uri, send.extras!!.get(Intent.EXTRA_STREAM))
        // Keep both sends in the same cache directory, as on a device. FileProvider
        // caches its root by authority while Robolectric changes directories per test.
        val next = runBlocking { wifiCsvIntent(context, "Preview", "different") }
        assertFalse(uri == next.clipData!!.getItemAt(0).uri)
        assertEquals(csv, context.contentResolver.openInputStream(uri)!!.bufferedReader().use { it.readText() })
    }
}
