package com.example.sms

import android.app.Notification
import android.os.Build
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import com.example.data.local.LocalSmsEntity
import com.example.data.local.LocalSyncStatus
import com.example.data.local.MessageIdGenerator
import com.example.data.local.SmsSyncDatabase
import com.example.data.preferences.AppPreferences
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Official Android NotificationListenerService that captures incoming chat/message notifications
 * from WhatsApp and other messaging apps once the user explicitly enables Notification Access
 * in Android System Settings.
 *
 * Ignores ongoing notifications, group summaries, system chrome, and SMS Sync's own alerts.
 */
class MessageNotificationListenerService : NotificationListenerService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val statusBarNotification = sbn ?: return
        val pkg = statusBarNotification.packageName ?: return
        if (pkg == packageName) return

        val notification = statusBarNotification.notification ?: return
        val flags = notification.flags
        // Skip persistent/ongoing alerts, progress bars, local-only system alerts, and group summaries
        if ((flags and Notification.FLAG_ONGOING_EVENT) != 0) return
        if ((flags and Notification.FLAG_GROUP_SUMMARY) != 0) return
        if ((flags and Notification.FLAG_LOCAL_ONLY) != 0) return

        val knownLabel = KNOWN_MESSAGING_APPS[pkg]
        val isMessageCategory = notification.category == Notification.CATEGORY_MESSAGE
        if (knownLabel == null && !isMessageCategory) return

        val extras = notification.extras ?: return
        val extracted = extractSenderAndBody(extras) ?: return
        val sender = extracted.first.trim().ifEmpty { knownLabel ?: pkg }.take(64)
        val body = extracted.second.trim().take(5000)
        if (body.isEmpty() || isNoiseSummary(body)) return

        val sourceApp = (knownLabel ?: resolveAppLabel(pkg)).trim().ifEmpty { "App" }.take(64)
        val postedAt = statusBarNotification.postTime.takeIf { it > 0L } ?: System.currentTimeMillis()
        val appContext = applicationContext

        serviceScope.launch {
            try {
                val prefs = AppPreferences(appContext)
                val activeUid = try {
                    FirebaseAuth.getInstance().currentUser?.uid
                } catch (_: Exception) {
                    null
                }
                val deviceId = prefs.getOrCreateDeviceId(activeUid)
                val deviceName = prefs.getDeviceName()
                val syncEnabled = prefs.isSyncEnabled()
                val dao = SmsSyncDatabase.getInstance(appContext).localSmsDao()

                val messageId = MessageIdGenerator.generate(
                    deviceId = deviceId,
                    sender = "$sourceApp:$sender",
                    body = body,
                    receivedAtMillis = postedAt
                )
                val initialStatus = if (syncEnabled) {
                    LocalSyncStatus.PENDING.value
                } else {
                    LocalSyncStatus.LOCAL_ONLY.value
                }

                val inserted = dao.insertIgnore(
                    LocalSmsEntity(
                        messageId = messageId,
                        deviceId = deviceId,
                        deviceName = deviceName,
                        sender = sender,
                        body = body,
                        receivedAt = postedAt,
                        syncStatus = initialStatus,
                        sourceApp = sourceApp,
                        packageName = pkg.take(128)
                    )
                )
                if (inserted != -1L && syncEnabled) {
                    SmsSyncWorker.enqueue(appContext)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to process message notification from $pkg", e)
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
    }

    private fun extractSenderAndBody(extras: Bundle): Pair<String, String>? {
        val convTitle = extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString()?.trim().orEmpty()
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()

        // Prefer structured MessagingStyle last message when available
        val messagesArray = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            extras.getParcelableArray(Notification.EXTRA_MESSAGES, Bundle::class.java)
        } else {
            @Suppress("DEPRECATION")
            extras.getParcelableArray(Notification.EXTRA_MESSAGES)
                ?.mapNotNull { it as? Bundle }
                ?.toTypedArray()
        }
        val lastBundle = messagesArray?.lastOrNull()
        val styledSender = lastBundle?.getCharSequence("sender")?.toString()?.trim().orEmpty()
        val styledText = lastBundle?.getCharSequence("text")?.toString()?.trim().orEmpty()

        val finalBody = when {
            styledText.isNotEmpty() -> styledText
            bigText.isNotEmpty() -> bigText
            text.isNotEmpty() -> text
            else -> return null
        }

        val finalSender = when {
            convTitle.isNotEmpty() && styledSender.isNotEmpty() && convTitle != styledSender ->
                "$convTitle • $styledSender"
            styledSender.isNotEmpty() -> styledSender
            convTitle.isNotEmpty() -> convTitle
            title.isNotEmpty() -> title
            else -> ""
        }

        return finalSender to finalBody
    }

    private fun isNoiseSummary(body: String): Boolean {
        val lower = body.lowercase()
        return lower == "checking for new messages" ||
            lower == "checking for messages" ||
            lower == "incoming voice call" ||
            lower == "ongoing voice call" ||
            lower == "incoming video call" ||
            lower == "ongoing video call" ||
            lower.matches(Regex("^\\d+\\s+new\\s+messages?$")) ||
            lower.matches(Regex("^\\d+\\s+messages?\\s+from\\s+\\d+\\s+chats?$"))
    }

    private fun resolveAppLabel(pkg: String): String = try {
        val appInfo = packageManager.getApplicationInfo(pkg, 0)
        packageManager.getApplicationLabel(appInfo).toString()
    } catch (_: Exception) {
        pkg.substringAfterLast('.').replaceFirstChar { it.uppercase() }
    }

    companion object {
        private const val TAG = "MsgNotifListener"

        private val KNOWN_MESSAGING_APPS = mapOf(
            "com.whatsapp" to "WhatsApp",
            "com.whatsapp.w4b" to "WhatsApp Business",
            "org.telegram.messenger" to "Telegram",
            "org.telegram.messenger.web" to "Telegram",
            "org.thunderdog.challegram" to "Telegram X",
            "com.facebook.orca" to "Messenger",
            "com.facebook.mlite" to "Messenger Lite",
            "com.instagram.android" to "Instagram",
            "com.viber.voip" to "Viber",
            "org.thoughtcrime.securesms" to "Signal",
            "com.snapchat.android" to "Snapchat",
            "com.twitter.android" to "X",
            "com.google.android.apps.messaging" to "Messages",
            "com.discord" to "Discord"
        )
    }
}
