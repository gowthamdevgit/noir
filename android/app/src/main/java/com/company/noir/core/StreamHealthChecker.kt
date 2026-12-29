package com.company.noir.core

import com.company.noir.data.model.StreamFormat
import com.company.noir.data.model.StreamHealthReport
import com.company.noir.data.model.StreamHealthState
import com.company.noir.data.model.StreamSource
import com.company.noir.data.remote.NoirHttpClient
import java.io.ByteArrayOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.URI
import java.net.URLDecoder
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

data class HealthCheckConfig(
    val connectTimeoutMs: Long = 5_000L,
    val readTimeoutMs: Long = 7_000L,
    val maxRetries: Int = 1,
    val cacheTtlMs: Long = 3L * 60_000L,
    val concurrency: Int = 5
)

class StreamHealthChecker(
    private val http: NoirHttpClient,
    private val config: HealthCheckConfig = HealthCheckConfig(),
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) {
    private data class CacheEntry(
        val report: StreamHealthReport,
        val cachedAtMs: Long
    )

    private val cache = ConcurrentHashMap<String, CacheEntry>()
    private val inFlight = ConcurrentHashMap<String, Deferred<StreamHealthReport>>()
    private val cacheGeneration = AtomicInteger(0)

    fun invalidateCache() {
        cacheGeneration.incrementAndGet()
        cache.clear()
    }

    fun getCachedReport(stream: StreamSource): StreamHealthReport? {
        val key = cacheKey(stream) ?: return null
        val entry = cache[key] ?: return null
        val now = clockMs()
        if (now - entry.cachedAtMs > config.cacheTtlMs) {
            cache.remove(key, entry)
            return null
        }
        val expiresAt = entry.report.expiresAtEpochMs
        if (expiresAt != null && now >= expiresAt) {
            cache.remove(key, entry)
            return null
        }
        return entry.report
    }

    suspend fun checkBatch(
        streams: List<StreamSource>,
        prioritizeIds: Set<String> = emptySet(),
        allowLan: Boolean = false,
        forceRefresh: Boolean = false,
        onResult: (streamId: String, report: StreamHealthReport) -> Unit
    ) = coroutineScope {
        val ordered = streams.sortedByDescending { prioritizeIds.contains(it.id) }
        val semaphore = Semaphore(config.concurrency.coerceIn(4, 6))
        ordered.map { stream ->
            async {
                if (!forceRefresh) {
                    val cached = getCachedReport(stream)
                    if (cached != null) {
                        onResult(stream.id, cached)
                        return@async
                    }
                }
                val report = semaphore.withPermit {
                    checkStream(stream, allowLan = allowLan, forceRefresh = forceRefresh)
                }
                onResult(stream.id, report)
            }
        }.awaitAll()
    }

    suspend fun checkStream(
        stream: StreamSource,
        allowLan: Boolean = false,
        forceRefresh: Boolean = false
    ): StreamHealthReport {
        val key = cacheKey(stream)
        if (!forceRefresh && key != null) {
            getCachedReport(stream)?.let { return it }
        }
        val genAtStart = cacheGeneration.get()
        if (key == null) {
            return performCheck(stream, allowLan)
        }

        return coroutineScope {
            val existing = inFlight[key]
            if (existing != null && !forceRefresh && existing.isActive) {
                return@coroutineScope existing.await()
            }
            val deferred = createCheckDeferred(this, stream, allowLan, key, genAtStart)
            val raced = inFlight.putIfAbsent(key, deferred)
            if (raced != null && !forceRefresh && raced.isActive) {
                deferred.cancel()
                raced.await()
            } else {
                inFlight[key] = deferred
                try {
                    deferred.await()
                } finally {
                    inFlight.remove(key, deferred)
                }
            }
        }
    }

    private fun createCheckDeferred(
        scope: CoroutineScope,
        stream: StreamSource,
        allowLan: Boolean,
        key: String,
        genAtStart: Int
    ): Deferred<StreamHealthReport> = scope.async {
        val report = performCheck(stream, allowLan)
        if (cacheGeneration.get() == genAtStart && report.state != StreamHealthState.CHECKING) {
            cache[key] = CacheEntry(report = report, cachedAtMs = clockMs())
        }
        report
    }

    private suspend fun performCheck(
        stream: StreamSource,
        allowLan: Boolean
    ): StreamHealthReport {
        val now = clockMs()
        if (stream.isExternalOnly && stream.url.isNullOrBlank() && stream.infoHash.isNullOrBlank()) {
            return StreamHealthReport(
                state = StreamHealthState.UNKNOWN,
                detail = "External link only",
                checkedAtEpochMs = now
            )
        }

        val url = stream.url?.trim()?.takeIf { it.isNotBlank() }
        if (url != null && (url.startsWith("http://", ignoreCase = true) || url.startsWith("https://", ignoreCase = true))) {
            val expiryMs = extractSignedExpiryMs(url)
            if (expiryMs != null && expiryMs <= now) {
                return StreamHealthReport(
                    state = StreamHealthState.UNAVAILABLE,
                    detail = "Signed stream URL expired",
                    checkedAtEpochMs = now,
                    expiresAtEpochMs = expiryMs,
                    isExpiredUrl = true
                )
            }
            return checkHttpStreamWithRetry(stream, url, allowLan, expiryMs)
        }

        val infoHash = stream.infoHash ?: extractMagnetInfoHash(url)
        if (infoHash != null || stream.isTorrent || stream.format == StreamFormat.MAGNET) {
            return checkTorrentHealth(stream, infoHash, url)
        }

        return StreamHealthReport(
            state = StreamHealthState.UNKNOWN,
            detail = "No verifiable stream URL",
            checkedAtEpochMs = now
        )
    }

    private suspend fun checkHttpStreamWithRetry(
        stream: StreamSource,
        url: String,
        allowLan: Boolean,
        expiresAtMs: Long?
    ): StreamHealthReport {
        var lastReport: StreamHealthReport? = null
        val maxAttempts = config.maxRetries.coerceAtLeast(0) + 1
        for (attempt in 0 until maxAttempts) {
            val report = checkHttpStreamOnce(stream, url, allowLan, expiresAtMs, retried = attempt > 0)
            if (report.state != StreamHealthState.UNAVAILABLE || attempt == maxAttempts - 1) {
                return report
            }
            // Retry only on transient transport/timeout or 5xx errors
            val retryable = report.detail.contains("timed out", ignoreCase = true) ||
                report.detail.contains("failed", ignoreCase = true) ||
                report.detail.contains("HTTP 5", ignoreCase = true) ||
                report.detail.contains("HTTP 429", ignoreCase = true)
            if (!retryable) return report
            lastReport = report
        }
        return lastReport ?: StreamHealthReport(
            state = StreamHealthState.UNKNOWN,
            detail = "Unable to verify",
            checkedAtEpochMs = clockMs()
        )
    }

    private suspend fun checkHttpStreamOnce(
        stream: StreamSource,
        url: String,
        allowLan: Boolean,
        expiresAtMs: Long?,
        retried: Boolean
    ): StreamHealthReport {
        val lowerUrl = url.lowercase(Locale.US)
        val isLikelyHls = stream.format == StreamFormat.HLS || lowerUrl.contains(".m3u8")
        val isLikelyDash = stream.format == StreamFormat.DASH || lowerUrl.contains(".mpd")

        if (isLikelyHls) {
            return checkHlsStream(stream, url, allowLan, expiresAtMs, retried)
        }
        if (isLikelyDash) {
            return checkDashStream(stream, url, allowLan, expiresAtMs, retried)
        }

        // Step 1: Try HEAD first where supported
        val headProbe = http.probeHttp(
            url = url,
            method = "HEAD",
            headers = stream.headers,
            maxBytes = 0,
            connectTimeoutMs = config.connectTimeoutMs,
            readTimeoutMs = config.readTimeoutMs,
            allowLan = allowLan
        )

        val now = clockMs()
        val headCode = headProbe.statusCode
        val headMime = headProbe.contentType?.lowercase(Locale.US).orEmpty()

        // Redirects or content type might reveal HLS/DASH even without extension
        if (headCode in 200..299) {
            if (headMime.contains("mpegurl") || headProbe.finalUrl.lowercase(Locale.US).contains(".m3u8")) {
                return checkHlsStream(stream, headProbe.finalUrl, allowLan, expiresAtMs, retried)
            }
            if (headMime.contains("dash+xml") || headProbe.finalUrl.lowercase(Locale.US).contains(".mpd")) {
                return checkDashStream(stream, headProbe.finalUrl, allowLan, expiresAtMs, retried)
            }
        }

        // Explicit terminal client/auth expiry errors when HEAD succeeded or definitively rejected
        if (headCode in listOf(401, 404, 410, 451)) {
            val expiredHint = headCode == 410
            return StreamHealthReport(
                state = StreamHealthState.UNAVAILABLE,
                latencyMs = headProbe.latencyMs,
                ttfbMs = headProbe.ttfbMs,
                contentType = headProbe.contentType,
                detail = if (expiredHint) "Expired stream URL (HTTP $headCode)" else "Unavailable (HTTP $headCode)",
                checkedAtEpochMs = now,
                expiresAtEpochMs = expiresAtMs,
                isExpiredUrl = expiredHint
            )
        }

        // Step 2: Bounded GET Range check to validate actual media bytes & avoid false HTTP 200 HTML error pages.
        // Also covers servers returning 403/405/501/0 on HEAD (such as S3/R2 signed GET URLs).
        val rangeProbe = http.probeHttp(
            url = headProbe.finalUrl.ifBlank { url },
            method = "GET",
            headers = stream.headers,
            rangeHeader = "bytes=0-32767",
            maxBytes = 32_768,
            connectTimeoutMs = config.connectTimeoutMs,
            readTimeoutMs = config.readTimeoutMs,
            allowLan = allowLan
        )

        val checkTime = clockMs()
        val code = rangeProbe.statusCode
        val mime = rangeProbe.contentType?.lowercase(Locale.US).orEmpty()

        if (code == 0) {
            return StreamHealthReport(
                state = StreamHealthState.UNAVAILABLE,
                latencyMs = rangeProbe.latencyMs,
                ttfbMs = rangeProbe.ttfbMs,
                detail = rangeProbe.errorMessage ?: "Connection failed",
                checkedAtEpochMs = checkTime,
                expiresAtEpochMs = expiresAtMs
            )
        }

        if (code == 410 || code == 404 || code == 401 || code == 403 || code >= 500) {
            val bodySample = rangeProbe.bodyPrefixText
            val expired = code == 410 ||
                bodySample.contains("expired", ignoreCase = true) ||
                bodySample.contains("ExpiredToken", ignoreCase = true)
            return StreamHealthReport(
                state = StreamHealthState.UNAVAILABLE,
                latencyMs = rangeProbe.latencyMs,
                ttfbMs = rangeProbe.ttfbMs,
                contentType = rangeProbe.contentType,
                detail = if (expired) "URL expired or token invalid (HTTP $code)" else "Server error (HTTP $code)",
                checkedAtEpochMs = checkTime,
                expiresAtEpochMs = expiresAtMs,
                isExpiredUrl = expired
            )
        }

        if (code !in 200..299 && code != 206 && code != 416) {
            return StreamHealthReport(
                state = StreamHealthState.UNAVAILABLE,
                latencyMs = rangeProbe.latencyMs,
                ttfbMs = rangeProbe.ttfbMs,
                contentType = rangeProbe.contentType,
                detail = "HTTP $code",
                checkedAtEpochMs = checkTime,
                expiresAtEpochMs = expiresAtMs
            )
        }

        // Check if redirect or Range GET returned playlist/manifest content
        val prefixText = rangeProbe.bodyPrefixText
        if (mime.contains("mpegurl") || prefixText.trimStart().startsWith("#EXTM3U")) {
            return checkHlsStream(stream, rangeProbe.finalUrl, allowLan, expiresAtMs, retried)
        }
        if (mime.contains("dash+xml") || prefixText.trimStart().startsWith("<MPD", ignoreCase = true)) {
            return checkDashStream(stream, rangeProbe.finalUrl, allowLan, expiresAtMs, retried)
        }

        // Detect HTML or error payloads even when status is 200 OK
        val errorPayloadReason = detectErrorPayload(mime, rangeProbe.bodyPrefixBytes, prefixText)
        if (errorPayloadReason != null) {
            val isExpired = errorPayloadReason.contains("expired", ignoreCase = true)
            return StreamHealthReport(
                state = StreamHealthState.UNAVAILABLE,
                latencyMs = rangeProbe.latencyMs,
                ttfbMs = rangeProbe.ttfbMs,
                contentType = rangeProbe.contentType,
                detail = errorPayloadReason,
                checkedAtEpochMs = checkTime,
                expiresAtEpochMs = expiresAtMs,
                isExpiredUrl = isExpired,
                isHtmlError = true
            )
        }

        if (rangeProbe.bodyPrefixBytes.isEmpty() && headProbe.contentLength == null && code != 416) {
            return StreamHealthReport(
                state = StreamHealthState.UNSTABLE,
                latencyMs = rangeProbe.latencyMs,
                ttfbMs = rangeProbe.ttfbMs,
                contentType = rangeProbe.contentType,
                detail = "Empty stream body returned",
                startupReadiness = "Uncertain startup",
                checkedAtEpochMs = checkTime,
                expiresAtEpochMs = expiresAtMs
            )
        }

        val containerMatched = hasRecognizedMediaSignature(
            mime = mime,
            url = rangeProbe.finalUrl,
            bytes = rangeProbe.bodyPrefixBytes,
            declaredSize = rangeProbe.contentRangeTotalLength ?: headProbe.contentLength ?: rangeProbe.contentLength
        )
        if (!containerMatched) {
            return StreamHealthReport(
                state = StreamHealthState.UNAVAILABLE,
                latencyMs = rangeProbe.latencyMs,
                ttfbMs = rangeProbe.ttfbMs,
                contentType = rangeProbe.contentType,
                detail = "Invalid video response (${mime.ifBlank { "unknown content" }})",
                checkedAtEpochMs = checkTime,
                expiresAtEpochMs = expiresAtMs
            )
        }

        val effectiveLatency = rangeProbe.latencyMs
        val effectiveTtfb = rangeProbe.ttfbMs
        val (state, readiness) = classifyLatency(effectiveTtfb, effectiveLatency, retried)
        val rangeNote = if (code == 206) "Range OK" else if (headCode == 200) "Direct HTTP" else "Verified"
        return StreamHealthReport(
            state = state,
            latencyMs = effectiveLatency,
            ttfbMs = effectiveTtfb,
            contentType = rangeProbe.contentType ?: headProbe.contentType,
            detail = "$rangeNote • ${effectiveTtfb}ms TTFB",
            startupReadiness = readiness,
            checkedAtEpochMs = checkTime,
            expiresAtEpochMs = expiresAtMs
        )
    }

    private suspend fun checkHlsStream(
        stream: StreamSource,
        playlistUrl: String,
        allowLan: Boolean,
        expiresAtMs: Long?,
        retried: Boolean
    ): StreamHealthReport {
        val manifestProbe = http.probeHttp(
            url = playlistUrl,
            method = "GET",
            headers = stream.headers,
            maxBytes = 131_072,
            connectTimeoutMs = config.connectTimeoutMs,
            readTimeoutMs = config.readTimeoutMs,
            allowLan = allowLan
        )
        val now = clockMs()
        if (manifestProbe.statusCode !in 200..299) {
            val expired = manifestProbe.statusCode == 410 ||
                manifestProbe.bodyPrefixText.contains("expired", ignoreCase = true)
            return StreamHealthReport(
                state = StreamHealthState.UNAVAILABLE,
                latencyMs = manifestProbe.latencyMs,
                ttfbMs = manifestProbe.ttfbMs,
                contentType = manifestProbe.contentType,
                detail = if (expired) "HLS playlist expired" else manifestProbe.errorMessage ?: "HLS unreachable",
                checkedAtEpochMs = now,
                expiresAtEpochMs = expiresAtMs,
                isExpiredUrl = expired
            )
        }

        val text = manifestProbe.bodyPrefixText
        if (!text.trimStart().startsWith("#EXTM3U")) {
            val htmlErr = detectErrorPayload(
                manifestProbe.contentType.orEmpty(),
                manifestProbe.bodyPrefixBytes,
                text
            )
            return StreamHealthReport(
                state = StreamHealthState.UNAVAILABLE,
                latencyMs = manifestProbe.latencyMs,
                ttfbMs = manifestProbe.ttfbMs,
                contentType = manifestProbe.contentType,
                detail = htmlErr ?: "Invalid HLS playlist (missing #EXTM3U)",
                checkedAtEpochMs = now,
                expiresAtEpochMs = expiresAtMs,
                isHtmlError = htmlErr != null
            )
        }

        // If master playlist, fetch first variant playlist
        var activePlaylistUrl = manifestProbe.finalUrl
        var mediaPlaylistText = text
        var totalLatency = manifestProbe.latencyMs
        var totalTtfb = manifestProbe.ttfbMs

        val variantRef = extractFirstHlsUri(mediaPlaylistText, wantStreamVariant = true)
        if (variantRef != null) {
            val resolvedVariant = resolveRelativeUrl(activePlaylistUrl, variantRef)
            if (resolvedVariant != null) {
                val variantProbe = http.probeHttp(
                    url = resolvedVariant,
                    method = "GET",
                    headers = stream.headers,
                    maxBytes = 131_072,
                    connectTimeoutMs = config.connectTimeoutMs,
                    readTimeoutMs = config.readTimeoutMs,
                    allowLan = allowLan
                )
                totalLatency += variantProbe.latencyMs
                if (variantProbe.statusCode !in 200..299 || !variantProbe.bodyPrefixText.trimStart().startsWith("#EXTM3U")) {
                    return StreamHealthReport(
                        state = StreamHealthState.UNAVAILABLE,
                        latencyMs = totalLatency,
                        ttfbMs = totalTtfb,
                        contentType = variantProbe.contentType,
                        detail = "HLS variant playlist unavailable",
                        checkedAtEpochMs = clockMs(),
                        expiresAtEpochMs = expiresAtMs
                    )
                }
                activePlaylistUrl = variantProbe.finalUrl
                mediaPlaylistText = variantProbe.bodyPrefixText
            }
        }

        val segmentRef = extractFirstHlsUri(mediaPlaylistText, wantStreamVariant = false)
        if (segmentRef == null) {
            return StreamHealthReport(
                state = StreamHealthState.UNAVAILABLE,
                latencyMs = totalLatency,
                ttfbMs = totalTtfb,
                contentType = manifestProbe.contentType,
                detail = "HLS playlist contains no media segments",
                checkedAtEpochMs = clockMs(),
                expiresAtEpochMs = expiresAtMs
            )
        }

        val resolvedSegment = resolveRelativeUrl(activePlaylistUrl, segmentRef)
        if (resolvedSegment != null) {
            val segProbe = http.probeHttp(
                url = resolvedSegment,
                method = "GET",
                headers = stream.headers,
                rangeHeader = "bytes=0-16383",
                maxBytes = 16_384,
                connectTimeoutMs = config.connectTimeoutMs,
                readTimeoutMs = config.readTimeoutMs,
                allowLan = allowLan
            )
            totalLatency = maxOf(totalLatency, segProbe.latencyMs)
            totalTtfb = maxOf(totalTtfb, segProbe.ttfbMs)
            if (segProbe.statusCode !in 200..299 && segProbe.statusCode != 206) {
                return StreamHealthReport(
                    state = StreamHealthState.UNAVAILABLE,
                    latencyMs = totalLatency,
                    ttfbMs = totalTtfb,
                    contentType = segProbe.contentType,
                    detail = "HLS media segment failed (HTTP ${segProbe.statusCode})",
                    checkedAtEpochMs = clockMs(),
                    expiresAtEpochMs = expiresAtMs
                )
            }
            val segHtmlErr = detectErrorPayload(
                segProbe.contentType.orEmpty(),
                segProbe.bodyPrefixBytes,
                segProbe.bodyPrefixText
            )
            if (segHtmlErr != null) {
                return StreamHealthReport(
                    state = StreamHealthState.UNAVAILABLE,
                    latencyMs = totalLatency,
                    ttfbMs = totalTtfb,
                    detail = "HLS segment returned error page",
                    checkedAtEpochMs = clockMs(),
                    expiresAtEpochMs = expiresAtMs,
                    isHtmlError = true
                )
            }
        }

        val (state, readiness) = classifyLatency(totalTtfb, totalLatency, retried)
        return StreamHealthReport(
            state = state,
            latencyMs = totalLatency,
            ttfbMs = totalTtfb,
            contentType = manifestProbe.contentType ?: "application/vnd.apple.mpegurl",
            detail = "HLS manifest + segment verified",
            startupReadiness = readiness,
            checkedAtEpochMs = clockMs(),
            expiresAtEpochMs = expiresAtMs
        )
    }

    private suspend fun checkDashStream(
        stream: StreamSource,
        mpdUrl: String,
        allowLan: Boolean,
        expiresAtMs: Long?,
        retried: Boolean
    ): StreamHealthReport {
        val mpdProbe = http.probeHttp(
            url = mpdUrl,
            method = "GET",
            headers = stream.headers,
            maxBytes = 262_144,
            connectTimeoutMs = config.connectTimeoutMs,
            readTimeoutMs = config.readTimeoutMs,
            allowLan = allowLan
        )
        val now = clockMs()
        if (mpdProbe.statusCode !in 200..299) {
            return StreamHealthReport(
                state = StreamHealthState.UNAVAILABLE,
                latencyMs = mpdProbe.latencyMs,
                ttfbMs = mpdProbe.ttfbMs,
                contentType = mpdProbe.contentType,
                detail = mpdProbe.errorMessage ?: "DASH MPD unavailable",
                checkedAtEpochMs = now,
                expiresAtEpochMs = expiresAtMs
            )
        }

        val xml = mpdProbe.bodyPrefixText
        if (!xml.contains("<MPD", ignoreCase = true)) {
            val htmlErr = detectErrorPayload(mpdProbe.contentType.orEmpty(), mpdProbe.bodyPrefixBytes, xml)
            return StreamHealthReport(
                state = StreamHealthState.UNAVAILABLE,
                latencyMs = mpdProbe.latencyMs,
                ttfbMs = mpdProbe.ttfbMs,
                contentType = mpdProbe.contentType,
                detail = htmlErr ?: "Invalid DASH manifest (missing <MPD)",
                checkedAtEpochMs = now,
                expiresAtEpochMs = expiresAtMs,
                isHtmlError = htmlErr != null
            )
        }

        var totalLatency = mpdProbe.latencyMs
        var totalTtfb = mpdProbe.ttfbMs

        val initTarget = extractDashInitOrBaseUrl(xml)
        val resolvedInit = initTarget?.let { resolveRelativeUrl(mpdProbe.finalUrl, it) }
        var verifiedSegment = false
        if (resolvedInit != null && !resolvedInit.contains("$")) {
            val segProbe = http.probeHttp(
                url = resolvedInit,
                method = "GET",
                headers = stream.headers,
                rangeHeader = "bytes=0-16383",
                maxBytes = 16_384,
                connectTimeoutMs = config.connectTimeoutMs,
                readTimeoutMs = config.readTimeoutMs,
                allowLan = allowLan
            )
            totalLatency = maxOf(totalLatency, segProbe.latencyMs)
            totalTtfb = maxOf(totalTtfb, segProbe.ttfbMs)
            if (segProbe.statusCode !in 200..299 && segProbe.statusCode != 206) {
                return StreamHealthReport(
                    state = StreamHealthState.UNAVAILABLE,
                    latencyMs = totalLatency,
                    ttfbMs = totalTtfb,
                    contentType = segProbe.contentType,
                    detail = "DASH init segment unavailable (HTTP ${segProbe.statusCode})",
                    checkedAtEpochMs = clockMs(),
                    expiresAtEpochMs = expiresAtMs
                )
            }
            val err = detectErrorPayload(segProbe.contentType.orEmpty(), segProbe.bodyPrefixBytes, segProbe.bodyPrefixText)
            if (err != null) {
                return StreamHealthReport(
                    state = StreamHealthState.UNAVAILABLE,
                    latencyMs = totalLatency,
                    ttfbMs = totalTtfb,
                    detail = "DASH init segment returned error page",
                    checkedAtEpochMs = clockMs(),
                    expiresAtEpochMs = expiresAtMs,
                    isHtmlError = true
                )
            }
            verifiedSegment = true
        }

        val (state, readiness) = classifyLatency(totalTtfb, totalLatency, retried)
        return StreamHealthReport(
            state = state,
            latencyMs = totalLatency,
            ttfbMs = totalTtfb,
            contentType = mpdProbe.contentType ?: "application/dash+xml",
            detail = if (verifiedSegment) "DASH manifest + init segment verified" else "DASH MPD verified",
            startupReadiness = readiness,
            checkedAtEpochMs = clockMs(),
            expiresAtEpochMs = expiresAtMs
        )
    }

    private suspend fun checkTorrentHealth(
        stream: StreamSource,
        infoHashRaw: String?,
        magnetUrl: String?
    ): StreamHealthReport {
        val now = clockMs()
        val infoHashBytes = decodeInfoHash20Bytes(infoHashRaw)
        if (infoHashBytes == null) {
            return StreamHealthReport(
                state = StreamHealthState.UNAVAILABLE,
                detail = "Invalid torrent infoHash",
                checkedAtEpochMs = now
            )
        }

        val magnetTrackers = magnetUrl?.let(::extractMagnetTrackers).orEmpty()
        val trackers = (stream.trackers + magnetTrackers)
            .map { it.trim() }
            .filter { it.startsWith("udp://", ignoreCase = true) || it.startsWith("http://", ignoreCase = true) || it.startsWith("https://", ignoreCase = true) }
            .distinct()
            .take(5)

        if (trackers.isEmpty()) {
            return StreamHealthReport(
                state = StreamHealthState.UNKNOWN,
                seeders = stream.seeders,
                peers = stream.peers,
                detail = "No trackers available to verify live swarm",
                startupReadiness = "Requires debrid cache or external torrent app",
                checkedAtEpochMs = now
            )
        }

        val startNs = System.nanoTime()
        var bestSeeders: Int? = null
        var bestPeers: Int? = null
        var reachableTrackers = 0

        for (tracker in trackers) {
            val result = if (tracker.startsWith("udp://", ignoreCase = true)) {
                scrapeUdpTracker(tracker, infoHashBytes, timeoutMs = minOf(3_000, config.connectTimeoutMs.toInt()))
            } else {
                scrapeHttpTracker(tracker, infoHashBytes)
            }
            if (result != null) {
                reachableTrackers += 1
                val (seeds, leechers) = result
                bestSeeders = maxOf(bestSeeders ?: 0, seeds)
                bestPeers = maxOf(bestPeers ?: 0, seeds + leechers)
            }
        }

        val latencyMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
        if (reachableTrackers == 0) {
            return StreamHealthReport(
                state = StreamHealthState.UNSTABLE,
                latencyMs = latencyMs,
                seeders = stream.seeders,
                peers = stream.peers,
                detail = "Trackers unreachable (${trackers.size} tested)",
                startupReadiness = "Cannot confirm active peers",
                checkedAtEpochMs = clockMs()
            )
        }

        val liveSeeders = bestSeeders ?: 0
        val livePeers = bestPeers ?: 0
        if (liveSeeders == 0 && livePeers == 0) {
            return StreamHealthReport(
                state = StreamHealthState.UNAVAILABLE,
                latencyMs = latencyMs,
                seeders = 0,
                peers = 0,
                detail = "Stalled torrent • 0 seeders / 0 peers",
                startupReadiness = "Stalled",
                checkedAtEpochMs = clockMs()
            )
        }

        // Do NOT mark playable from seed count alone: require live tracker connectivity + peers + note external requirement
        val state = when {
            liveSeeders == 0 -> StreamHealthState.UNSTABLE
            liveSeeders in 1..3 -> StreamHealthState.UNSTABLE
            else -> StreamHealthState.AVERAGE
        }
        return StreamHealthReport(
            state = state,
            latencyMs = latencyMs,
            ttfbMs = latencyMs,
            seeders = liveSeeders,
            peers = livePeers,
            detail = "$liveSeeders live seeds • $livePeers peers ($reachableTrackers tracker OK)",
            startupReadiness = if (liveSeeders >= 10) "P2P ready (external/debrid required)" else "Low swarm speed",
            checkedAtEpochMs = clockMs()
        )
    }

    private suspend fun scrapeUdpTracker(
        trackerUrl: String,
        infoHash20: ByteArray,
        timeoutMs: Int
    ): Pair<Int, Int>? = withContext(Dispatchers.IO) {
        runCatching {
            val uri = URI(trackerUrl)
            val host = uri.host ?: return@withContext null
            val port = if (uri.port > 0) uri.port else 80
            DatagramSocket().use { socket ->
                socket.soTimeout = timeoutMs
                val address = InetAddress.getByName(host)

                val txId = (System.nanoTime() and 0x7FFFFFFFL).toInt()
                val connectReq = ByteBuffer.allocate(16).order(ByteOrder.BIG_ENDIAN).apply {
                    putLong(0x41727101980L) // BEP-15 protocol_id
                    putInt(0) // action = connect
                    putInt(txId)
                }.array()
                socket.send(DatagramPacket(connectReq, connectReq.size, address, port))

                val connectRespBuf = ByteArray(16)
                val connectResp = DatagramPacket(connectRespBuf, connectRespBuf.size)
                socket.receive(connectResp)
                if (connectResp.length < 16) return@withContext null
                val connBb = ByteBuffer.wrap(connectRespBuf).order(ByteOrder.BIG_ENDIAN)
                val connAction = connBb.int
                val connTx = connBb.int
                val connectionId = connBb.long
                if (connAction != 0 || connTx != txId) return@withContext null

                val scrapeTx = txId xor 0x13572468
                val scrapeReq = ByteBuffer.allocate(36).order(ByteOrder.BIG_ENDIAN).apply {
                    putLong(connectionId)
                    putInt(2) // action = scrape
                    putInt(scrapeTx)
                    put(infoHash20)
                }.array()
                socket.send(DatagramPacket(scrapeReq, scrapeReq.size, address, port))

                val scrapeRespBuf = ByteArray(32)
                val scrapeResp = DatagramPacket(scrapeRespBuf, scrapeRespBuf.size)
                socket.receive(scrapeResp)
                if (scrapeResp.length < 20) return@withContext null
                val scrapeBb = ByteBuffer.wrap(scrapeRespBuf).order(ByteOrder.BIG_ENDIAN)
                val scrapeAction = scrapeBb.int
                val respTx = scrapeBb.int
                if (scrapeAction != 2 || respTx != scrapeTx) return@withContext null
                val seeders = scrapeBb.int.coerceAtLeast(0)
                scrapeBb.int // completed
                val leechers = scrapeBb.int.coerceAtLeast(0)
                seeders to leechers
            }
        }.getOrNull()
    }

    private suspend fun scrapeHttpTracker(
        trackerUrl: String,
        infoHash20: ByteArray
    ): Pair<Int, Int>? {
        val scrapeBase = when {
            trackerUrl.contains("/announce") -> trackerUrl.replace("/announce", "/scrape")
            else -> return null
        }
        val sep = if (scrapeBase.contains("?")) "&" else "?"
        val encodedHash = infoHash20.joinToString("") { byte ->
            "%${"%02x".format(byte.toInt() and 0xFF)}"
        }
        val probe = http.probeHttp(
            url = "$scrapeBase${sep}info_hash=$encodedHash",
            method = "GET",
            maxBytes = 16_384,
            connectTimeoutMs = 3_000L,
            readTimeoutMs = 3_000L,
            allowLan = false
        )
        if (probe.statusCode !in 200..299 || probe.bodyPrefixBytes.isEmpty()) return null
        val text = probe.bodyPrefixBytes.toString(Charsets.ISO_8859_1)
        val seeds = Regex("""8:completei(\d+)e""").find(text)?.groupValues?.get(1)?.toIntOrNull()
        val leechers = Regex("""10:incompletei(\d+)e""").find(text)?.groupValues?.get(1)?.toIntOrNull()
        if (seeds == null && leechers == null) return null
        return (seeds ?: 0) to (leechers ?: 0)
    }

    private fun classifyLatency(
        ttfbMs: Long,
        latencyMs: Long,
        retried: Boolean
    ): Pair<StreamHealthState, String> {
        if (retried) {
            return StreamHealthState.UNSTABLE to "Recovered on retry (${ttfbMs}ms)"
        }
        return when {
            ttfbMs <= 650L && latencyMs <= 1_400L -> StreamHealthState.EXCELLENT to "Fast startup (~${ttfbMs}ms)"
            ttfbMs <= 1_500L && latencyMs <= 3_000L -> StreamHealthState.GOOD to "Normal startup (~${ttfbMs}ms)"
            ttfbMs <= 3_500L -> StreamHealthState.AVERAGE to "Slow response (~${ttfbMs}ms)"
            else -> StreamHealthState.UNSTABLE to "High latency (~${ttfbMs}ms)"
        }
    }

    private fun detectErrorPayload(
        mimeLower: String,
        bytes: ByteArray,
        text: String
    ): String? {
        if (mimeLower.contains("text/html") || mimeLower.contains("application/xhtml")) {
            return "HTML error page instead of media stream"
        }
        if (bytes.isEmpty()) return null
        val trimmed = text.trimStart()
        val lower = trimmed.lowercase(Locale.US)
        if (lower.startsWith("<!doctype html") ||
            lower.startsWith("<html") ||
            lower.startsWith("<head") ||
            lower.startsWith("<body")
        ) {
            val expiredHint = lower.contains("expired") || lower.contains("token")
            return if (expiredHint) "HTML expired stream page" else "HTML error page instead of video"
        }
        if (lower.startsWith("<?xml") || lower.startsWith("<error>")) {
            if (!lower.contains("<mpd") && (lower.contains("<error>") || lower.contains("accessdenied") || lower.contains("expiredtoken"))) {
                return if (lower.contains("expired")) "Signed URL token expired (XML Error)" else "Storage access denied (XML Error)"
            }
        }
        if (mimeLower.contains("application/json") || trimmed.startsWith("{")) {
            if (!mimeLower.contains("dash") && !mimeLower.contains("mpegurl")) {
                val expiredHint = lower.contains("expired")
                return if (expiredHint) "Expired URL JSON error" else "JSON error payload instead of stream"
            }
        }
        if (mimeLower.startsWith("text/plain") && !lower.startsWith("#extm3u")) {
            return "Plain text error response instead of video"
        }
        return null
    }

    private fun hasRecognizedMediaSignature(
        mime: String,
        url: String,
        bytes: ByteArray,
        declaredSize: Long?
    ): Boolean {
        if (declaredSize != null && declaredSize in 1L..512L) {
            // Very tiny direct video response (<512 bytes) is almost always an error stub
            return false
        }
        if (bytes.size >= 8) {
            // ISO BMFF (MP4 / M4V / MOV): "ftyp" at byte 4..7, or moov/mdat/free
            val boxType = String(bytes, 4, 4, Charsets.US_ASCII)
            if (boxType == "ftyp" || boxType == "moov" || boxType == "mdat" || boxType == "free" || boxType == "wide") {
                return true
            }
            // EBML (Matroska MKV / WebM): 1A 45 DF A3
            if ((bytes[0].toInt() and 0xFF) == 0x1A &&
                (bytes[1].toInt() and 0xFF) == 0x45 &&
                (bytes[2].toInt() and 0xFF) == 0xDF &&
                (bytes[3].toInt() and 0xFF) == 0xA3
            ) {
                return true
            }
            // MPEG-TS sync byte 0x47
            if ((bytes[0].toInt() and 0xFF) == 0x47 && bytes.size >= 189 && (bytes[188].toInt() and 0xFF) == 0x47) {
                return true
            }
            // FLV or AVI/RIFF
            if ((bytes[0] == 'F'.code.toByte() && bytes[1] == 'L'.code.toByte() && bytes[2] == 'V'.code.toByte()) ||
                (bytes[0] == 'R'.code.toByte() && bytes[1] == 'I'.code.toByte() && bytes[2] == 'F'.code.toByte() && bytes[3] == 'F'.code.toByte())
            ) {
                return true
            }
        }
        // Accept explicit binary/video content types that passed HTML/JSON/XML rejection
        if (mime.startsWith("video/") || mime.contains("octet-stream") || mime.contains("matroska")) {
            return true
        }
        val lowerUrl = url.lowercase(Locale.US)
        if (lowerUrl.contains(".mp4") || lowerUrl.contains(".mkv") || lowerUrl.contains(".webm")) {
            // If file claimed mp4/mkv/webm but started with printable ASCII text, reject it
            val mostlyAsciiText = bytes.take(64).count { b ->
                val v = b.toInt() and 0xFF
                v in 0x20..0x7E || v == 0x09 || v == 0x0A || v == 0x0D
            } == minOf(64, bytes.size) && bytes.size >= 16
            return !mostlyAsciiText
        }
        return mime.isBlank() || mime.startsWith("audio/")
    }

    private fun extractFirstHlsUri(playlist: String, wantStreamVariant: Boolean): String? {
        val lines = playlist.lines().map { it.trim() }.filter { it.isNotEmpty() }
        var expectVariantNext = false
        for (line in lines) {
            if (line.startsWith("#EXT-X-STREAM-INF", ignoreCase = true)) {
                expectVariantNext = true
                continue
            }
            if (line.startsWith("#EXT-X-MAP:", ignoreCase = true) && !wantStreamVariant) {
                val uriMatch = Regex("""URI="([^"]+)"""").find(line)
                if (uriMatch != null) return uriMatch.groupValues[1]
            }
            if (line.startsWith("#")) continue
            if (wantStreamVariant) {
                if (expectVariantNext) return line
            } else {
                if (!expectVariantNext) return line
                expectVariantNext = false
            }
        }
        return null
    }

    private fun extractDashInitOrBaseUrl(mpdXml: String): String? {
        val initAttr = Regex("""initialization="([^"]+)"""").find(mpdXml)?.groupValues?.get(1)
        if (!initAttr.isNullOrBlank() && !initAttr.contains("$")) {
            val base = Regex("""<BaseURL>([^<]+)</BaseURL>""").find(mpdXml)?.groupValues?.get(1)?.trim()
            return if (!base.isNullOrBlank() && !base.startsWith("http", ignoreCase = true)) {
                "$base$initAttr"
            } else {
                initAttr
            }
        }
        val sourceUrl = Regex("""<Initialization[^>]+sourceURL="([^"]+)"""").find(mpdXml)?.groupValues?.get(1)
        if (!sourceUrl.isNullOrBlank()) return sourceUrl
        return Regex("""<BaseURL>([^<]+)</BaseURL>""").find(mpdXml)?.groupValues?.get(1)?.trim()
    }

    private fun resolveRelativeUrl(baseUrl: String, ref: String): String? = runCatching {
        URI(baseUrl).resolve(ref).toString()
    }.getOrNull()

    private fun extractSignedExpiryMs(rawUrl: String): Long? = runCatching {
        val uri = URI(rawUrl)
        val query = uri.rawQuery ?: return null
        val params = query.split('&').mapNotNull { part ->
            val idx = part.indexOf('=')
            if (idx <= 0) null
            else URLDecoder.decode(part.substring(0, idx), "UTF-8").lowercase(Locale.US) to
                URLDecoder.decode(part.substring(idx + 1), "UTF-8")
        }.toMap()

        // AWS SigV4: X-Amz-Date + X-Amz-Expires
        val amzDate = params["x-amz-date"]
        val amzExpires = params["x-amz-expires"]?.toLongOrNull()
        if (amzDate != null && amzExpires != null) {
            val instant = Instant.from(
                DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'").withZone(ZoneOffset.UTC).parse(amzDate)
            )
            return instant.toEpochMilli() + (amzExpires * 1000L)
        }

        val epochCandidate = listOf("expires", "expire", "exp", "e")
            .firstNotNullOfOrNull { key -> params[key]?.toLongOrNull() }
            ?: return null

        // Epoch seconds vs millis
        if (epochCandidate in 1_000_000_000L..99_999_999_999L) epochCandidate * 1000L
        else if (epochCandidate > 1_000_000_000_000L) epochCandidate
        else null
    }.getOrNull()

    private fun extractMagnetInfoHash(url: String?): String? {
        if (url.isNullOrBlank()) return null
        val match = Regex("""xt=urn:btih:([a-zA-Z0-9]{32,40})""", RegexOption.IGNORE_CASE).find(url)
        return match?.groupValues?.get(1)
    }

    private fun extractMagnetTrackers(magnetUrl: String): List<String> =
        Regex("""(?:^|[?&])tr=([^&]+)""", RegexOption.IGNORE_CASE)
            .findAll(magnetUrl)
            .mapNotNull { runCatching { URLDecoder.decode(it.groupValues[1], "UTF-8") }.getOrNull() }
            .toList()

    private fun decodeInfoHash20Bytes(raw: String?): ByteArray? {
        val clean = raw?.trim() ?: return null
        if (clean.length == 40 && clean.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' }) {
            return ByteArray(20) { i ->
                clean.substring(i * 2, i * 2 + 2).toInt(16).toByte()
            }
        }
        if (clean.length == 32) {
            return decodeBase32(clean.uppercase(Locale.US))
        }
        return null
    }

    private fun decodeBase32(input: String): ByteArray? {
        val alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"
        val out = ByteArrayOutputStream()
        var buffer = 0
        var bitsLeft = 0
        for (c in input) {
            if (c == '=') break
            val v = alphabet.indexOf(c)
            if (v < 0) return null
            buffer = (buffer shl 5) or v
            bitsLeft += 5
            if (bitsLeft >= 8) {
                bitsLeft -= 8
                out.write((buffer shr bitsLeft) and 0xFF)
            }
        }
        val bytes = out.toByteArray()
        return if (bytes.size == 20) bytes else null
    }

    private fun cacheKey(stream: StreamSource): String? {
        val url = stream.url?.trim()?.takeIf { it.isNotBlank() }
        if (url != null) return "url:$url"
        val hash = stream.infoHash?.trim()?.lowercase(Locale.US)?.takeIf { it.isNotBlank() }
        if (hash != null) return "hash:$hash"
        return null
    }
}
