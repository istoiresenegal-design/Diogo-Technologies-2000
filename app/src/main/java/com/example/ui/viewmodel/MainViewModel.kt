package com.example.ui.viewmodel

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.LocalSmsDao
import com.example.data.local.LocalSmsEntity
import com.example.data.local.LocalSyncStatus
import com.example.data.model.ADMIN_EMAIL
import com.example.data.model.DeviceRecord
import com.example.data.model.SyncedMessage
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.data.preferences.AppPreferences
import com.example.data.remote.FirestoreRepository
import com.example.notifications.AdminNotificationHelper
import com.example.sms.SmsSyncWorker
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(
    private val appContext: Context,
    private val repository: FirestoreRepository,
    private val preferences: AppPreferences,
    private val smsDao: LocalSmsDao,
    private val currentUserId: String
) : ViewModel() {

    private val _deviceId = MutableStateFlow("")
    val deviceId: StateFlow<String> = _deviceId.asStateFlow()

    private val _actionMessage = MutableStateFlow<String?>(null)
    val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

    private val _isAdminVerified = MutableStateFlow(
        Firebase.auth.currentUser?.let { user ->
            user.uid == currentUserId &&
                user.email.equals(ADMIN_EMAIL, ignoreCase = true) &&
                user.isEmailVerified
        } == true
    )
    val isAdmin: StateFlow<Boolean> = _isAdminVerified.asStateFlow()

    val userProfile: StateFlow<UiState<UserProfile?>> = repository.observeUserProfile(currentUserId)
        .map<UserProfile?, UiState<UserProfile?>> { profile ->
            val firebaseUser = Firebase.auth.currentUser
            val verifiedEmailAdmin = firebaseUser?.email.equals(ADMIN_EMAIL, ignoreCase = true) &&
                (firebaseUser?.isEmailVerified == true)
            _isAdminVerified.value = verifiedEmailAdmin || profile?.userRole == UserRole.ADMIN
            UiState.Success(profile)
        }
        .catch { error ->
            val fsError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            val root = fsError ?: error
            Log.w(TAG, "Failed observing profile", root)
            emit(UiState.Error(root.localizedMessage ?: "Failed to load profile"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), UiState.Loading)

    val myDevices: StateFlow<UiState<List<DeviceRecord>>> = repository.observeMyDevices(currentUserId)
        .map<List<DeviceRecord>, UiState<List<DeviceRecord>>> { UiState.Success(it) }
        .catch { error ->
            val fsError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            val root = fsError ?: error
            Log.w(TAG, "Failed observing my devices", root)
            emit(UiState.Error(root.localizedMessage ?: "Failed to load devices"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), UiState.Loading)

    // Admin-only streams: only subscribed after verifying admin status
    val adminDevices: StateFlow<UiState<List<DeviceRecord>>> = _isAdminVerified
        .flatMapLatest { isAdmin ->
            if (!isAdmin) flowOf<UiState<List<DeviceRecord>>>(UiState.Success(emptyList()))
            else repository.observeAllDevices()
                .map<List<DeviceRecord>, UiState<List<DeviceRecord>>> { UiState.Success(it) }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    emit(UiState.Error((fsError ?: error).localizedMessage ?: "Failed to load fleet"))
                }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), UiState.Loading)

    private val knownAdminMessageIds = HashSet<String>()
    private var hasLoadedInitialAdminMessages = false

    val adminMessages: StateFlow<UiState<List<SyncedMessage>>> = _isAdminVerified
        .flatMapLatest { isAdmin ->
            if (!isAdmin) {
                knownAdminMessageIds.clear()
                hasLoadedInitialAdminMessages = false
                flowOf<UiState<List<SyncedMessage>>>(UiState.Success(emptyList()))
            } else {
                repository.observeAllMessages()
                    .map<List<SyncedMessage>, UiState<List<SyncedMessage>>> { list ->
                        processAdminMessageAlerts(list)
                        UiState.Success(list)
                    }
                    .catch { error ->
                        val fsError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (fsError == null && error is CancellationException) throw error
                        emit(UiState.Error((fsError ?: error).localizedMessage ?: "Failed to load messages"))
                    }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), UiState.Loading)

    private suspend fun processAdminMessageAlerts(messages: List<SyncedMessage>) {
        if (!_isAdminVerified.value) return
        val language = preferences.getLanguage()
        val storedWatermark = preferences.getLastAdminAlertAt()

        if (!hasLoadedInitialAdminMessages) {
            hasLoadedInitialAdminMessages = true
            var maxSeen = storedWatermark
            val missedNew = mutableListOf<SyncedMessage>()
            for (msg in messages) {
                val key = msg.messageId.ifBlank { msg.id }
                if (key.isNotBlank()) knownAdminMessageIds.add(key)
                if (msg.receivedAt > maxSeen) maxSeen = msg.receivedAt
                if (storedWatermark > 0L && msg.receivedAt > storedWatermark && msg.isUnread) {
                    missedNew.add(msg)
                }
            }
            if (storedWatermark == 0L) {
                preferences.setLastAdminAlertAt(maxSeen.coerceAtLeast(System.currentTimeMillis()))
            } else if (missedNew.isNotEmpty()) {
                missedNew
                    .sortedByDescending { it.receivedAt }
                    .take(MAX_STARTUP_ALERTS)
                    .asReversed()
                    .forEach { AdminNotificationHelper.showNewMessageNotification(appContext, it, language) }
                preferences.setLastAdminAlertAt(maxSeen)
            }
            return
        }

        var maxSeen = storedWatermark
        val brandNew = mutableListOf<SyncedMessage>()
        for (msg in messages) {
            val key = msg.messageId.ifBlank { msg.id }
            if (key.isNotBlank() && knownAdminMessageIds.add(key)) {
                if (msg.receivedAt > maxSeen) maxSeen = msg.receivedAt
                if (msg.isUnread) {
                    brandNew.add(msg)
                }
            }
        }
        if (brandNew.isNotEmpty()) {
            brandNew
                .sortedBy { it.receivedAt }
                .takeLast(MAX_STARTUP_ALERTS)
                .forEach { AdminNotificationHelper.showNewMessageNotification(appContext, it, language) }
            preferences.setLastAdminAlertAt(maxSeen)
        }
    }

    // Local Room SMS queue & inbox
    val localMessages: StateFlow<List<LocalSmsEntity>> = smsDao.observeAllMessages()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), emptyList())

    val pendingCount: StateFlow<Int> = smsDao.observePendingCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), 0)

    val syncedLocalCount: StateFlow<Int> = smsDao.observeSyncedCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), 0)

    val failedLocalCount: StateFlow<Int> = smsDao.observeFailedCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), 0)

    init {
        viewModelScope.launch {
            val user = Firebase.auth.currentUser ?: return@launch
            if (user.uid != currentUserId) return@launch
            _isAdminVerified.value =
                user.email.equals(ADMIN_EMAIL, ignoreCase = true) && user.isEmailVerified
            if (_isAdminVerified.value) {
                AdminNotificationHelper.ensureChannel(appContext, preferences.getLanguage())
            }
            val devId = preferences.getOrCreateDeviceId(user.uid)
            _deviceId.value = devId
            val devName = preferences.getDeviceName()
            preferences.ensureAutoSyncDefaultApplied()
            val syncEnabled = preferences.isSyncEnabled()

            repository.ensureUserProfile(user)
            // Check remote revocation state first so a revoked device never flips syncEnabled back to true
            val remote = repository.getDeviceRevokedState(devId).getOrNull()
            val isRevoked = remote?.second == true
            val effectiveSync = if (isRevoked) {
                preferences.setSyncEnabled(false)
                false
            } else {
                syncEnabled
            }
            repository.registerOrHeartbeatDevice(
                userId = user.uid,
                userEmail = user.email.orEmpty(),
                deviceId = devId,
                deviceName = devName,
                syncEnabled = effectiveSync
            )
            if (effectiveSync) {
                SmsSyncWorker.enqueue(appContext)
            }
        }
    }

    fun setSyncEnabled(enabled: Boolean) {
        viewModelScope.launch {
            val devId = _deviceId.value.ifBlank { preferences.getOrCreateDeviceId(currentUserId) }
            if (enabled) {
                val remote = repository.getDeviceRevokedState(devId).getOrNull()
                if (remote != null && remote.second) {
                    _actionMessage.value = "REVOKED"
                    return@launch
                }
            }
            preferences.setSyncEnabled(enabled)
            var result = repository.updateDeviceSyncEnabled(devId, enabled)
            if (result.isFailure) {
                val user = Firebase.auth.currentUser
                if (user != null) {
                    result = repository.registerOrHeartbeatDevice(
                        userId = user.uid,
                        userEmail = user.email.orEmpty(),
                        deviceId = devId,
                        deviceName = preferences.getDeviceName(),
                        syncEnabled = enabled
                    )
                }
            }
            if (result.isFailure) {
                _actionMessage.value = result.exceptionOrNull()?.localizedMessage ?: "Sync toggle error"
            } else if (enabled) {
                SmsSyncWorker.enqueue(appContext)
            }
        }
    }

    fun triggerManualSync() {
        viewModelScope.launch {
            if (!preferences.isSyncEnabled()) return@launch
            smsDao.retryAllFailed()
            val devId = _deviceId.value.ifBlank { preferences.getOrCreateDeviceId(currentUserId) }
            val user = Firebase.auth.currentUser
            if (user != null) {
                val remote = repository.getDeviceRevokedState(devId).getOrNull()
                if (remote != null && remote.second) {
                    preferences.setSyncEnabled(false)
                    _actionMessage.value = "REVOKED"
                    return@launch
                }
                repository.registerOrHeartbeatDevice(
                    userId = user.uid,
                    userEmail = user.email.orEmpty(),
                    deviceId = devId,
                    deviceName = preferences.getDeviceName(),
                    syncEnabled = true
                )
            }
            SmsSyncWorker.enqueue(appContext)
            _actionMessage.value = "SYNC_TRIGGERED"
        }
    }

    fun queueSingleMessageForSync(messageId: String) {
        viewModelScope.launch {
            val devId = _deviceId.value.ifBlank { preferences.getOrCreateDeviceId(currentUserId) }
            val remote = repository.getDeviceRevokedState(devId).getOrNull()
            if (remote != null && remote.second) {
                preferences.setSyncEnabled(false)
                _actionMessage.value = "REVOKED"
                return@launch
            }
            smsDao.markForSync(messageId)
            preferences.setSyncEnabled(true)
            val user = Firebase.auth.currentUser
            if (user != null) {
                repository.registerOrHeartbeatDevice(
                    userId = user.uid,
                    userEmail = user.email.orEmpty(),
                    deviceId = devId,
                    deviceName = preferences.getDeviceName(),
                    syncEnabled = true
                )
            } else {
                repository.updateDeviceSyncEnabled(devId, true)
            }
            SmsSyncWorker.enqueue(appContext)
            _actionMessage.value = "SYNC_TRIGGERED"
        }
    }

    fun renameCurrentDevice(newName: String) {
        val cleaned = newName.trim().take(100)
        if (cleaned.isEmpty()) return
        viewModelScope.launch {
            preferences.setDeviceName(cleaned)
            val devId = _deviceId.value.ifBlank { preferences.getOrCreateDeviceId(currentUserId) }
            val result = repository.renameDevice(devId, cleaned)
            if (result.isFailure) {
                _actionMessage.value = result.exceptionOrNull()?.localizedMessage ?: "Rename failed"
            }
        }
    }

    fun deleteLocalMessage(messageId: String) {
        viewModelScope.launch {
            smsDao.deleteById(messageId)
        }
    }

    fun removeMyDevice(targetDeviceId: String) {
        viewModelScope.launch {
            val res = repository.deleteMyDevice(targetDeviceId)
            if (res.isFailure) {
                _actionMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Delete failed"
            }
        }
    }

    fun adminSetDeviceRevoked(targetDeviceId: String, revoked: Boolean) {
        viewModelScope.launch {
            val res = repository.adminSetDeviceRevoked(targetDeviceId, revoked)
            if (res.isFailure) {
                _actionMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Update failed"
            }
        }
    }

    fun adminMarkMessageRead(messageId: String, read: Boolean) {
        viewModelScope.launch {
            val res = repository.adminMarkMessageRead(messageId, read)
            if (res.isFailure) {
                _actionMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Update failed"
            }
        }
    }

    fun adminDeleteMessage(messageId: String) {
        viewModelScope.launch {
            val res = repository.adminDeleteMessage(messageId)
            if (res.isFailure) {
                _actionMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Delete failed"
            }
        }
    }

    fun clearActionMessage() {
        _actionMessage.value = null
    }

    fun getCurrentLocalStatusLabel(status: String): LocalSyncStatus =
        LocalSyncStatus.fromRaw(status)

    companion object {
        private const val TAG = "MainVM"
        private const val STOP_MS = 5000L
        private const val MAX_STARTUP_ALERTS = 5
    }
}
