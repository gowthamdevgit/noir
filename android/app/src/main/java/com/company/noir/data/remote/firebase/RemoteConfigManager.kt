package com.company.noir.data.remote.firebase

import android.content.Context
import com.company.noir.data.model.AppRemoteConfig
import com.google.firebase.FirebaseApp
import com.google.firebase.remoteconfig.FirebaseRemoteConfig
import com.google.firebase.remoteconfig.FirebaseRemoteConfigSettings
import kotlinx.coroutines.tasks.await

class RemoteConfigManager(private val context: Context) {

    val isConfigured: Boolean
        get() = runCatching { FirebaseApp.getApps(context).isNotEmpty() }.getOrDefault(false)

    fun initializeAppCheck(isDebug: Boolean) {
        if (!isConfigured) return
        // Build variant source set selects Debug (debug) vs Play Integrity (release)
        AppCheckInstaller.install()
    }

    suspend fun fetchRemoteConfig(fallback: AppRemoteConfig = AppRemoteConfig()): AppRemoteConfig {
        if (!isConfigured) return fallback
        return runCatching {
            val rc = FirebaseRemoteConfig.getInstance()
            val settings = FirebaseRemoteConfigSettings.Builder()
                .setMinimumFetchIntervalInSeconds(3600)
                .build()
            rc.setConfigSettingsAsync(settings).await()
            rc.setDefaultsAsync(
                mapOf(
                    "maintenance_mode" to fallback.maintenanceMode,
                    "maintenance_message" to fallback.maintenanceMessage,
                    "feature_cloud_sync" to fallback.featureCloudSync,
                    "feature_cross_source_audio" to fallback.featureCrossSourceAudio,
                    "feature_live_tv" to fallback.featureLiveTv
                )
            ).await()
            rc.fetchAndActivate().await()
            AppRemoteConfig(
                maintenanceMode = rc.getBoolean("maintenance_mode"),
                maintenanceMessage = rc.getString("maintenance_message"),
                featureCloudSync = rc.getBoolean("feature_cloud_sync"),
                featureCrossSourceAudio = rc.getBoolean("feature_cross_source_audio"),
                featureLiveTv = rc.getBoolean("feature_live_tv")
            )
        }.getOrDefault(fallback)
    }
}
