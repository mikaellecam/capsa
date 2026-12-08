package app.capsa.core.designsystem.fonts

import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

internal data class ParsedFontFace(
    val weight: Int,
    val isItalic: Boolean,
    val url: String,
)

@Serializable
private data class FontsourceRawEntry(
    val id: String = "",
    val family: String = "",
    val category: String = "",
    val subsets: List<String> = emptyList(),
)

internal object FontCssParser {
    private val fontFaceBlockRegex = Regex("""@font-face\s*\{([^}]*)\}""", setOf(RegexOption.IGNORE_CASE))
    private val styleRegex = Regex("""font-style\s*:\s*([a-zA-Z]+)""", setOf(RegexOption.IGNORE_CASE))
    private val weightRegex = Regex("""font-weight\s*:\s*(\d+)""", setOf(RegexOption.IGNORE_CASE))
    private val urlRegex = Regex("""url\((['"]?)(https?://[^'")\s]+)\1\)""", setOf(RegexOption.IGNORE_CASE))

    private val catalogJson = Json { ignoreUnknownKeys = true }

    fun parseGoogleFontsCss(css: String): List<ParsedFontFace> {
        val faces = mutableListOf<ParsedFontFace>()
        fontFaceBlockRegex.findAll(css).forEach { match ->
            val body = match.groupValues[1]
            val url = urlRegex.find(body)?.groupValues?.get(2) ?: return@forEach
            val isItalic = styleRegex.find(body)?.groupValues?.get(1)
                ?.equals("italic", ignoreCase = true) == true
            val weight = weightRegex.find(body)?.groupValues?.get(1)?.toIntOrNull() ?: NORMAL_WEIGHT
            faces.add(ParsedFontFace(weight = weight, isItalic = isItalic, url = url))
        }
        return faces
    }

    fun parseFontsourceCatalog(rawJson: String): List<FontCatalogEntry> {
        val raw = runCatching {
            catalogJson.decodeFromString(ListSerializer(FontsourceRawEntry.serializer()), rawJson)
        }.getOrDefault(emptyList())

        val curatedById = CuratedCapsaFonts.associateBy { it.id }
        val merged = LinkedHashMap<String, FontCatalogEntry>()
        CuratedCapsaFonts.forEach { merged[it.id] = it }

        raw.forEach { item ->
            val cleanId = item.id.trim().lowercase()
            val cleanFamily = item.family.trim()
            if (cleanId.isEmpty() || cleanFamily.isEmpty()) return@forEach
            if (item.subsets.isNotEmpty() && "latin" !in item.subsets) return@forEach
            if (cleanId in curatedById) return@forEach
            merged[cleanId] = FontCatalogEntry(
                id = cleanId,
                displayName = cleanFamily,
                category = mapFontsourceCategory(item.category),
                tagline = "Open-source ${item.category.ifBlank { "font" }}",
            )
        }
        return merged.values.toList()
    }

    fun detectValidatedFontExtension(bytes: ByteArray): String? {
        if (bytes.size < 4 || bytes.size > MAX_FONT_FILE_BYTES) return null
        val header = ((bytes[0].toInt() and 0xFF) shl 24) or
            ((bytes[1].toInt() and 0xFF) shl 16) or
            ((bytes[2].toInt() and 0xFF) shl 8) or
            (bytes[3].toInt() and 0xFF)

        return when (header) {
            MAGIC_TTF_SFNT, MAGIC_TTF_TRUE, MAGIC_TTF_TTCF -> "ttf"
            MAGIC_OTF_OTTO -> "otf"
            MAGIC_WOFF2 -> "woff2"
            else -> null
        }
    }

    private fun mapFontsourceCategory(raw: String): FontCategory = when (raw.lowercase()) {
        "serif" -> FontCategory.SERIF
        "monospace" -> FontCategory.MONO
        "handwriting", "display" -> FontCategory.CASUAL
        else -> FontCategory.SANS
    }

    private const val NORMAL_WEIGHT = 400
    private const val MAX_FONT_FILE_BYTES = 15 * 1024 * 1024
    private const val MAGIC_TTF_SFNT = 0x00010000
    private const val MAGIC_TTF_TRUE = 0x74727565
    private const val MAGIC_TTF_TTCF = 0x74746366
    private const val MAGIC_OTF_OTTO = 0x4F54544F
    private const val MAGIC_WOFF2 = 0x774F4632
}
