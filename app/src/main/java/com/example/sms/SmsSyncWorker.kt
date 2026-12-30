package com.example.sms

import android.content.Context
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.data.local.LocalSyncStatus
import com.example.data.local.SmsSyncDatabase
import com.example.data.preferences.AppPreferences
import com.example.data.remote.FirestoreRepository
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import java.util.concurrent.TimeUnit

/**
 * Reliable offline-first WorkManager job that uploads queued SMS messages to Cloud Firestore
 * when network connectivity is available, preserving original receivedAt timestamps.
 */
class SmsSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val prefs = AppPreferences(applicationContext)
        val syncEnabled = prefs.isSyncEnabled()
        if (!syncEnabled) {
            Log.i(TAG, "Sync is disabled by user; skipping upload.")
            return Result.success()
        }

        val currentUser = Firebase.auth.currentUser
        if (currentUser == null) {
            Log.w(TAG, "User not authenticated; retrying when signed in.")
            return Result.success()
        }

        val deviceId = prefs.getOrCreateDeviceId(currentUser.uid)
        val deviceName = prefs.getDeviceName()
        val repository = FirestoreRepository(applicationContext)
        val dao = SmsSyncDatabase.getInstance(applicationContext).localSmsDao()

        // Ensure device exists and check remote revocation status
        val statusResult = repository.getDeviceRevokedState(deviceId)
        val statusPair = statusResult.getOrNull()
        if (statusPair != null && statusPair.second) {
            Log.w(TAG, "Device has been revoked by admin; pausing local sync.")
            prefs.setSyncEnabled(false)
            return Result.success()
        }

        // Ensure the active user's device document exists and is enabled before uploading batch
        var deviceReady = false
        var hadTransientFailure = false
        for (batchIndex in 0 until MAX_BATCHES) {
            val pending = dao.getPendingBatch()
            if (pending.isEmpty()) break

            if (!deviceReady) {
                val regResult = repository.registerOrHeartbeatDevice(
                    userId = currentUser.uid,
                    userEmail = currentUser.email.orEmpty(),
                    deviceId = deviceId,
                    deviceName = deviceName,
                    syncEnabled = true
                )
                if (regResult.isFailure) {
                    val regErr = regResult.exceptionOrNull()?.localizedMessage.orEmpty()
                    Log.w(TAG, "Device registration failed before batch upload: $regErr")
                    return if (!regErr.contains("PERMISSION_DENIED", ignoreCase = true) && runAttemptCount < MAX_RETRIES) {
                        Result.retry()
                    } else {
                        Result.success()
                    }
                }
                deviceReady = true
            }

            var batchHadFailure = false
            for (entity in pending) {
                val uploadResult = repository.uploadSmsMessage(
                    userId = currentUser.uid,
                    deviceId = deviceId,
                    deviceName = entity.deviceName.ifBlank { deviceName },
                    messageId = entity.messageId,
                    sender = entity.sender,
                    body = entity.body,
                    receivedAtMillis = entity.receivedAt,
                    sourceApp = entity.sourceApp.ifBlank { "SMS" },
                    packageName = entity.packageName.ifBlank { "sms" }
                )
                if (uploadResult.isSuccess) {
                    dao.updateSyncState(
                        messageId = entity.messageId,
                        status = LocalSyncStatus.SYNCED.value,
                        syncedAtMillis = System.currentTimeMillis(),
                        lastError = null
                    )
                } else {
                    val errMsg = uploadResult.exceptionOrNull()?.localizedMessage ?: "Upload failed"
                    val isPermissionDenied = errMsg.contains("PERMISSION_DENIED", ignoreCase = true)
                    if (!isPermissionDenied) {
                        hadTransientFailure = true
                    }
                    batchHadFailure = true
                    dao.updateSyncState(
                        messageId = entity.messageId,
                        status = LocalSyncStatus.FAILED.value,
                        lastError = errMsg.take(200),
                        retryDelta = 1
                    )
                }
            }
            if (batchHadFailure) break
        }

        return if (hadTransientFailure && runAttemptCount < MAX_RETRIES) {
            Result.retry()
        } else {
            Result.success()
        }
    }

    companion object {
        private const val TAG = "SmsSyncWorker"
        private const val UNIQUE_WORK_NAME = "sms_sync_upload_queue"
        private const val MAX_RETRIES = 5
        private const val MAX_BATCHES = 5

        fun enqueue(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = OneTimeWorkRequestBuilder<SmsSyncWorker>()
                .setConstraints(constraints)
                .setBackoffCriteria(
                    BackoffPolicy.EXPONENTIAL,
                    30,
                    TimeUnit.SECONDS
                )
                .build()

            WorkManager.getInstance(context.applicationContext)
                .enqueueUniqueWork(
                    UNIQUE_WORK_NAME,
                    ExistingWorkPolicy.KEEP,
                    request
                )
        }
    }
}
