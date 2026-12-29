package app.capsa.feature.reader.image

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Rect
import android.os.Build
import java.io.InputStream
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/**
 * Bitmap bounds inspection, GPU-safe vertical tiling (`BitmapRegionDecoder`), fallback slicing,
 * and monochrome border auto-cropping for local comic/webtoon image decoding.
 */
internal object ImageTilingDecoder {
    private const val MIN_CROP_DIMENSION_PX = 64
    private const val LIGHT_MARGIN_THRESHOLD = 210
    private const val DARK_MARGIN_THRESHOLD = 40
    private const val MARGIN_LUMINANCE_TOLERANCE = 28

    fun decodePageBitmap(
        bytes: ByteArray,
        format: ComicImageFormat,
        maxDimensionPx: Int,
        autoCrop: Boolean,
    ): Bitmap? {
        val bounds = decodeBounds(bytes) ?: return null
        // Same budget as archive indexing: every listed page must decode, subsampled to maxDimensionPx.
        if (!isWithinStripPixelBudget(bounds.first, bounds.second, format)) return null

        val longestSide = max(bounds.first, bounds.second)
        val options = BitmapFactory.Options().apply {
            inPreferredConfig = Bitmap.Config.ARGB_8888
            if (longestSide > maxDimensionPx) {
                inSampleSize = computePageInSampleSize(longestSide, maxDimensionPx)
                // The density ratio makes BitmapFactory scale the sampled page down to exactly maxDimensionPx.
                inDensity = ceil(longestSide.toDouble() / inSampleSize).toInt()
                inTargetDensity = maxDimensionPx
            }
        }
        val decoded = runCatching {
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
        }.getOrNull() ?: return null

        if (!autoCrop) return decoded
        val cropped = autoCropBitmap(decoded)
        if (cropped !== decoded) decoded.recycle()
        return cropped
    }

    fun decodeTileBitmap(
        tile: ComicStripTile,
        targetWidthPx: Int,
        regionPool: TiledRegionDecoderPool,
        bytesProvider: () -> ByteArray?,
    ): Bitmap? {
        if (!isWithinStripPixelBudget(tile.sourceWidth, tile.sourceHeight, tile.format)) return null

        val rect = Rect(
            0,
            tile.cropTop.coerceIn(0, (tile.sourceHeight - 1).coerceAtLeast(0)),
            tile.sourceWidth.coerceAtLeast(1),
            tile.cropBottom.coerceIn(1, tile.sourceHeight.coerceAtLeast(1)),
        )
        if (rect.width() <= 0 || rect.height() <= 0) return null

        val preferredConfig = if (tile.format == ComicImageFormat.JPEG) {
            Bitmap.Config.RGB_565
        } else {
            Bitmap.Config.ARGB_8888
        }
        val options = BitmapFactory.Options().apply {
            inSampleSize = computeTileInSampleSize(
                srcWidth = rect.width(),
                srcHeight = rect.height(),
                targetWidth = targetWidthPx,
                maxTexturePx = ComicArchivePageSource.MAX_GPU_TEXTURE_PX,
            )
            inPreferredConfig = preferredConfig
        }
        val isSingleFullTile = rect.top == 0 && rect.bottom >= tile.sourceHeight
        if (isSingleFullTile) {
            val bytes = bytesProvider() ?: return null
            return runCatching {
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
            }.getOrNull()
        }

        val regionBitmap = if (supportsRegionDecoding(tile.format)) {
            regionPool.decodeRegion(
                entryName = tile.entryName,
                rect = rect,
                options = options,
                bytesProvider = bytesProvider,
            )
        } else {
            null
        }
        if (regionBitmap != null) return regionBitmap

        val bytes = bytesProvider() ?: return null
        return decodeRegionOrFallback(bytes, rect, tile.sourceWidth, tile.sourceHeight, options)
    }

    fun decodeBoundsFromStream(stream: InputStream): Pair<Int, Int>? {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeStream(stream, null, options)
        return if (options.outWidth > 0 && options.outHeight > 0) {
            options.outWidth to options.outHeight
        } else {
            null
        }
    }

    fun decodeBounds(bytes: ByteArray): Pair<Int, Int>? {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
        return if (options.outWidth > 0 && options.outHeight > 0) {
            options.outWidth to options.outHeight
        } else {
            null
        }
    }

    /** A format that is not known yet gets the benefit of the doubt: it is checked again once the image is loaded. */
    fun supportsRegionDecoding(format: ComicImageFormat?): Boolean = when (format) {
        ComicImageFormat.JPEG,
        ComicImageFormat.PNG,
        ComicImageFormat.WEBP,
        null,
        -> true
        ComicImageFormat.GIF,
        ComicImageFormat.AVIF,
        -> false
    }

    fun isWithinPixelBudget(width: Int, height: Int): Boolean {
        if (width <= 0 || height <= 0) return false
        val totalPixels = width.toLong() * height.toLong()
        return totalPixels in 1L..ComicArchivePageSource.MAX_IMAGE_PIXELS
    }

    /**
     * Allows ultra-tall stitched Webtoon strips (e.g., 1440×60,000px) when the format supports
     * streaming region decoding (`BitmapRegionDecoder`), because only one GPU-safe band is ever
     * decoded into RAM at a time. Non-region-decodable formats keep the strict 32MP guard.
     */
    fun isWithinStripPixelBudget(width: Int, height: Int, format: ComicImageFormat?): Boolean {
        if (width <= 0 || height <= 0) return false
        if (isWithinPixelBudget(width, height)) return true
        if (!supportsRegionDecoding(format)) return false
        if (width > ComicArchivePageSource.MAX_TALL_STRIP_WIDTH_PX) return false
        if (height > ComicArchivePageSource.MAX_TALL_STRIP_HEIGHT_PX) return false
        val totalPixels = width.toLong() * height.toLong()
        return totalPixels in 1L..ComicArchivePageSource.MAX_TALL_STRIP_PIXELS
    }

    fun buildVerticalTiles(
        pageIndex: Int,
        entryName: String,
        format: ComicImageFormat?,
        width: Int,
        height: Int,
    ): List<ComicStripTile> {
        if (height <= ComicArchivePageSource.MAX_GPU_TEXTURE_PX) {
            return listOf(
                ComicStripTile(
                    id = "$pageIndex:0:$entryName",
                    pageIndex = pageIndex,
                    tileIndex = 0,
                    entryName = entryName,
                    format = format,
                    sourceWidth = width,
                    sourceHeight = height,
                    cropTop = 0,
                    cropBottom = height,
                ),
            )
        }
        val tileCount = computeBalancedTileCount(height)
        val baseHeight = height / tileCount
        val remainder = height % tileCount
        val tiles = ArrayList<ComicStripTile>(tileCount)
        var top = 0
        for (tileIdx in 0 until tileCount) {
            val sliceHeight = baseHeight + if (tileIdx < remainder) 1 else 0
            val bottom = min(top + sliceHeight, height)
            tiles += ComicStripTile(
                id = "$pageIndex:$tileIdx:$entryName",
                pageIndex = pageIndex,
                tileIndex = tileIdx,
                entryName = entryName,
                format = format,
                sourceWidth = width,
                sourceHeight = height,
                cropTop = top,
                cropBottom = bottom,
            )
            top = bottom
        }
        return tiles
    }

    internal fun computeBalancedTileCount(height: Int): Int {
        val targetHeight = ComicArchivePageSource.TARGET_TILE_HEIGHT_PX
        val maxBalancedHeight = ComicArchivePageSource.MAX_BALANCED_TILE_HEIGHT_PX
        val minByMax = ceil(height.toDouble() / maxBalancedHeight.toDouble()).toInt().coerceAtLeast(1)
        val ideal = ceil(height.toDouble() / targetHeight.toDouble()).toInt().coerceAtLeast(1)
        val candidate = if (ideal > 1 && height <= (ideal - 1) * maxBalancedHeight) {
            ideal - 1
        } else {
            ideal
        }
        return max(minByMax, candidate)
    }

    /** Largest power of 2 that keeps the page at or above [maxDimensionPx], so it is only ever scaled down after. */
    internal fun computePageInSampleSize(longestSide: Int, maxDimensionPx: Int): Int {
        var sampleSize = 1
        while (longestSide / (sampleSize * 2) >= maxDimensionPx) {
            sampleSize *= 2
        }
        return sampleSize
    }

    /**
     * Computes a sharpness-preserving power-of-2 [BitmapFactory.Options.inSampleSize] for a tile:
     * keeps decoded width >= [targetWidth] so the GPU never upscales blurry art, while strictly
     * clamping both dimensions to <= [maxTexturePx] to prevent GPU texture upload failures.
     */
    internal fun computeTileInSampleSize(
        srcWidth: Int,
        srcHeight: Int,
        targetWidth: Int,
        maxTexturePx: Int,
    ): Int {
        val safeTargetW = targetWidth.coerceAtLeast(1)
        val safeMaxTex = maxTexturePx.coerceAtLeast(256)
        var sampleSize = 1
        while ((srcWidth / sampleSize) > safeMaxTex || (srcHeight / sampleSize) > safeMaxTex) {
            sampleSize *= 2
        }
        while ((srcWidth / (sampleSize * 2)) >= safeTargetW) {
            sampleSize *= 2
        }
        return sampleSize
    }

    fun autoCropBitmap(source: Bitmap): Bitmap {
        if (source.width < MIN_CROP_DIMENSION_PX || source.height < MIN_CROP_DIMENSION_PX) {
            return source
        }
        val cornerLum = averageCornerLuminance(source)
        val isMarginCandidate = cornerLum >= LIGHT_MARGIN_THRESHOLD || cornerLum <= DARK_MARGIN_THRESHOLD
        if (!isMarginCandidate) return source

        val cropRect = computeCropRect(source, cornerLum) ?: return source
        return runCatching {
            Bitmap.createBitmap(source, cropRect.left, cropRect.top, cropRect.width(), cropRect.height())
        }.getOrDefault(source)
    }

    private fun decodeRegionOrFallback(
        bytes: ByteArray,
        rect: Rect,
        fullWidth: Int,
        fullHeight: Int,
        options: BitmapFactory.Options,
    ): Bitmap? {
        val regionBitmap = runCatching {
            val decoder = createRegionDecoder(bytes)
            try {
                decoder?.decodeRegion(rect, options)
            } finally {
                decoder?.recycle()
            }
        }.getOrNull()
        return regionBitmap ?: decodeFullAndSliceFallback(bytes, rect, fullWidth, fullHeight, options)
    }

    private fun decodeFullAndSliceFallback(
        bytes: ByteArray,
        rect: Rect,
        fullWidth: Int,
        fullHeight: Int,
        options: BitmapFactory.Options,
    ): Bitmap? {
        val maxTex = ComicArchivePageSource.MAX_GPU_TEXTURE_PX
        val fallbackSample = computeInSampleSize(fullWidth, fullHeight, maxTex, maxTex)
        val fullOptions = BitmapFactory.Options().apply {
            inSampleSize = max(options.inSampleSize, fallbackSample)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val fullBitmap = runCatching {
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, fullOptions)
        }.getOrNull() ?: return null

        val scaleY = fullBitmap.height.toFloat() / fullHeight.toFloat()
        val maxTop = (fullBitmap.height - 1).coerceAtLeast(0)
        val topPx = (rect.top * scaleY).toInt().coerceIn(0, maxTop)
        val bottomPx = (rect.bottom * scaleY).toInt().coerceIn(topPx + 1, fullBitmap.height)
        val sliceHeight = (bottomPx - topPx).coerceAtLeast(1)

        return runCatching {
            val sliced = Bitmap.createBitmap(fullBitmap, 0, topPx, fullBitmap.width, sliceHeight)
            if (sliced !== fullBitmap) fullBitmap.recycle()
            sliced
        }.getOrElse { fullBitmap }
    }

    private fun computeCropRect(source: Bitmap, cornerLum: Int): Rect? {
        val w = source.width
        val h = source.height
        val rowStep = max(1, h / 160)
        val colStep = max(1, w / 160)

        val top = scanVerticalMargin(source, 0, (h * 0.22f).toInt(), rowStep, colStep, cornerLum)
        val bottom = scanVerticalMargin(source, h - 1, (h * 0.78f).toInt(), -rowStep, colStep, cornerLum)
        val left = scanHorizontalMargin(source, 0, (w * 0.22f).toInt(), colStep, top..bottom, rowStep, cornerLum)
        val right = scanHorizontalMargin(source, w - 1, (w * 0.78f).toInt(), -colStep, top..bottom, rowStep, cornerLum)

        val padX = max(2, (w * 0.006f).toInt())
        val padY = max(2, (h * 0.006f).toInt())
        val cropLeft = (left - padX).coerceAtLeast(0)
        val cropTop = (top - padY).coerceAtLeast(0)
        val cropRight = (right + padX).coerceAtMost(w)
        val cropBottom = (bottom + padY).coerceAtMost(h)
        val cropW = cropRight - cropLeft
        val cropH = cropBottom - cropTop

        val removedMeaningful = cropW < (w * 0.96f) || cropH < (h * 0.96f)
        val preservedSafe = cropW >= (w * 0.55f) && cropH >= (h * 0.55f)
        return if (removedMeaningful && preservedSafe) Rect(cropLeft, cropTop, cropRight, cropBottom) else null
    }

    private fun scanVerticalMargin(
        source: Bitmap,
        startY: Int,
        limitY: Int,
        stepY: Int,
        colStep: Int,
        cornerLum: Int,
    ): Int {
        var y = startY
        while (inScanRange(y, limitY, stepY) && isRowMargin(source, y, colStep, cornerLum)) {
            y += stepY
        }
        return y
    }

    private fun scanHorizontalMargin(
        source: Bitmap,
        startX: Int,
        limitX: Int,
        stepX: Int,
        yRange: IntRange,
        rowStep: Int,
        cornerLum: Int,
    ): Int {
        var x = startX
        while (inScanRange(x, limitX, stepX) && isColMargin(source, x, yRange, rowStep, cornerLum)) {
            x += stepX
        }
        return x
    }

    private fun inScanRange(current: Int, limit: Int, step: Int): Boolean {
        return if (step > 0) current < limit else current > limit
    }

    private fun isRowMargin(source: Bitmap, y: Int, colStep: Int, cornerLum: Int): Boolean {
        var nonMargin = 0
        var samples = 0
        var x = 0
        while (x < source.width) {
            samples++
            if (!isMarginPixel(source.getPixel(x, y), cornerLum)) {
                nonMargin++
                if (nonMargin > max(2, samples / 40)) return false
            }
            x += colStep
        }
        return true
    }

    private fun isColMargin(
        source: Bitmap,
        x: Int,
        yRange: IntRange,
        rowStep: Int,
        cornerLum: Int,
    ): Boolean {
        var nonMargin = 0
        var samples = 0
        var y = yRange.first
        while (y < yRange.last) {
            samples++
            if (!isMarginPixel(source.getPixel(x, y), cornerLum)) {
                nonMargin++
                if (nonMargin > max(2, samples / 40)) return false
            }
            y += rowStep
        }
        return true
    }

    private fun averageCornerLuminance(source: Bitmap): Int {
        val w = source.width
        val h = source.height
        val total = luminance(source.getPixel(2, 2)) +
            luminance(source.getPixel(w - 3, 2)) +
            luminance(source.getPixel(2, h - 3)) +
            luminance(source.getPixel(w - 3, h - 3))
        return total / 4
    }

    private fun isMarginPixel(pixel: Int, cornerLum: Int): Boolean =
        abs(luminance(pixel) - cornerLum) <= MARGIN_LUMINANCE_TOLERANCE

    private fun luminance(argb: Int): Int {
        val r = (argb shr 16) and 0xFF
        val g = (argb shr 8) and 0xFF
        val b = argb and 0xFF
        return (299 * r + 587 * g + 114 * b) / 1000
    }

    private fun computeInSampleSize(
        srcWidth: Int,
        srcHeight: Int,
        maxWidth: Int,
        maxHeight: Int,
    ): Int {
        var sampleSize = 1
        while ((srcWidth / sampleSize) > maxWidth || (srcHeight / sampleSize) > maxHeight) {
            sampleSize *= 2
        }
        return sampleSize
    }

    private fun createRegionDecoder(bytes: ByteArray): BitmapRegionDecoder? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            BitmapRegionDecoder.newInstance(bytes, 0, bytes.size)
        } else {
            @Suppress("DEPRECATION")
            BitmapRegionDecoder.newInstance(bytes, 0, bytes.size, false)
        }
    }
}
