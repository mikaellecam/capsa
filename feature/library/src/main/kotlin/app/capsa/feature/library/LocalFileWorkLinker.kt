package app.capsa.feature.library

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import app.capsa.core.database.CapsaRepository
import app.capsa.core.model.Chapter
import app.capsa.core.model.FileFormat
import app.capsa.core.model.FindingSeverity
import app.capsa.core.model.SecurityFinding
import app.capsa.core.model.SecurityReport
import app.capsa.core.model.SecurityStatus
import app.capsa.core.model.SourceType
import app.capsa.core.model.UuidV7
import app.capsa.core.model.Work
import app.capsa.core.model.WorkSource
import app.capsa.core.security.PreImportSecurityGate
import app.capsa.source.local.ComicArchiveConverter
import app.capsa.source.local.ComicFileReader
import app.capsa.source.local.EpubMetadataExtractor
import app.capsa.source.local.LibraryFiles
import app.capsa.source.local.LocalFileImporter
import app.capsa.source.local.withPartsAdded
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream

internal suspend fun linkLocalFileToWork(
    context: Context,
    uri: Uri,
    work: Work,
    existingChapterCount: Int,
    repository: CapsaRepository,
): SecurityReport = withContext(Dispatchers.IO) {
    val startMs = System.currentTimeMillis()
    val displayName = resolveDocumentDisplayName(context, uri)
    val stagingDir = File(context.cacheDir, "import_staging").apply { mkdirs() }
    val libraryDir = File(context.filesDir, "library").apply { mkdirs() }

    val sourceId = UuidV7.generate(startMs)
    val tempFile = File(stagingDir, "link_$sourceId.tmp")
    try {
        linkVerifiedFile(context, uri, work, existingChapterCount, repository, tempFile, sourceId, displayName, startMs)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        runCatching { repository.softDeleteSource(sourceId) }
        libraryDir.listFiles { file -> file.nameWithoutExtension == sourceId }?.forEach { it.delete() }
        buildStorageErrorReport(displayName, e.message, startMs)
    } finally {
        tempFile.delete()
    }
}

private suspend fun linkVerifiedFile(
    context: Context,
    uri: Uri,
    work: Work,
    existingChapterCount: Int,
    repository: CapsaRepository,
    tempFile: File,
    sourceId: String,
    displayName: String,
    startMs: Long,
): SecurityReport {
    if (copyUriBytes(context, uri, tempFile) <= 0L) return buildUnreadableUriReport(displayName, startMs)

    val contentHash = LibraryFiles.sha256(tempFile)
    ComicArchiveConverter.convertInPlace(tempFile, displayName, startMs)?.let { return it }

    LibraryFiles.findIdentical(tempFile, repository.getSourcesForWork(work.id))?.let { existing ->
        repository.setMissingContentHash(existing.id, contentHash)
        return LibraryFiles.duplicateReport(displayName, existing, startMs)
    }

    val gateReport = PreImportSecurityGate().verify(inputFile = tempFile, displayName = displayName)
    if (gateReport.status == SecurityStatus.REJECTED) return gateReport

    val format = gateReport.detectedFormat ?: FileFormat.EPUB
    val finalFile = File(File(context.filesDir, "library"), "$sourceId.${fileExtensionFor(format)}")
    moveReplacing(tempFile, finalFile)

    val source = WorkSource(
        id = sourceId,
        workId = work.id,
        sourceType = SourceType.LOCAL_FILE,
        displayName = displayName,
        uriOrRemoteId = uri.toString(),
        format = format,
        localCachePath = finalFile.absolutePath,
        contentHash = contentHash,
        securityStatus = gateReport.status,
        securitySummary = gateReport.summary,
    )
    val linkedReport = gateReport.copy(outputFilePath = finalFile.absolutePath, workId = work.id)
    if (format == FileFormat.CBZ) {
        return linkComic(context, repository, work, source, finalFile) ?: linkedReport
    }

    repository.upsertSource(source)
    if (existingChapterCount == 0) {
        repository.upsertChapters(buildInitialChaptersForLinkedFile(work.id, sourceId, displayName, format, finalFile))
    }
    if (work.hasNoCover()) {
        LocalFileImporter().extractCover(context, format, finalFile, displayName)?.let { cover ->
            repository.getWork(work.id)?.let { repository.upsertWork(it.copy(coverLocalPath = cover)) }
        }
    }
    return linkedReport
}

private fun Work.hasNoCover(): Boolean = coverLocalPath == null && coverRemoteUrl == null

/** Adds the volumes or chapters of a comic. Returns a report only when the title has them already. */
private suspend fun linkComic(
    context: Context,
    repository: CapsaRepository,
    work: Work,
    source: WorkSource,
    file: File,
): SecurityReport? {
    val coversDir = File(context.filesDir, "covers").apply { mkdirs() }
    val comic = ComicFileReader(file, source.displayName, File(coversDir, "${source.id}.jpg"))
    val existing = repository.getChaptersForWork(work.id)
    val sources = repository.getSourcesForWork(work.id)
    // A series followed on a website has one chapter, the one being read: a file is only another way to read it.
    val parts = if (sources.any { it.sourceType == SourceType.WEB }) {
        emptyList()
    } else {
        comic.partsFor(work.id, source.id, source.displayName, existing, sources.mapTo(HashSet()) { it.id })
    }
    if (parts.isEmpty() && existing.size > 1) {
        file.delete()
        comic.coverPath?.let { File(it).delete() }
        return alreadyInTitleReport(source, work)
    }

    repository.upsertSource(source)
    repository.upsertChapters(parts)
    repository.getWork(work.id)?.let { current ->
        val cover = if (current.hasNoCover()) comic.coverPath else null
        if (cover == null) comic.coverPath?.let { File(it).delete() }
        repository.upsertWork(
            current.withPartsAdded(existing, repository.getChaptersForWork(work.id))
                .copy(coverLocalPath = cover ?: current.coverLocalPath),
        )
    }
    return null
}

private fun alreadyInTitleReport(source: WorkSource, work: Work): SecurityReport = SecurityReport(
    fileName = source.displayName,
    detectedFormat = source.format,
    status = source.securityStatus,
    headline = "Already in this title",
    summary = "${work.title} has this volume or chapter with a file of its own, so nothing was added. " +
        "To replace that file, remove it first.",
    workId = work.id,
    isDuplicate = true,
)

private fun buildInitialChaptersForLinkedFile(
    workId: String,
    sourceId: String,
    displayName: String,
    format: FileFormat,
    finalFile: File,
): List<Chapter> {
    val now = System.currentTimeMillis()
    if (format == FileFormat.EPUB) {
        val summaries = EpubMetadataExtractor.extractChapterSummaries(finalFile)
        if (summaries.isNotEmpty()) {
            return summaries.mapIndexed { idx, summary ->
                Chapter(
                    id = UuidV7.generate(now + idx),
                    workId = workId,
                    sourceId = sourceId,
                    number = (idx + 1).toFloat(),
                    title = summary.title,
                    isRead = false,
                    isDownloaded = true,
                    pageCount = summary.pageCount.coerceAtLeast(1),
                    currentPage = 0,
                    progressLocator = summary.locator,
                    updatedAt = now,
                )
            }
        }
    }
    return listOf(
        Chapter(
            id = UuidV7.generate(now),
            workId = workId,
            sourceId = sourceId,
            number = 1f,
            title = "Chapter 1 · ${displayName.substringBeforeLast('.')}",
            isRead = false,
            isDownloaded = true,
            pageCount = 1,
            currentPage = 0,
            updatedAt = now,
        ),
    )
}

private fun fileExtensionFor(format: FileFormat): String = when (format) {
    FileFormat.EPUB -> "epub"
    FileFormat.CBZ -> "cbz"
    FileFormat.CBR -> "cbr"
    FileFormat.CB7 -> "cb7"
    FileFormat.PDF -> "pdf"
    FileFormat.STREAM -> "bin"
}

private fun buildUnreadableUriReport(
    displayName: String,
    startMs: Long,
): SecurityReport = SecurityReport(
    fileName = displayName,
    detectedFormat = null,
    status = SecurityStatus.REJECTED,
    headline = "Blocked · Unable to read selected file",
    summary = "The selected document could not be opened or contained 0 bytes.",
    findings = listOf(
        SecurityFinding(
            code = "UNREADABLE_URI",
            title = "File read failed",
            detail = "Could not copy content from the provided URI.",
            severity = FindingSeverity.BLOCKED,
        ),
    ),
    outputFilePath = null,
    durationMs = System.currentTimeMillis() - startMs,
)

private fun buildStorageErrorReport(
    displayName: String,
    message: String?,
    startMs: Long,
): SecurityReport = SecurityReport(
    fileName = displayName,
    detectedFormat = null,
    status = SecurityStatus.REJECTED,
    headline = "Blocked · Failed to store file",
    summary = message ?: "Could not save file to local storage.",
    durationMs = System.currentTimeMillis() - startMs,
)

private fun resolveDocumentDisplayName(context: Context, uri: Uri): String {
    val queriedName = runCatching { queryOpenableDisplayName(context, uri) }.getOrNull()
    if (!queriedName.isNullOrBlank()) return queriedName
    return uri.lastPathSegment
        ?.substringAfterLast('/')
        ?.takeIf { it.isNotBlank() }
        ?: "linked_file"
}

private fun queryOpenableDisplayName(context: Context, uri: Uri): String? =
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

private fun copyUriBytes(context: Context, uri: Uri, dest: File): Long =
    runCatching {
        context.contentResolver.openInputStream(uri)?.use { input ->
            copyStreamToFile(input, dest)
        } ?: 0L
    }.getOrDefault(0L)

private fun copyStreamToFile(input: InputStream, dest: File): Long =
    BufferedInputStream(input).use { bis ->
        FileOutputStream(dest).use { out ->
            val buffer = ByteArray(16_384)
            var total = 0L
            var read = bis.read(buffer)
            while (read > 0) {
                out.write(buffer, 0, read)
                total += read
                read = bis.read(buffer)
            }
            out.flush()
            total
        }
    }

private fun moveReplacing(source: File, destination: File) {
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
