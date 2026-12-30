package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

const val ADMIN_EMAIL = "tiktokamadou2000@gmail.com"

enum class UserRole(val value: String) {
    ADMIN("ADMIN"),
    DEVICE_USER("DEVICE_USER");

    companion object {
        fun fromRaw(raw: String?): UserRole =
            entries.firstOrNull { it.value == raw } ?: DEVICE_USER
    }
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val uid: String = "",
    val email: String = "",
    val displayName: String = "",
    val role: String = UserRole.DEVICE_USER.value,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val userRole: UserRole get() = UserRole.fromRaw(role)
}

@Keep
@IgnoreExtraProperties
data class DeviceRecord(
    @DocumentId val id: String = "",
    val deviceId: String = "",
    val userId: String = "",
    val userEmail: String = "",
    val deviceName: String = "",
    val platform: String = "android",
    val syncEnabled: Boolean = false,
    val revoked: Boolean = false,
    val messageCount: Long = 0L,
    @ServerTimestamp val lastSeen: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun isOnline(nowMillis: Long = System.currentTimeMillis()): Boolean {
        val lastMillis = lastSeen?.toDate()?.time ?: return false
        return (nowMillis - lastMillis) < ONLINE_THRESHOLD_MS
    }

    companion object {
        const val ONLINE_THRESHOLD_MS = 5 * 60 * 1000L // 5 minutes
    }
}

@Keep
@IgnoreExtraProperties
data class SyncedMessage(
    @DocumentId val id: String = "",
    val messageId: String = "",
    val deviceId: String = "",
    val deviceName: String = "",
    val userId: String = "",
    val sender: String = "",
    val body: String = "",
    val receivedAt: Long = 0L,
    @ServerTimestamp val syncedAt: Timestamp? = null,
    val readStatus: String = "unread",
    val sourceApp: String = "SMS",
    val packageName: String = "sms"
) {
    val isUnread: Boolean get() = readStatus != "read"
    val displaySourceApp: String get() = sourceApp.ifBlank { "SMS" }
}
