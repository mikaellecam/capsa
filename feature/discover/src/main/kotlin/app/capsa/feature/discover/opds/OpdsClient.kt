package app.capsa.feature.discover.opds

import android.util.Log
import app.capsa.core.model.OpdsServer
import app.capsa.feature.discover.MAX_BROWSER_DOWNLOAD_BYTES
import app.capsa.feature.discover.streamWithSizeLimit
import app.capsa.source.server.ServerException
import app.capsa.source.server.forHomeServer
import app.capsa.source.server.fromAlias
import app.capsa.source.server.isSameServer
import app.capsa.source.server.toAlias
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okio.Buffer
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

internal class OpdsClient(private val httpClient: OkHttpClient = defaultClient) {

    suspend fun fetchFeed(server: OpdsServer, url: String): OpdsFeed = withContext(Dispatchers.IO) {
        execute(server, url) { response ->
            val bytes = response.readLimited()
            try {
                parseOpdsFeed(bytes, response.request.url.fromAlias(server.url.toHttpUrl()))
            } catch (e: Exception) {
                Log.w("CapsaOpds", "Unreadable catalog", e)
                throw ServerException("This address is not an OPDS catalog.")
            }
        }
    }

    suspend fun search(server: OpdsServer, root: OpdsFeed, query: String): OpdsFeed {
        val base = server.url.toHttpUrl()
        val template = server.searchTemplate ?: root.searchTemplate ?: root.searchDescriptionUrl?.let { url ->
            withContext(Dispatchers.IO) {
                execute(server, url) { runCatching { parseSearchDescription(it.readLimited()) }.getOrNull() }
            }
        }
        val url = template?.let { buildSearchUrl(it, query, base) }
            ?: throw ServerException("This catalog can't be searched.")
        return fetchFeed(server, url)
    }

    /** Books matching [query], for a search that starts outside the catalog. */
    suspend fun findBooks(server: OpdsServer, query: String): List<OpdsEntry> {
        val root = if (server.searchTemplate != null) OpdsFeed("", emptyList()) else fetchFeed(server, server.url)
        val matches = search(server, root, query).entries.filter { matchesClosely(query, it.title, it.subtitle) }
        val books = booksIn(matches, server.bookFeedPattern)
        if (server.bookFeedPattern != null) return books
        // Kavita and Komga answer with series, whose own lists hold the files.
        val series = matches.filter { it.download == null }.mapNotNull { it.feedUrl }.take(MAX_SERIES_OPENED)
        return books + series.flatMap { url -> fetchFeed(server, url).entries.filter { it.download != null } }
    }

    suspend fun resolveDownload(server: OpdsServer, entry: OpdsEntry): OpdsDownload =
        entry.download
            ?: entry.feedUrl?.let { fetchFeed(server, it).bestDownload() }
            ?: throw ServerException("“${entry.title}” has no format Capsa can open.")

    suspend fun download(server: OpdsServer, url: String, destination: File) = withContext(Dispatchers.IO) {
        execute(server, url) { response ->
            val body = response.body ?: throw ServerException("The server sent an empty file.")
            body.byteStream().use { streamWithSizeLimit(it, destination, MAX_BROWSER_DOWNLOAD_BYTES) }
        }
    }

    private fun <T> execute(server: OpdsServer, url: String, read: (Response) -> T): T {
        val home = server.url.toHttpUrl()
        val target = url.toHttpUrlOrNull()?.takeIf { it.isHttps || it.isSameServer(home) }
            ?: throw ServerException("This link isn't encrypted and leads outside the server.")
        val client = if (target.isHttps) httpClient else httpClient.forHomeServer(home)
        val request = Request.Builder()
            .url(if (target.isHttps) target else target.toAlias())
            .header("User-Agent", "Capsa/1.0 (FOSS Android Reading Hub)")
        authorizationFor(server, target)?.let { request.header("Authorization", it) }
        return try {
            client.newCall(request.build()).execute().use { read(it.requireSuccess()) }
        } catch (e: IOException) {
            throw e as? ServerException ?: unreachable(target, e)
        }
    }

    private fun Response.requireSuccess(): Response = when {
        isSuccessful -> this
        code == 401 || code == 403 -> throw ServerException("The server refused the login.")
        isRedirect -> throw ServerException("The server moved to another address. Try it with https://.")
        else -> throw ServerException("The server answered with error $code.")
    }

    private fun unreachable(target: HttpUrl, cause: IOException): ServerException {
        Log.w("CapsaOpds", "Request to ${target.host} failed", cause)
        return ServerException("Couldn't reach ${target.host}.")
    }

    private fun Response.readLimited(): ByteArray {
        val buffer = Buffer()
        val source = body?.source() ?: throw ServerException("The server sent an empty page.")
        while (source.read(buffer, 16_384L) != -1L) {
            if (buffer.size > MAX_FEED_BYTES) throw ServerException("This catalog page is too large.")
        }
        return buffer.readByteArray()
    }

    private companion object {
        const val MAX_SERIES_OPENED = 3
        const val MAX_FEED_BYTES = 8L * 1024L * 1024L

        val defaultClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(45, TimeUnit.SECONDS)
                .followSslRedirects(false)
                .build()
        }
    }
}

/** A catalog can link anywhere, so the login goes only to the server it was entered for. */
internal fun authorizationFor(server: OpdsServer, target: HttpUrl): String? {
    val home = server.url.toHttpUrlOrNull() ?: return null
    val username = server.username?.takeIf { it.isNotBlank() } ?: return null
    if (!target.isSameServer(home)) return null
    return Credentials.basic(username, server.password.orEmpty(), Charsets.UTF_8)
}

/** Adds https:// when the scheme is missing. Null when [input] is not an address Capsa can use. */
internal fun normalizeServerUrl(input: String): String? {
    val trimmed = input.trim()
    val withScheme = if ("://" in trimmed) trimmed else "https://$trimmed"
    return withScheme.toHttpUrlOrNull()?.toString()
}
