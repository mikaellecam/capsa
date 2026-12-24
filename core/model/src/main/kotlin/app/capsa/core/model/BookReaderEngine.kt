package app.capsa.core.model

/**
 * Clean abstraction for Book rendering engines (local FOSS EPUB/PDF engine or Readium Toolkit).
 */
interface BookReaderEngine : AutoCloseable {
    val bookTitle: String

    /** Language tag the book declares, such as "en-US"; null when it declares none. */
    val language: String? get() = null
    val chapters: List<BookChapterEntry>
    suspend fun loadChapterHtml(chapterIndex: Int): String
    suspend fun search(query: String): List<BookSearchHit>
    fun readResource(archivePath: String): BookResource? = null
}

data class BookResource(
    val mimeType: String,
    val bytes: ByteArray,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is BookResource) return false
        return mimeType == other.mimeType && bytes.contentEquals(other.bytes)
    }

    override fun hashCode(): Int = 31 * mimeType.hashCode() + bytes.contentHashCode()
}

data class BookChapterEntry(
    val index: Int,
    val title: String,
    val href: String,
    val parentIndex: Int? = null,
)

data class BookSearchHit(
    val chapterIndex: Int,
    val chapterTitle: String,
    val snippet: String,
)
