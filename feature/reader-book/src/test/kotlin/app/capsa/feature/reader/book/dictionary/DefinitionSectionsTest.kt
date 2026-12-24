package app.capsa.feature.reader.book.dictionary

import org.junit.Assert.assertEquals
import org.junit.Test

class DefinitionSectionsTest {
    @Test
    fun `own definition comes first, then definitions, then translations`() {
        val hits = listOf(
            StarDictHit("wikdict-en-fr", "WikDict", "light", "raw noun", "noun: lumière"),
            StarDictHit("wikdict-en-fr", "WikDict", "light", "raw verb", "verb: allumer"),
            StarDictHit("wordnet-en", "WordNet", "light", "visible radiation"),
        )
        assertEquals(
            listOf(
                DefinitionSection(OWN_DEFINITION_LABEL, "the magic sword"),
                DefinitionSection("WordNet", "visible radiation"),
                DefinitionSection("WikDict", "noun: lumière\n\nverb: allumer"),
            ),
            buildDefinitionSections("the magic sword", hits),
        )
    }
}
