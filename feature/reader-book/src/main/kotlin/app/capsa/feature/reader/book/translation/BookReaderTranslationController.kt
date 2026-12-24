package app.capsa.feature.reader.book.translation

import android.content.Context
import app.capsa.core.model.BookReaderPreferences
import app.capsa.feature.reader.book.ReaderTextSelection
import app.capsa.feature.reader.book.dictionary.DictionaryLookupResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.io.File

/**
 * Coordinates in-app reader translations (local cache, offline dictionaries, online services) for [app.capsa.feature.reader.book.BookReaderViewModel].
 */
internal class BookReaderTranslationController(
    appContext: Context,
    private val scope: CoroutineScope,
    private val preferencesProvider: () -> BookReaderPreferences,
    private val updatePreferences: ((BookReaderPreferences) -> BookReaderPreferences) -> Unit,
    private val offlineDictionaryLookup: suspend (String) -> DictionaryLookupResult,
    private val onStateChanged: (ActiveTranslationPopover?) -> Unit,
) {
    private val cache = TranslationDiskCache(
        cacheFile = File(appContext.filesDir, CACHE_FILE_NAME),
    )
    private val translator: ReaderTranslator = OpenFossTranslator(
        cache = cache,
        offlineDictionaryLookup = offlineDictionaryLookup,
        isOnlineAllowed = { preferencesProvider().onlineTranslationAccepted },
    )

    private var activePopover: ActiveTranslationPopover? = null
    private var activeJob: Job? = null

    fun translate(selection: ReaderTextSelection) {
        val targetLang = TranslationCatalog.resolveTargetLanguage(
            preferencesProvider().translationTargetLanguage,
        )
        runTranslation(selection, targetLang)
    }

    fun changeTargetLanguage(newLanguageCode: String) {
        val resolved = TranslationCatalog.resolveTargetLanguage(newLanguageCode)
        updatePreferences { it.copy(translationTargetLanguage = resolved) }
        val current = activePopover ?: return
        if (current.targetLanguage != resolved) {
            runTranslation(current.selection, resolved)
        }
    }

    fun retry() {
        val current = activePopover ?: return
        runTranslation(current.selection, current.targetLanguage)
    }

    fun allowOnlineTranslation() {
        updatePreferences { it.copy(onlineTranslationAccepted = true) }
        retry()
    }

    fun dismiss() {
        activeJob?.cancel()
        activeJob = null
        if (activePopover != null) {
            activePopover = null
            onStateChanged(null)
        }
    }

    private fun runTranslation(selection: ReaderTextSelection, targetLanguage: String) {
        activeJob?.cancel()
        val loadingState = ActiveTranslationPopover(
            selection = selection,
            targetLanguage = targetLanguage,
            isLoading = true,
            result = null,
            errorMessage = null,
        )
        activePopover = loadingState
        onStateChanged(loadingState)

        activeJob = scope.launch {
            val outcome = translator.translate(selection.text, targetLanguage)
            val updated = outcome.fold(
                onSuccess = { result ->
                    loadingState.copy(isLoading = false, result = result, errorMessage = null)
                },
                onFailure = { err ->
                    loadingState.copy(
                        isLoading = false,
                        result = null,
                        errorMessage = err.message ?: "Could not translate selection",
                        needsOnlineConsent = err is OnlineTranslationNotAllowedException,
                    )
                },
            )
            activePopover = updated
            onStateChanged(updated)
        }
    }

    companion object {
        private const val CACHE_FILE_NAME = "capsa_translation_cache.json"
    }
}
