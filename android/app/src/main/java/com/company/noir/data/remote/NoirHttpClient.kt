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
