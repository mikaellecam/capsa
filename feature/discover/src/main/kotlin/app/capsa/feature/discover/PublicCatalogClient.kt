package app.capsa.feature.discover

import app.capsa.core.model.CatalogSearchItem
import app.capsa.core.model.MediaType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.TimeUnit

data class CatalogSearchResult(
    val items: List<CatalogSearchItem>,
    val isOfflineFallback: Boolean = false,
    val statusNote: String? = null,
)

/**
 * 100% FOSS public metadata search client ("IMDb for reading") powered by:
 * - Open Library Search API (Books)
 * - AniList Public GraphQL API (Manga & Webtoons, no authentication required)
 *
 * Includes a graceful offline fallback catalog whenever the device is offline or unreachable.
 */
class PublicCatalogClient(
    private val httpClient: OkHttpClient = defaultHttpClient,
    private val json: Json = defaultJson,
) {
    suspend fun searchAll(
        query: String,
        mediaFilter: MediaType? = null,
        limitPerProvider: Int = 10,
    ): CatalogSearchResult = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isBlank()) {
            val featured = featuredCatalog().filter { mediaFilter == null || it.mediaType == mediaFilter }
            return@withContext CatalogSearchResult(items = featured, isOfflineFallback = false)
        }

        val outcome = fetchFromProviders(trimmed, mediaFilter, limitPerProvider)
        if (outcome.networkSucceeded) {
            CatalogSearchResult(
                items = outcome.items,
                isOfflineFallback = false,
            )
        } else {
            val offlineMatches = searchOfflineFallback(trimmed, mediaFilter)
            CatalogSearchResult(
                items = offlineMatches,
                isOfflineFallback = true,
                statusNote = "Offline mode · Showing cached reference catalog",
            )
        }
    }

    suspend fun searchOpenLibrary(
        query: String,
        limit: Int = 10,
    ): List<CatalogSearchItem> = withContext(Dispatchers.IO) {
        val encoded = URLEncoder.encode(query.trim(), "UTF-8")
        val url = "https://openlibrary.org/search.json?q=$encoded&limit=$limit" +
            "&fields=key,title,author_name,first_publish_year,cover_i,number_of_pages_median,subject"

        val request = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .header("Accept", "application/json")
            .get()
            .build()

        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                error("Open Library HTTP ${response.code}")
            }
            parseOpenLibraryResponse(response.body?.string().orEmpty())
        }
    }

    suspend fun searchAniList(
        query: String,
        limit: Int = 10,
    ): List<CatalogSearchItem> = withContext(Dispatchers.IO) {
        val payload = AniListGraphQlRequest(
            query = ANILIST_MANGA_SEARCH_QUERY,
            variables = AniListSearchVariables(
                search = query.trim(),
                perPage = limit.coerceIn(1, 25),
            ),
        )
        val payloadJson = json.encodeToString(payload)
        val request = Request.Builder()
            .url("https://graphql.anilist.co")
            .header("User-Agent", USER_AGENT)
            .header("Accept", "application/json")
            .post(payloadJson.toRequestBody(JSON_MEDIA_TYPE))
            .build()

        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                error("AniList HTTP ${response.code}")
            }
            parseAniListResponse(response.body?.string().orEmpty())
        }
    }

    fun featuredCatalog(): List<CatalogSearchItem> = CURATED_CATALOG

    private suspend fun fetchFromProviders(
        query: String,
        mediaFilter: MediaType?,
        limitPerProvider: Int,
    ): ProviderSearchOutcome = coroutineScope {
        val queryBooks = shouldQueryBooks(mediaFilter)
        val queryAniList = shouldQueryAniList(mediaFilter)

        val booksDeferred = if (queryBooks) {
            async { runCatching { searchOpenLibrary(query, limitPerProvider) } }
        } else {
            null
        }
        val aniListDeferred = if (queryAniList) {
            async { runCatching { searchAniList(query, limitPerProvider) } }
        } else {
            null
        }

        val booksResult = booksDeferred?.await()
        val aniListResult = aniListDeferred?.await()
        val networkSucceeded = booksResult?.isSuccess == true || aniListResult?.isSuccess == true

        val books = booksResult?.getOrDefault(emptyList()).orEmpty()
        val comics = filterComicsByMediaType(
            items = aniListResult?.getOrDefault(emptyList()).orEmpty(),
            mediaFilter = mediaFilter,
        )

        ProviderSearchOutcome(
            items = interleave(books, comics),
            networkSucceeded = networkSucceeded,
        )
    }

    private fun shouldQueryBooks(mediaFilter: MediaType?): Boolean =
        mediaFilter == null || mediaFilter == MediaType.BOOK

    private fun shouldQueryAniList(mediaFilter: MediaType?): Boolean =
        mediaFilter == null || mediaFilter in AniListMediaTypes

    private fun filterComicsByMediaType(
        items: List<CatalogSearchItem>,
        mediaFilter: MediaType?,
    ): List<CatalogSearchItem> = when (mediaFilter) {
        MediaType.MANGA -> items.filter { it.mediaType == MediaType.MANGA }
        MediaType.WEBTOON -> items.filter { it.mediaType == MediaType.WEBTOON }
        else -> items
    }

    private fun parseOpenLibraryResponse(body: String): List<CatalogSearchItem> {
        val parsed = json.decodeFromString<OpenLibrarySearchResponse>(body)
        return parsed.docs.mapNotNull(::mapOpenLibraryDoc)
    }

    private fun mapOpenLibraryDoc(doc: OpenLibraryDoc): CatalogSearchItem? {
        val title = doc.title?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val rawKey = doc.key?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val externalId = rawKey.removePrefix("/works/").removePrefix("/")
        val coverUrl = doc.coverId?.let { id -> "https://covers.openlibrary.org/b/id/$id-L.jpg" }
        val tags = extractOpenLibraryTags(doc.subjects)
        val authors = doc.authorNames.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(3)

        return CatalogSearchItem(
            externalId = externalId,
            provider = "Open Library",
            mediaType = MediaType.BOOK,
            title = title,
            authors = authors,
            coverUrl = coverUrl,
            description = buildOpenLibraryDescription(doc.firstPublishYear, tags),
            year = doc.firstPublishYear,
            communityScore = null,
            pageOrChapterHint = doc.medianPages?.takeIf { it > 0 }?.let { "$it pages" },
            tags = tags,
        )
    }

    private fun extractOpenLibraryTags(subjects: List<String>): List<String> =
        subjects
            .map { it.trim() }
            .filter { it.length in 2..28 }
            .distinct()
            .take(4)

    private fun buildOpenLibraryDescription(
        firstPublishYear: Int?,
        tags: List<String>,
    ): String? = buildString {
        firstPublishYear?.let { append("First published in $it.") }
        if (tags.isNotEmpty()) {
            if (isNotEmpty()) append(" ")
            append("Subjects: ${tags.joinToString(", ")}.")
        }
    }.takeIf { it.isNotBlank() }

    private fun parseAniListResponse(body: String): List<CatalogSearchItem> {
        val parsed = json.decodeFromString<AniListGraphQlResponse>(body)
        return parsed.data?.page?.media.orEmpty().mapNotNull(::mapAniListMedia)
    }

    private fun mapAniListMedia(media: AniListMedia): CatalogSearchItem? {
        val resolvedTitle = resolveAniListTitle(media.title) ?: return null
        val isWebtoon = isAniListWebtoon(media)
        val authors = extractAniListAuthors(media.staff)

        return CatalogSearchItem(
            externalId = media.id.toString(),
            provider = "AniList",
            mediaType = if (isWebtoon) MediaType.WEBTOON else MediaType.MANGA,
            title = resolvedTitle,
            authors = authors,
            coverUrl = media.coverImage?.extraLarge ?: media.coverImage?.large,
            description = stripHtml(media.description),
            year = media.startDate?.year,
            communityScore = media.averageScore?.let { (it / 10f).coerceIn(0f, 10f) },
            pageOrChapterHint = buildAniListChapterHint(media, isWebtoon),
            tags = media.genres.distinct().take(4),
        )
    }

    private fun resolveAniListTitle(title: AniListTitle?): String? {
        if (title == null) return null
        val candidates = listOf(title.english, title.romaji, title.native)
        return candidates.firstNotNullOfOrNull { value -> value?.trim()?.takeIf { it.isNotEmpty() } }
    }

    private fun isAniListWebtoon(media: AniListMedia): Boolean {
        val origin = media.countryOfOrigin?.uppercase(Locale.ROOT)
        if (origin in WebtoonOrigins) return true
        return media.genres.any { it.lowercase(Locale.ROOT) in WebtoonGenres }
    }

    private fun extractAniListAuthors(staff: AniListStaffConnection?): List<String> =
        staff?.nodes
            .orEmpty()
            .mapNotNull { it.name?.full?.trim()?.takeIf { name -> name.isNotEmpty() } }
            .distinct()
            .take(3)

    private fun buildAniListChapterHint(
        media: AniListMedia,
        isWebtoon: Boolean,
    ): String? {
        val chapters = media.chapters
        if (chapters != null && chapters > 0) {
            return if (isWebtoon) "$chapters episodes" else "$chapters chapters"
        }
        val volumes = media.volumes
        if (volumes != null && volumes > 0) {
            return "$volumes volumes"
        }
        return null
    }

    private fun searchOfflineFallback(
        query: String,
        mediaFilter: MediaType?,
    ): List<CatalogSearchItem> {
        val needle = query.lowercase(Locale.ROOT)
        val filteredByType = CURATED_CATALOG.filter { mediaFilter == null || it.mediaType == mediaFilter }
        val exactMatches = filteredByType.filter { item -> matchesOfflineQuery(item, needle) }
        return exactMatches.ifEmpty { filteredByType.take(6) }
    }

    private fun matchesOfflineQuery(
        item: CatalogSearchItem,
        needle: String,
    ): Boolean {
        val directMatch = item.title.contains(needle, ignoreCase = true) ||
            item.provider.contains(needle, ignoreCase = true)
        if (directMatch) return true
        return item.authors.any { it.contains(needle, ignoreCase = true) } ||
            item.tags.any { it.contains(needle, ignoreCase = true) }
    }

    private fun interleave(
        first: List<CatalogSearchItem>,
        second: List<CatalogSearchItem>,
    ): List<CatalogSearchItem> {
        val maxLen = maxOf(first.size, second.size)
        return buildList(first.size + second.size) {
            for (i in 0 until maxLen) {
                if (i < first.size) add(first[i])
                if (i < second.size) add(second[i])
            }
        }
    }

    private fun stripHtml(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        return raw
            .replace(Regex("(?i)<br\\s*/?>"), "\n")
            .replace(Regex("<[^>]+>"), "")
            .replace("&quot;", "\"")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&#39;", "'")
            .replace(Regex("\\n{3,}"), "\n\n")
            .trim()
            .takeIf { it.isNotEmpty() }
    }

    private data class ProviderSearchOutcome(
        val items: List<CatalogSearchItem>,
        val networkSucceeded: Boolean,
    )

    companion object {
        private const val USER_AGENT = "Capsa/1.0 (FOSS Android Reading Hub)"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private val AniListMediaTypes = setOf(MediaType.MANGA, MediaType.WEBTOON)
        private val WebtoonOrigins = setOf("KR", "CN")
        private val WebtoonGenres = setOf("manhwa", "webtoon")

        private val defaultJson = Json {
            ignoreUnknownKeys = true
            isLenient = true
        }

        private val defaultHttpClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(15, TimeUnit.SECONDS)
                .writeTimeout(10, TimeUnit.SECONDS)
                .build()
        }

        val CURATED_CATALOG: List<CatalogSearchItem> = DefaultCuratedCatalog
    }
}
