package app.capsa.feature.reader.book

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt
import kotlin.math.sqrt
import android.graphics.Color as AndroidColor

/**
 * Strictly static PDF page renderer wrapping Android's [PdfRenderer].
 *
 * Zero PDF JavaScript execution, mutex-serialized single-page access, and safe pixel-area
 * bounds scaling to prevent bitmap OOM errors on oversized pages.
 */
class StaticPdfRenderer private constructor(
    private val descriptor: ParcelFileDescriptor,
    private val renderer: PdfRenderer,
    val documentTitle: String,
) : AutoCloseable {

    private val renderMutex = Mutex()

    val pageCount: Int
        get() = renderer.pageCount

    suspend fun renderPage(pageIndex: Int, targetWidthPx: Int): Bitmap? =
        withContext(Dispatchers.IO) {
            if (pageCount <= 0) return@withContext null
            val safeIndex = pageIndex.coerceIn(0, pageCount - 1)

            renderMutex.withLock {
                runCatching {
                    renderer.openPage(safeIndex).use { page ->
                        renderSinglePage(page, targetWidthPx)
                    }
                }.getOrNull()
            }
        }

    override fun close() {
        runCatching { renderer.close() }
        runCatching { descriptor.close() }
    }

    private fun renderSinglePage(page: PdfRenderer.Page, targetWidthPx: Int): Bitmap {
        val pageWidth = page.width.coerceAtLeast(1)
        val pageHeight = page.height.coerceAtLeast(1)

        val desiredWidth = targetWidthPx.coerceIn(360, MAX_BITMAP_DIMENSION_PX)
        val scale = desiredWidth.toFloat() / pageWidth.toFloat()

        var outWidth = (pageWidth * scale).roundToInt().coerceIn(1, MAX_BITMAP_DIMENSION_PX)
        var outHeight = (pageHeight * scale).roundToInt().coerceIn(1, MAX_BITMAP_DIMENSION_PX)

        val pixelArea = outWidth.toLong() * outHeight.toLong()
        if (pixelArea > MAX_BITMAP_PIXELS) {
            val areaFactor = sqrt(MAX_BITMAP_PIXELS.toDouble() / pixelArea.toDouble())
            outWidth = (outWidth * areaFactor).roundToInt().coerceAtLeast(1)
            outHeight = (outHeight * areaFactor).roundToInt().coerceAtLeast(1)
        }

        val bitmap = Bitmap.createBitmap(outWidth, outHeight, Bitmap.Config.ARGB_8888)
        Canvas(bitmap).drawColor(AndroidColor.WHITE)
        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
        return bitmap
    }

    companion object {
        private const val MAX_BITMAP_DIMENSION_PX = 2048
        private const val MAX_BITMAP_PIXELS = 4_500_000L

        suspend fun openFromPathOrUri(
            context: Context,
            pathOrUri: String,
            fallbackTitle: String,
        ): StaticPdfRenderer? = withContext(Dispatchers.IO) {
            if (pathOrUri.isBlank() || pathOrUri.startsWith("sample://")) return@withContext null

            val pfd = openDescriptor(context, pathOrUri) ?: return@withContext null
            runCatching {
                val renderer = PdfRenderer(pfd)
                StaticPdfRenderer(
                    descriptor = pfd,
                    renderer = renderer,
                    documentTitle = fallbackTitle.ifBlank { "PDF Document" },
                )
            }.onFailure {
                runCatching { pfd.close() }
            }.getOrNull()
        }

        private fun openDescriptor(
            context: Context,
            pathOrUri: String,
        ): ParcelFileDescriptor? = runCatching {
            when {
                pathOrUri.startsWith("content://") -> {
                    context.contentResolver.openFileDescriptor(Uri.parse(pathOrUri), "r")
                }
                pathOrUri.startsWith("file://") -> {
                    val file = Uri.parse(pathOrUri).path?.let { File(it) }
                    file?.takeIf { it.exists() }?.let {
                        ParcelFileDescriptor.open(it, ParcelFileDescriptor.MODE_READ_ONLY)
                    }
                }
                else -> {
                    val file = File(pathOrUri)
                    file.takeIf { it.exists() }?.let {
                        ParcelFileDescriptor.open(it, ParcelFileDescriptor.MODE_READ_ONLY)
                    }
                }
            }
        }.getOrNull()
    }
}
