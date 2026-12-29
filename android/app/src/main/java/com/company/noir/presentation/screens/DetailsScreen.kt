package com.company.noir.presentation.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.runtime.derivedStateOf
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.company.noir.core.TimeFormatters
import com.company.noir.data.model.CastMember
import com.company.noir.data.model.EpisodeItem
import com.company.noir.data.model.MediaItem
import com.company.noir.data.model.ReviewItem
import com.company.noir.data.model.VideoTrailerItem
import com.company.noir.data.model.WatchProgress
import com.company.noir.presentation.components.GlassIconButton
import com.company.noir.presentation.components.MediaBadge
import com.company.noir.presentation.components.NoirEmptyState
import com.company.noir.presentation.components.NoirErrorBanner
import com.company.noir.presentation.components.NoirPosterCard
import com.company.noir.presentation.components.NoirSectionHeader
import com.company.noir.presentation.components.TamilAudioBadge
import com.company.noir.presentation.components.rememberShimmerBrush
import com.company.noir.presentation.theme.LocalNoirAccent
import com.company.noir.presentation.theme.NoirColors
import com.company.noir.presentation.theme.noirCardSurface
import com.company.noir.presentation.viewmodel.MainViewModel
import java.util.Locale

private val AmoledBlack = Color(0xFF040507)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DetailsScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onOpenStreams: (MediaItem, String?) -> Unit,
    onOpenPerson: (Int) -> Unit = {}
) {
    val media by viewModel.selectedMedia.collectAsStateWithLifecycle()
    val isLoadingDetails by viewModel.isLoadingDetails.collectAsStateWithLifecycle()
    val detailsError by viewModel.detailsError.collectAsStateWithLifecycle()
    val loadingSeason by viewModel.loadingSeason.collectAsStateWithLifecycle()
    val watchlist by viewModel.watchlist.collectAsStateWithLifecycle()
    val favorites by viewModel.favorites.collectAsStateWithLifecycle()
    val continueWatching by viewModel.continueWatching.collectAsStateWithLifecycle()
    val watchHistory by viewModel.watchHistory.collectAsStateWithLifecycle()
    val accent = LocalNoirAccent.current
    val context = LocalContext.current
    val listState = rememberLazyListState()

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

    LaunchedEffect(item.id) {
        if (listState.firstVisibleItemIndex > 0) {
            listState.scrollToItem(0)
        }
    }

    val showCollapsedToolbar by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 440
        }
    }

    val inWatchlist = watchlist.any { it.id == item.id }
    val inFavorites = favorites.any { it.id == item.id }
    val activeProgress = remember(continueWatching, watchHistory, item.id) {
        continueWatching.firstOrNull { it.mediaId == item.id }
            ?: watchHistory.firstOrNull { it.mediaId == item.id }
    }

    val availableSeasons = remember(item.episodes, item.totalSeasons) {
        val fromEpisodes = item.episodes.map { it.season }.filter { it > 0 }
        val fromCount = item.totalSeasons?.takeIf { it > 0 }?.let { (1..it).toList() }.orEmpty()
        (fromEpisodes + fromCount).distinct().sorted()
    }
    var selectedSeason by remember(item.id, availableSeasons) {
        mutableIntStateOf(
            activeProgress?.season?.takeIf { it in availableSeasons }
                ?: availableSeasons.firstOrNull()
                ?: 1
        )
    }
    val seasonEpisodes = remember(item.episodes, selectedSeason) {
        item.episodes.filter { it.season == selectedSeason }.sortedBy { it.episode }
    }
    var expandOverview by remember(item.id) { mutableStateOf(false) }
    var showAllCastSheet by remember { mutableStateOf(false) }
    var logoLoadFailed by remember(item.id, item.logoUrl) { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(AmoledBlack)
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding(),
            contentPadding = PaddingValues(bottom = 96.dp)
        ) {
            // 1. HERO SECTION
            item(key = "hero") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(430.dp)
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
                                    colorStops = arrayOf(
                                        0.00f to Color(0xAA000000),
                                        0.28f to Color(0x28000000),
                                        0.68f to Color(0xC8040507),
                                        1.00f to AmoledBlack
                                    )
                                )
                            )
                    )

                    // Top Hero Overlay Toolbar (Back, Favorite, Share)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                            .align(Alignment.TopCenter),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        GlassIconButton(
                            icon = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            onClick = onBack
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            GlassIconButton(
                                icon = if (inFavorites) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                contentDescription = "Favorite",
                                tint = if (inFavorites) accent else Color.White,
                                onClick = { viewModel.toggleFavorite(item) }
                            )
                            GlassIconButton(
                                icon = Icons.Default.Share,
                                contentDescription = "Share",
                                onClick = { shareMedia(context, item) }
                            )
                        }
                    }

                    // Poster + Title Lockup + Badges
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.Bottom
                    ) {
                        if (!item.posterUrl.isNullOrBlank()) {
                            Box(
                                modifier = Modifier
                                    .width(102.dp)
                                    .aspectRatio(2f / 3f)
                                    .noirCardSurface(shape = RoundedCornerShape(14.dp))
                            ) {
                                AsyncImage(
                                    model = ImageRequest.Builder(context)
                                        .data(item.posterUrl)
                                        .crossfade(true)
                                        .build(),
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
                                item.certification?.takeIf { it.isNotBlank() }?.let { cert ->
                                    MediaBadge(text = cert, color = NoirColors.Glass)
                                }
                                item.year?.let { MediaBadge(it.toString(), color = NoirColors.Glass) }
                                item.runtimeMinutes?.let {
                                    MediaBadge(TimeFormatters.formatRuntimeMinutes(it), color = NoirColors.Glass)
                                }
                            }

                            Spacer(Modifier.height(8.dp))

                            if (!item.logoUrl.isNullOrBlank() && !logoLoadFailed) {
                                AsyncImage(
                                    model = ImageRequest.Builder(context)
                                        .data(item.logoUrl)
                                        .crossfade(true)
                                        .build(),
                                    contentDescription = item.title,
                                    contentScale = ContentScale.Fit,
                                    onError = { logoLoadFailed = true },
                                    modifier = Modifier
                                        .fillMaxWidth(0.85f)
                                        .heightIn(max = 68.dp)
                                )
                            } else {
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.displaySmall,
                                    color = Color.White,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            if (!item.originalTitle.isNullOrBlank() &&
                                !item.originalTitle.equals(item.title, ignoreCase = true)
                            ) {
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = item.originalTitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = NoirColors.TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            item.tagline?.takeIf { it.isNotBlank() }?.let { tagline ->
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = tagline,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = NoirColors.TextTertiary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            if (isLoadingDetails) {
                item(key = "loading_bar") {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.dp),
                        color = accent,
                        trackColor = Color.Transparent
                    )
                }
            }

            if (detailsError != null && item.overview.isBlank()) {
                item(key = "details_error") {
                    Box(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                        NoirErrorBanner(message = detailsError!!)
                    }
                }
            }

            // 2. RATINGS + METADATA PILLS (TMDB, Vote count, IMDb ONLY if valid, AniList, Country, Language)
            item(key = "ratings_meta") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val hasRatings = item.ratings.tmdb != null ||
                        item.ratings.imdb != null ||
                        item.ratings.anilist != null
                    if (hasRatings) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            item.ratings.tmdb?.let { tmdbScore ->
                                val votesLabel = item.ratings.voteCount?.let { count ->
                                    " (${formatVoteCount(count)})"
                                }.orEmpty()
                                MediaBadge(
                                    text = "TMDB ${String.format(Locale.US, "%.1f", tmdbScore)}$votesLabel",
                                    color = Color(0xFF0EA5E9).copy(alpha = 0.16f),
                                    textColor = Color(0xFF7DD3FC),
                                    borderColor = Color(0xFF0EA5E9).copy(alpha = 0.35f)
                                )
                            }
                            // Only render IMDb when genuinely present from a valid rating provider
                            item.ratings.imdb?.let { imdbScore ->
                                MediaBadge(
                                    text = "IMDb ★ ${String.format(Locale.US, "%.1f", imdbScore)}",
                                    color = NoirColors.Warning.copy(alpha = 0.16f),
                                    textColor = NoirColors.Warning,
                                    borderColor = NoirColors.Warning.copy(alpha = 0.4f)
                                )
                            }
                            item.ratings.anilist?.let { aniScore ->
                                MediaBadge(
                                    text = "AniList ${aniScore}%",
                                    color = Color(0xFF6366F1).copy(alpha = 0.16f),
                                    textColor = Color(0xFFA5B4FC)
                                )
                            }
                            item.status?.takeIf { it.isNotBlank() }?.let { status ->
                                MediaBadge(text = status, color = NoirColors.Card)
                            }
                        }
                    }

                    // Genres, Language & Country
                    val originBits = buildList {
                        item.originalLanguage?.takeIf { it.isNotBlank() }?.let { add("Lang: $it") }
                        if (item.countries.isNotEmpty()) add(item.countries.take(2).joinToString(", "))
                        else item.country?.takeIf { it.isNotBlank() }?.let { add(it) }
                        if (item.totalSeasons != null && item.totalSeasons > 0) {
                            add("${item.totalSeasons} Season${if (item.totalSeasons > 1) "s" else ""}")
                        }
                    }
                    if (originBits.isNotEmpty()) {
                        Text(
                            text = originBits.joinToString(" • "),
                            style = MaterialTheme.typography.bodySmall,
                            color = NoirColors.TextSecondary
                        )
                    }

                    if (item.genres.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            item.genres.forEach { genre ->
                                MediaBadge(
                                    text = genre,
                                    color = NoirColors.Card,
                                    textColor = NoirColors.TextSecondary,
                                    borderColor = NoirColors.BorderSubtle
                                )
                            }
                        }
                    }

                    if (item.audioLanguages.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Audio:",
                                style = MaterialTheme.typography.labelSmall,
                                color = NoirColors.TextTertiary
                            )
                            item.audioLanguages.forEach { lang ->
                                MediaBadge(
                                    text = lang,
                                    color = if (lang.equals("Tamil", true)) accent.copy(alpha = 0.16f) else NoirColors.Card,
                                    textColor = if (lang.equals("Tamil", true)) accent else NoirColors.TextPrimary
                                )
                            }
                        }
                    }
                }
            }

            // 3. ACTION BUTTONS (Play / Continue Watching / Trailer / Watchlist / View Sources)
            item(key = "actions") {
                val watchlistTint by animateColorAsState(
                    targetValue = if (inWatchlist) accent else Color.White,
                    label = "wl_tint"
                )
                val targetPlayEpId = remember(activeProgress, seasonEpisodes) {
                    if (activeProgress != null && !activeProgress.completed &&
                        activeProgress.season != null && activeProgress.episode != null
                    ) {
                        seasonEpisodes.firstOrNull {
                            it.season == activeProgress.season && it.episode == activeProgress.episode
                        }?.id ?: seasonEpisodes.firstOrNull()?.id
                    } else {
                        seasonEpisodes.firstOrNull()?.id
                    }
                }
                val isResumable = activeProgress != null && !activeProgress.completed && activeProgress.positionMs > 10_000L

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = { onOpenStreams(item, targetPlayEpId) },
                            colors = ButtonDefaults.buttonColors(containerColor = accent),
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(vertical = 13.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = when {
                                    isResumable && activeProgress?.episode != null ->
                                        "Continue S${activeProgress.season ?: 1}E${activeProgress.episode}"
                                    isResumable -> "Continue Watching"
                                    availableSeasons.isNotEmpty() ->
                                        "Play S${selectedSeason}E${seasonEpisodes.firstOrNull()?.episode ?: 1}"
                                    else -> "Play Now"
                                },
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
                    }

                    if (isResumable && (activeProgress?.durationMs ?: 0L) > 0L) {
                        val totalDur = activeProgress!!.durationMs
                        LinearProgressIndicator(
                            progress = { (activeProgress.positionMs.toFloat() / totalDur).coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp)
                                .clip(CircleShape),
                            color = accent,
                            trackColor = NoirColors.Card
                        )
                    }

                    // Secondary actions row: View Sources + Watch Trailer
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onOpenStreams(item, targetPlayEpId) },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(0.8.dp, NoirColors.Border),
                            colors = ButtonDefaults.outlinedButtonColors(containerColor = NoirColors.Card),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.HighQuality, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("View Sources", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }

                        val primaryTrailer = item.videos.firstOrNull()?.youtubeUrl ?: item.trailerUrl
                        if (!primaryTrailer.isNullOrBlank()) {
                            OutlinedButton(
                                onClick = { openExternalUrl(context, primaryTrailer) },
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(0.8.dp, NoirColors.Border),
                                colors = ButtonDefaults.outlinedButtonColors(containerColor = NoirColors.Card),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.PlayCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Watch Trailer", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }

            // 4. OVERVIEW WITH READ MORE / SHOW LESS
            if (item.overview.isNotBlank()) {
                item(key = "overview") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                            .noirCardSurface(shape = RoundedCornerShape(16.dp))
                            .clickable { expandOverview = !expandOverview }
                            .padding(14.dp)
                    ) {
                        Text(
                            text = item.overview,
                            style = MaterialTheme.typography.bodyMedium,
                            color = NoirColors.TextSecondary,
                            maxLines = if (expandOverview) Int.MAX_VALUE else 4,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (item.overview.length > 170) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = if (expandOverview) "Show Less" else "Read More",
                                style = MaterialTheme.typography.labelMedium,
                                color = accent,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }

            // Shimmer skeleton while enriching initial metadata
            if (isLoadingDetails && item.overview.isBlank() && item.cast.isEmpty()) {
                item(key = "details_shimmer") {
                    val brush = rememberShimmerBrush()
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(92.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(brush)
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            repeat(4) {
                                Box(
                                    modifier = Modifier
                                        .width(86.dp)
                                        .height(120.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(brush)
                                )
                            }
                        }
                    }
                }
            }

            // 5. SEASONS & EPISODES (Series/Anime)
            if (availableSeasons.isNotEmpty()) {
                item(key = "episodes_header") {
                    Spacer(Modifier.height(8.dp))
                    NoirSectionHeader(
                        title = "Seasons & Episodes",
                        subtitle = "${availableSeasons.size} Season${if (availableSeasons.size > 1) "s" else ""}"
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        availableSeasons.forEach { s ->
                            val selected = s == selectedSeason
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (selected) accent else NoirColors.Card)
                                    .border(
                                        0.7.dp,
                                        if (selected) accent else NoirColors.BorderSubtle,
                                        RoundedCornerShape(12.dp)
                                    )
                                    .clickable {
                                        selectedSeason = s
                                        viewModel.loadSeasonEpisodes(s)
                                    }
                                    .padding(horizontal = 14.dp, vertical = 7.dp)
                            ) {
                                Text(
                                    text = "Season $s",
                                    color = if (selected) Color.White else NoirColors.TextSecondary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }

                if (loadingSeason == selectedSeason && seasonEpisodes.isEmpty()) {
                    item(key = "season_shimmer") {
                        val brush = rememberShimmerBrush()
                        Column(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            repeat(3) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(88.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(brush)
                                )
                            }
                        }
                    }
                } else {
                    items(
                        items = seasonEpisodes,
                        key = { "ep_${it.id}_${it.season}_${it.episode}" }
                    ) { ep ->
                        EpisodeDetailRow(
                            episode = ep,
                            progress = resolveEpisodeProgress(ep, activeProgress, watchHistory, item.id),
                            accent = accent,
                            onClick = { onOpenStreams(item, ep.id) }
                        )
                    }
                }
            }

            // 6. CAST & CREW SECTION
            val hasCrewSummary = !item.director.isNullOrBlank() ||
                item.creators.isNotEmpty() ||
                item.writers.isNotEmpty() ||
                item.producers.isNotEmpty()
            if (item.cast.isNotEmpty() || hasCrewSummary) {
                item(key = "cast_crew") {
                    Spacer(Modifier.height(10.dp))
                    NoirSectionHeader(
                        title = "Cast & Crew",
                        subtitle = item.director?.let { "Directed by $it" }
                            ?: item.creators.takeIf { it.isNotEmpty() }?.let { "Created by ${it.joinToString(", ")}" },
                        actionText = if (item.cast.isNotEmpty()) "View All Cast" else null,
                        onActionClick = { showAllCastSheet = true }
                    )

                    if (hasCrewSummary) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp)
                                .noirCardSurface(shape = RoundedCornerShape(14.dp))
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (item.creators.isNotEmpty()) {
                                CrewLine(label = "Creator", value = item.creators.joinToString(", "))
                            }
                            item.director?.takeIf { it.isNotBlank() }?.let {
                                CrewLine(label = "Director", value = it)
                            }
                            if (item.writers.isNotEmpty()) {
                                CrewLine(label = "Writers", value = item.writers.joinToString(", "))
                            }
                            if (item.producers.isNotEmpty()) {
                                CrewLine(label = "Producers", value = item.producers.joinToString(", "))
                            }
                        }
                    }

                    if (item.cast.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(
                                items = item.cast.take(18),
                                key = { "cast_${it.id}" }
                            ) { member ->
                                CastPortraitCard(
                                    member = member,
                                    accent = accent,
                                    onClick = {
                                        member.tmdbPersonId?.let(onOpenPerson)
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // 7. TRAILERS & VIDEOS
            if (item.videos.isNotEmpty()) {
                item(key = "videos") {
                    Spacer(Modifier.height(10.dp))
                    NoirSectionHeader(
                        title = "Trailers & Clips",
                        subtitle = "${item.videos.size} available"
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(item.videos, key = { "vid_${it.id}" }) { video ->
                            TrailerVideoCard(
                                video = video,
                                onClick = { video.youtubeUrl?.let { openExternalUrl(context, it) } }
                            )
                        }
                    }
                }
            }

            // 8. SIMILAR TITLES
            if (item.similar.isNotEmpty()) {
                item(key = "similar") {
                    Spacer(Modifier.height(10.dp))
                    NoirSectionHeader(title = "Similar Titles")
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(item.similar, key = { "sim_${it.id}" }) { sim ->
                            NoirPosterCard(
                                item = sim,
                                onClick = { viewModel.openDetails(sim) }
                            )
                        }
                    }
                }
            }

            // 9. RECOMMENDED TITLES
            if (item.recommendations.isNotEmpty()) {
                item(key = "recommendations") {
                    Spacer(Modifier.height(10.dp))
                    NoirSectionHeader(title = "Recommended For You")
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(item.recommendations, key = { "rec_${it.id}" }) { rec ->
                            NoirPosterCard(
                                item = rec,
                                onClick = { viewModel.openDetails(rec) }
                            )
                        }
                    }
                }
            }

            // 10. REVIEWS & RATINGS
            if (item.reviews.isNotEmpty()) {
                item(key = "reviews_header") {
                    Spacer(Modifier.height(10.dp))
                    NoirSectionHeader(
                        title = "Reviews",
                        subtitle = "${item.reviews.size} community reviews"
                    )
                }
                items(item.reviews, key = { "rev_${it.id}" }) { review ->
                    ReviewCard(review = review, accent = accent)
                }
            }

            // 11. PRODUCTION COMPANIES
            if (item.productionCompanies.isNotEmpty()) {
                item(key = "studios") {
                    Spacer(Modifier.height(12.dp))
                    NoirSectionHeader(title = "Production Studios")
                    FlowRow(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        item.productionCompanies.forEach { studio ->
                            MediaBadge(
                                text = studio,
                                color = NoirColors.Card,
                                textColor = NoirColors.TextSecondary,
                                borderColor = NoirColors.BorderSubtle
                            )
                        }
                    }
                }
            }
        }

        // Animated Collapsing Top Toolbar
        AnimatedVisibility(
            visible = showCollapsedToolbar,
            enter = fadeIn() + slideInVertically { -it / 2 },
            exit = fadeOut() + slideOutVertically { -it / 2 },
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(AmoledBlack.copy(alpha = 0.92f))
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = Color.White
                    )
                }
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = { viewModel.toggleFavorite(item) }) {
                    Icon(
                        if (inFavorites) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        contentDescription = "Favorite",
                        tint = if (inFavorites) accent else Color.White
                    )
                }
                IconButton(onClick = { shareMedia(context, item) }) {
                    Icon(Icons.Default.Share, contentDescription = "Share", tint = Color.White)
                }
            }
        }

        // Full Cast & Crew ModalBottomSheet
        if (showAllCastSheet) {
            ModalBottomSheet(
                onDismissRequest = { showAllCastSheet = false },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                containerColor = Color(0xFF0A0B0E),
                contentColor = NoirColors.TextPrimary,
                dragHandle = { BottomSheetDefaults.DragHandle(color = NoirColors.Border) }
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 640.dp)
                        .padding(bottom = 24.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Full Cast & Crew", style = MaterialTheme.typography.titleLarge)
                        IconButton(onClick = { showAllCastSheet = false }) {
                            Icon(Icons.Default.Close, contentDescription = "Close", tint = NoirColors.TextSecondary)
                        }
                    }
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(item.cast, key = { "all_cast_${it.id}" }) { member ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .noirCardSurface(shape = RoundedCornerShape(14.dp))
                                    .clickable(enabled = member.tmdbPersonId != null) {
                                        showAllCastSheet = false
                                        member.tmdbPersonId?.let(onOpenPerson)
                                    }
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                PersonAvatar(member = member, accent = accent, sizeDp = 52)
                                Column(Modifier.weight(1f)) {
                                    Text(member.name, style = MaterialTheme.typography.titleSmall, color = Color.White)
                                    if (member.character.isNotBlank()) {
                                        Text(
                                            text = "as ${member.character}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = NoirColors.TextSecondary
                                        )
                                    }
                                }
                            }
                        }
                        if (item.crew.isNotEmpty()) {
                            item(key = "crew_divider") {
                                Text(
                                    text = "Crew",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = NoirColors.TextPrimary,
                                    modifier = Modifier.padding(top = 8.dp)
                                )
                            }
                            items(item.crew, key = { "all_crew_${it.id}" }) { crewMember ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .noirCardSurface(shape = RoundedCornerShape(14.dp))
                                        .clickable(enabled = crewMember.tmdbPersonId != null) {
                                            showAllCastSheet = false
                                            crewMember.tmdbPersonId?.let(onOpenPerson)
                                        }
                                        .padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    PersonAvatar(member = crewMember, accent = accent, sizeDp = 46)
                                    Column(Modifier.weight(1f)) {
                                        Text(crewMember.name, style = MaterialTheme.typography.titleSmall, color = Color.White)
                                        Text(crewMember.role, style = MaterialTheme.typography.bodySmall, color = NoirColors.TextSecondary)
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

@Composable
private fun EpisodeDetailRow(
    episode: EpisodeItem,
    progress: WatchProgress?,
    accent: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 5.dp)
            .noirCardSurface(shape = RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(126.dp)
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(10.dp))
                .background(NoirColors.Elevated)
        ) {
            if (!episode.thumbnailUrl.isNullOrBlank()) {
                AsyncImage(
                    model = episode.thumbnailUrl,
                    contentDescription = episode.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.Movie, contentDescription = null, tint = NoirColors.TextTertiary)
                }
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0xBB000000))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    text = "E${episode.episode}",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }

            val pct = progress?.let { p ->
                if (p.completed) 1f
                else if (p.durationMs > 0L) (p.positionMs.toFloat() / p.durationMs).coerceIn(0f, 1f)
                else 0f
            } ?: 0f
            if (pct > 0f) {
                LinearProgressIndicator(
                    progress = { pct },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(3.dp),
                    color = accent,
                    trackColor = Color(0x66000000)
                )
            }
        }

        Spacer(Modifier.width(12.dp))

        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                text = episode.title,
                style = MaterialTheme.typography.titleSmall,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val metaLine = buildList {
                episode.runtimeMinutes?.let { add(TimeFormatters.formatRuntimeMinutes(it)) }
                episode.rating?.let { add("★ ${String.format(Locale.US, "%.1f", it)}") }
                episode.released?.take(10)?.let { add(it) }
            }.joinToString(" • ")
            if (metaLine.isNotBlank()) {
                Text(
                    text = metaLine,
                    style = MaterialTheme.typography.labelSmall,
                    color = NoirColors.TextTertiary
                )
            }
            if (episode.overview.isNotBlank()) {
                Text(
                    text = episode.overview,
                    style = MaterialTheme.typography.bodySmall,
                    color = NoirColors.TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun CastPortraitCard(
    member: CastMember,
    accent: Color,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .width(90.dp)
            .clickable(enabled = member.tmdbPersonId != null, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        PersonAvatar(member = member, accent = accent, sizeDp = 80)
        Spacer(Modifier.height(6.dp))
        Text(
            text = member.name,
            style = MaterialTheme.typography.labelMedium,
            color = NoirColors.TextPrimary,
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

@Composable
private fun PersonAvatar(
    member: CastMember,
    accent: Color,
    sizeDp: Int
) {
    if (!member.profileUrl.isNullOrBlank()) {
        AsyncImage(
            model = member.profileUrl,
            contentDescription = member.name,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(sizeDp.dp)
                .clip(CircleShape)
                .border(1.dp, NoirColors.BorderSubtle, CircleShape)
        )
    } else {
        val initials = remember(member.name) {
            member.name.split(' ')
                .filter { it.isNotBlank() }
                .take(2)
                .joinToString("") { it.take(1).uppercase() }
                .ifBlank { "?" }
        }
        Box(
            modifier = Modifier
                .size(sizeDp.dp)
                .clip(CircleShape)
                .background(
                    Brush.linearGradient(
                        listOf(accent.copy(alpha = 0.35f), NoirColors.Elevated)
                    )
                )
                .border(1.dp, NoirColors.BorderSubtle, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = initials,
                color = Color.White,
                fontSize = (sizeDp / 3).sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun TrailerVideoCard(
    video: VideoTrailerItem,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .width(204.dp)
            .noirCardSurface(shape = RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .background(NoirColors.Elevated)
        ) {
            if (!video.thumbnailUrl.isNullOrBlank()) {
                AsyncImage(
                    model = video.thumbnailUrl,
                    contentDescription = video.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0x44000000)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Default.PlayCircle,
                    contentDescription = "Watch Trailer",
                    tint = Color.White,
                    modifier = Modifier.size(38.dp)
                )
            }
        }
        Column(modifier = Modifier.padding(10.dp)) {
            Text(
                text = video.name,
                style = MaterialTheme.typography.labelLarge,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = if (video.official) "Official ${video.type}" else video.type,
                style = MaterialTheme.typography.labelSmall,
                color = NoirColors.TextTertiary
            )
        }
    }
}

@Composable
private fun ReviewCard(
    review: ReviewItem,
    accent: Color
) {
    var expanded by remember(review.id) { mutableStateOf(false) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 5.dp)
            .noirCardSurface(shape = RoundedCornerShape(14.dp))
            .clickable { expanded = !expanded }
            .padding(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = review.author,
                style = MaterialTheme.typography.titleSmall,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                review.createdAt?.let {
                    Text(it, style = MaterialTheme.typography.labelSmall, color = NoirColors.TextTertiary)
                }
                review.rating?.let { r ->
                    MediaBadge(
                        text = "★ ${String.format(Locale.US, "%.1f", r)}",
                        color = NoirColors.Warning.copy(alpha = 0.16f),
                        textColor = NoirColors.Warning
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = review.content,
            style = MaterialTheme.typography.bodySmall,
            color = NoirColors.TextSecondary,
            maxLines = if (expanded) Int.MAX_VALUE else 4,
            overflow = TextOverflow.Ellipsis
        )
        if (review.content.length > 180) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = if (expanded) "Show Less" else "Read More",
                color = accent,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun CrewLine(label: String, value: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = "$label:",
            style = MaterialTheme.typography.labelSmall,
            color = NoirColors.TextTertiary,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = NoirColors.TextPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private fun resolveEpisodeProgress(
    ep: EpisodeItem,
    active: WatchProgress?,
    history: List<WatchProgress>,
    mediaId: String
): WatchProgress? {
    val all = listOfNotNull(active) + history.filter { it.mediaId == mediaId }
    return all.firstOrNull { it.season == ep.season && it.episode == ep.episode }
}

private fun formatVoteCount(count: Int): String = when {
    count >= 1_000_000 -> String.format(Locale.US, "%.1fM votes", count / 1_000_000.0)
    count >= 1_000 -> String.format(Locale.US, "%.1fK votes", count / 1_000.0)
    else -> "$count votes"
}

private fun shareMedia(context: Context, item: MediaItem) {
    val link = item.imdbId?.let { "https://www.imdb.com/title/$it/" }
        ?: item.tmdbId?.let { "https://www.themoviedb.org/${if (item.type.name == "SERIES") "tv" else "movie"}/$it" }
        ?: ""
    val shareText = buildString {
        append(item.title)
        item.year?.let { append(" ($it)") }
        if (link.isNotBlank()) {
            append("\n")
            append(link)
        }
    }
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, shareText)
    }
    runCatching {
        context.startActivity(Intent.createChooser(intent, "Share ${item.title}").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

private fun openExternalUrl(context: Context, url: String) {
    runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }
}
