package app.capsa.feature.reader.image

import android.util.Log
import app.capsa.core.model.CapsaServer
import app.capsa.source.server.CapsaServerClient
import app.capsa.source.server.ServerException
import app.capsa.source.server.ServerPage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import okhttp3.Cache
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/** Opens comics that stay on the reader's Capsa Server: only the pages being read are loaded. */
internal class ServerComics(private val server: Flow<CapsaServer?>, private val cacheDir: File) {

    /** Throws a [ServerException] that says why the comic can't be opened. */
    suspend fun open(fileId: String): ComicArchivePageSource {
        val connection = server.first()
            ?: throw ServerException("This comic is on a Capsa Server. Connect to it first.")
        val client = CapsaServerClient(connection, pageCache(cacheDir))
        val list = client.pages(fileId)
        if (list.pages.isEmpty()) throw ServerException("This file has no pages.")
        val layout = layOutServerPages(list.pages)
        return ComicArchivePageSource(
            images = ServerImages(client, fileId, list.version, layout.unreadable),
            pages = layout.pages,
            webtoonTiles = layout.tiles,
        )
    }

    companion object {
        private const val MAX_CACHE_BYTES = 500L * 1024L * 1024L
        private var cache: Cache? = null

        /** Two caches on one folder would damage it, so every reader shares this one. */
        @Synchronized
        private fun pageCache(cacheDir: File): Cache =
            cache ?: Cache(File(cacheDir, "server_pages"), MAX_CACHE_BYTES).also { cache = it }
    }
}

internal class ServerLayout(
    val pages: List<ComicPageMeta>,
    val tiles: List<ComicStripTile>,
    val unreadable: Set<String>,
)

/**
 * An image that is damaged or too large keeps its place, unlike in a file on the device: positions and volumes count
 * the pages as the server does.
 */
internal fun layOutServerPages(pages: List<ServerPage>): ServerLayout {
    val unreadable = mutableSetOf<String>()
    val tiles = mutableListOf<ComicStripTile>()
    val metas = pages.mapIndexed { index, page ->
        val name = (index + 1).toString()
        val isReadable = ImageTilingDecoder.isWithinStripPixelBudget(page.width, page.height, format = null)
        if (!isReadable) unreadable += name
        val width = if (isReadable) page.width else UNREADABLE_WIDTH
        val height = if (isReadable) page.height else UNREADABLE_HEIGHT
        val pageTiles = ImageTilingDecoder.buildVerticalTiles(index, name, format = null, width, height)
        tiles += pageTiles
        ComicPageMeta(index, name, format = null, width, height, pageTiles.size)
    }
    return ServerLayout(metas, tiles, unreadable)
}

private const val UNREADABLE_WIDTH = 800
private const val UNREADABLE_HEIGHT = 400

/** Pages of one file. They are named by their number, counted from 1. */
private class ServerImages(
    private val client: CapsaServerClient,
    private val fileId: String,
    private val version: String,
    private val unreadable: Set<String>,
) : ComicImages {
    override val isStreamed = true
    private val locks = ConcurrentHashMap<String, Any>()
    private val loaded: MutableSet<String> = ConcurrentHashMap.newKeySet()

    override fun read(name: String): ByteArray? {
        if (name in unreadable) return null
        // Whoever asks second waits, then finds the page in the cache.
        return synchronized(locks.computeIfAbsent(name) { Any() }) {
            try {
                client.readPage(fileId, version, name.toInt()).also { loaded += name }
            } catch (e: ServerException) {
                Log.w("CapsaServer", "Page $name could not be loaded", e)
                null
            }
        }
    }

    override fun loadAhead(name: String) {
        if (name !in loaded) read(name)
    }

    override fun close() = Unit
}
