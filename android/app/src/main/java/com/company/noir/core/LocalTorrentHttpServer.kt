package com.company.noir.core

import android.util.Log
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.IOException
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.net.URLEncoder
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

interface TorrentByteStreamSource {
    val fileSize: Long
    val fileName: String
    val mimeType: String
    fun isSessionActive(): Boolean
    fun onRangeRequested(offset: Long, length: Long)

    /**
     * Reads up to [length] verified bytes at [offset] into [buffer].
     * Blocks until data at [offset] is downloaded and verified on disk, or returns -1 if
     * the session stops, errors, or [isAborted] returns true. Never returns empty/zero
     * placeholders for unverified pieces.
     */
    fun readVerifiedAt(offset: Long, buffer: ByteArray, length: Int, isAborted: () -> Boolean): Int
}

class LocalTorrentHttpServer {

    companion object {
        private const val TAG = "NOIR_STREAM_SERVER"
    }

    @Volatile
    private var serverSocket: ServerSocket? = null

    @Volatile
    private var acceptThread: Thread? = null

    @Volatile
    private var executor: ExecutorService? = null

    @Volatile
    private var activeSource: TorrentByteStreamSource? = null

    @Volatile
    private var activeToken: String = UUID.randomUUID().toString()

    private val running = AtomicBoolean(false)
    private val activeConnections = AtomicInteger(0)

    val port: Int
        get() = serverSocket?.localPort ?: -1

    @Synchronized
    fun ensureStarted(): Int {
        val current = serverSocket
        if (running.get() && current != null && !current.isClosed) {
            return current.localPort
        }

        val loopback = InetAddress.getByName("127.0.0.1")
        val socket = ServerSocket(0, 32, loopback).apply {
            reuseAddress = true
        }
        serverSocket = socket
        executor = Executors.newCachedThreadPool()
        running.set(true)

        val thread = Thread({
            Log.i(TAG, "Loopback HTTP streaming server started on 127.0.0.1:${socket.localPort}")
            while (running.get() && !socket.isClosed) {
                try {
                    val client = socket.accept()
                    executor?.execute { handleClient(client) }
                } catch (_: SocketException) {
                    if (!running.get()) break
                } catch (e: IOException) {
                    if (running.get()) {
                        Log.w(TAG, "Accept error: ${e.message}")
                    }
                }
            }
            Log.i(TAG, "Loopback HTTP streaming server accept loop stopped")
        }, "noir-torrent-http-server").apply {
            isDaemon = true
            start()
        }
        acceptThread = thread
        return socket.localPort
    }

    fun bindSource(source: TorrentByteStreamSource): String {
        val boundPort = ensureStarted()
        val token = UUID.randomUUID().toString()
        activeToken = token
        activeSource = source
        val safeName = URLEncoder.encode(source.fileName.ifBlank { "video.mkv" }, "UTF-8")
            .replace("+", "%20")
        val url = "http://127.0.0.1:$boundPort/stream/$token/$safeName"
        Log.i(TAG, "Bound loopback source ${source.fileName} (${source.fileSize} bytes, ${source.mimeType}) -> port=$boundPort")
        return url
    }

    fun clearSource() {
        activeSource = null
    }

    @Synchronized
    fun stop() {
        running.set(false)
        activeSource = null
        runCatching { serverSocket?.close() }
        serverSocket = null
        runCatching { executor?.shutdownNow() }
        executor = null
        acceptThread = null
    }

    private fun handleClient(socket: Socket) {
        val connId = activeConnections.incrementAndGet()
        val closed = AtomicBoolean(false)
        try {
            socket.tcpNoDelay = true
            socket.soTimeout = 30_000

            val input = BufferedInputStream(socket.getInputStream(), 8192)
            val output = BufferedOutputStream(socket.getOutputStream(), 65_536)

            val requestLines = readHttpHeaderLines(input) ?: return
            val requestLine = requestLines.firstOrNull() ?: return
            val parts = requestLine.split(' ')
            if (parts.size < 2) {
                writeSimpleResponse(output, "400 Bad Request", "Bad request")
                return
            }

            val method = parts[0].uppercase(Locale.US)
            val rawPath = parts[1].substringBefore('?')
            val headers = parseHeaders(requestLines.drop(1))

            val source = activeSource
            val expectedPrefix = "/stream/$activeToken/"
            if (source == null || !source.isSessionActive() || !rawPath.startsWith(expectedPrefix)) {
                Log.w(TAG, "[$connId] Rejecting request method=$method pathMatched=${rawPath.startsWith(expectedPrefix)}")
                writeSimpleResponse(output, "404 Not Found", "No active stream")
                return
            }

            if (method != "GET" && method != "HEAD") {
                writeSimpleResponse(output, "405 Method Not Allowed", "Method not allowed")
                return
            }

            val totalSize = source.fileSize
            if (totalSize <= 0L) {
                writeSimpleResponse(output, "503 Service Unavailable", "Stream metadata unavailable")
                return
            }

            val rangeHeader = headers["range"]
            val parsedRange = if (rangeHeader != null) parseByteRange(rangeHeader, totalSize) else 0L to (totalSize - 1L)
            if (parsedRange == null) {
                Log.w(TAG, "[$connId] Invalid range request: $rangeHeader for size=$totalSize")
                writeRangeNotSatisfiable(output, totalSize)
                return
            }

            val (start, end) = parsedRange
            val contentLength = (end - start) + 1L
            val isPartial = rangeHeader != null

            val statusLine = if (isPartial) "206 Partial Content" else "200 OK"
            val headerBlock = buildString {
                append("HTTP/1.1 ").append(statusLine).append("\r\n")
                append("Content-Type: ").append(source.mimeType).append("\r\n")
                append("Accept-Ranges: bytes\r\n")
                append("Content-Length: ").append(contentLength).append("\r\n")
                if (isPartial) {
                    append("Content-Range: bytes ").append(start).append('-').append(end).append('/').append(totalSize).append("\r\n")
                }
                append("Cache-Control: no-store\r\n")
                append("Connection: close\r\n")
                append("\r\n")
            }
            output.write(headerBlock.toByteArray(Charsets.US_ASCII))
            output.flush()

            Log.d(TAG, "[$connId] $method $statusLine range=$start-$end/$totalSize")

            if (method == "HEAD") {
                return
            }

            source.onRangeRequested(start, minOf(contentLength, 4L * 1024L * 1024L))

            val buffer = ByteArray(65_536)
            var currentOffset = start
            var remaining = contentLength

            while (remaining > 0L && source.isSessionActive() && !closed.get()) {
                val want = minOf(remaining, buffer.size.toLong()).toInt()
                val read = source.readVerifiedAt(
                    offset = currentOffset,
                    buffer = buffer,
                    length = want,
                    isAborted = { closed.get() || socket.isClosed || !running.get() || activeSource !== source }
                )
                if (read <= 0) {
                    Log.d(TAG, "[$connId] Stream read ended at offset=$currentOffset (read=$read)")
                    break
                }
                output.write(buffer, 0, read)
                currentOffset += read.toLong()
                remaining -= read.toLong()
                if (remaining <= 0L) {
                    output.flush()
                }
            }
            output.flush()
        } catch (e: SocketException) {
            Log.d(TAG, "[$connId] Client disconnected during seek/close: ${e.message}")
        } catch (e: IOException) {
            Log.w(TAG, "[$connId] Streaming I/O error: ${e.message}")
        } catch (e: Throwable) {
            Log.e(TAG, "[$connId] Unexpected streaming server error", e)
        } finally {
            closed.set(true)
            activeConnections.decrementAndGet()
            runCatching { socket.close() }
        }
    }

    private fun readHttpHeaderLines(input: BufferedInputStream): List<String>? {
        val lines = mutableListOf<String>()
        val sb = StringBuilder()
        var totalChars = 0
        while (totalChars < 16_384) {
            val b = input.read()
            if (b == -1) break
            totalChars++
            if (b == '\n'.code) {
                val line = sb.toString().trimEnd('\r')
                sb.setLength(0)
                if (line.isEmpty()) {
                    return if (lines.isEmpty()) null else lines
                }
                lines.add(line)
            } else {
                sb.append(b.toChar())
            }
        }
        return if (lines.isEmpty()) null else lines
    }

    private fun parseHeaders(lines: List<String>): Map<String, String> = buildMap {
        for (line in lines) {
            val idx = line.indexOf(':')
            if (idx > 0) {
                put(line.substring(0, idx).trim().lowercase(Locale.US), line.substring(idx + 1).trim())
            }
        }
    }

    private fun parseByteRange(rangeHeader: String, totalSize: Long): Pair<Long, Long>? {
        if (!rangeHeader.startsWith("bytes=", ignoreCase = true)) return null
        val spec = rangeHeader.substring(6).substringBefore(',').trim()
        val dash = spec.indexOf('-')
        if (dash < 0) return null
        val startStr = spec.substring(0, dash).trim()
        val endStr = spec.substring(dash + 1).trim()

        return if (startStr.isEmpty()) {
            // Suffix range: bytes=-500
            val suffix = endStr.toLongOrNull() ?: return null
            if (suffix <= 0L) return null
            val start = (totalSize - suffix).coerceAtLeast(0L)
            start to (totalSize - 1L)
        } else {
            val start = startStr.toLongOrNull() ?: return null
            val end = if (endStr.isEmpty()) totalSize - 1L else (endStr.toLongOrNull() ?: return null)
            if (start < 0L || start >= totalSize || end < start) return null
            start to minOf(end, totalSize - 1L)
        }
    }

    private fun writeSimpleResponse(output: OutputStream, status: String, body: String) {
        val bytes = body.toByteArray(Charsets.UTF_8)
        val hdr = "HTTP/1.1 $status\r\nContent-Type: text/plain\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n"
        output.write(hdr.toByteArray(Charsets.US_ASCII))
        output.write(bytes)
        output.flush()
    }

    private fun writeRangeNotSatisfiable(output: OutputStream, totalSize: Long) {
        val hdr = "HTTP/1.1 416 Range Not Satisfiable\r\nContent-Range: bytes */$totalSize\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
        output.write(hdr.toByteArray(Charsets.US_ASCII))
        output.flush()
    }
}
