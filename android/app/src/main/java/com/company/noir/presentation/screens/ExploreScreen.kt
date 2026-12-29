package com.company.noir.presentation.screens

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.company.noir.data.model.MediaItem
import com.company.noir.data.model.MediaType
import com.company.noir.presentation.components.MediaBadge
import com.company.noir.presentation.components.NoirEmptyState
import com.company.noir.presentation.components.NoirPosterCard
import com.company.noir.presentation.components.NoirSegmentedTabs
import com.company.noir.presentation.components.NoirTopBar
import com.company.noir.presentation.components.rememberShimmerBrush
import com.company.noir.presentation.theme.LocalNoirAccent
import com.company.noir.presentation.theme.NoirColors
import com.company.noir.presentation.viewmodel.MainViewModel

@Composable
fun ExploreScreen(
    viewModel: MainViewModel,
    onOpenDetails: (MediaItem) -> Unit
) {
    val searchResults by viewModel.searchResults.collectAsState()
    val isSearching by viewModel.isSearching.collectAsState()
    val searchHistory by viewModel.searchHistory.collectAsState()
    val feed by viewModel.homeFeed.collectAsState()
    val accent = LocalNoirAccent.current

    var query by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf("All") }

    val baseItems = remember(query, searchResults, feed) {
        if (query.isNotBlank() && searchResults.isNotEmpty()) {
            searchResults
        } else {
            (feed.tamilPicks + feed.trendingMovies + feed.trendingSeries + feed.topAnime).distinctBy { it.id }
        }
    }
    val displayed = remember(baseItems, selectedFilter) {
        baseItems.filter { item ->
            when (selectedFilter) {
                "Tamil" -> item.isTamilNative || item.isTamilDubbed
                "Movies" -> item.type == MediaType.MOVIE
                "Series" -> item.type == MediaType.SERIES
                "Anime" -> item.type == MediaType.ANIME
                else -> true
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        NoirTopBar(
            title = "Explore",
            subtitle = if (query.isBlank()) "Discover catalogs across your providers" else "${displayed.size} results",
            actions = {
                if (displayed.isNotEmpty()) {
                    MediaBadge(
                        text = "${displayed.size} titles",
                        color = accent.copy(alpha = 0.14f),
                        textColor = accent,
                        borderColor = accent.copy(alpha = 0.35f)
                    )
                }
            }
        )

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Search movies, series, anime, Tamil...", color = NoirColors.TextTertiary) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = accent) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { query = ""; viewModel.search("") }) {
                        Icon(Icons.Default.Clear, contentDescription = "Clear", tint = NoirColors.TextSecondary)
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(18.dp),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { viewModel.search(query) }),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = accent,
                unfocusedBorderColor = NoirColors.BorderSubtle,
                focusedContainerColor = NoirColors.Card,
                unfocusedContainerColor = NoirColors.Card,
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
        )

        Spacer(Modifier.height(12.dp))

        NoirSegmentedTabs(
            tabs = listOf("All", "Tamil", "Movies", "Series", "Anime"),
            selectedTab = selectedFilter,
            onSelect = { selectedFilter = it }
        )

        if (query.isBlank() && searchHistory.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Recent searches", style = MaterialTheme.typography.bodySmall, color = NoirColors.TextSecondary)
                Text(
                    "Clear all",
                    style = MaterialTheme.typography.labelMedium,
                    color = accent,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { viewModel.clearSearchHistory() }
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                searchHistory.take(8).forEach { past ->
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(NoirColors.Elevated)
                            .border(0.6.dp, NoirColors.BorderSubtle, CircleShape)
                            .clickable { query = past; viewModel.search(past) }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.History,
                            contentDescription = null,
                            tint = NoirColors.TextTertiary,
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(past, style = MaterialTheme.typography.bodySmall, color = Color.White)
                    }
                }
            }
        }

        Spacer(Modifier.height(6.dp))

        when {
            isSearching -> {
                val brush = rememberShimmerBrush()
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 110.dp),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 112.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(9) {
                        Column {
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(2f / 3f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(brush)
                            )
                            Spacer(Modifier.height(6.dp))
                            Box(
                                Modifier
                                    .fillMaxWidth(0.7f)
                                    .height(12.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(brush)
                            )
                        }
                    }
                }
            }
            displayed.isEmpty() -> {
                NoirEmptyState(
                    title = "No titles found",
                    subtitle = "Try a different search term or switch category filters.",
                    icon = Icons.Default.Search
                )
            }
            else -> {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 110.dp),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 112.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(displayed, key = { it.id }) { item ->
                        NoirPosterCard(
                            item = item,
                            width = null,
                            onClick = { onOpenDetails(item) }
                        )
                    }
                }
            }
        }
    }
}
