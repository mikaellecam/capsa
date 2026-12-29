package app.capsa

import android.net.Uri
import app.capsa.core.model.MediaType
import app.capsa.core.model.Work

internal object CapsaRoutes {
    const val WORK_DETAILS = "work/{workId}"
    const val READER_BOOK = "reader/book/{workId}?chapter={chapter}"
    const val READER_MANGA = "reader/manga/{workId}?chapter={chapter}"
    const val READER_WEBTOON = "reader/webtoon/{workId}?chapter={chapter}"
    const val NEXT_READS = "next_reads"
    const val SMART_BROWSER = "smart_browser?query={query}&type={type}&series={series}&resume={resume}"
    const val FOLLOW_SERIES = "follow_series/{workId}"
    const val SOURCES_PLUGINS = "sources_plugins"
    const val SEARCH_SITES = "search_sites"
    const val SERVERS = "servers"
    const val CAPSA_SERVER = "capsa_server"
    const val ACTIVITY_STATS = "activity_stats"
    const val THEME_STUDIO = "theme_studio"
    const val EBOOK_READING_SETTINGS = "ebook_reading_settings"
    const val READER_STATUS_BAR_SETTINGS = "reader_status_bar_settings"
    const val OFFLINE_DICTIONARIES = "offline_dictionaries"
    const val SECURITY_GATE = "security_gate"
    const val DATA_BACKUP = "data_backup"

    fun workDetails(workId: String) = "work/$workId"
    fun readerBook(workId: String, chapter: Int = -1) = "reader/book/$workId?chapter=$chapter"
    fun readerManga(workId: String, chapter: Int = -1) = "reader/manga/$workId?chapter=$chapter"
    fun readerWebtoon(workId: String, chapter: Int = -1) = "reader/webtoon/$workId?chapter=$chapter"
    fun smartBrowser(query: String?, mediaType: MediaType): String =
        "smart_browser?query=${Uri.encode(query.orEmpty())}&type=${mediaType.name}"

    /** Opens the website of a followed series at its current chapter. */
    fun webSeries(work: Work, resume: Boolean): String =
        smartBrowser(work.title, work.mediaType) + "&series=${work.id}&resume=$resume"
    fun followSeries(onlineWorkId: String) = "follow_series/$onlineWorkId"
}
