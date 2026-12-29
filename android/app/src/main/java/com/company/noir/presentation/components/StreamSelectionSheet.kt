package com.company.noir.presentation.components

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.company.noir.data.model.StreamSortMode
import com.company.noir.data.model.StreamSource
import com.company.noir.data.model.buildStreamBadges
import com.company.noir.presentation.theme.LocalNoirAccent
import com.company.noir.presentation.theme.NoirColors
import com.company.noir.presentation.theme.noirCardSurface
import com.company.noir.presentation.viewmodel.StreamSheetState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StreamSelectionSheet(
    state: StreamSheetState,
    onDismiss: () -> Unit,
    onSortChange: (StreamSortMode) -> Unit,
    onFilterChange: (String) -> Unit,
    onProbeHealth: (StreamSource) -> Unit,
    onPlayStream: (StreamSource) -> Unit,
    onUseAsExternalAudio: (StreamSource) -> Unit
) {
    if (!state.isOpen) return
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val accent = LocalNoirAccent.current
    var showStatuses by remember { mutableStateOf(false) }

    val filters = listOf("All", "Direct", "Tamil", "4K", "1080p", "Cached", "HDR", "P2P")
    val filteredStreams = remember(state.streams, state.activeFilter) {
        state.streams.filter { s ->
            when (state.activeFilter) {
                "Direct" -> s.isDirectPlayable
                "Tamil" -> s.hasTamilAudio
                "4K" -> s.resolutionHeight >= 2160
                "1080p" -> s.resolutionHeight in 1080..2159
                "Cached" -> s.isCached
                "HDR" -> !s.hdrTag.isNullOrBlank()
                "P2P" -> s.isTorrent
                else -> true
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = NoirColors.SurfaceSecondary,
        contentColor = NoirColors.TextPrimary,
        dragHandle = { BottomSheetDefaults.DragHandle(color = NoirColors.Border) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 380.dp, max = 700.dp)
                .padding(bottom = 20.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("Select Stream", style = MaterialTheme.typography.headlineMedium)
                        if (filteredStreams.isNotEmpty()) {
                            MediaBadge(
                                text = "${filteredStreams.size}",
                                color = accent.copy(alpha = 0.16f),
                                textColor = accent,
                                borderColor = accent.copy(alpha = 0.4f)
                            )
                        }
                    }
                    Text(
                        text = state.media?.title.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = NoirColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Close", tint = NoirColors.TextSecondary)
                }
            }

            // Collapsible provider fetch statuses
            if (state.statuses.isNotEmpty()) {
                val okCount = state.statuses.count { it.status == "ok" }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(NoirColors.Card)
                        .border(0.6.dp, NoirColors.BorderSubtle, RoundedCornerShape(12.dp))
                        .clickable { showStatuses = !showStatuses }
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Providers: $okCount/${state.statuses.size} active · ${state.streams.size} streams",
                        style = MaterialTheme.typography.bodySmall,
                        color = NoirColors.TextSecondary
                    )
                    Icon(
                        imageVector = if (showStatuses) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = null,
                        tint = NoirColors.TextTertiary,
                        modifier = Modifier.size(18.dp)
                    )
                }
                AnimatedVisibility(visible = showStatuses) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                            .noirCardSurface(shape = RoundedCornerShape(12.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        state.statuses.forEach { st ->
                            val statusColor = when (st.status) {
                                "ok" -> NoirColors.Success
                                "empty" -> NoirColors.TextTertiary
                                else -> NoirColors.Error
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Box(
                                        Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(statusColor)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = st.providerName,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = NoirColors.TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = "${st.streamCount} · ${st.latencyMs}ms",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = statusColor
                                )
                            }
                        }
                    }
                }
            }

            // Sort mode pill strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StreamSortMode.entries.forEach { mode ->
                    val label = when (mode) {
                        StreamSortMode.SMART -> "Smart Rank"
                        StreamSortMode.QUALITY -> "Quality"
                        StreamSortMode.TAMIL_FIRST -> "Tamil First"
                        StreamSortMode.FASTEST -> "Fastest"
                        StreamSortMode.SMALLEST -> "Smallest"
                    }
                    val active = state.sortMode == mode
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (active) accent.copy(alpha = 0.2f) else NoirColors.Card)
                            .border(
                                0.75.dp,
                                if (active) accent.copy(alpha = 0.7f) else NoirColors.BorderSubtle,
                                RoundedCornerShape(10.dp)
                            )
                            .clickable { onSortChange(mode) }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = label,
                            fontSize = 11.sp,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                            color = if (active) Color.White else NoirColors.TextSecondary
                        )
                    }
                }
            }

            // Filter pill strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                filters.forEach { f ->
                    val active = state.activeFilter == f
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(9.dp))
                            .background(if (active) Color.White else NoirColors.Card)
                            .border(0.6.dp, NoirColors.BorderSubtle, RoundedCornerShape(9.dp))
                            .clickable { onFilterChange(f) }
                            .padding(horizontal = 11.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = f,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (active) Color.Black else NoirColors.TextSecondary
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            when {
                state.isLoading -> {
                    val brush = rememberShimmerBrush()
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Querying enabled providers...",
                            style = MaterialTheme.typography.bodySmall,
                            color = NoirColors.TextSecondary
                        )
                        repeat(3) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(106.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(brush)
                                    .border(0.6.dp, NoirColors.BorderSubtle, RoundedCornerShape(16.dp))
                            )
                        }
                    }
                }
                filteredStreams.isEmpty() -> {
                    NoirEmptyState(
                        title = "No matching streams",
                        subtitle = state.error ?: "Try changing the filter or enabling more providers in Extensions."
                    )
                }
                else -> {
                    LazyColumn(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        itemsIndexed(filteredStreams, key = { _, s -> s.id }) { index, stream ->
                            StreamSourceCard(
                                stream = stream,
                                isRecommended = index == 0 && state.sortMode == StreamSortMode.SMART,
                                accent = accent,
                                onPlay = { onPlayStream(stream) },
                                onProbe = { onProbeHealth(stream) },
                                onExternalAudio = { onUseAsExternalAudio(stream) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StreamSourceCard(
    stream: StreamSource,
    isRecommended: Boolean,
    accent: Color,
    onPlay: () -> Unit,
    onProbe: () -> Unit,
    onExternalAudio: () -> Unit
) {
    val badges = remember(stream) { buildStreamBadges(stream) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .noirCardSurface(
                shape = RoundedCornerShape(16.dp),
                borderColor = if (isRecommended) accent.copy(alpha = 0.6f) else NoirColors.BorderSubtle,
                borderWidth = if (isRecommended) 1.dp else 0.75.dp
            )
            .padding(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = stream.providerName,
                    style = MaterialTheme.typography.labelMedium,
                    color = accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (isRecommended) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(accent.copy(alpha = 0.16f))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(10.dp)
                        )
                        Spacer(Modifier.width(3.dp))
                        Text("Best Match", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = accent)
                    }
                }
            }
            Text(
                text = "Score ${stream.smartScore.toInt()}",
                style = MaterialTheme.typography.bodySmall,
                color = NoirColors.TextTertiary
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = stream.title,
            style = MaterialTheme.typography.titleMedium.copy(fontSize = 14.sp),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            badges.forEach { badge ->
                val isTamil = badge == "Tamil"
                val is4k = badge == "4K"
                MediaBadge(
                    text = badge,
                    color = when {
                        isTamil -> Color(0x3322C55E)
                        is4k -> accent.copy(alpha = 0.18f)
                        else -> NoirColors.Elevated
                    },
                    textColor = when {
                        isTamil -> NoirColors.Success
                        is4k -> accent
                        else -> NoirColors.TextPrimary
                    },
                    borderColor = when {
                        isTamil -> Color(0x6622C55E)
                        is4k -> accent.copy(alpha = 0.45f)
                        else -> NoirColors.BorderSubtle
                    }
                )
            }
            stream.healthStatus?.let { h ->
                MediaBadge(
                    text = if (h == "ok") "OK ${stream.latencyMs ?: 0}ms" else "Dead",
                    color = if (h == "ok") Color(0x3322C55E) else Color(0x33EF4444),
                    textColor = if (h == "ok") NoirColors.Success else NoirColors.Error
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(
                onClick = onPlay,
                colors = ButtonDefaults.buttonColors(containerColor = accent),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(5.dp))
                Text(
                    text = if (stream.isTorrent && !stream.isCached) "Open P2P" else "Play Stream",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            if (stream.isDirectPlayable) {
                OutlinedButton(
                    onClick = onExternalAudio,
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    border = BorderStroke(0.75.dp, NoirColors.Border)
                ) {
                    Icon(Icons.Default.GraphicEq, contentDescription = null, modifier = Modifier.size(14.dp), tint = Color.White)
                    Spacer(Modifier.width(4.dp))
                    Text("Audio 2", fontSize = 11.sp, color = Color.White)
                }
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(NoirColors.Elevated)
                        .border(0.6.dp, NoirColors.BorderSubtle, RoundedCornerShape(10.dp))
                        .clickable(onClick = onProbe),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Default.NetworkCheck,
                        contentDescription = "Probe health",
                        tint = NoirColors.TextSecondary,
                        modifier = Modifier.size(17.dp)
                    )
                }
            }
        }
    }
}
