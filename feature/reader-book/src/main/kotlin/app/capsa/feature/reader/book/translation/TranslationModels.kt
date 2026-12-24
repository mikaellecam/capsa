package app.capsa.feature.reader.book.translation

import app.capsa.feature.reader.book.ReaderTextSelection
import app.capsa.feature.reader.book.dictionary.CatalogDictionaryPack
import java.util.Locale

internal data class TranslationLanguage(
    val code: String,
    val label: String,
)

internal enum class TranslationSource(val badgeLabel: String) {
    CACHE("Cached"),
    LINGVA("Lingva"),
    SIMPLY_TRANSLATE("SimplyTranslate"),
    MY_MEMORY("MyMemory"),
    OFFLINE_DICTIONARY("Offline dict"),
}

internal data class TranslationResult(
    val translatedText: String,
    val detectedSourceLanguage: String?,
    val targetLanguage: String,
    val source: TranslationSource,
)

internal data class ActiveTranslationPopover(
    val selection: ReaderTextSelection,
    val sourceLanguage: String,
    val targetLanguage: String,
    val isLoading: Boolean = true,
    val result: TranslationResult? = null,
    val errorMessage: String? = null,
    val needsOnlineConsent: Boolean = false,
    val dictionaryOffer: DictionaryOffer? = null,
)

/** A dictionary the reader could download to translate this word on the device. */
internal data class DictionaryOffer(
    val pack: CatalogDictionaryPack,
    val downloadPercent: Int? = null,
    val downloadFailed: Boolean = false,
)

internal object TranslationCatalog {
    const val AUTO_DETECT = "auto"

    val supportedLanguages: List<TranslationLanguage> = listOf(
        TranslationLanguage("en", "English"),
        TranslationLanguage("fr", "French"),
        TranslationLanguage("es", "Spanish"),
        TranslationLanguage("de", "German"),
        TranslationLanguage("it", "Italian"),
        TranslationLanguage("pt", "Portuguese"),
        TranslationLanguage("ja", "Japanese"),
        TranslationLanguage("ko", "Korean"),
        TranslationLanguage("zh", "Chinese"),
        TranslationLanguage("nl", "Dutch"),
        TranslationLanguage("pl", "Polish"),
        TranslationLanguage("ru", "Russian"),
        TranslationLanguage("ar", "Arabic"),
        TranslationLanguage("sv", "Swedish"),
        TranslationLanguage("tr", "Turkish"),
        TranslationLanguage("uk", "Ukrainian"),
        TranslationLanguage("vi", "Vietnamese"),
        TranslationLanguage("id", "Indonesian"),
        TranslationLanguage("hi", "Hindi"),
        TranslationLanguage("el", "Greek"),
    )

    /** Maps a book's language tag ("en-US", "eng") to a supported code, or null if there is none. */
    fun normalizeLanguage(tag: String?): String? {
        val primary = tag?.trim()?.lowercase(Locale.ROOT)?.split('-', '_')?.first().orEmpty()
        return supportedLanguages.map { it.code }
            .firstOrNull { it == primary || Locale.forLanguageTag(it).isO3Language == primary }
    }

    fun resolveTargetLanguage(configuredCode: String): String {
        val clean = configuredCode.trim().lowercase(Locale.ROOT)
        if (clean.isNotEmpty() && supportedLanguages.any { it.code == clean }) {
            return clean
        }
        val deviceCode = Locale.getDefault().language.lowercase(Locale.ROOT)
        return supportedLanguages.firstOrNull { it.code == deviceCode }?.code ?: "en"
    }

    fun labelForCode(code: String?): String {
        val clean = code?.trim()?.lowercase(Locale.ROOT)?.substringBefore('-').orEmpty()
        if (clean.isEmpty() || clean == AUTO_DETECT) return "Auto"
        return supportedLanguages.firstOrNull { it.code == clean }?.label
            ?: clean.uppercase(Locale.ROOT)
    }
}
