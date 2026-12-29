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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.company.noir.data.model.LiveTvChannel
import com.company.noir.presentation.components.GlassIconButton
import com.company.noir.presentation.components.MediaBadge
import com.company.noir.presentation.components.NoirEmptyState
import com.company.noir.presentation.components.NoirPulsingDot
import com.company.noir.presentation.components.NoirSegmentedTabs
import com.company.noir.presentation.components.NoirTopBar
import com.company.noir.presentation.components.TamilAudioBadge
import com.company.noir.presentation.theme.LocalNoirAccent
import com.company.noir.presentation.theme.NoirColors
import com.company.noir.presentation.theme.noirCardSurface
import com.company.noir.presentation.viewmodel.MainViewModel

@Composable
fun LiveHubScreen(
    viewModel: MainViewModel,
    onPlayChannel: (LiveTvChannel) -> Unit
) {
    val channels by viewModel.liveChannels.collectAsState()
    val playlists by viewModel.livePlaylists.collectAsState()
    val accent = LocalNoirAccent.current

    var selectedTab by remember { mutableStateOf("All") }
    var showAddDialog by remember { mutableStateOf(false) }
    var newPlaylistName by remember { mutableStateOf("") }
    var newPlaylistUrl by remember { mutableStateOf("") }

    val filtered = remember(channels, selectedTab) {
        channels.filter { ch ->
            when (selectedTab) {
                "Tamil" -> ch.isTamil
                "Sports" -> ch.isSports
                "Favorites" -> ch.isFavorite
                "News" -> ch.group.contains("news", true)
                else -> true
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        NoirTopBar(
            title = "Live TV & Sports",
            subtitle = "${channels.size} channels · ${playlists.size} playlists",
            actions = {
                GlassIconButton(
                    icon = Icons.Default.Refresh,
                    contentDescription = "Refresh playlists",
                    onClick = { playlists.forEach { viewModel.refreshPlaylist(it) } }
                )
                GlassIconButton(
                    icon = Icons.Default.Add,
                    contentDescription = "Add M3U playlist",
                    tint = accent,
                    onClick = { showAddDialog = true }
                )
            }
        )

        // Playlist chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            playlists.forEach { pl ->
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(NoirColors.Card)
                        .border(0.75.dp, NoirColors.BorderSubtle, RoundedCornerShape(12.dp))
                        .clickable { viewModel.refreshPlaylist(pl) }
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    NoirPulsingDot(
                        color = if (pl.channelCount > 0) NoirColors.Success else NoirColors.TextTertiary,
                        size = 6.dp
                    )
                    Spacer(Modifier.width(7.dp))
                    Text(
                        text = "${pl.name} · ${pl.channelCount}",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        NoirSegmentedTabs(
            tabs = listOf("All", "Tamil", "Sports", "Favorites", "News"),
            selectedTab = selectedTab,
            onSelect = { selectedTab = it }
        )

        Spacer(Modifier.height(8.dp))

        if (filtered.isEmpty()) {
            NoirEmptyState(
                title = "No live channels loaded",
                subtitle = "Tap Load Playlists to fetch live channels from your built-in Tamil & Sports iptv-org streams.",
                icon = Icons.Default.LiveTv,
                actionLabel = "Load Playlists",
                onAction = { playlists.forEach { viewModel.refreshPlaylist(it) } }
            )
        } else {
            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 112.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(filtered, key = { it.id }) { ch ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .noirCardSurface(shape = RoundedCornerShape(16.dp))
                            .clickable { onPlayChannel(ch) }
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(NoirColors.Elevated)
                                .border(0.6.dp, NoirColors.BorderSubtle, RoundedCornerShape(12.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            if (!ch.logoUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = ch.logoUrl,
                                    contentDescription = ch.name,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxSize().padding(6.dp)
                                )
                            } else {
                                Icon(Icons.Default.LiveTv, contentDescription = null, tint = NoirColors.TextTertiary)
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = ch.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(5.dp))
                                        .background(accent.copy(alpha = 0.16f))
                                        .padding(horizontal = 5.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    NoirPulsingDot(color = accent, size = 5.dp)
                                    Spacer(Modifier.width(4.dp))
                                    Text("LIVE", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = accent)
                                }
                            }
                            Spacer(Modifier.height(5.dp))
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (ch.isTamil) TamilAudioBadge()
                                if (ch.isSports) {
                                    MediaBadge(
                                        text = "SPORTS",
                                        color = Color(0x33F59E0B),
                                        textColor = NoirColors.Warning,
                                        borderColor = Color(0x55F59E0B)
                                    )
                                }
                                if (ch.group.isNotBlank()) MediaBadge(ch.group)
                            }
                        }
                        IconButton(onClick = { viewModel.toggleChannelFavorite(ch) }) {
                            Icon(
                                imageVector = if (ch.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                contentDescription = "Favorite",
                                tint = if (ch.isFavorite) accent else NoirColors.TextTertiary
                            )
                        }
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = "Play channel",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            containerColor = NoirColors.SurfaceSecondary,
            title = { Text("Add M3U Playlist") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = newPlaylistName,
                        onValueChange = { newPlaylistName = it },
                        label = { Text("Playlist Name") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = newPlaylistUrl,
                        onValueChange = { newPlaylistUrl = it },
                        label = { Text("M3U URL (http/https)") },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (newPlaylistUrl.isNotBlank()) {
                            viewModel.addCustomPlaylist(newPlaylistName, newPlaylistUrl)
                            newPlaylistName = ""
                            newPlaylistUrl = ""
                            showAddDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = accent)
                ) { Text("Add & Load") }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) { Text("Cancel") }
            }
        )
    }
}
