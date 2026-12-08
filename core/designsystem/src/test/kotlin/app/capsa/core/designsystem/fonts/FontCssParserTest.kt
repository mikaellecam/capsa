package app.capsa.core.designsystem.fonts

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FontCssParserTest {

    @Test
    fun `parseGoogleFontsCss extracts regular bold and italic ttf variants`() {
        val sampleCss = """
            @font-face {
              font-family: 'Literata';
              font-style: italic;
              font-weight: 400;
              font-display: swap;
              src: url(https://fonts.gstatic.com/s/literata/v35/italic.ttf) format('truetype');
            }
            @font-face {
              font-family: 'Literata';
              font-style: normal;
              font-weight: 400;
              font-display: swap;
              src: url(https://fonts.gstatic.com/s/literata/v35/regular.ttf) format('truetype');
            }
            @font-face {
              font-family: 'Literata';
              font-style: normal;
              font-weight: 700;
              font-display: swap;
              src: url(https://fonts.gstatic.com/s/literata/v35/bold.ttf) format('truetype');
            }
        """.trimIndent()

        val parsed = FontCssParser.parseGoogleFontsCss(sampleCss)
        assertEquals(3, parsed.size)
        assertTrue(parsed.any { it.weight == 400 && !it.isItalic && it.url.endsWith("regular.ttf") })
        assertTrue(parsed.any { it.weight == 700 && !it.isItalic && it.url.endsWith("bold.ttf") })
        assertTrue(parsed.any { it.weight == 400 && it.isItalic && it.url.endsWith("italic.ttf") })
    }

    @Test
    fun `detectValidatedFontExtension validates magic bytes for ttf otf woff2 and rejects html`() {
        assertEquals("ttf", FontCssParser.detectValidatedFontExtension(byteArrayOf(0x00, 0x01, 0x00, 0x00, 0x01)))
        assertEquals("otf", FontCssParser.detectValidatedFontExtension("OTTO1234".toByteArray()))
        assertEquals("woff2", FontCssParser.detectValidatedFontExtension("wOF21234".toByteArray()))
        assertNull(FontCssParser.detectValidatedFontExtension("<html>not a font</html>".toByteArray()))
        assertNull(FontCssParser.detectValidatedFontExtension(byteArrayOf(0x00, 0x01)))
    }

    @Test
    fun `parseFontsourceCatalog keeps curated fonts and merges latin catalog entries`() {
        val rawJson = """
            [
              {"id":"inter","family":"Inter","category":"sans-serif","subsets":["latin"]},
              {"id":"garamond-test","family":"Garamond Test","category":"serif","subsets":["latin"]},
              {"id":"cyrillic-only","family":"Cyrillic Only","category":"serif","subsets":["cyrillic"]}
            ]
        """.trimIndent()

        val entries = FontCssParser.parseFontsourceCatalog(rawJson)
        assertTrue(entries.any { it.id == "literata" && it.featuredForBooks })
        assertTrue(entries.any { it.id == "garamond-test" && it.category == FontCategory.SERIF })
        assertFalse(entries.any { it.id == "cyrillic-only" })
    }
}
