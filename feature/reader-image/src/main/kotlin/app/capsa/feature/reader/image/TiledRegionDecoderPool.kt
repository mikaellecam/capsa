package app.capsa.feature.reader.image

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Rect
import android.os.Build
import java.io.Closeable

/**
 * Thread-safe bounded LRU pool of open [BitmapRegionDecoder] instances for ultra-tall Webtoon
 * strips. Keeping a small pool (max 3 strips) avoids re-decompressing the ZIP entry and
 * re-indexing JPEG/PNG scan tables on every vertical tile as the user scrolls.
 */
internal class TiledRegionDecoderPool(
    private val maxOpenDecoders: Int = DEFAULT_MAX_OPEN_DECODERS,
) : Closeable {

    private class PooledDecoder(
        val decoder: BitmapRegionDecoder,
    ) {
        val decodeLock = Any()
        var activeUsers: Int = 0
        var pendingRecycle: Boolean = false
    }

    private val poolLock = Any()
    private val lru = LinkedHashMap<String, PooledDecoder>(maxOpenDecoders + 1, 0.75f, true)

    @Volatile
    private var closed = false

    fun decodeRegion(
        entryName: String,
        rect: Rect,
        options: BitmapFactory.Options,
        bytesProvider: () -> ByteArray?,
    ): Bitmap? {
        if (closed) return null
        val entry = acquireOrCreate(entryName, bytesProvider) ?: return null
        return try {
            synchronized(entry.decodeLock) {
                if (entry.decoder.isRecycled) {
                    null
                } else {
                    runCatching { entry.decoder.decodeRegion(rect, options) }.getOrNull()
                }
            }
        } finally {
            release(entry)
        }
    }

    private fun acquireOrCreate(
        entryName: String,
        bytesProvider: () -> ByteArray?,
    ): PooledDecoder? {
        if (closed) return null
        acquireExisting(entryName)?.let { return it }

        val bytes = bytesProvider() ?: return null
        val created = runCatching { createRegionDecoder(bytes) }.getOrNull() ?: return null
        val holder = PooledDecoder(created)

        var evicted: PooledDecoder? = null
        val result = synchronized(poolLock) {
            if (closed) {
                null
            } else {
                // Another thread may have created the same strip while we were decoding bytes.
                val raced = acquireExistingLocked(entryName)
                if (raced == null) {
                    holder.activeUsers = 1
                    lru[entryName] = holder
                    evicted = evictEldestLocked(entryName)
                }
                raced ?: holder
            }
        }

        if (result !== holder) runCatching { created.recycle() }
        evicted?.let(::tryRecycleIfUnused)
        return result
    }

    private fun acquireExisting(entryName: String): PooledDecoder? =
        synchronized(poolLock) {
            if (closed) null else acquireExistingLocked(entryName)
        }

    /** Must be called while holding [poolLock]. Drops stale entries it encounters. */
    private fun acquireExistingLocked(entryName: String): PooledDecoder? {
        val existing = lru[entryName] ?: return null
        if (!existing.pendingRecycle && !existing.decoder.isRecycled) {
            existing.activeUsers++
            return existing
        }
        lru.remove(entryName)
        return null
    }

    /** Must be called while holding [poolLock]. Returns the evicted decoder, if any. */
    private fun evictEldestLocked(keepKey: String): PooledDecoder? {
        if (lru.size <= maxOpenDecoders) return null
        val eldestKey = lru.keys.firstOrNull { it != keepKey } ?: return null
        return lru.remove(eldestKey)?.also { it.pendingRecycle = true }
    }

    private fun release(entry: PooledDecoder) {
        val shouldRecycle = synchronized(poolLock) {
            entry.activeUsers = (entry.activeUsers - 1).coerceAtLeast(0)
            entry.pendingRecycle && entry.activeUsers == 0
        }
        if (shouldRecycle) {
            recycleSafely(entry)
        }
    }

    private fun tryRecycleIfUnused(entry: PooledDecoder) {
        val shouldRecycle = synchronized(poolLock) {
            entry.pendingRecycle && entry.activeUsers == 0
        }
        if (shouldRecycle) {
            recycleSafely(entry)
        }
    }

    private fun recycleSafely(entry: PooledDecoder) {
        synchronized(entry.decodeLock) {
            if (!entry.decoder.isRecycled) {
                runCatching { entry.decoder.recycle() }
            }
        }
    }

    override fun close() {
        val snapshot = synchronized(poolLock) {
            if (closed) return
            closed = true
            val values = lru.values.toList()
            values.forEach { it.pendingRecycle = true }
            lru.clear()
            values
        }
        snapshot.forEach(::tryRecycleIfUnused)
    }

    private fun createRegionDecoder(bytes: ByteArray): BitmapRegionDecoder? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            BitmapRegionDecoder.newInstance(bytes, 0, bytes.size)
        } else {
            @Suppress("DEPRECATION")
            BitmapRegionDecoder.newInstance(bytes, 0, bytes.size, false)
        }
    }

    companion object {
        private const val DEFAULT_MAX_OPEN_DECODERS = 3
    }
}
