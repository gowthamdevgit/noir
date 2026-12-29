package com.company.noir.services

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.company.noir.data.local.NoirDatabase
import com.company.noir.data.local.NoirPreferencesDataStore
import com.company.noir.data.remote.firebase.AuthManager
import com.company.noir.data.remote.firebase.CloudSyncService
import kotlinx.coroutines.flow.first

class BackupWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val auth = AuthManager(applicationContext)
        val user = auth.currentUser ?: return Result.success()
        if (!user.isEmailVerified) return Result.success()
        val sync = CloudSyncService(applicationContext)
        if (!sync.isConfigured) return Result.success()

        val db = NoirDatabase.getInstance(applicationContext)
        val prefs = NoirPreferencesDataStore(applicationContext)
        val profileId = prefs.activeProfileIdFlow.first()

        return runCatching {
            sync.ensureUserAndDefaultProfile(user)
            val watchlist = db.libraryDao().getBucket(profileId, "watchlist").map {
                mapOf(
                    "bucket" to "watchlist",
                    "mediaId" to it.mediaId,
                    "title" to it.title,
                    "type" to it.type,
                    "posterUrl" to it.posterUrl
                )
            }
            val favorites = db.libraryDao().getBucket(profileId, "favorites").map {
                mapOf(
                    "bucket" to "favorites",
                    "mediaId" to it.mediaId,
                    "title" to it.title,
                    "type" to it.type,
                    "posterUrl" to it.posterUrl
                )
            }
            val combined = watchlist + favorites
            if (combined.isNotEmpty()) {
                sync.createChunkedBackup(
                    uid = user.uid,
                    label = "Scheduled Backup",
                    entries = combined
                )
            }
            Result.success()
        }.getOrElse {
            Result.retry()
        }
    }
}
