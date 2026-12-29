package com.company.noir.presentation.screens

import android.app.Activity
import android.app.PictureInPictureParams
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkRequest
import android.net.Uri
import android.os.Build
import android.util.Log
import android.util.Rational
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.ColorLens
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.C
import androidx.media3.common.MediaItem as ExoMediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.TrackGroup
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.company.noir.core.AudioSyncCoordinator
import com.company.noir.core.AudioTrackCandidate
import com.company.noir.core.AudioTrackSelector
import com.company.noir.core.DriftCorrectionAction
import com.company.noir.core.TimeFormatters
import com.company.noir.core.TorrentPhase
import com.company.noir.core.TorrentPlaybackState
import com.company.noir.data.model.AppSettings
import com.company.noir.data.model.AspectRatioMode
import com.company.noir.data.model.BufferProfile
import com.company.noir.data.model.SubtitleTrackInfo
import com.company.noir.data.model.VideoColorPreset
import com.company.noir.presentation.components.GlassIconButton
import com.company.noir.presentation.components.MediaBadge
import com.company.noir.presentation.components.NoirPulsingDot
import com.company.noir.presentation.components.TamilAudioBadge
import com.company.noir.presentation.components.TorrentFilePickerSheet
import com.company.noir.presentation.components.TorrentLoadingScreen
import com.company.noir.presentation.theme.LocalNoirAccent
import com.company.noir.presentation.theme.NoirColors
import com.company.noir.presentation.theme.noirCardSurface
import com.company.noir.presentation.theme.noirGlassSurface
import com.company.noir.presentation.viewmodel.MainViewModel
import com.company.noir.presentation.viewmodel.PlayerSession
import java.util.Locale
import kotlinx.coroutines.delay

private data class EmbeddedAudioTrack(
    val id: String,
    val groupIndex: Int,
    val trackIndex: Int,
    val mediaTrackGroup: TrackGroup,
    val displayTitle: String,
    val languageName: String?,
    val languageCode: String?,
    val codecLabel: String?,
    val channelLabel: String?,
    val isTamil: Boolean,
    val isSupported: Boolean,
    val isSelected: Boolean
)

private fun extractAudioTracks(tracks: Tracks): List<EmbeddedAudioTrack> {
    var flatIndex = 0
    val out = mutableListOf<EmbeddedAudioTrack>()
    tracks.groups.forEachIndexed { groupIdx, group ->
        if (group.type == C.TRACK_TYPE_AUDIO) {
            for (trackIdx in 0 until group.length) {
                val fmt = group.getTrackFormat(trackIdx)
                val title = AudioTrackSelector.formatDisplayLabel(
                    index = flatIndex++,
                    language = fmt.language,
                    label = fmt.label,
                    codec = fmt.sampleMimeType,
                    channels = fmt.channelCount
                )
                val langName = AudioTrackSelector.formatLanguageName(fmt.language, fmt.label)
                val isTamil = AudioTrackSelector.matchesLanguage(fmt.language, fmt.label, "Tamil")
                out.add(
                    EmbeddedAudioTrack(
                        id = "$groupIdx:$trackIdx",
                        groupIndex = groupIdx,
                        trackIndex = trackIdx,
                        mediaTrackGroup = group.mediaTrackGroup,
                        displayTitle = title,
                        languageName = langName,
                        languageCode = fmt.language,
                        codecLabel = AudioTrackSelector.friendlyCodec(fmt.sampleMimeType),
                        channelLabel = AudioTrackSelector.friendlyChannels(fmt.channelCount),
                        isTamil = isTamil,
                        isSupported = group.isTrackSupported(trackIdx),
                        isSelected = group.isTrackSelected(trackIdx)
                    )
                )
            }
        }
    }
    return out
}

@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(
    viewModel: MainViewModel,
    onClose: () -> Unit,
    onSwitchSource: () -> Unit
) {
    val session by viewModel.playerSession.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val torrentState by viewModel.torrentState.collectAsStateWithLifecycle()
    val currentSession = session ?: run {
        onClose()
        return
    }

    val isTorrentSource = currentSession.primaryStream.isTorrent && !currentSession.primaryStream.isCached
    val effectiveStreamUrl = if (isTorrentSource) {
        torrentState.localStreamUrl
    } else {
        currentSession.primaryStream.url
    }

    if (isTorrentSource && (
            effectiveStreamUrl.isNullOrBlank() ||
                torrentState.phase == TorrentPhase.ERROR ||
                torrentState.phase !in setOf(TorrentPhase.READY_TO_PLAY, TorrentPhase.STREAMING)
            )
    ) {
        TorrentLoadingScreen(
            media = currentSession.media,
            stream = currentSession.primaryStream,
            state = torrentState,
            onCancel = onClose,
            onRetry = { viewModel.retryTorrentPlayback() },
            onSwitchSource = {
                viewModel.closePlayer()
                onSwitchSource()
            },
            onSelectFile = { fileIndex -> viewModel.selectTorrentFile(fileIndex) }
        )
        return
    }

    if (effectiveStreamUrl.isNullOrBlank() || effectiveStreamUrl.startsWith("magnet:", ignoreCase = true)) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .padding(24.dp)
                    .noirCardSurface(shape = RoundedCornerShape(22.dp))
                    .padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("Playback Initialization Failed", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Source URL is unavailable or unsupported directly by ExoPlayer.",
                    style = MaterialTheme.typography.bodySmall,
                    color = NoirColors.TextSecondary
                )
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = onClose, shape = RoundedCornerShape(12.dp)) {
                        Text("Close", color = Color.White)
                    }
                    Button(
                        onClick = {
                            viewModel.closePlayer()
                            onSwitchSource()
                        },
                        shape = RoundedCornerShape(12.dp)
                    ) { Text("Switch Source") }
                }
            }
        }
        return
    }

    NoirActiveExoPlayer(
        viewModel = viewModel,
        currentSession = currentSession,
        settings = settings,
        torrentState = torrentState,
        isTorrentSource = isTorrentSource,
        effectiveStreamUrl = effectiveStreamUrl,
        onClose = onClose,
        onSwitchSource = onSwitchSource
    )
}

@OptIn(UnstableApi::class)
@Composable
private fun NoirActiveExoPlayer(
    viewModel: MainViewModel,
    currentSession: PlayerSession,
    settings: AppSettings,
    torrentState: TorrentPlaybackState,
    isTorrentSource: Boolean,
    effectiveStreamUrl: String,
    onClose: () -> Unit,
    onSwitchSource: () -> Unit
) {
    val context = LocalContext.current
    val accent = LocalNoirAccent.current
    var showTorrentFilePicker by remember { mutableStateOf(false) }

    val hasExternalAudio = currentSession.externalAudioStream?.url != null
    val syncCoordinator = remember(currentSession.media.id) {
        AudioSyncCoordinator().apply {
            offsetMs = currentSession.initialAudioOffsetMs
        }
    }

    var isPlaying by remember { mutableStateOf(true) }
    var isBuffering by remember { mutableStateOf(true) }
    var playbackError by remember(currentSession.primaryStream.id, effectiveStreamUrl) {
        mutableStateOf<String?>(null)
    }
    var transientRetryAttempted by remember(currentSession.primaryStream.id, effectiveStreamUrl) {
        mutableStateOf(false)
    }
    var positionMs by remember { mutableLongStateOf(currentSession.initialPositionMs) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var audioOffsetMs by remember { mutableLongStateOf(currentSession.initialAudioOffsetMs) }
    var driftMs by remember { mutableLongStateOf(0L) }
    var showControls by remember { mutableStateOf(true) }
    var isLocked by remember { mutableStateOf(false) }
    var showAudioDrawer by remember { mutableStateOf(false) }
    var showSyncDrawer by remember { mutableStateOf(false) }
    var showSubsDrawer by remember { mutableStateOf(false) }
    var audioTracks by remember(currentSession.primaryStream.id, effectiveStreamUrl) {
        mutableStateOf<List<EmbeddedAudioTrack>>(emptyList())
    }
    var autoAudioAppliedForStream by remember(currentSession.primaryStream.id, effectiveStreamUrl) {
        mutableStateOf(false)
    }
    var selectedSubtitle by remember { mutableStateOf<SubtitleTrackInfo?>(null) }
    var anchorVideoPosMs by remember { mutableStateOf<Long?>(null) }
    var playbackSpeed by remember { mutableFloatStateOf(1.0f) }
    var aspectMode by remember { mutableStateOf(AspectRatioMode.FIT) }
    var colorPreset by remember { mutableStateOf(VideoColorPreset.STANDARD) }
    var sleepTimerMinutes by remember { mutableStateOf<Int?>(null) }
    val lifecycleOwner = LocalLifecycleOwner.current

    // Immersive fullscreen system bars while playing
    DisposableEffect(Unit) {
        val window = (context as? Activity)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        controller?.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller?.hide(WindowInsetsCompat.Type.systemBars())
        onDispose {
            controller?.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    val primaryPlayer = remember(currentSession.primaryStream.id, effectiveStreamUrl) {
        val httpFactory = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(if (isTorrentSource) 35_000 else 18_000)
            .setDefaultRequestProperties(
                if (isTorrentSource) emptyMap() else currentSession.primaryStream.headers
            )
        val preferredCodes = AudioTrackSelector.buildPreferredAudioCodes(
            primaryLanguage = currentSession.preferredAudioLanguage,
            secondaryLanguage = currentSession.secondaryAudioLanguage
        )
        val loadControl = when (settings.bufferProfile) {
            BufferProfile.LOW_LATENCY -> DefaultLoadControl.Builder()
                .setBufferDurationsMs(4_000, 15_000, 750, 1_500)
                .build()
            BufferProfile.LARGE_CACHE -> DefaultLoadControl.Builder()
                .setBufferDurationsMs(25_000, 90_000, 2_500, 5_000)
                .build()
            BufferProfile.BALANCED -> DefaultLoadControl.Builder()
                .setBufferDurationsMs(12_000, 45_000, 1_500, 3_000)
                .build()
        }
        val renderersFactory = DefaultRenderersFactory(context)
            .setEnableDecoderFallback(true)
            .setExtensionRendererMode(
                if (settings.hardwareDecoding) {
                    DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON
                } else {
                    DefaultRenderersFactory.EXTENSION_RENDERER_MODE_OFF
                }
            )
        Log.i(
            "NOIR_PLAYER",
            "Initializing ExoPlayer for title='${currentSession.media.title}' torrent=$isTorrentSource"
        )
        val trackSelector = DefaultTrackSelector(context).apply {
            parameters = buildUponParameters()
                .setPreferredAudioLanguages(*preferredCodes.toTypedArray())
                .setTunnelingEnabled(settings.tunnelMode)
                .build()
        }
        ExoPlayer.Builder(context, renderersFactory)
            .setMediaSourceFactory(DefaultMediaSourceFactory(httpFactory))
            .setTrackSelector(trackSelector)
            .setLoadControl(loadControl)
            .build()
            .apply {
                setMediaItem(ExoMediaItem.fromUri(effectiveStreamUrl))
                if (hasExternalAudio) {
                    // Completely mute Source 1 audio when Source 2 external audio is active
                    volume = 0f
                }
                if (currentSession.initialPositionMs > 0L && !currentSession.primaryStream.isLive) {
                    seekTo(currentSession.initialPositionMs)
                }
                prepare()
                playWhenReady = true
            }
    }

    LaunchedEffect(hasExternalAudio, primaryPlayer) {
        primaryPlayer.volume = if (hasExternalAudio) 0f else 1f
    }

    val audioPlayer = remember(currentSession.externalAudioStream?.url) {
        val audioStream = currentSession.externalAudioStream ?: return@remember null
        val url = audioStream.url ?: return@remember null
        val httpFactory = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setDefaultRequestProperties(audioStream.headers)
        ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(httpFactory))
            .build()
            .apply {
                trackSelectionParameters = trackSelectionParameters.buildUpon()
                    .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, true)
                    .build()
                setMediaItem(ExoMediaItem.fromUri(url))
                val initialAudioPos = (currentSession.initialPositionMs + currentSession.initialAudioOffsetMs).coerceAtLeast(0L)
                if (initialAudioPos > 0L) seekTo(initialAudioPos)
                prepare()
                playWhenReady = true
            }
    }

    fun performSynchronizedSeek(requestedMs: Long) {
        val safeTarget = requestedMs.coerceIn(0L, durationMs.takeIf { it > 0L } ?: requestedMs)
        val gen = syncCoordinator.beginSeek(safeTarget, resumeWhenReady = isPlaying)
        if (audioPlayer != null) {
            primaryPlayer.pause()
            audioPlayer.pause()
            primaryPlayer.seekTo(safeTarget)
            val mappedAudio = syncCoordinator.markVideoReady(gen, safeTarget, primaryPlayer.duration)
            if (mappedAudio != null) {
                audioPlayer.seekTo(mappedAudio)
                val readyToResume = syncCoordinator.markAudioReady(
                    gen = gen,
                    actualAudioMs = audioPlayer.currentPosition,
                    videoDurationMs = primaryPlayer.duration,
                    audioDurationMs = audioPlayer.duration
                )
                if (readyToResume) {
                    primaryPlayer.play()
                    audioPlayer.play()
                }
            }
        } else {
            primaryPlayer.seekTo(safeTarget)
        }
        positionMs = safeTarget
    }

    DisposableEffect(audioPlayer) {
        onDispose {
            audioPlayer?.release()
        }
    }

    DisposableEffect(primaryPlayer) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                val stateLabel = when (state) {
                    Player.STATE_IDLE -> "IDLE"
                    Player.STATE_BUFFERING -> "BUFFERING"
                    Player.STATE_READY -> "READY"
                    Player.STATE_ENDED -> "ENDED"
                    else -> state.toString()
                }
                Log.i("NOIR_PLAYER", "onPlaybackStateChanged -> $stateLabel posMs=${primaryPlayer.currentPosition}")
                isBuffering = state == Player.STATE_BUFFERING
                if (state == Player.STATE_READY) {
                    playbackError = null
                    transientRetryAttempted = false
                    durationMs = primaryPlayer.duration.coerceAtLeast(0L)
                    audioTracks = extractAudioTracks(primaryPlayer.currentTracks)
                    if (primaryPlayer.playWhenReady) {
                        viewModel.markStreamVerifiedPlayed(currentSession.primaryStream.id)
                        if (isTorrentSource) viewModel.markTorrentExoPlayerStarted()
                    }
                }
            }

            override fun onRenderedFirstFrame() {
                Log.i("NOIR_PLAYER", "Rendered first video frame cleanly")
                if (isTorrentSource) {
                    viewModel.markTorrentExoPlayerStarted()
                }
                viewModel.markStreamVerifiedPlayed(currentSession.primaryStream.id)
            }

            override fun onTracksChanged(tracks: Tracks) {
                val extracted = extractAudioTracks(tracks)
                audioTracks = extracted
                if (!autoAudioAppliedForStream && extracted.isNotEmpty()) {
                    autoAudioAppliedForStream = true
                    val currentSelected = extracted.firstOrNull { it.isSelected }
                    val alreadyMatchesPrimary = currentSelected != null &&
                        AudioTrackSelector.matchesLanguage(
                            trackLanguage = currentSelected.languageCode,
                            trackLabel = currentSelected.displayTitle,
                            targetLanguage = currentSession.preferredAudioLanguage
                        )
                    if (!alreadyMatchesPrimary) {
                        val candidates = extracted.map {
                            AudioTrackCandidate(
                                id = it.id,
                                groupIndex = it.groupIndex,
                                trackIndex = it.trackIndex,
                                label = it.displayTitle,
                                language = it.languageCode,
                                codec = it.codecLabel,
                                channels = 0,
                                isSupported = it.isSupported,
                                isSelected = it.isSelected
                            )
                        }
                        val best = AudioTrackSelector.findPreferredTrack(
                            tracks = candidates,
                            primaryLanguage = currentSession.preferredAudioLanguage,
                            secondaryLanguage = currentSession.secondaryAudioLanguage
                        )
                        val target = best?.let { b -> extracted.find { it.id == b.id } }
                        if (target != null && !target.isSelected) {
                            primaryPlayer.trackSelectionParameters = primaryPlayer.trackSelectionParameters
                                .buildUpon()
                                .clearOverridesOfType(C.TRACK_TYPE_AUDIO)
                                .addOverride(TrackSelectionOverride(target.mediaTrackGroup, target.trackIndex))
                                .build()
                        }
                    }
                }
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
                if (playing) {
                    viewModel.markStreamVerifiedPlayed(currentSession.primaryStream.id)
                }
                if (audioPlayer != null) {
                    if (playing && !audioPlayer.isPlaying) audioPlayer.play()
                    if (!playing && audioPlayer.isPlaying) audioPlayer.pause()
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                Log.e(
                    "NOIR_PLAYBACK_ERROR",
                    "ExoPlayer error code=${error.errorCodeName} (${error.errorCode}): ${error.message}",
                    error
                )
                val resumePos = primaryPlayer.currentPosition.coerceAtLeast(positionMs)
                val isNetworkTransient = error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
                    error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ||
                    error.errorCode == PlaybackException.ERROR_CODE_IO_UNSPECIFIED
                if (isNetworkTransient && !transientRetryAttempted) {
                    transientRetryAttempted = true
                    playbackError = "Connection interrupted, reconnecting..."
                    isBuffering = true
                    if (resumePos > 0L && !currentSession.primaryStream.isLive) {
                        primaryPlayer.seekTo(resumePos)
                    }
                    primaryPlayer.prepare()
                    primaryPlayer.playWhenReady = true
                    return
                }
                if (settings.autoFallbackOnError) {
                    val next = viewModel.switchToFallbackStream(
                        failedStreamId = currentSession.primaryStream.id,
                        positionMs = resumePos,
                        audioOffsetMs = audioOffsetMs
                    )
                    if (next != null) {
                        playbackError = null
                        viewModel.showMessage("Stream failed — switched to ${next.providerName}")
                        return
                    }
                }
                val isCodecError = error.errorCode == PlaybackException.ERROR_CODE_DECODER_INIT_FAILED ||
                    error.errorCode == PlaybackException.ERROR_CODE_DECODING_FAILED ||
                    error.errorCode == PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED
                playbackError = if (isCodecError) {
                    "Unsupported video codec on this device (${error.errorCodeName}). Try another source."
                } else {
                    error.localizedMessage ?: "Playback failed for this stream source."
                }
                isBuffering = false
            }
        }
        primaryPlayer.addListener(listener)

        // Automatic network reconnection recovery while active in PlayerScreen
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val netCallback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                primaryPlayer.applicationLooper.let { looper ->
                    android.os.Handler(looper).post {
                        if (playbackError != null || primaryPlayer.playerError != null) {
                            playbackError = null
                            isBuffering = true
                            val resumePos = primaryPlayer.currentPosition.coerceAtLeast(positionMs)
                            if (resumePos > 0L && !currentSession.primaryStream.isLive) {
                                primaryPlayer.seekTo(resumePos)
                            }
                            primaryPlayer.prepare()
                            primaryPlayer.playWhenReady = true
                        }
                    }
                }
            }
        }
        runCatching {
            cm?.registerNetworkCallback(NetworkRequest.Builder().build(), netCallback)
        }

        val lifecycleObserver = LifecycleEventObserver { _, event ->
            val inPip = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N &&
                (context as? Activity)?.isInPictureInPictureMode == true
            if ((event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) && !inPip) {
                viewModel.updatePlaybackProgress(
                    media = currentSession.media,
                    positionMs = primaryPlayer.currentPosition,
                    durationMs = primaryPlayer.duration.coerceAtLeast(0L),
                    audioOffsetMs = audioOffsetMs,
                    forceCloudFlush = true
                )
                primaryPlayer.pause()
                audioPlayer?.pause()
            }
        }
        lifecycleOwner.lifecycle.addObserver(lifecycleObserver)

        onDispose {
            runCatching { cm?.unregisterNetworkCallback(netCallback) }
            lifecycleOwner.lifecycle.removeObserver(lifecycleObserver)
            viewModel.updatePlaybackProgress(
                media = currentSession.media,
                positionMs = primaryPlayer.currentPosition,
                durationMs = primaryPlayer.duration.coerceAtLeast(0L),
                audioOffsetMs = audioOffsetMs,
                forceCloudFlush = true
            )
            primaryPlayer.removeListener(listener)
            primaryPlayer.release()
        }
    }

    LaunchedEffect(primaryPlayer, audioPlayer, audioOffsetMs, playbackSpeed) {
        syncCoordinator.offsetMs = audioOffsetMs
        var tick = 0
        while (true) {
            positionMs = primaryPlayer.currentPosition.coerceAtLeast(0L)
            durationMs = primaryPlayer.duration.coerceAtLeast(0L)
            if (audioPlayer != null && isPlaying && !isBuffering) {
                val eval = syncCoordinator.evaluateTick(
                    videoPosMs = positionMs,
                    audioPosMs = audioPlayer.currentPosition,
                    videoDurationMs = durationMs,
                    audioDurationMs = audioPlayer.duration,
                    baseSpeed = playbackSpeed
                )
                driftMs = eval.driftMs
                when (eval.action) {
                    DriftCorrectionAction.HARD_SEEK -> audioPlayer.seekTo(syncCoordinator.snapshot.targetAudioPositionMs)
                    DriftCorrectionAction.MICRO_SPEED_UP, DriftCorrectionAction.MICRO_SLOW_DOWN ->
                        audioPlayer.playbackParameters = PlaybackParameters(eval.recommendedRate)
                    DriftCorrectionAction.NONE ->
                        audioPlayer.playbackParameters = PlaybackParameters(playbackSpeed)
                }
            }
            tick++
            if (tick % 8 == 0 && durationMs > 0L) {
                viewModel.updatePlaybackProgress(
                    media = currentSession.media,
                    positionMs = positionMs,
                    durationMs = durationMs,
                    audioOffsetMs = audioOffsetMs,
                    forceCloudFlush = false
                )
            }
            delay(1000L)
        }
    }

    LaunchedEffect(sleepTimerMinutes) {
        val mins = sleepTimerMinutes ?: return@LaunchedEffect
        delay(mins * 60_000L)
        primaryPlayer.pause()
        audioPlayer?.pause()
        sleepTimerMinutes = null
    }

    val colorTintOverlay = when (colorPreset) {
        VideoColorPreset.WARM_NIGHT -> Color(0x22FF9E44)
        VideoColorPreset.AMOLED_CONTRAST -> Color(0x14000000)
        VideoColorPreset.CINEMA -> Color(0x14223355)
        VideoColorPreset.HDR_BOOST -> Color(0x10FFFFFF)
        VideoColorPreset.VIVID -> Color(0x0CFF334B)
        VideoColorPreset.STANDARD -> Color.Transparent
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable { if (!isLocked) showControls = !showControls }
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = false
                    player = primaryPlayer
                    layoutParams = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                }
            },
            update = { view ->
                if (view.player !== primaryPlayer) {
                    view.player = primaryPlayer
                }
                view.resizeMode = when (aspectMode) {
                    AspectRatioMode.FILL -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                    AspectRatioMode.ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                    else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        if (colorTintOverlay != Color.Transparent) {
            Box(Modifier.fillMaxSize().background(colorTintOverlay))
        }

        if (isBuffering && playbackError == null) {
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(58.dp)
                        .noirGlassSurface(shape = CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = accent, strokeWidth = 2.5.dp, modifier = Modifier.size(30.dp))
                }
                if (isTorrentSource) {
                    val speedStr = String.format(Locale.US, "%.2f", torrentState.downloadSpeedMbPerSec)
                    MediaBadge(
                        text = "$speedStr MB/s · ${torrentState.connectedPeers} peers · ${torrentState.availableSeeds} seeds",
                        color = NoirColors.Glass,
                        textColor = Color.White
                    )
                }
            }
        }

        playbackError?.let { err ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xCC000000)),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    modifier = Modifier
                        .padding(24.dp)
                        .noirCardSurface(shape = RoundedCornerShape(22.dp))
                        .padding(22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("Playback Failed", style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(6.dp))
                    Text(err, style = MaterialTheme.typography.bodySmall, color = NoirColors.TextSecondary)
                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = onSwitchSource,
                            colors = ButtonDefaults.buttonColors(containerColor = accent),
                            shape = RoundedCornerShape(12.dp)
                        ) { Text("Switch Source") }
                        OutlinedButton(
                            onClick = { playbackError = null; primaryPlayer.prepare() },
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Retry", color = Color.White)
                        }
                    }
                }
            }
        }

        if (isLocked) {
            GlassIconButton(
                icon = Icons.Default.LockOpen,
                contentDescription = "Unlock",
                onClick = { isLocked = false; showControls = true },
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(16.dp)
            )
        }

        AnimatedVisibility(
            visible = showControls && !isLocked && playbackError == null,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                // Top and bottom gradient scrims
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp)
                        .align(Alignment.TopCenter)
                        .background(
                            Brush.verticalGradient(listOf(Color(0xCC000000), Color.Transparent))
                        )
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp)
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(listOf(Color.Transparent, Color(0xE0000000)))
                        )
                )

                // Top bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                        .align(Alignment.TopCenter),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    GlassIconButton(
                        icon = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        onClick = onClose
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = currentSession.media.title,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (currentSession.primaryStream.isLive) {
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(5.dp))
                                        .background(accent.copy(alpha = 0.2f))
                                        .padding(horizontal = 5.dp, vertical = 1.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    NoirPulsingDot(color = accent, size = 5.dp)
                                    Spacer(Modifier.width(4.dp))
                                    Text("LIVE", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = accent)
                                }
                            }
                            Text(
                                text = buildString {
                                    append(currentSession.primaryStream.providerName)
                                    if (isTorrentSource) {
                                        append(" · ${String.format(Locale.US, "%.2f", torrentState.downloadSpeedMbPerSec)} MB/s · ${torrentState.connectedPeers} peers")
                                    }
                                    if (hasExternalAudio) append(" · Audio 2 Sync")
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = NoirColors.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (isTorrentSource && torrentState.availableVideoFiles.size > 1) {
                            GlassIconButton(
                                icon = Icons.Default.FolderOpen,
                                contentDescription = "Torrent Files",
                                onClick = { showTorrentFilePicker = true }
                            )
                        }
                        GlassIconButton(
                            icon = Icons.Default.Lock,
                            contentDescription = "Lock controls",
                            onClick = { isLocked = true; showControls = false }
                        )
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            GlassIconButton(
                                icon = Icons.Default.PictureInPictureAlt,
                                contentDescription = "PiP",
                                onClick = {
                                    val activity = context as? Activity ?: return@GlassIconButton
                                    val params = PictureInPictureParams.Builder()
                                        .setAspectRatio(Rational(16, 9))
                                        .build()
                                    activity.enterPictureInPictureMode(params)
                                }
                            )
                        }
                    }
                }

                // Center transport controls
                Row(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalArrangement = Arrangement.spacedBy(26.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(50.dp)
                            .noirGlassSurface(shape = CircleShape)
                            .clickable { performSynchronizedSeek(positionMs - 10_000L) },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.Replay10,
                            contentDescription = "Rewind 10s",
                            tint = Color.White,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(70.dp)
                            .clip(CircleShape)
                            .background(accent)
                            .border(1.5.dp, Color.White.copy(alpha = 0.25f), CircleShape)
                            .clickable {
                                if (isPlaying) primaryPlayer.pause() else primaryPlayer.play()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = "Play/Pause",
                            tint = Color.White,
                            modifier = Modifier.size(38.dp)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(50.dp)
                            .noirGlassSurface(shape = CircleShape)
                            .clickable { performSynchronizedSeek(positionMs + 10_000L) },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.Forward10,
                            contentDescription = "Forward 10s",
                            tint = Color.White,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }

                // Bottom bar
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                ) {
                    if (!currentSession.primaryStream.isLive) {
                        val sliderMax = durationMs.coerceAtLeast(1L).toFloat()
                        Slider(
                            value = positionMs.coerceIn(0L, durationMs.coerceAtLeast(1L)).toFloat(),
                            onValueChange = { positionMs = it.toLong() },
                            onValueChangeFinished = { performSynchronizedSeek(positionMs) },
                            valueRange = 0f..sliderMax,
                            colors = SliderDefaults.colors(
                                thumbColor = accent,
                                activeTrackColor = accent,
                                inactiveTrackColor = Color.White.copy(alpha = 0.2f)
                            )
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                TimeFormatters.formatDurationMs(positionMs),
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White
                            )
                            Text(
                                TimeFormatters.formatDurationMs(durationMs),
                                style = MaterialTheme.typography.bodySmall,
                                color = NoirColors.TextSecondary
                            )
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    val selectedAudioTrack = audioTracks.firstOrNull { it.isSelected }
                    val audioPillLabel = when {
                        hasExternalAudio -> "Audio 2"
                        selectedAudioTrack?.languageName != null -> "Audio · ${selectedAudioTrack.languageName}"
                        audioTracks.size > 1 -> "Audio (${audioTracks.size})"
                        else -> "Audio"
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PlayerPillButton(
                            icon = Icons.Default.Audiotrack,
                            label = audioPillLabel,
                            selected = showAudioDrawer || audioTracks.size > 1 || hasExternalAudio,
                            accent = accent,
                            onClick = {
                                showAudioDrawer = !showAudioDrawer
                                if (showAudioDrawer) {
                                    showSyncDrawer = false
                                    showSubsDrawer = false
                                }
                            }
                        )
                        PlayerPillButton(
                            icon = Icons.Default.GraphicEq,
                            label = "Sync ${TimeFormatters.formatOffsetMs(audioOffsetMs)}",
                            selected = showSyncDrawer,
                            accent = accent,
                            onClick = {
                                showSyncDrawer = !showSyncDrawer
                                if (showSyncDrawer) {
                                    showAudioDrawer = false
                                    showSubsDrawer = false
                                }
                            }
                        )
                        PlayerPillButton(
                            icon = Icons.Default.Speed,
                            label = "${playbackSpeed}x",
                            selected = playbackSpeed != 1.0f,
                            accent = accent,
                            onClick = {
                                val speeds = listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
                                val next = speeds[(speeds.indexOf(playbackSpeed) + 1) % speeds.size]
                                playbackSpeed = next
                                primaryPlayer.playbackParameters = PlaybackParameters(next)
                                audioPlayer?.playbackParameters = PlaybackParameters(next)
                            }
                        )
                        PlayerPillButton(
                            icon = Icons.Default.AspectRatio,
                            label = aspectMode.label,
                            selected = aspectMode != AspectRatioMode.FIT,
                            accent = accent,
                            onClick = {
                                val modes = listOf(AspectRatioMode.FIT, AspectRatioMode.FILL, AspectRatioMode.ZOOM)
                                aspectMode = modes[(modes.indexOf(aspectMode) + 1) % modes.size]
                            }
                        )
                        PlayerPillButton(
                            icon = Icons.Default.ColorLens,
                            label = colorPreset.label,
                            selected = colorPreset != VideoColorPreset.STANDARD,
                            accent = accent,
                            onClick = {
                                val presets = VideoColorPreset.entries
                                colorPreset = presets[(presets.indexOf(colorPreset) + 1) % presets.size]
                            }
                        )
                        PlayerPillButton(
                            icon = Icons.Default.Bedtime,
                            label = sleepTimerMinutes?.let { "${it}m" } ?: "Sleep",
                            selected = sleepTimerMinutes != null,
                            accent = accent,
                            onClick = {
                                sleepTimerMinutes = when (sleepTimerMinutes) {
                                    null -> 15
                                    15 -> 30
                                    30 -> 60
                                    else -> null
                                }
                            }
                        )
                        PlayerPillButton(
                            icon = Icons.Default.ClosedCaption,
                            label = "Subs (${currentSession.subtitles.size})",
                            selected = showSubsDrawer || selectedSubtitle != null,
                            accent = accent,
                            onClick = {
                                showSubsDrawer = !showSubsDrawer
                                if (showSubsDrawer) {
                                    showAudioDrawer = false
                                    showSyncDrawer = false
                                }
                            }
                        )
                        PlayerPillButton(
                            icon = Icons.Default.Tune,
                            label = "Sources",
                            selected = false,
                            accent = accent,
                            onClick = onSwitchSource
                        )
                    }

                    AnimatedVisibility(visible = showAudioDrawer) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 10.dp)
                                .noirGlassSurface(shape = RoundedCornerShape(18.dp))
                                .padding(14.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Audio Tracks", style = MaterialTheme.typography.titleMedium)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    MediaBadge(
                                        text = "Prefers ${currentSession.preferredAudioLanguage}",
                                        color = accent.copy(alpha = 0.16f),
                                        textColor = accent,
                                        borderColor = accent.copy(alpha = 0.35f)
                                    )
                                    MediaBadge("${audioTracks.size} tracks")
                                }
                            }
                            if (hasExternalAudio) {
                                Spacer(Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(accent.copy(alpha = 0.14f))
                                        .border(0.75.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            text = "External Audio 2 Active",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = Color.White
                                        )
                                        Text(
                                            text = currentSession.externalAudioStream?.providerName.orEmpty(),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = NoirColors.TextSecondary
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = { viewModel.clearExternalAudioFromSession() },
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.25f)),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                    ) {
                                        Text("Use Embedded", fontSize = 11.sp, color = Color.White)
                                    }
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            if (audioTracks.isEmpty()) {
                                Text(
                                    text = "No selectable multi-audio tracks reported by this stream yet. Use Sources -> Audio 2 to pair an external Tamil track.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = NoirColors.TextSecondary
                                )
                            } else {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(max = 200.dp)
                                        .verticalScroll(rememberScrollState()),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    audioTracks.forEach { track ->
                                        val active = track.isSelected && !hasExternalAudio
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(if (active) accent.copy(alpha = 0.16f) else NoirColors.Card)
                                                .border(
                                                    0.75.dp,
                                                    if (active) accent.copy(alpha = 0.65f) else NoirColors.BorderSubtle,
                                                    RoundedCornerShape(12.dp)
                                                )
                                                .clickable(enabled = track.isSupported) {
                                                    primaryPlayer.trackSelectionParameters = primaryPlayer.trackSelectionParameters
                                                        .buildUpon()
                                                        .clearOverridesOfType(C.TRACK_TYPE_AUDIO)
                                                        .addOverride(TrackSelectionOverride(track.mediaTrackGroup, track.trackIndex))
                                                        .build()
                                                    if (hasExternalAudio) {
                                                        viewModel.clearExternalAudioFromSession()
                                                    }
                                                    viewModel.showMessage("Audio: ${track.displayTitle}")
                                                }
                                                .padding(horizontal = 12.dp, vertical = 10.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(Modifier.weight(1f)) {
                                                Text(
                                                    text = track.displayTitle,
                                                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 13.sp),
                                                    color = if (track.isSupported) Color.White else NoirColors.TextTertiary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Spacer(Modifier.height(4.dp))
                                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                    if (track.isTamil) TamilAudioBadge()
                                                    track.codecLabel?.let { MediaBadge(it) }
                                                    track.channelLabel?.let { MediaBadge(it) }
                                                    if (!track.isSupported) {
                                                        MediaBadge(
                                                            text = "Unsupported",
                                                            color = Color(0x33EF4444),
                                                            textColor = NoirColors.Error
                                                        )
                                                    }
                                                }
                                            }
                                            if (active) {
                                                Icon(
                                                    imageVector = Icons.Default.CheckCircle,
                                                    contentDescription = "Active track",
                                                    tint = accent,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    AnimatedVisibility(visible = showSubsDrawer) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 10.dp)
                                .noirGlassSurface(shape = RoundedCornerShape(18.dp))
                                .padding(14.dp)
                        ) {
                            Text("Subtitle Tracks", style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(8.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                PlayerPillButton(
                                    icon = Icons.Default.ClosedCaption,
                                    label = "Off",
                                    selected = selectedSubtitle == null,
                                    accent = accent,
                                    onClick = {
                                        selectedSubtitle = null
                                        val resumePos = primaryPlayer.currentPosition
                                        primaryPlayer.setMediaItem(ExoMediaItem.fromUri(effectiveStreamUrl))
                                        primaryPlayer.seekTo(resumePos)
                                        primaryPlayer.prepare()
                                    }
                                )
                                currentSession.subtitles.take(12).forEach { sub ->
                                    PlayerPillButton(
                                        icon = Icons.Default.ClosedCaption,
                                        label = sub.label,
                                        selected = selectedSubtitle?.id == sub.id,
                                        accent = accent,
                                        onClick = {
                                            selectedSubtitle = sub
                                            val mime = when {
                                                sub.url.contains(".vtt", true) -> MimeTypes.TEXT_VTT
                                                sub.url.contains(".ass", true) || sub.url.contains(".ssa", true) -> MimeTypes.TEXT_SSA
                                                else -> MimeTypes.APPLICATION_SUBRIP
                                            }
                                            val subCfg = ExoMediaItem.SubtitleConfiguration.Builder(Uri.parse(sub.url))
                                                .setMimeType(mime)
                                                .setLanguage(sub.lang)
                                                .setLabel(sub.label)
                                                .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                                                .build()
                                            val mediaWithSub = ExoMediaItem.Builder()
                                                .setUri(effectiveStreamUrl)
                                                .setSubtitleConfigurations(listOf(subCfg))
                                                .build()
                                            val resumePos = primaryPlayer.currentPosition
                                            primaryPlayer.setMediaItem(mediaWithSub)
                                            primaryPlayer.seekTo(resumePos)
                                            primaryPlayer.prepare()
                                        }
                                    )
                                }
                            }
                        }
                    }

                    AnimatedVisibility(visible = showSyncDrawer) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 10.dp)
                                .noirGlassSurface(shape = RoundedCornerShape(18.dp))
                                .padding(14.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Cross-Source Audio Sync", style = MaterialTheme.typography.titleMedium)
                                MediaBadge(
                                    text = if (hasExternalAudio) "Drift ${driftMs}ms" else "Single Source",
                                    color = if (kotlin.math.abs(driftMs) < 120) Color(0x3322C55E) else Color(0x33F59E0B),
                                    textColor = if (kotlin.math.abs(driftMs) < 120) NoirColors.Success else NoirColors.Warning
                                )
                            }
                            Spacer(Modifier.height(10.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                listOf(-1000L to "-1.0s", -250L to "-250ms", 0L to "Reset", 250L to "+250ms", 1000L to "+1.0s").forEach { (delta, label) ->
                                    OutlinedButton(
                                        onClick = {
                                            audioOffsetMs = if (delta == 0L) 0L else audioOffsetMs + delta
                                            syncCoordinator.offsetMs = audioOffsetMs
                                            viewModel.saveAudioOffset(currentSession.media.id, audioOffsetMs)
                                            performSynchronizedSeek(positionMs)
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(0.75.dp, NoirColors.Border),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                    ) {
                                        Text(label, fontSize = 11.sp, color = Color.White, maxLines = 1)
                                    }
                                }
                            }
                            if (hasExternalAudio && audioPlayer != null) {
                                Spacer(Modifier.height(10.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            anchorVideoPosMs = primaryPlayer.currentPosition
                                            viewModel.showMessage("Video anchor marked at ${TimeFormatters.formatDurationMs(anchorVideoPosMs!!)}")
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(0.75.dp, NoirColors.Border),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(
                                            text = anchorVideoPosMs?.let { "V: ${TimeFormatters.formatDurationMs(it)}" } ?: "1. Mark Video Cue",
                                            fontSize = 11.sp,
                                            color = Color.White,
                                            maxLines = 1
                                        )
                                    }
                                    Button(
                                        onClick = {
                                            val vCue = anchorVideoPosMs ?: primaryPlayer.currentPosition
                                            val aCue = audioPlayer.currentPosition
                                            val newOffset = aCue - vCue
                                            audioOffsetMs = newOffset
                                            syncCoordinator.offsetMs = newOffset
                                            anchorVideoPosMs = null
                                            viewModel.saveAudioOffset(currentSession.media.id, newOffset)
                                            performSynchronizedSeek(primaryPlayer.currentPosition)
                                            viewModel.showMessage("Calibrated offset: ${TimeFormatters.formatOffsetMs(newOffset)}")
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = accent),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("2. Lock Audio Cue", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (showTorrentFilePicker && torrentState.availableVideoFiles.isNotEmpty()) {
            TorrentFilePickerSheet(
                files = torrentState.availableVideoFiles,
                selectedFileIndex = torrentState.selectedFile?.fileIndex,
                accent = accent,
                onSelect = { idx ->
                    showTorrentFilePicker = false
                    viewModel.selectTorrentFile(idx)
                },
                onDismiss = { showTorrentFilePicker = false }
            )
        }
    }
}

@Composable
private fun PlayerPillButton(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) accent.copy(alpha = 0.24f) else NoirColors.Glass)
            .border(
                0.75.dp,
                if (selected) accent.copy(alpha = 0.7f) else Color.White.copy(alpha = 0.14f),
                RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = if (selected) accent else Color.White, modifier = Modifier.size(15.dp))
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = Color.White,
            maxLines = 1
        )
    }
}
