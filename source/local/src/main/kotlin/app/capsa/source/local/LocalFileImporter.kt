package app.capsa.source.local

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import app.capsa.core.database.CapsaRepository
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
    ): SecurityReport = importNamed(context, uri, repository, initialStatus, comicName = null)

    /** [comicName] is what the folder says about a comic, when that is more than its own name does. */
    private suspend fun importNamed(
        context: Context,
        uri: Uri,
        repository: CapsaRepository,
        initialStatus: ReadingStatus,
        comicName: ParsedComicName?,
    ): SecurityReport = withContext(Dispatchers.IO) {
        importMutex.withLock {
            val startMs = System.currentTimeMillis()
            val displayName = LocalImportSupport.resolveDisplayName(context, uri)
            val workspace = prepareImportWorkspace(context, startMs)
            try {
                importIntoLibrary(
                    context, uri, displayName, comicName, workspace, repository, initialStatus, startMs,
                )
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
        comicName: ParsedComicName?,
        workspace: ImportWorkspace,
        repository: CapsaRepository,
        initialStatus: ReadingStatus,
        startMs: Long,
    ): SecurityReport {
        val copiedBytes = LocalImportSupport.copyUriToFile(context, uri, workspace.tempFile)
        if (copiedBytes <= 0L) return buildUnreadableReport(displayName, startMs)

        val contentHash = LibraryFiles.sha256(workspace.tempFile)
        ComicArchiveConverter.convertInPlace(workspace.tempFile, displayName, startMs)?.let { return it }

        LibraryFiles.findIdentical(workspace.tempFile, repository.getLiveFileSources())?.let { existing ->
            repository.setMissingContentHash(existing.id, contentHash)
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
        val extracted = extractMetadata(format, finalLibraryFile, displayName, coverTargetFile, comicName)

        val savedWorkId = persistWorkRecord(
            repository = repository,
            initialStatus = initialStatus,
            workId = workspace.workId,
            uri = uri,
            displayName = displayName,
            format = format,
            contentHash = contentHash,
            finalReport = finalReport,
            extracted = extracted,
        )
        return finalReport.copy(workId = savedWorkId)
    }

    /**
     * Checks a comic downloaded for a title that is already in the library, and moves it to Capsa's own files. The
     * report says where it is, or why it was refused.
     */
    suspend fun storeServerComic(context: Context, download: File, displayName: String): SecurityReport =
        withContext(Dispatchers.IO) {
            val startMs = System.currentTimeMillis()
            ComicArchiveConverter.convertInPlace(download, displayName, startMs)?.let { return@withContext it }
            val report = securityGate.verify(inputFile = download, displayName = displayName)
            if (report.status == SecurityStatus.REJECTED) return@withContext report
            if (report.detectedFormat != FileFormat.CBZ) {
                return@withContext report.copy(
                    status = SecurityStatus.REJECTED,
                    summary = "This file is not a comic.",
                    outputFilePath = null,
                )
            }
            val name = "${LibraryFiles.SERVER_PREFIX}${UuidV7.generate(startMs)}.cbz"
            val stored = File(File(context.filesDir, "library"), name)
            LocalImportSupport.moveFileReplacing(download, stored)
            report.copy(outputFilePath = stored.absolutePath)
        }

    suspend fun importSafFolder(
        context: Context,
        treeUri: Uri,
        repository: CapsaRepository,
    ): List<SecurityReport> = withContext(Dispatchers.IO) {
        val root = DocumentFile.fromTreeUri(context, treeUri) ?: return@withContext emptyList()
        val files = mutableListOf<FolderFile>()
        collectSupportedFiles(root, listOf(root.name.orEmpty()), files)
        files.sortWith(compareBy(LocalImportSupport.naturalComparator) { it.path.joinToString("/") })

        val comics = files.filter { it.isComic }
        val comicNames = comics.zip(findSeriesOfFiles(comics.map { it.path })).toMap()
        // A whole folder in Next Reads would bury the books picked for it.
        files.map { importNamed(context, it.uri, repository, ReadingStatus.UNTRACKED, comicNames[it]) }
    }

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
        comicName: ParsedComicName? = null,
    ): ExtractedMetadata = when (format) {
        FileFormat.EPUB -> EpubMetadataExtractor.extract(libraryFile, displayName, coverTargetFile)
        FileFormat.CBZ -> ComicPdfMetadataExtractor.extractCbz(
            cbzFile = libraryFile,
            displayName = displayName,
            coverTargetFile = coverTargetFile,
            parsedName = comicName ?: ComicNames.parseFile(displayName),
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

    /** Returns the id of the title the file went to: a new one, its series, or a restored one that was waiting for it. */
    private suspend fun persistWorkRecord(
        repository: CapsaRepository,
        initialStatus: ReadingStatus,
        workId: String,
        uri: Uri,
        displayName: String,
        format: FileFormat,
        contentHash: String,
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

        val chapters = extracted.toChapters(workId, sourceId, now)
        val destination = if (format == FileFormat.CBZ) {
            findDestination(repository, work, chapters, extracted.isNumbered)
        } else {
            findWorkMissingItsFile(repository, work, chapters)?.let { ComicDestination(it, emptyList()) }
        }

        val source = WorkSource(
            id = sourceId,
            workId = destination?.work?.id ?: workId,
            sourceType = SourceType.LOCAL_FILE,
            displayName = displayName,
            uriOrRemoteId = uri.toString(),
            format = format,
            localCachePath = finalReport.outputFilePath,
            contentHash = contentHash,
            securityStatus = finalReport.status,
            securitySummary = finalReport.summary,
            updatedAt = now,
        )

        // The work goes last: it is what makes the book visible, so a failed import leaves nothing in the library.
        repository.upsertSource(source)
        if (destination == null) {
            repository.upsertChapters(chapters)
            repository.upsertWork(work)
        } else {
            addToExisting(repository, destination, newCoverPath = work.coverLocalPath)
        }
        return source.workId
    }

    private suspend fun addToExisting(
        repository: CapsaRepository,
        destination: ComicDestination,
        newCoverPath: String?,
    ) {
        val work = destination.work
        val before = repository.getChaptersForWork(work.id)
        repository.upsertChapters(destination.parts)
        val ownCover = work.coverLocalPath?.takeIf { File(it).isFile }
        if (ownCover != null) newCoverPath?.let { File(it).delete() }
        repository.upsertWork(
            work.withPartsAdded(before, repository.getChaptersForWork(work.id))
                .copy(coverLocalPath = ownCover ?: newCoverPath),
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

    private fun collectSupportedFiles(dir: DocumentFile, path: List<String>, out: MutableList<FolderFile>) {
        if (path.size > MAX_FOLDER_SCAN_DEPTH + 1 || out.size >= MAX_FOLDER_SCAN_FILES) return
        val children = runCatching { dir.listFiles() }.getOrDefault(emptyArray())
        children.mapNotNull { child -> child.name?.let { child to it } }.forEach { (child, name) ->
            if (child.isDirectory) {
                collectSupportedFiles(child, path + name, out)
            } else if (out.size < MAX_FOLDER_SCAN_FILES && extensionOf(name) in SUPPORTED_FOLDER_EXTENSIONS) {
                out.add(FolderFile(child.uri, path + name))
            }
        }
    }

    /** [path] goes from the chosen folder to the file, both included. */
    private class FolderFile(val uri: Uri, val path: List<String>) {
        val isComic: Boolean get() = extensionOf(path.last()) in COMIC_EXTENSIONS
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
        private val COMIC_EXTENSIONS = setOf("cbz", "cbr", "cb7")
        private val SUPPORTED_FOLDER_EXTENSIONS = COMIC_EXTENSIONS + setOf("epub", "pdf")
        private const val MAX_FOLDER_SCAN_DEPTH = 6

        /** A long series can have more than a thousand chapter files. */
        private const val MAX_FOLDER_SCAN_FILES = 5_000

        private fun extensionOf(name: String): String =
            name.substringAfterLast('.', missingDelimiterValue = "").lowercase(Locale.ROOT)
    }
}
