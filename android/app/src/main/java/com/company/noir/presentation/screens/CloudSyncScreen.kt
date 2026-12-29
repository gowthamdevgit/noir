package com.company.noir.presentation.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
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
import androidx.compose.ui.unit.dp
import com.company.noir.core.TimeFormatters
import com.company.noir.presentation.components.MediaBadge
import com.company.noir.presentation.components.NoirSwitchRow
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
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 100.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
            Text("Cloud Sync & Devices", style = MaterialTheme.typography.headlineMedium)
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(NoirColors.Card)
                .border(0.5.dp, NoirColors.Border, RoundedCornerShape(14.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Sync Status", style = MaterialTheme.typography.titleMedium)
                MediaBadge(
                    text = if (!configured) "Setup Needed" else syncStatus.state.uppercase(),
                    color = if (user != null && configured) Color(0x3322C55E) else NoirColors.Elevated,
                    textColor = if (user != null && configured) NoirColors.Success else NoirColors.TextSecondary
                )
            }
            Text(
                text = "Last synced: ${TimeFormatters.formatRelativeTime(syncStatus.lastSyncedEpochMs)}",
                style = MaterialTheme.typography.bodySmall
            )
            Text(
                text = "Est. daily usage: ~${syncStatus.estimatedDailyReads} reads / ~${syncStatus.estimatedDailyWrites} writes (Spark free tier safe)",
                style = MaterialTheme.typography.bodySmall
            )
            Spacer(Modifier.height(4.dp))
            if (user == null) {
                Button(
                    onClick = onOpenAuth,
                    colors = ButtonDefaults.buttonColors(containerColor = accent),
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Sign In to Sync") }
            } else if (user?.isEmailVerified == false) {
                Text(
                    text = "Verify your email (${user?.email.orEmpty()}) to unlock cloud writes.",
                    style = MaterialTheme.typography.bodySmall,
                    color = NoirColors.Warning
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = { viewModel.refreshEmailVerification() },
                        colors = ButtonDefaults.buttonColors(containerColor = accent),
                        modifier = Modifier.weight(1f)
                    ) { Text("I Verified") }
                    OutlinedButton(
                        onClick = { viewModel.resendEmailVerification() },
                        modifier = Modifier.weight(1f)
                    ) { Text("Resend", color = Color.White) }
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = { viewModel.triggerManualCloudSync() },
                        colors = ButtonDefaults.buttonColors(containerColor = accent),
                        modifier = Modifier.weight(1f)
                    ) { Text("Sync Now") }
                    OutlinedButton(
                        onClick = { viewModel.createCloudBackup() },
                        modifier = Modifier.weight(1f)
                    ) { Text("Backup", color = Color.White) }
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(NoirColors.Card)
                .border(0.5.dp, NoirColors.Border, RoundedCornerShape(14.dp))
        ) {
            Text("Sync Categories", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(16.dp, 14.dp, 16.dp, 4.dp))
            NoirSwitchRow("Cloud Sync Enabled", checked = settings.cloudSyncEnabled, onCheckedChange = { v -> viewModel.updateSettings { it.copy(cloudSyncEnabled = v) } })
            NoirSwitchRow("Watch History & Continue", checked = settings.syncContinueWatching, onCheckedChange = { v -> viewModel.updateSettings { it.copy(syncContinueWatching = v) } })
            NoirSwitchRow("Watchlist & Favorites", checked = settings.syncWatchlist, onCheckedChange = { v -> viewModel.updateSettings { it.copy(syncWatchlist = v, syncFavorites = v) } })
            NoirSwitchRow("Extensions & Manifests", checked = settings.syncAddons, onCheckedChange = { v -> viewModel.updateSettings { it.copy(syncAddons = v) } })
            NoirSwitchRow("Audio Sync Offsets", subtitle = "Never uploads stream URLs or tokens", checked = settings.syncAudioMappings, onCheckedChange = { v -> viewModel.updateSettings { it.copy(syncAudioMappings = v) } })
            NoirSwitchRow("Search History", checked = settings.syncSearchHistory, onCheckedChange = { v -> viewModel.updateSettings { it.copy(syncSearchHistory = v) } })
        }

        if (devices.isNotEmpty()) {
            Spacer(Modifier.height(14.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(NoirColors.Card)
                    .border(0.5.dp, NoirColors.Border, RoundedCornerShape(14.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Registered Devices (${devices.size})", style = MaterialTheme.typography.titleMedium)
                devices.forEach { dev ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(dev.deviceName, style = MaterialTheme.typography.titleMedium)
                            Text("${dev.platform} · ${TimeFormatters.formatRelativeTime(dev.lastActiveEpochMs)}", style = MaterialTheme.typography.bodySmall)
                        }
                        IconButton(onClick = { viewModel.removeDevice(dev.deviceId) }) {
                            Icon(Icons.Default.Delete, contentDescription = "Revoke device", tint = NoirColors.TextTertiary)
                        }
                    }
                }
            }
        }
    }
}
