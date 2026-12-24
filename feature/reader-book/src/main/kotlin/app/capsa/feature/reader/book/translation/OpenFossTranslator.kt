package app.capsa.feature.reader.book.translation

import app.capsa.feature.reader.book.dictionary.DictionaryLookupResult
import app.capsa.feature.reader.book.dictionary.StarDictHit
import app.capsa.feature.reader.book.dictionary.StarDictPackCatalog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.concurrent.TimeUnit

internal interface ReaderTranslator {
    /** [sourceLanguage] is a language code or [TranslationCatalog.AUTO_DETECT]. */
    suspend fun translate(
        rawText: String,
        sourceLanguage: String,
        targetLanguage: String,
    ): Result<TranslationResult>
}

/** The text would have to go to an online service, which the reader has not agreed to yet. */
internal class OnlineTranslationNotAllowedException : Exception()

/**
 * Layered translation engine:
 * 1. Installed bilingual dictionaries for the two languages, for single words.
 * 2. Local disk cache (instant offline hit for previously translated words/sentences).
 * 3. Third-party online services (Lingva instances -> SimplyTranslate -> MyMemory), once allowed.
 * 4. Any installed StarDict dictionary when offline on single words/phrases.
 *
 * Future on-device neural engines (e.g., Bergamot / quantized local models) can plug into
 * [ReaderTranslator] without changing reader UI.
 */
internal class OpenFossTranslator(
    private val cache: TranslationDiskCache,
    private val offlineDictionaryLookup: suspend (String) -> DictionaryLookupResult,
    private val isOnlineAllowed: () -> Boolean,
    private val httpClient: OkHttpClient = defaultHttpClient(),
) : ReaderTranslator {

    override suspend fun translate(
        rawText: String,
        sourceLanguage: String,
        targetLanguage: String,
    ): Result<TranslationResult> = withContext(Dispatchers.IO) {
        val cleaned = rawText.replace(Regex("\\s+"), " ").trim().take(MAX_TRANSLATION_CHARS)
        if (cleaned.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Nothing selected to translate"))
        }

        tryBilingualDictionary(cleaned, sourceLanguage, targetLanguage)?.let {
            return@withContext Result.success(it)
        }

        cache.get(cleaned, targetLanguage, sourceLanguage)?.let { cached ->
            return@withContext Result.success(cached)
        }

        if (!isOnlineAllowed()) return@withContext Result.failure(OnlineTranslationNotAllowedException())

        val online = tryLingvaInstances(cleaned, sourceLanguage, targetLanguage)
            ?: trySimplyTranslate(cleaned, sourceLanguage, targetLanguage)
            ?: tryMyMemory(cleaned, sourceLanguage, targetLanguage)

        if (online != null) {
            cache.put(
                text = cleaned,
                targetLanguage = targetLanguage,
                translatedText = online.translatedText,
                detectedSourceLanguage = online.detectedSourceLanguage,
                sourceLanguage = sourceLanguage,
            )
            return@withContext Result.success(online)
        }

        tryOfflineDictionaryFallback(cleaned, targetLanguage)?.let { dictResult ->
            return@withContext Result.success(dictResult)
        }

        Result.failure(
            IllegalStateException(
                "Offline — no cached translation or local dictionary entry found.",
            ),
        )
    }

    private fun tryLingvaInstances(
        text: String,
        sourceLanguage: String,
        targetLanguage: String,
    ): TranslationResult? {
        val encodedPath = encodePathSegment(text)
        for (baseUrl in LINGVA_INSTANCES) {
            val url = "$baseUrl/api/v1/$sourceLanguage/$targetLanguage/$encodedPath"
            val body = executeGet(url) ?: continue
            val parsed = parseLingvaResponse(body, targetLanguage)
            if (parsed != null) return parsed
        }
        return null
    }

    private fun trySimplyTranslate(
        text: String,
        sourceLanguage: String,
        targetLanguage: String,
    ): TranslationResult? {
        val encodedQuery = encodeQueryParam(text)
        val url = "$SIMPLY_TRANSLATE_BASE/api/translate/?engine=google" +
            "&from=$sourceLanguage&to=$targetLanguage&text=$encodedQuery"
        val body = executeGet(url) ?: return null
        return parseSimplyTranslateResponse(body, targetLanguage)
    }

    private fun tryMyMemory(
        text: String,
        sourceLanguage: String,
        targetLanguage: String,
    ): TranslationResult? {
        val encodedQuery = encodeQueryParam(text)
        val source = if (sourceLanguage == TranslationCatalog.AUTO_DETECT) "autodetect" else sourceLanguage
        val url = "$MY_MEMORY_BASE/get?q=$encodedQuery&langpair=$source%7C$targetLanguage"
        val body = executeGet(url) ?: return null
        return parseMyMemoryResponse(body, targetLanguage)
    }

    private suspend fun tryBilingualDictionary(
        text: String,
        sourceLanguage: String,
        targetLanguage: String,
    ): TranslationResult? {
        if (text.any { it.isWhitespace() }) return null
        val hits = lookUpOffline(text).filter { it.translations != null }
        val (dictionaryId, dictionarySource) = hits.firstNotNullOfOrNull { hit ->
            StarDictPackCatalog.sourceLanguageFor(hit.dictionaryId, targetLanguage)
                ?.takeIf { sourceLanguage == TranslationCatalog.AUTO_DETECT || sourceLanguage == it }
                ?.let { hit.dictionaryId to it }
        } ?: return null
        return TranslationResult(
            translatedText = hits.filter { it.dictionaryId == dictionaryId }
                .mapNotNull { it.translations }
                .distinct()
                .joinToString("\n"),
            detectedSourceLanguage = dictionarySource,
            targetLanguage = targetLanguage,
            source = TranslationSource.OFFLINE_DICTIONARY,
        )
    }

    private suspend fun tryOfflineDictionaryFallback(text: String, targetLanguage: String): TranslationResult? {
        val definition = lookUpOffline(text).firstOrNull()?.definition?.trim().orEmpty()
        if (definition.isEmpty()) return null
        return TranslationResult(
            translatedText = definition.take(MAX_DICT_PREVIEW_CHARS),
            detectedSourceLanguage = null,
            targetLanguage = targetLanguage,
            source = TranslationSource.OFFLINE_DICTIONARY,
        )
    }

    private suspend fun lookUpOffline(text: String): List<StarDictHit> {
        val word = text.trim { !it.isLetterOrDigit() && it != '\'' && it != '-' }
        if (word.isEmpty() || word.length > MAX_OFFLINE_DICT_QUERY_CHARS) return emptyList()
        return runCatching { offlineDictionaryLookup(word) }.getOrNull()?.hits.orEmpty()
    }

    private fun executeGet(url: String): String? = runCatching {
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .header("User-Agent", USER_AGENT)
            .get()
            .build()
        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            response.body?.string()?.takeIf { it.isNotBlank() }
        }
    }.getOrNull()

    companion object {
        private const val MAX_TRANSLATION_CHARS = 1200
        private const val MAX_OFFLINE_DICT_QUERY_CHARS = 40
        private const val MAX_DICT_PREVIEW_CHARS = 480
        private const val USER_AGENT = "CapsaReader/1.0 (FOSS)"
        private const val SIMPLY_TRANSLATE_BASE = "https://simplytranslate.org"
        private const val MY_MEMORY_BASE = "https://api.mymemory.translated.net"

        private val LINGVA_INSTANCES = listOf(
            "https://lingva.ml",
            "https://lingva.lunar.icu",
            "https://translate.plausibility.cloud",
        )

        private fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(7, TimeUnit.SECONDS)
            .callTimeout(9, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()

        internal fun encodePathSegment(raw: String): String =
            URLEncoder.encode(raw, StandardCharsets.UTF_8.name())
                .replace("+", "%20")
                .replace("%2F", "%252F")

        internal fun encodeQueryParam(raw: String): String =
            URLEncoder.encode(raw, StandardCharsets.UTF_8.name())

        internal fun parseLingvaResponse(jsonBody: String, targetLanguage: String): TranslationResult? =
            runCatching {
                val root = Json.parseToJsonElement(jsonBody).jsonObject
                val translated = root["translation"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                if (translated.isEmpty()) return null
                val info = root["info"] as? JsonObject
                val detected = info?.get("detectedSource")?.jsonPrimitive?.contentOrNull
                    ?.trim()?.takeIf { it.isNotEmpty() }
                TranslationResult(
                    translatedText = translated,
                    detectedSourceLanguage = detected,
                    targetLanguage = targetLanguage,
                    source = TranslationSource.LINGVA,
                )
            }.getOrNull()

        internal fun parseSimplyTranslateResponse(
            jsonBody: String,
            targetLanguage: String,
        ): TranslationResult? = runCatching {
            val root = Json.parseToJsonElement(jsonBody).jsonObject
            val translated = (
                root["translated-text"] ?: root["translated_text"]
                )?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            if (translated.isEmpty()) return null
            val detected = (
                root["source_language"] ?: root["source-language"]
                )?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
            TranslationResult(
                translatedText = translated,
                detectedSourceLanguage = detected,
                targetLanguage = targetLanguage,
                source = TranslationSource.SIMPLY_TRANSLATE,
            )
        }.getOrNull()

        internal fun parseMyMemoryResponse(jsonBody: String, targetLanguage: String): TranslationResult? =
            runCatching {
                val root = Json.parseToJsonElement(jsonBody).jsonObject
                val status = root["responseStatus"]?.jsonPrimitive?.intOrNull ?: 200
                if (status != 200) return null
                val data = root["responseData"] as? JsonObject ?: return null
                val translated = data["translatedText"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                if (translated.isEmpty() || translated.startsWith("MYMEMORY WARNING", ignoreCase = true)) {
                    return null
                }
                val detected = data["detectedLanguage"]?.jsonPrimitive?.contentOrNull
                    ?.trim()?.takeIf { it.isNotEmpty() }
                TranslationResult(
                    translatedText = translated,
                    detectedSourceLanguage = detected,
                    targetLanguage = targetLanguage,
                    source = TranslationSource.MY_MEMORY,
                )
            }.getOrNull()
    }
}
