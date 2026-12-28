package com.company.noir.core

import java.net.URI
import java.net.InetAddress
import java.util.Locale

data class UrlValidationResult(
    val isValid: Boolean,
    val normalizedUrl: String? = null,
    val reason: String? = null
)

object UrlValidator {

    private val ALLOWED_SCHEMES = setOf("http", "https")

    private val PRIVATE_HOST_SUFFIXES = listOf(
        ".local",
        ".internal",
        ".home.arpa"
    )

    fun validateHttpUrl(raw: String, allowLan: Boolean = false): UrlValidationResult {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) {
            return UrlValidationResult(false, reason = "URL cannot be empty")
        }
        val uri = try {
            URI(trimmed)
        } catch (_: Exception) {
            return UrlValidationResult(false, reason = "Malformed URL")
        }

        val scheme = uri.scheme?.lowercase(Locale.US)
        if (scheme == null || scheme !in ALLOWED_SCHEMES) {
            return UrlValidationResult(false, reason = "Only HTTP and HTTPS URLs are allowed")
        }

        val host = uri.host?.lowercase(Locale.US)
        if (host.isNullOrBlank()) {
            return UrlValidationResult(false, reason = "Missing host name")
        }

        if (isMetadataHost(host)) {
            return UrlValidationResult(false, reason = "Blocked cloud metadata address")
        }

        if (!allowLan && isLocalOrPrivateHost(host)) {
            return UrlValidationResult(false, reason = "Local or private network addresses are disabled")
        }

        return UrlValidationResult(true, normalizedUrl = trimmed)
    }

    fun isSafeHttpsOnly(raw: String): Boolean {
        val trimmed = raw.trim()
        return try {
            val uri = URI(trimmed)
            uri.scheme?.equals("https", ignoreCase = true) == true &&
                !uri.host.isNullOrBlank() &&
                !isMetadataHost(uri.host.lowercase(Locale.US))
        } catch (_: Exception) {
            false
        }
    }

    private fun isMetadataHost(host: String): Boolean {
        return host == "169.254.169.254" ||
            host == "metadata.google.internal" ||
            host == "metadata"
    }

    fun isLocalOrPrivateHost(host: String): Boolean {
        val h = host.lowercase(Locale.US).removeSurrounding("[", "]")
        if (h == "localhost" || h == "127.0.0.1" || h == "::1" || h == "0.0.0.0") return true
        if (PRIVATE_HOST_SUFFIXES.any { h.endsWith(it) }) return true

        // Check IPv4 numeric private ranges without DNS lookup
        val ipv4Parts = h.split('.')
        if (ipv4Parts.size == 4 && ipv4Parts.all { it.toIntOrNull() in 0..255 }) {
            val a = ipv4Parts[0].toInt()
            val b = ipv4Parts[1].toInt()
            return when {
                a == 10 -> true
                a == 127 -> true
                a == 0 -> true
                a == 169 && b == 254 -> true
                a == 172 && b in 16..31 -> true
                a == 192 && b == 168 -> true
                a == 100 && b in 64..127 -> true
                else -> false
            }
        }

        // Check IPv6 link-local / unique-local prefixes
        if (h.startsWith("fc") || h.startsWith("fd") || h.startsWith("fe80:")) return true

        return false
    }

    fun isHostResolvablePublic(host: String): Boolean {
        return try {
            val addresses = InetAddress.getAllByName(host)
            addresses.all { addr ->
                !addr.isLoopbackAddress &&
                    !addr.isLinkLocalAddress &&
                    !addr.isSiteLocalAddress &&
                    !addr.isAnyLocalAddress
            }
        } catch (_: Exception) {
            false
        }
    }

    fun isMagnetOrTorrent(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        return url.startsWith("magnet:", ignoreCase = true) ||
            url.endsWith(".torrent", ignoreCase = true)
    }

    fun isCloudStreamPackage(url: String): Boolean {
        return url.substringBefore('?').endsWith(".cs3", ignoreCase = true)
    }
}
