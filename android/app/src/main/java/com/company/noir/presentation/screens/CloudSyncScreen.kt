package com.company.noir.presentation.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Laptop
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.company.noir.core.TimeFormatters
import com.company.noir.presentation.components.MediaBadge
import com.company.noir.presentation.components.NoirCardDivider
import com.company.noir.presentation.components.NoirGroupedCard
import com.company.noir.presentation.components.NoirPulsingDot
import com.company.noir.presentation.components.NoirSwitchRow
import com.company.noir.presentation.components.NoirTopBar
import com.company.noir.presentation.theme.LocalNoirAccent
import com.company.noir.presentation.theme.NoirColors
import com.company.noir.presentation.viewmodel.MainViewModel

@Composable
fun CloudSyncScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onOpenAuth: () -> Unit
) {
    val user by viewModel.currentUser.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val syncStatus by viewModel.syncStatus.collectAsState()
    val devices by viewModel.devices.collectAsState()
    val accent = LocalNoirAccent.current
    val configured = viewModel.repository.cloudSync.isConfigured

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 100.dp)
    ) {
        NoirTopBar(
            title = "Cloud Sync",
            subtitle = "Firestore sync & connected devices",
            onBack = onBack
        )

        NoirGroupedCard(contentPadding = PaddingValues(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    NoirPulsingDot(
                        color = when {
                            !configured -> NoirColors.TextTertiary
                            user?.isEmailVerified == true -> NoirColors.Success
                            user != null -> NoirColors.Warning
                            else -> NoirColors.TextTertiary
                        },
                        size = 8.dp
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Sync Status", style = MaterialTheme.typography.titleMedium)
                }
                MediaBadge(
                    text = if (!configured) "Setup Needed" else syncStatus.state.uppercase(),
                    color = if (user != null && configured) Color(0x3322C55E) else NoirColors.Elevated,
                    textColor = if (user != null && configured) NoirColors.Success else NoirColors.TextSecondary
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Last synced: ${TimeFormatters.formatRelativeTime(syncStatus.lastSyncedEpochMs)}",
                style = MaterialTheme.typography.bodySmall,
                color = NoirColors.TextSecondary
            )

            // Free-tier usage bars
            Spacer(Modifier.height(12.dp))
            QuotaBar(
                label = "Est. Daily Reads",
                valueText = "~${syncStatus.estimatedDailyReads} / 50,000",
                fraction = (syncStatus.estimatedDailyReads / 50_000f).coerceIn(0.01f, 1f),
                color = NoirColors.ElectricBlue
            )
            Spacer(Modifier.height(8.dp))
            QuotaBar(
                label = "Est. Daily Writes",
                valueText = "~${syncStatus.estimatedDailyWrites} / 20,000",
                fraction = (syncStatus.estimatedDailyWrites / 20_000f).coerceIn(0.01f, 1f),
                color = accent
            )

            Spacer(Modifier.height(14.dp))
            if (user == null) {
                Button(
                    onClick = onOpenAuth,
                    colors = ButtonDefaults.buttonColors(containerColor = accent),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Sign In to Sync", fontWeight = FontWeight.SemiBold) }
            } else if (user?.isEmailVerified == false) {
                Text(
                    text = "Verify your email (${user?.email.orEmpty()}) to unlock cloud writes.",
                    style = MaterialTheme.typography.bodySmall,
                    color = NoirColors.Warning
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = { viewModel.refreshEmailVerification() },
                        colors = ButtonDefaults.buttonColors(containerColor = accent),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) { Text("I Verified") }
                    OutlinedButton(
                        onClick = { viewModel.resendEmailVerification() },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(0.75.dp, NoirColors.Border),
                        modifier = Modifier.weight(1f)
                    ) { Text("Resend", color = Color.White) }
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = { viewModel.triggerManualCloudSync() },
                        colors = ButtonDefaults.buttonColors(containerColor = accent),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) { Text("Sync Now", fontWeight = FontWeight.SemiBold) }
                    OutlinedButton(
                        onClick = { viewModel.createCloudBackup() },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(0.75.dp, NoirColors.Border),
                        modifier = Modifier.weight(1f)
                    ) { Text("Backup", color = Color.White) }
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        NoirGroupedCard(title = "Sync Categories") {
            NoirSwitchRow(
                leadingIcon = Icons.Default.CloudSync,
                title = "Cloud Sync Enabled",
                checked = settings.cloudSyncEnabled,
                onCheckedChange = { v -> viewModel.updateSettings { it.copy(cloudSyncEnabled = v) } }
            )
            NoirCardDivider()
            NoirSwitchRow(
                leadingIcon = Icons.Default.History,
                title = "Watch History & Continue",
                checked = settings.syncContinueWatching,
                onCheckedChange = { v -> viewModel.updateSettings { it.copy(syncContinueWatching = v) } }
            )
            NoirCardDivider()
            NoirSwitchRow(
                leadingIcon = Icons.Default.Bookmark,
                title = "Watchlist & Favorites",
                checked = settings.syncWatchlist,
                onCheckedChange = { v -> viewModel.updateSettings { it.copy(syncWatchlist = v, syncFavorites = v) } }
            )
            NoirCardDivider()
            NoirSwitchRow(
                leadingIcon = Icons.Default.Extension,
                title = "Extensions & Manifests",
                checked = settings.syncAddons,
                onCheckedChange = { v -> viewModel.updateSettings { it.copy(syncAddons = v) } }
            )
            NoirCardDivider()
            NoirSwitchRow(
                leadingIcon = Icons.Default.GraphicEq,
                title = "Audio Sync Offsets",
                subtitle = "Never uploads stream URLs or tokens",
                checked = settings.syncAudioMappings,
                onCheckedChange = { v -> viewModel.updateSettings { it.copy(syncAudioMappings = v) } }
            )
            NoirCardDivider()
            NoirSwitchRow(
                leadingIcon = Icons.Default.Search,
                title = "Search History",
                checked = settings.syncSearchHistory,
                onCheckedChange = { v -> viewModel.updateSettings { it.copy(syncSearchHistory = v) } }
            )
        }

        if (devices.isNotEmpty()) {
            Spacer(Modifier.height(14.dp))
            NoirGroupedCard(
                title = "Connected Devices (${devices.size})",
                contentPadding = PaddingValues(bottom = 12.dp)
            ) {
                devices.forEachIndexed { idx, dev ->
                    val platformIcon = when {
                        dev.platform.contains("tv", true) -> Icons.Default.Tv
                        dev.platform.contains("android", true) || dev.platform.contains("ios", true) -> Icons.Default.Smartphone
                        else -> Icons.Default.Laptop
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(NoirColors.Elevated)
                                    .border(0.5.dp, NoirColors.BorderSubtle, RoundedCornerShape(10.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(platformIcon, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                            }
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(dev.deviceName, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = "${dev.platform} · ${TimeFormatters.formatRelativeTime(dev.lastActiveEpochMs)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = NoirColors.TextSecondary
                                )
                            }
                        }
                        IconButton(onClick = { viewModel.removeDevice(dev.deviceId) }) {
                            Icon(Icons.Default.Delete, contentDescription = "Revoke device", tint = NoirColors.TextTertiary)
                        }
                    }
                    if (idx < devices.lastIndex) NoirCardDivider()
                }
            }
        }
    }
}

@Composable
private fun QuotaBar(
    label: String,
    valueText: String,
    fraction: Float,
    color: Color
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = NoirColors.TextSecondary)
            Text(valueText, style = MaterialTheme.typography.bodySmall, color = Color.White, fontWeight = FontWeight.Medium)
        }
        Spacer(Modifier.height(4.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(Color.White.copy(alpha = 0.08f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(color)
            )
        }
    }
}
