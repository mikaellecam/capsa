package app.capsa.feature.reader.book.dictionary

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import app.capsa.core.security.PreImportSecurityGate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit
import java.util.zip.ZipInputStream

internal data class InstalledDictionaryPack(
    val id: String,
    val name: String,
    val wordCount: Int,
)

internal data class DictionaryLookupResult(
    val query: String,
    val hits: List<StarDictHit>,
    val suggestions: List<String>,
)

/**
 * Manages user-imported offline StarDict dictionary packs under `filesDir/dictionaries/`.
 *
 * Supports importing either a `.zip` archive containing `.ifo` + `.idx`/`.idx.gz` + `.dict`/`.dict.dz`
 * or selecting those companion files directly from Android's document picker.
 */
internal class OfflineDictionaryManager(context: Context) {

    private val appCacheDir = context.applicationContext.cacheDir
    private val rootDir = File(context.applicationContext.filesDir, DICTIONARIES_DIR)
    private val cacheLock = Any()
    private val loadedDictionaries = LinkedHashMap<String, StarDictDictionary>()
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    suspend fun listPacks(): List<InstalledDictionaryPack> = withContext(Dispatchers.IO) {
        ensureLoaded()
        synchronized(cacheLock) {
            loadedDictionaries.values.map { dict ->
                InstalledDictionaryPack(
                    id = dict.id,
                    name = dict.metadata.bookName,
                    wordCount = dict.entryCount.coerceAtLeast(dict.metadata.wordCount),
                )
            }
        }
    }

    suspend fun lookup(query: String): DictionaryLookupResult = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            return@withContext DictionaryLookupResult(
                query = "",
                hits = emptyList(),
                suggestions = emptyList(),
            )
        }
        ensureLoaded()
        val dicts = synchronized(cacheLock) { loadedDictionaries.values.toList() }
        val hits = mutableListOf<StarDictHit>()
        val suggestions = LinkedHashSet<String>()
        for (dict in dicts) {
            hits += dict.lookup(trimmed)
            if (suggestions.size < MAX_SUGGESTIONS) {
                suggestions += dict.suggestPrefix(trimmed, MAX_SUGGESTIONS - suggestions.size)
            }
        }
        DictionaryLookupResult(
            query = trimmed,
            hits = hits,
            suggestions = suggestions.toList(),
        )
    }

    suspend fun importFromUris(
        context: Context,
        uris: List<Uri>,
    ): Result<InstalledDictionaryPack> = withContext(Dispatchers.IO) {
        if (uris.isEmpty()) return@withContext Result.failure(IllegalArgumentException("No files selected"))
        rootDir.mkdirs()
        val packId = "pack_${UUID.randomUUID().toString().take(8)}"
        val targetDir = File(rootDir, packId).apply { mkdirs() }

        val copiedResult = runCatching {
            for (uri in uris) {
                val fileName = resolveFileName(context, uri)
                if (fileName.endsWith(".zip", ignoreCase = true)) {
                    extractZipInto(context, uri, targetDir)
                } else if (isSupportedStarDictFile(fileName)) {
                    copySingleFileInto(context, uri, File(targetDir, sanitizeFileName(fileName)))
                }
            }
        }
        if (copiedResult.isFailure) {
            targetDir.deleteRecursively()
            return@withContext Result.failure(copiedResult.exceptionOrNull() ?: IllegalStateException("Import failed"))
        }

        val opened = StarDictDictionary.open(packId, targetDir)
        if (opened == null || opened.entryCount == 0) {
            opened?.close()
            targetDir.deleteRecursively()
            return@withContext Result.failure(
                IllegalArgumentException(
                    "Invalid StarDict pack. Select a .zip archive or .ifo + .idx + .dict/.dict.dz files.",
                ),
            )
        }

        synchronized(cacheLock) {
            loadedDictionaries[packId] = opened
        }
        Result.success(
            InstalledDictionaryPack(
                id = packId,
                name = opened.metadata.bookName,
                wordCount = opened.entryCount,
            ),
        )
    }

    suspend fun installFromCatalogPack(
        pack: CatalogDictionaryPack,
        onProgress: (Float) -> Unit,
    ): Result<InstalledDictionaryPack> = withContext(Dispatchers.IO) {
        rootDir.mkdirs()
        val tempZip = File(appCacheDir, "${pack.id}_download.zip")
        val stagingDir = File(rootDir, "${pack.id}_tmp")
        val finalDir = File(rootDir, pack.id)
        try {
            stagingDir.deleteRecursively()
            stagingDir.mkdirs()
            downloadPackZip(pack.downloadUrl, tempZip, onProgress)
            extractZipFileInto(tempZip, stagingDir)

            val verified = StarDictDictionary.open(pack.id, stagingDir)
                ?: return@withContext Result.failure(
                    IllegalStateException("Downloaded archive did not contain a valid StarDict pack"),
                )
            if (verified.entryCount == 0) {
                verified.close()
                return@withContext Result.failure(
                    IllegalStateException("Downloaded StarDict pack contained zero entries"),
                )
            }
            verified.close()

            synchronized(cacheLock) {
                loadedDictionaries.remove(pack.id)?.close()
            }
            if (finalDir.exists()) finalDir.deleteRecursively()
            check(stagingDir.renameTo(finalDir)) { "Could not finalize dictionary directory" }

            val opened = StarDictDictionary.open(pack.id, finalDir)
                ?: return@withContext Result.failure(
                    IllegalStateException("Could not open installed dictionary"),
                )
            synchronized(cacheLock) {
                loadedDictionaries[pack.id] = opened
            }
            onProgress(1f)
            Result.success(
                InstalledDictionaryPack(
                    id = pack.id,
                    name = opened.metadata.bookName.ifBlank { pack.title },
                    wordCount = opened.entryCount,
                ),
            )
        } catch (err: Exception) {
            stagingDir.deleteRecursively()
            Result.failure(err)
        } finally {
            tempZip.delete()
        }
    }

    private fun downloadPackZip(
        url: String,
        destFile: File,
        onProgress: (Float) -> Unit,
    ) {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", DOWNLOAD_USER_AGENT)
            .get()
            .build()
        httpClient.newCall(request).execute().use { response ->
            check(response.isSuccessful) { "Download failed (HTTP ${response.code})" }
            val body = response.body ?: error("Empty download response")
            copyDownloadStream(body.byteStream(), destFile, body.contentLength(), onProgress)
        }
    }

    private fun copyDownloadStream(
        input: java.io.InputStream,
        destFile: File,
        totalBytes: Long,
        onProgress: (Float) -> Unit,
    ) {
        var downloaded = 0L
        input.use { stream ->
            FileOutputStream(destFile).use { out ->
                val buf = ByteArray(COPY_BUFFER_BYTES)
                while (true) {
                    val read = stream.read(buf)
                    if (read <= 0) break
                    downloaded += read
                    check(downloaded <= MAX_DOWNLOAD_ZIP_BYTES) {
                        "Dictionary download exceeds 80 MB safety limit"
                    }
                    out.write(buf, 0, read)
                    if (totalBytes > 0L) {
                        onProgress((downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 0.92f))
                    }
                }
            }
        }
    }

    private fun extractZipFileInto(zipFile: File, targetDir: File) {
        var totalWritten = 0L
        FileInputStream(zipFile).use { fis ->
            ZipInputStream(fis).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    totalWritten += extractZipEntryIfSupported(zis, entry, targetDir, totalWritten)
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
        }
    }

    suspend fun deletePack(packId: String) = withContext(Dispatchers.IO) {
        synchronized(cacheLock) {
            loadedDictionaries.remove(packId)?.close()
        }
        val dir = File(rootDir, packId)
        if (dir.exists()) dir.deleteRecursively()
    }

    fun close() {
        synchronized(cacheLock) {
            loadedDictionaries.values.forEach { it.close() }
            loadedDictionaries.clear()
        }
    }

    private fun ensureLoaded() {
        if (!rootDir.exists() || !rootDir.isDirectory) {
            synchronized(cacheLock) {
                loadedDictionaries.values.forEach { it.close() }
                loadedDictionaries.clear()
            }
            return
        }
        val packDirs = rootDir.listFiles()?.filter { it.isDirectory }.orEmpty().sortedBy { it.name }
        val diskIds = packDirs.mapTo(HashSet()) { it.name }
        synchronized(cacheLock) {
            val staleIds = loadedDictionaries.keys.filter { it !in diskIds }
            staleIds.forEach { id -> loadedDictionaries.remove(id)?.close() }
        }
        for (dir in packDirs) {
            val alreadyLoaded = synchronized(cacheLock) { loadedDictionaries.containsKey(dir.name) }
            if (!alreadyLoaded) {
                val opened = StarDictDictionary.open(dir.name, dir)
                if (opened != null) {
                    synchronized(cacheLock) { loadedDictionaries[dir.name] = opened }
                }
            }
        }
    }

    private fun extractZipInto(context: Context, uri: Uri, targetDir: File) {
        var totalWritten = 0L
        val rawInput = context.contentResolver.openInputStream(uri)
            ?: error("Could not read selected archive")
        rawInput.use { stream ->
            ZipInputStream(stream).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    totalWritten += extractZipEntryIfSupported(zis, entry, targetDir, totalWritten)
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
        }
    }

    private fun extractZipEntryIfSupported(
        zis: ZipInputStream,
        entry: java.util.zip.ZipEntry,
        targetDir: File,
        writtenSoFar: Long,
    ): Long {
        if (entry.isDirectory || PreImportSecurityGate.isZipSlipPath(entry.name)) return 0L
        val baseName = entry.name.substringAfterLast('/')
        if (!isSupportedStarDictFile(baseName)) return 0L
        val outFile = File(targetDir, sanitizeFileName(baseName))
        return copyBoundedStream(zis, outFile, MAX_TOTAL_EXTRACT_BYTES - writtenSoFar)
    }

    private fun copySingleFileInto(context: Context, uri: Uri, dest: File) {
        context.contentResolver.openInputStream(uri)?.use { input ->
            copyBoundedStream(input, dest, MAX_TOTAL_EXTRACT_BYTES)
        } ?: error("Could not read selected file")
    }

    private fun copyBoundedStream(
        input: java.io.InputStream,
        dest: File,
        maxBytes: Long,
    ): Long {
        var written = 0L
        FileOutputStream(dest).use { out ->
            val buf = ByteArray(COPY_BUFFER_BYTES)
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                written += read
                check(written <= maxBytes) { "Dictionary archive exceeds 160 MB safety limit" }
                out.write(buf, 0, read)
            }
        }
        return written
    }

    private fun isSupportedStarDictFile(name: String): Boolean {
        val lower = name.lowercase(Locale.ROOT)
        return lower.endsWith(".ifo") ||
            lower.endsWith(".idx") ||
            lower.endsWith(".idx.gz") ||
            lower.endsWith(".dict") ||
            lower.endsWith(".dict.dz") ||
            lower.endsWith(".syn")
    }

    private fun sanitizeFileName(name: String): String =
        name.substringAfterLast('/').replace(Regex("""[^A-Za-z0-9._-]"""), "_")

    private fun resolveFileName(context: Context, uri: Uri): String {
        val queried = runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null,
            )?.use { cursor ->
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (cursor.moveToFirst() && idx >= 0) cursor.getString(idx) else null
            }
        }.getOrNull()
        return queried?.takeIf { it.isNotBlank() }
            ?: uri.lastPathSegment?.substringAfterLast('/')
            ?: "dictionary.zip"
    }

    companion object {
        private const val DICTIONARIES_DIR = "dictionaries"
        private const val DOWNLOAD_USER_AGENT = "CapsaReader/1.0 (FOSS)"
        private const val MAX_SUGGESTIONS = 8
        private const val COPY_BUFFER_BYTES = 16_384
        private const val MAX_DOWNLOAD_ZIP_BYTES = 80L * 1024L * 1024L
        private const val MAX_TOTAL_EXTRACT_BYTES = 160L * 1024L * 1024L
    }
}
