package com.company.noir.core

import java.util.Locale

data class AudioTrackCandidate(
    val id: String,
    val groupIndex: Int,
    val trackIndex: Int,
    val label: String,
    val language: String?,
    val codec: String? = null,
    val channels: Int = 0,
    val isSupported: Boolean = true,
    val isSelected: Boolean = false
)

object AudioTrackSelector {

    private val LANGUAGE_CODE_MAP: Map<String, List<String>> = mapOf(
        "tamil" to listOf("ta", "tam", "ta-in"),
        "english" to listOf("en", "eng", "en-us", "en-gb"),
        "malayalam" to listOf("ml", "mal", "ml-in"),
        "telugu" to listOf("te", "tel", "te-in"),
        "hindi" to listOf("hi", "hin", "hi-in"),
        "kannada" to listOf("kn", "kan", "kn-in"),
        "japanese" to listOf("ja", "jpn", "ja-jp"),
        "korean" to listOf("ko", "kor", "ko-kr"),
        "spanish" to listOf("es", "spa", "es-es", "es-419"),
        "french" to listOf("fr", "fre", "fra", "fr-fr")
    )

    private val LANGUAGE_LABEL_MAP: Map<String, Regex> = mapOf(
        "english" to Regex("""\b(english|eng)\b""", RegexOption.IGNORE_CASE),
        "malayalam" to Regex("""\b(malayalam|mal|മലയാളം)\b""", RegexOption.IGNORE_CASE),
        "telugu" to Regex("""\b(telugu|tel|తెలుగు)\b""", RegexOption.IGNORE_CASE),
        "hindi" to Regex("""\b(hindi|hin|हिन्दी)\b""", RegexOption.IGNORE_CASE),
        "kannada" to Regex("""\b(kannada|kan|ಕನ್ನಡ)\b""", RegexOption.IGNORE_CASE),
        "japanese" to Regex("""\b(japanese|jpn|jap|日本語)\b""", RegexOption.IGNORE_CASE),
        "korean" to Regex("""\b(korean|kor|한국어)\b""", RegexOption.IGNORE_CASE),
        "spanish" to Regex("""\b(spanish|spa|español|castellano)\b""", RegexOption.IGNORE_CASE),
        "french" to Regex("""\b(french|fre|fra|français)\b""", RegexOption.IGNORE_CASE)
    )

    private val DISPLAY_NAMES: Map<String, String> = mapOf(
        "ta" to "Tamil",
        "tam" to "Tamil",
        "ta-in" to "Tamil",
        "en" to "English",
        "eng" to "English",
        "en-us" to "English",
        "en-gb" to "English",
        "ml" to "Malayalam",
        "mal" to "Malayalam",
        "te" to "Telugu",
        "tel" to "Telugu",
        "hi" to "Hindi",
        "hin" to "Hindi",
        "kn" to "Kannada",
        "kan" to "Kannada",
        "ja" to "Japanese",
        "jpn" to "Japanese",
        "ko" to "Korean",
        "kor" to "Korean",
        "es" to "Spanish",
        "spa" to "Spanish",
        "fr" to "French",
        "fre" to "French",
        "fra" to "French"
    )

    fun normalizeLanguageName(raw: String?): String {
        val clean = raw?.trim().orEmpty()
        if (clean.isBlank()) return "Tamil"
        val lower = clean.lowercase(Locale.US)
        DISPLAY_NAMES[lower]?.let { return it }
        val base = lower.substringBefore('-').substringBefore('_')
        DISPLAY_NAMES[base]?.let { return it }
        return clean.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.US) else it.toString() }
    }

    fun languageCodesFor(language: String): List<String> {
        val normalized = normalizeLanguageName(language).lowercase(Locale.US)
        return LANGUAGE_CODE_MAP[normalized] ?: listOf(normalized)
    }

    fun buildPreferredAudioCodes(
        primaryLanguage: String,
        secondaryLanguage: String = "English"
    ): List<String> {
        val primary = primaryLanguage.ifBlank { "Tamil" }
        val combined = LinkedHashSet<String>()
        combined.addAll(languageCodesFor(primary))
        if (secondaryLanguage.isNotBlank()) {
            combined.addAll(languageCodesFor(secondaryLanguage))
        }
        return combined.toList()
    }

    fun matchesLanguageCode(trackLanguage: String?, targetLanguage: String): Boolean {
        val raw = trackLanguage?.trim()?.lowercase(Locale.US).orEmpty()
        if (raw.isBlank() || raw == "und" || raw == "unknown") return false
        val codes = languageCodesFor(targetLanguage)
        if (raw in codes) return true
        val base = raw.substringBefore('-').substringBefore('_')
        return base in codes
    }

    fun matchesLanguageLabel(trackLabel: String?, targetLanguage: String): Boolean {
        val label = trackLabel?.trim().orEmpty()
        if (label.isBlank()) return false
        val canonical = normalizeLanguageName(targetLanguage).lowercase(Locale.US)
        if (canonical == "tamil") {
            return TamilLanguageDetector.detect(title = label).hasTamil
        }
        val pattern = LANGUAGE_LABEL_MAP[canonical]
        return pattern?.containsMatchIn(label) ?: label.contains(canonical, ignoreCase = true)
    }

    fun matchesLanguage(
        trackLanguage: String?,
        trackLabel: String?,
        targetLanguage: String
    ): Boolean {
        return matchesLanguageCode(trackLanguage, targetLanguage) ||
            matchesLanguageLabel(trackLabel, targetLanguage)
    }

    fun findPreferredTrack(
        tracks: List<AudioTrackCandidate>,
        primaryLanguage: String = "Tamil",
        secondaryLanguage: String = "English"
    ): AudioTrackCandidate? {
        val supported = tracks.filter { it.isSupported }
        if (supported.isEmpty()) return null

        val primary = primaryLanguage.ifBlank { "Tamil" }
        // 1. Exact ISO language code match for primary language
        supported.firstOrNull { matchesLanguageCode(it.language, primary) }?.let { return it }
        // 2. Label match for primary language (handles streams tagged "und" with "Tamil" in label)
        supported.firstOrNull { matchesLanguageLabel(it.label, primary) }?.let { return it }

        if (secondaryLanguage.isNotBlank() && !secondaryLanguage.equals(primary, ignoreCase = true)) {
            supported.firstOrNull { matchesLanguageCode(it.language, secondaryLanguage) }?.let { return it }
            supported.firstOrNull { matchesLanguageLabel(it.label, secondaryLanguage) }?.let { return it }
        }
        return null
    }

    fun friendlyCodec(mimeType: String?): String? {
        val raw = mimeType?.trim()?.lowercase(Locale.US).orEmpty()
        if (raw.isBlank()) return null
        return when {
            raw.contains("mp4a") || raw.contains("aac") -> "AAC"
            raw.contains("eac3") -> "EAC3"
            raw.contains("ac3") -> "AC3"
            raw.contains("truehd") -> "TrueHD"
            raw.contains("dts") -> "DTS"
            raw.contains("opus") -> "OPUS"
            raw.contains("vorbis") -> "Vorbis"
            raw.contains("flac") -> "FLAC"
            raw.contains("mpeg") || raw.contains("mp3") -> "MP3"
            else -> raw.substringAfter('/').uppercase(Locale.US).take(10)
        }
    }

    fun friendlyChannels(channels: Int): String? = when (channels) {
        1 -> "Mono"
        2 -> "2.0"
        6 -> "5.1"
        8 -> "7.1"
        in 3..16 -> "${channels}ch"
        else -> null
    }

    fun formatLanguageName(trackLanguage: String?, trackLabel: String?): String? {
        val code = trackLanguage?.trim()?.lowercase(Locale.US).orEmpty()
        if (code.isNotBlank() && code != "und" && code != "unknown") {
            DISPLAY_NAMES[code]?.let { return it }
            DISPLAY_NAMES[code.substringBefore('-').substringBefore('_')]?.let { return it }
            return code.uppercase(Locale.US)
        }
        if (!trackLabel.isNullOrBlank() && TamilLanguageDetector.detect(title = trackLabel).hasTamil) {
            return "Tamil"
        }
        return null
    }

    fun formatDisplayLabel(
        index: Int,
        language: String?,
        label: String?,
        codec: String?,
        channels: Int
    ): String {
        val cleanLabel = label?.trim().orEmpty()
        val langName = formatLanguageName(language, cleanLabel)
        val main = when {
            cleanLabel.isNotBlank() && langName != null &&
                !cleanLabel.contains(langName, ignoreCase = true) -> "$langName · $cleanLabel"
            cleanLabel.isNotBlank() -> cleanLabel
            langName != null -> langName
            else -> "Audio Track ${index + 1}"
        }
        val meta = listOfNotNull(friendlyCodec(codec), friendlyChannels(channels)).joinToString(" ")
        return if (meta.isNotBlank() && !main.contains(meta, ignoreCase = true)) "$main ($meta)" else main
    }
}
