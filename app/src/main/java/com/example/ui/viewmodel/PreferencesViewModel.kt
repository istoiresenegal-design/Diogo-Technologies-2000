package com.example.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.preferences.AppLanguage
import com.example.data.preferences.AppPreferences
import com.example.data.preferences.SyncSettingsSnapshot
import com.example.data.preferences.ThemeMode
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class PreferencesViewModel @JvmOverloads constructor(
    application: Application,
    private val preferences: AppPreferences = AppPreferences(application.applicationContext)
) : AndroidViewModel(application) {

    val settings: StateFlow<SyncSettingsSnapshot> = preferences.settingsFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = SyncSettingsSnapshot(
                language = AppLanguage.ARABIC,
                themeMode = ThemeMode.DARK,
                deviceId = "",
                deviceName = "Android Device",
                syncEnabled = false
            )
        )

    fun setLanguage(language: AppLanguage) {
        viewModelScope.launch { preferences.setLanguage(language) }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { preferences.setThemeMode(mode) }
    }
}
