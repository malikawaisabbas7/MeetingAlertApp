package com.meetingalert.app.data.local.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.meetingalert.app.domain.model.MonitoringStatus
import com.meetingalert.app.domain.model.ThemeMode
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "user_preferences")

@Singleton
class UserPreferencesDataStore @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val MONITORING_STATUS = stringPreferencesKey("monitoring_status")
        val DEV_LOCAL_USER_ID = stringPreferencesKey("dev_local_user_id")
        val DEV_LOCAL_EMAIL = stringPreferencesKey("dev_local_email")
        val LAST_SYNC_TIMESTAMP = longPreferencesKey("last_sync_timestamp")
    }

    val themeMode: Flow<ThemeMode> = context.dataStore.data.map { prefs ->
        prefs[Keys.THEME_MODE]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
            ?: ThemeMode.SYSTEM
    }

    val onboardingCompleted: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[Keys.ONBOARDING_COMPLETED] ?: false
    }

    val monitoringStatus: Flow<MonitoringStatus> = context.dataStore.data.map { prefs ->
        prefs[Keys.MONITORING_STATUS]?.let { runCatching { MonitoringStatus.valueOf(it) }.getOrNull() }
            ?: MonitoringStatus.EXTENSION_NOT_INSTALLED
    }

    val devLocalUserId: Flow<String?> = context.dataStore.data.map { prefs ->
        prefs[Keys.DEV_LOCAL_USER_ID]
    }

    val devLocalEmail: Flow<String?> = context.dataStore.data.map { prefs ->
        prefs[Keys.DEV_LOCAL_EMAIL]
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.dataStore.edit { it[Keys.ONBOARDING_COMPLETED] = completed }
    }

    suspend fun setMonitoringStatus(status: MonitoringStatus) {
        context.dataStore.edit { it[Keys.MONITORING_STATUS] = status.name }
    }

    suspend fun setDevLocalSession(userId: String?, email: String?) {
        context.dataStore.edit { prefs ->
            if (userId != null && email != null) {
                prefs[Keys.DEV_LOCAL_USER_ID] = userId
                prefs[Keys.DEV_LOCAL_EMAIL] = email
            } else {
                prefs.remove(Keys.DEV_LOCAL_USER_ID)
                prefs.remove(Keys.DEV_LOCAL_EMAIL)
            }
        }
    }

    suspend fun setLastSyncTimestamp(epochMs: Long) {
        context.dataStore.edit { it[Keys.LAST_SYNC_TIMESTAMP] = epochMs }
    }
}
