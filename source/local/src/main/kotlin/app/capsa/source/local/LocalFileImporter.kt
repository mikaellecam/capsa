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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

class LocalFileImporter(
    private val securityGate: PreImportSecurityGate = PreImportSecurityGate(),
) {
    /** Imports run one at a time, so opening the same file twice in a row cannot store it twice. */
    suspend fun importUri(
        context: Context,
        uri: Uri,
        repository: CapsaRepository,
        initialStatus: ReadingStatus = ReadingStatus.PLAN_TO_READ,
    ): SecurityReport = withContext(Dispatchers.IO) {
        importMutex.withLock {
            val startMs = System.currentTimeMillis()
            val displayName = LocalImportSupport.resolveDisplayName(context, uri)
            val workspace = prepareImportWorkspace(context, startMs)
            try {
                importIntoLibrary(context, uri, displayName, workspace, repository, initialStatus, startMs)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                workspace.deleteStoredFiles()
                buildStorageErrorReport(displayName, e.message, startMs)
            } finally {
                workspace.tempFile.delete()
            }
        }
    }

    private suspend fun importIntoLibrary(
        context: Context,
        uri: Uri,
        displayName: String,
        workspace: ImportWorkspace,
        repository: CapsaRepository,
        initialStatus: ReadingStatus,
        startMs: Long,
    ): SecurityReport {
        val copiedBytes = LocalImportSupport.copyUriToFile(context, uri, workspace.tempFile)
        if (copiedBytes <= 0L) return buildUnreadableReport(displayName, startMs)

        ComicArchiveConverter.convertInPlace(workspace.tempFile, displayName, startMs)?.let { return it }

        LibraryFiles.findIdentical(workspace.tempFile, repository.getLiveFileSources())?.let { existing ->
            return LibraryFiles.duplicateReport(displayName, existing, startMs)
        }

        val gateReport = securityGate.verify(inputFile = workspace.tempFile, displayName = displayName)
        if (gateReport.status == SecurityStatus.REJECTED) return gateReport

        val format = gateReport.detectedFormat ?: FileFormat.EPUB
        val extension = LocalImportSupport.formatExtension(format)
        val finalLibraryFile = File(workspace.libraryDir, "${workspace.workId}.$extension")
        LocalImportSupport.moveFileReplacing(workspace.tempFile, finalLibraryFile)

        val finalReport = gateReport.copy(outputFilePath = finalLibraryFile.absolutePath)
        val coverTargetFile = File(workspace.coversDir, "${workspace.workId}.jpg")
        val extracted = extractMetadata(format, finalLibraryFile, displayName, coverTargetFile)

        val savedWorkId = persistWorkRecord(
            repository = repository,
            initialStatus = initialStatus,
            workId = workspace.workId,
            uri = uri,
            displayName = displayName,
            format = format,
            finalLibraryFile = finalLibraryFile,
            finalReport = finalReport,
            extracted = extracted,
        )
        return finalReport.copy(workId = savedWorkId)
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
            // A whole folder in Next Reads would bury the books picked for it.
            .map { doc -> importUri(context, doc.uri, repository, ReadingStatus.UNTRACKED) }
    }

    internal fun parseComicFilename(fileName: String): ParsedComicFilename =
        ComicPdfMetadataExtractor.parseComicFilename(fileName)

    /** Saves the cover found inside an already verified [libraryFile] and returns its path. */
    fun extractCover(context: Context, format: FileFormat, libraryFile: File, displayName: String): String? {
        val coversDir = File(context.filesDir, "covers").apply { mkdirs() }
        val target = File(coversDir, "${libraryFile.nameWithoutExtension}.jpg")
        return extractMetadata(format, libraryFile, displayName, target).coverLocalPath
    }

    private fun prepareImportWorkspace(context: Context, startMs: Long): ImportWorkspace {
        val stagingDir = File(context.cacheDir, "import_staging").apply { mkdirs() }
        // Imports are serialized, so anything still staged was left by a process that died mid-import.
        stagingDir.listFiles { file -> file.name.startsWith("stage_") }?.forEach { it.delete() }
        val libraryDir = File(context.filesDir, "library").apply { mkdirs() }
        val coversDir = File(context.filesDir, "covers").apply { mkdirs() }
        val workId = UuidV7.generate(startMs)
        return ImportWorkspace(
            workId = workId,
            libraryDir = libraryDir,
            coversDir = coversDir,
            tempFile = File(stagingDir, "stage_$workId.tmp"),
        )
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

    /** Returns the id of the book the file went to: a new one, or a restored one that was waiting for it. */
    private suspend fun persistWorkRecord(
        repository: CapsaRepository,
        initialStatus: ReadingStatus,
        workId: String,
        uri: Uri,
        displayName: String,
        format: FileFormat,
        finalLibraryFile: File,
        finalReport: SecurityReport,
        extracted: ExtractedMetadata,
    ): String {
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
            status = initialStatus,
            progressPercent = 0f,
            currentChapterLabel = extracted.initialChapterLabel,
            externalSourceLabel = "Local Storage",
            updatedAt = now,
        )

        val chapters = buildChapters(workId, sourceId, extracted, now)
        val restored = findWorkMissingItsFile(repository, work, chapters)

        val source = WorkSource(
            id = sourceId,
            workId = restored?.id ?: workId,
            sourceType = SourceType.LOCAL_FILE,
            displayName = displayName,
            uriOrRemoteId = uri.toString(),
            format = format,
            localCachePath = finalLibraryFile.absolutePath,
            securityStatus = finalReport.status,
            securitySummary = finalReport.summary,
            updatedAt = now,
        )

        // The work goes last: it is what makes the book visible, so a failed import leaves nothing in the library.
        repository.upsertSource(source)
        if (restored == null) repository.upsertChapters(chapters)
        repository.upsertWork(restored?.copy(coverLocalPath = work.coverLocalPath ?: restored.coverLocalPath) ?: work)
        return source.workId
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
        errorMessage: String?,
        startMs: Long,
    ): SecurityReport = SecurityReport(
        fileName = displayName,
        detectedFormat = null,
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
    ) {
        fun deleteStoredFiles() {
            libraryDir.listFiles { file -> file.nameWithoutExtension == workId }?.forEach { it.delete() }
            File(coversDir, "$workId.jpg").delete()
        }
    }

    companion object {
        private val importMutex = Mutex()
        private val SUPPORTED_FOLDER_EXTENSIONS = setOf("epub", "cbz", "cbr", "cb7", "pdf")
        private const val MAX_FOLDER_SCAN_DEPTH = 6
        private const val MAX_FOLDER_SCAN_FILES = 500
    }
}
