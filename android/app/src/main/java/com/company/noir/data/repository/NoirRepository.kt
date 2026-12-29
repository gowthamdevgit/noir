package com.company.noir.data.repository

import android.content.Context
import com.company.noir.core.AudioSyncConfig
import com.company.noir.core.BuiltinExtensions
import com.company.noir.core.Ranking
import com.company.noir.core.SyncAnchorPoint
import com.company.noir.data.local.AudioSyncConfigEntity
import com.company.noir.data.local.ExtensionEntity
import com.company.noir.data.local.LibraryItemEntity
import com.company.noir.data.local.LiveChannelEntity
import com.company.noir.data.local.LivePlaylistEntity
import com.company.noir.data.local.NoirDatabase
import com.company.noir.data.local.NoirPreferencesDataStore
import com.company.noir.data.local.SearchHistoryEntity
import com.company.noir.data.local.WatchProgressEntity
import com.company.noir.data.model.AppSettings
import com.company.noir.data.model.ExtensionConfigBackup
import com.company.noir.data.model.ExtensionInstallPreview
import com.company.noir.data.model.ExtensionItem
import com.company.noir.data.model.ExtensionKind
import com.company.noir.data.model.LiveTvChannel
import com.company.noir.data.model.LiveTvPlaylist
import com.company.noir.data.model.MediaItem
import com.company.noir.data.model.MediaType
import com.company.noir.data.model.PersonalServerConfig
import com.company.noir.data.model.ProviderFetchStatus
import com.company.noir.data.model.StreamSource
import com.company.noir.data.model.SubtitleTrackInfo
import com.company.noir.data.model.UserProfile
import com.company.noir.data.model.WatchProgress
import com.company.noir.data.remote.ApiClients
import com.company.noir.data.remote.NoirHttpClient
import com.company.noir.data.remote.firebase.AuthManager
import com.company.noir.data.remote.firebase.CloudSyncService
import com.company.noir.data.remote.firebase.RemoteConfigManager
import com.company.noir.data.remote.firebase.SyncHelpers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class NoirRepository(
    context: Context,
    val db: NoirDatabase = NoirDatabase.getInstance(context),
    val prefs: NoirPreferencesDataStore = NoirPreferencesDataStore(context),
    val api: ApiClients = ApiClients(),
    val auth: AuthManager = AuthManager(context),
    val cloudSync: CloudSyncService = CloudSyncService(context),
    val remoteConfig: RemoteConfigManager = RemoteConfigManager(context),
    val streamHttp: NoirHttpClient = NoirHttpClient()
) {
    val healthChecker = com.company.noir.core.StreamHealthChecker(streamHttp)
    val tmdb = com.company.noir.data.remote.TmdbClient(streamHttp)

    private val appContext = context.applicationContext
    val torrentEngine = com.company.noir.core.TorrentStreamEngine(appContext, streamHttp)
    private val _networkEpochFlow = kotlinx.coroutines.flow.MutableStateFlow(0L)
    val networkEpochFlow: kotlinx.coroutines.flow.StateFlow<Long> = _networkEpochFlow

    init {
        registerConnectivityListener()
    }

    private fun registerConnectivityListener() {
        runCatching {
            val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE)
                as? android.net.ConnectivityManager ?: return
            val callback = object : android.net.ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: android.net.Network) {
                    healthChecker.invalidateCache()
                    torrentEngine.onNetworkReconnected()
                    _networkEpochFlow.value += 1L
                }

                override fun onLost(network: android.net.Network) {
                    healthChecker.invalidateCache()
                    _networkEpochFlow.value += 1L
                }
            }
            val request = android.net.NetworkRequest.Builder().build()
            cm.registerNetworkCallback(request, callback)
        }
    }
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    val settingsFlow: Flow<AppSettings> = prefs.settingsFlow
    val activeProfileIdFlow: Flow<String> = prefs.activeProfileIdFlow
    val profilesFlow: Flow<List<UserProfile>> = prefs.profilesFlow
    val personalServersFlow: Flow<List<PersonalServerConfig>> = prefs.personalServersFlow
    val lastCloudSyncFlow: Flow<Long> = prefs.lastCloudSyncFlow

    val extensionsFlow: Flow<List<ExtensionItem>> = db.extensionDao().observeAll().map { rows ->
        rows.mapNotNull { row ->
            runCatching { json.decodeFromString<ExtensionItem>(row.payloadJson) }.getOrNull()
        }
    }

    val liveChannelsFlow: Flow<List<LiveTvChannel>> = db.liveTvDao().observeChannels().map { rows ->
        rows.mapNotNull { row ->
            runCatching {
                json.decodeFromString<LiveTvChannel>(row.payloadJson).copy(isFavorite = row.isFavorite)
            }.getOrNull()
        }
    }

    val livePlaylistsFlow: Flow<List<LiveTvPlaylist>> = db.liveTvDao().observePlaylists().map { rows ->
        rows.map {
            LiveTvPlaylist(
                id = it.id,
                name = it.name,
                url = it.url,
                epgUrl = it.epgUrl,
                channelCount = it.channelCount,
                lastUpdatedEpochMs = it.lastUpdatedEpochMs,
                isBuiltIn = it.isBuiltIn,
                enabled = it.enabled
            )
        }
    }

    fun observeLibraryBucket(profileId: String, bucket: String): Flow<List<MediaItem>> {
        return db.libraryDao().observeBucket(profileId, bucket).map { rows ->
            rows.mapNotNull { row ->
                runCatching { json.decodeFromString<MediaItem>(row.payloadJson) }.getOrNull()
            }
        }
    }

    fun observeContinueWatching(profileId: String): Flow<List<WatchProgress>> {
        return db.watchProgressDao().observeContinueWatching(profileId).map { rows ->
            rows.map { it.toModel() }
        }
    }

    fun observeWatchHistory(profileId: String): Flow<List<WatchProgress>> {
        return db.watchProgressDao().observeAll(profileId).map { rows ->
            rows.map { it.toModel() }
        }
    }

    fun observeSearchHistory(profileId: String): Flow<List<String>> {
        return db.searchHistoryDao().observeRecent(profileId).map { rows ->
            rows.map { it.query }
        }
    }

    suspend fun ensureBuiltinExtensionsSeeded() {
        val current = db.extensionDao().getAll().mapNotNull {
            runCatching { json.decodeFromString<ExtensionItem>(it.payloadJson) }.getOrNull()
        }
        val merged = BuiltinExtensions.mergeWithBuiltinExtensions(current)
        if (merged.size != current.size || current.isEmpty()) {
            db.extensionDao().upsertAll(merged.map { it.toEntity() })
        }

        val playlists = db.liveTvDao().getPlaylists()
        if (playlists.isEmpty()) {
            BuiltinExtensions.BUILTIN_M3U_PLAYLISTS.forEach { p ->
                db.liveTvDao().upsertPlaylist(
                    LivePlaylistEntity(
                        id = p.id,
                        name = p.name,
                        url = p.url,
                        isBuiltIn = true,
                        enabled = true
                    )
                )
            }
        }
    }

    suspend fun upsertExtension(ext: ExtensionItem) {
        db.extensionDao().upsert(ext.toEntity())
        val user = auth.currentUser
        val settings = prefs.settingsFlow.first()
        if (user != null && user.isEmailVerified && settings.cloudSyncEnabled && settings.syncAddons) {
            runCatching { cloudSync.pushExtension(user.uid, ext) }
        }
    }

    suspend fun toggleExtension(ext: ExtensionItem, enabled: Boolean) {
        upsertExtension(ext.copy(enabled = enabled))
    }

    suspend fun deleteExtension(extId: String) {
        db.extensionDao().deleteById(extId)
        val user = auth.currentUser
        val settings = prefs.settingsFlow.first()
        if (user != null && user.isEmailVerified && settings.cloudSyncEnabled && settings.syncAddons) {
            runCatching { cloudSync.deleteExtension(user.uid, extId) }
        }
    }

    suspend fun inspectExtension(url: String): ExtensionInstallPreview {
        val allowLan = prefs.settingsFlow.first().allowLanHosts
        return api.inspectExtensionUrl(url, allowLan = allowLan)
    }

    suspend fun exportExtensionsBackup(): ExtensionConfigBackup {
        val all = db.extensionDao().getAll().mapNotNull {
            runCatching { json.decodeFromString<ExtensionItem>(it.payloadJson) }.getOrNull()
        }
        return ExtensionConfigBackup(
            schemaVersion = 1,
            exportedAtEpochMs = System.currentTimeMillis(),
            stremioUrls = all.filter { it.kind == ExtensionKind.STREMIO }.map { it.manifestUrl },
            nuvioRepoUrls = all.filter { it.kind == ExtensionKind.NUVIO }.map { it.manifestUrl },
            m3uUrls = all.filter { it.kind == ExtensionKind.M3U }.map { it.manifestUrl }
        )
    }

    suspend fun toggleLibraryBucket(profileId: String, bucket: String, item: MediaItem, add: Boolean) {
        val key = "$profileId:$bucket:${item.id}"
        val user = auth.currentUser
        val canSync = user != null && user.isEmailVerified
        val settings = prefs.settingsFlow.first()
        if (add) {
            db.libraryDao().upsert(
                LibraryItemEntity(
                    compositeKey = key,
                    profileId = profileId,
                    bucket = bucket,
                    mediaId = item.id,
                    title = item.title,
                    type = item.type.name,
                    year = item.year,
                    posterUrl = item.posterUrl,
                    backdropUrl = item.backdropUrl,
                    rating = item.primaryRating,
                    isTamilNative = item.isTamilNative,
                    updatedAtEpochMs = System.currentTimeMillis(),
                    payloadJson = json.encodeToString(item)
                )
            )
            val syncAllowed = (bucket == "favorites" && settings.syncFavorites) ||
                (bucket == "watchlist" && settings.syncWatchlist)
            if (canSync && settings.cloudSyncEnabled && syncAllowed) {
                runCatching { cloudSync.pushLibraryItem(user!!.uid, profileId, bucket, item) }
            }
        } else {
            db.libraryDao().deleteByKey(key)
            if (canSync && settings.cloudSyncEnabled) {
                runCatching { cloudSync.deleteLibraryItem(user!!.uid, profileId, bucket, item.id) }
            }
        }
    }

    suspend fun saveWatchProgress(profileId: String, progress: WatchProgress, pushCloud: Boolean) {
        val deviceId = prefs.getOrCreateDeviceId()
        val completed = progress.completed || SyncHelpers.isCompleted(progress.positionMs, progress.durationMs)
        val normalized = progress.copy(
            percentage = SyncHelpers.computeProgressPercentage(progress.positionMs, progress.durationMs),
            completed = completed,
            lastWatchedEpochMs = System.currentTimeMillis(),
            updatedByDeviceId = deviceId
        )
        db.watchProgressDao().upsert(normalized.toEntity(profileId))
        if (pushCloud) {
            val user = auth.currentUser
            val settings = prefs.settingsFlow.first()
            if (user != null && user.isEmailVerified && settings.cloudSyncEnabled && (settings.syncContinueWatching || settings.syncWatchHistory)) {
                runCatching { cloudSync.pushWatchProgress(user.uid, profileId, normalized) }
            }
        }
    }

    suspend fun removeContinueWatching(profileId: String, mediaId: String) {
        val existing = db.watchProgressDao().getAll(profileId).find { it.mediaId == mediaId }
        db.watchProgressDao().deleteByKey("$profileId:$mediaId")
        val user = auth.currentUser
        if (user != null && user.isEmailVerified) {
            val epSuffix = if (existing?.season != null && existing.episode != null) {
                "_s${existing.season}e${existing.episode}"
            } else ""
            runCatching { cloudSync.deleteLibraryItem(user.uid, profileId, "continueWatching", "$mediaId$epSuffix") }
        }
    }

    suspend fun addSearchQuery(profileId: String, query: String) {
        val clean = query.trim()
        if (clean.isEmpty()) return
        db.searchHistoryDao().upsert(
            SearchHistoryEntity(
                compositeKey = "$profileId:${clean.lowercase()}",
                profileId = profileId,
                query = clean,
                timestampEpochMs = System.currentTimeMillis()
            )
        )
        val user = auth.currentUser
        val settings = prefs.settingsFlow.first()
        if (user != null && user.isEmailVerified && settings.cloudSyncEnabled && settings.syncSearchHistory) {
            runCatching { cloudSync.pushSearchQuery(user.uid, profileId, clean) }
        }
    }

    suspend fun clearSearchHistory(profileId: String) {
        db.searchHistoryDao().clearForProfile(profileId)
    }

    suspend fun saveAudioSyncConfig(profileId: String, config: AudioSyncConfig) {
        db.audioSyncDao().upsert(
            AudioSyncConfigEntity(
                compositeKey = "$profileId:${config.mediaId}",
                profileId = profileId,
                mediaId = config.mediaId,
                audioOffsetMs = config.audioOffsetMs,
                playbackSpeedRatio = config.playbackSpeedRatio,
                languageLabel = config.languageLabel,
                anchorsJson = json.encodeToString(config.anchors),
                updatedAtEpochMs = System.currentTimeMillis()
            )
        )
        val user = auth.currentUser
        val settings = prefs.settingsFlow.first()
        if (user != null && user.isEmailVerified && settings.cloudSyncEnabled && settings.syncAudioMappings) {
            runCatching { cloudSync.pushAudioMapping(user.uid, profileId, config) }
        }
    }

    suspend fun getAudioSyncConfig(profileId: String, mediaId: String): AudioSyncConfig? {
        val entity = db.audioSyncDao().getConfig("$profileId:$mediaId") ?: return null
        val anchors = runCatching {
            json.decodeFromString<List<SyncAnchorPoint>>(entity.anchorsJson)
        }.getOrDefault(emptyList())
        return AudioSyncConfig(
            mediaId = entity.mediaId,
            audioOffsetMs = entity.audioOffsetMs,
            playbackSpeedRatio = entity.playbackSpeedRatio,
            languageLabel = entity.languageLabel,
            anchors = anchors,
            updatedAtEpochMs = entity.updatedAtEpochMs
        )
    }

    suspend fun fetchStreamsAcrossProviders(
        media: MediaItem,
        episodeId: String? = null
    ): Pair<List<StreamSource>, List<ProviderFetchStatus>> = coroutineScope {
        val allExts = db.extensionDao().getAll().mapNotNull {
            runCatching { json.decodeFromString<ExtensionItem>(it.payloadJson) }.getOrNull()
        }
        val streamProviders = allExts.filter {
            it.enabled && it.kind == ExtensionKind.STREMIO && "stream" in it.resources
        }
        val targetId = episodeId ?: media.imdbId ?: media.id
        val stremioType = when (media.type) {
            MediaType.SERIES, MediaType.ANIME -> "series"
            MediaType.LIVE -> "tv"
            else -> "movie"
        }

        val deferred = streamProviders.map { provider ->
            async {
                val start = System.currentTimeMillis()
                try {
                    val streams = api.fetchStremioStreams(provider, stremioType, targetId)
                    val elapsed = System.currentTimeMillis() - start
                    streams to ProviderFetchStatus(
                        providerId = provider.id,
                        providerName = provider.name,
                        status = if (streams.isNotEmpty()) "ok" else "empty",
                        streamCount = streams.size,
                        latencyMs = elapsed
                    )
                } catch (e: Exception) {
                    val elapsed = System.currentTimeMillis() - start
                    emptyList<StreamSource>() to ProviderFetchStatus(
                        providerId = provider.id,
                        providerName = provider.name,
                        status = "error",
                        latencyMs = elapsed,
                        message = e.message?.take(80) ?: "Failed"
                    )
                }
            }
        }
        val results = deferred.awaitAll()
        val combined = Ranking.dedupeStreams(results.flatMap { it.first })
        val statuses = results.map { it.second }
        combined to statuses
    }

    suspend fun fetchSubtitlesAcrossProviders(media: MediaItem, episodeId: String? = null): List<SubtitleTrackInfo> =
        coroutineScope {
            val allExts = db.extensionDao().getAll().mapNotNull {
                runCatching { json.decodeFromString<ExtensionItem>(it.payloadJson) }.getOrNull()
            }
            val subProviders = allExts.filter {
                it.enabled && it.kind == ExtensionKind.STREMIO && "subtitles" in it.resources
            }
            val targetId = episodeId ?: media.imdbId ?: media.id
            val stremioType = if (media.type == MediaType.SERIES || media.type == MediaType.ANIME) "series" else "movie"
            subProviders.map { provider ->
                async {
                    runCatching { api.fetchStremioSubtitles(provider, stremioType, targetId) }
                        .getOrDefault(emptyList())
                }
            }.awaitAll().flatten()
        }

    suspend fun resolveTmdbApiKey(): String {
        val userKey = prefs.settingsFlow.first().tmdbApiKey.trim()
        return userKey.ifBlank { com.company.noir.BuildConfig.TMDB_API_KEY }
    }

    suspend fun enrichMediaDetails(item: MediaItem): MediaItem = coroutineScope {
        val apiKey = resolveTmdbApiKey()
        val cinemetaDeferred = async {
            val imdb = item.imdbId?.takeIf { it.startsWith("tt") }
                ?: item.id.takeIf { it.startsWith("tt") }?.substringBefore(':')
            if (imdb == null) {
                null
            } else {
                val stremioType = if (item.type == MediaType.SERIES || item.type == MediaType.ANIME) "series" else "movie"
                val cinemeta = BuiltinExtensions.ALL_EXTENSIONS.firstOrNull { it.id == "com.linvo.cinemeta" }
                    ?: return@async null
                runCatching { api.fetchStremioMeta(cinemeta, stremioType, imdb) }.getOrNull()
            }
        }
        val tmdbDeferred = async {
            runCatching { tmdb.enrichMedia(item, apiKey) }.getOrElse { item }
        }

        val cinemetaMeta = cinemetaDeferred.await()
        val tmdbMeta = tmdbDeferred.await()

        val base = if (cinemetaMeta != null) {
            tmdbMeta.copy(
                ratings = tmdbMeta.ratings.copy(
                    imdb = cinemetaMeta.ratings.imdb ?: tmdbMeta.ratings.imdb ?: item.ratings.imdb
                ),
                posterUrl = tmdbMeta.posterUrl ?: cinemetaMeta.posterUrl,
                backdropUrl = tmdbMeta.backdropUrl ?: cinemetaMeta.backdropUrl,
                logoUrl = tmdbMeta.logoUrl ?: cinemetaMeta.logoUrl,
                overview = tmdbMeta.overview.ifBlank { cinemetaMeta.overview },
                genres = tmdbMeta.genres.ifEmpty { cinemetaMeta.genres },
                runtimeMinutes = tmdbMeta.runtimeMinutes ?: cinemetaMeta.runtimeMinutes,
                episodes = mergeEpisodes(tmdbMeta.episodes, cinemetaMeta.episodes, cinemetaMeta.imdbId ?: tmdbMeta.imdbId)
            )
        } else {
            val imdb = tmdbMeta.imdbId ?: item.imdbId
            if (imdb != null && imdb.startsWith("tt")) {
                tmdbMeta.copy(episodes = mergeEpisodes(tmdbMeta.episodes, item.episodes, imdb))
            } else {
                tmdbMeta
            }
        }
        base
    }

    suspend fun fetchTmdbSeasonEpisodes(media: MediaItem, seasonNumber: Int): List<com.company.noir.data.model.EpisodeItem> {
        val apiKey = resolveTmdbApiKey()
        if (apiKey.isBlank()) return emptyList()
        val resolved = tmdb.resolveTmdbIdentity(media, apiKey) ?: return emptyList()
        val episodes = tmdb.fetchSeasonEpisodes(resolved.first, seasonNumber, apiKey)
        val imdb = media.imdbId?.takeIf { it.startsWith("tt") }
            ?: media.id.takeIf { it.startsWith("tt") }?.substringBefore(':')
        val existingForSeason = media.episodes.filter { it.season == seasonNumber }.associateBy { it.episode }
        return episodes.map { ep ->
            val existing = existingForSeason[ep.episode]
            ep.copy(
                id = existing?.id ?: if (imdb != null) "$imdb:${ep.season}:${ep.episode}" else ep.id,
                thumbnailUrl = ep.thumbnailUrl ?: existing?.thumbnailUrl,
                overview = ep.overview.ifBlank { existing?.overview.orEmpty() },
                runtimeMinutes = ep.runtimeMinutes ?: existing?.runtimeMinutes
            )
        }
    }

    suspend fun fetchPersonDetails(personId: Int): com.company.noir.data.model.PersonDetails? {
        val apiKey = resolveTmdbApiKey()
        if (apiKey.isBlank()) return null
        return tmdb.fetchPersonDetails(personId, apiKey)
    }

    private fun mergeEpisodes(
        tmdbEpisodes: List<com.company.noir.data.model.EpisodeItem>,
        stremioEpisodes: List<com.company.noir.data.model.EpisodeItem>,
        imdbId: String?
    ): List<com.company.noir.data.model.EpisodeItem> {
        if (tmdbEpisodes.isEmpty()) return stremioEpisodes
        if (stremioEpisodes.isEmpty()) {
            return if (imdbId != null && imdbId.startsWith("tt")) {
                tmdbEpisodes.map { ep -> ep.copy(id = "$imdbId:${ep.season}:${ep.episode}") }
            } else {
                tmdbEpisodes
            }
        }
        val stremioByKey = stremioEpisodes.associateBy { it.season to it.episode }
        val merged = tmdbEpisodes.map { ep ->
            val match = stremioByKey[ep.season to ep.episode]
            ep.copy(
                id = match?.id ?: if (imdbId != null && imdbId.startsWith("tt")) "$imdbId:${ep.season}:${ep.episode}" else ep.id,
                thumbnailUrl = ep.thumbnailUrl ?: match?.thumbnailUrl,
                overview = ep.overview.ifBlank { match?.overview.orEmpty() },
                runtimeMinutes = ep.runtimeMinutes ?: match?.runtimeMinutes,
                released = ep.released ?: match?.released
            )
        }
        val seenKeys = merged.mapTo(HashSet()) { it.season to it.episode }
        val extras = stremioEpisodes.filter { (it.season to it.episode) !in seenKeys }
        return (merged + extras).sortedWith(compareBy({ it.season }, { it.episode }))
    }

    suspend fun refreshM3uPlaylist(playlist: LiveTvPlaylist): Int {
        val allowLan = prefs.settingsFlow.first().allowLanHosts
        val defaultLang = if (playlist.id.contains("tamil", true)) "ta" else null
        val channels = api.fetchM3uPlaylist(playlist.url, playlist.id, defaultLang, allowLan)
        db.liveTvDao().deleteChannelsByPlaylist(playlist.id)
        db.liveTvDao().upsertChannels(
            channels.map { ch ->
                LiveChannelEntity(
                    id = ch.id,
                    name = ch.name,
                    url = ch.url,
                    groupName = ch.group,
                    category = ch.category.name,
                    playlistId = ch.playlistId,
                    isFavorite = ch.isFavorite,
                    isTamil = ch.isTamil,
                    isSports = ch.isSports,
                    logoUrl = ch.logoUrl,
                    payloadJson = json.encodeToString(ch)
                )
            }
        )
        db.liveTvDao().upsertPlaylist(
            LivePlaylistEntity(
                id = playlist.id,
                name = playlist.name,
                url = playlist.url,
                epgUrl = playlist.epgUrl,
                channelCount = channels.size,
                lastUpdatedEpochMs = System.currentTimeMillis(),
                isBuiltIn = playlist.isBuiltIn,
                enabled = playlist.enabled
            )
        )
        return channels.size
    }

    suspend fun setChannelFavorite(channelId: String, favorite: Boolean) {
        db.liveTvDao().setFavorite(channelId, favorite)
    }

    private fun ExtensionItem.toEntity(): ExtensionEntity = ExtensionEntity(
        id = id,
        name = name,
        kind = kind.name,
        manifestUrl = manifestUrl,
        enabled = enabled,
        isBuiltIn = isBuiltIn,
        priority = priority,
        lastCheckedEpochMs = lastCheckedEpochMs,
        payloadJson = json.encodeToString(this)
    )

    private fun WatchProgress.toEntity(profileId: String): WatchProgressEntity = WatchProgressEntity(
        compositeKey = "$profileId:$mediaId",
        profileId = profileId,
        mediaId = mediaId,
        title = title,
        type = type.name,
        posterUrl = posterUrl,
        backdropUrl = backdropUrl,
        season = season,
        episode = episode,
        episodeTitle = episodeTitle,
        positionMs = positionMs,
        durationMs = durationMs,
        percentage = percentage,
        completed = completed,
        lastWatchedEpochMs = lastWatchedEpochMs,
        updatedByDeviceId = updatedByDeviceId,
        preferredAudioOffsetMs = preferredAudioOffsetMs
    )

    private fun WatchProgressEntity.toModel(): WatchProgress = WatchProgress(
        mediaId = mediaId,
        title = title,
        type = runCatching { MediaType.valueOf(type) }.getOrDefault(MediaType.MOVIE),
        posterUrl = posterUrl,
        backdropUrl = backdropUrl,
        season = season,
        episode = episode,
        episodeTitle = episodeTitle,
        positionMs = positionMs,
        durationMs = durationMs,
        percentage = percentage,
        completed = completed,
        lastWatchedEpochMs = lastWatchedEpochMs,
        updatedByDeviceId = updatedByDeviceId,
        preferredAudioOffsetMs = preferredAudioOffsetMs
    )
}
