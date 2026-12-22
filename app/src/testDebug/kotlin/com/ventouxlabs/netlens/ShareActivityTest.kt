package com.ventouxlabs.netlens

import android.content.Context
import android.content.Intent
import android.os.Looper
import androidx.core.os.bundleOf
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ShareActivityTest {
    @Test
    fun navigationNeverReceivesTheMainActivitysSenderExtras() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val crafted = Intent(context, MainActivity::class.java)
            .putExtra("android-support-nav:controller:deepLinkIds", intArrayOf(1))
            .putExtra("android-support-nav:controller:deepLinkExtras", bundleOf("broadcast" to "203.0.113.5"))
        Robolectric.buildActivity(MainActivity::class.java, crafted).use { controller ->
            val activity = controller.create().get()
            assertNull(activity.intent.extras)
            controller.newIntent(crafted)
            assertNull(activity.intent.extras)
        }
        shadowOf(Looper.getMainLooper()).idle()
    }

    @Test
    fun onlyPlainTextResolvesAndNavigationNeverReceivesSenderExtras() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val send = Intent(Intent.ACTION_SEND).setPackage(context.packageName)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_TEXT, "https://example.org/private")
            .putExtra("android-support-nav:controller:deepLinkIds", intArrayOf(1, 2))
            .putExtra("run", true)
        val manager = context.packageManager
        assertEquals(ShareActivity::class.java.name, send.resolveActivity(manager)?.className)
        assertNull(Intent(send).setType("image/png").resolveActivity(manager))
        assertNull(Intent(send).setAction(Intent.ACTION_SEND_MULTIPLE).resolveActivity(manager))

        Robolectric.buildActivity(ShareActivity::class.java, send).use { controller ->
            // onCreate clears the intent. Attaching a real Compose window outside a Compose
            // rule here can leave later Robolectric tests waiting for frames indefinitely.
            val activity = controller.create().get()
            assertNull(activity.intent.extras)
            assertNull(activity.intent.data)
        }
        // Run after WolPrefillNavigationTest in one JVM, this test otherwise leaves later Compose
        // tests never idle: finish whatever the activity posted before the looper is reset.
        shadowOf(Looper.getMainLooper()).idle()
    }
}
