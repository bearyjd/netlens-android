package com.ventouxlabs.netlens.navigation

import android.content.Context
import android.database.sqlite.SQLiteException
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.ventouxlabs.netlens.MainActivity
import com.ventouxlabs.netlens.core.data.NetLensDatabase
import com.ventouxlabs.netlens.core.data.model.KnownDeviceEntity
import com.ventouxlabs.netlens.core.data.model.WolHistoryEntry
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A saved device or History entry opens its tool filled in, through the real nav host and Hilt graph. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp")
class SavedItemNavigationTest {
    @get:Rule val rule = createComposeRule()

    /**
     * Written before any screen reads the same file. The app prunes old rows in the background when it
     * starts, so the file can be locked for a moment: try again rather than fail.
     */
    private fun seed(block: suspend NetLensDatabase.() -> Unit) {
        val context = ApplicationProvider.getApplicationContext<Context>()
        var attempt = 0
        while (true) {
            val db = Room.databaseBuilder(context, NetLensDatabase::class.java, "netlens.db").build()
            try {
                return runBlocking { db.block() }
            } catch (e: SQLiteException) {
                if (++attempt == 5) throw e
                Thread.sleep(200)
            } finally {
                db.close()
            }
        }
    }

    private fun open(route: String, block: () -> Unit) {
        // Created but never shown, for the reason WolPrefillNavigationTest gives.
        Robolectric.buildActivity(MainActivity::class.java).use { host ->
            val activity = host.create().get()
            lateinit var nav: NavHostController
            rule.setContent {
                CompositionLocalProvider(LocalContext provides activity) {
                    nav = rememberNavController()
                    NetLensNavHost(nav, shareChooser = {})
                }
            }
            rule.runOnIdle { nav.navigate(route) }
            block()
        }
    }

    private fun waitFor(matcher: SemanticsMatcher) =
        rule.waitUntil(10_000) { rule.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }

    private fun openDeviceAndTap(action: String) {
        waitFor(hasText("Backup box"))
        rule.onNodeWithText("Backup box").performClick()
        waitFor(hasText(action))
        rule.onNodeWithText(action).performScrollTo().performClick()
    }

    private fun seedDevice() = seed {
        knownDeviceDao().insertIfNew(
            KnownDeviceEntity(
                macAddress = "aa:bb:cc:dd:ee:10",
                hostname = "nas",
                ip = "192.168.1.20",
                vendor = null,
                customName = "Backup box",
            ),
        )
    }

    @Test
    fun checkPortsOpensPortScanWithTheDevicesAddress() {
        seedDevice()
        open("devices") {
            openDeviceAndTap("Check ports")
            waitFor(hasSetTextAction() and hasText("192.168.1.20"))
        }
    }

    @Test
    fun wakeOpensWakeOnLanWithTheDevicesMac() {
        seedDevice()
        open("devices") {
            openDeviceAndTap("Wake")
            waitFor(hasSetTextAction() and hasText("AA:BB:CC:DD:EE:10"))
            waitFor(hasSetTextAction() and hasText("255.255.255.255"))
        }
    }

    @Test
    fun reRunningAWakeRestoresItsBroadcastAddress() {
        seed { wolHistoryDao().insert(WolHistoryEntry(mac = "AA:BB:CC:DD:EE:10", broadcastIp = "192.168.1.255")) }
        open("history") {
            waitFor(hasText("AA:BB:CC:DD:EE:10"))
            rule.onNodeWithText("AA:BB:CC:DD:EE:10").performClick()
            waitFor(hasText("Re-run"))
            rule.onNodeWithText("Re-run").performScrollTo().performClick()
            waitFor(hasSetTextAction() and hasText("AA:BB:CC:DD:EE:10"))
            waitFor(hasSetTextAction() and hasText("192.168.1.255"))
        }
    }
}
