package com.company.noir.presentation.screens

import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.company.noir.core.TimeFormatters
import com.company.noir.data.model.MediaItem
import com.company.noir.presentation.components.GlassIconButton
import com.company.noir.presentation.components.MediaBadge
import com.company.noir.presentation.components.NoirEmptyState
import com.company.noir.presentation.components.NoirSectionHeader
import com.company.noir.presentation.components.TamilAudioBadge
import com.company.noir.presentation.theme.LocalNoirAccent
import com.company.noir.presentation.theme.NoirColors
import com.company.noir.presentation.theme.noirCardSurface
import com.company.noir.presentation.viewmodel.MainViewModel

@Composable
fun DetailsScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onOpenStreams: (MediaItem, String?) -> Unit
) {
    val media by viewModel.selectedMedia.collectAsState()
    val isLoadingDetails by viewModel.isLoadingDetails.collectAsState()
    val watchlist by viewModel.watchlist.collectAsState()
    val favorites by viewModel.favorites.collectAsState()
    val accent = LocalNoirAccent.current
    val context = LocalContext.current

    val item = media
    if (item == null) {
        NoirEmptyState(
            title = "No title selected",
            subtitle = "Go back to pick a movie or show.",
            actionLabel = "Back",
            onAction = onBack
        )
        return
    }

    val inWatchlist = watchlist.any { it.id == item.id }
    val inFavorites = favorites.any { it.id == item.id }
    val seasons = remember(item.episodes) {
        item.episodes.map { it.season }.distinct().sorted()
    }
    var selectedSeason by remember(seasons) { mutableIntStateOf(seasons.firstOrNull() ?: 1) }
    val seasonEpisodes = remember(item.episodes, selectedSeason) {
        item.episodes.filter { it.season == selectedSeason }.sortedBy { it.episode }
    }
    var expandOverview by remember(item.id) { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 100.dp)
    ) {
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(390.dp)
                    .background(NoirColors.SurfaceSecondary)
            ) {
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(item.backdropUrl ?: item.posterUrl)
                        .crossfade(true)
                        .build(),
                    contentDescription = item.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color(0x99000000),
                                    Color(0x33000000),
                                    Color(0xCC000000),
                                    Color(0xFF000000)
                                )
                            )
                        )
                )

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
                        contentDescription = "Back",
                        onClick = onBack
                    )
                    item.origin?.sourceName?.let { src ->
                        MediaBadge(text = src, color = NoirColors.Glass)
                    }
                }

                // Poster + title lockup
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    if (!item.posterUrl.isNullOrBlank()) {
                        Box(
                            modifier = Modifier
                                .width(92.dp)
                                .aspectRatio(2f / 3f)
                                .noirCardSurface(shape = RoundedCornerShape(12.dp))
                        ) {
                            AsyncImage(
                                model = item.posterUrl,
                                contentDescription = item.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        Spacer(Modifier.width(14.dp))
                    }
                    Column(Modifier.weight(1f)) {
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (item.isTamilNative || item.isTamilDubbed) TamilAudioBadge()
                            item.year?.let { MediaBadge(it.toString(), color = NoirColors.Glass) }
                            item.runtimeMinutes?.let {
                                MediaBadge(TimeFormatters.formatRuntimeMinutes(it), color = NoirColors.Glass)
                            }
                            item.primaryRating?.let {
                                MediaBadge(
                                    text = "★ ${String.format("%.1f", it)}",
                                    color = NoirColors.Glass,
                                    textColor = NoirColors.Warning
                                )
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.displaySmall,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        item.certification?.takeIf { it.isNotBlank() }?.let { cert ->
                            Spacer(Modifier.height(4.dp))
                            Text(cert, style = MaterialTheme.typography.bodySmall, color = NoirColors.TextSecondary)
                        }
                    }
                }
            }
        }

        if (isLoadingDetails) {
            item {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth().height(2.dp),
                    color = accent,
                    trackColor = Color.Transparent
                )
            }
        }

        // Action row
        item {
            val watchlistTint by animateColorAsState(
                targetValue = if (inWatchlist) accent else Color.White,
                label = "wl_tint"
            )
            val favTint by animateColorAsState(
                targetValue = if (inFavorites) accent else Color.White,
                label = "fav_tint"
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = {
                        val firstEpId = seasonEpisodes.firstOrNull()?.id
                        onOpenStreams(item, firstEpId)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = accent),
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(vertical = 13.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (seasons.isNotEmpty()) "Play E${seasonEpisodes.firstOrNull()?.episode ?: 1}" else "Select Stream",
                        fontWeight = FontWeight.Bold
                    )
                }
                OutlinedButton(
                    onClick = { viewModel.toggleWatchlist(item) },
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(
                        0.8.dp,
                        if (inWatchlist) accent.copy(alpha = 0.6f) else NoirColors.Border
                    ),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = if (inWatchlist) accent.copy(alpha = 0.14f) else NoirColors.Card
                    ),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 13.dp)
                ) {
                    Icon(
                        if (inWatchlist) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                        contentDescription = "Watchlist",
                        tint = watchlistTint,
                        modifier = Modifier.size(20.dp)
                    )
                }
                OutlinedButton(
                    onClick = { viewModel.toggleFavorite(item) },
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(
                        0.8.dp,
                        if (inFavorites) accent.copy(alpha = 0.6f) else NoirColors.Border
                    ),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = if (inFavorites) accent.copy(alpha = 0.14f) else NoirColors.Card
                    ),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 13.dp)
                ) {
                    Icon(
                        if (inFavorites) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        contentDescription = "Favorite",
                        tint = favTint,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        if (item.overview.isNotBlank()) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .noirCardSurface(shape = RoundedCornerShape(16.dp))
                        .clickable { expandOverview = !expandOverview }
                        .padding(14.dp)
                ) {
                    Text(
                        text = item.overview,
                        style = MaterialTheme.typography.bodyMedium,
                        color = NoirColors.TextSecondary,
                        maxLines = if (expandOverview) 20 else 4,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (item.overview.length > 160) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = if (expandOverview) "Show less" else "Read more",
                            style = MaterialTheme.typography.labelMedium,
                            color = accent
                        )
                    }
                }
            }
        }

        if (item.genres.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    item.genres.forEach { g -> MediaBadge(g) }
                }
            }
        }

        if (item.cast.isNotEmpty()) {
            item {
                NoirSectionHeader(title = "Cast")
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(item.cast.take(12), key = { it.id }) { member ->
                        Column(
                            modifier = Modifier
                                .width(84.dp)
                                .noirCardSurface(shape = RoundedCornerShape(14.dp))
                                .padding(10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(NoirColors.Elevated)
                                    .border(0.75.dp, NoirColors.BorderSubtle, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                if (!member.profileUrl.isNullOrBlank()) {
                                    AsyncImage(
                                        model = member.profileUrl,
                                        contentDescription = member.name,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Text(
                                        text = member.name.take(1).uppercase(),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = accent
                                    )
                                }
                            }
                            Spacer(Modifier.height(7.dp))
                            Text(
                                text = member.name,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (member.character.isNotBlank()) {
                                Text(
                                    text = member.character,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = NoirColors.TextTertiary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
        }

        if (seasons.isNotEmpty()) {
            item {
                NoirSectionHeader(
                    title = "Episodes",
                    subtitle = "${seasonEpisodes.size} episodes in Season $selectedSeason"
                )
                Row(
                    modifier = Modifier
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    seasons.forEach { s ->
                        val active = selectedSeason == s
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (active) accent else NoirColors.Card)
                                .border(
                                    0.75.dp,
                                    if (active) accent else NoirColors.BorderSubtle,
                                    RoundedCornerShape(12.dp)
                                )
                                .clickable { selectedSeason = s }
                                .padding(horizontal = 14.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = "Season $s",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (active) Color.White else NoirColors.TextSecondary
                            )
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
            }

            items(seasonEpisodes, key = { it.id }) { ep ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 5.dp)
                        .noirCardSurface(shape = RoundedCornerShape(16.dp))
                        .clickable { onOpenStreams(item, ep.id) }
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 104.dp, height = 62.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(NoirColors.Elevated)
                            .border(0.5.dp, NoirColors.BorderSubtle, RoundedCornerShape(10.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (!ep.thumbnailUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = ep.thumbnailUrl,
                                contentDescription = ep.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(Color(0xAA000000)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Default.PlayArrow,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        MediaBadge(
                            text = "E${ep.episode}",
                            color = Color(0xCC0A0A0E),
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(4.dp)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = ep.title,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        ep.runtimeMinutes?.let { rt ->
                            Text(
                                text = TimeFormatters.formatRuntimeMinutes(rt),
                                style = MaterialTheme.typography.labelSmall,
                                color = accent,
                                modifier = Modifier.padding(top = 2.dp)
                            )
                        }
                        if (ep.overview.isNotBlank()) {
                            Spacer(Modifier.height(3.dp))
                            Text(
                                text = ep.overview,
                                style = MaterialTheme.typography.bodySmall,
                                color = NoirColors.TextSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}
