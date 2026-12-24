package app.capsa.feature.reader.book.dictionary

import android.content.Context
import app.capsa.core.database.CapsaRepository
import app.capsa.core.model.Annotation
import app.capsa.feature.reader.book.BookReaderPersistence
import app.capsa.feature.reader.book.ReaderTextSelection
import app.capsa.feature.reader.book.isGlossaryAnnotation
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Coordinates the Define popover, offline word lookup, and per-book custom glossary persistence for [app.capsa.feature.reader.book.BookReaderViewModel].
 */
internal class BookReaderDictionaryController(
    private val appContext: Context,
    private val workId: String,
    private val repository: CapsaRepository,
    private val scope: CoroutineScope,
    private val latestAnnotationsProvider: () -> List<Annotation>,
    private val onFeedback: (String) -> Unit,
    private val onStateChanged: (ActiveDefinitionPopover?) -> Unit,
) {
    private val manager = OfflineDictionaryManager(appContext)
    private var activePopover: ActiveDefinitionPopover? = null
    private var activeJob: Job? = null

    fun define(selection: ReaderTextSelection, word: String = selection.cleanLookupWord) {
        activeJob?.cancel()
        val loading = ActiveDefinitionPopover(selection, word)
        show(loading)
        activeJob = scope.launch {
            val result = manager.lookup(word)
            show(
                loading.copy(
                    isLoading = false,
                    sections = buildDefinitionSections(glossaryAnnotationFor(word)?.noteText, result.hits),
                    suggestions = result.suggestions,
                    hasDictionaries = manager.listPacks().isNotEmpty(),
                ),
            )
        }
    }

    /** Looks the word up again, for when dictionaries were added while the popover was open. */
    fun refresh() {
        activePopover?.let { define(it.selection, it.word) }
    }

    fun dismiss() {
        activeJob?.cancel()
        activeJob = null
        if (activePopover != null) show(null)
    }

    suspend fun isInstalled(packId: String): Boolean = manager.listPacks().any { it.id == packId }

    suspend fun installPack(
        pack: CatalogDictionaryPack,
        onProgress: (Float) -> Unit,
    ): Result<InstalledDictionaryPack> = manager.installFromCatalogPack(pack, onProgress)

    suspend fun lookup(query: String): DictionaryLookupResult = manager.lookup(query)

    fun saveGlossaryTerm(term: String, definition: String) {
        val cleanTerm = term.trim()
        val cleanDef = definition.trim()
        if (cleanTerm.isEmpty() || cleanDef.isEmpty()) return
        val existing = glossaryAnnotationFor(cleanTerm)
        scope.launch {
            BookReaderPersistence.upsertGlossaryTerm(
                repository = repository,
                workId = workId,
                existingAnnotation = existing,
                term = cleanTerm,
                definition = cleanDef,
                colorHex = GLOSSARY_NOTE_HEX,
            )
            onFeedback("Saved your definition of '$cleanTerm'")
        }
        activePopover?.let { popover ->
            val others = popover.sections.filter { it.source != OWN_DEFINITION_LABEL }
            show(popover.copy(sections = listOf(DefinitionSection(OWN_DEFINITION_LABEL, cleanDef)) + others))
        }
    }

    private fun glossaryAnnotationFor(term: String): Annotation? = latestAnnotationsProvider().firstOrNull { ann ->
        isGlossaryAnnotation(ann) && ann.quoteText.equals(term, ignoreCase = true)
    }

    private fun show(popover: ActiveDefinitionPopover?) {
        activePopover = popover
        onStateChanged(popover)
    }

    fun close() {
        manager.close()
    }

    companion object {
        private const val GLOSSARY_NOTE_HEX = "#818CF8"
    }
}
