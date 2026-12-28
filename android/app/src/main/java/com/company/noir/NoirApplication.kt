package com.company.noir

import android.app.Application
import android.content.pm.ApplicationInfo
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.company.noir.data.remote.firebase.RemoteConfigManager
import com.company.noir.services.BackupWorker
import com.company.noir.services.CloudSyncWorker
import com.google.firebase.FirebaseApp
import java.util.concurrent.TimeUnit

class NoirApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        runCatching {
            if (FirebaseApp.getApps(this).isEmpty()) {
                FirebaseApp.initializeApp(this)
            }
            val isDebug = (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
            RemoteConfigManager(this).initializeAppCheck(isDebug)
        }
        scheduleBackgroundWorkers()
    }

    private fun scheduleBackgroundWorkers() {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val syncRequest = PeriodicWorkRequestBuilder<CloudSyncWorker>(1, TimeUnit.HOURS)
            .setConstraints(constraints)
            .build()

        val backupRequest = PeriodicWorkRequestBuilder<BackupWorker>(24, TimeUnit.HOURS)
            .setConstraints(constraints)
            .build()

        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            "noir_cloud_sync",
            ExistingPeriodicWorkPolicy.KEEP,
            syncRequest
        )
        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            "noir_cloud_backup",
            ExistingPeriodicWorkPolicy.KEEP,
            backupRequest
        )
    }
}
