package app.capsa.feature.library

import app.capsa.core.model.MediaType
import app.capsa.core.model.ReadingStatus
import app.capsa.core.model.SourceType
import java.util.Locale
import kotlin.math.roundToInt

internal fun MediaType.shortBadge(): String = when (this) {
    MediaType.BOOK -> "BOOK"
    MediaType.MANGA -> "MANGA"
    MediaType.WEBTOON -> "TOON"
    MediaType.AUDIOBOOK -> "AUDIO"
}

internal fun MediaType.displayLabel(): String = when (this) {
    MediaType.BOOK -> "Book"
    MediaType.MANGA -> "Manga"
    MediaType.WEBTOON -> "Webtoon"
    MediaType.AUDIOBOOK -> "Audiobook"
}

internal fun ReadingStatus.displayLabel(): String = when (this) {
    ReadingStatus.READING -> "Reading"
    ReadingStatus.PLAN_TO_READ -> "Plan to Read"
    ReadingStatus.COMPLETED -> "Completed"
    ReadingStatus.ON_HOLD -> "On Hold"
    ReadingStatus.DROPPED -> "Dropped"
    ReadingStatus.UNTRACKED -> "Untracked"
}

internal fun SourceType.displayLabel(): String = when (this) {
    SourceType.LOCAL_FILE -> "Local File"
    SourceType.OPDS -> "OPDS Catalog"
    SourceType.KAVITA -> "Kavita"
    SourceType.KOMGA -> "Komga"
    SourceType.SUWAYOMI -> "Suwayomi"
    SourceType.JS_PLUGIN -> "Extension"
    SourceType.WEB -> "Website"
    SourceType.CAPSA_SERVER -> "Capsa Server"
}

internal fun formatRatingCompact(rating: Float): String {
    val rounded = (rating * 10f).roundToInt() / 10f
    return if (rounded == rounded.toInt().toFloat()) {
        rounded.toInt().toString()
    } else {
        String.format(Locale.US, "%.1f", rounded)
    }
}
