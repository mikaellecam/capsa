package app.capsa.feature.reader.book.dictionary

import android.content.Context
import android.net.Uri
import app.capsa.core.database.CapsaRepository
import app.capsa.core.model.Annotation
import app.capsa.feature.reader.book.BookReaderPersistence
import app.capsa.feature.reader.book.isGlossaryAnnotation
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Coordinates offline StarDict pack management, word lookup, and per-book custom glossary
 * persistence for [app.capsa.feature.reader.book.BookReaderViewModel].
 */
internal class BookReaderDictionaryController(
    private val appContext: Context,
    private val workId: String,
    private val repository: CapsaRepository,
    private val scope: CoroutineScope,
    private val latestAnnotationsProvider: () -> List<Annotation>,
    private val onFeedback: (String) -> Unit,
) {
    private val manager = OfflineDictionaryManager(appContext)
    private val _installedPacks = MutableStateFlow<List<InstalledDictionaryPack>>(emptyList())
    val installedPacks: StateFlow<List<InstalledDictionaryPack>> = _installedPacks.asStateFlow()

    private val _downloadingPackId = MutableStateFlow<String?>(null)
    val downloadingPackId: StateFlow<String?> = _downloadingPackId.asStateFlow()

    private val _downloadProgress = MutableStateFlow(0f)
    val downloadProgress: StateFlow<Float> = _downloadProgress.asStateFlow()

    init {
        refreshPacks()
    }

    suspend fun lookup(query: String): DictionaryLookupResult = manager.lookup(query)

    fun downloadCatalogPack(pack: CatalogDictionaryPack) {
        if (_downloadingPackId.value != null) return
        _downloadingPackId.value = pack.id
        _downloadProgress.value = 0f
        scope.launch {
            val result = manager.installFromCatalogPack(pack) { progress ->
                _downloadProgress.value = progress
            }
            _downloadingPackId.value = null
            _downloadProgress.value = 0f
            result.onSuccess { installed ->
                refreshPacks()
                onFeedback("Installed ${pack.title} (${installed.wordCount} entries)")
            }.onFailure { err ->
                onFeedback(err.message ?: "Could not download ${pack.title}")
            }
        }
    }

    fun importUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        scope.launch {
            val result = manager.importFromUris(appContext, uris)
            result.onSuccess { pack ->
                refreshPacks()
                onFeedback("Imported ${pack.name} (${pack.wordCount} entries)")
            }.onFailure { err ->
                onFeedback(err.message ?: "Could not import StarDict pack")
            }
        }
    }

    fun deletePack(packId: String) {
        scope.launch {
            manager.deletePack(packId)
            refreshPacks()
            onFeedback("Dictionary removed")
        }
    }

    fun saveGlossaryTerm(term: String, definition: String) {
        val cleanTerm = term.trim()
        val cleanDef = definition.trim()
        if (cleanTerm.isEmpty() || cleanDef.isEmpty()) return
        val existing = latestAnnotationsProvider().firstOrNull { ann ->
            isGlossaryAnnotation(ann) && ann.quoteText.equals(cleanTerm, ignoreCase = true)
        }
        scope.launch {
            BookReaderPersistence.upsertGlossaryTerm(
                repository = repository,
                workId = workId,
                existingAnnotation = existing,
                term = cleanTerm,
                definition = cleanDef,
                colorHex = GLOSSARY_NOTE_HEX,
            )
            onFeedback("Saved '$cleanTerm' to book glossary")
        }
    }

    fun close() {
        manager.close()
    }

    private fun refreshPacks() {
        scope.launch {
            _installedPacks.value = manager.listPacks()
        }
    }

    companion object {
        private const val GLOSSARY_NOTE_HEX = "#818CF8"
    }
}
