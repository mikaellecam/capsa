package app.capsa.core.designsystem.fonts

import kotlinx.serialization.Serializable

@Serializable
enum class FontCategory(val label: String) {
    SERIF("Serif"),
    SANS("Sans"),
    CASUAL("Casual"),
    MONO("Mono"),
}

enum class FontPickerMode {
    BOOK_READER,
    APP_UI,
}

@Serializable
data class FontCatalogEntry(
    val id: String,
    val displayName: String,
    val category: FontCategory,
    val tagline: String = "",
    val featuredForBooks: Boolean = false,
    val featuredForUi: Boolean = false,
)

@Serializable
data class InstalledFont(
    val id: String,
    val displayName: String,
    val category: FontCategory = FontCategory.SANS,
    val isCustomImport: Boolean = false,
    val regularFileName: String,
    val boldFileName: String? = null,
    val italicFileName: String? = null,
    val boldItalicFileName: String? = null,
    val supportsAppUi: Boolean = true,
    val sizeBytes: Long = 0L,
)

object CapsaFontIds {
    const val SYSTEM_SANS: String = "system_sans"
    const val SYSTEM_SERIF: String = "system_serif"
    const val SYSTEM_MONO: String = "system_mono"

    fun isSystemFont(id: String): Boolean = when (id.lowercase()) {
        SYSTEM_SANS, "sans", SYSTEM_SERIF, "serif", SYSTEM_MONO, "mono", "monospace" -> true
        else -> false
    }

    fun normalizeId(raw: String): String = when (raw.lowercase()) {
        "sans", SYSTEM_SANS -> SYSTEM_SANS
        "serif", SYSTEM_SERIF -> SYSTEM_SERIF
        "mono", "monospace", SYSTEM_MONO -> SYSTEM_MONO
        else -> raw.trim().lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-')
    }
}

val CuratedCapsaFonts: List<FontCatalogEntry> = listOf(
    FontCatalogEntry(
        id = "literata",
        displayName = "Literata",
        category = FontCategory.SERIF,
        tagline = "Google Play Books reading serif",
        featuredForBooks = true,
    ),
    FontCatalogEntry(
        id = "eb-garamond",
        displayName = "EB Garamond",
        category = FontCategory.SERIF,
        tagline = "Classic literary book serif",
        featuredForBooks = true,
    ),
    FontCatalogEntry(
        id = "lora",
        displayName = "Lora",
        category = FontCategory.SERIF,
        tagline = "Warm contemporary novel serif",
        featuredForBooks = true,
    ),
    FontCatalogEntry(
        id = "merriweather",
        displayName = "Merriweather",
        category = FontCategory.SERIF,
        tagline = "High-legibility screen serif",
        featuredForBooks = true,
    ),
    FontCatalogEntry(
        id = "crimson-pro",
        displayName = "Crimson Pro",
        category = FontCategory.SERIF,
        tagline = "Crisp editorial book face",
        featuredForBooks = true,
    ),
    FontCatalogEntry(
        id = "newsreader",
        displayName = "Newsreader",
        category = FontCategory.SERIF,
        tagline = "Long-form reading serif",
        featuredForBooks = true,
    ),
    FontCatalogEntry(
        id = "libre-baskerville",
        displayName = "Libre Baskerville",
        category = FontCategory.SERIF,
        tagline = "Timeless print book serif",
        featuredForBooks = true,
    ),
    FontCatalogEntry(
        id = "spectral",
        displayName = "Spectral",
        category = FontCategory.SERIF,
        tagline = "Sharp screen-tuned serif",
        featuredForBooks = true,
    ),
    FontCatalogEntry(
        id = "inter",
        displayName = "Inter",
        category = FontCategory.SANS,
        tagline = "Crisp modern UI & reading sans",
        featuredForBooks = true,
        featuredForUi = true,
    ),
    FontCatalogEntry(
        id = "atkinson-hyperlegible",
        displayName = "Atkinson Hyperlegible",
        category = FontCategory.SANS,
        tagline = "Designed for effortless clarity",
        featuredForBooks = true,
        featuredForUi = true,
    ),
    FontCatalogEntry(
        id = "lexend",
        displayName = "Lexend",
        category = FontCategory.SANS,
        tagline = "Tuned for reading fluency",
        featuredForBooks = true,
        featuredForUi = true,
    ),
    FontCatalogEntry(
        id = "open-sans",
        displayName = "Open Sans",
        category = FontCategory.SANS,
        tagline = "Clean neutral humanist sans",
        featuredForBooks = true,
        featuredForUi = true,
    ),
    FontCatalogEntry(
        id = "plus-jakarta-sans",
        displayName = "Plus Jakarta Sans",
        category = FontCategory.SANS,
        tagline = "Geometric modern UI sans",
        featuredForUi = true,
    ),
    FontCatalogEntry(
        id = "nunito",
        displayName = "Nunito",
        category = FontCategory.SANS,
        tagline = "Soft rounded reading sans",
        featuredForBooks = true,
        featuredForUi = true,
    ),
    FontCatalogEntry(
        id = "dm-sans",
        displayName = "DM Sans",
        category = FontCategory.SANS,
        tagline = "Minimal editorial sans",
        featuredForUi = true,
    ),
    FontCatalogEntry(
        id = "comic-neue",
        displayName = "Comic Neue",
        category = FontCategory.CASUAL,
        tagline = "Open-source Comic Sans style",
        featuredForBooks = true,
        featuredForUi = true,
    ),
    FontCatalogEntry(
        id = "patrick-hand",
        displayName = "Patrick Hand",
        category = FontCategory.CASUAL,
        tagline = "Friendly handwritten style",
        featuredForBooks = true,
    ),
    FontCatalogEntry(
        id = "jetbrains-mono",
        displayName = "JetBrains Mono",
        category = FontCategory.MONO,
        tagline = "Clean developer monospace",
        featuredForBooks = true,
        featuredForUi = true,
    ),
    FontCatalogEntry(
        id = "fira-code",
        displayName = "Fira Code",
        category = FontCategory.MONO,
        tagline = "Crisp technical monospace",
        featuredForUi = true,
    ),
)
