package app.capsa.source.local

import java.util.Locale

/** What the name of a comic says. [isTitled] is false for names like "v01" or "12 - Dawn", which do not name a series. */
internal data class ParsedComicName(
    val seriesTitle: String,
    val volume: Float?,
    val chapter: Float?,
    val isTitled: Boolean = true,
) {
    val isNumbered: Boolean get() = volume != null || chapter != null
}

internal object ComicNames {
    private const val NUMBER = """0*(\d+(?:\.\d+)?)"""
    private val BRACKET_TAG_REGEX = Regex("""(\[[^\]]*]|\([^)]*\))""")
    private val VOLUME_REGEX = Regex("""(?i)\b(?:vol\.?|volume|tome|v|t(?=\d))\s*$NUMBER""")
    private val CHAPTER_REGEX = Regex("""(?i)(?:\b(?:ch\.?|chapter|chapitre|ep\.?|episode|c)|#)\s*$NUMBER""")
    private val OUTER_SEPARATOR_REGEX = Regex("""^[\s\-–—:]+|[\s\-–—:]+$""")
    private val MULTI_SPACE_REGEX = Regex("""\s+""")
    private val LEADING_NUMBER_REGEX = Regex("""^$NUMBER(?:\s*[-–—.:]\s*.*)?$""")
    private val TRAILING_NUMBER_REGEX = Regex("""^(.*\D)\s$NUMBER$""")
    private val ONLY_NUMBER_REGEX = Regex("""^\D*?$NUMBER\D*$""")
    private val NOT_A_LETTER_REGEX = Regex("""[^\p{L}\p{N}]+""")

    fun parseFile(fileName: String): ParsedComicName {
        val name = fileName.substringBeforeLast('.')
        val parsed = parse(name)
        if (parsed.seriesTitle.isNotBlank()) return parsed
        return parsed.copy(seriesTitle = LocalImportSupport.stripExtension(fileName))
    }

    /** [name] is a folder, or a file without its extension. */
    fun parse(name: String): ParsedComicName {
        val cleaned = clean(name.replace(BRACKET_TAG_REGEX, " "))
        val volume = VOLUME_REGEX.find(cleaned)
        val chapter = CHAPTER_REGEX.find(cleaned)
        val markers = listOfNotNull(volume, chapter)
        val before = markers.minOfOrNull { it.range.first }?.let { withoutSeparator(cleaned.substring(0, it)) }

        // "Berserk v01 - The Black Swordsman" belongs to Berserk; "v01 - The Black Swordsman" has no other title.
        val title = before?.ifBlank { null }
            ?: withoutSeparator(markers.fold(cleaned) { rest, marker -> rest.replace(marker.value, " ") })
        return ParsedComicName(
            seriesTitle = title,
            volume = numberIn(volume),
            chapter = numberIn(chapter),
            isTitled = if (before != null) before.isNotBlank() else title.isNotBlank(),
        )
    }

    /** "012" or "12 - Dawn": a number that comes before anything else. */
    fun leadingNumber(name: String): Float? =
        numberIn(LEADING_NUMBER_REGEX.find(clean(name.replace(BRACKET_TAG_REGEX, " "))))

    /** "Berserk 12" is "Berserk" and 12, if other files show that it is not simply its title. */
    fun trailingNumber(name: String): Pair<String, Float>? {
        val match = TRAILING_NUMBER_REGEX.find(clean(name.replace(BRACKET_TAG_REGEX, " "))) ?: return null
        val title = withoutSeparator(match.groupValues[1])
        val number = match.groupValues[2].toFloatOrNull()
        return if (title.isBlank() || number == null) null else title to number
    }

    /** The volume and the chapter written anywhere in [text], tags in brackets included. */
    fun markersIn(text: String): Pair<Float?, Float?> {
        val cleaned = clean(text)
        return numberIn(VOLUME_REGEX.find(cleaned)) to numberIn(CHAPTER_REGEX.find(cleaned))
    }

    /** The number of a name that holds exactly one, such as "Berserk 03". */
    fun onlyNumberIn(text: String): Float? = numberIn(ONLY_NUMBER_REGEX.find(clean(text)))

    /** Titles that differ only by case, spaces or punctuation are the same series. */
    fun seriesKey(title: String): String =
        title.lowercase(Locale.ROOT).replace(NOT_A_LETTER_REGEX, " ").trim()

    private fun clean(name: String): String = name.replace('_', ' ').replace(MULTI_SPACE_REGEX, " ").trim()

    private fun withoutSeparator(text: String): String =
        text.replace(OUTER_SEPARATOR_REGEX, "").replace(MULTI_SPACE_REGEX, " ").trim()

    private fun numberIn(match: MatchResult?): Float? = match?.groupValues?.last()?.toFloatOrNull()
}

/**
 * Finds the series and the number of every comic of a folder import. Each path goes from the chosen folder to the file.
 * A name that says it all is used as it is. Otherwise the folder names the series, and a bare number only counts when
 * several files next to each other have one, so "Fahrenheit 451" stays a title. Null means no series was recognized.
 */
internal fun findSeriesOfFiles(paths: List<List<String>>): List<ParsedComicName?> {
    val names = paths.map { it.last().substringBeforeLast('.') }
    val siblingsWithNumberFirst = paths.indices
        .filter { ComicNames.leadingNumber(names[it]) != null }
        .groupingBy { paths[it].dropLast(1) }.eachCount()
    val siblingsWithNumberLast = paths.indices
        .mapNotNull { i -> ComicNames.trailingNumber(names[i])?.let { paths[i].dropLast(1) to it.first } }
        .groupingBy { it }.eachCount()

    return paths.mapIndexed { i, path ->
        val folders = path.dropLast(1)
        val parsed = ComicNames.parse(names[i])
        val leading = ComicNames.leadingNumber(names[i])
        val trailing = ComicNames.trailingNumber(names[i])
        when {
            parsed.isNumbered && parsed.isTitled -> parsed.copy(volume = parsed.volume ?: volumeOfFolder(folders))
            parsed.isNumbered -> namedByFolder(folders, parsed.volume, parsed.chapter)
            leading != null && siblingsWithNumberFirst.getValue(folders) > 1 -> namedByFolder(folders, null, leading)
            trailing != null && siblingsWithNumberLast.getValue(folders to trailing.first) > 1 ->
                ParsedComicName(trailing.first, volumeOfFolder(folders), trailing.second)
            else -> null
        }
    }
}

/** The number of the folder a file is in, when that folder is a volume: "Berserk/Volume 03/…". */
private fun volumeOfFolder(folders: List<String>): Float? =
    folders.lastOrNull()?.let(ComicNames::parse)?.takeIf { !it.isTitled }?.volume

private fun namedByFolder(folders: List<String>, volume: Float?, chapter: Float?): ParsedComicName? {
    var foundVolume = volume
    for (folder in folders.reversed()) {
        val parsed = ComicNames.parse(folder)
        foundVolume = foundVolume ?: parsed.volume
        if (parsed.isTitled && parsed.seriesTitle.isNotBlank()) {
            return ParsedComicName(parsed.seriesTitle, foundVolume, chapter)
        }
    }
    return null
}
