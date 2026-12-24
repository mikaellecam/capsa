package app.capsa.feature.reader.book.translation

import app.capsa.feature.reader.book.dictionary.DictionaryLookupResult
import app.capsa.feature.reader.book.dictionary.StarDictHit
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class OpenFossTranslatorTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `parses lingva translation and detected source language`() {
        val json = """{"translation":"Les étoiles silencieuses","info":{"detectedSource":"en"}}"""
        val result = OpenFossTranslator.parseLingvaResponse(json, "fr")
        assertNotNull(result)
        assertEquals("Les étoiles silencieuses", result?.translatedText)
        assertEquals("en", result?.detectedSourceLanguage)
        assertEquals("fr", result?.targetLanguage)
        assertEquals(TranslationSource.LINGVA, result?.source)
    }

    @Test
    fun `parses simplytranslate response`() {
        val json = """{"translated-text":"Bonjour le monde","source_language":"en"}"""
        val result = OpenFossTranslator.parseSimplyTranslateResponse(json, "fr")
        assertNotNull(result)
        assertEquals("Bonjour le monde", result?.translatedText)
        assertEquals("en", result?.detectedSourceLanguage)
        assertEquals(TranslationSource.SIMPLY_TRANSLATE, result?.source)
    }

    @Test
    fun `parses mymemory response and rejects rate-limit warnings`() {
        val okJson = """{"responseStatus":200,"responseData":{"translatedText":"Hola","detectedLanguage":"en"}}"""
        val ok = OpenFossTranslator.parseMyMemoryResponse(okJson, "es")
        assertNotNull(ok)
        assertEquals("Hola", ok?.translatedText)
        assertEquals(TranslationSource.MY_MEMORY, ok?.source)

        val warnJson =
            """{"responseStatus":200,"responseData":{"translatedText":"MYMEMORY WARNING: QUOTA EXCEEDED"}}"""
        assertNull(OpenFossTranslator.parseMyMemoryResponse(warnJson, "es"))
    }

    @Test
    fun `encodes path segments with percent 20 instead of plus`() {
        val encoded = OpenFossTranslator.encodePathSegment("silent stars / moon")
        assertEquals("silent%20stars%20%252F%20moon", encoded)
    }

    private val requestedUrls = mutableListOf<String>()

    private fun translator(onlineAllowed: Boolean, vararg packIds: String) = OpenFossTranslator(
        cache = TranslationDiskCache(File(tempFolder.root, "cache.json")),
        offlineDictionaryLookup = { word ->
            val hits = packIds.map { StarDictHit(it, it, word, "definition", "from $it") }
            DictionaryLookupResult(word, hits, emptyList())
        },
        isOnlineAllowed = { onlineAllowed },
        httpClient = OkHttpClient.Builder().addInterceptor { chain ->
            requestedUrls += chain.request().url.toString()
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                .body("""{"translation":"online"}""".toResponseBody()).build()
        }.build(),
    )

    @Test
    fun `single words use a dictionary for the target language and stay on the device`() = runBlocking {
        val result = translator(onlineAllowed = true, "wordnet-en", "wikdict-fr-en", "wikdict-en-fr")
            .translate("star", "auto", "fr").getOrThrow()
        assertEquals("from wikdict-en-fr", result.translatedText)
        assertEquals("en", result.detectedSourceLanguage)
        assertEquals(emptyList<String>(), requestedUrls)
    }

    @Test
    fun `passages and words without a matching dictionary go online`() = runBlocking {
        val translator = translator(onlineAllowed = true, "wordnet-en", "wikdict-fr-en")
        assertEquals("online", translator.translate("star", "en", "fr").getOrThrow().translatedText)
        assertEquals("online", translator.translate("silent stars", "en", "fr").getOrThrow().translatedText)
        assertEquals(2, requestedUrls.size)
        assertTrue(requestedUrls.all { "/en/fr/" in it })
    }

    @Test
    fun `only a dictionary for the language of the book is used`() = runBlocking {
        val translator = translator(onlineAllowed = true, "wikdict-en-es", "wikdict-fr-es")
        assertEquals("from wikdict-fr-es", translator.translate("pain", "fr", "es").getOrThrow().translatedText)
        assertEquals("online", translator.translate("pain", "de", "es").getOrThrow().translatedText)
    }

    @Test
    fun `maps the language tags books use to supported languages`() {
        assertEquals("en", TranslationCatalog.normalizeLanguage("en-US"))
        assertEquals("fr", TranslationCatalog.normalizeLanguage(" FRA "))
        assertNull(TranslationCatalog.normalizeLanguage("und"))
        assertNull(TranslationCatalog.normalizeLanguage(null))
    }

    @Test
    fun `nothing is sent before online translation is allowed`() = runBlocking {
        val outcome = translator(onlineAllowed = false, "wikdict-en-fr").translate("silent stars", "en", "fr")
        assertTrue(outcome.exceptionOrNull() is OnlineTranslationNotAllowedException)
        assertEquals(emptyList<String>(), requestedUrls)
    }

    @Test
    fun `disk cache persists and reloads translations offline`() {
        val file = File(tempFolder.root, "translation_cache.json")
        val writer = TranslationDiskCache(file, maxEntries = 2)
        writer.put("Hello world", "fr", "Bonjour le monde", "en")
        writer.put("Good night", "fr", "Bonne nuit", "en")
        writer.put("Third phrase", "fr", "Troisième phrase", "en")

        val reader = TranslationDiskCache(file, maxEntries = 2)
        assertNull(reader.get("Hello world", "fr"))
        val hit = reader.get("good   night ", "FR")
        assertNotNull(hit)
        assertEquals("Bonne nuit", hit?.translatedText)
        assertEquals(TranslationSource.CACHE, hit?.source)
    }
}
