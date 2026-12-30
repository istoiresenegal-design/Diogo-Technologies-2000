package com.example.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.model.SyncedMessage
import com.example.data.preferences.AppLanguage
import com.example.ui.i18n.stringsFor

/**
 * Displays high-priority Android system notifications to the verified ADMIN account
 * whenever a new synchronized SMS arrives in Cloud Firestore.
 */
object AdminNotificationHelper {

    const val CHANNEL_ID = "admin_sms_alerts"
    const val EXTRA_OPEN_ADMIN_MESSAGES = "extra_open_admin_messages"
    private const val GROUP_KEY = "com.aistudio.smssync.ADMIN_SMS_GROUP"

    fun ensureChannel(context: Context, language: AppLanguage) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val strings = stringsFor(language)
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            strings.notifChannelName,
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = strings.notifChannelDesc
            enableVibration(true)
            setShowBadge(true)
        }
        manager.createNotificationChannel(channel)
    }

    fun hasNotificationPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun showNewMessageNotification(
        context: Context,
        message: SyncedMessage,
        language: AppLanguage
    ) {
        if (!hasNotificationPermission(context)) return
        ensureChannel(context, language)

        val strings = stringsFor(language)
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_ADMIN_MESSAGES, true)
        }
        val notifId = message.messageId.ifBlank { message.id }.hashCode()
        val pendingIntent = PendingIntent.getActivity(
            context,
            notifId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = buildString {
            append(strings.notifNewSmsTitle)
            append(" (")
            append(message.displaySourceApp)
            append("): ")
            append(message.sender.ifBlank { message.displaySourceApp })
            if (message.deviceName.isNotBlank()) {
                append(" • ")
                append(message.deviceName)
            }
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_sms)
            .setContentTitle(title)
            .setContentText(message.body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message.body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setAutoCancel(true)
            .setGroup(GROUP_KEY)
            .setContentIntent(pendingIntent)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(notifId, notification)
        } catch (_: SecurityException) {
            // Permission revoked between check and notify
        }
    }
}
