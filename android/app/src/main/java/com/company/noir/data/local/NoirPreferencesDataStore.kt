package com.company.noir.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.company.noir.data.model.AppSettings
import com.company.noir.data.model.PersonalServerConfig
import com.company.noir.data.model.UserProfile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

private val Context.noirDataStore: DataStore<Preferences> by preferencesDataStore(name = "noir_preferences")

class NoirPreferencesDataStore(private val context: Context) {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private object Keys {
        val APP_SETTINGS = stringPreferencesKey("app_settings_json")
        val ACTIVE_PROFILE_ID = stringPreferencesKey("active_profile_id")
        val PROFILES = stringPreferencesKey("profiles_json")
        val PERSONAL_SERVERS = stringPreferencesKey("personal_servers_json")
        val DEVICE_ID = stringPreferencesKey("device_id")
        val LAST_CLOUD_SYNC = longPreferencesKey("last_cloud_sync_ms")
        val GUEST_MIGRATED_UID = stringPreferencesKey("guest_migrated_uid")
    }

    val settingsFlow: Flow<AppSettings> = context.noirDataStore.data.map { prefs ->
        val raw = prefs[Keys.APP_SETTINGS]
        if (raw.isNullOrBlank()) {
            AppSettings()
        } else {
            runCatching { json.decodeFromString<AppSettings>(raw) }.getOrDefault(AppSettings())
        }
    }

    val activeProfileIdFlow: Flow<String> = context.noirDataStore.data.map { prefs ->
        prefs[Keys.ACTIVE_PROFILE_ID] ?: "default"
    }

    val profilesFlow: Flow<List<UserProfile>> = context.noirDataStore.data.map { prefs ->
        val raw = prefs[Keys.PROFILES]
        if (raw.isNullOrBlank()) {
            listOf(UserProfile())
        } else {
            runCatching { json.decodeFromString<List<UserProfile>>(raw) }
                .getOrDefault(listOf(UserProfile()))
                .ifEmpty { listOf(UserProfile()) }
        }
    }

    val personalServersFlow: Flow<List<PersonalServerConfig>> = context.noirDataStore.data.map { prefs ->
        val raw = prefs[Keys.PERSONAL_SERVERS]
        if (raw.isNullOrBlank()) {
            emptyList()
        } else {
            runCatching { json.decodeFromString<List<PersonalServerConfig>>(raw) }.getOrDefault(emptyList())
        }
    }

    val lastCloudSyncFlow: Flow<Long> = context.noirDataStore.data.map { prefs ->
        prefs[Keys.LAST_CLOUD_SYNC] ?: 0L
    }

    suspend fun saveSettings(settings: AppSettings) {
        context.noirDataStore.edit { prefs ->
            prefs[Keys.APP_SETTINGS] = json.encodeToString(settings)
        }
    }

    suspend fun updateSettings(transform: (AppSettings) -> AppSettings): AppSettings {
        var updated = AppSettings()
        context.noirDataStore.edit { prefs ->
            val current = prefs[Keys.APP_SETTINGS]?.let {
                runCatching { json.decodeFromString<AppSettings>(it) }.getOrNull()
            } ?: AppSettings()
            updated = transform(current)
            prefs[Keys.APP_SETTINGS] = json.encodeToString(updated)
        }
        return updated
    }

    suspend fun setActiveProfileId(profileId: String) {
        context.noirDataStore.edit { prefs ->
            prefs[Keys.ACTIVE_PROFILE_ID] = profileId
        }
    }

    suspend fun saveProfiles(profiles: List<UserProfile>) {
        context.noirDataStore.edit { prefs ->
            prefs[Keys.PROFILES] = json.encodeToString(profiles)
        }
    }

    suspend fun savePersonalServers(servers: List<PersonalServerConfig>) {
        context.noirDataStore.edit { prefs ->
            prefs[Keys.PERSONAL_SERVERS] = json.encodeToString(servers)
        }
    }

    suspend fun setLastCloudSync(epochMs: Long) {
        context.noirDataStore.edit { prefs ->
            prefs[Keys.LAST_CLOUD_SYNC] = epochMs
        }
    }

    suspend fun getOrCreateDeviceId(): String {
        val existing = context.noirDataStore.data.first()[Keys.DEVICE_ID]
        if (!existing.isNullOrBlank()) return existing
        val generated = "android_${UUID.randomUUID().toString().take(12)}"
        context.noirDataStore.edit { prefs ->
            prefs[Keys.DEVICE_ID] = generated
        }
        return generated
    }

    suspend fun hasMigratedGuestForUid(uid: String): Boolean {
        return context.noirDataStore.data.first()[Keys.GUEST_MIGRATED_UID] == uid
    }

    suspend fun markGuestMigratedForUid(uid: String) {
        context.noirDataStore.edit { prefs ->
            prefs[Keys.GUEST_MIGRATED_UID] = uid
        }
    }
}
