package com.company.noir.data.model

import kotlinx.serialization.Serializable

@Serializable
enum class ExtensionKind {
    STREMIO,
    NUVIO,
    M3U,
    CLOUDSTREAM_UNSUPPORTED
}

@Serializable
enum class ExtensionTab {
    ALL,
    STREMIO,
    NUVIO,
    IPTV,
    DISCOVER
}

@Serializable
enum class ExtensionStatus {
    ACTIVE,
    DISABLED,
    ERROR,
    SYNCING
}

@Serializable
data class StremioCatalogRef(
    val id: String,
    val type: String,
    val name: String,
    val extraSupported: List<String> = emptyList()
)

@Serializable
data class ExtensionItem(
    val id: String,
    val name: String,
    val kind: ExtensionKind,
    val manifestUrl: String,
    val version: String = "1.0.0",
    val description: String = "",
    val iconUrl: String? = null,
    val enabled: Boolean = true,
    val isBuiltIn: Boolean = false,
    val isRegionalTamil: Boolean = false,
    val status: ExtensionStatus = ExtensionStatus.ACTIVE,
    val lastError: String? = null,
    val lastCheckedEpochMs: Long = 0L,
    val types: List<String> = emptyList(),
    val resources: List<String> = emptyList(),
    val catalogs: List<StremioCatalogRef> = emptyList(),
    val idPrefixes: List<String> = emptyList(),
    val priority: Int = 50,
    val author: String? = null,
    val categories: List<String> = emptyList(),
    val channelCount: Int = 0
)

@Serializable
data class ExtensionInstallPreview(
    val name: String,
    val version: String,
    val description: String,
    val kind: ExtensionKind,
    val manifestUrl: String,
    val iconUrl: String? = null,
    val types: List<String> = emptyList(),
    val resources: List<String> = emptyList(),
    val catalogs: List<StremioCatalogRef> = emptyList(),
    val warning: String? = null,
    val isSupported: Boolean = true
)

@Serializable
data class ExtensionErrorLog(
    val id: String,
    val extensionId: String,
    val extensionName: String,
    val timestampEpochMs: Long,
    val message: String,
    val operation: String
)

@Serializable
data class ExtensionConfigBackup(
    val schemaVersion: Int = 1,
    val exportedAtEpochMs: Long,
    val stremioUrls: List<String> = emptyList(),
    val nuvioRepoUrls: List<String> = emptyList(),
    val m3uUrls: List<String> = emptyList()
)

@Serializable
data class ProviderFetchStatus(
    val providerId: String,
    val providerName: String,
    val status: String, // loading, ok, empty, error, timeout
    val streamCount: Int = 0,
    val latencyMs: Long = 0L,
    val message: String? = null
)
