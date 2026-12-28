package com.company.noir.presentation.components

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
        containerColor = NoirColors.SurfaceSecondary,
        contentColor = NoirColors.TextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 380.dp, max = 680.dp)
                .padding(bottom = 18.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Select Stream", style = MaterialTheme.typography.titleLarge)
                    Text(
                        text = state.media?.title.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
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
                        .clickable { showStatuses = !showStatuses }
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Providers: $okCount/${state.statuses.size} returned streams (${state.streams.size} total)",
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
                if (showStatuses) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(NoirColors.Card)
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        state.statuses.forEach { st ->
                            val statusColor = when (st.status) {
                                "ok" -> NoirColors.Success
                                "empty" -> NoirColors.TextTertiary
                                else -> NoirColors.Error
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(st.providerName, style = MaterialTheme.typography.bodySmall, maxLines = 1, modifier = Modifier.weight(1f))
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

            // Sort mode strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StreamSortMode.entries.forEach { mode ->
                    val label = when (mode) {
                        StreamSortMode.SMART -> "Smart"
                        StreamSortMode.QUALITY -> "Quality"
                        StreamSortMode.TAMIL_FIRST -> "Tamil First"
                        StreamSortMode.FASTEST -> "Fastest"
                        StreamSortMode.SMALLEST -> "Smallest"
                    }
                    FilterChip(
                        selected = state.sortMode == mode,
                        onClick = { onSortChange(mode) },
                        label = { Text(label, fontSize = 11.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = accent.copy(alpha = 0.25f),
                            selectedLabelColor = Color.White
                        )
                    )
                }
            }

            // Filter strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                filters.forEach { f ->
                    val active = state.activeFilter == f
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (active) Color.White else NoirColors.Card)
                            .border(0.5.dp, NoirColors.Border, RoundedCornerShape(8.dp))
                            .clickable { onFilterChange(f) }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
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
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(color = accent)
                            Spacer(Modifier.height(10.dp))
                            Text("Querying enabled providers...", style = MaterialTheme.typography.bodySmall)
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
                        items(filteredStreams, key = { it.id }) { stream ->
                            StreamSourceCard(
                                stream = stream,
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
    accent: Color,
    onPlay: () -> Unit,
    onProbe: () -> Unit,
    onExternalAudio: () -> Unit
) {
    val badges = remember(stream) { buildStreamBadges(stream) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(NoirColors.Card)
            .border(1.dp, NoirColors.Border, RoundedCornerShape(14.dp))
            .padding(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stream.providerName,
                style = MaterialTheme.typography.labelMedium,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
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
                MediaBadge(
                    text = badge,
                    color = if (badge == "Tamil") Color(0x3322C55E) else NoirColors.Elevated,
                    textColor = if (badge == "Tamil") NoirColors.Success else NoirColors.TextPrimary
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
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(
                onClick = onPlay,
                colors = ButtonDefaults.buttonColors(containerColor = accent),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(if (stream.isTorrent && !stream.isCached) "Open P2P" else "Play", fontSize = 12.sp)
            }
            if (stream.isDirectPlayable) {
                OutlinedButton(
                    onClick = onExternalAudio,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, NoirColors.Border)
                ) {
                    Text("Audio 2", fontSize = 11.sp, color = Color.White)
                }
                IconButton(onClick = onProbe, modifier = Modifier.size(34.dp)) {
                    Icon(
                        Icons.Default.NetworkCheck,
                        contentDescription = "Probe health",
                        tint = NoirColors.TextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}
