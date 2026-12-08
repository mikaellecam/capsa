package app.capsa.feature.discover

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
