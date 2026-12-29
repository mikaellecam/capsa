package app.capsa.feature.reader.book

import app.capsa.core.model.Chapter
import app.capsa.core.model.buildPageLocator
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

private const val LOCATOR_VERSION = 2

/** Where a book opens. [position] is null for a place saved before positions stopped depending on the screen. */
internal data class BookResume(
    val chapterIndex: Int,
    val pageOffset: Int = 0,
    val position: Double? = null,
)

/** The format shared by every device, described in docs/server-spec.md. */
internal fun buildEpubLocator(href: String, spineIndex: Int, inChapter: Double, overall: Float): String =
    buildJsonObject {
        put("v", LOCATOR_VERSION)
        put("href", href)
        put("spineIndex", spineIndex)
        put("inChapter", inChapter)
        put("overall", overall)
    }.toString()

/** Share of the chapter before the saved place, or null for the older formats, which only have a page number. */
internal fun Chapter.savedPosition(): Double? {
    val locator = progressLocator ?: return null
    // Comics store plain text here, which is no error.
    val json = runCatching { Json.parseToJsonElement(locator) as? JsonObject }.getOrNull() ?: return null
    if (json["v"]?.jsonPrimitive?.intOrNull != LOCATOR_VERSION) return null
    return json["inChapter"]?.jsonPrimitive?.doubleOrNull?.takeIf { it in 0.0..1.0 }
}

/** The place on screen. A chapter closed before it was laid out only has a page number. */
internal fun BookReaderUiState.currentLocator(): String {
    if (activeContent is ActiveBookContent.Pdf) return buildPageLocator(currentIndex, totalUnits)
    val position = positionInChapter
    val chapter = (activeContent as? ActiveBookContent.Epub)?.engine?.chapters?.getOrNull(currentIndex)
    if (position == null || chapter == null) return buildLocatorJson(currentIndex + 1, overallProgressFraction)
    return buildEpubLocator(chapter.href, currentIndex, position, overallProgressFraction)
}
