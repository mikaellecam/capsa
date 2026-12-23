package app.capsa.feature.reader.image

import android.graphics.Bitmap
import android.util.LruCache
import app.capsa.core.model.WorkSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.Closeable
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipFile

enum class ComicImageFormat {
    JPEG,
    PNG,
    WEBP,
    GIF,
    AVIF,
}

data class ComicPageMeta(
    val pageIndex: Int,
    val entryName: String,
    val format: ComicImageFormat,
    val width: Int,
    val height: Int,
    val tileCount: Int,
)

data class ComicStripTile(
    val id: String,
    val pageIndex: Int,
    val tileIndex: Int,
    val entryName: String,
    val format: ComicImageFormat,
    val sourceWidth: Int,
    val sourceHeight: Int,
    val cropTop: Int,
    val cropBottom: Int,
) {
    val tileHeight: Int
        get() = (cropBottom - cropTop).coerceAtLeast(1)

    val aspectRatio: Float
        get() = (sourceWidth.toFloat() / tileHeight.toFloat()).coerceIn(0.05f, 64f)
}

/**
 * Local CBZ (`ZipFile`) reader with strict magic-byte image validation, natural page ordering,
 * decompression-bomb protection, pooled GPU-safe vertical tiling (`BitmapRegionDecoder`) for
 * ultra-tall webtoon strips (> 8192px), and margin auto-cropping.
 */
class ComicArchivePageSource private constructor(
    private val zipFile: ZipFile,
    val pages: List<ComicPageMeta>,
    val webtoonTiles: List<ComicStripTile>,
) : Closeable {

    private val zipLock = Any()
    private val regionDecoderPool = TiledRegionDecoderPool()

    @Volatile
    private var isClosed: Boolean = false

    private val bitmapCache: LruCache<String, Bitmap> = object : LruCache<String, Bitmap>(
        ((Runtime.getRuntime().maxMemory() / 1024L) / 6L)
            .toInt()
            .coerceIn(12 * 1024, 64 * 1024),
    ) {
        override fun sizeOf(key: String, value: Bitmap): Int {
            return (value.allocationByteCount / 1024).coerceAtLeast(1)
        }
    }

    suspend fun decodePage(
        pageIndex: Int,
        maxDimensionPx: Int = DEFAULT_PAGE_MAX_DIM_PX,
        autoCrop: Boolean = false,
    ): Bitmap? = withContext(Dispatchers.IO) {
        if (isClosed) return@withContext null
        val meta = pages.getOrNull(pageIndex) ?: return@withContext null
        val safeMaxDim = maxDimensionPx.coerceIn(512, MAX_GPU_TEXTURE_PX)
        val cacheKey = "p:${meta.entryName}:$safeMaxDim:$autoCrop"
        bitmapCache.get(cacheKey)?.takeIf { !it.isRecycled }?.let { return@withContext it }

        val bytes = readEntryBytesSafely(meta.entryName) ?: return@withContext null
        val bitmap = ImageTilingDecoder.decodePageBitmap(bytes, meta.format, safeMaxDim, autoCrop)
        if (bitmap != null && !isClosed && !bitmap.isRecycled) {
            bitmapCache.put(cacheKey, bitmap)
        }
        bitmap
    }

    fun peekCachedTile(
        tile: ComicStripTile,
        maxWidthPx: Int = DEFAULT_TILE_MAX_WIDTH_PX,
    ): Bitmap? {
        if (isClosed) return null
        val safeMaxWidth = maxWidthPx.coerceIn(512, MAX_GPU_TEXTURE_PX)
        val cacheKey = "t:${tile.id}:$safeMaxWidth"
        return bitmapCache.get(cacheKey)?.takeIf { !it.isRecycled }
    }

    suspend fun decodeTile(
        tile: ComicStripTile,
        maxWidthPx: Int = DEFAULT_TILE_MAX_WIDTH_PX,
    ): Bitmap? = withContext(Dispatchers.IO) {
        if (isClosed) return@withContext null
        val safeMaxWidth = maxWidthPx.coerceIn(512, MAX_GPU_TEXTURE_PX)
        val cacheKey = "t:${tile.id}:$safeMaxWidth"
        bitmapCache.get(cacheKey)?.takeIf { !it.isRecycled }?.let { return@withContext it }

        val decoded = ImageTilingDecoder.decodeTileBitmap(
            tile = tile,
            targetWidthPx = safeMaxWidth,
            regionPool = regionDecoderPool,
            bytesProvider = { readEntryBytesSafely(tile.entryName) },
        )
        if (decoded != null && !isClosed && !decoded.isRecycled) {
            bitmapCache.put(cacheKey, decoded)
        }
        decoded
    }

    suspend fun prefetchTiles(
        tiles: List<ComicStripTile>,
        maxWidthPx: Int = DEFAULT_TILE_MAX_WIDTH_PX,
    ) = withContext(Dispatchers.IO) {
        for (tile in tiles) {
            if (isClosed) break
            if (peekCachedTile(tile, maxWidthPx) == null) {
                decodeTile(tile, maxWidthPx)
            }
        }
    }

    private fun readEntryBytesSafely(entryName: String): ByteArray? {
        synchronized(zipLock) {
            if (isClosed) return null
            val entry = zipFile.getEntry(entryName) ?: return null
            if (entry.size > MAX_ENTRY_BYTES) return null
            return runCatching {
                zipFile.getInputStream(entry).use { input ->
                    ComicArchiveUtils.readBoundedBytes(input, MAX_ENTRY_BYTES)
                }
            }.getOrNull()
        }
    }

    override fun close() {
        if (isClosed) return
        isClosed = true
        regionDecoderPool.close()
        bitmapCache.evictAll()
        synchronized(zipLock) {
            runCatching { zipFile.close() }
        }
    }

    companion object {
        const val MAX_IMAGE_PIXELS: Long = 32_000_000L
        const val MAX_TALL_STRIP_PIXELS: Long = 128_000_000L
        const val MAX_TALL_STRIP_WIDTH_PX: Int = 8192
        const val MAX_TALL_STRIP_HEIGHT_PX: Int = 100_000
        const val MAX_GPU_TEXTURE_PX: Int = 4096
        const val TARGET_TILE_HEIGHT_PX: Int = 2048
        const val MAX_BALANCED_TILE_HEIGHT_PX: Int = 2560
        const val MAX_ENTRY_BYTES: Int = 64 * 1024 * 1024
        private const val DEFAULT_PAGE_MAX_DIM_PX: Int = 2400
        private const val DEFAULT_TILE_MAX_WIDTH_PX: Int = 1600

        /**
         * Opens a local CBZ archive, validates image entries strictly by magic bytes,
         * enforces the decompression-bomb guard (32MP, or 128MP for region-decodable strips),
         * sorts pages naturally, and builds
         * GPU-safe vertical tiles for tall images exceeding 4096px.
         */
        fun open(file: File): ComicArchivePageSource? {
            if (!ComicArchiveUtils.isReadableLocalFile(file)) return null
            val zip = runCatching { ZipFile(file) }.getOrNull() ?: return null

            val candidateEntries = discoverSafeImageEntries(zip)
            if (candidateEntries.isEmpty()) {
                runCatching { zip.close() }
                return null
            }

            val (validPages, allTiles) = buildPagesAndTiles(zip, candidateEntries)
            if (validPages.isEmpty()) {
                runCatching { zip.close() }
                return null
            }

            return ComicArchivePageSource(
                zipFile = zip,
                pages = validPages,
                webtoonTiles = allTiles,
            )
        }

        fun resolveLocalCbzFile(sources: List<WorkSource>): File? =
            ComicArchiveUtils.resolveLocalCbzFile(sources)

        fun detectImageFormat(header: ByteArray, length: Int = header.size): ComicImageFormat? =
            ComicArchiveUtils.detectImageFormat(header, length)

        fun naturalCompare(a: String, b: String): Int =
            ComicArchiveUtils.naturalCompare(a, b)

        fun buildVerticalTiles(
            pageIndex: Int,
            entryName: String,
            format: ComicImageFormat,
            width: Int,
            height: Int,
        ): List<ComicStripTile> = ImageTilingDecoder.buildVerticalTiles(
            pageIndex = pageIndex,
            entryName = entryName,
            format = format,
            width = width,
            height = height,
        )

        fun autoCropBitmap(source: Bitmap): Bitmap = ImageTilingDecoder.autoCropBitmap(source)

        private fun discoverSafeImageEntries(
            zip: ZipFile,
        ): List<Pair<ZipEntry, ComicImageFormat>> {
            val candidates = mutableListOf<Pair<ZipEntry, ComicImageFormat>>()
            val entries = zip.entries()
            while (entries.hasMoreElements()) {
                readCandidateEntry(zip, entries.nextElement())?.let { candidates += it }
            }
            candidates.sortWith { (a, _), (b, _) -> ComicArchiveUtils.naturalCompare(a.name, b.name) }
            return candidates
        }

        private fun readCandidateEntry(
            zip: ZipFile,
            entry: ZipEntry,
        ): Pair<ZipEntry, ComicImageFormat>? {
            if (!ComicArchiveUtils.isSafeImageCandidateEntry(entry)) return null
            val header = runCatching {
                zip.getInputStream(entry).use { stream ->
                    ComicArchiveUtils.readHeaderBytes(stream, 64)
                }
            }.getOrNull() ?: return null
            val format = ComicArchiveUtils.detectImageFormat(header) ?: return null
            return entry to format
        }

        private fun buildPagesAndTiles(
            zip: ZipFile,
            candidates: List<Pair<ZipEntry, ComicImageFormat>>,
        ): Pair<List<ComicPageMeta>, List<ComicStripTile>> {
            val validPages = mutableListOf<ComicPageMeta>()
            val allTiles = mutableListOf<ComicStripTile>()

            candidates.forEach { (entry, format) ->
                val bounds = runCatching {
                    zip.getInputStream(entry).use { stream ->
                        ImageTilingDecoder.decodeBoundsFromStream(stream)
                    }
                }.getOrNull() ?: return@forEach

                val (width, height) = bounds
                if (!ImageTilingDecoder.isWithinStripPixelBudget(width, height, format)) {
                    return@forEach
                }

                val pageIndex = validPages.size
                val tilesForPage = ImageTilingDecoder.buildVerticalTiles(
                    pageIndex = pageIndex,
                    entryName = entry.name,
                    format = format,
                    width = width,
                    height = height,
                )
                validPages += ComicPageMeta(
                    pageIndex = pageIndex,
                    entryName = entry.name,
                    format = format,
                    width = width,
                    height = height,
                    tileCount = tilesForPage.size,
                )
                allTiles += tilesForPage
            }
            return validPages to allTiles
        }
    }
}
