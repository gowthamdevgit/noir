package com.company.noir.core

import android.content.Context
import android.os.Build
import android.os.StatFs
import android.util.Log
import com.company.noir.data.model.StreamSource
import com.company.noir.data.remote.NoirHttpClient
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.RandomAccessFile
import java.net.URLEncoder
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.nio.file.StandardOpenOption
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.libtorrent4j.AddTorrentParams
import org.libtorrent4j.AlertListener
import org.libtorrent4j.AnnounceEntry
import org.libtorrent4j.LibTorrent
import org.libtorrent4j.Priority
import org.libtorrent4j.SessionManager
import org.libtorrent4j.SessionParams
import org.libtorrent4j.SettingsPack
import org.libtorrent4j.Sha1Hash
import org.libtorrent4j.TorrentFlags
import org.libtorrent4j.TorrentHandle
import org.libtorrent4j.TorrentInfo
import org.libtorrent4j.alerts.AddTorrentAlert
import org.libtorrent4j.alerts.Alert
import org.libtorrent4j.alerts.AlertType
import org.libtorrent4j.alerts.MetadataFailedAlert
import org.libtorrent4j.alerts.MetadataReceivedAlert
import org.libtorrent4j.alerts.PieceFinishedAlert
import org.libtorrent4j.alerts.TorrentErrorAlert

enum class TorrentPhase {
    IDLE,
    INITIALIZING,
    CONNECTING_PEERS,
    FETCHING_METADATA,
    SELECTING_FILE,
    PREPARING_VIDEO,
    DOWNLOADING_BUFFER,
    READY_TO_PLAY,
    STREAMING,
    ERROR
}

enum class TorrentErrorKind {
    ENGINE_INIT_FAILED,
    NO_PEERS,
    METADATA_FAILED,
    NO_PLAYABLE_VIDEO,
    INSUFFICIENT_STORAGE,
    LOCAL_SERVER_FAILED,
    NETWORK_INTERRUPTED,
    SOURCE_TIMED_OUT
}

data class TorrentPlaybackState(
    val streamId: String = "",
    val phase: TorrentPhase = TorrentPhase.IDLE,
    val statusMessage: String = "",
    val connectedPeers: Int = 0,
    val availableSeeds: Int = 0,
    val downloadSpeedBytesPerSec: Long = 0L,
    val downloadSpeedMbPerSec: Double = 0.0,
    val bufferedBytes: Long = 0L,
    val targetInitialBufferBytes: Long = 0L,
    val bufferProgressPercent: Int = 0,
    val estimatedStartupSeconds: Int? = null,
    val selectedFile: TorrentVideoCandidate? = null,
    val availableVideoFiles: List<TorrentVideoCandidate> = emptyList(),
    val localStreamUrl: String? = null,
    val errorKind: TorrentErrorKind? = null,
    val errorMessage: String? = null
)

class TorrentStreamEngine(
    context: Context,
    private val http: NoirHttpClient
) {
    companion object {
        private const val TAG_TORRENT = "NOIR_TORRENT"
        private const val TAG_METADATA = "NOIR_METADATA"
        private const val TAG_PEERS = "NOIR_PEERS"
        private const val TAG_BUFFER = "NOIR_BUFFER"
        private const val TAG_ERROR = "NOIR_PLAYBACK_ERROR"

        private const val MIN_REQUIRED_FREE_BYTES = 180L * 1024L * 1024L
        private const val METADATA_TIMEOUT_MS = 40_000L
        private const val STARTUP_BUFFER_TIMEOUT_MS = 65_000L

        private val FALLBACK_PUBLIC_TRACKERS = listOf(
            "udp://tracker.opentrackr.org:1337/announce",
            "udp://open.stealth.si:80/announce",
            "udp://tracker.torrent.eu.org:451/announce",
            "udp://exodus.desync.com:6969/announce",
            "udp://tracker.moeking.me:6969/announce"
        )
    }

    private val appContext = context.applicationContext
    private val rootDir = File(appContext.cacheDir, "noir_torrents").apply { mkdirs() }
    private val engineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val httpServer = LocalTorrentHttpServer()
    private var sessionManager: SessionManager? = null
    private val sessionLock = Any()

    private val pieceLock = ReentrantLock()
    private val pieceCondition = pieceLock.newCondition()

    @Volatile
    private var activeJob: Job? = null

    @Volatile
    private var activeHandle: TorrentHandle? = null

    @Volatile
    private var activeInfoHashHex: String? = null

    @Volatile
    private var activeSaveDir: File? = null

    @Volatile
    private var activeSelectedCandidate: TorrentVideoCandidate? = null

    @Volatile
    private var activeStreamSession: Boolean = false

    @Volatile
    private var lastRequestedByteOffset: Long = 0L

    private val _state = MutableStateFlow(TorrentPlaybackState())
    val state: StateFlow<TorrentPlaybackState> = _state.asStateFlow()

    private val alertListener = object : AlertListener {
        override fun types(): IntArray = intArrayOf(
            AlertType.ADD_TORRENT.swig(),
            AlertType.METADATA_RECEIVED.swig(),
            AlertType.METADATA_FAILED.swig(),
            AlertType.PIECE_FINISHED.swig(),
            AlertType.TORRENT_ERROR.swig()
        )

        override fun alert(alert: Alert<*>) {
            when (alert) {
                is AddTorrentAlert -> {
                    val err = alert.error()
                    if (err != null && err.isError) {
                        Log.e(TAG_ERROR, "AddTorrentAlert failed: ${err.message}")
                    } else {
                        val handle = alert.handle()
                        Log.i(TAG_TORRENT, "Torrent added cleanly to session: valid=${handle?.isValid}")
                        pieceLock.withLock {
                            if (activeHandle == null && handle != null && handle.isValid) {
                                activeHandle = handle
                            }
                            pieceCondition.signalAll()
                        }
                    }
                }
                is MetadataReceivedAlert -> {
                    val ti = alert.handle()?.torrentFile()
                    Log.i(TAG_METADATA, "MetadataReceivedAlert fired: files=${ti?.numFiles()}, pieceLen=${ti?.pieceLength()}")
                    pieceLock.withLock { pieceCondition.signalAll() }
                }
                is MetadataFailedAlert -> {
                    Log.w(TAG_METADATA, "MetadataFailedAlert received")
                }
                is PieceFinishedAlert -> {
                    pieceLock.withLock { pieceCondition.signalAll() }
                }
                is TorrentErrorAlert -> {
                    val msg = alert.error()?.message ?: "Torrent engine error"
                    Log.e(TAG_ERROR, "TorrentErrorAlert: $msg")
                    pieceLock.withLock { pieceCondition.signalAll() }
                }
            }
        }
    }

    fun startTorrentStream(
        stream: StreamSource,
        season: Int? = null,
        episode: Int? = null,
        allowLan: Boolean = false
    ) {
        activeJob?.cancel()
        stopInternal(removeHandle = true)

        activeJob = engineScope.launch {
            runStreamingPipeline(
                stream = stream,
                season = season,
                episode = episode,
                allowLan = allowLan
            )
        }
    }

    fun selectManualFile(fileIndex: Int) {
        val current = _state.value
        val candidate = current.availableVideoFiles.firstOrNull { it.fileIndex == fileIndex } ?: return
        val handle = activeHandle ?: return
        val ti = handle.torrentFile() ?: return
        val saveDir = activeSaveDir ?: return

        Log.i(TAG_TORRENT, "User manually selected torrent file index=${candidate.fileIndex} name=${candidate.fileName}")
        engineScope.launch {
            activeSelectedCandidate = candidate
            _state.value = _state.value.copy(
                phase = TorrentPhase.PREPARING_VIDEO,
                statusMessage = "Preparing ${candidate.fileName}...",
                selectedFile = candidate,
                localStreamUrl = null
            )
            beginBufferingAndServe(
                handle = handle,
                ti = ti,
                saveDir = saveDir,
                candidate = candidate
            )
        }
    }

    fun markExoPlayerStarted() {
        val curr = _state.value
        if (curr.phase == TorrentPhase.READY_TO_PLAY) {
            _state.value = curr.copy(
                phase = TorrentPhase.STREAMING,
                statusMessage = "Streaming active"
            )
        }
    }

    fun stopActiveStream() {
        activeJob?.cancel()
        activeJob = null
        stopInternal(removeHandle = true)
        _state.value = TorrentPlaybackState()
    }

    private fun stopInternal(removeHandle: Boolean) {
        activeStreamSession = false
        httpServer.clearSource()
        pieceLock.withLock { pieceCondition.signalAll() }
        val handle = activeHandle
        activeHandle = null
        activeSelectedCandidate = null
        if (removeHandle && handle != null) {
            runCatching {
                val mgr = sessionManager
                if (mgr != null && mgr.isRunning && handle.isValid) {
                    handle.pause()
                    mgr.remove(handle)
                }
            }.onFailure {
                Log.w(TAG_TORRENT, "Error removing torrent handle: ${it.message}")
            }
        }
    }

    private fun ensureSessionInitialized(): SessionManager {
        synchronized(sessionLock) {
            val existing = sessionManager
            if (existing != null && existing.isRunning) {
                return existing
            }
            Log.i(
                TAG_TORRENT,
                "Initializing libtorrent4j=${LibTorrent.version()} ABIs=${Build.SUPPORTED_ABIS.joinToString(",")}"
            )
            val pack = SettingsPack().apply {
                setEnableDht(true)
                setEnableLsd(true)
                connectionsLimit(200)
                activeDownloads(4)
                activeLimit(6)
                listenInterfaces("0.0.0.0:0")
                setDhtBootstrapNodes(
                    "router.bittorrent.com:6881,dht.transmissionbt.com:6881,router.utorrent.com:6881,dht.aelitis.com:6881"
                )
            }
            val mgr = SessionManager()
            mgr.addListener(alertListener)
            mgr.start(SessionParams(pack))
            if (!mgr.isRunning) {
                throw IllegalStateException("SessionManager failed to enter running state")
            }
            sessionManager = mgr
            Log.i(TAG_TORRENT, "SessionManager started cleanly, DHT=${mgr.isDhtRunning}")
            return mgr
        }
    }

    private suspend fun runStreamingPipeline(
        stream: StreamSource,
        season: Int?,
        episode: Int?,
        allowLan: Boolean
    ) {
        try {
            _state.value = TorrentPlaybackState(
                streamId = stream.id,
                phase = TorrentPhase.INITIALIZING,
                statusMessage = "Initializing torrent engine..."
            )

            val availableFree = getAvailableStorageBytes(rootDir)
            Log.i(TAG_TORRENT, "Storage check cacheDir=${rootDir.absolutePath} freeMB=${availableFree / (1024 * 1024)}")
            if (availableFree < MIN_REQUIRED_FREE_BYTES) {
                pruneOldTorrentCaches(keepFolder = null)
                val rechecked = getAvailableStorageBytes(rootDir)
                if (rechecked < MIN_REQUIRED_FREE_BYTES) {
                    emitError(
                        TorrentErrorKind.INSUFFICIENT_STORAGE,
                        "Insufficient device storage (${rechecked / (1024 * 1024)} MB free). Need at least 180 MB."
                    )
                    return
                }
            }

            val mgr = try {
                ensureSessionInitialized()
            } catch (e: UnsatisfiedLinkError) {
                Log.e(TAG_ERROR, "Native library load failure for ABIs=${Build.SUPPORTED_ABIS.joinToString()}", e)
                emitError(
                    TorrentErrorKind.ENGINE_INIT_FAILED,
                    "Torrent engine initialization failed (native ABI mismatch)."
                )
                return
            } catch (e: Throwable) {
                Log.e(TAG_ERROR, "SessionManager init error", e)
                emitError(
                    TorrentErrorKind.ENGINE_INIT_FAILED,
                    "Torrent engine initialization failed: ${e.message ?: "Unknown error"}"
                )
                return
            }

            // Determine .torrent URL vs magnet/infoHash
            val rawUrl = stream.url?.trim()
            val isDotTorrentUrl = rawUrl != null &&
                (rawUrl.startsWith("http://", true) || rawUrl.startsWith("https://", true)) &&
                !rawUrl.startsWith("magnet:", true)

            val saveDir: File
            var torrentInfo: TorrentInfo? = null
            var normalizedHexHash: String? = null
            var magnetToLoad: String? = null

            if (isDotTorrentUrl && rawUrl != null) {
                _state.value = _state.value.copy(
                    phase = TorrentPhase.FETCHING_METADATA,
                    statusMessage = "Downloading .torrent file..."
                )
                val downloaded = downloadTorrentFileBytes(rawUrl, stream.headers, allowLan)
                if (downloaded == null) {
                    emitError(
                        TorrentErrorKind.METADATA_FAILED,
                        "Failed to download .torrent file from provider."
                    )
                    return
                }
                torrentInfo = runCatching { TorrentInfo.bdecode(downloaded) }.getOrNull()
                if (torrentInfo == null || !torrentInfo.isValid) {
                    emitError(TorrentErrorKind.METADATA_FAILED, "Invalid or corrupted .torrent metadata.")
                    return
                }
                normalizedHexHash = torrentInfo.infoHash().toHex().lowercase(Locale.US)
                saveDir = File(rootDir, normalizedHexHash).apply { mkdirs() }
                pruneOldTorrentCaches(keepFolder = normalizedHexHash)
            } else {
                val extractedHash = extractNormalizedHexHash(stream.infoHash, rawUrl)
                if (extractedHash == null && (rawUrl == null || !rawUrl.startsWith("magnet:", true))) {
                    emitError(TorrentErrorKind.METADATA_FAILED, "Missing valid torrent infoHash or magnet link.")
                    return
                }
                normalizedHexHash = extractedHash
                val folderKey = extractedHash ?: "mag_${stream.id.hashCode()}"
                saveDir = File(rootDir, folderKey).apply { mkdirs() }
                pruneOldTorrentCaches(keepFolder = folderKey)
                magnetToLoad = buildEnrichedMagnetUri(rawUrl, extractedHash, stream)
            }

            activeInfoHashHex = normalizedHexHash
            activeSaveDir = saveDir

            // Storage check against exact .torrent size if already known
            if (torrentInfo != null) {
                val storageLeft = getAvailableStorageBytes(saveDir)
                val fileNeeds = TorrentFileSelector.pickBestVideo(
                    entries = extractEntries(torrentInfo),
                    preferredFileIndex = stream.fileIdx,
                    season = season,
                    episode = episode
                )?.sizeBytes ?: torrentInfo.totalSize()
                if (storageLeft < minOf(fileNeeds, 300L * 1024L * 1024L)) {
                    emitError(
                        TorrentErrorKind.INSUFFICIENT_STORAGE,
                        "Insufficient storage for video buffer (${storageLeft / (1024 * 1024)} MB free)."
                    )
                    return
                }
            }

            _state.value = _state.value.copy(
                phase = TorrentPhase.CONNECTING_PEERS,
                statusMessage = "Connecting to peers..."
            )

            val handle = if (torrentInfo != null) {
                val candidates = TorrentFileSelector.selectVideoCandidates(
                    entries = extractEntries(torrentInfo),
                    preferredFileIndex = stream.fileIdx,
                    season = season,
                    episode = episode
                )
                if (candidates.isEmpty()) {
                    emitError(TorrentErrorKind.NO_PLAYABLE_VIDEO, "No playable video found inside torrent.")
                    return
                }
                val selected = candidates.first()
                activeSelectedCandidate = selected
                val initialPrios = Array(torrentInfo.numFiles()) { idx ->
                    if (idx == selected.fileIndex) Priority.DEFAULT else Priority.IGNORE
                }
                Log.i(TAG_METADATA, ".torrent loaded: ${candidates.size} video files, selected=${selected.fileName}")
                mgr.download(torrentInfo, saveDir, null, initialPrios, null, TorrentFlags.SEQUENTIAL_DOWNLOAD)
                awaitHandle(mgr, normalizedHexHash)
            } else {
                Log.i(TAG_TORRENT, "Adding magnet hash=$normalizedHexHash trackers=${stream.trackers.size}")
                mgr.download(magnetToLoad!!, saveDir, TorrentFlags.SEQUENTIAL_DOWNLOAD)
                awaitHandle(mgr, normalizedHexHash)
            }

            if (handle == null || !handle.isValid) {
                emitError(TorrentErrorKind.ENGINE_INIT_FAILED, "Could not register torrent handle in session.")
                return
            }
            activeHandle = handle

            // Inject fallback trackers if needed & force immediate announce
            runCatching {
                val existingUrls = handle.trackers().map { it.url() }.toSet()
                val extraTrackers = (stream.trackers + FALLBACK_PUBLIC_TRACKERS).distinct()
                for (tr in extraTrackers) {
                    if (tr !in existingUrls) {
                        handle.addTracker(AnnounceEntry(tr))
                    }
                }
                handle.forceReannounce()
                handle.forceDHTAnnounce()
            }

            // Await metadata if magnet
            if (torrentInfo == null) {
                torrentInfo = awaitMetadata(handle)
                if (torrentInfo == null || !torrentInfo.isValid) {
                    val lastStatus = runCatching { handle.status() }.getOrNull()
                    val peers = lastStatus?.numPeers() ?: 0
                    val seeds = lastStatus?.numSeeds() ?: 0
                    Log.w(TAG_METADATA, "Metadata timeout: peers=$peers seeds=$seeds")
                    if (peers == 0 && seeds == 0) {
                        emitError(
                            TorrentErrorKind.NO_PEERS,
                            "No peers available to retrieve torrent metadata."
                        )
                    } else {
                        emitError(
                            TorrentErrorKind.METADATA_FAILED,
                            "Metadata retrieval timed out ($peers peers found)."
                        )
                    }
                    return
                }
            }

            val ti = torrentInfo
            val entries = extractEntries(ti)
            val videoCandidates = TorrentFileSelector.selectVideoCandidates(
                entries = entries,
                preferredFileIndex = stream.fileIdx,
                season = season,
                episode = episode
            )
            Log.i(
                TAG_METADATA,
                "Metadata resolved: totalFiles=${ti.numFiles()}, videoFiles=${videoCandidates.size}, pieceLength=${ti.pieceLength()}"
            )

            if (videoCandidates.isEmpty()) {
                emitError(TorrentErrorKind.NO_PLAYABLE_VIDEO, "No playable video file (MKV/MP4/WebM) found.")
                return
            }

            val bestCandidate = videoCandidates.first()
            activeSelectedCandidate = bestCandidate

            _state.value = _state.value.copy(
                phase = TorrentPhase.PREPARING_VIDEO,
                statusMessage = "Preparing video: ${bestCandidate.fileName}",
                selectedFile = bestCandidate,
                availableVideoFiles = videoCandidates
            )

            beginBufferingAndServe(
                handle = handle,
                ti = ti,
                saveDir = saveDir,
                candidate = bestCandidate
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            Log.e(TAG_ERROR, "Torrent pipeline failed", e)
            emitError(
                TorrentErrorKind.SOURCE_TIMED_OUT,
                e.message ?: "Torrent playback failed"
            )
        }
    }

    private suspend fun beginBufferingAndServe(
        handle: TorrentHandle,
        ti: TorrentInfo,
        saveDir: File,
        candidate: TorrentVideoCandidate
    ) = coroutineScope@{
        // Ignore every file except selected video
        val filePrios = Array(ti.numFiles()) { idx ->
            if (idx == candidate.fileIndex) Priority.DEFAULT else Priority.IGNORE
        }
        handle.prioritizeFiles(filePrios)
        handle.clearPieceDeadlines()

        val firstPiece = ti.mapFile(candidate.fileIndex, 0L, 1).piece()
        val lastByteOffset = (candidate.sizeBytes - 1L).coerceAtLeast(0L)
        val lastPiece = ti.mapFile(candidate.fileIndex, lastByteOffset, 1).piece()
        val totalFilePieces = (lastPiece - firstPiece + 1).coerceAtLeast(1)

        // Prioritize container head (~3MB or 3 pieces) + last 2 tail pieces (for MP4 trailing moov / MKV cues)
        val pieceLen = ti.pieceLength().coerceAtLeast(16_384)
        val headTargetBytes = minOf(
            candidate.sizeBytes,
            maxOf(1_572_864L, minOf(4L * 1024L * 1024L, pieceLen.toLong() * 3L))
        )
        val headPieceCount = ((headTargetBytes + pieceLen - 1) / pieceLen).toInt().coerceIn(1, totalFilePieces)
        val startupPieces = (firstPiece until (firstPiece + headPieceCount)).toList()
        val tailPieces = if (totalFilePieces > 2) listOf(lastPiece - 1, lastPiece) else listOf(lastPiece)

        for ((idx, p) in startupPieces.withIndex()) {
            if (!handle.havePiece(p)) {
                handle.piecePriority(p, Priority.TOP_PRIORITY)
                handle.setPieceDeadline(p, idx * 80)
            }
        }
        for ((idx, p) in tailPieces.withIndex()) {
            if (p !in startupPieces && !handle.havePiece(p)) {
                handle.piecePriority(p, Priority.SIX)
                handle.setPieceDeadline(p, 200 + idx * 100)
            }
        }

        val diskFile = resolveDiskFile(saveDir, ti, candidate.fileIndex)
        Log.i(
            TAG_BUFFER,
            "Selected file idx=${candidate.fileIndex} '${candidate.fileName}' (${candidate.sizeBytes}B) " +
                "pieces=[$firstPiece..$lastPiece] headPieces=${startupPieces.size} path=${diskFile.absolutePath}"
        )

        activeStreamSession = true
        lastRequestedByteOffset = 0L

        // Bind local HTTP 206 streaming source right away (URL passed to ExoPlayer once initial buffer is ready)
        val byteSource = createByteStreamSource(
            handle = handle,
            ti = ti,
            candidate = candidate,
            diskFile = diskFile,
            firstFilePiece = firstPiece,
            lastFilePiece = lastPiece
        )

        val localUrl = try {
            httpServer.bindSource(byteSource)
        } catch (e: Throwable) {
            Log.e(TAG_ERROR, "Local HTTP server bind failure", e)
            emitError(TorrentErrorKind.LOCAL_SERVER_FAILED, "Local streaming server failed to bind loopback port.")
            return@coroutineScope
        }

        // Wait until head startup buffer pieces (+ brief check for tail) are downloaded on disk
        val bufferStartMs = System.currentTimeMillis()
        var tailBonusWaitStartMs: Long? = null
        var emittedReady = false
        var noDataElapsedMs = 0L
        var lastLoopMs = System.currentTimeMillis()

        while (activeStreamSession && handle.isValid) {
            val now = System.currentTimeMillis()
            val dt = (now - lastLoopMs).coerceAtLeast(1L)
            lastLoopMs = now

            val st = handle.status()
            val err = st.errorCode()
            if (err != null && err.isError) {
                emitError(TorrentErrorKind.NETWORK_INTERRUPTED, "Torrent error: ${err.message}")
                return@coroutineScope
            }

            val peers = st.numPeers()
            val seeds = maxOf(st.numSeeds(), st.listSeeds())
            val dlRate = st.downloadPayloadRate().toLong().coerceAtLeast(0L)
            val dlMbPerSec = dlRate / (1024.0 * 1024.0)

            var headHave = 0
            for (p in startupPieces) {
                if (handle.havePiece(p)) headHave++
            }
            val bufferedHeadBytes = minOf(
                headTargetBytes,
                headHave.toLong() * pieceLen.toLong()
            )
            val tailReady = tailPieces.all { handle.havePiece(it) }
            val pct = ((headHave.toDouble() / startupPieces.size.toDouble()) * 100.0).toInt().coerceIn(0, 100)
            val remainingBytes = (headTargetBytes - bufferedHeadBytes).coerceAtLeast(0L)
            val etaSec = if (dlRate > 16_384L && remainingBytes > 0L) {
                ((remainingBytes / dlRate).toInt()).coerceAtLeast(1)
            } else null

            if (dlRate == 0L && headHave == 0) {
                noDataElapsedMs += dt
            } else {
                noDataElapsedMs = 0L
            }

            if (!emittedReady) {
                val headDone = headHave == startupPieces.size && diskFile.exists()
                if (headDone && tailBonusWaitStartMs == null) {
                    tailBonusWaitStartMs = now
                }
                val tailWaitExpired = tailBonusWaitStartMs != null && (now - tailBonusWaitStartMs) >= 3_500L
                val readyNow = headDone && (tailReady || tailWaitExpired)

                if (readyNow) {
                    emittedReady = true
                    Log.i(
                        TAG_BUFFER,
                        "Initial buffer READY! head=$headHave/${startupPieces.size}, tailReady=$tailReady, " +
                            "speed=${"%.2f".format(Locale.US, dlMbPerSec)}MB/s, peers=$peers, seeds=$seeds"
                    )
                    _state.value = _state.value.copy(
                        phase = TorrentPhase.READY_TO_PLAY,
                        statusMessage = "Starting playback...",
                        connectedPeers = peers,
                        availableSeeds = seeds,
                        downloadSpeedBytesPerSec = dlRate,
                        downloadSpeedMbPerSec = dlMbPerSec,
                        bufferedBytes = bufferedHeadBytes,
                        targetInitialBufferBytes = headTargetBytes,
                        bufferProgressPercent = 100,
                        estimatedStartupSeconds = 0,
                        localStreamUrl = localUrl
                    )
                } else {
                    if (now - bufferStartMs > STARTUP_BUFFER_TIMEOUT_MS && headHave == 0) {
                        val kind = if (peers == 0 && seeds == 0) TorrentErrorKind.NO_PEERS else TorrentErrorKind.SOURCE_TIMED_OUT
                        val msg = if (peers == 0) "No peers available for this torrent." else "Timed out downloading initial buffer ($peers peers)."
                        emitError(kind, msg)
                        return@coroutineScope
                    }
                    if (noDataElapsedMs > 30_000L && peers == 0) {
                        emitError(TorrentErrorKind.NO_PEERS, "No peers connected after tracker/DHT lookup.")
                        return@coroutineScope
                    }

                    val msg = when {
                        peers == 0 -> "Connecting to peers..."
                        headHave == 0 -> "Downloading initial buffer..."
                        headDone -> "Finalizing container metadata..."
                        else -> "Downloading initial buffer ($pct%)..."
                    }
                    _state.value = _state.value.copy(
                        phase = if (peers == 0 && headHave == 0) TorrentPhase.CONNECTING_PEERS else TorrentPhase.DOWNLOADING_BUFFER,
                        statusMessage = msg,
                        connectedPeers = peers,
                        availableSeeds = seeds,
                        downloadSpeedBytesPerSec = dlRate,
                        downloadSpeedMbPerSec = dlMbPerSec,
                        bufferedBytes = bufferedHeadBytes,
                        targetInitialBufferBytes = headTargetBytes,
                        bufferProgressPercent = pct,
                        estimatedStartupSeconds = etaSec
                    )
                }
            } else {
                // Continuous telemetry while ExoPlayer is actively streaming
                val rollingBuffered = estimateRollingContiguousBufferBytes(
                    handle = handle,
                    ti = ti,
                    candidate = candidate,
                    fromOffset = lastRequestedByteOffset,
                    pieceLen = pieceLen
                )
                prioritizeSlidingWindow(
                    handle = handle,
                    ti = ti,
                    fileIndex = candidate.fileIndex,
                    fromOffset = lastRequestedByteOffset,
                    lastFilePiece = lastPiece,
                    dlRateBytesPerSec = dlRate
                )
                _state.value = _state.value.copy(
                    connectedPeers = peers,
                    availableSeeds = seeds,
                    downloadSpeedBytesPerSec = dlRate,
                    downloadSpeedMbPerSec = dlMbPerSec,
                    bufferedBytes = rollingBuffered
                )
            }

            delay(400L)
        }
    }

    private fun createByteStreamSource(
        handle: TorrentHandle,
        ti: TorrentInfo,
        candidate: TorrentVideoCandidate,
        diskFile: File,
        firstFilePiece: Int,
        lastFilePiece: Int
    ): TorrentByteStreamSource = object : TorrentByteStreamSource {
        override val fileSize: Long = candidate.sizeBytes
        override val fileName: String = candidate.fileName
        override val mimeType: String = candidate.mimeType

        override fun isSessionActive(): Boolean = activeStreamSession && handle.isValid

        override fun onRangeRequested(offset: Long, length: Long) {
            lastRequestedByteOffset = offset
            val rate = runCatching { handle.status().downloadPayloadRate().toLong() }.getOrDefault(0L)
            prioritizeSlidingWindow(
                handle = handle,
                ti = ti,
                fileIndex = candidate.fileIndex,
                fromOffset = offset,
                lastFilePiece = lastFilePiece,
                dlRateBytesPerSec = rate
            )
        }

        override fun readVerifiedAt(
            offset: Long,
            buffer: ByteArray,
            length: Int,
            isAborted: () -> Boolean
        ): Int {
            if (offset < 0L || offset >= fileSize || length <= 0) return -1
            val req = ti.mapFile(candidate.fileIndex, offset, 1)
            val pieceIndex = req.piece().coerceIn(firstFilePiece, lastFilePiece)
            val offsetInPiece = req.start().toLong()
            val thisPieceSize = ti.pieceSize(pieceIndex).toLong()
            val availInPiece = (thisPieceSize - offsetInPiece).coerceAtLeast(1L)
            val toRead = minOf(length.toLong(), availInPiece, fileSize - offset).toInt()
            if (toRead <= 0) return -1

            // Wait strictly until this piece is downloaded & SHA-1 verified by libtorrent.
            // Never return zero-filled placeholder bytes for missing pieces.
            var waitedMs = 0L
            val maxPieceWaitMs = 45_000L
            if (!handle.havePiece(pieceIndex) || !diskFile.exists()) {
                lastRequestedByteOffset = offset
                handle.piecePriority(pieceIndex, Priority.TOP_PRIORITY)
                handle.setPieceDeadline(pieceIndex, 0)
                val nextPiece = (pieceIndex + 1).coerceAtMost(lastFilePiece)
                if (!handle.havePiece(nextPiece)) {
                    handle.piecePriority(nextPiece, Priority.TOP_PRIORITY)
                    handle.setPieceDeadline(nextPiece, 80)
                }

                pieceLock.withLock {
                    while (!handle.havePiece(pieceIndex) || !diskFile.exists()) {
                        if (isAborted() || !isSessionActive()) return -1
                        if (waitedMs >= maxPieceWaitMs) {
                            Log.w(TAG_BUFFER, "Piece wait timeout at piece=$pieceIndex offset=$offset")
                            return -1
                        }
                        val signaled = pieceCondition.await(250L, TimeUnit.MILLISECONDS)
                        if (!signaled) waitedMs += 250L
                    }
                }
            }

            if (isAborted() || !isSessionActive()) return -1

            // Read exact verified slice from disk file via FileChannel
            var retryDisk = 0
            while (retryDisk < 5) {
                try {
                    FileChannel.open(diskFile.toPath(), StandardOpenOption.READ).use { channel ->
                        if (channel.size() < offset + toRead) {
                            // Brief flush synchronization if libtorrent just signaled PieceFinished
                            Thread.sleep(25L)
                            retryDisk++
                            if (channel.size() <= offset) return@use
                        }
                        val bb = ByteBuffer.wrap(buffer, 0, toRead)
                        var totalRead = 0
                        while (totalRead < toRead) {
                            val n = channel.read(bb, offset + totalRead)
                            if (n <= 0) break
                            totalRead += n
                        }
                        if (totalRead > 0) return totalRead
                    }
                } catch (e: Throwable) {
                    if (isAborted()) return -1
                    Log.w(TAG_BUFFER, "Disk read retry at offset=$offset: ${e.message}")
                    Thread.sleep(30L)
                }
                retryDisk++
            }
            return -1
        }
    }

    private fun prioritizeSlidingWindow(
        handle: TorrentHandle,
        ti: TorrentInfo,
        fileIndex: Int,
        fromOffset: Long,
        lastFilePiece: Int,
        dlRateBytesPerSec: Long
    ) {
        if (!handle.isValid) return
        val startPiece = ti.mapFile(fileIndex, fromOffset.coerceAtLeast(0L), 1).piece()
        val lookaheadPieces = when {
            dlRateBytesPerSec > 4_000_000L -> 20
            dlRateBytesPerSec > 1_200_000L -> 14
            else -> 8
        }
        val windowEnd = (startPiece + lookaheadPieces).coerceAtMost(lastFilePiece)
        for (p in startPiece..windowEnd) {
            if (!handle.havePiece(p)) {
                handle.piecePriority(p, Priority.TOP_PRIORITY)
                handle.setPieceDeadline(p, (p - startPiece) * 75)
            }
        }
    }

    private fun estimateRollingContiguousBufferBytes(
        handle: TorrentHandle,
        ti: TorrentInfo,
        candidate: TorrentVideoCandidate,
        fromOffset: Long,
        pieceLen: Int
    ): Long {
        val startPiece = ti.mapFile(candidate.fileIndex, fromOffset.coerceAtLeast(0L), 1).piece()
        val lastPiece = ti.mapFile(candidate.fileIndex, (candidate.sizeBytes - 1L).coerceAtLeast(0L), 1).piece()
        var count = 0L
        for (p in startPiece..minOf(lastPiece, startPiece + 40)) {
            if (handle.havePiece(p)) count++ else break
        }
        return minOf(candidate.sizeBytes - fromOffset.coerceAtLeast(0L), count * pieceLen.toLong())
            .coerceAtLeast(0L)
    }

    private suspend fun awaitHandle(mgr: SessionManager, hexHash: String?): TorrentHandle? {
        val deadline = System.currentTimeMillis() + 5_000L
        while (System.currentTimeMillis() < deadline && activeHandle == null) {
            if (hexHash != null) {
                val found = runCatching { mgr.find(Sha1Hash.parseHex(hexHash)) }.getOrNull()
                if (found != null && found.isValid) return found
            }
            delay(80L)
        }
        return activeHandle
    }

    private suspend fun awaitMetadata(handle: TorrentHandle): TorrentInfo? {
        val deadline = System.currentTimeMillis() + METADATA_TIMEOUT_MS
        while (System.currentTimeMillis() < deadline && handle.isValid) {
            val st = handle.status()
            val peers = st.numPeers()
            val seeds = maxOf(st.numSeeds(), st.listSeeds())
            _state.value = _state.value.copy(
                phase = if (peers > 0) TorrentPhase.FETCHING_METADATA else TorrentPhase.CONNECTING_PEERS,
                statusMessage = if (peers > 0) "Fetching metadata ($peers peers)..." else "Connecting to peers...",
                connectedPeers = peers,
                availableSeeds = seeds
            )
            if (st.hasMetadata()) {
                val ti = handle.torrentFile()
                if (ti != null && ti.isValid) return ti
            }
            delay(350L)
        }
        return handle.takeIf { it.isValid && it.status().hasMetadata() }?.torrentFile()
    }

    private suspend fun downloadTorrentFileBytes(
        url: String,
        headers: Map<String, String>,
        allowLan: Boolean
    ): ByteArray? = withContext(Dispatchers.IO) {
        val validation = UrlValidator.validateHttpUrl(url, allowLan = allowLan)
        if (!validation.isValid || validation.normalizedUrl == null) return@withContext null
        val req = okhttp3.Request.Builder()
            .url(validation.normalizedUrl)
            .apply {
                if (headers.keys.none { it.equals("User-Agent", true) }) {
                    header("User-Agent", "NOIR-Android/1.0")
                }
                headers.forEach { (k, v) -> header(k, v) }
            }
            .get()
            .build()
        runCatching {
            http.okHttp.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val stream = resp.body?.byteStream() ?: return@use null
                val out = ByteArrayOutputStream()
                val buf = ByteArray(8192)
                var total = 0
                val maxTorrentBytes = 12 * 1024 * 1024 // cap .torrent at 12MB
                while (total < maxTorrentBytes) {
                    val n = stream.read(buf)
                    if (n <= 0) break
                    out.write(buf, 0, n)
                    total += n
                }
                out.toByteArray()
            }
        }.getOrNull()
    }

    private fun extractEntries(ti: TorrentInfo): List<TorrentFileEntry> {
        val fs = ti.files()
        return (0 until fs.numFiles()).map { idx ->
            TorrentFileEntry(
                index = idx,
                path = fs.filePath(idx).replace('\\', '/'),
                sizeBytes = fs.fileSize(idx)
            )
        }
    }

    private fun resolveDiskFile(saveDir: File, ti: TorrentInfo, fileIndex: Int): File {
        val relPath = ti.files().filePath(fileIndex).replace('\\', File.separatorChar)
        return File(saveDir, relPath)
    }

    private fun extractNormalizedHexHash(infoHashRaw: String?, rawUrl: String?): String? {
        val candidate = infoHashRaw?.trim()?.takeIf { it.isNotBlank() }
            ?: rawUrl?.let {
                Regex("""xt=urn:btih:([a-zA-Z0-9]{32,40})""", RegexOption.IGNORE_CASE)
                    .find(it)?.groupValues?.get(1)
            }
            ?: return null

        val clean = candidate.trim()
        if (clean.length == 40 && clean.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' }) {
            return clean.lowercase(Locale.US)
        }
        if (clean.length == 32) {
            return decodeBase32ToHex(clean.uppercase(Locale.US))
        }
        return null
    }

    private fun decodeBase32ToHex(input: String): String? {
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
        if (bytes.size != 20) return null
        return bytes.joinToString("") { "%02x".format(it.toInt() and 0xFF) }
    }

    private fun buildEnrichedMagnetUri(
        rawUrl: String?,
        hexHash: String?,
        stream: StreamSource
    ): String {
        if (rawUrl != null && rawUrl.startsWith("magnet:", ignoreCase = true)) {
            val sb = StringBuilder(rawUrl)
            val needed = (stream.trackers + FALLBACK_PUBLIC_TRACKERS)
                .distinct()
                .filter { !rawUrl.contains(it, ignoreCase = true) }
            for (tr in needed.take(8)) {
                sb.append("&tr=").append(URLEncoder.encode(tr, "UTF-8"))
            }
            return sb.toString()
        }
        val dn = URLEncoder.encode(stream.title.take(80), "UTF-8")
        val sb = StringBuilder("magnet:?xt=urn:btih:$hexHash&dn=$dn")
        for (tr in (stream.trackers + FALLBACK_PUBLIC_TRACKERS).distinct().take(10)) {
            sb.append("&tr=").append(URLEncoder.encode(tr, "UTF-8"))
        }
        return sb.toString()
    }

    private fun getAvailableStorageBytes(dir: File): Long = runCatching {
        val stat = StatFs(dir.absolutePath)
        stat.availableBlocksLong * stat.blockSizeLong
    }.getOrDefault(0L)

    private fun pruneOldTorrentCaches(keepFolder: String?) {
        runCatching {
            val children = rootDir.listFiles() ?: return
            for (child in children) {
                if (child.isDirectory && child.name != keepFolder) {
                    child.deleteRecursively()
                }
            }
        }
    }

    private fun emitError(kind: TorrentErrorKind, message: String) {
        Log.e(TAG_ERROR, "Torrent error [$kind]: $message")
        activeStreamSession = false
        httpServer.clearSource()
        _state.value = _state.value.copy(
            phase = TorrentPhase.ERROR,
            statusMessage = message,
            errorKind = kind,
            errorMessage = message,
            localStreamUrl = null
        )
    }

    fun onNetworkReconnected() {
        val mgr = sessionManager ?: return
        if (!mgr.isRunning) return
        engineScope.launch {
            runCatching {
                mgr.reopenNetworkSockets()
                activeHandle?.takeIf { it.isValid }?.let { h ->
                    h.forceReannounce()
                    h.forceDHTAnnounce()
                }
                Log.i(TAG_PEERS, "Reopened sockets & reannounced active torrent after network change")
            }
        }
    }

    fun release() {
        stopActiveStream()
        httpServer.stop()
        synchronized(sessionLock) {
            runCatching {
                sessionManager?.removeListener(alertListener)
                sessionManager?.stop()
            }
            sessionManager = null
        }
    }
}
