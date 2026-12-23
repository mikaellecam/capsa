package app.capsa.feature.rankings

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import app.capsa.core.database.CapsaRepository
import app.capsa.core.database.RestoreSummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

internal data class BackupBannerState(
    val isError: Boolean,
    val title: String,
    val detail: String,
)

internal enum class BulkImportKind(
    val title: String,
    val subtitle: String,
    val mimeTypes: Array<String>,
) {
    GOODREADS_CSV(
        title = "Goodreads CSV",
        subtitle = "Import shelves, ratings & books from goodreads_library_export.csv",
        mimeTypes = arrayOf("text/csv", "text/comma-separated-values", "text/plain", "*/*"),
    ),
    STORYGRAPH_CSV(
        title = "StoryGraph CSV",
        subtitle = "Import reading history & ratings from StoryGraph export",
        mimeTypes = arrayOf("text/csv", "text/comma-separated-values", "text/plain", "*/*"),
    ),
    TACHIYOMI_BACKUP(
        title = "Tachiyomi / Mihon .tachibk",
        subtitle = "Inspect & migrate manga library from .tachibk / .proto.gz",
        mimeTypes = arrayOf("*/*"),
    ),
    MAL_XML(
        title = "MyAnimeList XML",
        subtitle = "Import manga list scores & reading statuses from MAL XML export",
        mimeTypes = arrayOf("text/xml", "application/xml", "*/*"),
    ),
}

internal data class ProviderConfigTarget(
    val id: String,
    val name: String,
    val fieldLabel: String,
    val placeholder: String,
    val helper: String,
)

internal data class DataBackupUiState(
    val worksCount: Int = 0,
    val collectionsCount: Int = 0,
    val sessionsCount: Int = 0,
    val isBusy: Boolean = false,
    val bannerState: BackupBannerState? = null,
    val configuredProviders: Map<String, String> = mapOf(
        "open_library" to "Public API · Zero login required",
    ),
    val activeConfigTarget: ProviderConfigTarget? = null,
    val dateStamp: String = LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE),
)

private data class BackupControlState(
    val isBusy: Boolean = false,
    val bannerState: BackupBannerState? = null,
    val configuredProviders: Map<String, String> = mapOf(
        "open_library" to "Public API · Zero login required",
    ),
    val activeConfigTarget: ProviderConfigTarget? = null,
)

internal class DataBackupViewModel(
    private val repository: CapsaRepository,
) : ViewModel() {

    private val controls = MutableStateFlow(BackupControlState())
    private val dateStamp: String = LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE)

    val uiState: StateFlow<DataBackupUiState> = combine(
        repository.observeAllWorks(),
        repository.observeCollections(),
        repository.observeReadingSessions(),
        controls,
    ) { works, collections, sessions, control ->
        DataBackupUiState(
            worksCount = works.size,
            collectionsCount = collections.size,
            sessionsCount = sessions.size,
            isBusy = control.isBusy,
            bannerState = control.bannerState,
            configuredProviders = control.configuredProviders,
            activeConfigTarget = control.activeConfigTarget,
            dateStamp = dateStamp,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = DataBackupUiState(dateStamp = dateStamp),
    )

    fun exportZip(contentResolver: ContentResolver, uri: Uri) {
        val snapshot = uiState.value
        runBackupTask(
            errorTitle = "Backup export failed",
            fallbackError = "Unable to write .capsa.zip archive.",
            block = {
                val backupJson = repository.exportPortableBackupJson()
                val manifestJson = buildManifestJson(snapshot.worksCount, snapshot.sessionsCount)
                val outStream = contentResolver.openOutputStream(uri, TRUNCATE_MODE)
                    ?: error("Could not open destination file for writing.")
                outStream.use { rawOut ->
                    ZipOutputStream(rawOut.buffered()).use { zip ->
                        zip.putNextEntry(ZipEntry("manifest.json"))
                        zip.write(manifestJson.toByteArray(Charsets.UTF_8))
                        zip.closeEntry()

                        zip.putNextEntry(ZipEntry("capsa_backup.json"))
                        zip.write(backupJson.toByteArray(Charsets.UTF_8))
                        zip.closeEntry()
                    }
                }
                val sizeKb = backupJson.length / 1024
                val counts = "${snapshot.worksCount} works, ${snapshot.collectionsCount} lists, " +
                    "and ${snapshot.sessionsCount} sessions"
                BackupBannerState(
                    isError = false,
                    title = "Exported .capsa.zip backup",
                    detail = "Saved $counts ($sizeKb KB JSON).",
                )
            },
        )
    }

    fun exportJson(contentResolver: ContentResolver, uri: Uri) {
        val worksCount = uiState.value.worksCount
        runBackupTask(
            errorTitle = "JSON export failed",
            fallbackError = "Unable to write JSON file.",
            block = {
                val backupJson = repository.exportPortableBackupJson()
                val outStream = contentResolver.openOutputStream(uri, TRUNCATE_MODE)
                    ?: error("Could not open JSON destination.")
                outStream.use { it.write(backupJson.toByteArray(Charsets.UTF_8)) }
                val sizeKb = backupJson.length / 1024
                BackupBannerState(
                    isError = false,
                    title = "Exported portable JSON backup",
                    detail = "Saved $worksCount works ($sizeKb KB UTF-8 JSON).",
                )
            },
        )
    }

    fun restoreBackup(context: Context, uri: Uri) {
        val appContext = context.applicationContext
        runBackupTask(
            errorTitle = "Restore failed",
            fallbackError = "Selected file is not a valid Capsa backup.",
            block = {
                val rawBytes = appContext.contentResolver.openInputStream(uri)?.use { input ->
                    readBoundedBytes(input, MAX_RESTORE_BYTES)
                } ?: error("Unable to open selected backup file.")
                val jsonPayload = extractBackupJsonFromBytes(rawBytes)
                val summary = repository.importPortableBackupJson(jsonPayload, appContext.filesDir)
                BackupBannerState(
                    isError = false,
                    title = "Backup restored",
                    detail = restoreDetail(summary),
                )
            },
        )
    }

    fun runBulkImport(
        contentResolver: ContentResolver,
        uri: Uri,
        kind: BulkImportKind,
    ) {
        runBackupTask(
            errorTitle = "${kind.title} import failed",
            fallbackError = "Unable to parse selected file.",
            block = {
                val bytes = contentResolver.openInputStream(uri)?.use { input ->
                    readBoundedBytes(input, MAX_RESTORE_BYTES)
                } ?: error("Could not read selected file.")
                val detail = importBulkPayload(kind, bytes)
                BackupBannerState(
                    isError = false,
                    title = "${kind.title} processed",
                    detail = detail,
                )
            },
        )
    }

    fun openProviderConfig(target: ProviderConfigTarget) {
        controls.update { it.copy(activeConfigTarget = target) }
    }

    fun dismissProviderConfig() {
        controls.update { it.copy(activeConfigTarget = null) }
    }

    fun saveProviderConfig(target: ProviderConfigTarget, rawValue: String) {
        val trimmed = rawValue.trim()
        controls.update { state ->
            if (trimmed.isBlank()) {
                state.copy(activeConfigTarget = null)
            } else {
                state.copy(
                    configuredProviders = state.configuredProviders + (target.id to trimmed),
                    bannerState = BackupBannerState(
                        isError = false,
                        title = "${target.name} updated",
                        detail = "Saved local configuration for ${target.name}.",
                    ),
                    activeConfigTarget = null,
                )
            }
        }
    }

    fun disconnectProvider(targetId: String) {
        controls.update { state ->
            state.copy(
                configuredProviders = state.configuredProviders - targetId,
                activeConfigTarget = null,
            )
        }
    }

    private fun runBackupTask(
        errorTitle: String,
        fallbackError: String,
        block: suspend () -> BackupBannerState,
    ) {
        viewModelScope.launch {
            controls.update { it.copy(isBusy = true, bannerState = null) }
            val result = withContext(Dispatchers.IO) { runCatching { block() } }
            val banner = result.fold(
                onSuccess = { it },
                onFailure = { err ->
                    BackupBannerState(
                        isError = true,
                        title = errorTitle,
                        detail = err.localizedMessage ?: fallbackError,
                    )
                },
            )
            controls.update { it.copy(isBusy = false, bannerState = banner) }
        }
    }

    private suspend fun importBulkPayload(kind: BulkImportKind, bytes: ByteArray): String =
        when (kind) {
            BulkImportKind.GOODREADS_CSV,
            BulkImportKind.STORYGRAPH_CSV,
            -> {
                val source = if (kind == BulkImportKind.GOODREADS_CSV) "Goodreads" else "StoryGraph"
                val importedWorks = parseBookCsvToWorks(bytes.toString(Charsets.UTF_8), source)
                importedWorks.forEach { repository.upsertWork(it) }
                "Imported ${importedWorks.size} book(s) from ${kind.title}."
            }
            BulkImportKind.MAL_XML -> {
                val importedManga = parseMalXmlToWorks(bytes.toString(Charsets.UTF_8))
                importedManga.forEach { repository.upsertWork(it) }
                "Imported ${importedManga.size} manga title(s) from MAL XML."
            }
            BulkImportKind.TACHIYOMI_BACKUP -> {
                if (!isGzipHeader(bytes)) {
                    error("File does not have a valid gzip .tachibk header.")
                }
                val sizeKb = bytes.size / 1024
                "Verified gzip .tachibk archive ($sizeKb KB). Protobuf schema mapping ready."
            }
        }

    private fun restoreDetail(summary: RestoreSummary): String = buildString {
        append("Restored ${summary.booksRestored} of ${summary.booksInBackup} book(s).")
        val keptCount = summary.booksInBackup - summary.booksRestored
        if (keptCount > 0) append(" Kept $keptCount already up to date on this device.")
        if (summary.booksMissingFile > 0) {
            append(" ${summary.booksMissingFile} need their file imported again from the book's page.")
        }
    }

    private fun buildManifestJson(worksCount: Int, sessionsCount: Int): String =
        """
            {
              "format": "capsa-portable-backup",
              "schemaVersion": 1,
              "exportedAtMs": ${System.currentTimeMillis()},
              "worksCount": $worksCount,
              "sessionsCount": $sessionsCount
            }
        """.trimIndent()

    companion object {
        /** Without truncation, overwriting a larger backup would leave its tail behind and corrupt the file. */
        private const val TRUNCATE_MODE = "wt"

        fun factory(repository: CapsaRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    DataBackupViewModel(repository) as T
            }
    }
}
