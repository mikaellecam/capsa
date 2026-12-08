package app.capsa.feature.reader.book.dictionary

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StarDictPackCatalogTest {

    @Test
    fun `catalog has unique ids and valid https zip download urls`() {
        val packs = StarDictPackCatalog.packs
        assertTrue(packs.isNotEmpty())
        assertEquals(packs.size, packs.map { it.id }.toSet().size)
        packs.forEach { pack ->
            assertTrue(
                "Expected https url for ${pack.id}",
                pack.downloadUrl.startsWith("https://"),
            )
            assertTrue(
                "Expected .zip archive for ${pack.id}",
                pack.downloadUrl.endsWith(".zip"),
            )
        }
        assertTrue(packs.any { it.kind == DictionaryPackKind.MONOLINGUAL })
        assertTrue(packs.any { it.kind == DictionaryPackKind.BILINGUAL })
    }

    @Test
    fun `filter matches by language name and code`() {
        val frenchPacks = StarDictPackCatalog.filter("french")
        assertTrue(frenchPacks.any { it.id == "wikdict-en-fr" })
        assertTrue(frenchPacks.any { it.id == "wikdict-fr-en" })

        val wordnet = StarDictPackCatalog.filter("wordnet")
        assertEquals(listOf("wordnet-en"), wordnet.map { it.id })
    }
}
