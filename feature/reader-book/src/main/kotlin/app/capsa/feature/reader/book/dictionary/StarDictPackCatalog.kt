package app.capsa.feature.reader.book.dictionary

internal enum class DictionaryPackKind(val label: String) {
    MONOLINGUAL("Definitions"),
    BILINGUAL("Bilingual"),
}

internal data class CatalogDictionaryPack(
    val id: String,
    val title: String,
    val subtitle: String,
    val approxSizeLabel: String,
    val licenseLabel: String,
    val kind: DictionaryPackKind,
    val downloadUrl: String,
    val searchTags: String,
)

/**
 * Curated catalog of 100% FOSS, zero-APK-bloat StarDict `.zip` packs downloaded on demand
 * into app storage (WordNet 3.1, GNU GCIDE, and WikDict Wiktionary bilingual packs).
 */
internal object StarDictPackCatalog {

    private const val WIKDICT_BASE = "https://download.wikdict.com/dictionaries/stardict"
    private const val WIKDICT_ID_PREFIX = "wikdict-"

    val packs: List<CatalogDictionaryPack> = listOf(
        CatalogDictionaryPack(
            id = "wordnet-en",
            title = "WordNet 3.1 (English)",
            subtitle = "Rich English definitions, senses & synonyms",
            approxSizeLabel = "15 MB",
            licenseLabel = "WordNet License",
            kind = DictionaryPackKind.MONOLINGUAL,
            downloadUrl = "https://github.com/scillidan/share_wordnet/releases/download/3.1/" +
                "wordnet-3.1-stardict.zip",
            searchTags = "english en definition synonyms wordnet monolingual",
        ),
        CatalogDictionaryPack(
            id = "gcide-en",
            title = "GCIDE (English)",
            subtitle = "GNU Collaborative International Dictionary of English",
            approxSizeLabel = "14 MB",
            licenseLabel = "GPL-3.0",
            kind = DictionaryPackKind.MONOLINGUAL,
            downloadUrl = "https://github.com/scillidan/share_gcide/releases/download/0.54/" +
                "gcide-0.54-stardict.zip",
            searchTags = "english en definition literary gnu gcide monolingual",
        ),
        wikDict("en", "fr", "English → French", "4 MB", "english french en fr français"),
        wikDict("fr", "en", "French → English", "5 MB", "french english fr en français"),
        wikDict("en", "es", "English → Spanish", "4 MB", "english spanish en es español"),
        wikDict("es", "en", "Spanish → English", "1 MB", "spanish english es en español"),
        wikDict("en", "de", "English → German", "4 MB", "english german en de deutsch"),
        wikDict("de", "en", "German → English", "12 MB", "german english de en deutsch"),
        wikDict("en", "it", "English → Italian", "3 MB", "english italian en it italiano"),
        wikDict("it", "en", "Italian → English", "1 MB", "italian english it en italiano"),
        wikDict("en", "pt", "English → Portuguese", "3 MB", "english portuguese en pt português"),
        wikDict("pt", "en", "Portuguese → English", "0.4 MB", "portuguese english pt en português"),
        wikDict("en", "ja", "English → Japanese", "2 MB", "english japanese en ja 日本語"),
        wikDict("ja", "en", "Japanese → English", "0.4 MB", "japanese english ja en 日本語"),
        wikDict("fr", "es", "French → Spanish", "2 MB", "french spanish fr es français español"),
        wikDict("es", "fr", "Spanish → French", "0.7 MB", "spanish french es fr español français"),
        wikDict("fr", "de", "French → German", "2 MB", "french german fr de français deutsch"),
        wikDict("de", "fr", "German → French", "10 MB", "german french de fr deutsch français"),
        wikDict("fr", "it", "French → Italian", "3 MB", "french italian fr it français italiano"),
        wikDict("it", "fr", "Italian → French", "0.4 MB", "italian french it fr italiano français"),
    )

    fun filter(query: String): List<CatalogDictionaryPack> {
        val needle = query.trim()
        if (needle.isEmpty()) return packs
        return packs.filter { pack ->
            pack.title.contains(needle, ignoreCase = true) ||
                pack.subtitle.contains(needle, ignoreCase = true) ||
                pack.searchTags.contains(needle, ignoreCase = true)
        }
    }

    fun bilingualPack(sourceLanguage: String, targetLanguage: String): CatalogDictionaryPack? =
        packs.firstOrNull { it.id == "$WIKDICT_ID_PREFIX$sourceLanguage-$targetLanguage" }

    /** Source language of a catalog pack that translates into [targetLanguage], or null if it does not. */
    fun sourceLanguageFor(packId: String, targetLanguage: String): String? = packId
        .takeIf { it.startsWith(WIKDICT_ID_PREFIX) && it.endsWith("-$targetLanguage") }
        ?.removePrefix(WIKDICT_ID_PREFIX)
        ?.substringBefore('-')

    private fun wikDict(
        from: String,
        to: String,
        title: String,
        sizeLabel: String,
        tags: String,
    ): CatalogDictionaryPack = CatalogDictionaryPack(
        id = "$WIKDICT_ID_PREFIX$from-$to",
        title = title,
        subtitle = "WikDict offline Wiktionary pack",
        approxSizeLabel = sizeLabel,
        licenseLabel = "CC-BY-SA",
        kind = DictionaryPackKind.BILINGUAL,
        downloadUrl = "$WIKDICT_BASE/wikdict-$from-$to.zip",
        searchTags = "$tags wikdict wiktionary bilingual",
    )
}
