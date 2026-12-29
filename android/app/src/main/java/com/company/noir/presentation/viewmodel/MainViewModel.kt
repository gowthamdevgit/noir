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
import com.company.noir.core.StreamFilterOption
import com.company.noir.core.TorrentPlaybackState
import com.company.noir.data.local.LivePlaylistEntity
import com.company.noir.data.model.ActorCreditItem
import com.company.noir.data.model.AppRemoteConfig
import com.company.noir.data.model.AppSettings
import com.company.noir.data.model.DeviceRecord
import com.company.noir.data.model.EpisodeItem
import com.company.noir.data.model.ExtensionConfigBackup
import com.company.noir.data.model.ExtensionInstallPreview
import com.company.noir.data.model.ExtensionItem
import com.company.noir.data.model.ExtensionKind
import com.company.noir.data.model.LiveTvChannel
import com.company.noir.data.model.LiveTvPlaylist
import com.company.noir.data.model.MediaItem
import com.company.noir.data.model.MediaRatings
import com.company.noir.data.model.MediaType
import com.company.noir.data.model.PersonDetails
import com.company.noir.data.model.PersonalServerConfig
import com.company.noir.data.model.ProviderFetchStatus
import com.company.noir.data.model.StreamHealthReport
import com.company.noir.data.model.StreamHealthState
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.withContext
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
    val candidateStreams: List<StreamSource> = emptyList(),
    val failedStreamIds: Set<String> = emptySet(),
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
    val isProbingHealth: Boolean = false,
    val checkedCount: Int = 0,
    val totalToCheck: Int = 0,
    val hasUserInteracted: Boolean = false,
    val streams: List<StreamSource> = emptyList(),
    val statuses: List<ProviderFetchStatus> = emptyList(),
    val sortMode: StreamSortMode = StreamSortMode.SMART,
    val activeFilter: String = StreamFilterOption.ALL.label,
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

    private val _detailsError = MutableStateFlow<String?>(null)
    val detailsError: StateFlow<String?> = _detailsError.asStateFlow()

    private val _loadingSeason = MutableStateFlow<Int?>(null)
    val loadingSeason: StateFlow<Int?> = _loadingSeason.asStateFlow()

    private val _selectedPerson = MutableStateFlow<PersonDetails?>(null)
    val selectedPerson: StateFlow<PersonDetails?> = _selectedPerson.asStateFlow()

    private val _isLoadingPerson = MutableStateFlow(false)
    val isLoadingPerson: StateFlow<Boolean> = _isLoadingPerson.asStateFlow()

    private val _personError = MutableStateFlow<String?>(null)
    val personError: StateFlow<String?> = _personError.asStateFlow()

    private val _verifiedPlayedIds = MutableStateFlow<Set<String>>(emptySet())
    private var detailsJob: Job? = null
    private var personJob: Job? = null
    private var healthCheckJob: Job? = null
    private var supportedCodecsCache: Set<String> = emptySet()

    private val _streamSheet = MutableStateFlow(StreamSheetState())
    val streamSheet: StateFlow<StreamSheetState> = _streamSheet.asStateFlow()

    private val _playerSession = MutableStateFlow<PlayerSession?>(null)
    val playerSession: StateFlow<PlayerSession?> = _playerSession.asStateFlow()

    val torrentState: StateFlow<TorrentPlaybackState> = repository.torrentEngine.state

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
        viewModelScope.launch(Dispatchers.Default) {
            supportedCodecsCache = SmartSourceRanker.detectDeviceVideoCodecs()
        }
        viewModelScope.launch {
            var firstEmit = true
            repository.networkEpochFlow.collect {
                if (firstEmit) {
                    firstEmit = false
                    return@collect
                }
                val sheet = _streamSheet.value
                if (sheet.isOpen && sheet.streams.isNotEmpty() && !sheet.isLoading) {
                    runBackgroundHealthChecks(
                        streams = sheet.streams,
                        prioritizeIds = sheet.streams.take(6).mapTo(HashSet()) { it.id },
                        forceRefresh = true
                    )
                }
            }
        }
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
        detailsJob?.cancel()
        _selectedMedia.value = item
        _detailsError.value = null
        detailsJob = viewModelScope.launch {
            _isLoadingDetails.value = true
            runCatching { repository.enrichMediaDetails(item) }
                .onSuccess { enriched ->
                    _selectedMedia.value = enriched.copy(
                        isTamilNative = item.isTamilNative || enriched.isTamilNative,
                        posterUrl = enriched.posterUrl ?: item.posterUrl,
                        backdropUrl = enriched.backdropUrl ?: item.backdropUrl
                    )
                }
                .onFailure { err ->
                    _detailsError.value = err.message ?: "Unable to load full metadata"
                }
            _isLoadingDetails.value = false
        }
    }

    fun loadSeasonEpisodes(seasonNumber: Int) {
        val current = _selectedMedia.value ?: return
        if (current.episodes.any { it.season == seasonNumber }) return
        viewModelScope.launch {
            _loadingSeason.value = seasonNumber
            runCatching { repository.fetchTmdbSeasonEpisodes(current, seasonNumber) }
                .onSuccess { loaded ->
                    if (loaded.isNotEmpty()) {
                        _selectedMedia.update { media ->
                            if (media == null || media.id != current.id) media
                            else {
                                val merged = (media.episodes.filter { it.season != seasonNumber } + loaded)
                                    .sortedWith(compareBy({ it.season }, { it.episode }))
                                media.copy(episodes = merged)
                            }
                        }
                    }
                }
            _loadingSeason.value = null
        }
    }

    fun openPerson(personId: Int) {
        personJob?.cancel()
        _selectedPerson.value = null
        _personError.value = null
        personJob = viewModelScope.launch {
            _isLoadingPerson.value = true
            runCatching { repository.fetchPersonDetails(personId) }
                .onSuccess { person ->
                    if (person != null) {
                        _selectedPerson.value = person
                    } else {
                        _personError.value = "Actor profile not found"
                    }
                }
                .onFailure { err ->
                    _personError.value = err.message ?: "Failed to load actor profile"
                }
            _isLoadingPerson.value = false
        }
    }

    fun openCreditDetails(credit: ActorCreditItem) {
        val prefix = if (credit.mediaType == MediaType.SERIES || credit.mediaType == MediaType.ANIME) "tv" else "movie"
        val stub = MediaItem(
            id = "tmdb:$prefix:${credit.tmdbId}",
            tmdbId = credit.tmdbId,
            title = credit.title,
            type = credit.mediaType,
            year = credit.year,
            posterUrl = credit.posterUrl,
            backdropUrl = credit.backdropUrl,
            ratings = MediaRatings(tmdb = credit.rating),
            popularity = credit.popularity
        )
        openDetails(stub)
    }

    private suspend fun buildRankPrefs(): SmartRankPreferences {
        if (supportedCodecsCache.isEmpty()) {
            supportedCodecsCache = withContext(Dispatchers.Default) {
                SmartSourceRanker.detectDeviceVideoCodecs()
            }
        }
        val activeLang = resolveActiveAudioLanguage()
        val qualityPrefHeight = when (settings.value.defaultQuality.uppercase()) {
            "4K", "2160P" -> 2160
            "720P" -> 720
            else -> 1080
        }
        return SmartRankPreferences(
            preferredLanguage = activeLang,
            prioritizeTamil = activeLang.equals("Tamil", true) || settings.value.prioritizeTamilAudio,
            preferDirectPlayable = true,
            preferredHeight = qualityPrefHeight,
            supportedVideoCodecs = supportedCodecsCache,
            preferMultiAudio = true
        )
    }

    private fun resolveActiveAudioLanguage(): String {
        val profileLang = profiles.value
            .find { it.id == activeProfileId.value }
            ?.preferredLanguage
            ?.takeIf { it.isNotBlank() }
        return (profileLang ?: settings.value.preferredAudioLanguage).ifBlank { "Tamil" }
    }

    fun openStreamSheet(media: MediaItem, episodeId: String? = null) {
        healthCheckJob?.cancel()
        _streamSheet.value = StreamSheetState(
            isOpen = true,
            media = media,
            episodeId = episodeId,
            isLoading = true,
            sortMode = _streamSheet.value.sortMode
        )
        viewModelScope.launch {
            val prefs = buildRankPrefs()
            val (streams, statuses) = repository.fetchStreamsAcrossProviders(media, episodeId)
            val verifiedIds = _verifiedPlayedIds.value
            val initialWithCache = streams.map { s ->
                val cached = repository.healthChecker.getCachedReport(s)
                val played = verifiedIds.contains(s.id)
                when {
                    cached != null -> s.copy(
                        healthReport = cached.copy(verifiedPlayed = played || cached.verifiedPlayed),
                        latencyMs = cached.ttfbMs ?: cached.latencyMs,
                        healthStatus = if (cached.state == StreamHealthState.UNAVAILABLE) "dead" else "ok",
                        seeders = cached.seeders ?: s.seeders,
                        peers = cached.peers ?: s.peers
                    )
                    played -> s.copy(healthReport = s.healthReport.copy(verifiedPlayed = true))
                    else -> s
                }
            }
            val ranked = SmartSourceRanker.rankStreams(
                initialWithCache,
                sortMode = _streamSheet.value.sortMode,
                prefs = prefs
            )
            // Update currently selected media audio languages strictly from discovered streams
            val discoveredLangs = ranked.flatMap { it.languages }.distinct()
            if (discoveredLangs.isNotEmpty()) {
                _selectedMedia.update { current ->
                    if (current != null && current.id == media.id) {
                        val merged = (discoveredLangs + current.audioLanguages).distinct()
                        current.copy(audioLanguages = merged)
                    } else current
                }
            }

            _streamSheet.update {
                it.copy(
                    isLoading = false,
                    streams = ranked,
                    statuses = statuses,
                    error = if (ranked.isEmpty()) "No playable streams returned by enabled providers." else null
                )
            }
            if (ranked.isNotEmpty()) {
                val topVisibleIds = ranked.take(6).mapTo(HashSet()) { it.id }
                runBackgroundHealthChecks(ranked, prioritizeIds = topVisibleIds, forceRefresh = false)
            }
        }
    }

    private fun runBackgroundHealthChecks(
        streams: List<StreamSource>,
        prioritizeIds: Set<String>,
        forceRefresh: Boolean
    ) {
        healthCheckJob?.cancel()
        if (streams.isEmpty()) return
        val verifiable = streams.filter { !it.isExternalOnly }
        if (verifiable.isEmpty()) return

        healthCheckJob = viewModelScope.launch {
            val prefs = buildRankPrefs()
            val allowLan = settings.value.allowLanHosts
            val verifiableIds = verifiable.mapTo(HashSet()) { it.id }
            _streamSheet.update { state ->
                state.copy(
                    isProbingHealth = true,
                    checkedCount = 0,
                    totalToCheck = verifiable.size,
                    streams = state.streams.map { s ->
                        if (s.id in verifiableIds && (forceRefresh || s.healthReport.checkedAtEpochMs == 0L)) {
                            s.copy(healthReport = s.healthReport.copy(state = StreamHealthState.CHECKING))
                        } else s
                    }
                )
            }

            repository.healthChecker.checkBatch(
                streams = verifiable,
                prioritizeIds = prioritizeIds,
                allowLan = allowLan,
                forceRefresh = forceRefresh
            ) { streamId, report ->
                val wasPlayed = _verifiedPlayedIds.value.contains(streamId)
                val finalReport = report.copy(verifiedPlayed = wasPlayed || report.verifiedPlayed)
                _streamSheet.update { state ->
                    if (!state.isOpen) return@update state
                    val updatedList = state.streams.map { s ->
                        if (s.id == streamId) {
                            val updatedStream = s.copy(
                                healthReport = finalReport,
                                latencyMs = finalReport.ttfbMs ?: finalReport.latencyMs,
                                seeders = finalReport.seeders ?: s.seeders,
                                peers = finalReport.peers ?: s.peers,
                                healthStatus = when (finalReport.state) {
                                    StreamHealthState.UNAVAILABLE -> "dead"
                                    StreamHealthState.EXCELLENT, StreamHealthState.GOOD, StreamHealthState.AVERAGE -> "ok"
                                    else -> null
                                }
                            )
                            SmartSourceRanker.scoreStream(updatedStream, prefs)
                        } else s
                    }
                    state.copy(
                        streams = updatedList,
                        checkedCount = (state.checkedCount + 1).coerceAtMost(state.totalToCheck)
                    )
                }
            }

            // Re-rank once probing completes ONLY if user hasn't started scrolling/interacting
            _streamSheet.update { state ->
                if (!state.isOpen) return@update state
                val finalStreams = if (!state.hasUserInteracted) {
                    SmartSourceRanker.rankStreams(state.streams, state.sortMode, prefs)
                } else {
                    state.streams
                }
                state.copy(isProbingHealth = false, streams = finalStreams)
            }
        }
    }

    fun refreshStreamHealth() {
        val sheet = _streamSheet.value
        if (!sheet.isOpen || sheet.streams.isEmpty()) return
        repository.healthChecker.invalidateCache()
        _streamSheet.update { it.copy(hasUserInteracted = false) }
        val topIds = sheet.streams.take(6).mapTo(HashSet()) { it.id }
        runBackgroundHealthChecks(sheet.streams, prioritizeIds = topIds, forceRefresh = true)
    }

    fun markUserInteractedInStreamSheet() {
        if (!_streamSheet.value.hasUserInteracted) {
            _streamSheet.update { it.copy(hasUserInteracted = true) }
        }
    }

    fun retryStreamHealth(stream: StreamSource) {
        viewModelScope.launch {
            val prefs = buildRankPrefs()
            _streamSheet.update { state ->
                state.copy(
                    streams = state.streams.map { s ->
                        if (s.id == stream.id) {
                            s.copy(healthReport = s.healthReport.copy(state = StreamHealthState.CHECKING))
                        } else s
                    }
                )
            }
            val report = repository.healthChecker.checkStream(
                stream = stream,
                allowLan = settings.value.allowLanHosts,
                forceRefresh = true
            )
            val wasPlayed = _verifiedPlayedIds.value.contains(stream.id)
            val finalReport = report.copy(verifiedPlayed = wasPlayed || report.verifiedPlayed)
            _streamSheet.update { state ->
                state.copy(
                    streams = state.streams.map { s ->
                        if (s.id == stream.id) {
                            SmartSourceRanker.scoreStream(
                                s.copy(
                                    healthReport = finalReport,
                                    latencyMs = finalReport.ttfbMs ?: finalReport.latencyMs,
                                    seeders = finalReport.seeders ?: s.seeders,
                                    peers = finalReport.peers ?: s.peers,
                                    healthStatus = if (finalReport.state == StreamHealthState.UNAVAILABLE) "dead" else "ok"
                                ),
                                prefs
                            )
                        } else s
                    }
                )
            }
        }
    }

    fun closeStreamSheet() {
        healthCheckJob?.cancel()
        _streamSheet.update { it.copy(isOpen = false, isProbingHealth = false) }
    }

    fun updateStreamSort(mode: StreamSortMode) {
        viewModelScope.launch {
            val prefs = buildRankPrefs()
            _streamSheet.update { state ->
                val ranked = SmartSourceRanker.rankStreams(state.streams, sortMode = mode, prefs = prefs)
                state.copy(sortMode = mode, streams = ranked, hasUserInteracted = false)
            }
        }
    }

    fun updateStreamFilter(filter: String) {
        _streamSheet.update { it.copy(activeFilter = filter) }
    }

    fun probeStreamHealth(stream: StreamSource) {
        retryStreamHealth(stream)
    }

    fun markStreamVerifiedPlayed(streamId: String) {
        _verifiedPlayedIds.update { it + streamId }
        _streamSheet.update { state ->
            state.copy(
                streams = state.streams.map { s ->
                    if (s.id == streamId) {
                        s.copy(healthReport = s.healthReport.copy(verifiedPlayed = true))
                    } else s
                }
            )
        }
        _playerSession.update { session ->
            if (session == null) null
            else session.copy(
                primaryStream = if (session.primaryStream.id == streamId) {
                    session.primaryStream.copy(
                        healthReport = session.primaryStream.healthReport.copy(verifiedPlayed = true)
                    )
                } else session.primaryStream
            )
        }
    }

    fun switchToFallbackStream(
        failedStreamId: String,
        positionMs: Long,
        audioOffsetMs: Long
    ): StreamSource? {
        val session = _playerSession.value ?: return null
        val updatedFailed = session.failedStreamIds + failedStreamId
        _streamSheet.update { state ->
            state.copy(
                streams = state.streams.map { s ->
                    if (s.id == failedStreamId) {
                        s.copy(
                            healthStatus = "dead",
                            healthReport = s.healthReport.copy(
                                state = StreamHealthState.UNAVAILABLE,
                                detail = "Playback failed on this device",
                                verifiedPlayed = false
                            )
                        )
                    } else s
                }
            )
        }
        val next = session.candidateStreams.firstOrNull { candidate ->
            candidate.id !in updatedFailed &&
                !candidate.isExternalOnly &&
                candidate.healthReport.state != StreamHealthState.UNAVAILABLE &&
                (candidate.url != null || candidate.infoHash != null)
        } ?: return null

        val updatedSession = session.copy(
            primaryStream = next,
            failedStreamIds = updatedFailed,
            initialPositionMs = positionMs.coerceAtLeast(0L),
            initialAudioOffsetMs = audioOffsetMs
        )
        _playerSession.value = updatedSession
        if (next.isTorrent && !next.isCached) {
            repository.torrentEngine.startTorrentStream(
                stream = next,
                season = updatedSession.season,
                episode = updatedSession.episode,
                allowLan = settings.value.allowLanHosts
            )
        } else {
            repository.torrentEngine.stopActiveStream()
        }
        return next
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
        healthCheckJob?.cancel()
        val matchedEp = episodeId?.let { id -> media.episodes.firstOrNull { it.id == id } }
        val parsedPair = episodeId?.let { id ->
            Regex(""":(\d+):(\d+)$""").find(id)?.let { m ->
                m.groupValues[1].toIntOrNull() to m.groupValues[2].toIntOrNull()
            }
        }
        val resolvedSeason = season ?: matchedEp?.season ?: parsedPair?.first
        val resolvedEpisode = episode ?: matchedEp?.episode ?: parsedPair?.second
        val resolvedEpTitle = episodeTitle ?: matchedEp?.title

        viewModelScope.launch {
            val existingProgress = continueWatching.value.find { it.mediaId == media.id }
            val syncCfg = repository.getAudioSyncConfig(activeProfileId.value, media.id)
            val subtitles = if (primaryStream.isLive) emptyList() else {
                val fetched = repository.fetchSubtitlesAcrossProviders(media, episodeId)
                (primaryStream.subtitles + fetched).distinctBy { it.url }
            }
            val activeLang = resolveActiveAudioLanguage()
            val sheetStreams = _streamSheet.value.streams
            val candidates = if (sheetStreams.isNotEmpty()) {
                (listOf(primaryStream) + sheetStreams.filter {
                    it.id != primaryStream.id &&
                        !it.isExternalOnly &&
                        it.healthReport.state != StreamHealthState.UNAVAILABLE &&
                        (it.url != null || it.infoHash != null)
                }).distinctBy { it.id }
            } else {
                listOf(primaryStream)
            }
            _streamSheet.update { it.copy(isOpen = false, isProbingHealth = false) }
            val newSession = PlayerSession(
                media = media,
                primaryStream = primaryStream,
                externalAudioStream = externalAudioStream,
                candidateStreams = candidates,
                episodeId = episodeId,
                season = resolvedSeason,
                episode = resolvedEpisode,
                episodeTitle = resolvedEpTitle,
                initialPositionMs = if (existingProgress?.completed == false) existingProgress.positionMs else 0L,
                initialAudioOffsetMs = syncCfg?.audioOffsetMs ?: existingProgress?.preferredAudioOffsetMs ?: 0L,
                subtitles = subtitles,
                preferredAudioLanguage = activeLang,
                secondaryAudioLanguage = settings.value.secondaryAudioLanguage
            )
            _playerSession.value = newSession
            if (primaryStream.isTorrent && !primaryStream.isCached) {
                repository.torrentEngine.startTorrentStream(
                    stream = primaryStream,
                    season = resolvedSeason,
                    episode = resolvedEpisode,
                    allowLan = settings.value.allowLanHosts
                )
            } else {
                repository.torrentEngine.stopActiveStream()
            }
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

    fun retryTorrentPlayback() {
        val session = _playerSession.value ?: return
        val s = session.primaryStream
        if (s.isTorrent && !s.isCached) {
            repository.torrentEngine.startTorrentStream(
                stream = s,
                season = session.season,
                episode = session.episode,
                allowLan = settings.value.allowLanHosts
            )
        }
    }

    fun selectTorrentFile(fileIndex: Int) {
        repository.torrentEngine.selectManualFile(fileIndex)
    }

    fun markTorrentExoPlayerStarted() {
        repository.torrentEngine.markExoPlayerStarted()
    }

    fun closePlayer() {
        repository.torrentEngine.stopActiveStream()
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

    override fun onCleared() {
        super.onCleared()
        repository.torrentEngine.release()
    }
}
