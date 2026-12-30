package com.example.data.remote

import android.content.Context
import com.example.R
import com.example.data.model.ADMIN_EMAIL
import com.example.data.model.DeviceRecord
import com.example.data.model.SyncedMessage
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class FirestoreRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    suspend fun ensureUserProfile(user: FirebaseUser): Result<UserProfile> {
        val docPath = "users/${user.uid}"
        return try {
            val uid = user.uid
            val email = user.email.orEmpty().trim().ifEmpty { "unknown@user.local" }.take(200)
            val displayName = user.displayName.orEmpty().trim()
                .ifEmpty { email.substringBefore("@") }
                .take(120)
            val docRef = db.collection("users").document(uid)
            val snapshot = docRef.get().await()
            if (!snapshot.exists()) {
                val role = if (
                    email.equals(ADMIN_EMAIL, ignoreCase = true) && user.isEmailVerified
                ) UserRole.ADMIN.value else UserRole.DEVICE_USER.value

                val payload = mapOf(
                    "uid" to uid,
                    "email" to email,
                    "displayName" to displayName,
                    "role" to role,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
                Result.success(
                    UserProfile(
                        id = uid,
                        uid = uid,
                        email = email,
                        displayName = displayName,
                        role = role
                    )
                )
            } else {
                docRef.update(
                    mapOf(
                        "displayName" to displayName,
                        "email" to email,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                val loaded = snapshot.toObject(
                    UserProfile::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ) ?: UserProfile(id = uid, uid = uid, email = email, displayName = displayName)
                Result.success(loaded)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        val uid = requireUserId()
        if (uid != userId) return@flow
        val path = "users/$userId"
        emitAll(
            db.collection("users").document(userId)
                .snapshots()
                .map { snap ->
                    snap.toObject(
                        UserProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == userId) {
                        handleFirestoreError(fsError ?: error, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun registerOrHeartbeatDevice(
        userId: String,
        userEmail: String,
        deviceId: String,
        deviceName: String,
        syncEnabled: Boolean
    ): Result<Unit> {
        val safeDeviceId = sanitizeId(deviceId)
        val safeName = deviceName.trim().ifEmpty { "Android Device" }.take(100)
        val safeEmail = userEmail.trim().ifEmpty { "device@user.local" }.take(200)
        val docPath = "devices/$safeDeviceId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }
            val docRef = db.collection("devices").document(safeDeviceId)
            val existing = docRef.get().await()
            if (!existing.exists()) {
                val payload = mapOf(
                    "deviceId" to safeDeviceId,
                    "userId" to uid,
                    "userEmail" to safeEmail,
                    "deviceName" to safeName,
                    "platform" to "android",
                    "syncEnabled" to syncEnabled,
                    "revoked" to false,
                    "messageCount" to 0L,
                    "lastSeen" to FieldValue.serverTimestamp(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            } else {
                val ownerUid = existing.getString("userId").orEmpty()
                if (ownerUid != uid) {
                    return Result.failure(IllegalStateException("Device ID belongs to another account."))
                }
                docRef.update(
                    mapOf(
                        "deviceName" to safeName,
                        "syncEnabled" to syncEnabled,
                        "lastSeen" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateDeviceSyncEnabled(deviceId: String, enabled: Boolean): Result<Unit> {
        val safeId = sanitizeId(deviceId)
        val docPath = "devices/$safeId"
        return try {
            requireUserId()
            db.collection("devices").document(safeId).update(
                mapOf(
                    "syncEnabled" to enabled,
                    "lastSeen" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun renameDevice(deviceId: String, newName: String): Result<Unit> {
        val safeId = sanitizeId(deviceId)
        val cleanName = newName.trim().take(100)
        if (cleanName.isEmpty()) return Result.failure(IllegalArgumentException("Device name cannot be empty"))
        val docPath = "devices/$safeId"
        return try {
            requireUserId()
            db.collection("devices").document(safeId).update(
                mapOf(
                    "deviceName" to cleanName,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    fun observeMyDevices(userId: String): Flow<List<DeviceRecord>> = flow {
        val uid = requireUserId()
        if (uid != userId) return@flow
        emitAll(
            db.collection("devices")
                .whereEqualTo("userId", userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        DeviceRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.lastSeen?.toDate()?.time ?: 0L }
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == userId) {
                        handleFirestoreError(fsError ?: error, OperationType.LIST, "devices")
                    }
                    throw error
                }
        )
    }

    fun observeAllDevices(): Flow<List<DeviceRecord>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("devices")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        DeviceRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.lastSeen?.toDate()?.time ?: 0L }
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsError ?: error, OperationType.LIST, "devices")
                    }
                    throw error
                }
        )
    }

    fun observeAllMessages(): Flow<List<SyncedMessage>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("messages")
                .orderBy("receivedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        SyncedMessage::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsError ?: error, OperationType.LIST, "messages")
                    }
                    throw error
                }
        )
    }

    suspend fun uploadSmsMessage(
        userId: String,
        deviceId: String,
        deviceName: String,
        messageId: String,
        sender: String,
        body: String,
        receivedAtMillis: Long,
        sourceApp: String = "SMS",
        packageName: String = "sms"
    ): Result<Unit> {
        val safeMsgId = sanitizeId(messageId)
        val safeDevId = sanitizeId(deviceId)
        val safeDevName = deviceName.trim().ifEmpty { "Android Device" }.take(100)
        val safeSender = sender.trim().ifEmpty { "Unknown" }.take(64)
        val safeBody = body.take(5000).ifEmpty { " " }
        val safeReceived = if (receivedAtMillis > 0L) receivedAtMillis else System.currentTimeMillis()
        val safeSourceApp = sourceApp.trim().ifEmpty { "SMS" }.take(64)
        val safePackageName = packageName.trim().ifEmpty { "sms" }.take(128)
        val msgPath = "messages/$safeMsgId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }
            val msgRef = db.collection("messages").document(safeMsgId)
            val devRef = db.collection("devices").document(safeDevId)

            val payload = mapOf(
                "messageId" to safeMsgId,
                "deviceId" to safeDevId,
                "deviceName" to safeDevName,
                "userId" to uid,
                "sender" to safeSender,
                "body" to safeBody,
                "receivedAt" to safeReceived,
                "syncedAt" to FieldValue.serverTimestamp(),
                "readStatus" to "unread",
                "sourceApp" to safeSourceApp,
                "packageName" to safePackageName
            )
            // Write message (create-only for non-admin guarantees server-side integrity)
            msgRef.set(payload).await()
            // Update device heartbeat and synced counter (non-fatal if counter update transiently fails)
            try {
                devRef.update(
                    mapOf(
                        "messageCount" to FieldValue.increment(1L),
                        "lastSeen" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Message is already durably created; counter will catch up on next heartbeat.
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, msgPath)
            Result.failure(e)
        }
    }

    suspend fun getDeviceRevokedState(deviceId: String): Result<Pair<Boolean, Boolean>> {
        val safeId = sanitizeId(deviceId)
        val docPath = "devices/$safeId"
        return try {
            requireUserId()
            val snap = db.collection("devices").document(safeId).get().await()
            if (!snap.exists()) {
                return Result.success(false to false)
            }
            val syncEnabled = snap.getBoolean("syncEnabled") ?: false
            val revoked = snap.getBoolean("revoked") ?: false
            Result.success(syncEnabled to revoked)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, docPath)
            Result.failure(e)
        }
    }

    suspend fun adminSetDeviceRevoked(deviceId: String, revoked: Boolean): Result<Unit> {
        val safeId = sanitizeId(deviceId)
        val docPath = "devices/$safeId"
        return try {
            requireUserId()
            db.collection("devices").document(safeId).update(
                mapOf(
                    "revoked" to revoked,
                    "syncEnabled" to !revoked,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun adminMarkMessageRead(messageId: String, read: Boolean): Result<Unit> {
        val safeId = sanitizeId(messageId)
        val docPath = "messages/$safeId"
        return try {
            requireUserId()
            db.collection("messages").document(safeId).update(
                mapOf("readStatus" to if (read) "read" else "unread")
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun adminDeleteMessage(messageId: String): Result<Unit> {
        val safeId = sanitizeId(messageId)
        val docPath = "messages/$safeId"
        return try {
            requireUserId()
            db.collection("messages").document(safeId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteMyDevice(deviceId: String): Result<Unit> {
        val safeId = sanitizeId(deviceId)
        val docPath = "devices/$safeId"
        return try {
            requireUserId()
            db.collection("devices").document(safeId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    private fun sanitizeId(raw: String): String =
        raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(128).ifEmpty { "invalid_id" }
}
