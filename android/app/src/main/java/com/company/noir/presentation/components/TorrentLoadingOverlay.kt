package com.company.noir.presentation.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.company.noir.core.TimeFormatters
import com.company.noir.core.TorrentPhase
import com.company.noir.core.TorrentPlaybackState
import com.company.noir.core.TorrentVideoCandidate
import com.company.noir.data.model.MediaItem
import com.company.noir.data.model.StreamSource
import com.company.noir.presentation.theme.LocalNoirAccent
import com.company.noir.presentation.theme.NoirColors
import com.company.noir.presentation.theme.noirCardSurface
import java.util.Locale

@Composable
fun TorrentLoadingScreen(
    media: MediaItem,
    stream: StreamSource,
    state: TorrentPlaybackState,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onSwitchSource: () -> Unit,
    onSelectFile: (Int) -> Unit
) {
    val accent = LocalNoirAccent.current
    var showFilePicker by remember { mutableStateOf(false) }

    val pulseTransition = rememberInfiniteTransition(label = "p2p_pulse")
    val pulseScale by pulseTransition.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(1100, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_scale"
    )

    val isError = state.phase == TorrentPhase.ERROR

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF040507))
            .navigationBarsPadding()
    ) {
        if (!media.backdropUrl.isNullOrBlank()) {
            AsyncImage(
                model = media.backdropUrl,
                contentDescription = media.title,
                contentScale = ContentScale.Crop,
                alpha = 0.22f,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color(0xCC040507), Color(0xEE040507), Color(0xFF040507))
                        )
                    )
            )
        }

        // Top Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .align(Alignment.TopCenter),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            GlassIconButton(
                icon = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Cancel",
                onClick = onCancel
            )
            Text(
                text = media.title,
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp)
            )
            if (state.availableVideoFiles.size > 1) {
                OutlinedButton(
                    onClick = { showFilePicker = true },
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(0.8.dp, NoirColors.Border),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    modifier = Modifier.height(34.dp)
                ) {
                    Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Files (${state.availableVideoFiles.size})", fontSize = 11.sp, color = Color.White)
                }
            }
        }

        // Center Telemetry Card
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .noirCardSurface(shape = RoundedCornerShape(24.dp))
                .padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (isError) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFEF4444).copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Default.ErrorOutline,
                        contentDescription = null,
                        tint = Color(0xFFEF4444),
                        modifier = Modifier.size(34.dp)
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .scale(pulseScale)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.14f))
                        .border(1.dp, accent.copy(alpha = 0.45f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        color = accent,
                        strokeWidth = 3.dp,
                        modifier = Modifier.size(40.dp)
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

            Text(
                text = if (isError) {
                    "Torrent Playback Issue"
                } else {
                    state.statusMessage.ifBlank { "Preparing P2P stream..." }
                },
                style = MaterialTheme.typography.titleLarge,
                color = Color.White
            )

            Spacer(Modifier.height(6.dp))

            Text(
                text = if (isError) {
                    state.errorMessage ?: "Unable to stream this torrent source."
                } else {
                    state.selectedFile?.fileName ?: stream.providerName
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (isError) Color(0xFFFCA5A5) else NoirColors.TextSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            state.selectedFile?.let { file ->
                Spacer(Modifier.height(8.dp))
                MediaBadge(
                    text = "${file.fileName} · ${TimeFormatters.formatBytes(file.sizeBytes)}",
                    color = NoirColors.Elevated,
                    textColor = NoirColors.TextSecondary
                )
            }

            if (!isError) {
                Spacer(Modifier.height(16.dp))

                // Real progress bar
                LinearProgressIndicator(
                    progress = { (state.bufferProgressPercent / 100f).coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(CircleShape),
                    color = accent,
                    trackColor = NoirColors.Elevated
                )

                Spacer(Modifier.height(14.dp))

                // Real metrics grid (never simulated)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MetricBox(
                        label = "Peers",
                        value = state.connectedPeers.toString(),
                        modifier = Modifier.weight(1f)
                    )
                    MetricBox(
                        label = "Seeds",
                        value = state.availableSeeds.toString(),
                        modifier = Modifier.weight(1f)
                    )
                    MetricBox(
                        label = "Speed",
                        value = "${String.format(Locale.US, "%.2f", state.downloadSpeedMbPerSec)} MB/s",
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val bufferedMb = state.bufferedBytes / (1024.0 * 1024.0)
                    MetricBox(
                        label = "Buffered",
                        value = "${String.format(Locale.US, "%.1f", bufferedMb)} MB",
                        modifier = Modifier.weight(1f)
                    )
                    MetricBox(
                        label = "Buffer Ready",
                        value = "${state.bufferProgressPercent}%",
                        modifier = Modifier.weight(1f)
                    )
                    MetricBox(
                        label = "Est. Start",
                        value = state.estimatedStartupSeconds?.let { "~${it}s" } ?: "--",
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Spacer(Modifier.height(18.dp))

            // Action Buttons: Cancel, Retry, Change Source
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onCancel,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(0.8.dp, NoirColors.Border),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Cancel", fontSize = 12.sp, color = Color.White)
                }
                OutlinedButton(
                    onClick = onRetry,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(0.8.dp, NoirColors.Border),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Retry", fontSize = 12.sp, color = Color.White)
                }
                Button(
                    onClick = onSwitchSource,
                    colors = ButtonDefaults.buttonColors(containerColor = accent),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.SwapHoriz, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Source", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }

    if (showFilePicker && state.availableVideoFiles.isNotEmpty()) {
        TorrentFilePickerSheet(
            files = state.availableVideoFiles,
            selectedFileIndex = state.selectedFile?.fileIndex,
            accent = accent,
            onSelect = { idx ->
                showFilePicker = false
                onSelectFile(idx)
            },
            onDismiss = { showFilePicker = false }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TorrentFilePickerSheet(
    files: List<TorrentVideoCandidate>,
    selectedFileIndex: Int?,
    accent: Color,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Color(0xFF0A0B0E),
        contentColor = NoirColors.TextPrimary,
        dragHandle = { BottomSheetDefaults.DragHandle(color = NoirColors.Border) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 520.dp)
                .padding(bottom = 24.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Select Video File", style = MaterialTheme.typography.titleLarge)
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Close", tint = NoirColors.TextSecondary)
                }
            }
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(files, key = { it.fileIndex }) { candidate ->
                    val isSelected = candidate.fileIndex == selectedFileIndex
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .noirCardSurface(
                                shape = RoundedCornerShape(14.dp),
                                borderColor = if (isSelected) accent else NoirColors.BorderSubtle
                            )
                            .clickable { onSelect(candidate.fileIndex) }
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            Icons.Default.Movie,
                            contentDescription = null,
                            tint = if (isSelected) accent else NoirColors.TextSecondary
                        )
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = candidate.fileName,
                                style = MaterialTheme.typography.titleSmall,
                                color = Color.White,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = buildString {
                                    append(TimeFormatters.formatBytes(candidate.sizeBytes))
                                    append(" · ")
                                    append(candidate.mimeType)
                                    if (candidate.isSampleOrExtra) append(" · Sample/Extra")
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = NoirColors.TextTertiary
                            )
                        }
                        if (isSelected) {
                            MediaBadge("Active", color = accent.copy(alpha = 0.2f), textColor = accent)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricBox(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(NoirColors.Elevated)
            .border(0.6.dp, NoirColors.BorderSubtle, RoundedCornerShape(12.dp))
            .padding(horizontal = 8.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = value,
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
        Text(
            text = label,
            color = NoirColors.TextTertiary,
            fontSize = 10.sp,
            maxLines = 1
        )
    }
}
