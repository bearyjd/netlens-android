package com.ventouxlabs.netlens.core.scan

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.ventouxlabs.netlens.core.data.model.KnownDeviceEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NewDeviceNotifierImplTest {
    private lateinit var app: Application
    private lateinit var manager: NotificationManager
    private lateinit var notifier: NewDeviceNotifierImpl

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        manager = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        notifier = NewDeviceNotifierImpl(app)
    }

    private fun device(id: Long, name: String?, vendor: String? = "Acme", ip: String = "10.0.0.$id") =
        KnownDeviceEntity(id = id, macAddress = null, ip = ip, hostname = name, vendor = vendor, firstSeen = 1, lastSeen = 1)

    /** Names are wrapped in first-strong isolates so a right-to-left name cannot reorder the sentence. */
    private fun iso(text: String) = "\u2068$text\u2069"

    private fun posted() = shadowOf(manager).allNotifications
    private fun Notification.title() = extras.getCharSequence(Notification.EXTRA_TITLE).toString()
    private fun Notification.lines() = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES).orEmpty().map { it.toString() }

    @Test
    fun `one device keeps the single-device wording`() {
        notifier.notifyNew(listOf(device(1, "printer")))

        val n = posted().single()
        assertEquals(app.getString(R.string.lanscan_notification_new_device_title), n.title())
        assertEquals("${iso("printer")} (${iso("Acme")})", n.extras.getCharSequence(Notification.EXTRA_TEXT).toString())
    }

    @Test
    fun `several devices give one notification with a count title and a capped list`() {
        notifier.notifyNew((1L..7L).map { device(it, "dev$it") })

        val n = posted().single()
        assertEquals("7 new devices detected", n.title())
        val lines = n.lines()
        assertEquals(NewDeviceNotifierImpl.MAX_LISTED_NAMES + 1, lines.size)
        assertEquals("${iso("dev1")} (${iso("Acme")})", lines.first())
        assertEquals("+3 more", lines.last())
    }

    @Test
    fun `no more line when everything fits`() {
        notifier.notifyNew((1L..NewDeviceNotifierImpl.MAX_LISTED_NAMES.toLong()).map { device(it, "d$it") })

        assertFalse(posted().single().lines().any { it.contains("more") })
    }

    @Test
    fun `hostile names are flattened and cannot forge a line or direction`() {
        val forged = device(1, "good\nSECURITY ALERT: tap here\r\n\u202Eevil\u200B\u0000")
        val long = device(2, "x".repeat(500), vendor = "v".repeat(500))
        val blank = device(3, "\n\u200B", vendor = "\u202E")
        notifier.notifyNew(listOf(forged, long, blank))

        val lines = posted().single().lines()
        assertEquals(3, lines.size)
        lines.forEach { line ->
            assertFalse(line, line.any { it == '\n' || it == '\r' || it == '\u0000' || it == '\u202E' || it == '\u200B' })
            // Name and vendor are each capped, so the whole line stays bounded.
            assertTrue(line, line.length <= 2 * (NewDeviceNotifierImpl.MAX_NAME_LENGTH + 1) + 8)
        }
        assertEquals("${iso("good SECURITY ALERT: tap here evil")} (${iso("Acme")})", lines[0])
        // A blank name falls back to the IP, a blank vendor to the unknown-vendor text.
        assertEquals("${iso("10.0.0.3")} (Unknown vendor)", lines[2])
    }

    @Test
    fun `a right-to-left name is isolated so it cannot reorder the line around it`() {
        notifier.notifyNew(listOf(device(1, "\u05D3\u05E0\u05D4"), device(2, "plain")))

        val first = posted().single().lines().first()
        assertEquals("\u2068\u05D3\u05E0\u05D4\u2069 (\u2068Acme\u2069)", first)
    }

    @Test
    fun `a name is never cut inside a surrogate pair`() {
        val emoji = "😀"
        notifier.notifyNew(listOf(device(1, "a".repeat(NewDeviceNotifierImpl.MAX_NAME_LENGTH - 1) + emoji), device(2, "b")))

        val first = posted().single().lines().first()
        assertTrue(first.none { Character.isHighSurrogate(it) })
    }

    @Test
    fun `a later run replaces the earlier notification`() {
        notifier.notifyNew(listOf(device(1, "a"), device(2, "b")))
        notifier.notifyNew(listOf(device(3, "c"), device(4, "d"), device(5, "e")))

        val n = posted().single()
        assertEquals("3 new devices detected", n.title())
    }

    @Test
    fun `tapping opens the devices screen`() {
        notifier.notifyNew(listOf(device(1, "a"), device(2, "b")))

        val intent = shadowOf(posted().single().contentIntent).savedIntent
        assertEquals("netlens://feature/devices", intent.data.toString())
        assertEquals(app.packageName, intent.`package`)
    }

    @Test
    fun `the channel is unchanged`() {
        notifier.notifyNew(listOf(device(1, "a")))

        val channel = manager.getNotificationChannel("new_device_detected")
        assertNotNull(channel)
        assertEquals(NotificationManager.IMPORTANCE_DEFAULT, channel.importance)
        assertEquals("new_device_detected", NewDeviceNotifierImpl.CHANNEL_ID)
    }

    @Test
    fun `without the notification permission nothing is posted`() {
        shadowOf(app).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)

        notifier.notifyNew(listOf(device(1, "a"), device(2, "b")))

        assertTrue(posted().isEmpty())
    }
}
