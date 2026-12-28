package com.company.noir.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        LibraryItemEntity::class,
        WatchProgressEntity::class,
        SearchHistoryEntity::class,
        ExtensionEntity::class,
        LiveChannelEntity::class,
        LivePlaylistEntity::class,
        AudioSyncConfigEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class NoirDatabase : RoomDatabase() {
    abstract fun libraryDao(): LibraryDao
    abstract fun watchProgressDao(): WatchProgressDao
    abstract fun searchHistoryDao(): SearchHistoryDao
    abstract fun extensionDao(): ExtensionDao
    abstract fun liveTvDao(): LiveTvDao
    abstract fun audioSyncDao(): AudioSyncDao

    companion object {
        @Volatile
        private var INSTANCE: NoirDatabase? = null

        fun getInstance(context: Context): NoirDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    NoirDatabase::class.java,
                    "noir_database.db"
                )
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
