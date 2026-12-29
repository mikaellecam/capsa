package app.capsa.core.model

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import kotlin.math.roundToLong

/*
 * Places in comics, webtoons and PDFs, saved in `Chapter.progressLocator` in the format shared by every device
 * (docs/server-spec.md, section 4). They count from 1 there, and from 0 in the code.
 */

private const val LOCATOR_VERSION = 2

/** Fine enough for one pixel of the tallest strip that can be opened. */
private const val IN_IMAGE_STEPS = 1_000_000.0

/** Counted in the whole file, even when the file holds several volumes. [inPage] is the share of the page above it. */
data class FilePosition(val page: Int, val inPage: Double = 0.0)

fun buildPageLocator(page: Int, pageCount: Int): String = buildJsonObject {
    put("v", LOCATOR_VERSION)
    put("page", page + 1)
    put("pages", pageCount)
}.toString()

fun buildStripLocator(position: FilePosition, imageCount: Int): String = buildJsonObject {
    put("v", LOCATOR_VERSION)
    put("image", position.page + 1)
    put("inImage", (position.inPage.coerceIn(0.0, 1.0) * IN_IMAGE_STEPS).roundToLong() / IN_IMAGE_STEPS)
    put("images", imageCount)
}.toString()

/**
 * The saved place, or null for the older formats, which leave `currentPage` to go by. A page and a webtoon image are
 * read alike: a title can be switched from one reader to the other.
 */
fun Chapter.savedFilePosition(): FilePosition? {
    val locator = progressLocator ?: return null
    // Older versions stored plain text here, which is no error.
    val json = runCatching { Json.parseToJsonElement(locator) as? JsonObject }.getOrNull() ?: return null
    if (json.number("v")?.intOrNull != LOCATOR_VERSION) return null
    val page = (json.number("page") ?: json.number("image"))?.intOrNull?.takeIf { it >= 1 } ?: return null
    return FilePosition(page - 1, json.number("inImage")?.doubleOrNull?.takeIf { it in 0.0..1.0 } ?: 0.0)
}

private fun JsonObject.number(key: String): JsonPrimitive? = this[key] as? JsonPrimitive
