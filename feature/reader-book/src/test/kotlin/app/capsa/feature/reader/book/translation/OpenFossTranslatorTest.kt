package app.capsa.feature.reader.book.translation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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
