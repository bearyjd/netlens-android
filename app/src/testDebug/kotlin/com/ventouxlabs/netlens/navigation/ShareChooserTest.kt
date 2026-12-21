package com.ventouxlabs.netlens.navigation

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import com.ventouxlabs.netlens.R
import com.ventouxlabs.netlens.core.network.SharedHost
import com.ventouxlabs.netlens.sharedHost
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ShareChooserTest {
    @get:Rule val rule = createComposeRule()
    private val context get() = ApplicationProvider.getApplicationContext<Context>()

    private fun share() = Intent(Intent.ACTION_SEND).setType("text/plain")
        .putExtra(Intent.EXTRA_TEXT, "https://example.org:8443/secret?key=private")
        .putExtra("run", true)
        .putExtra("route", "ping")

    @Test
    fun onlyPlainSingleTextIsAccepted() {
        assertEquals(SharedHost("example.org", 8443), share().sharedHost())
        assertNull(share().setAction(Intent.ACTION_SEND_MULTIPLE).sharedHost())
        assertNull(share().setType("image/png").sharedHost())
        assertNull(share().putExtra(Intent.EXTRA_STREAM, Uri.EMPTY).sharedHost())
        assertNull(share().apply { clipData = ClipData.newRawUri("file", Uri.EMPTY) }.sharedHost())
        assertNull(share().apply {
            clipData = ClipData.newPlainText("text", "first").apply { addItem(ClipData.Item("second")) }
        }.sharedHost())
    }

    @Test
    fun browserPreviewNeverSuppliesTheDestination() {
        val preview = ClipData.newRawUri("preview", Uri.parse("content://preview.invalid/thumbnail"))
        val intent = share().apply { clipData = preview }
        assertEquals(SharedHost("example.org", 8443), intent.sharedHost())
        assertNull(Intent(intent).putExtra(Intent.EXTRA_STREAM, Uri.EMPTY).sharedHost())
        assertNull(Intent(intent).putExtra(Intent.EXTRA_TEXT, "invalid host").sharedHost())
        assertNull(Intent(intent).apply { removeExtra(Intent.EXTRA_TEXT) }.sharedHost())
        assertNull(share().apply { clipData = ClipData.newIntent("nested", Intent()) }.sharedHost())
        assertNull(share().apply {
            clipData = ClipData.newRawUri("other", Uri.parse("https://other.example"))
        }.sharedHost())
    }

    @Test
    fun receiptSelectionEditingAndRestorationNeverRun() {
        val requests = mutableListOf<ShareRun>()
        val restore = StateRestorationTester(rule)
        restore.setContent { ShareChooser(share().sharedHost(), { requests += it }, {}) }
        rule.onNodeWithText("example.org").assertExists()
        rule.onNodeWithText(context.getString(R.string.share_tls, "8443")).performClick()
        rule.onNode(hasSetTextAction()).performTextReplacement("other.example")
        restore.emulateSavedInstanceStateRestore()
        rule.onNodeWithText("other.example").assertExists()
        rule.onNodeWithText(context.getString(R.string.share_tls, "443")).assertExists()
        rule.runOnIdle { assertEquals(0, requests.size) }
        rule.onNodeWithText(context.getString(R.string.share_run)).performClick()
        rule.runOnIdle {
            val request = requests.single()
            assertEquals(ShareTool.Tls, request.tool)
            assertEquals("other.example", request.host)
            assertEquals("443", request.options)
        }
    }

    @Test
    fun invalidTextCannotStartOrLeakIntoTheField() {
        val rejected = share().putExtra(Intent.EXTRA_TEXT, "https://private@host").sharedHost()
        rule.setContent { ShareChooser(rejected, { error("Unexpected run") }, {}) }
        rule.onNodeWithText("private", substring = true).assertDoesNotExist()
        rule.onNodeWithText(context.getString(R.string.share_run)).assertIsNotEnabled()
    }
}
