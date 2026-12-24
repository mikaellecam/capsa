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
import app.capsa.source.local.EpubMetadataExtractor
import app.capsa.source.local.LibraryFiles
import app.capsa.source.local.LocalFileImporter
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

    ComicArchiveConverter.convertInPlace(tempFile, displayName, startMs)?.let { return it }

    LibraryFiles.findIdentical(tempFile, repository.getSourcesForWork(work.id))?.let { existing ->
        return LibraryFiles.duplicateReport(displayName, existing, startMs)
    }

    val gateReport = PreImportSecurityGate().verify(inputFile = tempFile, displayName = displayName)
    if (gateReport.status == SecurityStatus.REJECTED) return gateReport

    val format = gateReport.detectedFormat ?: FileFormat.EPUB
    val finalFile = File(File(context.filesDir, "library"), "$sourceId.${fileExtensionFor(format)}")
    moveReplacing(tempFile, finalFile)

    persistLinkedSource(
        repository = repository,
        work = work,
        sourceId = sourceId,
        displayName = displayName,
        uri = uri,
        format = format,
        finalFile = finalFile,
        gateReport = gateReport,
        existingChapterCount = existingChapterCount,
    )
    if (work.coverLocalPath == null && work.coverRemoteUrl == null) {
        LocalFileImporter().extractCover(context, format, finalFile, displayName)?.let { cover ->
            repository.getWork(work.id)?.let { repository.upsertWork(it.copy(coverLocalPath = cover)) }
        }
    }
    return gateReport.copy(outputFilePath = finalFile.absolutePath, workId = work.id)
}

private suspend fun persistLinkedSource(
    repository: CapsaRepository,
    work: Work,
    sourceId: String,
    displayName: String,
    uri: Uri,
    format: FileFormat,
    finalFile: File,
    gateReport: SecurityReport,
    existingChapterCount: Int,
) {
    val now = System.currentTimeMillis()
    val newSource = WorkSource(
        id = sourceId,
        workId = work.id,
        sourceType = SourceType.LOCAL_FILE,
        displayName = displayName,
        uriOrRemoteId = uri.toString(),
        format = format,
        localCachePath = finalFile.absolutePath,
        securityStatus = gateReport.status,
        securitySummary = gateReport.summary,
        updatedAt = now,
    )
    repository.upsertSource(newSource)

    if (existingChapterCount == 0) {
        val chaptersToInsert = buildInitialChaptersForLinkedFile(
            workId = work.id,
            sourceId = sourceId,
            displayName = displayName,
            format = format,
            finalFile = finalFile,
            now = now,
        )
        repository.upsertChapters(chaptersToInsert)
    }
}

private fun buildInitialChaptersForLinkedFile(
    workId: String,
    sourceId: String,
    displayName: String,
    format: FileFormat,
    finalFile: File,
    now: Long,
): List<Chapter> {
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
