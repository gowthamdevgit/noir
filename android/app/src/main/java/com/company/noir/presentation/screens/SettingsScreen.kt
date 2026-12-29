package com.company.noir.presentation.screens

import android.media.MediaCodecList
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DataSaverOn
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Lan
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Public
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.company.noir.data.model.ACCENT_PRESETS
import com.company.noir.presentation.components.MediaBadge
import com.company.noir.presentation.components.NoirCardDivider
import com.company.noir.presentation.components.NoirGroupedCard
import com.company.noir.presentation.components.NoirSwitchRow
import com.company.noir.presentation.components.NoirTopBar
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
            .verticalScroll(rememberScrollState())
            .padding(bottom = 100.dp)
    ) {
        NoirTopBar(
            title = "Settings",
            subtitle = "Theme, playback engine & network privacy",
            onBack = onBack
        )

        // Accent Color Presets
        NoirGroupedCard(
            title = "Accent Color",
            contentPadding = PaddingValues(bottom = 16.dp)
        ) {
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                ACCENT_PRESETS.forEach { preset ->
                    val active = settings.accentHex.equals(preset.hex, true)
                    val swatchColor = parseHexColor(preset.hex)
                    val scale by animateFloatAsState(
                        targetValue = if (active) 1.08f else 1f,
                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                        label = "swatch_scale"
                    )
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .scale(scale)
                            .clickable {
                                viewModel.updateSettings { it.copy(accentHex = preset.hex) }
                            }
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(swatchColor)
                                .border(
                                    width = if (active) 2.5.dp else 1.dp,
                                    color = if (active) Color.White else NoirColors.BorderSubtle,
                                    shape = CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (active) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = "Selected",
                                    tint = if (preset.hex.equals("#E4E4E7", true)) Color.Black else Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = preset.name,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (active) Color.White else NoirColors.TextSecondary,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        NoirGroupedCard(title = "Playback & Audio") {
            NoirSwitchRow(
                leadingIcon = Icons.Default.GraphicEq,
                title = "Prioritize Tamil Audio",
                subtitle = "Rank Tamil native & dubbed streams first",
                checked = settings.prioritizeTamilAudio,
                onCheckedChange = { v -> viewModel.updateSettings { it.copy(prioritizeTamilAudio = v) } }
            )
            NoirCardDivider()
            NoirSwitchRow(
                leadingIcon = Icons.Default.Memory,
                title = "Hardware Video Decoding",
                subtitle = "Use device MediaCodec hardware pipelines",
                checked = settings.hardwareDecoding,
                onCheckedChange = { v -> viewModel.updateSettings { it.copy(hardwareDecoding = v) } }
            )
            NoirCardDivider()
            NoirSwitchRow(
                leadingIcon = Icons.Default.SkipNext,
                title = "Auto-play Next Episode",
                checked = settings.autoPlayNextEpisode,
                onCheckedChange = { v -> viewModel.updateSettings { it.copy(autoPlayNextEpisode = v) } }
            )
            NoirCardDivider()
            NoirSwitchRow(
                leadingIcon = Icons.Default.Autorenew,
                title = "Auto-Fallback on Stream Failure",
                subtitle = "Automatically switch compatible source while keeping position",
                checked = settings.autoFallbackOnError,
                onCheckedChange = { v -> viewModel.updateSettings { it.copy(autoFallbackOnError = v) } }
            )
        }

        Spacer(Modifier.height(14.dp))

        NoirGroupedCard(title = "Network & Sources") {
            NoirSwitchRow(
                leadingIcon = Icons.Default.Public,
                title = "Show P2P Torrent Sources",
                subtitle = "Display infoHash links for external clients",
                checked = settings.showExternalTorrents,
                onCheckedChange = { v -> viewModel.updateSettings { it.copy(showExternalTorrents = v) } }
            )
            NoirCardDivider()
            NoirSwitchRow(
                leadingIcon = Icons.Default.Lan,
                title = "Allow Local / LAN Addresses",
                subtitle = "Enable for local Jellyfin or Emby home servers",
                checked = settings.allowLanHosts,
                onCheckedChange = { v -> viewModel.updateSettings { it.copy(allowLanHosts = v) } }
            )
            NoirCardDivider()
            NoirSwitchRow(
                leadingIcon = Icons.Default.DataSaverOn,
                title = "Data Saver Mode",
                subtitle = "Prefer smaller 720p streams on cellular",
                checked = settings.dataSaverMode,
                onCheckedChange = { v -> viewModel.updateSettings { it.copy(dataSaverMode = v) } }
            )
        }

        Spacer(Modifier.height(14.dp))

        NoirGroupedCard(
            title = "Device Decoder Capabilities",
            contentPadding = PaddingValues(bottom = 16.dp)
        ) {
            Text(
                text = "Reported directly by Android MediaCodecList",
                style = MaterialTheme.typography.bodySmall,
                color = NoirColors.TextSecondary,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                supportedDecoders.forEach { codec ->
                    MediaBadge(codec)
                }
            }
        }
    }
}
