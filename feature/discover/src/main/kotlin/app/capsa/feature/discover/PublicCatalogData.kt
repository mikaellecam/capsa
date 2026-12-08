package app.capsa.feature.discover

import app.capsa.core.model.CatalogSearchItem
import app.capsa.core.model.MediaType
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
internal data class OpenLibrarySearchResponse(
    val docs: List<OpenLibraryDoc> = emptyList(),
)

@Serializable
internal data class OpenLibraryDoc(
    val key: String? = null,
    val title: String? = null,
    @SerialName("author_name") val authorNames: List<String> = emptyList(),
    @SerialName("first_publish_year") val firstPublishYear: Int? = null,
    @SerialName("cover_i") val coverId: Long? = null,
    @SerialName("number_of_pages_median") val medianPages: Int? = null,
    @SerialName("subject") val subjects: List<String> = emptyList(),
)

@Serializable
internal data class AniListGraphQlRequest(
    val query: String,
    val variables: AniListSearchVariables,
)

@Serializable
internal data class AniListSearchVariables(
    val search: String,
    val perPage: Int,
)

@Serializable
internal data class AniListGraphQlResponse(
    val data: AniListData? = null,
)

@Serializable
internal data class AniListData(
    @SerialName("Page") val page: AniListPage? = null,
)

@Serializable
internal data class AniListPage(
    val media: List<AniListMedia> = emptyList(),
)

@Serializable
internal data class AniListMedia(
    val id: Int,
    val title: AniListTitle? = null,
    val countryOfOrigin: String? = null,
    val chapters: Int? = null,
    val volumes: Int? = null,
    val averageScore: Int? = null,
    val startDate: AniListFuzzyDate? = null,
    val genres: List<String> = emptyList(),
    val description: String? = null,
    val coverImage: AniListCoverImage? = null,
    val staff: AniListStaffConnection? = null,
)

@Serializable
internal data class AniListTitle(
    val english: String? = null,
    val romaji: String? = null,
    val native: String? = null,
)

@Serializable
internal data class AniListFuzzyDate(
    val year: Int? = null,
)

@Serializable
internal data class AniListCoverImage(
    val extraLarge: String? = null,
    val large: String? = null,
)

@Serializable
internal data class AniListStaffConnection(
    val nodes: List<AniListStaffNode> = emptyList(),
)

@Serializable
internal data class AniListStaffNode(
    val name: AniListStaffName? = null,
)

@Serializable
internal data class AniListStaffName(
    val full: String? = null,
)

internal const val ANILIST_MANGA_SEARCH_QUERY = """
    query (${'$'}search: String, ${'$'}perPage: Int) {
      Page(page: 1, perPage: ${'$'}perPage) {
        media(search: ${'$'}search, type: MANGA, sort: POPULARITY_DESC) {
          id
          title {
            english
            romaji
            native
          }
          countryOfOrigin
          chapters
          volumes
          averageScore
          startDate {
            year
          }
          genres
          description(asHtml: false)
          coverImage {
            extraLarge
            large
          }
          staff(perPage: 3) {
            nodes {
              name {
                full
              }
            }
          }
        }
      }
    }
"""

internal val DefaultCuratedCatalog: List<CatalogSearchItem> = listOf(
    CatalogSearchItem(
        externalId = "OL15358691W",
        provider = "Open Library",
        mediaType = MediaType.BOOK,
        title = "The Way of Kings",
        authors = listOf("Brandon Sanderson"),
        coverUrl = "https://covers.openlibrary.org/b/id/14625765-L.jpg",
        description = "Roshar is a world of stone and storms where four disparate souls " +
            "are drawn into an ancient war returning to the Shattered Plains.",
        year = 2010,
        communityScore = 9.3f,
        pageOrChapterHint = "1007 pages",
        tags = listOf("Epic Fantasy", "Stormlight"),
    ),
    CatalogSearchItem(
        externalId = "30001",
        provider = "AniList",
        mediaType = MediaType.MANGA,
        title = "Monster",
        authors = listOf("Naoki Urasawa"),
        coverUrl = "https://s4.anilist.co/file/anilistcdn/media/manga/cover/large/bx30001-Vft5NxUBHbjJ.jpg",
        description = "Brilliant neurosurgeon Kenzo Tenma chooses to save a young boy over a prominent " +
            "politician—setting off a haunting psychological pursuit across Germany.",
        year = 1994,
        communityScore = 9.1f,
        pageOrChapterHint = "162 chapters",
        tags = listOf("Mystery", "Psychological", "Thriller"),
    ),
    CatalogSearchItem(
        externalId = "108556",
        provider = "AniList",
        mediaType = MediaType.WEBTOON,
        title = "The Beginning After the End",
        authors = listOf("TurtleMe", "Fuyuki23"),
        coverUrl = "https://s4.anilist.co/file/anilistcdn/media/manga/cover/large/bx108556-7fV4xQ2gH4vI.jpg",
        description = "King Grey is reborn in a world of magic and monsters " +
            "with a second chance to live for the people he loves.",
        year = 2018,
        communityScore = 8.4f,
        pageOrChapterHint = "190+ episodes",
        tags = listOf("Action", "Fantasy", "Adventure"),
    ),
    CatalogSearchItem(
        externalId = "OL20647855W",
        provider = "Open Library",
        mediaType = MediaType.BOOK,
        title = "Piranesi",
        authors = listOf("Susanna Clarke"),
        coverUrl = "https://covers.openlibrary.org/b/id/10397845-L.jpg",
        description = "Piranesi lives in the House—an infinite labyrinth of classical halls " +
            "where an ocean is imprisoned and tides thunder up the staircases.",
        year = 2020,
        communityScore = 8.8f,
        pageOrChapterHint = "272 pages",
        tags = listOf("Fantasy", "Mystery", "Literary"),
    ),
    CatalogSearchItem(
        externalId = "30003",
        provider = "AniList",
        mediaType = MediaType.MANGA,
        title = "20th Century Boys",
        authors = listOf("Naoki Urasawa"),
        coverUrl = "https://s4.anilist.co/file/anilistcdn/media/manga/cover/large/bx30003-8kS7d5p6Q0aN.jpg",
        description = "A childhood notebook of apocalyptic fantasies becomes reality decades later " +
            "under the symbol of a mysterious cult leader known only as Friend.",
        year = 1999,
        communityScore = 8.9f,
        pageOrChapterHint = "249 chapters",
        tags = listOf("Sci-Fi", "Mystery", "Drama"),
    ),
    CatalogSearchItem(
        externalId = "OL450063W",
        provider = "Open Library",
        mediaType = MediaType.BOOK,
        title = "The Count of Monte Cristo",
        authors = listOf("Alexandre Dumas"),
        coverUrl = "https://covers.openlibrary.org/b/id/12818862-L.jpg",
        description = "Betrayed and imprisoned in the Chateau d'If, Edmond Dantes escapes to uncover a " +
            "legendary treasure and orchestrate a sweeping reckoning. Available free on Standard Ebooks.",
        year = 1844,
        communityScore = 9.4f,
        pageOrChapterHint = "1276 pages",
        tags = listOf("Public Domain", "Classic", "Adventure"),
    ),
    CatalogSearchItem(
        externalId = "86964",
        provider = "AniList",
        mediaType = MediaType.WEBTOON,
        title = "Bastard",
        authors = listOf("Carnby Kim", "Youngchan Hwang"),
        coverUrl = "https://s4.anilist.co/file/anilistcdn/media/manga/cover/large/bx86964-3Y3zF4a1L8eL.jpg",
        description = "A quiet high school student lives with a terrifying secret: " +
            "his wealthy, smiling father is a serial killer who forces him to act as an accomplice.",
        year = 2014,
        communityScore = 8.6f,
        pageOrChapterHint = "94 episodes",
        tags = listOf("Thriller", "Psychological", "Horror"),
    ),
    CatalogSearchItem(
        externalId = "OL45804W",
        provider = "Open Library",
        mediaType = MediaType.BOOK,
        title = "Frankenstein",
        authors = listOf("Mary Shelley"),
        coverUrl = "https://covers.openlibrary.org/b/id/12752093-L.jpg",
        description = "Victor Frankenstein's obsession with creating life unleashes a tragic pursuit " +
            "from Geneva to the Arctic ice. Available free on Standard Ebooks.",
        year = 1818,
        communityScore = 8.7f,
        pageOrChapterHint = "280 pages",
        tags = listOf("Public Domain", "Gothic", "Sci-Fi"),
    ),
    CatalogSearchItem(
        externalId = "46765",
        provider = "AniList",
        mediaType = MediaType.MANGA,
        title = "Kingdom",
        authors = listOf("Yasuhisa Hara"),
        coverUrl = "https://s4.anilist.co/file/anilistcdn/media/manga/cover/large/bx46765-c2e19e22f89f.jpg",
        description = "In China's Warring States era, war orphan Xin dreams of becoming the greatest " +
            "general under the heavens alongside young King Ying Zheng.",
        year = 2006,
        communityScore = 9.0f,
        pageOrChapterHint = "800+ chapters",
        tags = listOf("Historical", "Action", "Strategy"),
    ),
)
