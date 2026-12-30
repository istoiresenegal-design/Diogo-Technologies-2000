package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface LocalSmsDao {

    @Query("SELECT * FROM local_sms ORDER BY receivedAt DESC")
    fun observeAllMessages(): Flow<List<LocalSmsEntity>>

    @Query("SELECT COUNT(*) FROM local_sms WHERE syncStatus IN ('PENDING', 'FAILED')")
    fun observePendingCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM local_sms WHERE syncStatus = 'SYNCED'")
    fun observeSyncedCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM local_sms WHERE syncStatus = 'FAILED'")
    fun observeFailedCount(): Flow<Int>

    @Query("SELECT * FROM local_sms WHERE syncStatus IN ('PENDING', 'FAILED') AND retryCount < 5 ORDER BY receivedAt ASC LIMIT 50")
    suspend fun getPendingBatch(): List<LocalSmsEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(entity: LocalSmsEntity): Long

    @Query("UPDATE local_sms SET syncStatus = :status, syncedAtMillis = :syncedAtMillis, lastError = :lastError, retryCount = retryCount + :retryDelta WHERE messageId = :messageId")
    suspend fun updateSyncState(
        messageId: String,
        status: String,
        syncedAtMillis: Long? = null,
        lastError: String? = null,
        retryDelta: Int = 0
    )

    @Query("UPDATE local_sms SET syncStatus = 'PENDING', lastError = NULL, retryCount = 0 WHERE messageId = :messageId")
    suspend fun markForSync(messageId: String)

    @Query("UPDATE local_sms SET syncStatus = 'PENDING', lastError = NULL, retryCount = 0 WHERE syncStatus = 'FAILED'")
    suspend fun retryAllFailed()

    @Query("DELETE FROM local_sms WHERE messageId = :messageId")
    suspend fun deleteById(messageId: String)
}
