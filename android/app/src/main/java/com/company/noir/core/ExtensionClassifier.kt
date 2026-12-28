package com.company.noir.core

import com.company.noir.data.model.ExtensionKind

object ExtensionClassifier {

    fun classifyUrl(rawUrl: String): ExtensionKind {
        val url = rawUrl.trim().lowercase()
        return when {
            url.substringBefore('?').endsWith(".cs3") -> ExtensionKind.CLOUDSTREAM_UNSUPPORTED
            url.substringBefore('?').endsWith(".m3u") ||
                url.substringBefore('?').endsWith(".m3u8") ||
                url.contains("iptv-org.github.io/iptv") -> ExtensionKind.M3U
            url.contains("nuvio") && url.contains("raw.githubusercontent.com") -> ExtensionKind.NUVIO
            url.contains("manifest.json") && url.contains("raw.githubusercontent.com") -> ExtensionKind.NUVIO
            else -> ExtensionKind.STREMIO
        }
    }

    fun classifyFromManifestJson(rawUrl: String, hasProvidersArray: Boolean): ExtensionKind {
        val urlKind = classifyUrl(rawUrl)
        if (urlKind == ExtensionKind.M3U || urlKind == ExtensionKind.CLOUDSTREAM_UNSUPPORTED) {
            return urlKind
        }
        return if (hasProvidersArray) ExtensionKind.NUVIO else ExtensionKind.STREMIO
    }
}
