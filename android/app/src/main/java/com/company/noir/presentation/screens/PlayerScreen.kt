package com.company.noir.presentation.screens

import android.app.Activity
import android.app.PictureInPictureParams
import android.os.Build
import android.util.Rational
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.ColorLens
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import android.net.Uri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.C
import androidx.media3.common.MediaItem as ExoMediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.company.noir.core.AudioSyncCoordinator
import com.company.noir.core.DriftCorrectionAction
import com.company.noir.core.TimeFormatters
import com.company.noir.data.model.AspectRatioMode
import com.company.noir.data.model.SubtitleTrackInfo
import com.company.noir.data.model.VideoColorPreset
import com.company.noir.presentation.theme.LocalNoirAccent
import com.company.noir.presentation.theme.NoirColors
import com.company.noir.presentation.viewmodel.MainViewModel
import kotlinx.coroutines.delay

@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(
    viewModel: MainViewModel,
    onClose: () -> Unit,
    onSwitchSource: () -> Unit
) {
    val session by viewModel.playerSession.collectAsState()
    val currentSession = session ?: run {
        onClose()
        return
    }
    val context = LocalContext.current
    val accent = LocalNoirAccent.current

    val hasExternalAudio = currentSession.externalAudioStream?.url != null
    val syncCoordinator = remember(currentSession.media.id) {
        AudioSyncCoordinator().apply {
            offsetMs = currentSession.initialAudioOffsetMs
        }
    }

    var isPlaying by remember { mutableStateOf(true) }
    var isBuffering by remember { mutableStateOf(true) }
    var playbackError by remember { mutableStateOf<String?>(null) }
    var positionMs by remember { mutableLongStateOf(currentSession.initialPositionMs) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var audioOffsetMs by remember { mutableLongStateOf(currentSession.initialAudioOffsetMs) }
    var driftMs by remember { mutableLongStateOf(0L) }
    var showControls by remember { mutableStateOf(true) }
    var isLocked by remember { mutableStateOf(false) }
    var showSyncDrawer by remember { mutableStateOf(false) }
    var showSubsDrawer by remember { mutableStateOf(false) }
    var selectedSubtitle by remember { mutableStateOf<SubtitleTrackInfo?>(null) }
    var anchorVideoPosMs by remember { mutableStateOf<Long?>(null) }
    var playbackSpeed by remember { mutableFloatStateOf(1.0f) }
    var aspectMode by remember { mutableStateOf(AspectRatioMode.FIT) }
    var colorPreset by remember { mutableStateOf(VideoColorPreset.STANDARD) }
    var sleepTimerMinutes by remember { mutableStateOf<Int?>(null) }
    val lifecycleOwner = LocalLifecycleOwner.current

    val primaryPlayer = remember(currentSession.primaryStream.url) {
        val httpFactory = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setDefaultRequestProperties(currentSession.primaryStream.headers)
        ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(httpFactory))
            .build()
            .apply {
                val url = currentSession.primaryStream.url
                if (!url.isNullOrBlank()) {
                    setMediaItem(ExoMediaItem.fromUri(url))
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
                // Disable video decoding on Source 2 to save memory and battery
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

    DisposableEffect(primaryPlayer, audioPlayer) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                isBuffering = state == Player.STATE_BUFFERING
                if (state == Player.STATE_READY) {
                    playbackError = null
                    durationMs = primaryPlayer.duration.coerceAtLeast(0L)
                }
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
                if (audioPlayer != null) {
                    if (playing && !audioPlayer.isPlaying) audioPlayer.play()
                    if (!playing && audioPlayer.isPlaying) audioPlayer.pause()
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                playbackError = error.localizedMessage ?: "Playback failed for this stream source."
                isBuffering = false
            }
        }
        primaryPlayer.addListener(listener)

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
            audioPlayer?.release()
        }
    }

    // Periodic master timeline tick + drift correction + progress persistence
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

    // Sleep timer countdown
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
            CircularProgressIndicator(
                color = accent,
                modifier = Modifier.align(Alignment.Center)
            )
        }

        // Error overlay sits cleanly above playback controls (matching web player fix)
        playbackError?.let { err ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xBB000000)),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    modifier = Modifier
                        .padding(24.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(NoirColors.Card)
                        .border(1.dp, NoirColors.Border, RoundedCornerShape(16.dp))
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("Playback Failed", style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(6.dp))
                    Text(err, style = MaterialTheme.typography.bodySmall, color = NoirColors.TextSecondary)
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = onSwitchSource,
                            colors = ButtonDefaults.buttonColors(containerColor = accent)
                        ) { Text("Switch Source") }
                        OutlinedButton(onClick = { playbackError = null; primaryPlayer.prepare() }) {
                            Text("Retry", color = Color.White)
                        }
                    }
                }
            }
        }

        // Lock button stays accessible even while locked
        if (isLocked) {
            IconButton(
                onClick = { isLocked = false; showControls = true },
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(16.dp)
                    .clip(CircleShape)
                    .background(Color(0x99000000))
            ) {
                Icon(Icons.Default.LockOpen, contentDescription = "Unlock", tint = Color.White)
            }
        }

        AnimatedVisibility(visible = showControls && !isLocked && playbackError == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0x66000000))
            ) {
                // Top bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                        .align(Alignment.TopCenter),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onClose) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                    }
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = currentSession.media.title,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val metaSub = buildString {
                            append(currentSession.primaryStream.providerName)
                            if (hasExternalAudio) append(" · Audio 2 Sync Active")
                        }
                        Text(metaSub, style = MaterialTheme.typography.bodySmall, color = NoirColors.TextSecondary)
                    }
                    IconButton(onClick = { isLocked = true; showControls = false }) {
                        Icon(Icons.Default.Lock, contentDescription = "Lock controls", tint = Color.White)
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        IconButton(onClick = {
                            val activity = context as? Activity ?: return@IconButton
                            val params = PictureInPictureParams.Builder()
                                .setAspectRatio(Rational(16, 9))
                                .build()
                            activity.enterPictureInPictureMode(params)
                        }) {
                            Icon(Icons.Default.PictureInPictureAlt, contentDescription = "PiP", tint = Color.White)
                        }
                    }
                }

                // Center transport controls
                Row(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalArrangement = Arrangement.spacedBy(28.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { performSynchronizedSeek(positionMs - 10_000L) }) {
                        Icon(Icons.Default.Replay10, contentDescription = "Rewind 10s", tint = Color.White, modifier = Modifier.size(36.dp))
                    }
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(accent)
                            .clickable {
                                if (isPlaying) primaryPlayer.pause() else primaryPlayer.play()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = "Play/Pause",
                            tint = Color.White,
                            modifier = Modifier.size(36.dp)
                        )
                    }
                    IconButton(onClick = { performSynchronizedSeek(positionMs + 10_000L) }) {
                        Icon(Icons.Default.Forward10, contentDescription = "Forward 10s", tint = Color.White, modifier = Modifier.size(36.dp))
                    }
                }

                // Bottom bar
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                ) {
                    if (!currentSession.primaryStream.isLive) {
                        val sliderMax = durationMs.coerceAtLeast(1L).toFloat()
                        Slider(
                            value = positionMs.coerceIn(0L, durationMs.coerceAtLeast(1L)).toFloat(),
                            onValueChange = { positionMs = it.toLong() },
                            onValueChangeFinished = { performSynchronizedSeek(positionMs) },
                            valueRange = 0f..sliderMax,
                            colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent)
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(TimeFormatters.formatDurationMs(positionMs), style = MaterialTheme.typography.bodySmall)
                            Text(TimeFormatters.formatDurationMs(durationMs), style = MaterialTheme.typography.bodySmall)
                        }
                    }

                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = showSyncDrawer,
                            onClick = { showSyncDrawer = !showSyncDrawer },
                            leadingIcon = { Icon(Icons.Default.GraphicEq, null, modifier = Modifier.size(16.dp)) },
                            label = { Text("Sync ${TimeFormatters.formatOffsetMs(audioOffsetMs)}", fontSize = 11.sp) }
                        )
                        FilterChip(
                            selected = false,
                            onClick = {
                                val speeds = listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
                                val next = speeds[(speeds.indexOf(playbackSpeed) + 1) % speeds.size]
                                playbackSpeed = next
                                primaryPlayer.playbackParameters = PlaybackParameters(next)
                                audioPlayer?.playbackParameters = PlaybackParameters(next)
                            },
                            leadingIcon = { Icon(Icons.Default.Speed, null, modifier = Modifier.size(16.dp)) },
                            label = { Text("${playbackSpeed}x", fontSize = 11.sp) }
                        )
                        FilterChip(
                            selected = false,
                            onClick = {
                                val modes = listOf(AspectRatioMode.FIT, AspectRatioMode.FILL, AspectRatioMode.ZOOM)
                                aspectMode = modes[(modes.indexOf(aspectMode) + 1) % modes.size]
                            },
                            leadingIcon = { Icon(Icons.Default.AspectRatio, null, modifier = Modifier.size(16.dp)) },
                            label = { Text(aspectMode.label, fontSize = 11.sp) }
                        )
                        FilterChip(
                            selected = colorPreset != VideoColorPreset.STANDARD,
                            onClick = {
                                val presets = VideoColorPreset.entries
                                colorPreset = presets[(presets.indexOf(colorPreset) + 1) % presets.size]
                            },
                            leadingIcon = { Icon(Icons.Default.ColorLens, null, modifier = Modifier.size(16.dp)) },
                            label = { Text(colorPreset.label, fontSize = 11.sp) }
                        )
                        FilterChip(
                            selected = sleepTimerMinutes != null,
                            onClick = {
                                sleepTimerMinutes = when (sleepTimerMinutes) {
                                    null -> 15
                                    15 -> 30
                                    30 -> 60
                                    else -> null
                                }
                            },
                            leadingIcon = { Icon(Icons.Default.Bedtime, null, modifier = Modifier.size(16.dp)) },
                            label = { Text(sleepTimerMinutes?.let { "${it}m" } ?: "Sleep", fontSize = 11.sp) }
                        )
                        FilterChip(
                            selected = showSubsDrawer,
                            onClick = { showSubsDrawer = !showSubsDrawer; if (showSubsDrawer) showSyncDrawer = false },
                            leadingIcon = { Icon(Icons.Default.ClosedCaption, null, modifier = Modifier.size(16.dp)) },
                            label = { Text("Subs (${currentSession.subtitles.size})", fontSize = 11.sp) }
                        )
                        FilterChip(
                            selected = false,
                            onClick = onSwitchSource,
                            label = { Text("Sources", fontSize = 11.sp) }
                        )
                    }

                    AnimatedVisibility(visible = showSubsDrawer) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(NoirColors.Card)
                                .border(1.dp, NoirColors.Border, RoundedCornerShape(12.dp))
                                .padding(12.dp)
                        ) {
                            Text("Subtitles", style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(6.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilterChip(
                                    selected = selectedSubtitle == null,
                                    onClick = {
                                        selectedSubtitle = null
                                        val url = currentSession.primaryStream.url ?: return@FilterChip
                                        val resumePos = primaryPlayer.currentPosition
                                        primaryPlayer.setMediaItem(ExoMediaItem.fromUri(url))
                                        primaryPlayer.seekTo(resumePos)
                                        primaryPlayer.prepare()
                                    },
                                    label = { Text("Off", fontSize = 11.sp) }
                                )
                                currentSession.subtitles.take(12).forEach { sub ->
                                    FilterChip(
                                        selected = selectedSubtitle?.id == sub.id,
                                        onClick = {
                                            selectedSubtitle = sub
                                            val url = currentSession.primaryStream.url ?: return@FilterChip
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
                                                .setUri(url)
                                                .setSubtitleConfigurations(listOf(subCfg))
                                                .build()
                                            val resumePos = primaryPlayer.currentPosition
                                            primaryPlayer.setMediaItem(mediaWithSub)
                                            primaryPlayer.seekTo(resumePos)
                                            primaryPlayer.prepare()
                                        },
                                        label = { Text(sub.label, fontSize = 11.sp, maxLines = 1) }
                                    )
                                }
                            }
                        }
                    }

                    AnimatedVisibility(visible = showSyncDrawer) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(NoirColors.Card)
                                .border(1.dp, NoirColors.Border, RoundedCornerShape(12.dp))
                                .padding(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Cross-Source Audio Sync", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = if (hasExternalAudio) "Drift: ${driftMs}ms" else "Single source",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (kotlin.math.abs(driftMs) < 120) NoirColors.Success else NoirColors.Warning
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                listOf(-1000L to "-1s", -250L to "-250ms", 0L to "Reset", 250L to "+250ms", 1000L to "+1s").forEach { (delta, label) ->
                                    OutlinedButton(
                                        onClick = {
                                            audioOffsetMs = if (delta == 0L) 0L else audioOffsetMs + delta
                                            syncCoordinator.offsetMs = audioOffsetMs
                                            viewModel.saveAudioOffset(currentSession.media.id, audioOffsetMs)
                                            performSynchronizedSeek(positionMs)
                                        },
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(label, fontSize = 10.sp, color = Color.White, maxLines = 1)
                                    }
                                }
                            }
                            if (hasExternalAudio && audioPlayer != null) {
                                Spacer(Modifier.height(8.dp))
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
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(
                                            text = anchorVideoPosMs?.let { "V: ${TimeFormatters.formatDurationMs(it)}" } ?: "Mark Video Cue",
                                            fontSize = 10.sp,
                                            color = Color.White
                                        )
                                    }
                                    OutlinedButton(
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
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("Lock Audio Cue", fontSize = 10.sp, color = accent)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
