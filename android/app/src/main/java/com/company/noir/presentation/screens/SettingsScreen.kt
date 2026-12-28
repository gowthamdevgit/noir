package com.company.noir.presentation.screens

import android.media.MediaCodecList
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.company.noir.data.model.ACCENT_PRESETS
import com.company.noir.presentation.components.MediaBadge
import com.company.noir.presentation.components.NoirSwitchRow
import com.company.noir.presentation.theme.NoirColors
import com.company.noir.presentation.theme.parseHexColor
import com.company.noir.presentation.viewmodel.MainViewModel

@Composable
fun SettingsScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit
) {
    val settings by viewModel.settings.collectAsState()

    val supportedDecoders = remember {
        runCatching {
            val list = MediaCodecList(MediaCodecList.REGULAR_CODECS)
            list.codecInfos
                .filter { !it.isEncoder }
                .flatMap { info -> info.supportedTypes.toList() }
                .filter { it.startsWith("video/") || it.startsWith("audio/") }
                .map { it.substringAfter('/').uppercase() }
                .distinct()
                .sorted()
                .take(12)
        }.getOrDefault(listOf("AVC", "HEVC", "VP9", "AV1", "AAC", "OPUS"))
    }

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
            Text("Settings", style = MaterialTheme.typography.headlineMedium)
        }

        // Accent Color Presets
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(NoirColors.Card)
                .border(0.5.dp, NoirColors.Border, RoundedCornerShape(14.dp))
                .padding(16.dp)
        ) {
            Text("Accent Color", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ACCENT_PRESETS.forEach { preset ->
                    val active = settings.accentHex.equals(preset.hex, true)
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.clickable {
                            viewModel.updateSettings { it.copy(accentHex = preset.hex) }
                        }
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(parseHexColor(preset.hex))
                                .border(
                                    width = if (active) 2.5.dp else 0.dp,
                                    color = if (active) Color.White else Color.Transparent,
                                    shape = CircleShape
                                )
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(preset.name.substringBefore(" "), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        // Playback Preferences
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(NoirColors.Card)
                .border(0.5.dp, NoirColors.Border, RoundedCornerShape(14.dp))
        ) {
            Text("Playback & Audio", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(16.dp, 14.dp, 16.dp, 4.dp))
            NoirSwitchRow(
                title = "Prioritize Tamil Audio",
                subtitle = "Rank Tamil native & dubbed streams first",
                checked = settings.prioritizeTamilAudio,
                onCheckedChange = { v -> viewModel.updateSettings { it.copy(prioritizeTamilAudio = v) } }
            )
            NoirSwitchRow(
                title = "Hardware Video Decoding",
                subtitle = "Use device MediaCodec hardware pipelines",
                checked = settings.hardwareDecoding,
                onCheckedChange = { v -> viewModel.updateSettings { it.copy(hardwareDecoding = v) } }
            )
            NoirSwitchRow(
                title = "Auto-play Next Episode",
                checked = settings.autoPlayNextEpisode,
                onCheckedChange = { v -> viewModel.updateSettings { it.copy(autoPlayNextEpisode = v) } }
            )
            NoirSwitchRow(
                title = "Show P2P Torrent Sources",
                subtitle = "Display infoHash links for external clients",
                checked = settings.showExternalTorrents,
                onCheckedChange = { v -> viewModel.updateSettings { it.copy(showExternalTorrents = v) } }
            )
            NoirSwitchRow(
                title = "Allow Local / LAN Addresses",
                subtitle = "Enable for local Jellyfin or Emby home servers",
                checked = settings.allowLanHosts,
                onCheckedChange = { v -> viewModel.updateSettings { it.copy(allowLanHosts = v) } }
            )
            NoirSwitchRow(
                title = "Data Saver Mode",
                subtitle = "Prefer smaller 720p streams on cellular",
                checked = settings.dataSaverMode,
                onCheckedChange = { v -> viewModel.updateSettings { it.copy(dataSaverMode = v) } }
            )
        }

        Spacer(Modifier.height(14.dp))

        // Native Android Codec Capabilities
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(NoirColors.Card)
                .border(0.5.dp, NoirColors.Border, RoundedCornerShape(14.dp))
                .padding(16.dp)
        ) {
            Text("Device Decoder Capabilities", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(4.dp))
            Text("Reported directly by Android MediaCodecList", style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                supportedDecoders.forEach { codec ->
                    MediaBadge(codec)
                }
            }
        }
    }
}
