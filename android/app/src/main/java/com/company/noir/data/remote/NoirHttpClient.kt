package com.company.noir.data.remote

import com.company.noir.core.UrlValidator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

class NoirHttpClient(
    val okHttp: OkHttpClient = defaultClient()
) {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun getString(
        url: String,
        headers: Map<String, String> = emptyMap(),
        allowLan: Boolean = false
    ): String = withContext(Dispatchers.IO) {
        val validation = UrlValidator.validateHttpUrl(url, allowLan = allowLan)
        if (!validation.isValid) {
            throw IOException(validation.reason ?: "Blocked URL")
        }
        val request = Request.Builder()
            .url(validation.normalizedUrl!!)
            .header("User-Agent", "NOIR-Android/1.0")
            .apply {
                headers.forEach { (k, v) -> header(k, v) }
            }
            .get()
            .build()

        okHttp.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("HTTP ${response.code}: ${response.message}")
            }
            response.body?.string().orEmpty()
        }
    }

    suspend fun postJson(
        url: String,
        jsonBody: String,
        headers: Map<String, String> = emptyMap(),
        allowLan: Boolean = false
    ): String = withContext(Dispatchers.IO) {
        val validation = UrlValidator.validateHttpUrl(url, allowLan = allowLan)
        if (!validation.isValid) {
            throw IOException(validation.reason ?: "Blocked URL")
        }
        val request = Request.Builder()
            .url(validation.normalizedUrl!!)
            .header("User-Agent", "NOIR-Android/1.0")
            .header("Content-Type", "application/json")
            .apply {
                headers.forEach { (k, v) -> header(k, v) }
            }
            .post(jsonBody.toRequestBody(jsonMediaType))
            .build()

        okHttp.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("HTTP ${response.code}: ${response.message}")
            }
            response.body?.string().orEmpty()
        }
    }

    suspend fun probeStreamHealth(
        url: String,
        headers: Map<String, String> = emptyMap(),
        allowLan: Boolean = false
    ): Pair<String, Long> = withContext(Dispatchers.IO) {
        val validation = UrlValidator.validateHttpUrl(url, allowLan = allowLan)
        if (!validation.isValid) return@withContext ("dead" to 0L)
        val start = System.currentTimeMillis()
        try {
            val request = Request.Builder()
                .url(validation.normalizedUrl!!)
                .header("User-Agent", "NOIR-Android/1.0")
                .header("Range", "bytes=0-1")
                .apply {
                    headers.forEach { (k, v) -> header(k, v) }
                }
                .get()
                .build()
            okHttp.newCall(request).execute().use { response ->
                val elapsed = (System.currentTimeMillis() - start).coerceAtLeast(1L)
                if (response.isSuccessful || response.code == 206) {
                    "ok" to elapsed
                } else {
                    "dead" to elapsed
                }
            }
        } catch (_: Exception) {
            "dead" to (System.currentTimeMillis() - start)
        }
    }

    data class HttpTextResult(
        val statusCode: Int,
        val body: String,
        val finalUrl: String,
        val contentType: String?,
        val headers: Map<String, String> = emptyMap(),
        val retryAfterSeconds: Long? = null,
        val errorMessage: String? = null
    )

    data class HttpProbeResponse(
        val statusCode: Int,
        val finalUrl: String,
        val contentType: String?,
        val contentLength: Long?,
        val contentRangeTotalLength: Long?,
        val headers: Map<String, String> = emptyMap(),
        val bodyPrefixBytes: ByteArray = ByteArray(0),
        val latencyMs: Long = 0L,
        val ttfbMs: Long = 0L,
        val redirectCount: Int = 0,
        val errorMessage: String? = null
    ) {
        val bodyPrefixText: String
            get() = bodyPrefixBytes.decodeToString()
    }

    suspend fun getStringWithStatus(
        url: String,
        headers: Map<String, String> = emptyMap(),
        allowLan: Boolean = false,
        timeoutMs: Long = 15_000L
    ): HttpTextResult = withContext(Dispatchers.IO) {
        val validation = UrlValidator.validateHttpUrl(url, allowLan = allowLan)
        if (!validation.isValid || validation.normalizedUrl == null) {
            return@withContext HttpTextResult(
                statusCode = 0,
                body = "",
                finalUrl = url,
                contentType = null,
                errorMessage = validation.reason ?: "Blocked URL"
            )
        }
        val client = okHttp.newBuilder()
            .connectTimeout(timeoutMs, TimeUnit.MILLISECONDS)
            .readTimeout(timeoutMs, TimeUnit.MILLISECONDS)
            .build()
        val request = Request.Builder()
            .url(validation.normalizedUrl)
            .apply {
                if (headers.keys.none { it.equals("User-Agent", ignoreCase = true) }) {
                    header("User-Agent", "NOIR-Android/1.0")
                }
                headers.forEach { (k, v) -> header(k, v) }
            }
            .get()
            .build()
        try {
            client.newCall(request).execute().use { response ->
                val respHeaders = response.headers.toMultimap()
                    .mapValues { (_, values) -> values.joinToString("; ") }
                val retryAfter = response.header("Retry-After")?.trim()?.toLongOrNull()
                HttpTextResult(
                    statusCode = response.code,
                    body = response.body?.string().orEmpty(),
                    finalUrl = response.request.url.toString(),
                    contentType = response.header("Content-Type"),
                    headers = respHeaders,
                    retryAfterSeconds = retryAfter,
                    errorMessage = if (response.isSuccessful) null else "HTTP ${response.code}: ${response.message}"
                )
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            HttpTextResult(
                statusCode = 0,
                body = "",
                finalUrl = url,
                contentType = null,
                errorMessage = e.message ?: "Network error"
            )
        }
    }

    suspend fun probeHttp(
        url: String,
        method: String = "GET",
        headers: Map<String, String> = emptyMap(),
        rangeHeader: String? = null,
        maxBytes: Int = 65_536,
        connectTimeoutMs: Long = 6_000L,
        readTimeoutMs: Long = 8_000L,
        allowLan: Boolean = false
    ): HttpProbeResponse = withContext(Dispatchers.IO) {
        val client = okHttp.newBuilder()
            .connectTimeout(connectTimeoutMs, TimeUnit.MILLISECONDS)
            .readTimeout(readTimeoutMs, TimeUnit.MILLISECONDS)
            .followRedirects(false)
            .followSslRedirects(false)
            .build()

        val cookieMap = linkedMapOf<String, String>()
        headers.entries.firstOrNull { it.key.equals("Cookie", ignoreCase = true) }?.value
            ?.split(';')
            ?.forEach { pair ->
                val idx = pair.indexOf('=')
                if (idx > 0) {
                    cookieMap[pair.substring(0, idx).trim()] = pair.substring(idx + 1).trim()
                }
            }

        var currentUrl = url
        var redirects = 0
        var lastReferer: String? = headers.entries
            .firstOrNull { it.key.equals("Referer", ignoreCase = true) }
            ?.value
        val startNs = System.nanoTime()

        try {
            while (redirects <= 5) {
                val validation = UrlValidator.validateHttpUrl(currentUrl, allowLan = allowLan)
                if (!validation.isValid || validation.normalizedUrl == null) {
                    return@withContext HttpProbeResponse(
                        statusCode = 0,
                        finalUrl = currentUrl,
                        contentType = null,
                        contentLength = null,
                        contentRangeTotalLength = null,
                        latencyMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L),
                        redirectCount = redirects,
                        errorMessage = validation.reason ?: "Blocked URL"
                    )
                }

                val normalizedUrl = validation.normalizedUrl
                val requestBuilder = Request.Builder().url(normalizedUrl)
                if (headers.keys.none { it.equals("User-Agent", ignoreCase = true) }) {
                    requestBuilder.header("User-Agent", "NOIR-Android/1.0")
                }
                headers.forEach { (k, v) ->
                    if (!k.equals("Cookie", ignoreCase = true) && !k.equals("Referer", ignoreCase = true)) {
                        requestBuilder.header(k, v)
                    }
                }
                if (!lastReferer.isNullOrBlank()) {
                    requestBuilder.header("Referer", lastReferer)
                }
                if (cookieMap.isNotEmpty()) {
                    requestBuilder.header(
                        "Cookie",
                        cookieMap.entries.joinToString("; ") { "${it.key}=${it.value}" }
                    )
                }

                val isHead = method.equals("HEAD", ignoreCase = true)
                if (isHead) {
                    requestBuilder.head()
                } else {
                    if (!rangeHeader.isNullOrBlank() && headers.keys.none { it.equals("Range", ignoreCase = true) }) {
                        requestBuilder.header("Range", rangeHeader)
                    }
                    requestBuilder.get()
                }

                val hopStartNs = System.nanoTime()
                var nextRedirectUrl: String? = null
                client.newCall(requestBuilder.build()).execute().use { response ->
                    val headerArrivalNs = System.nanoTime()
                    response.headers("Set-Cookie").forEach { setCookie ->
                        val kv = setCookie.substringBefore(';').trim()
                        val idx = kv.indexOf('=')
                        if (idx > 0) {
                            cookieMap[kv.substring(0, idx).trim()] = kv.substring(idx + 1).trim()
                        }
                    }

                    val code = response.code
                    if (code in setOf(301, 302, 303, 307, 308) && redirects < 5) {
                        val location = response.header("Location")?.trim()
                        val resolved = if (!location.isNullOrBlank()) {
                            response.request.url.resolve(location)?.toString()
                        } else {
                            null
                        }
                        if (!resolved.isNullOrBlank()) {
                            if (lastReferer.isNullOrBlank()) {
                                lastReferer = normalizedUrl
                            }
                            nextRedirectUrl = resolved
                        }
                    }

                    if (nextRedirectUrl == null) {
                        val respHeaders = linkedMapOf<String, String>()
                        for (i in 0 until response.headers.size) {
                            val name = response.headers.name(i).lowercase()
                            val value = response.headers.value(i)
                            respHeaders[name] = value
                        }

                        var firstByteNs = headerArrivalNs
                        val bodyBytes = if (!isHead && maxBytes > 0) {
                            val stream = response.body?.byteStream()
                            if (stream != null) {
                                val out = java.io.ByteArrayOutputStream()
                                val buf = ByteArray(8192)
                                var remaining = maxBytes
                                var readFirst = false
                                while (remaining > 0) {
                                    val n = stream.read(buf, 0, minOf(buf.size, remaining))
                                    if (n <= 0) break
                                    if (!readFirst) {
                                        firstByteNs = System.nanoTime()
                                        readFirst = true
                                    }
                                    out.write(buf, 0, n)
                                    remaining -= n
                                }
                                out.toByteArray()
                            } else {
                                ByteArray(0)
                            }
                        } else {
                            ByteArray(0)
                        }

                        val endNs = System.nanoTime()
                        val ttfbMs = ((firstByteNs - hopStartNs) / 1_000_000L).coerceAtLeast(1L)
                        val latencyMs = ((endNs - startNs) / 1_000_000L).coerceAtLeast(ttfbMs)
                        val contentLength = respHeaders["content-length"]?.toLongOrNull()?.takeIf { it >= 0L }
                        val contentRangeTotal = respHeaders["content-range"]
                            ?.substringAfterLast('/', "")
                            ?.trim()
                            ?.toLongOrNull()

                        return@withContext HttpProbeResponse(
                            statusCode = code,
                            finalUrl = response.request.url.toString(),
                            contentType = respHeaders["content-type"],
                            contentLength = contentLength,
                            contentRangeTotalLength = contentRangeTotal,
                            headers = respHeaders,
                            bodyPrefixBytes = bodyBytes,
                            latencyMs = latencyMs,
                            ttfbMs = ttfbMs,
                            redirectCount = redirects,
                            errorMessage = if (code in 200..399) null else "HTTP $code: ${response.message}"
                        )
                    }
                }
                if (nextRedirectUrl != null) {
                    currentUrl = nextRedirectUrl!!
                    redirects += 1
                    continue
                }
            }
            return@withContext HttpProbeResponse(
                statusCode = 0,
                finalUrl = currentUrl,
                contentType = null,
                contentLength = null,
                contentRangeTotalLength = null,
                latencyMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L),
                ttfbMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L),
                redirectCount = redirects,
                errorMessage = "Too many redirects"
            )
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            val latencyMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
            return@withContext HttpProbeResponse(
                statusCode = 0,
                finalUrl = currentUrl,
                contentType = null,
                contentLength = null,
                contentRangeTotalLength = null,
                latencyMs = latencyMs,
                ttfbMs = latencyMs,
                redirectCount = redirects,
                errorMessage = e.message ?: "Connection failed"
            )
        }
    }

    companion object {
        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(18, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }
}
