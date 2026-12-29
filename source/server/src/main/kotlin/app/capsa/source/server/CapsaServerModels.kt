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
)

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
