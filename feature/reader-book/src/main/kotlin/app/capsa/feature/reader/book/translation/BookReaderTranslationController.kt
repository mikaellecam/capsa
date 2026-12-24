package app.capsa.feature.reader.book.translation

import android.content.Context
import app.capsa.core.model.BookReaderPreferences
import app.capsa.feature.reader.book.ReaderTextSelection
import app.capsa.feature.reader.book.dictionary.BookReaderDictionaryController
import app.capsa.feature.reader.book.dictionary.StarDictPackCatalog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.io.File

/**
 * Coordinates in-app reader translations (offline dictionaries, local cache, online services) for
 * [app.capsa.feature.reader.book.BookReaderViewModel].
 */
internal class BookReaderTranslationController(
    appContext: Context,
    private val scope: CoroutineScope,
    private val preferencesProvider: () -> BookReaderPreferences,
    private val updatePreferences: ((BookReaderPreferences) -> BookReaderPreferences) -> Unit,
    private val bookLanguageProvider: () -> String?,
    private val dictionary: BookReaderDictionaryController,
    private val onStateChanged: (ActiveTranslationPopover?) -> Unit,
) {
    private val translator: ReaderTranslator = OpenFossTranslator(
        cache = TranslationDiskCache(cacheFile = File(appContext.filesDir, CACHE_FILE_NAME)),
        offlineDictionaryLookup = dictionary::lookup,
        isOnlineAllowed = { preferencesProvider().onlineTranslationAccepted },
    )

    private var activePopover: ActiveTranslationPopover? = null
    private var activeJob: Job? = null

    /** Set when the reader picks a source language, for as long as this book stays open. */
    private var chosenSourceLanguage: String? = null

    /** Outlives the popover: closing it does not stop the download. */
    private var runningDownload: DictionaryOffer? = null

    fun translate(selection: ReaderTextSelection) {
        activeJob?.cancel()
        val targetLanguage = TranslationCatalog.resolveTargetLanguage(preferencesProvider().translationTargetLanguage)
        val sourceLanguage = resolveSourceLanguage(targetLanguage)
        val loading = ActiveTranslationPopover(selection, sourceLanguage, targetLanguage)
        show(loading)
        activeJob = scope.launch {
            val offer = findDictionaryOffer(selection, sourceLanguage, targetLanguage)
            val finished = loading.copy(isLoading = false, dictionaryOffer = offer)
            val updated = translator.translate(selection.text, sourceLanguage, targetLanguage).fold(
                onSuccess = { finished.copy(result = it) },
                onFailure = { err ->
                    finished.copy(
                        errorMessage = err.message ?: "Could not translate selection",
                        needsOnlineConsent = err is OnlineTranslationNotAllowedException,
                    )
                },
            )
            show(updated)
        }
    }

    fun changeSourceLanguage(languageCode: String) {
        chosenSourceLanguage = languageCode
        retry()
    }

    fun changeTargetLanguage(languageCode: String) {
        val resolved = TranslationCatalog.resolveTargetLanguage(languageCode)
        updatePreferences { it.copy(translationTargetLanguage = resolved) }
        if (activePopover?.targetLanguage != resolved) retry()
    }

    fun retry() {
        activePopover?.let { translate(it.selection) }
    }

    fun allowOnlineTranslation() {
        updatePreferences { it.copy(onlineTranslationAccepted = true) }
        retry()
    }

    fun downloadOfferedDictionary() {
        val pack = activePopover?.dictionaryOffer?.pack ?: return
        if (runningDownload != null) return
        showDownload(DictionaryOffer(pack, downloadPercent = 0))
        scope.launch {
            val result = dictionary.installPack(pack) { progress ->
                val percent = (progress * 100).toInt()
                scope.launch {
                    val running = runningDownload ?: return@launch
                    if (running.downloadPercent != percent) showDownload(running.copy(downloadPercent = percent))
                }
            }
            runningDownload = null
            if (result.isSuccess) {
                retry()
            } else {
                showOffer(DictionaryOffer(pack, downloadFailed = true))
            }
        }
    }

    fun dismiss() {
        activeJob?.cancel()
        activeJob = null
        if (activePopover != null) show(null)
    }

    /** A book in the reader's own language gets auto-detection, for the odd quote in another language. */
    private fun resolveSourceLanguage(targetLanguage: String): String {
        val language = chosenSourceLanguage ?: TranslationCatalog.normalizeLanguage(bookLanguageProvider())
        return language?.takeIf { it != targetLanguage } ?: TranslationCatalog.AUTO_DETECT
    }

    private suspend fun findDictionaryOffer(
        selection: ReaderTextSelection,
        sourceLanguage: String,
        targetLanguage: String,
    ): DictionaryOffer? {
        if (!selection.isSingleWord) return null
        val pack = StarDictPackCatalog.bilingualPack(sourceLanguage, targetLanguage) ?: return null
        if (dictionary.isInstalled(pack.id)) return null
        return runningDownload?.takeIf { it.pack.id == pack.id } ?: DictionaryOffer(pack)
    }

    private fun showDownload(offer: DictionaryOffer) {
        runningDownload = offer
        showOffer(offer)
    }

    private fun showOffer(offer: DictionaryOffer) {
        val current = activePopover ?: return
        if (current.dictionaryOffer?.pack?.id == offer.pack.id) show(current.copy(dictionaryOffer = offer))
    }

    private fun show(popover: ActiveTranslationPopover?) {
        activePopover = popover
        onStateChanged(popover)
    }

    companion object {
        private const val CACHE_FILE_NAME = "capsa_translation_cache.json"
    }
}
