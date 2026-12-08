package app.capsa.source.local

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import app.capsa.core.database.CapsaRepository
import app.capsa.core.model.Chapter
import app.capsa.core.model.FileFormat
import app.capsa.core.model.FindingSeverity
import app.capsa.core.model.MediaType
import app.capsa.core.model.ReadingStatus
import app.capsa.core.model.SecurityFinding
import app.capsa.core.model.SecurityReport
import app.capsa.core.model.SecurityStatus
import app.capsa.core.model.SourceType
import app.capsa.core.model.UuidV7
import app.capsa.core.model.Work
import app.capsa.core.model.WorkSource
import app.capsa.core.security.PreImportSecurityGate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

class LocalFileImporter(
    private val securityGate: PreImportSecurityGate = PreImportSecurityGate(),
) {
    suspend fun importUri(
        context: Context,
        uri: Uri,
        repository: CapsaRepository,
    ): SecurityReport = withContext(Dispatchers.IO) {
        val startMs = System.currentTimeMillis()
        val displayName = LocalImportSupport.resolveDisplayName(context, uri)
        val workspace = prepareImportWorkspace(context, startMs)

        val copiedBytes = LocalImportSupport.copyUriToFile(context, uri, workspace.tempFile)
        if (copiedBytes <= 0L) {
            workspace.cleanupTempFiles()
            return@withContext buildUnreadableReport(displayName, startMs)
        }

        val gateReport = securityGate.verifyAndSanitize(
            inputFile = workspace.tempFile,
            displayName = displayName,
            sanitizedOutputFile = workspace.sanitizedCandidate,
        )
        if (gateReport.status == SecurityStatus.REJECTED) {
            workspace.cleanupTempFiles()
            return@withContext gateReport
        }

        val format = gateReport.detectedFormat ?: FileFormat.EPUB
        val finalLibraryFile = when (val storeResult = persistVerifiedFile(workspace, format)) {
            is StoreResult.Stored -> storeResult.file
            is StoreResult.Failed -> {
                return@withContext buildStorageErrorReport(
                    displayName = displayName,
                    format = format,
                    errorMessage = storeResult.errorMessage,
                    startMs = startMs,
                )
            }
        }

        val finalReport = gateReport.copy(outputFilePath = finalLibraryFile.absolutePath)
        val coverTargetFile = File(workspace.coversDir, "${workspace.workId}.jpg")
        val extracted = extractMetadata(format, finalLibraryFile, displayName, coverTargetFile)

        persistWorkRecord(
            repository = repository,
            workId = workspace.workId,
            uri = uri,
            displayName = displayName,
            format = format,
            finalLibraryFile = finalLibraryFile,
            finalReport = finalReport,
            extracted = extracted,
        )
        finalReport
    }

    suspend fun importSafFolder(
        context: Context,
        treeUri: Uri,
        repository: CapsaRepository,
    ): List<SecurityReport> = withContext(Dispatchers.IO) {
        val root = DocumentFile.fromTreeUri(context, treeUri) ?: return@withContext emptyList()
        val discovered = mutableListOf<DocumentFile>()
        collectSupportedFiles(root, discovered, depth = 0)

        discovered
            .sortedWith(compareBy(LocalImportSupport.naturalComparator) { it.name.orEmpty() })
            .map { doc -> importUri(context, doc.uri, repository) }
    }

    internal fun parseComicFilename(fileName: String): ParsedComicFilename =
        ComicPdfMetadataExtractor.parseComicFilename(fileName)

    private fun prepareImportWorkspace(context: Context, startMs: Long): ImportWorkspace {
        val stagingDir = File(context.cacheDir, "import_staging").apply { mkdirs() }
        val libraryDir = File(context.filesDir, "library").apply { mkdirs() }
        val coversDir = File(context.filesDir, "covers").apply { mkdirs() }
        val workId = UuidV7.generate(startMs)
        return ImportWorkspace(
            workId = workId,
            libraryDir = libraryDir,
            coversDir = coversDir,
            tempFile = File(stagingDir, "stage_$workId.tmp"),
            sanitizedCandidate = File(libraryDir, "${workId}_sanitized.epub"),
        )
    }

    private fun persistVerifiedFile(
        workspace: ImportWorkspace,
        format: FileFormat,
    ): StoreResult {
        val extension = LocalImportSupport.formatExtension(format)
        val finalLibraryFile = File(workspace.libraryDir, "${workspace.workId}.$extension")
        return try {
            val useSanitized = workspace.sanitizedCandidate.exists() &&
                workspace.sanitizedCandidate.length() > 0L
            if (useSanitized) {
                LocalImportSupport.moveFileReplacing(workspace.sanitizedCandidate, finalLibraryFile)
                workspace.tempFile.delete()
            } else {
                workspace.sanitizedCandidate.delete()
                LocalImportSupport.moveFileReplacing(workspace.tempFile, finalLibraryFile)
            }
            StoreResult.Stored(finalLibraryFile)
        } catch (e: Exception) {
            workspace.cleanupTempFiles()
            finalLibraryFile.delete()
            StoreResult.Failed(e.message)
        }
    }

    private fun extractMetadata(
        format: FileFormat,
        libraryFile: File,
        displayName: String,
        coverTargetFile: File,
    ): ExtractedMetadata = when (format) {
        FileFormat.EPUB -> EpubMetadataExtractor.extract(libraryFile, displayName, coverTargetFile)
        FileFormat.CBZ -> ComicPdfMetadataExtractor.extractCbz(
            cbzFile = libraryFile,
            displayName = displayName,
            coverTargetFile = coverTargetFile,
        )
        FileFormat.PDF -> ComicPdfMetadataExtractor.extractPdf(
            pdfFile = libraryFile,
            displayName = displayName,
            coverTargetFile = coverTargetFile,
        )
        FileFormat.CBR, FileFormat.CB7 -> ComicPdfMetadataExtractor.extractGenericComic(displayName)
        FileFormat.STREAM -> ExtractedMetadata(
            mediaType = MediaType.BOOK,
            title = LocalImportSupport.stripExtension(displayName),
        )
    }

    private suspend fun persistWorkRecord(
        repository: CapsaRepository,
        workId: String,
        uri: Uri,
        displayName: String,
        format: FileFormat,
        finalLibraryFile: File,
        finalReport: SecurityReport,
        extracted: ExtractedMetadata,
    ) {
        val now = System.currentTimeMillis()
        val sourceId = UuidV7.generate(now)
        val resolvedTitle = extracted.title.ifBlank { LocalImportSupport.stripExtension(displayName) }

        val work = Work(
            id = workId,
            mediaType = extracted.mediaType,
            title = resolvedTitle,
            sortTitle = resolvedTitle,
            authors = extracted.authors,
            description = extracted.description,
            tags = extracted.tags,
            coverLocalPath = extracted.coverLocalPath,
            status = ReadingStatus.READING,
            progressPercent = 0f,
            currentChapterLabel = extracted.initialChapterLabel,
            externalSourceLabel = "Local Storage",
            updatedAt = now,
        )

        val source = WorkSource(
            id = sourceId,
            workId = workId,
            sourceType = SourceType.LOCAL_FILE,
            displayName = displayName,
            uriOrRemoteId = uri.toString(),
            format = format,
            localCachePath = finalLibraryFile.absolutePath,
            securityStatus = finalReport.status,
            securitySummary = finalReport.summary,
            updatedAt = now,
        )

        val chapters = buildChapters(workId, sourceId, extracted, now)
        repository.upsertWork(work)
        repository.upsertSource(source)
        repository.upsertChapters(chapters)
    }

    private fun buildChapters(
        workId: String,
        sourceId: String,
        extracted: ExtractedMetadata,
        now: Long,
    ): List<Chapter> {
        if (extracted.chapters.isNotEmpty()) {
            return extracted.chapters.map { ch ->
                Chapter(
                    id = UuidV7.generate(now),
                    workId = workId,
                    sourceId = sourceId,
                    number = ch.number,
                    volume = ch.volume,
                    title = ch.title,
                    isRead = false,
                    isDownloaded = true,
                    pageCount = ch.pageCount,
                    currentPage = 0,
                    progressLocator = ch.locator,
                    updatedAt = now,
                )
            }
        }
        return listOf(
            Chapter(
                id = UuidV7.generate(now),
                workId = workId,
                sourceId = sourceId,
                number = extracted.chapterNumber ?: 1f,
                volume = extracted.volumeNumber,
                title = extracted.initialChapterLabel ?: extracted.title,
                isRead = false,
                isDownloaded = true,
                pageCount = extracted.pageCount,
                currentPage = 0,
                updatedAt = now,
            ),
        )
    }

    private fun buildUnreadableReport(displayName: String, startMs: Long): SecurityReport =
        SecurityReport(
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
        format: FileFormat,
        errorMessage: String?,
        startMs: Long,
    ): SecurityReport = SecurityReport(
        fileName = displayName,
        detectedFormat = format,
        status = SecurityStatus.REJECTED,
        headline = "Blocked · Failed to store imported file",
        summary = errorMessage ?: "Could not save verified file to local library storage.",
        findings = listOf(
            SecurityFinding(
                code = "STORAGE_WRITE_ERROR",
                title = "Storage write failed",
                detail = errorMessage ?: "I/O error while saving library file.",
                severity = FindingSeverity.BLOCKED,
            ),
        ),
        outputFilePath = null,
        durationMs = System.currentTimeMillis() - startMs,
    )

    private fun collectSupportedFiles(
        dir: DocumentFile,
        out: MutableList<DocumentFile>,
        depth: Int,
    ) {
        if (depth > MAX_FOLDER_SCAN_DEPTH || out.size >= MAX_FOLDER_SCAN_FILES) return
        val children = runCatching { dir.listFiles() }.getOrDefault(emptyArray())
        for (child in children) {
            if (out.size >= MAX_FOLDER_SCAN_FILES) break
            if (child.isDirectory) {
                collectSupportedFiles(child, out, depth + 1)
            } else if (isSupportedDocument(child)) {
                out.add(child)
            }
        }
    }

    private fun isSupportedDocument(child: DocumentFile): Boolean {
        if (!child.isFile) return false
        val name = child.name?.lowercase(Locale.ROOT) ?: return false
        val ext = name.substringAfterLast('.', missingDelimiterValue = "")
        return ext in SUPPORTED_FOLDER_EXTENSIONS
    }

    private data class ImportWorkspace(
        val workId: String,
        val libraryDir: File,
        val coversDir: File,
        val tempFile: File,
        val sanitizedCandidate: File,
    ) {
        fun cleanupTempFiles() {
            tempFile.delete()
            sanitizedCandidate.delete()
        }
    }

    private sealed interface StoreResult {
        data class Stored(val file: File) : StoreResult
        data class Failed(val errorMessage: String?) : StoreResult
    }

    companion object {
        private val SUPPORTED_FOLDER_EXTENSIONS = setOf("epub", "cbz", "pdf")
        private const val MAX_FOLDER_SCAN_DEPTH = 6
        private const val MAX_FOLDER_SCAN_FILES = 500
    }
}
