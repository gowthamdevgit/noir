package com.company.noir.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface LibraryDao {
    @Query("SELECT * FROM library_items WHERE profileId = :profileId AND bucket = :bucket ORDER BY updatedAtEpochMs DESC")
    fun observeBucket(profileId: String, bucket: String): Flow<List<LibraryItemEntity>>

    @Query("SELECT * FROM library_items WHERE profileId = :profileId AND bucket = :bucket ORDER BY updatedAtEpochMs DESC")
    suspend fun getBucket(profileId: String, bucket: String): List<LibraryItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: LibraryItemEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<LibraryItemEntity>)

    @Query("DELETE FROM library_items WHERE compositeKey = :compositeKey")
    suspend fun deleteByKey(compositeKey: String)

    @Query("DELETE FROM library_items WHERE profileId = :profileId AND bucket = :bucket")
    suspend fun clearBucket(profileId: String, bucket: String)

    @Query("SELECT COUNT(*) FROM library_items WHERE profileId = :profileId")
    suspend fun countForProfile(profileId: String): Int
}

@Dao
interface WatchProgressDao {
    @Query("SELECT * FROM watch_progress WHERE profileId = :profileId ORDER BY lastWatchedEpochMs DESC")
    fun observeAll(profileId: String): Flow<List<WatchProgressEntity>>

    @Query("SELECT * FROM watch_progress WHERE profileId = :profileId AND completed = 0 ORDER BY lastWatchedEpochMs DESC LIMIT 30")
    fun observeContinueWatching(profileId: String): Flow<List<WatchProgressEntity>>

    @Query("SELECT * FROM watch_progress WHERE compositeKey = :compositeKey LIMIT 1")
    suspend fun getByKey(compositeKey: String): WatchProgressEntity?

    @Query("SELECT * FROM watch_progress WHERE profileId = :profileId ORDER BY lastWatchedEpochMs DESC")
    suspend fun getAll(profileId: String): List<WatchProgressEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: WatchProgressEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<WatchProgressEntity>)

    @Query("DELETE FROM watch_progress WHERE compositeKey = :compositeKey")
    suspend fun deleteByKey(compositeKey: String)

    @Query("DELETE FROM watch_progress WHERE profileId = :profileId")
    suspend fun clearForProfile(profileId: String)
}

@Dao
interface SearchHistoryDao {
    @Query("SELECT * FROM search_history WHERE profileId = :profileId ORDER BY timestampEpochMs DESC LIMIT 20")
    fun observeRecent(profileId: String): Flow<List<SearchHistoryEntity>>

    @Query("SELECT * FROM search_history WHERE profileId = :profileId ORDER BY timestampEpochMs DESC LIMIT 20")
    suspend fun getRecent(profileId: String): List<SearchHistoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: SearchHistoryEntity)

    @Query("DELETE FROM search_history WHERE compositeKey = :compositeKey")
    suspend fun delete(compositeKey: String)

    @Query("DELETE FROM search_history WHERE profileId = :profileId")
    suspend fun clearForProfile(profileId: String)
}

@Dao
interface ExtensionDao {
    @Query("SELECT * FROM extensions ORDER BY priority DESC, name ASC")
    fun observeAll(): Flow<List<ExtensionEntity>>

    @Query("SELECT * FROM extensions ORDER BY priority DESC, name ASC")
    suspend fun getAll(): List<ExtensionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(ext: ExtensionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(exts: List<ExtensionEntity>)

    @Query("DELETE FROM extensions WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM extensions")
    suspend fun clearAll()
}

@Dao
interface LiveTvDao {
    @Query("SELECT * FROM live_channels ORDER BY isFavorite DESC, isTamil DESC, name ASC")
    fun observeChannels(): Flow<List<LiveChannelEntity>>

    @Query("SELECT * FROM live_channels WHERE playlistId = :playlistId")
    suspend fun getChannelsByPlaylist(playlistId: String): List<LiveChannelEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertChannels(channels: List<LiveChannelEntity>)

    @Query("UPDATE live_channels SET isFavorite = :favorite WHERE id = :channelId")
    suspend fun setFavorite(channelId: String, favorite: Boolean)

    @Query("DELETE FROM live_channels WHERE playlistId = :playlistId")
    suspend fun deleteChannelsByPlaylist(playlistId: String)

    @Query("SELECT * FROM live_playlists ORDER BY isBuiltIn DESC, name ASC")
    fun observePlaylists(): Flow<List<LivePlaylistEntity>>

    @Query("SELECT * FROM live_playlists")
    suspend fun getPlaylists(): List<LivePlaylistEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPlaylist(playlist: LivePlaylistEntity)

    @Query("DELETE FROM live_playlists WHERE id = :playlistId")
    suspend fun deletePlaylist(playlistId: String)
}

@Dao
interface AudioSyncDao {
    @Query("SELECT * FROM audio_sync_configs WHERE compositeKey = :compositeKey LIMIT 1")
    suspend fun getConfig(compositeKey: String): AudioSyncConfigEntity?

    @Query("SELECT * FROM audio_sync_configs WHERE profileId = :profileId")
    suspend fun getAllForProfile(profileId: String): List<AudioSyncConfigEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: AudioSyncConfigEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<AudioSyncConfigEntity>)
}
