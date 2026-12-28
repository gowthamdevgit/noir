package com.company.noir.data.remote.firebase

import android.content.Context
import android.os.Build
import com.company.noir.core.AudioSyncConfig
import com.company.noir.data.model.AppRemoteConfig
import com.company.noir.data.model.AppSettings
import com.company.noir.data.model.DeviceRecord
import com.company.noir.data.model.ExtensionItem
import com.company.noir.data.model.MediaItem
import com.company.noir.data.model.UserProfile
import com.company.noir.data.model.WatchProgress
import com.google.firebase.FirebaseApp
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.PersistentCacheSettings
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.tasks.await
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Cloud Firestore sync service matching exact firebase-blueprint.json paths:
 * - /users/{uid}
 * - /users/{uid}/profiles/{profileId}
 * - /users/{uid}/profiles/{profileId}/{watchHistory|continueWatching|favorites|watchlist|searchHistory|audioMappings}/{docId}
 * - /users/{uid}/profiles/{profileId}/settings/preferences
 * - /users/{uid}/addons/{addonId}
 * - /users/{uid}/devices/{deviceId}
 * - /users/{uid}/backups/{backupId}/chunks/{chunkId} (<= 50 items/chunk)
 * - /appConfig/{general|maintenance|version} (read-only)
 */
class CloudSyncService(private val context: Context) {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    val isConfigured: Boolean
        get() = runCatching { FirebaseApp.getApps(context).isNotEmpty() }.getOrDefault(false)

    private val db: FirebaseFirestore?
        get() {
            if (!isConfigured) return null
            return cachedDb ?: synchronized(CloudSyncService::class.java) {
                cachedDb ?: FirebaseFirestore.getInstance().apply {
                    runCatching {
                        firestoreSettings = FirebaseFirestoreSettings.Builder()
                            .setLocalCacheSettings(
                                PersistentCacheSettings.newBuilder()
                                    .setSizeBytes(50L * 1024L * 1024L)
                                    .build()
                            )
                            .build()
                    }
                }.also { cachedDb = it }
            }
        }

    companion object {
        @Volatile
        private var cachedDb: FirebaseFirestore? = null
    }

    private val activeListeners = mutableListOf<ListenerRegistration>()

    fun clearListeners() {
        activeListeners.forEach { runCatching { it.remove() } }
        activeListeners.clear()
    }

    suspend fun upsertUserRoot(uid: String, email: String?, displayName: String?) {
        val firestore = db ?: return
        val data = hashMapOf<String, Any>(
            "uid" to uid,
            "email" to email.orEmpty(),
            "displayName" to displayName.orEmpty(),
            "updatedAtEpochMs" to System.currentTimeMillis()
        )
        firestore.collection("users").document(uid).set(data, SetOptions.merge()).await()
    }

    suspend fun registerDevice(uid: String, deviceId: String, appVersion: String = "1.0.0") {
        val firestore = db ?: return
        val data = hashMapOf<String, Any>(
            "deviceId" to deviceId,
            "deviceName" to "${Build.MANUFACTURER} ${Build.MODEL}".trim(),
            "platform" to "Android",
            "osVersion" to "Android ${Build.VERSION.RELEASE}",
            "appVersion" to appVersion,
            "lastActiveEpochMs" to System.currentTimeMillis()
        )
        firestore.collection("users").document(uid)
            .collection("devices").document(SyncHelpers.sanitizeDocId(deviceId))
            .set(data, SetOptions.merge())
            .await()
    }

    suspend fun fetchDevices(uid: String): List<DeviceRecord> {
        val firestore = db ?: return emptyList()
        val snap = firestore.collection("users").document(uid)
            .collection("devices")
            .orderBy("lastActiveEpochMs", Query.Direction.DESCENDING)
            .limit(20)
            .get()
            .await()
        return snap.documents.mapNotNull { doc ->
            runCatching {
                DeviceRecord(
                    deviceId = doc.getString("deviceId") ?: doc.id,
                    deviceName = doc.getString("deviceName") ?: "Android Device",
                    platform = doc.getString("platform") ?: "Android",
                    appVersion = doc.getString("appVersion") ?: "1.0.0",
                    lastActiveEpochMs = doc.getLong("lastActiveEpochMs") ?: 0L,
                    osVersion = doc.getString("osVersion").orEmpty()
                )
            }.getOrNull()
        }
    }

    suspend fun removeDevice(uid: String, deviceId: String) {
        val firestore = db ?: return
        firestore.collection("users").document(uid)
            .collection("devices").document(SyncHelpers.sanitizeDocId(deviceId))
            .delete()
            .await()
    }

    suspend fun upsertProfile(uid: String, profile: UserProfile) {
        val firestore = db ?: return
        val data = hashMapOf<String, Any?>(
            "id" to profile.id,
            "name" to profile.name,
            "avatarColorHex" to profile.avatarColorHex,
            "avatarInitials" to profile.avatarInitials,
            "isKids" to profile.isKids,
            "preferredLanguage" to profile.preferredLanguage,
            "pinHash" to profile.pinHash,
            "createdAtEpochMs" to profile.createdAtEpochMs,
            "updatedAtEpochMs" to System.currentTimeMillis()
        )
        firestore.collection("users").document(uid)
            .collection("profiles").document(SyncHelpers.sanitizeDocId(profile.id))
            .set(data, SetOptions.merge())
            .await()
    }

    suspend fun fetchProfiles(uid: String): List<UserProfile> {
        val firestore = db ?: return emptyList()
        val snap = firestore.collection("users").document(uid)
            .collection("profiles")
            .limit(10)
            .get()
            .await()
        return snap.documents.mapNotNull { doc ->
            runCatching {
                UserProfile(
                    id = doc.getString("id") ?: doc.id,
                    name = doc.getString("name") ?: "Profile",
                    avatarColorHex = doc.getString("avatarColorHex") ?: "#FF334B",
                    avatarInitials = doc.getString("avatarInitials") ?: "N",
                    isKids = doc.getBoolean("isKids") ?: false,
                    preferredLanguage = doc.getString("preferredLanguage") ?: "Tamil",
                    pinHash = doc.getString("pinHash"),
                    createdAtEpochMs = doc.getLong("createdAtEpochMs") ?: 0L,
                    updatedAtEpochMs = doc.getLong("updatedAtEpochMs") ?: 0L
                )
            }.getOrNull()
        }
    }

    suspend fun pushWatchProgress(uid: String, profileId: String, progress: WatchProgress) {
        val firestore = db ?: return
        val docId = SyncHelpers.sanitizeDocId(progress.mediaId)
        val data = hashMapOf<String, Any?>(
            "mediaId" to progress.mediaId,
            "title" to progress.title,
            "type" to progress.type.name,
            "posterUrl" to progress.posterUrl,
            "backdropUrl" to progress.backdropUrl,
            "season" to progress.season,
            "episode" to progress.episode,
            "episodeTitle" to progress.episodeTitle,
            "positionMs" to progress.positionMs,
            "durationMs" to progress.durationMs,
            "percentage" to progress.percentage,
            "completed" to progress.completed,
            "lastWatchedEpochMs" to progress.lastWatchedEpochMs,
            "updatedByDeviceId" to progress.updatedByDeviceId,
            "preferredAudioOffsetMs" to progress.preferredAudioOffsetMs
        )
        val profileRef = firestore.collection("users").document(uid)
            .collection("profiles").document(SyncHelpers.sanitizeDocId(profileId))

        profileRef.collection("watchHistory").document(docId).set(data, SetOptions.merge()).await()
        if (progress.completed) {
            runCatching { profileRef.collection("continueWatching").document(docId).delete().await() }
        } else {
            profileRef.collection("continueWatching").document(docId).set(data, SetOptions.merge()).await()
        }
    }

    suspend fun pushLibraryItem(uid: String, profileId: String, bucket: String, item: MediaItem) {
        val firestore = db ?: return
        val safeBucket = if (bucket in setOf("favorites", "watchlist", "watchHistory")) bucket else return
        val docId = SyncHelpers.sanitizeDocId(item.id)
        val data = hashMapOf<String, Any?>(
            "mediaId" to item.id,
            "title" to item.title,
            "type" to item.type.name,
            "year" to item.year,
            "posterUrl" to item.posterUrl,
            "backdropUrl" to item.backdropUrl,
            "rating" to item.primaryRating,
            "isTamilNative" to item.isTamilNative,
            "updatedAtEpochMs" to System.currentTimeMillis(),
            "payloadJson" to json.encodeToString(item)
        )
        firestore.collection("users").document(uid)
            .collection("profiles").document(SyncHelpers.sanitizeDocId(profileId))
            .collection(safeBucket).document(docId)
            .set(data, SetOptions.merge())
            .await()
    }

    suspend fun deleteLibraryItem(uid: String, profileId: String, bucket: String, mediaId: String) {
        val firestore = db ?: return
        val safeBucket = if (bucket in setOf("favorites", "watchlist", "watchHistory", "continueWatching")) bucket else return
        firestore.collection("users").document(uid)
            .collection("profiles").document(SyncHelpers.sanitizeDocId(profileId))
            .collection(safeBucket).document(SyncHelpers.sanitizeDocId(mediaId))
            .delete()
            .await()
    }

    suspend fun pushSearchQuery(uid: String, profileId: String, queryText: String) {
        val firestore = db ?: return
        val docId = SyncHelpers.sanitizeDocId(queryText.lowercase())
        val data = hashMapOf<String, Any>(
            "query" to queryText.trim(),
            "timestampEpochMs" to System.currentTimeMillis()
        )
        firestore.collection("users").document(uid)
            .collection("profiles").document(SyncHelpers.sanitizeDocId(profileId))
            .collection("searchHistory").document(docId)
            .set(data, SetOptions.merge())
            .await()
    }

    suspend fun pushAudioMapping(uid: String, profileId: String, config: AudioSyncConfig) {
        val firestore = db ?: return
        // Explicitly strip any stream URLs, headers, or tokens before cloud persistence
        val safePayload = SyncHelpers.stripSensitiveStreamFields(
            mapOf(
                "mediaId" to config.mediaId,
                "audioOffsetMs" to config.audioOffsetMs,
                "playbackSpeedRatio" to config.playbackSpeedRatio.toDouble(),
                "languageLabel" to config.languageLabel,
                "anchorsJson" to json.encodeToString(config.anchors),
                "updatedAtEpochMs" to System.currentTimeMillis()
            )
        )
        firestore.collection("users").document(uid)
            .collection("profiles").document(SyncHelpers.sanitizeDocId(profileId))
            .collection("audioMappings").document(SyncHelpers.sanitizeDocId(config.mediaId))
            .set(safePayload, SetOptions.merge())
            .await()
    }

    suspend fun pushSettings(uid: String, profileId: String, settings: AppSettings) {
        val firestore = db ?: return
        // Do not sync local API keys or LAN overrides to Firestore
        val sanitizedSettings = settings.copy(
            tmdbApiKey = "",
            mdblistApiKey = "",
            openSubtitlesApiKey = "",
            allowLanHosts = false
        )
        val data = hashMapOf<String, Any>(
            "payloadJson" to json.encodeToString(sanitizedSettings),
            "updatedAtEpochMs" to System.currentTimeMillis()
        )
        firestore.collection("users").document(uid)
            .collection("profiles").document(SyncHelpers.sanitizeDocId(profileId))
            .collection("settings").document("preferences")
            .set(data, SetOptions.merge())
            .await()
    }

    suspend fun pushExtension(uid: String, ext: ExtensionItem) {
        val firestore = db ?: return
        val docId = SyncHelpers.sanitizeDocId(ext.id)
        val data = hashMapOf<String, Any>(
            "id" to ext.id,
            "name" to ext.name,
            "kind" to ext.kind.name,
            "manifestUrl" to ext.manifestUrl,
            "enabled" to ext.enabled,
            "priority" to ext.priority,
            "payloadJson" to json.encodeToString(ext),
            "updatedAtEpochMs" to System.currentTimeMillis()
        )
        firestore.collection("users").document(uid)
            .collection("addons").document(docId)
            .set(data, SetOptions.merge())
            .await()
    }

    suspend fun deleteExtension(uid: String, extId: String) {
        val firestore = db ?: return
        firestore.collection("users").document(uid)
            .collection("addons").document(SyncHelpers.sanitizeDocId(extId))
            .delete()
            .await()
    }

    suspend fun createChunkedBackup(
        uid: String,
        label: String,
        entries: List<Map<String, Any?>>
    ): String? {
        val firestore = db ?: return null
        val backupId = "bk_${System.currentTimeMillis()}"
        val sanitizedEntries = entries.map { SyncHelpers.stripSensitiveStreamFields(it) }
        val chunks = SyncHelpers.chunkItems(sanitizedEntries, chunkSize = 50)
        val backupRef = firestore.collection("users").document(uid)
            .collection("backups").document(backupId)

        backupRef.set(
            hashMapOf(
                "backupId" to backupId,
                "label" to label,
                "itemCount" to sanitizedEntries.size,
                "chunkCount" to chunks.size,
                "createdAtEpochMs" to System.currentTimeMillis()
            )
        ).await()

        chunks.forEachIndexed { idx, chunk ->
            backupRef.collection("chunks").document("chunk_$idx")
                .set(
                    hashMapOf(
                        "index" to idx,
                        "items" to chunk
                    )
                ).await()
        }
        return backupId
    }

    suspend fun fetchAppConfig(): AppRemoteConfig {
        val firestore = db ?: return AppRemoteConfig()
        return runCatching {
            val general = firestore.collection("appConfig").document("general").get().await()
            val maintenance = firestore.collection("appConfig").document("maintenance").get().await()
            val version = firestore.collection("appConfig").document("version").get().await()
            AppRemoteConfig(
                maintenanceMode = maintenance.getBoolean("enabled") ?: false,
                maintenanceMessage = maintenance.getString("message").orEmpty(),
                minSupportedVersion = version.getString("minSupported") ?: "1.0.0",
                latestVersion = version.getString("latest") ?: "1.0.0",
                forceUpdate = version.getBoolean("forceUpdate") ?: false,
                featureCloudSync = general.getBoolean("featureCloudSync") ?: true,
                featureCrossSourceAudio = general.getBoolean("featureCrossSourceAudio") ?: true,
                featureLiveTv = general.getBoolean("featureLiveTv") ?: true
            )
        }.getOrDefault(AppRemoteConfig())
    }

    fun listenContinueWatching(
        uid: String,
        profileId: String,
        onUpdate: (List<WatchProgress>) -> Unit
    ) {
        val firestore = db ?: return
        val reg = firestore.collection("users").document(uid)
            .collection("profiles").document(SyncHelpers.sanitizeDocId(profileId))
            .collection("continueWatching")
            .orderBy("lastWatchedEpochMs", Query.Direction.DESCENDING)
            .limit(30)
            .addSnapshotListener { snap, err ->
                if (err != null || snap == null) return@addSnapshotListener
                val list = snap.documents.mapNotNull { doc ->
                    runCatching {
                        WatchProgress(
                            mediaId = doc.getString("mediaId") ?: doc.id,
                            title = doc.getString("title").orEmpty(),
                            type = runCatching {
                                com.company.noir.data.model.MediaType.valueOf(doc.getString("type") ?: "MOVIE")
                            }.getOrDefault(com.company.noir.data.model.MediaType.MOVIE),
                            posterUrl = doc.getString("posterUrl"),
                            backdropUrl = doc.getString("backdropUrl"),
                            season = doc.getLong("season")?.toInt(),
                            episode = doc.getLong("episode")?.toInt(),
                            episodeTitle = doc.getString("episodeTitle"),
                            positionMs = doc.getLong("positionMs") ?: 0L,
                            durationMs = doc.getLong("durationMs") ?: 0L,
                            percentage = doc.getDouble("percentage") ?: 0.0,
                            completed = doc.getBoolean("completed") ?: false,
                            lastWatchedEpochMs = doc.getLong("lastWatchedEpochMs") ?: 0L,
                            updatedByDeviceId = doc.getString("updatedByDeviceId").orEmpty(),
                            preferredAudioOffsetMs = doc.getLong("preferredAudioOffsetMs") ?: 0L
                        )
                    }.getOrNull()
                }
                onUpdate(list)
            }
        activeListeners.add(reg)
    }

    suspend fun deleteAllUserData(uid: String) {
        val firestore = db ?: return
        runCatching {
            val userRef = firestore.collection("users").document(uid)
            val addons = userRef.collection("addons").get().await()
            addons.documents.forEach { it.reference.delete().await() }
            val devices = userRef.collection("devices").get().await()
            devices.documents.forEach { it.reference.delete().await() }
            userRef.delete().await()
        }
    }
}
