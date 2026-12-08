package app.capsa.feature.rankings

import app.capsa.core.model.MediaType
import app.capsa.core.model.ReadingStatus
import app.capsa.core.model.Work
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.Locale
import java.util.zip.ZipInputStream

internal const val MAX_RESTORE_BYTES = 64 * 1024 * 1024

private val ZipMagicHeader = listOf<Byte>(0x50, 0x4B, 0x03, 0x04)
private val GzipMagicHeader = listOf<Byte>(0x1F, 0x8B.toByte())

internal fun isGzipHeader(bytes: ByteArray): Boolean =
    bytes.size >= GzipMagicHeader.size &&
        bytes[0] == GzipMagicHeader[0] &&
        bytes[1] == GzipMagicHeader[1]

internal fun readBoundedBytes(input: InputStream, maxBytes: Int): ByteArray {
    val buffer = ByteArrayOutputStream()
    val chunk = ByteArray(8192)
    var total = 0
    var read = input.read(chunk)
    while (read > 0) {
        total += read
        if (total > maxBytes) {
            error("Backup file exceeds maximum safe size (${maxBytes / (1024 * 1024)} MB).")
        }
        buffer.write(chunk, 0, read)
        read = input.read(chunk)
    }
    return buffer.toByteArray()
}

internal fun extractBackupJsonFromBytes(rawBytes: ByteArray): String {
    if (!isZipHeader(rawBytes)) {
        return rawBytes.toString(Charsets.UTF_8)
    }

    var primaryJson: String? = null
    var fallbackJson: String? = null
    ZipInputStream(ByteArrayInputStream(rawBytes)).use { zis ->
        var entry = zis.nextEntry
        while (entry != null && primaryJson == null) {
            val name = entry.name
            if (isUnsafeZipPath(name)) {
                error("Unsafe path detected inside backup archive: $name")
            }
            if (!entry.isDirectory && name.endsWith(".json", ignoreCase = true)) {
                val text = readBoundedBytes(zis, MAX_RESTORE_BYTES).toString(Charsets.UTF_8)
                when {
                    name.endsWith("capsa_backup.json", ignoreCase = true) -> primaryJson = text
                    !name.endsWith("manifest.json", ignoreCase = true) && fallbackJson == null ->
                        fallbackJson = text
                }
            }
            zis.closeEntry()
            entry = if (primaryJson == null) zis.nextEntry else null
        }
    }
    return primaryJson
        ?: fallbackJson
        ?: error("No capsa_backup.json payload found inside archive.")
}

internal fun parseBookCsvToWorks(csvText: String, sourceLabel: String): List<Work> {
    val lines = csvText.lineSequence().filter { it.isNotBlank() }.toList()
    if (lines.size < 2) return emptyList()

    val headers = splitCsvLine(lines.first()).map { it.trim().lowercase(Locale.ROOT) }
    val columns = resolveCsvColumns(headers)

    return lines.drop(1).mapNotNull { line ->
        parseCsvWorkRow(splitCsvLine(line), columns, sourceLabel)
    }
}

internal fun parseMalXmlToWorks(xmlText: String): List<Work> {
    val blockRegex = Regex(
        "<manga>(.*?)</manga>",
        setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE),
    )
    val titleRegex = Regex(
        "<manga_title>(?:<!\\[CDATA\\[)?(.*?)(?:\\]\\]>)?</manga_title>",
        RegexOption.IGNORE_CASE,
    )
    val scoreRegex = Regex("<my_score>(\\d+(?:\\.\\d+)?)</my_score>", RegexOption.IGNORE_CASE)
    val statusRegex = Regex("<my_status>(.*?)</my_status>", RegexOption.IGNORE_CASE)

    return blockRegex.findAll(xmlText).mapNotNull { match ->
        val block = match.groupValues[1]
        val title = titleRegex.find(block)?.groupValues?.get(1)?.trim().orEmpty()
        if (title.isBlank()) return@mapNotNull null

        val score = scoreRegex.find(block)
            ?.groupValues
            ?.get(1)
            ?.toFloatOrNull()
            ?.takeIf { it > 0f }
        val statusText = statusRegex.find(block)
            ?.groupValues
            ?.get(1)
            ?.trim()
            ?.lowercase(Locale.ROOT)
            .orEmpty()
        val status = parseMalStatus(statusText)

        Work(
            mediaType = MediaType.MANGA,
            title = title,
            sortTitle = title,
            status = status,
            personalRating = score?.coerceIn(0f, 10f),
            progressPercent = if (status == ReadingStatus.COMPLETED) 1f else 0f,
            externalSourceLabel = "MyAnimeList",
        )
    }.toList()
}

private data class CsvColumnIndices(
    val title: Int,
    val author: Int,
    val rating: Int,
    val shelf: Int,
)

private fun resolveCsvColumns(headers: List<String>): CsvColumnIndices {
    val titleIdx = headers.indexOfFirst { it == "title" }
    if (titleIdx < 0) error("CSV is missing a 'Title' column.")
    val authorIdx = headers.indexOfFirst { it == "author" || it == "authors" }
    val ratingIdx = headers.indexOfFirst {
        it == "my rating" || it == "star rating" || it == "rating"
    }
    val shelfIdx = headers.indexOfFirst { it == "exclusive shelf" || it == "read status" }
    return CsvColumnIndices(
        title = titleIdx,
        author = authorIdx,
        rating = ratingIdx,
        shelf = shelfIdx,
    )
}

private fun parseCsvWorkRow(
    cols: List<String>,
    columns: CsvColumnIndices,
    sourceLabel: String,
): Work? {
    val title = cols.getOrNull(columns.title)?.trim().orEmpty()
    if (title.isBlank()) return null

    val authors = parseCsvAuthors(cols.getOrNull(columns.author))
    val rating10 = parseCsvRating10(cols.getOrNull(columns.rating))
    val status = parseCsvShelfStatus(cols.getOrNull(columns.shelf))

    return Work(
        mediaType = MediaType.BOOK,
        title = title,
        sortTitle = title,
        authors = authors,
        status = status,
        personalRating = rating10,
        progressPercent = if (status == ReadingStatus.COMPLETED) 1f else 0f,
        externalSourceLabel = sourceLabel,
    )
}

private fun parseCsvAuthors(raw: String?): List<String> =
    raw?.split(",")
        ?.map { it.trim() }
        ?.filter { it.isNotBlank() }
        .orEmpty()

private fun parseCsvRating10(raw: String?): Float? {
    val parsed = raw?.trim()?.toFloatOrNull() ?: return null
    if (parsed <= 0f) return null
    return if (parsed <= 5f) {
        (parsed * 2f).coerceIn(0f, 10f)
    } else {
        parsed.coerceIn(0f, 10f)
    }
}

private fun parseCsvShelfStatus(raw: String?): ReadingStatus {
    val shelf = raw?.trim()?.lowercase(Locale.ROOT).orEmpty()
    return when {
        isCompletedShelf(shelf) -> ReadingStatus.COMPLETED
        shelf.contains("currently") -> ReadingStatus.READING
        shelf.contains("to-read") || shelf.contains("to read") -> ReadingStatus.PLAN_TO_READ
        shelf.contains("dnf") || shelf.contains("drop") -> ReadingStatus.DROPPED
        else -> ReadingStatus.PLAN_TO_READ
    }
}

private fun isCompletedShelf(shelf: String): Boolean {
    val excluded = shelf.contains("to-read") || shelf.contains("currently")
    return shelf.contains("read") && !excluded
}

private fun parseMalStatus(statusText: String): ReadingStatus =
    when {
        statusText.contains("completed") -> ReadingStatus.COMPLETED
        statusText.contains("reading") -> ReadingStatus.READING
        statusText.contains("hold") -> ReadingStatus.ON_HOLD
        statusText.contains("drop") -> ReadingStatus.DROPPED
        else -> ReadingStatus.PLAN_TO_READ
    }

private fun splitCsvLine(line: String): List<String> {
    val result = mutableListOf<String>()
    val current = StringBuilder()
    var inQuotes = false
    var i = 0
    while (i < line.length) {
        val c = line[i]
        when {
            isEscapedQuote(line, i, inQuotes) -> {
                current.append('"')
                i++
            }
            c == '"' -> inQuotes = !inQuotes
            c == ',' && !inQuotes -> {
                result.add(current.toString())
                current.setLength(0)
            }
            else -> current.append(c)
        }
        i++
    }
    result.add(current.toString())
    return result
}

private fun isEscapedQuote(line: String, index: Int, inQuotes: Boolean): Boolean {
    if (!inQuotes || line[index] != '"') return false
    return index + 1 < line.length && line[index + 1] == '"'
}

private fun isZipHeader(rawBytes: ByteArray): Boolean =
    rawBytes.size >= ZipMagicHeader.size &&
        ZipMagicHeader.indices.all { rawBytes[it] == ZipMagicHeader[it] }

private fun isUnsafeZipPath(name: String): Boolean =
    name.contains("..") || name.startsWith("/")
