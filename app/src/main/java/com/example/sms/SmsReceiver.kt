package com.example.sms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import android.util.Log
import com.example.data.local.LocalSmsEntity
import com.example.data.local.LocalSyncStatus
import com.example.data.local.MessageIdGenerator
import com.example.data.local.SmsSyncDatabase
import com.example.data.preferences.AppPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Receives incoming SMS messages (including multipart Arabic/French/English Unicode SMS).
 * Syncs automatically by default when enabled; if paused by user or revoked by admin
 * (syncEnabled is false), messages stay LOCAL_ONLY and are never uploaded to Firebase.
 */
class SmsReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION &&
            action != Telephony.Sms.Intents.SMS_DELIVER_ACTION
        ) {
            return
        }

        val pendingResult = goAsync()
        val appContext = context.applicationContext
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        scope.launch {
            try {
                val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent)
                if (messages.isNullOrEmpty()) return@launch

                // Group multipart SMS fragments by originating address so long AR/FR/EN messages reassemble cleanly
                val grouped = LinkedHashMap<String, MutableList<Pair<Long, String>>>()
                for (sms in messages) {
                    val sender = sms.displayOriginatingAddress ?: sms.originatingAddress ?: "Unknown"
                    val bodyPart = sms.displayMessageBody ?: sms.messageBody ?: ""
                    val timestamp = sms.timestampMillis.takeIf { it > 0L } ?: System.currentTimeMillis()
                    grouped.getOrPut(sender) { mutableListOf() }.add(timestamp to bodyPart)
                }

                val prefs = AppPreferences(appContext)
                val activeUid = try {
                    com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.uid
                } catch (_: Exception) {
                    null
                }
                val deviceId = prefs.getOrCreateDeviceId(activeUid)
                val deviceName = prefs.getDeviceName()
                val syncEnabled = prefs.isSyncEnabled()
                val dao = SmsSyncDatabase.getInstance(appContext).localSmsDao()

                var queuedForSync = false
                for ((sender, parts) in grouped) {
                    val fullBody = parts.joinToString(separator = "") { it.second }.trim()
                    if (fullBody.isEmpty()) continue
                    val earliestTimestamp = parts.minOf { it.first }
                    val messageId = MessageIdGenerator.generate(
                        deviceId = deviceId,
                        sender = sender,
                        body = fullBody,
                        receivedAtMillis = earliestTimestamp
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
                            sender = sender.take(64),
                            body = fullBody.take(5000),
                            receivedAt = earliestTimestamp,
                            syncStatus = initialStatus
                        )
                    )
                    if (inserted != -1L && syncEnabled) {
                        queuedForSync = true
                    }
                }

                if (queuedForSync) {
                    SmsSyncWorker.enqueue(appContext)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error processing incoming SMS", e)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        private const val TAG = "SmsReceiver"
    }
}
