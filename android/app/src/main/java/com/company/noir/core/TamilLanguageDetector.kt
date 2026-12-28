package com.company.noir.core

import com.company.noir.data.model.AudioVerificationState
import java.util.Locale

data class TamilDetectionResult(
    val hasTamil: Boolean,
    val confidence: Double,
    val state: AudioVerificationState,
    val reasons: List<String>
)

object TamilLanguageDetector {

    private val TAMIL_UNICODE_RANGE = Regex("""[\u0B80-\u0BFF]""")
    private val STRONG_TAMIL_PATTERN = Regex(
        """\b(tamil|tam|தமிழ்|tam[\s._-]?dub|tamil[\s._-]?audio|kollywood|tamilmv|tamilrockers|tamilyogi|sun[\s._-]?tv|vijay[\s._-]?tv|zee[\s._-]?tamil)\b""",
        RegexOption.IGNORE_CASE
    )
    private val MULTI_SOUTH_PATTERN = Regex(
        """\b(multi[\s._-]?audio|dual[\s._-]?audio|hin[\s._-]?tam|tam[\s._-]?tel|tam[\s._-]?mal|tam[\s._-]?eng|indian[\s._-]?multi|south[\s._-]?dub|tmt)\b""",
        RegexOption.IGNORE_CASE
    )
    private val CODE_TAM_PATTERN = Regex(
        """(?:^|[\s\[\(\-_.|/])(ta|tam|ta-in)(?:$|[\s\]\)\-_.|/])""",
        RegexOption.IGNORE_CASE
    )
    private val NEGATIVE_ONLY_PATTERN = Regex(
        """\b(hindi[\s._-]?only|telugu[\s._-]?only|malayalam[\s._-]?only|eng[\s._-]?only|no[\s._-]?tamil)\b""",
        RegexOption.IGNORE_CASE
    )

    fun detect(
        title: String,
        description: String = "",
        languages: List<String> = emptyList(),
        originalLanguage: String? = null
    ): TamilDetectionResult {
        val combined = "$title $description ${languages.joinToString(" ")} ${originalLanguage.orEmpty()}"
        val lower = combined.lowercase(Locale.US)
        val reasons = mutableListOf<String>()
        var score = 0.0

        if (NEGATIVE_ONLY_PATTERN.containsMatchIn(lower)) {
            return TamilDetectionResult(
                hasTamil = false,
                confidence = 0.0,
                state = AudioVerificationState.UNKNOWN,
                reasons = listOf("Explicitly marked non-Tamil")
            )
        }

        if (originalLanguage?.lowercase(Locale.US) in setOf("ta", "tam", "tamil")) {
            score += 0.90
            reasons.add("Original language is Tamil")
        }

        if (languages.any { it.lowercase(Locale.US) in setOf("ta", "tam", "tamil", "ta-in", "தமிழ்") }) {
            score += 0.85
            reasons.add("Audio language tag includes Tamil")
        }

        if (TAMIL_UNICODE_RANGE.containsMatchIn(combined)) {
            score += 0.75
            reasons.add("Contains Tamil script")
        }

        if (STRONG_TAMIL_PATTERN.containsMatchIn(combined)) {
            score += 0.70
            reasons.add("Explicit Tamil marker detected")
        }

        if (CODE_TAM_PATTERN.containsMatchIn(combined) && score < 0.7) {
            score += 0.45
            reasons.add("Language code 'ta/tam' detected")
        }

        if (MULTI_SOUTH_PATTERN.containsMatchIn(combined)) {
            score += 0.35
            reasons.add("Multi/dual audio label")
        }

        val confidence = score.coerceIn(0.0, 1.0)
        val state = when {
            confidence >= 0.8 -> AudioVerificationState.VERIFIED
            confidence >= 0.45 -> AudioVerificationState.LIKELY
            confidence >= 0.25 -> AudioVerificationState.UNVERIFIED
            else -> AudioVerificationState.UNKNOWN
        }

        return TamilDetectionResult(
            hasTamil = confidence >= 0.45,
            confidence = confidence,
            state = state,
            reasons = reasons
        )
    }

    fun isTamilText(text: String): Boolean {
        return detect(title = text).hasTamil
    }
}
