package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class LocalSyncStatus(val value: String) {
    PENDING("PENDING"),
    SYNCED("SYNCED"),
    FAILED("FAILED"),
    LOCAL_ONLY("LOCAL_ONLY");

    companion object {
        fun fromRaw(raw: String?): LocalSyncStatus =
            entries.firstOrNull { it.value == raw } ?: LOCAL_ONLY
    }
}

@Entity(tableName = "local_sms")
data class LocalSmsEntity(
    @PrimaryKey val messageId: String,
    val deviceId: String,
    val deviceName: String,
    val sender: String,
    val body: String,
    val receivedAt: Long,
    val syncStatus: String,
    val retryCount: Int = 0,
    val lastError: String? = null,
    val syncedAtMillis: Long? = null,
    val sourceApp: String = "SMS",
    val packageName: String = "sms"
)
