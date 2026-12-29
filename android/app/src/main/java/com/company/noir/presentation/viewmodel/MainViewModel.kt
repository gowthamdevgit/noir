package com.company.noir.presentation.viewmodel

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.company.noir.core.AudioSyncConfig
import com.company.noir.core.BuiltinExtensions
import com.company.noir.core.Ranking
import com.company.noir.core.SmartRankPreferences
import com.company.noir.core.SmartSourceRanker
import com.company.noir.data.local.LivePlaylistEntity
import com.company.noir.data.model.AppRemoteConfig
import com.company.noir.data.model.AppSettings
import com.company.noir.data.model.DeviceRecord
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
import com.company.noir.data.model.StreamSortMode
import com.company.noir.data.model.StreamSource
import com.company.noir.data.model.SubtitleTrackInfo
import com.company.noir.data.model.SyncStatusSummary
import com.company.noir.data.model.UserProfile
import com.company.noir.data.model.WatchProgress
import com.company.noir.data.remote.firebase.AuthResult
import com.company.noir.data.remote.firebase.SyncHelpers
import com.company.noir.data.repository.NoirRepository
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

data class HomeFeedState(
    val isLoading: Boolean = true,
    val error: String? = null,
    val heroItems: List<MediaItem> = emptyList(),
    val tamilPicks: List<MediaItem> = emptyList(),
    val trendingMovies: List<MediaItem> = emptyList(),
    val trendingSeries: List<MediaItem> = emptyList(),
    val topAnime: List<MediaItem> = emptyList()
)

data class PlayerSession(
    val media: MediaItem,
    val primaryStream: StreamSource,
    val externalAudioStream: StreamSource? = null,
    val episodeId: String? = null,
    val season: Int? = null,
    val episode: Int? = null,
    val episodeTitle: String? = null,
    val initialPositionMs: Long = 0L,
    val initialAudioOffsetMs: Long = 0L,
    val subtitles: List<SubtitleTrackInfo> = emptyList(),
    val preferredAudioLanguage: String = "Tamil",
    val secondaryAudioLanguage: String = "English"
)

data class StreamSheetState(
    val isOpen: Boolean = false,
    val media: MediaItem? = null,
    val episodeId: String? = null,
    val isLoading: Boolean = false,
    val streams: List<StreamSource> = emptyList(),
    val statuses: List<ProviderFetchStatus> = emptyList(),
    val sortMode: StreamSortMode = StreamSortMode.SMART,
    val activeFilter: String = "All",
    val error: String? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(application: Application) : AndroidViewModel(application) {

    val repository = NoirRepository(application)
    private val json = Json { prettyPrint = true; ignoreUnknownKeys = true; encodeDefaults = true }

    val settings: StateFlow<AppSettings> = repository.settingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    val activeProfileId: StateFlow<String> = repository.activeProfileIdFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, "default")

    val profiles: StateFlow<List<UserProfile>> = repository.profilesFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, listOf(UserProfile()))

    val personalServers: StateFlow<List<PersonalServerConfig>> = repository.personalServersFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val extensions: StateFlow<List<ExtensionItem>> = repository.extensionsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val liveChannels: StateFlow<List<LiveTvChannel>> = repository.liveChannelsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val livePlaylists: StateFlow<List<LiveTvPlaylist>> = repository.livePlaylistsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val currentUser: StateFlow<FirebaseUser?> = repository.auth.authStateFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, repository.auth.currentUser)

    val watchlist: StateFlow<List<MediaItem>> = activeProfileId
        .flatMapLatest { repository.observeLibraryBucket(it, "watchlist") }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val favorites: StateFlow<List<MediaItem>> = activeProfileId
        .flatMapLatest { repository.observeLibraryBucket(it, "favorites") }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val continueWatching: StateFlow<List<WatchProgress>> = activeProfileId
        .flatMapLatest { repository.observeContinueWatching(it) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val watchHistory: StateFlow<List<WatchProgress>> = activeProfileId
        .flatMapLatest { repository.observeWatchHistory(it) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val searchHistory: StateFlow<List<String>> = activeProfileId
        .flatMapLatest { repository.observeSearchHistory(it) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _homeFeed = MutableStateFlow(HomeFeedState())
    val homeFeed: StateFlow<HomeFeedState> = _homeFeed.asStateFlow()

    private val _searchResults = MutableStateFlow<List<MediaItem>>(emptyList())
    val searchResults: StateFlow<List<MediaItem>> = _searchResults.asStateFlow()

    private val _isSearching = MutableStateFlow(false)
    val isSearching: StateFlow<Boolean> = _isSearching.asStateFlow()

    private val _selectedMedia = MutableStateFlow<MediaItem?>(null)
    val selectedMedia: StateFlow<MediaItem?> = _selectedMedia.asStateFlow()

    private val _isLoadingDetails = MutableStateFlow(false)
    val isLoadingDetails: StateFlow<Boolean> = _isLoadingDetails.asStateFlow()

    private val _streamSheet = MutableStateFlow(StreamSheetState())
    val streamSheet: StateFlow<StreamSheetState> = _streamSheet.asStateFlow()

    private val _playerSession = MutableStateFlow<PlayerSession?>(null)
    val playerSession: StateFlow<PlayerSession?> = _playerSession.asStateFlow()

    private val _installPreview = MutableStateFlow<ExtensionInstallPreview?>(null)
    val installPreview: StateFlow<ExtensionInstallPreview?> = _installPreview.asStateFlow()

    private val _isInspecting = MutableStateFlow(false)
    val isInspecting: StateFlow<Boolean> = _isInspecting.asStateFlow()

    private val _devices = MutableStateFlow<List<DeviceRecord>>(emptyList())
    val devices: StateFlow<List<DeviceRecord>> = _devices.asStateFlow()

    private val _remoteConfig = MutableStateFlow(AppRemoteConfig())
    val remoteConfig: StateFlow<AppRemoteConfig> = _remoteConfig.asStateFlow()

    private val _syncStatus = MutableStateFlow(SyncStatusSummary())
    val syncStatus: StateFlow<SyncStatusSummary> = _syncStatus.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private val _isAuthBusy = MutableStateFlow(false)
    val isAuthBusy: StateFlow<Boolean> = _isAuthBusy.asStateFlow()

    private val _authError = MutableStateFlow<String?>(null)
    val authError: StateFlow<String?> = _authError.asStateFlow()

    private var lastCloudProgressPushMs: Long = 0L

    init {
        viewModelScope.launch {
            repository.ensureBuiltinExtensionsSeeded()
            loadHomeFeed()
            runCatching {
                val appCfg = repository.cloudSync.fetchAppConfig()
                _remoteConfig.value = repository.remoteConfig.fetchRemoteConfig(appCfg)
            }
            val usage = SyncHelpers.estimateDailyFirestoreUsage()
            _syncStatus.update {
                it.copy(
                    estimatedDailyReads = usage.dailyReads,
                    estimatedDailyWrites = usage.dailyWrites
                )
            }
        }
        viewModelScope.launch {
            currentUser.collect { user ->
                repository.cloudSync.clearListeners()
                if (user != null && repository.cloudSync.isConfigured) {
                    if (user.isEmailVerified) {
                        val deviceId = repository.prefs.getOrCreateDeviceId()
                        runCatching {
                            val defaultProf = profiles.value.firstOrNull() ?: UserProfile()
                            repository.cloudSync.ensureUserAndDefaultProfile(user, defaultProf)
                            repository.cloudSync.registerDevice(user.uid, deviceId)
                            _devices.value = repository.cloudSync.fetchDevices(user.uid)
                            val remoteProfiles = repository.cloudSync.fetchProfiles(user.uid)
                            if (remoteProfiles.isNotEmpty()) {
                                repository.prefs.saveProfiles(remoteProfiles)
                            }
                            _syncStatus.update { it.copy(state = "synced", lastError = null) }
                        }.onFailure { err ->
                            _syncStatus.update { it.copy(state = "error", lastError = err.message) }
                        }
                    } else {
                        _syncStatus.update { it.copy(state = "unverified", lastError = "Verify email to enable cloud sync") }
                    }
                    repository.cloudSync.listenContinueWatching(user.uid, activeProfileId.value) { remoteList ->
                        viewModelScope.launch {
                            remoteList.forEach { remote ->
                                repository.saveWatchProgress(activeProfileId.value, remote, pushCloud = false)
                            }
                        }
                    }
                } else {
                    _devices.value = emptyList()
                    _syncStatus.update { it.copy(state = "idle", lastError = null) }
                }
            }
        }
    }

    fun showMessage(msg: String) {
        _toastMessage.value = msg
    }

    fun clearMessage() {
        _toastMessage.value = null
    }

    fun loadHomeFeed() {
        viewModelScope.launch {
            _homeFeed.update { it.copy(isLoading = true, error = null) }
            val allExts = BuiltinExtensions.ALL_EXTENSIONS
            val seetiyo = allExts.find { it.id == "community.seetiyo" }
            val cinemeta = allExts.find { it.id == "com.linvo.cinemeta" }
            val regional = allExts.find { it.id == "org.nuvio.regionalcatalog" }

            val tamilDeferred = async {
                runCatching {
                    seetiyo?.let { repository.api.fetchStremioCatalog(it, "movie", "ta_latest") }.orEmpty()
                }.getOrElse {
                    runCatching {
                        regional?.let { repository.api.fetchStremioCatalog(it, "movie", "regional.movie.ta.popular") }.orEmpty()
                    }.getOrDefault(emptyList())
                }
            }
            val moviesDeferred = async {
                runCatching {
                    cinemeta?.let { repository.api.fetchStremioCatalog(it, "movie", "top") }.orEmpty()
                }.getOrDefault(emptyList())
            }
            val seriesDeferred = async {
                runCatching {
                    cinemeta?.let { repository.api.fetchStremioCatalog(it, "series", "top") }.orEmpty()
                }.getOrDefault(emptyList())
            }
            val animeDeferred = async {
                runCatching { repository.api.fetchAniListTrending(18) }.getOrDefault(emptyList())
            }

            val tamil = tamilDeferred.await()
            val movies = moviesDeferred.await()
            val series = seriesDeferred.await()
            val anime = animeDeferred.await()
            val heroes = (tamil.take(3) + movies.take(3) + anime.take(2)).filter { !it.backdropUrl.isNullOrBlank() || !it.posterUrl.isNullOrBlank() }

            _homeFeed.value = HomeFeedState(
                isLoading = false,
                error = if (tamil.isEmpty() && movies.isEmpty() && series.isEmpty() && anime.isEmpty()) {
                    "Could not reach discovery catalogs. Check your connection and retry."
                } else null,
                heroItems = heroes.take(6),
                tamilPicks = tamil.take(20),
                trendingMovies = movies.take(20),
                trendingSeries = series.take(20),
                topAnime = anime
            )
        }
    }

    fun search(query: String) {
        val clean = query.trim()
        if (clean.isEmpty()) {
            _searchResults.value = emptyList()
            return
        }
        viewModelScope.launch {
            _isSearching.value = true
            repository.addSearchQuery(activeProfileId.value, clean)
            val cinemeta = BuiltinExtensions.ALL_EXTENSIONS.find { it.id == "com.linvo.cinemeta" }
            val seetiyo = BuiltinExtensions.ALL_EXTENSIONS.find { it.id == "community.seetiyo" }

            val results = listOf(
                async { runCatching { seetiyo?.let { repository.api.fetchStremioCatalog(it, "movie", "ta_search_movies", searchQuery = clean) }.orEmpty() }.getOrDefault(emptyList()) },
                async { runCatching { cinemeta?.let { repository.api.fetchStremioCatalog(it, "movie", "top", searchQuery = clean) }.orEmpty() }.getOrDefault(emptyList()) },
                async { runCatching { cinemeta?.let { repository.api.fetchStremioCatalog(it, "series", "top", searchQuery = clean) }.orEmpty() }.getOrDefault(emptyList()) },
                async { runCatching { repository.api.searchAniList(clean, 12) }.getOrDefault(emptyList()) }
            ).awaitAll().flatten()

            val deduped = results.distinctBy { it.id }
            _searchResults.value = Ranking.rankMediaByQuery(deduped, clean)
            _isSearching.value = false
        }
    }

    fun clearSearchHistory() {
        viewModelScope.launch { repository.clearSearchHistory(activeProfileId.value) }
    }

    fun openDetails(item: MediaItem) {
        _selectedMedia.value = item
        viewModelScope.launch {
            _isLoadingDetails.value = true
            val cinemeta = BuiltinExtensions.ALL_EXTENSIONS.find { it.id == "com.linvo.cinemeta" }
            val targetType = if (item.type == MediaType.SERIES || item.type == MediaType.ANIME) "series" else "movie"
            val enriched = if (cinemeta != null && item.id.startsWith("tt")) {
                runCatching { repository.api.fetchStremioMeta(cinemeta, targetType, item.id) }.getOrNull()
            } else null
            if (enriched != null) {
                _selectedMedia.value = enriched.copy(
                    isTamilNative = item.isTamilNative || enriched.isTamilNative,
                    posterUrl = enriched.posterUrl ?: item.posterUrl,
                    backdropUrl = enriched.backdropUrl ?: item.backdropUrl
                )
            }
            _isLoadingDetails.value = false
        }
    }

    private fun resolveActiveAudioLanguage(): String {
        val profileLang = profiles.value
            .find { it.id == activeProfileId.value }
            ?.preferredLanguage
            ?.takeIf { it.isNotBlank() }
        return (profileLang ?: settings.value.preferredAudioLanguage).ifBlank { "Tamil" }
    }

    fun openStreamSheet(media: MediaItem, episodeId: String? = null) {
        _streamSheet.value = StreamSheetState(isOpen = true, media = media, episodeId = episodeId, isLoading = true)
        viewModelScope.launch {
            val activeLang = resolveActiveAudioLanguage()
            val (streams, statuses) = repository.fetchStreamsAcrossProviders(media, episodeId)
            val ranked = SmartSourceRanker.rankStreams(
                streams,
                sortMode = _streamSheet.value.sortMode,
                prefs = SmartRankPreferences(
                    preferredLanguage = activeLang,
                    prioritizeTamil = activeLang.equals("Tamil", true) || settings.value.prioritizeTamilAudio
                )
            )
            _streamSheet.update {
                it.copy(
                    isLoading = false,
                    streams = ranked,
                    statuses = statuses,
                    error = if (ranked.isEmpty()) "No playable streams returned by enabled providers." else null
                )
            }
        }
    }

    fun closeStreamSheet() {
        _streamSheet.update { it.copy(isOpen = false) }
    }

    fun updateStreamSort(mode: StreamSortMode) {
        val activeLang = resolveActiveAudioLanguage()
        _streamSheet.update { state ->
            val ranked = SmartSourceRanker.rankStreams(
                state.streams,
                sortMode = mode,
                prefs = SmartRankPreferences(
                    preferredLanguage = activeLang,
                    prioritizeTamil = activeLang.equals("Tamil", true) || settings.value.prioritizeTamilAudio
                )
            )
            state.copy(sortMode = mode, streams = ranked)
        }
    }

    fun updateStreamFilter(filter: String) {
        _streamSheet.update { it.copy(activeFilter = filter) }
    }

    fun probeStreamHealth(stream: StreamSource) {
        val url = stream.url ?: return
        viewModelScope.launch {
            val (status, latency) = repository.api.probeStreamHealth(url, stream.headers, settings.value.allowLanHosts)
            _streamSheet.update { state ->
                state.copy(
                    streams = state.streams.map {
                        if (it.id == stream.id) it.copy(healthStatus = status, latencyMs = latency) else it
                    }
                )
            }
            showMessage(if (status == "ok") "Stream reachable (${latency}ms)" else "Stream unreachable")
        }
    }

    fun startPlayback(
        media: MediaItem,
        primaryStream: StreamSource,
        externalAudioStream: StreamSource? = null,
        episodeId: String? = null,
        season: Int? = null,
        episode: Int? = null,
        episodeTitle: String? = null
    ) {
        viewModelScope.launch {
            val existingProgress = continueWatching.value.find { it.mediaId == media.id }
            val syncCfg = repository.getAudioSyncConfig(activeProfileId.value, media.id)
            val subtitles = if (primaryStream.isLive) emptyList() else {
                repository.fetchSubtitlesAcrossProviders(media, episodeId)
            }
            val activeLang = resolveActiveAudioLanguage()
            _streamSheet.update { it.copy(isOpen = false) }
            _playerSession.value = PlayerSession(
                media = media,
                primaryStream = primaryStream,
                externalAudioStream = externalAudioStream,
                episodeId = episodeId,
                season = season,
                episode = episode,
                episodeTitle = episodeTitle,
                initialPositionMs = if (existingProgress?.completed == false) existingProgress.positionMs else 0L,
                initialAudioOffsetMs = syncCfg?.audioOffsetMs ?: existingProgress?.preferredAudioOffsetMs ?: 0L,
                subtitles = subtitles,
                preferredAudioLanguage = activeLang,
                secondaryAudioLanguage = settings.value.secondaryAudioLanguage
            )
        }
    }

    fun playLiveChannel(channel: LiveTvChannel) {
        val media = MediaItem(
            id = channel.id,
            title = channel.name,
            type = MediaType.LIVE,
            posterUrl = channel.logoUrl,
            backdropUrl = channel.logoUrl,
            isTamilNative = channel.isTamil
        )
        val stream = StreamSource(
            id = "live_${channel.id}",
            providerId = channel.playlistId,
            providerName = channel.group,
            title = channel.currentProgram?.title ?: channel.name,
            url = channel.url,
            isDirectPlayable = true,
            isLive = true,
            hasTamilAudio = channel.isTamil,
            headers = channel.headers
        )
        startPlayback(media, stream)
    }

    fun updatePlaybackProgress(
        media: MediaItem,
        positionMs: Long,
        durationMs: Long,
        audioOffsetMs: Long,
        forceCloudFlush: Boolean = false
    ) {
        if (media.type == MediaType.LIVE || durationMs <= 0L) return
        val now = System.currentTimeMillis()
        val shouldPushCloud = forceCloudFlush || (now - lastCloudProgressPushMs) >= 60_000L
        if (shouldPushCloud) lastCloudProgressPushMs = now
        viewModelScope.launch {
            repository.saveWatchProgress(
                activeProfileId.value,
                WatchProgress(
                    mediaId = media.id,
                    title = media.title,
                    type = media.type,
                    posterUrl = media.posterUrl,
                    backdropUrl = media.backdropUrl,
                    season = _playerSession.value?.season,
                    episode = _playerSession.value?.episode,
                    episodeTitle = _playerSession.value?.episodeTitle,
                    positionMs = positionMs,
                    durationMs = durationMs,
                    preferredAudioOffsetMs = audioOffsetMs
                ),
                pushCloud = shouldPushCloud
            )
        }
    }

    fun saveAudioOffset(mediaId: String, offsetMs: Long, languageLabel: String = "Tamil") {
        viewModelScope.launch {
            repository.saveAudioSyncConfig(
                activeProfileId.value,
                AudioSyncConfig(mediaId = mediaId, audioOffsetMs = offsetMs, languageLabel = languageLabel)
            )
        }
    }

    fun clearExternalAudioFromSession() {
        _playerSession.update { it?.copy(externalAudioStream = null) }
        showMessage("Switched to embedded audio tracks")
    }

    fun closePlayer() {
        _playerSession.value = null
    }

    fun toggleWatchlist(item: MediaItem) {
        val exists = watchlist.value.any { it.id == item.id }
        viewModelScope.launch {
            repository.toggleLibraryBucket(activeProfileId.value, "watchlist", item, add = !exists)
            showMessage(if (exists) "Removed from Watchlist" else "Added to Watchlist")
        }
    }

    fun toggleFavorite(item: MediaItem) {
        val exists = favorites.value.any { it.id == item.id }
        viewModelScope.launch {
            repository.toggleLibraryBucket(activeProfileId.value, "favorites", item, add = !exists)
            showMessage(if (exists) "Removed from Favorites" else "Added to Favorites")
        }
    }

    fun removeFromContinueWatching(mediaId: String) {
        viewModelScope.launch { repository.removeContinueWatching(activeProfileId.value, mediaId) }
    }

    fun toggleExtension(ext: ExtensionItem, enabled: Boolean) {
        viewModelScope.launch { repository.toggleExtension(ext, enabled) }
    }

    fun deleteExtension(extId: String) {
        viewModelScope.launch {
            repository.deleteExtension(extId)
            showMessage("Extension removed")
        }
    }

    fun inspectExtensionUrl(url: String) {
        viewModelScope.launch {
            _isInspecting.value = true
            _installPreview.value = null
            runCatching { repository.inspectExtension(url) }
                .onSuccess { _installPreview.value = it }
                .onFailure { showMessage(it.message ?: "Failed to inspect URL") }
            _isInspecting.value = false
        }
    }

    fun confirmInstallPreview() {
        val p = _installPreview.value ?: return
        if (!p.isSupported) return
        viewModelScope.launch {
            val ext = ExtensionItem(
                id = "custom_${p.manifestUrl.hashCode()}",
                name = p.name,
                kind = p.kind,
                manifestUrl = p.manifestUrl,
                version = p.version,
                description = p.description,
                iconUrl = p.iconUrl,
                types = p.types,
                resources = p.resources,
                catalogs = p.catalogs
            )
            repository.upsertExtension(ext)
            if (p.kind == ExtensionKind.M3U) {
                repository.refreshM3uPlaylist(
                    LiveTvPlaylist(id = ext.id, name = ext.name, url = ext.manifestUrl)
                )
            }
            _installPreview.value = null
            showMessage("Installed ${ext.name}")
        }
    }

    fun clearInstallPreview() {
        _installPreview.value = null
    }

    fun exportExtensionsJson(onResult: (String) -> Unit) {
        viewModelScope.launch {
            val backup = repository.exportExtensionsBackup()
            onResult(json.encodeToString(backup))
        }
    }

    fun importExtensionsJson(rawJson: String) {
        viewModelScope.launch {
            runCatching {
                val backup = json.decodeFromString<ExtensionConfigBackup>(rawJson)
                var count = 0
                (backup.stremioUrls + backup.nuvioRepoUrls + backup.m3uUrls).distinct().forEach { url ->
                    runCatching {
                        val p = repository.inspectExtension(url)
                        if (p.isSupported) {
                            repository.upsertExtension(
                                ExtensionItem(
                                    id = "import_${url.hashCode()}",
                                    name = p.name,
                                    kind = p.kind,
                                    manifestUrl = url,
                                    version = p.version,
                                    description = p.description,
                                    types = p.types,
                                    resources = p.resources,
                                    catalogs = p.catalogs
                                )
                            )
                            count++
                        }
                    }
                }
                showMessage("Imported $count extensions")
            }.onFailure {
                showMessage("Invalid backup JSON format")
            }
        }
    }

    fun refreshPlaylist(playlist: LiveTvPlaylist) {
        viewModelScope.launch {
            showMessage("Refreshing ${playlist.name}...")
            runCatching { repository.refreshM3uPlaylist(playlist) }
                .onSuccess { count -> showMessage("Loaded $count channels from ${playlist.name}") }
                .onFailure { showMessage("Failed to load playlist: ${it.message}") }
        }
    }

    fun addCustomPlaylist(name: String, url: String) {
        viewModelScope.launch {
            val pl = LiveTvPlaylist(
                id = "custom_pl_${url.hashCode()}",
                name = name.ifBlank { "Custom IPTV" },
                url = url.trim(),
                isBuiltIn = false,
                enabled = true
            )
            repository.db.liveTvDao().upsertPlaylist(
                LivePlaylistEntity(pl.id, pl.name, pl.url, isBuiltIn = false, enabled = true)
            )
            refreshPlaylist(pl)
        }
    }

    fun toggleChannelFavorite(channel: LiveTvChannel) {
        viewModelScope.launch {
            repository.setChannelFavorite(channel.id, !channel.isFavorite)
        }
    }

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        viewModelScope.launch {
            val updated = repository.prefs.updateSettings(transform)
            val user = currentUser.value
            if (user != null && user.isEmailVerified && updated.cloudSyncEnabled && updated.syncSettings) {
                runCatching { repository.cloudSync.pushSettings(user.uid, activeProfileId.value, updated) }
            }
        }
    }

    fun addPersonalServer(server: PersonalServerConfig) {
        viewModelScope.launch {
            repository.prefs.savePersonalServers(personalServers.value + server)
            showMessage("Added ${server.name}")
        }
    }

    fun removePersonalServer(serverId: String) {
        viewModelScope.launch {
            repository.prefs.savePersonalServers(personalServers.value.filterNot { it.id == serverId })
        }
    }

    fun selectProfile(profile: UserProfile) {
        viewModelScope.launch {
            val lang = profile.preferredLanguage.ifBlank { "Tamil" }
            repository.prefs.setActiveProfileId(profile.id)
            updateSettings {
                it.copy(
                    preferredAudioLanguage = lang,
                    prioritizeTamilAudio = lang.equals("Tamil", ignoreCase = true)
                )
            }
            showMessage("Switched to ${profile.name} ($lang)")
        }
    }

    fun addProfile(
        name: String,
        avatarHex: String,
        isKids: Boolean,
        pin: String?,
        preferredLanguage: String = "Tamil"
    ) {
        viewModelScope.launch {
            val cleanLang = preferredLanguage.ifBlank { "Tamil" }
            val p = UserProfile(
                id = "prof_${System.currentTimeMillis()}",
                name = name.trim().ifBlank { "Member" },
                avatarColorHex = avatarHex,
                avatarInitials = name.trim().take(1).uppercase().ifBlank { "N" },
                isKids = isKids,
                preferredLanguage = cleanLang,
                pinHash = pin?.takeIf { it.isNotBlank() }?.let { SyncHelpers.hashProfilePin(it) },
                createdAtEpochMs = System.currentTimeMillis(),
                updatedAtEpochMs = System.currentTimeMillis()
            )
            val updated = profiles.value + p
            repository.prefs.saveProfiles(updated)
            currentUser.value?.takeIf { it.isEmailVerified }?.let { user ->
                runCatching {
                    repository.cloudSync.ensureUserAndDefaultProfile(user, updated.first())
                    repository.cloudSync.upsertProfile(user.uid, p)
                }
            }
            showMessage("Profile created")
        }
    }

    fun updateProfile(
        profileId: String,
        name: String,
        avatarHex: String,
        isKids: Boolean,
        preferredLanguage: String
    ) {
        viewModelScope.launch {
            val cleanLang = preferredLanguage.ifBlank { "Tamil" }
            val cleanName = name.trim().ifBlank { "Member" }
            val updated = profiles.value.map { existing ->
                if (existing.id == profileId) {
                    existing.copy(
                        name = cleanName,
                        avatarColorHex = avatarHex,
                        avatarInitials = cleanName.take(1).uppercase().ifBlank { "N" },
                        isKids = isKids,
                        preferredLanguage = cleanLang,
                        updatedAtEpochMs = System.currentTimeMillis()
                    )
                } else existing
            }
            repository.prefs.saveProfiles(updated)
            val target = updated.find { it.id == profileId }
            if (profileId == activeProfileId.value) {
                updateSettings {
                    it.copy(
                        preferredAudioLanguage = cleanLang,
                        prioritizeTamilAudio = cleanLang.equals("Tamil", ignoreCase = true)
                    )
                }
            }
            if (target != null) {
                currentUser.value?.takeIf { it.isEmailVerified }?.let { user ->
                    runCatching {
                        repository.cloudSync.ensureUserAndDefaultProfile(user, updated.first())
                        repository.cloudSync.upsertProfile(user.uid, target)
                    }
                }
            }
            showMessage("Profile updated")
        }
    }

    fun updateActiveProfileLanguage(language: String) {
        val cleanLang = language.ifBlank { "Tamil" }
        val currentId = activeProfileId.value
        val active = profiles.value.find { it.id == currentId } ?: UserProfile(id = currentId)
        updateProfile(
            profileId = active.id,
            name = active.name,
            avatarHex = active.avatarColorHex,
            isKids = active.isKids,
            preferredLanguage = cleanLang
        )
    }

    fun signInEmail(email: String, password: String, onSuccess: () -> Unit) {
        viewModelScope.launch {
            _isAuthBusy.value = true
            _authError.value = null
            when (val res = repository.auth.signInWithEmail(email, password)) {
                is AuthResult.Success -> {
                    showMessage("Signed in as ${res.user.email}")
                    onSuccess()
                }
                is AuthResult.Error -> _authError.value = res.message
            }
            _isAuthBusy.value = false
        }
    }

    fun registerEmail(name: String, email: String, password: String, onSuccess: () -> Unit) {
        viewModelScope.launch {
            _isAuthBusy.value = true
            _authError.value = null
            when (val res = repository.auth.registerWithEmail(name, email, password)) {
                is AuthResult.Success -> {
                    showMessage("Account created. Check your email to verify.")
                    onSuccess()
                }
                is AuthResult.Error -> _authError.value = res.message
            }
            _isAuthBusy.value = false
        }
    }

    fun signInGoogle(activityContext: Context, onSuccess: () -> Unit) {
        viewModelScope.launch {
            _isAuthBusy.value = true
            _authError.value = null
            when (val res = repository.auth.signInWithGoogle(activityContext)) {
                is AuthResult.Success -> {
                    showMessage("Welcome, ${res.user.displayName ?: res.user.email}")
                    onSuccess()
                }
                is AuthResult.Error -> _authError.value = res.message
            }
            _isAuthBusy.value = false
        }
    }

    fun sendPasswordReset(email: String) {
        viewModelScope.launch {
            when (val res = repository.auth.sendPasswordReset(email)) {
                is AuthResult.Success -> showMessage("Password reset email sent")
                is AuthResult.Error -> showMessage(res.message)
            }
        }
    }

    fun resendEmailVerification() {
        viewModelScope.launch {
            repository.auth.sendEmailVerification()
                .onSuccess { showMessage("Verification email sent") }
                .onFailure { showMessage(it.message ?: "Could not send verification email") }
        }
    }

    fun refreshEmailVerification() {
        viewModelScope.launch {
            val refreshed = repository.auth.reloadCurrentUser()
            if (refreshed?.isEmailVerified == true) {
                val deviceId = repository.prefs.getOrCreateDeviceId()
                runCatching {
                    repository.cloudSync.ensureUserAndDefaultProfile(refreshed, profiles.value.firstOrNull() ?: UserProfile())
                    repository.cloudSync.registerDevice(refreshed.uid, deviceId)
                    _devices.value = repository.cloudSync.fetchDevices(refreshed.uid)
                }
                _syncStatus.update { it.copy(state = "synced", lastError = null) }
                showMessage("Email verified! Cloud sync enabled.")
            } else {
                showMessage("Email is still awaiting verification.")
            }
        }
    }

    fun signOut() {
        repository.auth.signOut()
        repository.cloudSync.clearListeners()
        showMessage("Signed out")
    }

    fun deleteAccount(onDone: () -> Unit) {
        viewModelScope.launch {
            val user = currentUser.value ?: return@launch
            if (user.isEmailVerified) {
                repository.cloudSync.deleteAllUserData(user.uid)
            }
            repository.auth.deleteAccount()
                .onSuccess {
                    showMessage("Account deleted")
                    onDone()
                }
                .onFailure { showMessage(it.message ?: "Re-authenticate before deleting account") }
        }
    }

    fun triggerManualCloudSync() {
        val user = currentUser.value
        if (user == null) {
            showMessage("Sign in to enable cloud sync")
            return
        }
        if (!user.isEmailVerified) {
            showMessage("Verify your email address to enable cloud sync")
            return
        }
        viewModelScope.launch {
            _syncStatus.update { it.copy(state = "syncing", lastError = null) }
            runCatching {
                val uid = user.uid
                val deviceId = repository.prefs.getOrCreateDeviceId()
                repository.cloudSync.ensureUserAndDefaultProfile(user, profiles.value.firstOrNull() ?: UserProfile())
                repository.cloudSync.registerDevice(uid, deviceId)
                repository.cloudSync.pushSettings(uid, activeProfileId.value, settings.value)
                watchHistory.value.take(20).forEach {
                    repository.cloudSync.pushWatchProgress(uid, activeProfileId.value, it)
                }
                watchlist.value.take(30).forEach {
                    repository.cloudSync.pushLibraryItem(uid, activeProfileId.value, "watchlist", it)
                }
                favorites.value.take(30).forEach {
                    repository.cloudSync.pushLibraryItem(uid, activeProfileId.value, "favorites", it)
                }
                extensions.value.take(40).forEach {
                    repository.cloudSync.pushExtension(uid, it)
                }
                val now = System.currentTimeMillis()
                repository.prefs.setLastCloudSync(now)
                _devices.value = repository.cloudSync.fetchDevices(uid)
                _syncStatus.update { it.copy(state = "synced", lastSyncedEpochMs = now) }
                showMessage("Cloud sync complete")
            }.onFailure { err ->
                _syncStatus.update { it.copy(state = "error", lastError = err.message) }
                showMessage("Sync failed: ${err.message}")
            }
        }
    }

    fun createCloudBackup() {
        val user = currentUser.value ?: run {
            showMessage("Sign in to create a cloud backup")
            return
        }
        if (!user.isEmailVerified) {
            showMessage("Verify your email address before creating a cloud backup")
            return
        }
        viewModelScope.launch {
            runCatching {
                repository.cloudSync.ensureUserAndDefaultProfile(user, profiles.value.firstOrNull() ?: UserProfile())
                val entries = watchlist.value.map {
                    mapOf("bucket" to "watchlist", "mediaId" to it.id, "title" to it.title, "type" to it.type.name)
                } + favorites.value.map {
                    mapOf("bucket" to "favorites", "mediaId" to it.id, "title" to it.title, "type" to it.type.name)
                }
                val id = repository.cloudSync.createChunkedBackup(user.uid, "Manual Backup", entries)
                showMessage(if (id != null) "Backup saved ($id)" else "Backup skipped: Firebase not configured")
            }.onFailure { err ->
                showMessage("Backup failed: ${err.message}")
            }
        }
    }

    fun removeDevice(deviceId: String) {
        val uid = currentUser.value?.uid ?: return
        viewModelScope.launch {
            runCatching {
                repository.cloudSync.removeDevice(uid, deviceId)
                _devices.value = repository.cloudSync.fetchDevices(uid)
                showMessage("Device revoked")
            }
        }
    }
}
