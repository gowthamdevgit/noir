package com.company.noir.services

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.company.noir.data.local.NoirDatabase
import com.company.noir.data.local.NoirPreferencesDataStore
import com.company.noir.data.model.MediaType
import com.company.noir.data.model.WatchProgress
import com.company.noir.data.remote.firebase.AuthManager
import com.company.noir.data.remote.firebase.CloudSyncService
import kotlinx.coroutines.flow.first

class CloudSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val auth = AuthManager(applicationContext)
        val user = auth.currentUser ?: return Result.success()
        if (!user.isEmailVerified) return Result.success()
        val sync = CloudSyncService(applicationContext)
        if (!sync.isConfigured) return Result.success()

        val prefs = NoirPreferencesDataStore(applicationContext)
        val settings = prefs.settingsFlow.first()
        if (!settings.cloudSyncEnabled) return Result.success()

        val db = NoirDatabase.getInstance(applicationContext)
        val profileId = prefs.activeProfileIdFlow.first()
        val deviceId = prefs.getOrCreateDeviceId()

        return runCatching {
            sync.ensureUserAndDefaultProfile(user)
            sync.registerDevice(user.uid, deviceId)
            if (settings.syncContinueWatching) {
                val localProgress = db.watchProgressDao().getAll(profileId).take(15)
                localProgress.forEach { entity ->
                    sync.pushWatchProgress(
                        user.uid,
                        profileId,
                        WatchProgress(
                            mediaId = entity.mediaId,
                            title = entity.title,
                            type = runCatching { MediaType.valueOf(entity.type) }.getOrDefault(MediaType.MOVIE),
                            posterUrl = entity.posterUrl,
                            backdropUrl = entity.backdropUrl,
                            season = entity.season,
                            episode = entity.episode,
                            episodeTitle = entity.episodeTitle,
                            positionMs = entity.positionMs,
                            durationMs = entity.durationMs,
                            percentage = entity.percentage,
                            completed = entity.completed,
                            lastWatchedEpochMs = entity.lastWatchedEpochMs,
                            updatedByDeviceId = entity.updatedByDeviceId,
                            preferredAudioOffsetMs = entity.preferredAudioOffsetMs
                        )
                    )
                }
            }
            prefs.setLastCloudSync(System.currentTimeMillis())
            Result.success()
        }.getOrElse {
            Result.retry()
        }
    }
}
