package app.capsa.source.server

import app.capsa.core.model.MediaType
import kotlinx.serialization.Serializable

@Serializable
data class ServerTitlePage(val total: Int, val titles: List<ServerTitle>)

@Serializable
data class ServerTitle(
    val id: String,
    val kind: MediaType = MediaType.BOOK,
    val name: String,
    val authors: List<String> = emptyList(),
    val partCount: Int = 0,
    /** An address on the server, which changes with the image. */
    val cover: String? = null,
)

@Serializable
data class ServerTitleDetails(
    val id: String,
    val kind: MediaType = MediaType.BOOK,
    val name: String,
    val authors: List<String> = emptyList(),
    val tags: List<String> = emptyList(),
    val description: String? = null,
    val cover: String? = null,
    val files: List<ServerFile> = emptyList(),
    /** In reading order. */
    val parts: List<ServerPart> = emptyList(),
)

@Serializable
data class ServerFile(
    val id: String,
    val name: String,
    val hash: String,
    /** No longer on the server's disk. */
    val isMissing: Boolean = false,
    val size: Long? = null,
    val format: String? = null,
    val pageCount: Int? = null,
) {
    /** Whether its pages can be read one by one. The server unpacks CBR and CB7 files itself. */
    val isComic: Boolean get() = format in setOf("CBZ", "CBR", "CB7")
}

/** [version] changes when the file does. */
@Serializable
data class ServerPages(val version: String, val pages: List<ServerPage>)

/** The size of an image, or 0 when the server could not tell. */
@Serializable
data class ServerPage(val width: Int = 0, val height: Int = 0)

/** A volume or a chapter: some pages of a file. */
@Serializable
data class ServerPart(
    val id: String,
    val fileId: String,
    val firstPage: Int = 0,
    val pageCount: Int? = null,
    val volume: Float? = null,
    val number: Float? = null,
    val name: String? = null,
)
