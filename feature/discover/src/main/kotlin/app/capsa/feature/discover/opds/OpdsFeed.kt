package app.capsa.feature.discover.opds

import okhttp3.HttpUrl
import org.w3c.dom.Document
import org.w3c.dom.Element
import java.io.ByteArrayInputStream
import java.net.URLEncoder
import javax.xml.parsers.DocumentBuilderFactory

internal data class OpdsFeed(
    val title: String,
    val entries: List<OpdsEntry>,
    val nextUrl: String? = null,
    /** Address with [SEARCH_TERMS] in it. */
    val searchTemplate: String? = null,
    /** Address of a document that holds the search template. */
    val searchDescriptionUrl: String? = null,
)

internal data class OpdsEntry(
    val title: String,
    val subtitle: String?,
    val coverUrl: String?,
    /** Another list to open. Null for a book. */
    val feedUrl: String?,
    val download: OpdsDownload?,
)

/** Identifies the book while it downloads. */
internal val OpdsEntry.bookUrl: String? get() = download?.url ?: feedUrl

/** The books among [entries], without the folders. */
internal fun booksIn(entries: List<OpdsEntry>, bookFeedPattern: String?): List<OpdsEntry> {
    val bookFeed = bookFeedPattern?.toRegex()
    return entries.filter { entry ->
        entry.download != null || entry.feedUrl?.let { bookFeed?.containsMatchIn(it) } == true
    }
}

/** The best file for a book that has its own list: EPUB 3 when offered. */
internal fun OpdsFeed.bestDownload(): OpdsDownload? {
    val offers = entries.mapNotNull { it.download }
    return offers.firstOrNull { it.label?.contains("EPUB3", ignoreCase = true) == true } ?: offers.firstOrNull()
}

internal data class OpdsDownload(
    val url: String,
    val extension: String,
    val label: String?,
)

private data class OpdsLink(
    val rel: String,
    val type: String,
    val href: HttpUrl?,
    val rawHref: String,
    val title: String?,
)

internal const val SEARCH_TERMS = "{searchTerms}"
private const val ACQUISITION = "http://opds-spec.org/acquisition"
private const val IMAGE = "http://opds-spec.org/image"
private const val ATOM = "application/atom+xml"

// Listed best first. Offers that need a purchase, a loan or an unsupported format are left out.
private val ReadableTypes = listOf(
    "application/epub+zip" to "epub",
    "application/vnd.comicbook+zip" to "cbz",
    "application/x-cbz" to "cbz",
    "application/zip" to "cbz",
    "application/vnd.comicbook-rar" to "cbr",
    "application/x-cbr" to "cbr",
    "application/vnd.rar" to "cbr",
    "application/x-rar-compressed" to "cbr",
    "application/x-cb7" to "cb7",
    "application/x-7z-compressed" to "cb7",
    "application/pdf" to "pdf",
)
private val FreeAcquisitionRels = setOf(ACQUISITION, "$ACQUISITION/open-access")

/** Parses an OPDS 1.x (Atom) document found at [baseUrl]. Throws when it is not one. */
internal fun parseOpdsFeed(xml: ByteArray, baseUrl: HttpUrl): OpdsFeed {
    val root = parseXml(xml).documentElement
    require(root.localName == "feed" || root.localName == "entry") { "Not an OPDS catalog" }
    val links = root.links(baseUrl)
    val search = links.filter { it.rel == "search" }
    val entries = if (root.localName == "entry") listOf(root) else root.children("entry")
    return OpdsFeed(
        title = root.childText("title").orEmpty(),
        entries = entries.map { it.toOpdsEntry(baseUrl) },
        nextUrl = links.firstOrNull { it.rel == "next" }?.href?.toString(),
        searchTemplate = search.firstOrNull { it.type.startsWith(ATOM) && SEARCH_TERMS in it.rawHref }?.rawHref,
        searchDescriptionUrl = search
            .firstOrNull { it.type.startsWith("application/opensearchdescription+xml") }?.href?.toString(),
    )
}

/** The Atom search template in an OpenSearch description, or null. */
internal fun parseSearchDescription(xml: ByteArray): String? =
    parseXml(xml).documentElement.children("Url")
        .firstOrNull { it.getAttribute("type").startsWith(ATOM) }
        ?.getAttribute("template")
        ?.takeIf { SEARCH_TERMS in it }

/** Null when the template leads nowhere valid. */
internal fun buildSearchUrl(template: String, query: String, baseUrl: HttpUrl): String? {
    val words = URLEncoder.encode(query.trim(), "UTF-8").replace("+", "%20")
    val filled = template.replace(SEARCH_TERMS, words).replace(OptionalParameter, "")
    return baseUrl.resolve(filled)?.toString()
}

private val OptionalParameter = Regex("\\{[^}]*\\}")

private fun Element.toOpdsEntry(baseUrl: HttpUrl): OpdsEntry {
    val links = links(baseUrl)
    val download = ReadableTypes.firstNotNullOfOrNull { (type, extension) ->
        links.firstOrNull { it.rel in FreeAcquisitionRels && it.type.startsWith(type) && it.href != null }
            ?.let { OpdsDownload(it.href.toString(), extension, it.title) }
    }
    val hasOffer = links.any { it.rel.startsWith(ACQUISITION) }
    val authors = children("author").mapNotNull { it.childText("name") }.joinToString(", ")
    return OpdsEntry(
        title = childText("title")?.replace(ReadMarker, "") ?: "Untitled",
        subtitle = authors.ifBlank { childText("summary") ?: childText("content") },
        coverUrl = listOf("$IMAGE/thumbnail", IMAGE)
            .firstNotNullOfOrNull { rel -> links.firstOrNull { it.rel == rel }?.href?.toString() },
        feedUrl = if (hasOffer) {
            null
        } else {
            links.firstOrNull { it.type.startsWith(ATOM) && it.rel != "self" }?.href?.toString()
        },
        download = download,
    )
}

private fun parseXml(bytes: ByteArray): Document {
    // Entity tricks need a doctype, which neither kind of document has any use for.
    require("<!DOCTYPE" !in String(bytes, Charsets.ISO_8859_1).replace("\u0000", "").uppercase()) {
        "Not an OPDS catalog"
    }
    val factory = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
    return factory.newDocumentBuilder().parse(ByteArrayInputStream(bytes))
}

private fun Element.children(name: String): List<Element> =
    (0 until childNodes.length).mapNotNull { childNodes.item(it) as? Element }.filter { it.localName == name }

private fun Element.childText(name: String): String? =
    children(name).firstOrNull()?.textContent?.replace(Whitespace, " ")?.trim()?.takeIf { it.isNotEmpty() }

private val Whitespace = Regex("\\s+")

/** Kavita starts a title with how much of it has been read. */
private val ReadMarker = Regex("^[\u2B58\u25D4\u25D1\u25D5\u2B24]\\s*")

private fun Element.links(baseUrl: HttpUrl): List<OpdsLink> = children("link").map {
    val href = it.getAttribute("href")
    OpdsLink(
        rel = it.getAttribute("rel"),
        type = it.getAttribute("type").replace(" ", "").lowercase(),
        href = baseUrl.resolve(href),
        rawHref = href,
        title = it.getAttribute("title").takeIf(String::isNotBlank),
    )
}
