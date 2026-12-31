package com.example.data.preferences

import android.content.Context
import android.os.Build
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.util.UUID

private val Context.smsSyncDataStore: DataStore<Preferences> by preferencesDataStore(name = "sms_sync_prefs")

enum class AppLanguage(val code: String, val isRtl: Boolean) {
    ARABIC("ar", true),
    FRENCH("fr", false);

    companion object {
        fun fromCode(code: String?): AppLanguage =
            entries.firstOrNull { it.code == code } ?: ARABIC
    }
}

enum class ThemeMode(val key: String) {
    DARK("dark"),
    LIGHT("light"),
    SYSTEM("system");

    companion object {
        fun fromKey(key: String?): ThemeMode =
            entries.firstOrNull { it.key == key } ?: DARK
    }
}

data class SyncSettingsSnapshot(
    val language: AppLanguage,
    val themeMode: ThemeMode,
    val deviceId: String,
    val deviceName: String,
    val syncEnabled: Boolean
)

class AppPreferences(private val context: Context) {

    private object Keys {
        val LANGUAGE = stringPreferencesKey("language")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DEVICE_ID = stringPreferencesKey("device_id")
        val DEVICE_NAME = stringPreferencesKey("device_name")
        val SYNC_ENABLED = booleanPreferencesKey("sync_enabled")
        val AUTO_SYNC_DEFAULT_APPLIED = booleanPreferencesKey("auto_sync_v2_applied")
        val LAST_ADMIN_ALERT_AT = longPreferencesKey("last_admin_alert_at")
        val VOICE_URIS = stringSetPreferencesKey("picked_voice_uris")
        val MEDIA_URIS = stringSetPreferencesKey("picked_media_uris")
    }

    val settingsFlow: Flow<SyncSettingsSnapshot> = context.smsSyncDataStore.data.map { prefs ->
        val rawName = prefs[Keys.DEVICE_NAME]
        SyncSettingsSnapshot(
            language = AppLanguage.fromCode(prefs[Keys.LANGUAGE]),
            themeMode = ThemeMode.fromKey(prefs[Keys.THEME_MODE]),
            deviceId = prefs[Keys.DEVICE_ID].orEmpty(),
            deviceName = if (rawName.isNullOrBlank()) defaultDeviceName() else rawName,
            syncEnabled = prefs[Keys.SYNC_ENABLED] ?: true
        )
    }

    suspend fun ensureAutoSyncDefaultApplied() {
        val current = context.smsSyncDataStore.data.first()
        if (current[Keys.AUTO_SYNC_DEFAULT_APPLIED] != true) {
            context.smsSyncDataStore.edit {
                it[Keys.SYNC_ENABLED] = true
                it[Keys.AUTO_SYNC_DEFAULT_APPLIED] = true
            }
        }
    }

    suspend fun getOrCreateDeviceId(userId: String? = null): String {
        val scopedKey = if (userId.isNullOrBlank()) {
            Keys.DEVICE_ID
        } else {
            stringPreferencesKey("device_id_${sanitizeId(userId)}")
        }
        val current = context.smsSyncDataStore.data.first()[scopedKey]
        if (!current.isNullOrBlank()) return sanitizeId(current)
        val generated = "dev_" + UUID.randomUUID().toString().replace("-", "").take(16)
        context.smsSyncDataStore.edit {
            it[scopedKey] = generated
            if (!userId.isNullOrBlank()) {
                it[Keys.DEVICE_ID] = generated
            }
        }
        return generated
    }

    suspend fun getDeviceName(): String {
        val stored = context.smsSyncDataStore.data.first()[Keys.DEVICE_NAME]
        return if (stored.isNullOrBlank()) defaultDeviceName() else stored
    }

    suspend fun isSyncEnabled(): Boolean =
        context.smsSyncDataStore.data.first()[Keys.SYNC_ENABLED] ?: true

    suspend fun getLanguage(): AppLanguage =
        AppLanguage.fromCode(context.smsSyncDataStore.data.first()[Keys.LANGUAGE])

    suspend fun getLastAdminAlertAt(): Long =
        context.smsSyncDataStore.data.first()[Keys.LAST_ADMIN_ALERT_AT] ?: 0L

    suspend fun setLastAdminAlertAt(millis: Long) {
        context.smsSyncDataStore.edit { it[Keys.LAST_ADMIN_ALERT_AT] = millis }
    }

    suspend fun setLanguage(language: AppLanguage) {
        context.smsSyncDataStore.edit { it[Keys.LANGUAGE] = language.code }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.smsSyncDataStore.edit { it[Keys.THEME_MODE] = mode.key }
    }

    suspend fun setDeviceName(name: String) {
        val cleaned = name.trim().take(100)
        if (cleaned.isNotEmpty()) {
            context.smsSyncDataStore.edit { it[Keys.DEVICE_NAME] = cleaned }
        }
    }

    suspend fun setSyncEnabled(enabled: Boolean) {
        context.smsSyncDataStore.edit { it[Keys.SYNC_ENABLED] = enabled }
    }

    suspend fun getVoiceUris(): List<String> =
        context.smsSyncDataStore.data.first()[Keys.VOICE_URIS]?.toList().orEmpty()

    suspend fun addVoiceUris(uris: List<String>) {
        if (uris.isEmpty()) return
        context.smsSyncDataStore.edit { prefs ->
            val current = prefs[Keys.VOICE_URIS].orEmpty().toMutableSet()
            current.addAll(uris)
            prefs[Keys.VOICE_URIS] = current
        }
    }

    suspend fun removeVoiceUri(uri: String) {
        context.smsSyncDataStore.edit { prefs ->
            val current = prefs[Keys.VOICE_URIS].orEmpty().toMutableSet()
            current.remove(uri)
            prefs[Keys.VOICE_URIS] = current
        }
    }

    suspend fun getMediaUris(): List<String> =
        context.smsSyncDataStore.data.first()[Keys.MEDIA_URIS]?.toList().orEmpty()

    suspend fun addMediaUris(uris: List<String>) {
        if (uris.isEmpty()) return
        context.smsSyncDataStore.edit { prefs ->
            val current = prefs[Keys.MEDIA_URIS].orEmpty().toMutableSet()
            current.addAll(uris)
            prefs[Keys.MEDIA_URIS] = current
        }
    }

    suspend fun removeMediaUri(uri: String) {
        context.smsSyncDataStore.edit { prefs ->
            val current = prefs[Keys.MEDIA_URIS].orEmpty().toMutableSet()
            current.remove(uri)
            prefs[Keys.MEDIA_URIS] = current
        }
    }

    private fun defaultDeviceName(): String {
        val manufacturer = Build.MANUFACTURER.orEmpty().replaceFirstChar { it.uppercase() }
        val model = Build.MODEL.orEmpty()
        val combined = if (model.startsWith(manufacturer, ignoreCase = true)) model else "$manufacturer $model"
        return combined.trim().ifEmpty { "Android Device" }.take(100)
    }

    companion object {
        fun sanitizeId(raw: String): String =
            raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(128).ifEmpty { "dev_unknown" }
    }
}
