package com.company.noir.presentation.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Subtitles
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.company.noir.core.SmartSourceRanker
import com.company.noir.core.StreamFilterOption
import com.company.noir.data.model.StreamHealthReport
import com.company.noir.data.model.StreamHealthState
import com.company.noir.data.model.StreamSortMode
import com.company.noir.data.model.StreamSource
import com.company.noir.presentation.theme.LocalNoirAccent
import com.company.noir.presentation.theme.NoirColors
import com.company.noir.presentation.theme.noirCardSurface
import com.company.noir.presentation.viewmodel.StreamSheetState

private val HealthExcellentColor = Color(0xFF22C55E)
private val HealthGoodColor = Color(0xFF4ADE80)
private val HealthAverageColor = Color(0xFFEAB308)
private val HealthUnstableColor = Color(0xFFF97316)
private val HealthUnavailableColor = Color(0xFFEF4444)
private val HealthUnknownColor = Color(0xFF94A3B8)
private val HealthCheckingColor = Color(0xFF38BDF8)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StreamSelectionSheet(
    state: StreamSheetState,
    onDismiss: () -> Unit,
    onSortChange: (StreamSortMode) -> Unit,
    onFilterChange: (String) -> Unit,
    onProbeHealth: (StreamSource) -> Unit,
    onPlayStream: (StreamSource) -> Unit,
    onUseAsExternalAudio: (StreamSource) -> Unit,
    onRefreshHealth: () -> Unit = {},
    onUserInteracted: () -> Unit = {}
) {
    if (!state.isOpen) return
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val accent = LocalNoirAccent.current
    var showStatuses by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    LaunchedEffect(listState.isScrollInProgress) {
        if (listState.isScrollInProgress) {
            onUserInteracted()
        }
    }

    val filterEnum = remember(state.activeFilter) {
        StreamFilterOption.entries.firstOrNull { it.label == state.activeFilter } ?: StreamFilterOption.ALL
    }
    val filteredStreams = remember(state.streams, filterEnum) {
        SmartSourceRanker.filterStreams(state.streams, filterEnum)
    }
    val topRecommendedId = remember(state.streams) {
        state.streams.firstOrNull {
            it.healthReport.state != StreamHealthState.UNAVAILABLE &&
                !it.isExternalOnly &&
                it.smartScore >= 30.0
        }?.id
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = Color(0xFF0A0B0E),
        contentColor = NoirColors.TextPrimary,
        dragHandle = { BottomSheetDefaults.DragHandle(color = NoirColors.Border) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 420.dp, max = 720.dp)
                .padding(bottom = 18.dp)
        ) {
            // Header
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
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onRefreshHealth,
                        enabled = !state.isLoading && state.streams.isNotEmpty()
                    ) {
                        if (state.isProbingHealth) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = HealthCheckingColor
                            )
                        } else {
                            Icon(
                                Icons.Default.Refresh,
                                contentDescription = "Refresh Stream Health",
                                tint = NoirColors.TextSecondary
                            )
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = NoirColors.TextSecondary)
                    }
                }
            }

            // Live health check progress strip
            AnimatedVisibility(visible = state.isProbingHealth && state.totalToCheck > 0) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Verifying stream health (${state.checkedCount}/${state.totalToCheck})",
                            style = MaterialTheme.typography.labelSmall,
                            color = HealthCheckingColor
                        )
                        val verifiedOk = state.streams.count {
                            it.healthReport.state in setOf(
                                StreamHealthState.EXCELLENT,
                                StreamHealthState.GOOD,
                                StreamHealthState.AVERAGE
                            )
                        }
                        Text(
                            text = "$verifiedOk verified",
                            style = MaterialTheme.typography.labelSmall,
                            color = HealthGoodColor
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    LinearProgressIndicator(
                        progress = { (state.checkedCount.toFloat() / state.totalToCheck.coerceAtLeast(1)).coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.5.dp)
                            .clip(CircleShape),
                        color = HealthCheckingColor,
                        trackColor = NoirColors.Card
                    )
                }
            }

            // Collapsible provider statuses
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
                        text = "Providers: $okCount/${state.statuses.size} active · ${state.streams.size} sources",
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
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        state.statuses.forEach { st ->
                            val isOk = st.status == "ok"
                            MediaBadge(
                                text = "${st.providerName}: ${if (isOk) st.streamCount else st.status}",
                                color = if (isOk) HealthGoodColor.copy(alpha = 0.14f) else HealthUnavailableColor.copy(alpha = 0.14f),
                                textColor = if (isOk) HealthGoodColor else HealthUnavailableColor
                            )
                        }
                    }
                }
            }

            // Sort options row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    StreamSortMode.SMART to "Recommended",
                    StreamSortMode.FASTEST to "Fastest",
                    StreamSortMode.QUALITY to "Best Quality",
                    StreamSortMode.MULTI_AUDIO to "Multi Audio",
                    StreamSortMode.TAMIL_FIRST to "Tamil Audio",
                    StreamSortMode.HIGHEST_SEEDERS to "Highest Seeders",
                    StreamSortMode.SMALLEST to "Smallest Size"
                ).forEach { (mode, label) ->
                    val selected = state.sortMode == mode
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) accent else NoirColors.Card)
                            .border(
                                0.6.dp,
                                if (selected) accent else NoirColors.BorderSubtle,
                                RoundedCornerShape(10.dp)
                            )
                            .clickable {
                                onUserInteracted()
                                onSortChange(mode)
                            }
                            .padding(horizontal = 11.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = label,
                            color = if (selected) Color.White else NoirColors.TextSecondary,
                            fontSize = 11.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                        )
                    }
                }
            }

            // Filter chips row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                StreamFilterOption.entries.forEach { opt ->
                    val selected = state.activeFilter == opt.label
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (selected) Color.White else NoirColors.SurfaceSecondary)
                            .border(
                                0.6.dp,
                                if (selected) Color.White else NoirColors.BorderSubtle,
                                RoundedCornerShape(50)
                            )
                            .clickable {
                                onUserInteracted()
                                onFilterChange(opt.label)
                            }
                            .padding(horizontal = 11.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = opt.label,
                            color = if (selected) Color.Black else NoirColors.TextSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            Spacer(Modifier.height(4.dp))

            when {
                state.isLoading -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        val brush = rememberShimmerBrush()
                        repeat(4) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(112.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(brush)
                            )
                        }
                    }
                }
                state.error != null -> {
                    Column(modifier = Modifier.padding(16.dp)) {
                        NoirErrorBanner(message = state.error)
                    }
                }
                filteredStreams.isEmpty() -> {
                    NoirEmptyState(
                        title = "No matching streams",
                        subtitle = "Adjust your filter chips or sort selection to view other sources."
                    )
                }
                else -> {
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f, fill = false)
                    ) {
                        items(filteredStreams, key = { it.id }) { stream ->
                            StreamSourceHealthCard(
                                stream = stream,
                                isRecommended = stream.id == topRecommendedId,
                                accent = accent,
                                onPlay = {
                                    onUserInteracted()
                                    onPlayStream(stream)
                                },
                                onRetryHealth = {
                                    onUserInteracted()
                                    onProbeHealth(stream)
                                },
                                onUseAsAudio = {
                                    onUserInteracted()
                                    onUseAsExternalAudio(stream)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StreamSourceHealthCard(
    stream: StreamSource,
    isRecommended: Boolean,
    accent: Color,
    onPlay: () -> Unit,
    onRetryHealth: () -> Unit,
    onUseAsAudio: () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val health = stream.healthReport
    val healthVisual = resolveHealthVisual(health)
    val borderColor by animateColorAsState(
        targetValue = when {
            isRecommended && health.state != StreamHealthState.UNAVAILABLE -> accent.copy(alpha = 0.55f)
            health.state == StreamHealthState.EXCELLENT -> HealthExcellentColor.copy(alpha = 0.35f)
            health.state == StreamHealthState.UNAVAILABLE -> HealthUnavailableColor.copy(alpha = 0.35f)
            else -> NoirColors.BorderSubtle
        },
        animationSpec = tween(220),
        label = "stream_border"
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .noirCardSurface(shape = RoundedCornerShape(16.dp), borderColor = borderColor)
            .clickable { expanded = !expanded }
            .padding(14.dp)
    ) {
        // Row 1: Resolution + Provider Logo & Name + Real-time Health Badge
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                if (!stream.providerLogoUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = stream.providerLogoUrl,
                        contentDescription = stream.providerName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(NoirColors.Elevated)
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(accent.copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stream.providerName.take(1).uppercase(),
                            color = accent,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                val resLabel = when {
                    stream.resolutionHeight >= 2160 -> "2160p 4K UHD"
                    stream.resolutionHeight >= 1080 -> "1080p FHD"
                    stream.resolutionHeight >= 720 -> "720p HD"
                    stream.resolutionHeight >= 480 -> "480p SD"
                    else -> stream.format.name
                }
                Text(
                    text = resLabel,
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = stream.providerName,
                    color = NoirColors.TextTertiary,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            HealthIndicatorPill(report = health, visual = healthVisual)
        }

        Spacer(Modifier.height(6.dp))

        // Row 2: Video codec • HDR • Audio codec • Format • Subtitles
        val techParts = buildList {
            stream.codec?.takeIf { it.isNotBlank() }?.let { add(it) }
            stream.hdrTag?.takeIf { it.isNotBlank() }?.let { add(it) }
            val audioFull = listOfNotNull(stream.audioCodec, stream.audioChannels).joinToString(" ")
            if (audioFull.isNotBlank()) add(audioFull)
            add(stream.format.name)
            if (stream.subtitles.isNotEmpty()) add("${stream.subtitles.size} Subs")
        }
        Text(
            text = techParts.joinToString(" • "),
            style = MaterialTheme.typography.bodySmall,
            color = NoirColors.TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        // Row 3: Available audio languages & multi-audio / verified badges
        val hasLangRow = stream.languages.isNotEmpty() || stream.isMultiAudio || stream.isCached || health.verifiedPlayed
        if (hasLangRow) {
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (stream.languages.isNotEmpty()) {
                    MediaBadge(
                        text = stream.languages.joinToString(" • "),
                        color = if (stream.hasTamilAudio) accent.copy(alpha = 0.16f) else NoirColors.Elevated,
                        textColor = if (stream.hasTamilAudio) accent else NoirColors.TextPrimary,
                        borderColor = if (stream.hasTamilAudio) accent.copy(alpha = 0.35f) else NoirColors.BorderSubtle
                    )
                }
                if (stream.isMultiAudio) {
                    MediaBadge(
                        text = "Multi-Audio",
                        color = Color(0xFF6366F1).copy(alpha = 0.18f),
                        textColor = Color(0xFFA5B4FC)
                    )
                }
                if (stream.isCached) {
                    MediaBadge(
                        text = "Cached",
                        color = HealthExcellentColor.copy(alpha = 0.16f),
                        textColor = HealthGoodColor
                    )
                }
                if (health.verifiedPlayed) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(HealthExcellentColor.copy(alpha = 0.16f))
                            .padding(horizontal = 6.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = HealthGoodColor,
                            modifier = Modifier.size(11.dp)
                        )
                        Text("Played OK", fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = HealthGoodColor)
                    }
                }
            }
        }

        // Row 4: Telemetry (Size • Measured latency • Live/reported seeders & peers • Readiness)
        Spacer(Modifier.height(6.dp))
        val telemetryParts = buildList {
            stream.sizeLabel?.takeIf { it.isNotBlank() }?.let { add(it) }
            val measuredMs = health.ttfbMs ?: stream.latencyMs
            if (measuredMs != null && measuredMs > 0L) add("${measuredMs} ms")
            val seeds = health.seeders ?: stream.seeders
            if (seeds != null) add("$seeds Seeds")
            val peers = health.peers ?: stream.peers
            if (peers != null) add("$peers Peers")
            if (health.startupReadiness.isNotBlank()) add(health.startupReadiness)
            else if (health.detail.isNotBlank()) add(health.detail)
        }
        if (telemetryParts.isNotEmpty()) {
            Text(
                text = telemetryParts.joinToString(" • "),
                style = MaterialTheme.typography.labelSmall,
                color = if (health.state == StreamHealthState.UNAVAILABLE) HealthUnavailableColor else NoirColors.TextTertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        AnimatedVisibility(visible = expanded) {
            Column(modifier = Modifier.padding(top = 8.dp)) {
                Text(
                    text = stream.title,
                    style = MaterialTheme.typography.bodySmall,
                    color = NoirColors.TextPrimary
                )
                if (health.detail.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Probe: ${health.detail}",
                        style = MaterialTheme.typography.labelSmall,
                        color = NoirColors.TextSecondary
                    )
                }
            }
        }

        // Row 5: Recommended badge + Retry + Play + Audio 2
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (isRecommended && health.state != StreamHealthState.UNAVAILABLE) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(NoirColors.Warning.copy(alpha = 0.16f))
                            .padding(horizontal = 7.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = NoirColors.Warning,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = "Recommended",
                            color = NoirColors.Warning,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                } else if (stream.subtitles.isNotEmpty()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            Icons.Default.Subtitles,
                            contentDescription = null,
                            tint = NoirColors.TextTertiary,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = "${stream.subtitles.size} subs",
                            style = MaterialTheme.typography.labelSmall,
                            color = NoirColors.TextTertiary
                        )
                    }
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!stream.isExternalOnly &&
                    health.state in setOf(StreamHealthState.UNAVAILABLE, StreamHealthState.UNSTABLE, StreamHealthState.UNKNOWN)
                ) {
                    OutlinedButton(
                        onClick = onRetryHealth,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(0.8.dp, NoirColors.Border),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                        modifier = Modifier.height(34.dp)
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Retry", fontSize = 11.sp)
                    }
                }

                if (stream.isDirectPlayable && !stream.isExternalOnly) {
                    OutlinedButton(
                        onClick = onUseAsAudio,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(0.8.dp, NoirColors.Border),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                        modifier = Modifier.height(34.dp)
                    ) {
                        Icon(Icons.Default.GraphicEq, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Audio 2", fontSize = 11.sp)
                    }
                }

                Button(
                    onClick = onPlay,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (health.state == StreamHealthState.UNAVAILABLE) NoirColors.Elevated else accent
                    ),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                    modifier = Modifier.height(34.dp)
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(3.dp))
                    Text(
                        text = when {
                            stream.isExternalOnly -> "Open"
                            stream.isTorrent && !stream.isCached -> "Stream P2P"
                            health.state == StreamHealthState.UNAVAILABLE -> "Try Play"
                            else -> "Play"
                        },
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

private data class HealthVisual(
    val label: String,
    val color: Color,
    val isPulsing: Boolean = false
)

private fun resolveHealthVisual(report: StreamHealthReport): HealthVisual = when (report.state) {
    StreamHealthState.EXCELLENT -> HealthVisual("Excellent", HealthExcellentColor)
    StreamHealthState.GOOD -> HealthVisual("Good", HealthGoodColor)
    StreamHealthState.AVERAGE -> HealthVisual("Average", HealthAverageColor)
    StreamHealthState.UNSTABLE -> HealthVisual("Unstable", HealthUnstableColor)
    StreamHealthState.UNAVAILABLE -> HealthVisual("Unavailable", HealthUnavailableColor)
    StreamHealthState.UNKNOWN -> HealthVisual("Unknown", HealthUnknownColor)
    StreamHealthState.CHECKING -> HealthVisual("Checking", HealthCheckingColor, isPulsing = true)
}

@Composable
private fun HealthIndicatorPill(
    report: StreamHealthReport,
    visual: HealthVisual
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(visual.color.copy(alpha = 0.14f))
            .border(0.6.dp, visual.color.copy(alpha = 0.45f), RoundedCornerShape(50))
            .padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        if (visual.isPulsing) {
            NoirPulsingDot(color = visual.color, size = 7.dp)
        } else {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(visual.color)
            )
        }
        Text(
            text = if (report.ttfbMs != null && report.state in setOf(StreamHealthState.EXCELLENT, StreamHealthState.GOOD, StreamHealthState.AVERAGE)) {
                "${visual.label} · ${report.ttfbMs}ms"
            } else {
                visual.label
            },
            color = visual.color,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}
