package app.capsa.feature.discover.server

import android.content.Context
import android.util.Log
import app.capsa.core.database.CapsaRepository
import app.capsa.core.model.FileDownload
import app.capsa.core.model.SecurityStatus
import app.capsa.core.model.SourceType
import app.capsa.core.model.WorkSource
import app.capsa.source.local.LibraryFiles
import app.capsa.source.local.LocalFileImporter
import app.capsa.source.server.CapsaServerClient
import app.capsa.source.server.ServerException
import app.capsa.source.server.UnreachableException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.io.IOException

/**
 * Keeps comics of the reader's Capsa Server on this device, one file at a time. The readers use a file that is here
 * instead of streaming it. [onStarted] has to keep the app running until nothing is active any more.
 */
class ServerDownloads(
    private val context: Context,
    private val repository: CapsaRepository,
    private val importer: LocalFileImporter,
    private val onStarted: () -> Unit,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val queue = Channel<WorkSource>(Channel.UNLIMITED)

    /** A file belongs to nothing between being stored and being recorded, so none are cleaned up then. */
    private val storing = Mutex()

    @Volatile
    private var running: Pair<String, Job>? = null

    private val _files = MutableStateFlow<Map<String, FileDownload>>(emptyMap())

    /** By the id of the source. */
    val files: StateFlow<Map<String, FileDownload>> = _files.asStateFlow()

    init {
        scope.launch {
            File(context.cacheDir, FOLDER).deleteRecursively()
            storing.withLock { LibraryFiles.deleteUnusedServerFiles(context, repository) }
            for (source in queue) {
                if (_files.value[source.id] == FileDownload.Waiting) process(source)
            }
        }
    }

    fun keep(sources: List<WorkSource>) {
        val current = _files.value
        val wanted = sources.filter {
            it.sourceType == SourceType.CAPSA_SERVER && it.localCachePath == null && current[it.id]?.isActive != true
        }
        if (wanted.isEmpty()) return
        _files.update { files -> files + wanted.associate { it.id to FileDownload.Waiting } }
        wanted.forEach { queue.trySend(it) }
        onStarted()
    }

    /** Files that are already here stay. */
    fun stop(sources: List<WorkSource>) {
        val ids = sources.map { it.id }.toSet()
        _files.update { it - ids }
        running?.takeIf { it.first in ids }?.second?.cancel()
    }

    fun stopAll() {
        _files.update { files -> files.filterValues { !it.isActive } }
        running?.second?.cancel()
    }

    /** The files go back to being streamed. */
    fun remove(sources: List<WorkSource>) {
        scope.launch {
            storing.withLock {
                sources.filter { it.sourceType == SourceType.CAPSA_SERVER }
                    .forEach { repository.setKeptFile(it.id, path = null, SecurityStatus.UNVERIFIED, summary = null) }
                LibraryFiles.deleteUnusedServerFiles(context, repository)
            }
        }
    }

    private suspend fun process(source: WorkSource) = coroutineScope {
        val job = launch { download(source) }
        running = source.id to job
        // Stopped just before there was a job to cancel.
        if (source.id !in _files.value) job.cancel()
        job.join()
        running = null
    }

    private suspend fun download(source: WorkSource) {
        _files.update { if (source.id in it) it + (source.id to FileDownload.Running(null)) else it }
        val folder = File(context.cacheDir, "$FOLDER/${System.nanoTime()}")
        val problem = try {
            fetch(source, folder)
            null
        } catch (e: UnreachableException) {
            Log.w(TAG, "The server is gone", e)
            failWaiting(e.message)
            e.message
        } catch (e: ServerException) {
            Log.w(TAG, "A comic could not be kept", e)
            e.message
        } catch (e: IOException) {
            Log.w(TAG, "A comic could not be stored", e)
            "This file could not be saved. The device may be full."
        } finally {
            folder.deleteRecursively()
        }
        _files.update { files ->
            when {
                files[source.id] !is FileDownload.Running -> files
                problem == null -> files - source.id
                else -> files + (source.id to FileDownload.Failed(problem))
            }
        }
    }

    private suspend fun fetch(source: WorkSource, folder: File) {
        val server = repository.preferencesStore.capsaServer.first()
            ?: throw ServerException("This comic is on a Capsa Server. Connect to it first.")
        folder.mkdirs()
        val file = File(folder, "comic")
        CapsaServerClient(server).download(
            fileId = source.uriOrRemoteId,
            destination = file,
            maxBytes = context.filesDir.usableSpace - SPACE_TO_LEAVE,
            onProgress = { done, total -> showProgress(source.id, done, total) },
        )
        // The volumes of a file are known for one version of it only.
        val isSameFile = source.contentHash?.equals(LibraryFiles.sha256(file), ignoreCase = true) != false
        if (!isSameFile) throw ServerException("This file changed on the server. Try again after the next sync.")
        store(source, file)
    }

    private suspend fun store(source: WorkSource, file: File) = storing.withLock {
        val report = importer.storeServerComic(context, file, source.displayName)
        val path = report.outputFilePath
        if (report.status == SecurityStatus.REJECTED || path == null) throw ServerException(report.summary)
        repository.setKeptFile(source.id, path, report.status, report.summary)
    }

    private fun showProgress(id: String, done: Long, total: Long?) {
        val percent = total?.takeIf { it > 0 }?.let { (done * 100 / it).toInt().coerceIn(0, 100) }
        _files.update { if (it[id] is FileDownload.Running) it + (id to FileDownload.Running(percent)) else it }
    }

    /** Each of them would wait for the same server. */
    private fun failWaiting(reason: String?) = _files.update { files ->
        files.mapValues { (_, file) ->
            if (file == FileDownload.Waiting) FileDownload.Failed(reason ?: "The server can't be reached.") else file
        }
    }

    private companion object {
        const val TAG = "ServerDownloads"
        const val FOLDER = "kept_downloads"

        /** Also leaves room to repack a CBR or CB7. */
        const val SPACE_TO_LEAVE = 500L * 1024L * 1024L
    }
}
