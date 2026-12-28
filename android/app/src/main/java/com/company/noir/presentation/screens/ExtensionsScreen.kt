package com.company.noir.presentation.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.company.noir.data.model.ExtensionKind
import com.company.noir.presentation.components.MediaBadge
import com.company.noir.presentation.components.TamilAudioBadge
import com.company.noir.presentation.theme.LocalNoirAccent
import com.company.noir.presentation.theme.NoirColors
import com.company.noir.presentation.viewmodel.MainViewModel

@Composable
fun ExtensionsScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit
) {
    val extensions by viewModel.extensions.collectAsState()
    val preview by viewModel.installPreview.collectAsState()
    val isInspecting by viewModel.isInspecting.collectAsState()
    val accent = LocalNoirAccent.current
    val context = LocalContext.current

    var selectedTab by remember { mutableStateOf("All") }
    var installUrl by remember { mutableStateOf("") }
    var showImportDialog by remember { mutableStateOf(false) }
    var importJson by remember { mutableStateOf("") }

    val filtered = remember(extensions, selectedTab) {
        extensions.filter { ext ->
            when (selectedTab) {
                "Stremio" -> ext.kind == ExtensionKind.STREMIO
                "Nuvio" -> ext.kind == ExtensionKind.NUVIO
                "IPTV" -> ext.kind == ExtensionKind.M3U
                else -> true
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
                Text("Extensions (${extensions.size})", style = MaterialTheme.typography.headlineMedium)
            }
            Row {
                IconButton(onClick = { showImportDialog = true }) {
                    Icon(Icons.Default.Upload, contentDescription = "Import JSON")
                }
                IconButton(onClick = {
                    viewModel.exportExtensionsJson { backupJson ->
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("NOIR Extensions Backup", backupJson))
                        viewModel.showMessage("Copied backup JSON to clipboard")
                    }
                }) {
                    Icon(Icons.Default.ContentCopy, contentDescription = "Export JSON")
                }
            }
        }

        // Add manifest / playlist bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = installUrl,
                onValueChange = { installUrl = it },
                placeholder = { Text("Paste manifest.json or .m3u URL", fontSize = 12.sp) },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            Button(
                onClick = { if (installUrl.isNotBlank()) viewModel.inspectExtensionUrl(installUrl) },
                colors = ButtonDefaults.buttonColors(containerColor = accent),
                shape = RoundedCornerShape(10.dp)
            ) {
                if (isInspecting) {
                    CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.height(16.dp).width(16.dp))
                } else {
                    Icon(Icons.Default.Add, contentDescription = "Inspect")
                }
            }
        }

        Row(
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf("All", "Stremio", "Nuvio", "IPTV", "Discover").forEach { tab ->
                FilterChip(selected = selectedTab == tab, onClick = { selectedTab = tab }, label = { Text(tab) })
            }
        }

        if (selectedTab == "Discover") {
            LazyColumn(
                contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 100.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(viewModel.repository.api.discoverExtensions, key = { it.id }) { item ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(NoirColors.Card)
                            .border(0.5.dp, NoirColors.Border, RoundedCornerShape(12.dp))
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(item.name, style = MaterialTheme.typography.titleMedium)
                                MediaBadge(item.badge)
                            }
                            Text(item.description, style = MaterialTheme.typography.bodySmall)
                        }
                        Spacer(Modifier.width(8.dp))
                        OutlinedButton(onClick = { viewModel.inspectExtensionUrl(item.manifestUrl) }) {
                            Text("Install", color = accent, fontSize = 11.sp)
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 100.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(filtered, key = { it.id }) { ext ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(NoirColors.Card)
                            .border(0.5.dp, NoirColors.Border, RoundedCornerShape(12.dp))
                            .padding(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(ext.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Spacer(Modifier.height(4.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    MediaBadge(ext.kind.name)
                                    if (ext.isBuiltIn) MediaBadge("Built-in")
                                    if (ext.isRegionalTamil) TamilAudioBadge()
                                }
                            }
                            Switch(
                                checked = ext.enabled,
                                onCheckedChange = { viewModel.toggleExtension(ext, it) }
                            )
                            if (!ext.isBuiltIn) {
                                IconButton(onClick = { viewModel.deleteExtension(ext.id) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Remove", tint = NoirColors.TextTertiary)
                                }
                            }
                        }
                        if (ext.description.isNotBlank()) {
                            Spacer(Modifier.height(6.dp))
                            Text(ext.description, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }

    preview?.let { p ->
        AlertDialog(
            onDismissRequest = { viewModel.clearInstallPreview() },
            containerColor = NoirColors.SurfaceSecondary,
            title = { Text(p.name) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    MediaBadge(p.kind.name)
                    Text(p.description, style = MaterialTheme.typography.bodySmall)
                    p.warning?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = NoirColors.Warning)
                    }
                }
            },
            confirmButton = {
                if (p.isSupported) {
                    Button(
                        onClick = { viewModel.confirmInstallPreview(); installUrl = "" },
                        colors = ButtonDefaults.buttonColors(containerColor = accent)
                    ) { Text("Install") }
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.clearInstallPreview() }) { Text("Close") }
            }
        )
    }

    if (showImportDialog) {
        AlertDialog(
            onDismissRequest = { showImportDialog = false },
            containerColor = NoirColors.SurfaceSecondary,
            title = { Text("Import Extension Backup JSON") },
            text = {
                OutlinedTextField(
                    value = importJson,
                    onValueChange = { importJson = it },
                    placeholder = { Text("{\"schemaVersion\":1,\"stremioUrls\":[...]}") },
                    minLines = 5,
                    maxLines = 8
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.importExtensionsJson(importJson)
                        importJson = ""
                        showImportDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = accent)
                ) { Text("Import") }
            },
            dismissButton = {
                TextButton(onClick = { showImportDialog = false }) { Text("Cancel") }
            }
        )
    }
}
