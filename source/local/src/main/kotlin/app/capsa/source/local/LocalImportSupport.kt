package app.capsa.source.local

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import androidx.documentfile.provider.DocumentFile
import app.capsa.core.model.FileFormat
import app.capsa.core.model.MediaType
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import kotlin.math.max
import kotlin.math.roundToInt

internal object LocalImportSupport {
    private const val COPY_BUFFER_SIZE = 16_384
    private const val MAX_COVER_PIXELS = 25_000_000L

    const val MAX_COVER_RAW_BYTES = 20L * 1024L * 1024L
    const val MAX_COVER_DIMENSION_PX = 720
    const val COVER_JPEG_QUALITY = 85

    private val MULTI_SPACE_REGEX = Regex("""\s+""")
    private val NATURAL_CHUNK_REGEX = Regex("""(\d+|\D+)""")

    val naturalComparator = Comparator<String> { a, b ->
        val aChunks = NATURAL_CHUNK_REGEX.findAll(a.lowercase(Locale.ROOT)).map { it.value }.toList()
        val bChunks = NATURAL_CHUNK_REGEX.findAll(b.lowercase(Locale.ROOT)).map { it.value }.toList()
        val limit = minOf(aChunks.size, bChunks.size)
        for (i in 0 until limit) {
            val ac = aChunks[i]
            val bc = bChunks[i]
            val an = ac.toBigIntegerOrNull()
            val bn = bc.toBigIntegerOrNull()
            val cmp = if (an != null && bn != null) an.compareTo(bn) else ac.compareTo(bc)
            if (cmp != 0) return@Comparator cmp
        }
        aChunks.size.compareTo(bChunks.size)
    }

    fun resolveDisplayName(context: Context, uri: Uri): String {
        queryDisplayName(context, uri)?.let { return it }
        DocumentFile.fromSingleUri(context, uri)?.name?.takeIf { it.isNotBlank() }?.let { return it }
        return uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
            ?: "imported_book"
    }

    fun copyUriToFile(context: Context, uri: Uri, dest: File): Long = runCatching {
        val stream = context.contentResolver.openInputStream(uri) ?: return@runCatching 0L
        BufferedInputStream(stream).use { bis ->
            FileOutputStream(dest).use { out ->
                val total = bis.copyTo(out, bufferSize = COPY_BUFFER_SIZE)
                out.flush()
                total
            }
        }
    }.getOrDefault(0L)

    fun moveFileReplacing(source: File, destination: File) {
        destination.parentFile?.mkdirs()
        if (destination.exists()) {
            destination.delete()
        }
        if (source.renameTo(destination)) return
        FileInputStream(source).use { input ->
            FileOutputStream(destination).use { output ->
                input.copyTo(output)
            }
        }
        source.delete()
    }

    fun formatExtension(format: FileFormat): String = when (format) {
        FileFormat.EPUB -> "epub"
        FileFormat.CBZ -> "cbz"
        FileFormat.CBR -> "cbr"
        FileFormat.CB7 -> "cb7"
        FileFormat.PDF -> "pdf"
        FileFormat.STREAM -> "bin"
    }

    fun stripExtension(fileName: String): String {
        val base = fileName.substringBeforeLast('.')
            .replace('_', ' ')
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()
        return base.ifEmpty { fileName }
    }

    fun createSafeXmlPullParser(input: InputStream): XmlPullParser {
        val factory = XmlPullParserFactory.newInstance().apply {
            isNamespaceAware = true
            isValidating = false
            runCatching { setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL, false) }
            runCatching {
                setFeature("http://xml.org/sax/features/external-general-entities", false)
            }
            runCatching {
                setFeature("http://xml.org/sax/features/external-parameter-entities", false)
            }
        }
        return factory.newPullParser().apply {
            setInput(input, null)
        }
    }

    fun readSafeText(parser: XmlPullParser): String? =
        runCatching { parser.nextText() }.getOrNull()

    fun saveSafeCoverThumbnail(imageBytes: ByteArray, targetFile: File): Boolean {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(imageBytes, 0, imageBytes.size, boundsOpts)
        val width = boundsOpts.outWidth
        val height = boundsOpts.outHeight
        if (width <= 0 || height <= 0) return false

        // Image decompression bomb guard: refuse absurdly huge pixel counts
        if (width.toLong() * height.toLong() > MAX_COVER_PIXELS) return false

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = computeCoverSampleSize(width, height)
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        val decoded = BitmapFactory.decodeByteArray(imageBytes, 0, imageBytes.size, decodeOpts)
            ?: return false

        return try {
            writeScaledCover(decoded, targetFile)
            true
        } finally {
            decoded.recycle()
        }
    }

    fun readEntryHeader(zip: ZipFile, entry: ZipEntry, maxBytes: Int): ByteArray {
        val buffer = ByteArray(maxBytes)
        var offset = 0
        zip.getInputStream(entry).use { input ->
            while (offset < maxBytes) {
                val read = input.read(buffer, offset, maxBytes - offset)
                if (read <= 0) break
                offset += read
            }
        }
        return if (offset == maxBytes) buffer else buffer.copyOf(offset)
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? = runCatching {
        context.contentResolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME),
            null,
            null,
            null,
        )?.use { cursor ->
            if (!cursor.moveToFirst()) return@use null
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx < 0) return@use null
            cursor.getString(idx)?.takeIf { it.isNotBlank() }
        }
    }.getOrNull()

    private fun computeCoverSampleSize(width: Int, height: Int): Int {
        var sampleSize = 1
        val doubleMax = MAX_COVER_DIMENSION_PX * 2
        while (max(width / sampleSize, height / sampleSize) > doubleMax) {
            sampleSize *= 2
        }
        return sampleSize
    }

    private fun writeScaledCover(decoded: Bitmap, targetFile: File) {
        targetFile.parentFile?.mkdirs()
        val scaled = scaleCoverIfNeeded(decoded)
        try {
            FileOutputStream(targetFile).use { out ->
                scaled.compress(Bitmap.CompressFormat.JPEG, COVER_JPEG_QUALITY, out)
            }
        } finally {
            if (scaled !== decoded) {
                scaled.recycle()
            }
        }
    }

    private fun scaleCoverIfNeeded(decoded: Bitmap): Bitmap {
        val longest = max(decoded.width, decoded.height)
        if (longest <= MAX_COVER_DIMENSION_PX) return decoded
        val ratio = MAX_COVER_DIMENSION_PX.toFloat() / longest.toFloat()
        val dstW = (decoded.width * ratio).roundToInt().coerceAtLeast(1)
        val dstH = (decoded.height * ratio).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(decoded, dstW, dstH, true)
    }
}

internal data class ExtractedChapter(
    val number: Float?,
    val volume: Float?,
    val title: String,
    val firstPage: Int = 0,
    val pageCount: Int,
    val locator: String?,
    val parentIndex: Int? = null,
)

internal data class ExtractedMetadata(
    val mediaType: MediaType,
    val title: String,
    val authors: List<String> = emptyList(),
    val description: String? = null,
    val tags: List<String> = emptyList(),
    val coverLocalPath: String? = null,
    val pageCount: Int = 0,
    val chapterNumber: Float? = null,
    val volumeNumber: Float? = null,
    val initialChapterLabel: String? = null,
    val chapters: List<ExtractedChapter> = emptyList(),
    /** The file says which volume or chapter it is, so it can join the rest of its series. */
    val isNumbered: Boolean = false,
)
