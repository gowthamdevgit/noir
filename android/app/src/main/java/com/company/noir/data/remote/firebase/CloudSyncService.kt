package com.company.noir.data.remote.firebase

import android.app.UiModeManager
import android.content.Context
import android.content.res.Configuration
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
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.PersistentCacheSettings
import kotlinx.coroutines.tasks.await
import java.util.UUID

/**
 * Cloud Firestore sync service matching exact firebase-blueprint.json & firestore.rules schemas:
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

    private fun detectAndroidPlatform(): String {
        val uiMode = (context.getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager)?.currentModeType
        return if (uiMode == Configuration.UI_MODE_TYPE_TELEVISION) "android_tv" else "android"
    }

    suspend fun ensureUserAndDefaultProfile(
        user: FirebaseUser,
        fallbackProfile: UserProfile = UserProfile()
    ) {
        if (!user.isEmailVerified) return
        val authProvider = if (user.providerData.any { it.providerId == "google.com" }) {
            "google.com"
        } else {
            "password"
        }
        upsertUserRoot(
            uid = user.uid,
            email = user.email,
            displayName = user.displayName,
            authProvider = authProvider,
            photoUrl = user.photoUrl?.toString()
        )
        val firestore = db ?: return
        val defaultRef = firestore.collection("users").document(user.uid)
            .collection("profiles").document("default")
        val snap = defaultRef.get().await()
        if (!snap.exists()) {
            val baseName = (user.displayName ?: fallbackProfile.name).trim()
                .ifBlank { "Primary" }
                .take(40)
            upsertProfile(
                uid = user.uid,
                profile = fallbackProfile.copy(
                    id = "default",
                    name = baseName,
                    avatarInitials = baseName.take(1).uppercase().ifBlank { "N" }
                )
            )
        }
    }

    suspend fun upsertUserRoot(
        uid: String,
        email: String?,
        displayName: String?,
        authProvider: String = "password",
        photoUrl: String? = null
    ) {
        val firestore = db ?: return
        val safeUid = SyncHelpers.sanitizeDocId(uid, "user")
        val safeEmail = (email ?: "").trim().ifBlank { "$safeUid@noir.local" }.take(254)
        val safeName = (displayName ?: safeEmail.substringBefore("@"))
            .trim()
            .ifBlank { "NOIR User" }
            .take(80)
        val safePhoto = SyncHelpers.sanitizeHttpUrlOrEmpty(photoUrl, 512)
        val safeProvider = if (authProvider == "google.com") "google.com" else "password"

        val ref = firestore.collection("users").document(safeUid)
        val snap = ref.get().await()
        if (!snap.exists()) {
            val payload = hashMapOf<String, Any>(
                "uid" to safeUid,
                "displayName" to safeName,
                "email" to safeEmail,
                "authProvider" to safeProvider,
                "lastProfileId" to "default",
                "cloudSyncEnabled" to true,
                "migrationVersion" to 0,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
                "lastLoginAt" to FieldValue.serverTimestamp()
            )
            if (safePhoto.isNotEmpty()) payload["photoUrl"] = safePhoto
            ref.set(payload).await()
        } else {
            val patch = hashMapOf<String, Any>(
                "lastLoginAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (safeName != snap.getString("displayName")) patch["displayName"] = safeName
            if (safePhoto.isNotEmpty() && safePhoto != snap.getString("photoUrl")) patch["photoUrl"] = safePhoto
            ref.update(patch).await()
        }
    }

    suspend fun registerDevice(uid: String, deviceId: String, appVersion: String = "1.0.0") {
        val firestore = db ?: return
        val safeUid = SyncHelpers.sanitizeDocId(uid, "user")
        val safeDeviceId = SyncHelpers.sanitizeDocId(deviceId, "android")
        val name = "${Build.MANUFACTURER} ${Build.MODEL}".trim().ifBlank { "NOIR Android" }.take(100)
        val userAgent = "Android ${Build.VERSION.RELEASE}".take(250)
        val safeAppVersion = appVersion.trim().ifBlank { "1.0.0" }.take(32)

        val ref = firestore.collection("users").document(safeUid)
            .collection("devices").document(safeDeviceId)
        val snap = ref.get().await()
        if (!snap.exists()) {
            val data = hashMapOf<String, Any>(
                "deviceId" to safeDeviceId,
                "uid" to safeUid,
                "name" to name,
                "platform" to detectAndroidPlatform(),
                "userAgent" to userAgent,
                "appVersion" to safeAppVersion,
                "revoked" to false,
                "lastActiveAt" to FieldValue.serverTimestamp(),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            ref.set(data).await()
        } else {
            val patch = hashMapOf<String, Any>(
                "name" to name,
                "userAgent" to userAgent,
                "appVersion" to safeAppVersion,
                "lastActiveAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            ref.update(patch).await()
        }
    }

    suspend fun fetchDevices(uid: String): List<DeviceRecord> {
        val firestore = db ?: return emptyList()
        val safeUid = SyncHelpers.sanitizeDocId(uid, "user")
        val snap = firestore.collection("users").document(safeUid)
            .collection("devices")
            .whereEqualTo("uid", safeUid)
            .limit(30)
            .get()
            .await()
        return snap.documents.mapNotNull { doc ->
            if (doc.getBoolean("revoked") == true) return@mapNotNull null
            runCatching {
                val ts = doc.getTimestamp("lastActiveAt")?.toDate()?.time
                    ?: doc.getLong("lastActiveEpochMs")
                    ?: 0L
                DeviceRecord(
                    deviceId = doc.getString("deviceId") ?: doc.id,
                    deviceName = doc.getString("name") ?: doc.getString("deviceName") ?: "Device",
                    platform = doc.getString("platform") ?: "android",
                    appVersion = doc.getString("appVersion") ?: "1.0.0",
                    lastActiveEpochMs = ts,
                    osVersion = doc.getString("userAgent") ?: doc.getString("osVersion").orEmpty()
                )
            }.getOrNull()
        }.sortedByDescending { it.lastActiveEpochMs }
    }

    suspend fun removeDevice(uid: String, deviceId: String) {
        val firestore = db ?: return
        val safeUid = SyncHelpers.sanitizeDocId(uid, "user")
        val safeDeviceId = SyncHelpers.sanitizeDocId(deviceId, "android")
        firestore.collection("users").document(safeUid)
            .collection("devices").document(safeDeviceId)
            .delete()
            .await()
    }

    suspend fun upsertProfile(uid: String, profile: UserProfile) {
        val firestore = db ?: return
        val safeUid = SyncHelpers.sanitizeDocId(uid, "user")
        val safeProfileId = SyncHelpers.sanitizeDocId(profile.id, "default")
        val safeName = profile.name.trim().ifBlank { "Primary" }.take(40)
        val glyph = profile.avatarInitials.trim().ifBlank { safeName.take(1) }.uppercase().take(4)
        val ref = firestore.collection("users").document(safeUid)
            .collection("profiles").document(safeProfileId)
        val snap = ref.get().await()

        val common = hashMapOf<String, Any>(
            "name" to safeName,
            "avatarColorHex" to SyncHelpers.validHexOrFallback(profile.avatarColorHex),
            "avatarGlyph" to glyph,
            "isKids" to profile.isKids,
            "isDefault" to (safeProfileId == "default"),
            "preferredAudioLanguage" to SyncHelpers.languageToCode(profile.preferredLanguage),
            "secondaryAudioLanguage" to "en",
            "preferredSubtitleLanguage" to "en",
            "secondarySubtitleLanguage" to "ta",
            "playbackSpeed" to 1.0,
            "aspectRatioMode" to "Fit",
            "autoNextEpisode" to true,
            "skipIntro" to false,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        profile.pinHash?.takeIf { it.isNotBlank() }?.let { common["pinHash"] = it.take(128) }

        if (!snap.exists()) {
            common["profileId"] = safeProfileId
            common["uid"] = safeUid
            common["createdAt"] = FieldValue.serverTimestamp()
            ref.set(common).await()
        } else {
            ref.update(common).await()
        }
    }

    suspend fun fetchProfiles(uid: String): List<UserProfile> {
        val firestore = db ?: return emptyList()
        val safeUid = SyncHelpers.sanitizeDocId(uid, "user")
        val snap = firestore.collection("users").document(safeUid)
            .collection("profiles")
            .whereEqualTo("uid", safeUid)
            .limit(12)
            .get()
            .await()
        return snap.documents.mapNotNull { doc ->
            runCatching {
                val created = doc.getTimestamp("createdAt")?.toDate()?.time
                    ?: doc.getLong("createdAtEpochMs") ?: 0L
                val updated = doc.getTimestamp("updatedAt")?.toDate()?.time
                    ?: doc.getLong("updatedAtEpochMs") ?: 0L
                val langRaw = doc.getString("preferredAudioLanguage")
                    ?: doc.getString("preferredLanguage")
                    ?: "Tamil"
                UserProfile(
                    id = doc.getString("profileId") ?: doc.getString("id") ?: doc.id,
                    name = doc.getString("name") ?: "Profile",
                    avatarColorHex = doc.getString("avatarColorHex") ?: "#FF334B",
                    avatarInitials = doc.getString("avatarGlyph")
                        ?: doc.getString("avatarInitials") ?: "N",
                    isKids = doc.getBoolean("isKids") ?: false,
                    preferredLanguage = SyncHelpers.languageCodeToLabel(langRaw),
                    pinHash = doc.getString("pinHash"),
                    createdAtEpochMs = created,
                    updatedAtEpochMs = updated
                )
            }.getOrNull()
        }
    }

    private suspend fun ensureProfileExists(uid: String, profileId: String) {
        val firestore = db ?: return
        val safeUid = SyncHelpers.sanitizeDocId(uid, "user")
        val safeProfileId = SyncHelpers.sanitizeDocId(profileId, "default")
        val ref = firestore.collection("users").document(safeUid)
            .collection("profiles").document(safeProfileId)
        val snap = ref.get().await()
        if (!snap.exists()) {
            upsertProfile(safeUid, UserProfile(id = safeProfileId, name = if (safeProfileId == "default") "Primary" else safeProfileId))
        }
    }

    suspend fun pushWatchProgress(uid: String, profileId: String, progress: WatchProgress) {
        val firestore = db ?: return
        val safeUid = SyncHelpers.sanitizeDocId(uid, "user")
        val safeProfileId = SyncHelpers.sanitizeDocId(profileId, "default")
        ensureProfileExists(safeUid, safeProfileId)

        val profileRef = firestore.collection("users").document(safeUid)
            .collection("profiles").document(safeProfileId)

        val epSuffix = if (progress.season != null && progress.episode != null) {
            "_s${progress.season}e${progress.episode}"
        } else ""
        val cwDocId = SyncHelpers.sanitizeDocId("${progress.mediaId}$epSuffix", "cw")
        val historyDocId = SyncHelpers.sanitizeDocId(progress.mediaId, "media")

        val safePos = progress.positionMs.coerceIn(0L, 86_400_000L)
        val safeDur = progress.durationMs.coerceIn(1L, 86_400_000L)
        val pct = SyncHelpers.computeProgressPercentage(safePos, safeDur)
        val completed = progress.completed || pct >= 92.0
        val wireMediaType = SyncHelpers.mediaTypeToWire(progress.type)
        val safeTitle = progress.title.trim().ifBlank { "Untitled" }.take(200)
        val safePoster = SyncHelpers.sanitizeHttpUrlOrEmpty(progress.posterUrl, 600)
        val safeBackdrop = SyncHelpers.sanitizeHttpUrlOrEmpty(progress.backdropUrl, 600)

        // 1. Update watchHistory (MediaListDoc schema)
        val historyRef = profileRef.collection("watchHistory").document(historyDocId)
        val historySnap = historyRef.get().await()
        if (!historySnap.exists()) {
            val historyCreate = hashMapOf<String, Any>(
                "contentId" to historyDocId,
                "uid" to safeUid,
                "profileId" to safeProfileId,
                "mediaId" to progress.mediaId.take(128),
                "title" to safeTitle,
                "mediaType" to wireMediaType,
                "isCompleted" to completed,
                "addedAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (safePoster.isNotEmpty()) historyCreate["posterUrl"] = safePoster
            if (safeBackdrop.isNotEmpty()) historyCreate["backdropUrl"] = safeBackdrop
            historyRef.set(historyCreate).await()
        } else {
            val historyPatch = hashMapOf<String, Any>(
                "title" to safeTitle,
                "isCompleted" to completed,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (safePoster.isNotEmpty()) historyPatch["posterUrl"] = safePoster
            if (safeBackdrop.isNotEmpty()) historyPatch["backdropUrl"] = safeBackdrop
            historyRef.update(historyPatch).await()
        }

        // 2. Update continueWatching (ContinueWatchingDoc schema)
        val cwRef = profileRef.collection("continueWatching").document(cwDocId)
        if (completed) {
            runCatching { cwRef.delete().await() }
        } else {
            val cwSnap = cwRef.get().await()
            val common = hashMapOf<String, Any>(
                "title" to safeTitle,
                "mediaType" to wireMediaType,
                "playbackPositionMs" to safePos,
                "durationMs" to safeDur,
                "progressPercentage" to pct,
                "isCompleted" to false,
                "deviceId" to SyncHelpers.sanitizeDocId(progress.updatedByDeviceId.ifBlank { "android" }, "android"),
                "playbackSessionId" to SyncHelpers.sanitizeDocId("sess_${UUID.randomUUID().toString().take(8)}", "sess"),
                "lastWatchedAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (safePoster.isNotEmpty()) common["posterUrl"] = safePoster
            if (safeBackdrop.isNotEmpty()) common["backdropUrl"] = safeBackdrop
            progress.season?.let { common["seasonNumber"] = it.coerceIn(0, 500) }
            progress.episode?.let { common["episodeNumber"] = it.coerceIn(0, 5000) }
            progress.episodeTitle?.takeIf { it.isNotBlank() }?.let { common["episodeTitle"] = it.take(200) }

            if (!cwSnap.exists()) {
                common["contentId"] = cwDocId
                common["uid"] = safeUid
                common["profileId"] = safeProfileId
                common["mediaId"] = progress.mediaId.take(128)
                cwRef.set(common).await()
            } else {
                cwRef.update(common).await()
            }
        }
    }

    suspend fun pushLibraryItem(uid: String, profileId: String, bucket: String, item: MediaItem) {
        val firestore = db ?: return
        if (bucket !in setOf("favorites", "watchlist", "watchHistory")) return
        val safeUid = SyncHelpers.sanitizeDocId(uid, "user")
        val safeProfileId = SyncHelpers.sanitizeDocId(profileId, "default")
        ensureProfileExists(safeUid, safeProfileId)

        val contentId = SyncHelpers.sanitizeDocId(item.id, "media")
        val ref = firestore.collection("users").document(safeUid)
            .collection("profiles").document(safeProfileId)
            .collection(bucket).document(contentId)
        val snap = ref.get().await()

        val safeTitle = item.title.trim().ifBlank { "Untitled" }.take(200)
        val safePoster = SyncHelpers.sanitizeHttpUrlOrEmpty(item.posterUrl, 600)
        val safeBackdrop = SyncHelpers.sanitizeHttpUrlOrEmpty(item.backdropUrl, 600)
        val safeYear = item.year?.takeIf { it in 1880..2100 }
        val safeImdb = item.imdbId?.trim()?.takeIf { it.isNotEmpty() }?.take(32)
        val safeTmdb = item.tmdbId?.toString()?.take(32)
        val safeSource = item.origin?.sourceName?.trim()?.takeIf { it.isNotEmpty() }?.take(120)

        if (!snap.exists()) {
            val payload = hashMapOf<String, Any>(
                "contentId" to contentId,
                "uid" to safeUid,
                "profileId" to safeProfileId,
                "mediaId" to item.id.take(128),
                "title" to safeTitle,
                "mediaType" to SyncHelpers.mediaTypeToWire(item.type),
                "addedAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (safePoster.isNotEmpty()) payload["posterUrl"] = safePoster
            if (safeBackdrop.isNotEmpty()) payload["backdropUrl"] = safeBackdrop
            if (safeYear != null) payload["year"] = safeYear
            if (safeImdb != null) payload["imdbId"] = safeImdb
            if (safeTmdb != null) payload["tmdbId"] = safeTmdb
            if (safeSource != null) payload["sourceName"] = safeSource
            ref.set(payload).await()
        } else {
            val patch = hashMapOf<String, Any>(
                "title" to safeTitle,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (safePoster.isNotEmpty()) patch["posterUrl"] = safePoster
            if (safeBackdrop.isNotEmpty()) patch["backdropUrl"] = safeBackdrop
            if (safeYear != null) patch["year"] = safeYear
            if (safeImdb != null) patch["imdbId"] = safeImdb
            if (safeTmdb != null) patch["tmdbId"] = safeTmdb
            if (safeSource != null) patch["sourceName"] = safeSource
            ref.update(patch).await()
        }
    }

    suspend fun deleteLibraryItem(uid: String, profileId: String, bucket: String, mediaId: String) {
        val firestore = db ?: return
        if (bucket !in setOf("favorites", "watchlist", "watchHistory", "continueWatching")) return
        val safeUid = SyncHelpers.sanitizeDocId(uid, "user")
        val safeProfileId = SyncHelpers.sanitizeDocId(profileId, "default")
        firestore.collection("users").document(safeUid)
            .collection("profiles").document(safeProfileId)
            .collection(bucket).document(SyncHelpers.sanitizeDocId(mediaId, "media"))
            .delete()
            .await()
    }

    suspend fun pushSearchQuery(uid: String, profileId: String, queryText: String) {
        val firestore = db ?: return
        val trimmed = queryText.trim().take(160)
        if (trimmed.isEmpty()) return
        val safeUid = SyncHelpers.sanitizeDocId(uid, "user")
        val safeProfileId = SyncHelpers.sanitizeDocId(profileId, "default")
        ensureProfileExists(safeUid, safeProfileId)

        val searchId = SyncHelpers.sanitizeDocId(trimmed.lowercase(), "q")
        val ref = firestore.collection("users").document(safeUid)
            .collection("profiles").document(safeProfileId)
            .collection("searchHistory").document(searchId)
        val snap = ref.get().await()
        if (!snap.exists()) {
            ref.set(
                hashMapOf(
                    "searchId" to searchId,
                    "uid" to safeUid,
                    "profileId" to safeProfileId,
                    "query" to trimmed,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } else {
            ref.update(
                hashMapOf(
                    "query" to trimmed,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    suspend fun pushAudioMapping(
        uid: String,
        profileId: String,
        config: AudioSyncConfig,
        source1ProviderId: String = "video_source",
        source2ProviderId: String = "audio_source"
    ) {
        val firestore = db ?: return
        val safeUid = SyncHelpers.sanitizeDocId(uid, "user")
        val safeProfileId = SyncHelpers.sanitizeDocId(profileId, "default")
        ensureProfileExists(safeUid, safeProfileId)

        val mappingId = SyncHelpers.sanitizeDocId(config.mediaId, "map")
        val offset = config.audioOffsetMs.coerceIn(-600_000L, 600_000L)
        val safeAnchors = config.anchors.take(25).map { a ->
            mapOf(
                "id" to a.id.take(64),
                "videoPositionMs" to a.videoPositionMs,
                "audioPositionMs" to a.audioPositionMs,
                "label" to a.label.take(80)
            )
        }
        val ref = firestore.collection("users").document(safeUid)
            .collection("profiles").document(safeProfileId)
            .collection("audioMappings").document(mappingId)
        val snap = ref.get().await()

        val common = SyncHelpers.stripSensitiveStreamFields(
            mapOf(
                "selectedAudioLanguage" to SyncHelpers.languageToCode(config.languageLabel).take(16),
                "audioOffsetMs" to offset,
                "manualDelayMs" to offset,
                "anchors" to safeAnchors,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        if (!snap.exists()) {
            val createPayload = HashMap(common)
            createPayload["mappingId"] = mappingId
            createPayload["uid"] = safeUid
            createPayload["profileId"] = safeProfileId
            createPayload["contentId"] = config.mediaId.take(128)
            createPayload["source1ProviderId"] = source1ProviderId.take(128)
            createPayload["source2ProviderId"] = source2ProviderId.take(128)
            createPayload["createdAt"] = FieldValue.serverTimestamp()
            ref.set(createPayload).await()
        } else {
            ref.update(common).await()
        }
    }

    suspend fun pushSettings(uid: String, profileId: String, settings: AppSettings) {
        val firestore = db ?: return
        val safeUid = SyncHelpers.sanitizeDocId(uid, "user")
        val safeProfileId = SyncHelpers.sanitizeDocId(profileId, "default")
        ensureProfileExists(safeUid, safeProfileId)

        val ref = firestore.collection("users").document(safeUid)
            .collection("profiles").document(safeProfileId)
            .collection("settings").document("preferences")
        val snap = ref.get().await()

        val syncCategories = mapOf(
            "watchHistory" to settings.syncWatchHistory,
            "continueWatching" to settings.syncContinueWatching,
            "favorites" to settings.syncFavorites,
            "watchlist" to settings.syncWatchlist,
            "addons" to settings.syncAddons,
            "playerSettings" to settings.syncSettings,
            "audioMapping" to settings.syncAudioMappings,
            "searchHistory" to settings.syncSearchHistory
        )

        val patch = hashMapOf<String, Any>(
            "preferredAudioLanguage" to SyncHelpers.languageToCode(settings.preferredAudioLanguage),
            "secondaryAudioLanguage" to SyncHelpers.languageToCode(settings.secondaryAudioLanguage),
            "preferredSubtitleLanguage" to SyncHelpers.languageToCode(settings.preferredSubtitleLanguage),
            "preferredResolution" to settings.defaultQuality.ifBlank { "Auto" }.take(24),
            "allow4k" to true,
            "aspectRatioMode" to SyncHelpers.aspectRatioToWire(settings.defaultAspectRatio),
            "themeMode" to "AMOLED Black",
            "accentColorHex" to SyncHelpers.validHexOrFallback(settings.accentHex),
            "autoNextEpisode" to settings.autoPlayNextEpisode,
            "autoStreamSelection" to settings.autoSelectBestStream,
            "seekDurationSeconds" to settings.seekStepSeconds.coerceIn(5, 60),
            "subtitleFontSizeSp" to settings.subtitleStyle.fontSizeSp.toInt().coerceIn(12, 48),
            "subtitleColorHex" to SyncHelpers.validHexOrFallback(settings.subtitleStyle.textColorHex, "#FFFFFF"),
            "subtitleBgOpacity" to settings.subtitleStyle.backgroundOpacity.toDouble().coerceIn(0.0, 1.0),
            "syncCategories" to syncCategories,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (!snap.exists()) {
            patch["uid"] = safeUid
            patch["profileId"] = safeProfileId
            ref.set(patch).await()
        } else {
            ref.update(patch).await()
        }
    }

    suspend fun pushExtension(uid: String, ext: ExtensionItem) {
        val firestore = db ?: return
        val safeUrl = SyncHelpers.sanitizeHttpUrlOrEmpty(ext.manifestUrl, 600)
        if (safeUrl.isEmpty()) return
        val safeUid = SyncHelpers.sanitizeDocId(uid, "user")
        val addonId = SyncHelpers.sanitizeDocId(ext.id, "addon")
        val ref = firestore.collection("users").document(safeUid)
            .collection("addons").document(addonId)
        val snap = ref.get().await()

        val safeLogo = SyncHelpers.sanitizeHttpUrlOrEmpty(ext.iconUrl, 512)
        val common = hashMapOf<String, Any>(
            "name" to ext.name.trim().ifBlank { "Provider" }.take(120),
            "type" to SyncHelpers.extensionKindToCloudType(ext.kind),
            "manifestUrl" to safeUrl,
            "enabled" to ext.enabled,
            "priority" to ext.priority.coerceIn(0, 100_000),
            "category" to ext.types.firstOrNull().orEmpty().take(60),
            "version" to ext.version.ifBlank { "1.0.0" }.take(32),
            "description" to ext.description.take(400),
            "isDefault" to ext.isBuiltIn,
            "status" to ext.status.name.take(40),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (safeLogo.isNotEmpty()) common["logoUrl"] = safeLogo

        if (!snap.exists()) {
            common["id"] = addonId
            common["uid"] = safeUid
            common["createdAt"] = FieldValue.serverTimestamp()
            ref.set(common).await()
        } else {
            ref.update(common).await()
        }
    }

    suspend fun deleteExtension(uid: String, extId: String) {
        val firestore = db ?: return
        val safeUid = SyncHelpers.sanitizeDocId(uid, "user")
        firestore.collection("users").document(safeUid)
            .collection("addons").document(SyncHelpers.sanitizeDocId(extId, "addon"))
            .delete()
            .await()
    }

    suspend fun createChunkedBackup(
        uid: String,
        label: String,
        entries: List<Map<String, Any?>>
    ): String? {
        val firestore = db ?: return null
        val safeUid = SyncHelpers.sanitizeDocId(uid, "user")
        val backupId = SyncHelpers.sanitizeDocId("bk_${System.currentTimeMillis()}", "bkp")
        val sanitizedEntries = entries.map { SyncHelpers.stripSensitiveStreamFields(it) }
        val chunks = SyncHelpers.chunkItems(sanitizedEntries, chunkSize = 50)
        val backupRef = firestore.collection("users").document(safeUid)
            .collection("backups").document(backupId)

        backupRef.set(
            hashMapOf(
                "backupId" to backupId,
                "uid" to safeUid,
                "label" to label.trim().ifBlank { "NOIR Backup" }.take(100),
                "schemaVersion" to 1,
                "categories" to listOf("library"),
                "chunkCount" to chunks.size.coerceIn(0, 200),
                "totalItems" to sanitizedEntries.size.coerceIn(0, 10_000),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()

        chunks.take(200).forEachIndexed { idx, chunk ->
            val chunkId = "chunk_$idx"
            backupRef.collection("chunks").document(chunkId)
                .set(
                    hashMapOf(
                        "chunkId" to chunkId,
                        "uid" to safeUid,
                        "backupId" to backupId,
                        "category" to "library",
                        "index" to idx,
                        "items" to chunk,
                        "createdAt" to FieldValue.serverTimestamp()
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
                maintenanceMode = maintenance.getBoolean("maintenanceEnabled")
                    ?: maintenance.getBoolean("enabled") ?: false,
                maintenanceMessage = maintenance.getString("maintenanceMessage")
                    ?: maintenance.getString("message").orEmpty(),
                minSupportedVersion = version.getString("minimumAppVersion")
                    ?: version.getString("minSupported") ?: "1.0.0",
                latestVersion = version.getString("latestAppVersion")
                    ?: version.getString("latest") ?: "1.0.0",
                forceUpdate = version.getBoolean("forceUpdateEnabled")
                    ?: version.getBoolean("forceUpdate") ?: false,
                featureCloudSync = general.getBoolean("cloudSyncEnabled")
                    ?: general.getBoolean("featureCloudSync") ?: true,
                featureCrossSourceAudio = general.getBoolean("externalAudioEnabled")
                    ?: general.getBoolean("featureCrossSourceAudio") ?: true,
                featureLiveTv = general.getBoolean("liveTvEnabled")
                    ?: general.getBoolean("featureLiveTv") ?: true
            )
        }.getOrDefault(AppRemoteConfig())
    }

    fun listenContinueWatching(
        uid: String,
        profileId: String,
        onUpdate: (List<WatchProgress>) -> Unit
    ) {
        val firestore = db ?: return
        val safeUid = SyncHelpers.sanitizeDocId(uid, "user")
        val safeProfileId = SyncHelpers.sanitizeDocId(profileId, "default")
        val reg = firestore.collection("users").document(safeUid)
            .collection("profiles").document(safeProfileId)
            .collection("continueWatching")
            .whereEqualTo("uid", safeUid)
            .limit(60)
            .addSnapshotListener { snap, err ->
                if (err != null || snap == null) return@addSnapshotListener
                val list = snap.documents.mapNotNull { doc ->
                    runCatching {
                        val posMs = doc.getLong("playbackPositionMs") ?: doc.getLong("positionMs") ?: 0L
                        val durMs = doc.getLong("durationMs") ?: 0L
                        val pct = doc.getDouble("progressPercentage") ?: doc.getDouble("percentage") ?: 0.0
                        val completed = doc.getBoolean("isCompleted") ?: doc.getBoolean("completed") ?: false
                        val lastWatched = doc.getTimestamp("lastWatchedAt")?.toDate()?.time
                            ?: doc.getLong("lastWatchedEpochMs") ?: 0L
                        val typeStr = doc.getString("mediaType") ?: doc.getString("type")
                        WatchProgress(
                            mediaId = doc.getString("mediaId") ?: doc.id,
                            title = doc.getString("title").orEmpty(),
                            type = SyncHelpers.mediaTypeFromWire(typeStr),
                            posterUrl = doc.getString("posterUrl"),
                            backdropUrl = doc.getString("backdropUrl"),
                            season = (doc.getLong("seasonNumber") ?: doc.getLong("season"))?.toInt(),
                            episode = (doc.getLong("episodeNumber") ?: doc.getLong("episode"))?.toInt(),
                            episodeTitle = doc.getString("episodeTitle"),
                            positionMs = posMs,
                            durationMs = durMs,
                            percentage = pct,
                            completed = completed,
                            lastWatchedEpochMs = lastWatched,
                            updatedByDeviceId = doc.getString("deviceId")
                                ?: doc.getString("updatedByDeviceId").orEmpty(),
                            preferredAudioOffsetMs = doc.getLong("preferredAudioOffsetMs") ?: 0L
                        )
                    }.getOrNull()
                }.sortedByDescending { it.lastWatchedEpochMs }
                onUpdate(list)
            }
        activeListeners.add(reg)
    }

    suspend fun deleteAllUserData(uid: String) {
        val firestore = db ?: return
        val safeUid = SyncHelpers.sanitizeDocId(uid, "user")
        runCatching {
            val userRef = firestore.collection("users").document(safeUid)
            val profiles = userRef.collection("profiles").whereEqualTo("uid", safeUid).limit(25).get().await()
            for (pDoc in profiles.documents) {
                for (sub in listOf("watchHistory", "continueWatching", "favorites", "watchlist", "searchHistory", "audioMappings")) {
                    val subSnap = pDoc.reference.collection(sub).whereEqualTo("uid", safeUid).limit(200).get().await()
                    subSnap.documents.forEach { it.reference.delete().await() }
                }
                runCatching { pDoc.reference.collection("settings").document("preferences").delete().await() }
                pDoc.reference.delete().await()
            }
            val backups = userRef.collection("backups").whereEqualTo("uid", safeUid).limit(30).get().await()
            for (bDoc in backups.documents) {
                val chunks = bDoc.reference.collection("chunks").whereEqualTo("uid", safeUid).limit(200).get().await()
                chunks.documents.forEach { it.reference.delete().await() }
                bDoc.reference.delete().await()
            }
            val addons = userRef.collection("addons").whereEqualTo("uid", safeUid).limit(200).get().await()
            addons.documents.forEach { it.reference.delete().await() }
            val devices = userRef.collection("devices").whereEqualTo("uid", safeUid).limit(200).get().await()
            devices.documents.forEach { it.reference.delete().await() }
            userRef.delete().await()
        }
    }
}
