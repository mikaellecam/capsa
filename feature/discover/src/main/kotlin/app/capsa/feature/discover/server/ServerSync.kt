package app.capsa.feature.discover.server

import android.content.Context
import android.graphics.BitmapFactory
import android.util.Log
import app.capsa.core.database.CapsaRepository
import app.capsa.core.database.ServerCover
import app.capsa.core.model.SourceType
import app.capsa.source.server.CapsaServerClient
import app.capsa.source.server.ServerException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.IOException
import java.security.MessageDigest

/** How the last sync since the app opened went. */
data class SyncStatus(val lastSuccessMs: Long? = null, val problem: String? = null)

/** Keeps the titles that came from the reader's Capsa Server in step with their other devices. */
class ServerSync(context: Context, private val repository: CapsaRepository) {
    private val coversDir = File(context.filesDir, "covers")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val oneAtATime = Mutex()
    private var waiting: Deferred<String?>? = null

    private val _status = MutableStateFlow(SyncStatus())
    val status: StateFlow<SyncStatus> = _status.asStateFlow()

    /**
     * Starts a sync, or joins one that has not started yet: a running one may have missed the latest change. It gives
     * the reason if it fails, and null if not, which includes having no server.
     */
    @Synchronized
    fun start(): Deferred<String?> = waiting ?: scope.async {
        oneAtATime.withLock {
            synchronized(this@ServerSync) { waiting = null }
            run()
        }
    }.also { waiting = it }

    /** For when a reader closes: its last page is still being saved. */
    fun startSoon() {
        scope.launch {
            delay(SAVING_MS)
            start()
        }
    }

    /** Lets the place reached on another device arrive before a title opens. Never holds the reader up for long. */
    suspend fun bringUpToDate(workId: String) {
        if (repository.getSourcesForWork(workId).none { it.sourceType == SourceType.CAPSA_SERVER }) return
        withTimeoutOrNull(OPENING_MS) { start().await() }
    }

    private suspend fun run(): String? {
        val server = repository.preferencesStore.capsaServer.first() ?: return null
        val client = CapsaServerClient(server)
        return try {
            repository.syncLibrary(server.accountName, client::sync)
            _status.value = SyncStatus(lastSuccessMs = System.currentTimeMillis())
            loadCovers(client)
            null
        } catch (e: ServerException) {
            // Nothing is lost: whatever is unsent goes out next time.
            Log.w(TAG, "Sync stopped", e)
            _status.value = _status.value.copy(problem = e.message)
            e.message
        }
    }

    private suspend fun loadCovers(client: CapsaServerClient) {
        for (cover in repository.getServerCovers()) {
            try {
                loadCover(client, cover)
            } catch (e: IOException) {
                // The next sync tries again.
                Log.w(TAG, "A cover could not be loaded", e)
            }
        }
    }

    private suspend fun loadCover(client: CapsaServerClient, cover: ServerCover) {
        val current = cover.work.coverLocalPath?.let(::File)
        val wanted = File(coversDir, coverFileName(cover))
        val isChosenHere = current != null && !current.name.startsWith(COVER_PREFIX)
        if (isChosenHere || (current == wanted && wanted.isFile)) return
        val image = client.cover(cover.address, COVER_WIDTH)?.takeIf(::isSafeImage) ?: return
        coversDir.mkdirs()
        wanted.writeBytes(image)
        repository.setCover(cover.work.id, wanted.absolutePath)
        if (current != null && current != wanted) current.delete()
    }

    private companion object {
        const val TAG = "ServerSync"
        const val SAVING_MS = 500L
        const val OPENING_MS = 2_500L
        const val COVER_WIDTH = 720
    }
}

private const val COVER_PREFIX = "server-"
private const val MAX_COVER_PIXELS = 40_000_000L

/** Another image gets another name. Ids come from the server, so they are never part of a path. */
internal fun coverFileName(cover: ServerCover): String {
    val hash = MessageDigest.getInstance("SHA-256").digest("${cover.work.id} ${cover.address}".encodeToByteArray())
    return COVER_PREFIX + hash.take(16).joinToString("") { "%02x".format(java.util.Locale.ROOT, it) } + ".jpg"
}

private fun isSafeImage(bytes: ByteArray): Boolean {
    val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, size)
    return size.outWidth > 0 && size.outHeight > 0 &&
        size.outWidth.toLong() * size.outHeight <= MAX_COVER_PIXELS
}
