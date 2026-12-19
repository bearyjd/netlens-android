package com.ventouxlabs.netlens.core.scan

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.ventouxlabs.netlens.core.data.model.KnownDeviceEntity
import com.ventouxlabs.netlens.core.network.DisplayText
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

interface NewDeviceNotifier {
    fun createChannel()

    /**
     * One system notification for [devices], the genuinely new rows of one scan (never a re-seen
     * device or a merge; never empty). A later call replaces an earlier notification instead of
     * stacking. Names, vendors and IPs are hostile network text.
     */
    fun notifyNew(devices: List<KnownDeviceEntity>)
}

@Singleton
class NewDeviceNotifierImpl @Inject constructor(
    @ApplicationContext private val context: Context,
) : NewDeviceNotifier {

    override fun createChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.lanscan_notification_channel_name),
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = context.getString(R.string.lanscan_notification_channel_desc)
        }
        context.getSystemService(NotificationManager::class.java)
            .createNotificationChannel(channel)
    }

    override fun notifyNew(devices: List<KnownDeviceEntity>) {
        if (devices.isEmpty()) return
        createChannel()
        val deepLink = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("netlens://feature/devices"),
        ).setPackage(context.packageName)
        val pendingIntent = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID,
            deepLink,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_new_device_notification)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
        if (devices.size == 1) {
            builder.setContentTitle(context.getString(R.string.lanscan_notification_new_device_title))
                .setContentText(describe(devices.single()))
        } else {
            val title = context.resources.getQuantityString(
                R.plurals.lanscan_notification_new_devices_title, devices.size, devices.size,
            )
            val shown = devices.take(MAX_LISTED_NAMES).map { describe(it) }
            val more = devices.size - shown.size
            val lines = if (more > 0) shown + context.getString(R.string.lanscan_notification_new_devices_more, more) else shown
            val style = NotificationCompat.InboxStyle().setBigContentTitle(title)
            lines.forEach { style.addLine(it) }
            builder.setContentTitle(title)
                .setContentText(lines.joinToString(", "))
                .setStyle(style)
                .setSubText(context.getString(R.string.lanscan_notification_new_devices_summary))
        }
        val notification = builder.build()

        if (ActivityCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        ) {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
        }
    }

    /** "name (vendor)" with every part flattened to one line and length-capped; hostile input. */
    private fun describe(device: KnownDeviceEntity): String {
        val name = cap(DisplayText.flatten(device.hostname)) ?: cap(DisplayText.flatten(device.ip)).orEmpty()
        val vendor = cap(DisplayText.flatten(device.vendor))?.let(::isolate)
            ?: context.getString(R.string.lanscan_notification_unknown_vendor)
        return context.getString(R.string.lanscan_notification_new_device_text, isolate(name), vendor)
    }

    /**
     * Wraps flattened network text so a right-to-left name cannot reorder the translated sentence
     * around it. After flatten, never before (see DisplayText.flatten).
     */
    private fun isolate(text: String): String = "\u2068$text\u2069"

    private fun cap(text: String?): String? {
        if (text == null || text.length <= MAX_NAME_LENGTH) return text
        // Never cut a surrogate pair in half.
        val end = if (Character.isHighSurrogate(text[MAX_NAME_LENGTH - 1])) MAX_NAME_LENGTH - 1 else MAX_NAME_LENGTH
        return text.substring(0, end).trimEnd() + "\u2026"
    }

    companion object {
        const val CHANNEL_ID = "new_device_detected"

        /** Fixed, so the next run's notification replaces this one instead of stacking. */
        const val NOTIFICATION_ID = 0x4e44 // "ND"
        const val MAX_LISTED_NAMES = 4
        const val MAX_NAME_LENGTH = 40
    }
}
