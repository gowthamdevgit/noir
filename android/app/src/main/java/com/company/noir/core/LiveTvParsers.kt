package com.company.noir.core

import com.company.noir.data.model.EpgProgram
import com.company.noir.data.model.LiveTvCategory
import com.company.noir.data.model.LiveTvChannel
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

object LiveTvParsers {

    private val ATTR_REGEX = Regex("""([a-zA-Z0-9_-]+)="([^"]*)"""")
    private val XMLTV_PROGRAMME_REGEX = Regex(
        """<programme\s+([^>]+)>(.*?)</programme>""",
        setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
    )
    private val XMLTV_TITLE_REGEX = Regex("""<title[^>]*>(.*?)</title>""", RegexOption.DOT_MATCHES_ALL)
    private val XMLTV_DESC_REGEX = Regex("""<desc[^>]*>(.*?)</desc>""", RegexOption.DOT_MATCHES_ALL)
    private val XMLTV_CATEGORY_REGEX = Regex("""<category[^>]*>(.*?)</category>""", RegexOption.DOT_MATCHES_ALL)

    fun parseM3uPlaylist(
        rawContent: String,
        playlistId: String = "default",
        defaultLanguage: String? = null
    ): List<LiveTvChannel> {
        val lines = rawContent.lineSequence().map { it.trim() }.toList()
        val channels = mutableListOf<LiveTvChannel>()

        var currentName = ""
        var currentGroup = "General"
        var currentLogo: String? = null
        var currentTvgId: String? = null
        var currentLang: String? = defaultLanguage
        val currentHeaders = mutableMapOf<String, String>()
        var hasExtInf = false

        for (line in lines) {
            if (line.isEmpty()) continue
            when {
                line.startsWith("#EXTINF:", ignoreCase = true) -> {
                    hasExtInf = true
                    currentHeaders.clear()
                    val attrs = mutableMapOf<String, String>()
                    ATTR_REGEX.findAll(line).forEach { m ->
                        attrs[m.groupValues[1].lowercase(Locale.US)] = m.groupValues[2]
                    }
                    currentTvgId = attrs["tvg-id"]?.takeIf { it.isNotBlank() }
                    currentLogo = attrs["tvg-logo"]?.takeIf { it.isNotBlank() }
                    currentGroup = attrs["group-title"]?.takeIf { it.isNotBlank() } ?: "General"
                    currentLang = attrs["tvg-language"]?.takeIf { it.isNotBlank() } ?: defaultLanguage
                    currentName = line.substringAfterLast(',', "").trim()
                        .ifBlank { attrs["tvg-name"].orEmpty() }
                }

                line.startsWith("#EXTVLCOPT:", ignoreCase = true) -> {
                    val opt = line.substringAfter(':').trim()
                    when {
                        opt.startsWith("http-user-agent=", ignoreCase = true) ->
                            currentHeaders["User-Agent"] = opt.substringAfter('=')
                        opt.startsWith("http-referrer=", ignoreCase = true) ||
                            opt.startsWith("http-referer=", ignoreCase = true) ->
                            currentHeaders["Referer"] = opt.substringAfter('=')
                        opt.startsWith("http-origin=", ignoreCase = true) ->
                            currentHeaders["Origin"] = opt.substringAfter('=')
                    }
                }

                line.startsWith("#") -> Unit

                hasExtInf && (line.startsWith("http://", true) || line.startsWith("https://", true)) -> {
                    val name = currentName.ifBlank { "Channel ${channels.size + 1}" }
                    val category = classifyCategory(name, currentGroup, currentLang)
                    val isTamil = TamilLanguageDetector.isTamilText("$name $currentGroup ${currentLang.orEmpty()}") ||
                        defaultLanguage.equals("ta", ignoreCase = true)
                    val isSports = category == LiveTvCategory.SPORTS ||
                        currentGroup.contains("sport", ignoreCase = true)
                    val id = "ch_${playlistId}_${abs((name + line).hashCode())}"

                    channels.add(
                        LiveTvChannel(
                            id = id,
                            name = name,
                            url = line,
                            logoUrl = currentLogo,
                            group = currentGroup,
                            category = category,
                            language = currentLang,
                            tvgId = currentTvgId,
                            playlistId = playlistId,
                            headers = currentHeaders.toMap(),
                            isTamil = isTamil,
                            isSports = isSports
                        )
                    )
                    hasExtInf = false
                    currentHeaders.clear()
                }
            }
        }
        return channels
    }

    fun classifyCategory(name: String, group: String, language: String?): LiveTvCategory {
        val text = "$name $group ${language.orEmpty()}".lowercase(Locale.US)
        return when {
            text.contains("sport") || text.contains("cricket") || text.contains("football") ||
                text.contains("espn") || text.contains("star sports") || text.contains("sony ten") ->
                LiveTvCategory.SPORTS
            text.contains("tamil") || text.contains("தமிழ்") || language?.equals("ta", true) == true ->
                LiveTvCategory.TAMIL
            text.contains("news") || text.contains("24x7") -> LiveTvCategory.NEWS
            text.contains("movie") || text.contains("cinema") -> LiveTvCategory.MOVIES
            text.contains("music") || text.contains("isai") -> LiveTvCategory.MUSIC
            text.contains("kid") || text.contains("cartoon") -> LiveTvCategory.KIDS
            text.contains("doc") || text.contains("discovery") || text.contains("nat geo") -> LiveTvCategory.DOCUMENTARY
            text.contains("entertain") || text.contains("tv") -> LiveTvCategory.ENTERTAINMENT
            else -> LiveTvCategory.OTHER
        }
    }

    fun parseXmltvEpg(xmlContent: String, maxPrograms: Int = 1200): List<EpgProgram> {
        val results = mutableListOf<EpgProgram>()
        val matches = XMLTV_PROGRAMME_REGEX.findAll(xmlContent)
        for (match in matches) {
            if (results.size >= maxPrograms) break
            val attrBlock = match.groupValues[1]
            val body = match.groupValues[2]
            val attrs = mutableMapOf<String, String>()
            ATTR_REGEX.findAll(attrBlock).forEach { a ->
                attrs[a.groupValues[1].lowercase(Locale.US)] = a.groupValues[2]
            }
            val channelId = attrs["channel"] ?: continue
            val startMs = parseXmltvTimestamp(attrs["start"]) ?: continue
            val endMs = parseXmltvTimestamp(attrs["stop"]) ?: (startMs + 3_600_000L)
            val title = decodeXml(XMLTV_TITLE_REGEX.find(body)?.groupValues?.getOrNull(1).orEmpty()).trim()
            if (title.isEmpty()) continue
            val desc = decodeXml(XMLTV_DESC_REGEX.find(body)?.groupValues?.getOrNull(1).orEmpty()).trim()
            val category = decodeXml(XMLTV_CATEGORY_REGEX.find(body)?.groupValues?.getOrNull(1).orEmpty()).trim()
                .takeIf { it.isNotEmpty() }

            results.add(
                EpgProgram(
                    id = "epg_${abs((channelId + startMs + title).hashCode())}",
                    channelId = channelId,
                    title = title,
                    description = desc,
                    startEpochMs = startMs,
                    endEpochMs = endMs,
                    category = category
                )
            )
        }
        return results
    }

    fun parseXmltvTimestamp(raw: String?): Long? {
        if (raw.isNullOrBlank()) return null
        val compact = raw.trim().replace(" ", "")
        return try {
            val pattern = if (compact.length >= 19) "yyyyMMddHHmmssZ" else "yyyyMMddHHmmss"
            val fmt = SimpleDateFormat(pattern, Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
            fmt.parse(compact.take(if (pattern.endsWith("Z")) 19 else 14))?.time
        } catch (_: Exception) {
            null
        }
    }

    private fun decodeXml(value: String): String {
        return value
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&apos;", "'")
    }
}
