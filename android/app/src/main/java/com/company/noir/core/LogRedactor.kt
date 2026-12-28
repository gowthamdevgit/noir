package com.company.noir.core

object LogRedactor {

    private val SENSITIVE_QUERY_KEYS = Regex(
        """([?&](?:api[_-]?key|apikey|token|access[_-]?token|auth|authorization|sig|signature|key|password|secret)=)[^&\s]+""",
        RegexOption.IGNORE_CASE
    )

    private val BEARER_PATTERN = Regex(
        """(Bearer\s+)[A-Za-z0-9._\-~+/]+=*""",
        RegexOption.IGNORE_CASE
    )

    private val BASE64_PATH_TOKEN = Regex(
        """(/u/[A-Za-z0-9_-]{8,}|/[A-Za-z0-9_-]{24,}\.[A-Za-z0-9_-]{12,})"""
    )

    private val MAGNET_TRACKER_PATTERN = Regex(
        """(magnet:\?xt=urn:btih:[A-Fa-f0-9]{8})[A-Fa-f0-9]+[^\s]*""",
        RegexOption.IGNORE_CASE
    )

    fun redactUrl(url: String?): String {
        if (url.isNullOrBlank()) return ""
        var out = url
        out = SENSITIVE_QUERY_KEYS.replace(out) { "${it.groupValues[1]}[REDACTED]" }
        out = BASE64_PATH_TOKEN.replace(out, "/[REDACTED]")
        out = MAGNET_TRACKER_PATTERN.replace(out) { "${it.groupValues[1]}..." }
        return out
    }

    fun redactText(input: String?): String {
        if (input.isNullOrBlank()) return ""
        var out = input
        out = BEARER_PATTERN.replace(out) { "${it.groupValues[1]}[REDACTED]" }
        out = SENSITIVE_QUERY_KEYS.replace(out) { "${it.groupValues[1]}[REDACTED]" }
        return out
    }

    fun redactHeaders(headers: Map<String, String>): Map<String, String> {
        val sensitive = setOf("authorization", "cookie", "set-cookie", "x-api-key", "x-emby-token", "x-mediabrowser-token")
        return headers.mapValues { (k, v) ->
            if (k.lowercase() in sensitive) "[REDACTED]" else v
        }
    }
}
