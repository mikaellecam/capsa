package app.capsa.source.server

import app.capsa.core.model.CapsaServer
import app.capsa.core.model.MediaType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.runInterruptible
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okio.Buffer
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Talks to one Capsa Server. The API is described in `docs/server-spec.md`. */
class CapsaServerClient private constructor(private val home: HttpUrl, token: String?) {

    constructor(server: CapsaServer) : this(server.url.toHttpUrl(), server.token)

    /** Sends the device's key, and only ever to this server. It also loads the covers. */
    val httpClient: OkHttpClient = baseClient
        .let { if (home.isHttps) it else it.forHomeServer(home) }
        .newBuilder()
        .addInterceptor { chain ->
            val url = chain.request().url
            if (!url.isSameServer(home)) throw ServerException("This link leads outside the server.")
            val request = chain.request().newBuilder().url(if (home.isHttps) url else url.toAlias())
            token?.let { request.header("Authorization", "Bearer $it") }
            chain.proceed(request.build())
        }
        .build()

    suspend fun titles(query: String = "", kind: MediaType? = null, offset: Int = 0): ServerTitlePage {
        val url = api("titles").newBuilder()
            .addQueryParameter("query", query)
            .addQueryParameter("limit", PAGE_SIZE.toString())
            .addQueryParameter("offset", offset.toString())
        kind?.let { url.addQueryParameter("kind", it.name) }
        return read(Request.Builder().url(url.build()), ServerTitlePage.serializer())
    }

    suspend fun title(id: String): ServerTitleDetails =
        read(Request.Builder().url(api("titles", id)), ServerTitleDetails.serializer())

    /** Removes this device from the server. */
    suspend fun disconnect(deviceId: String) = send(Request.Builder().url(api("devices", deviceId)).delete()) { }

    /** [cover] as given by the server, in a size close to [width]. */
    fun coverUrl(cover: String, width: Int): String? =
        home.resolve(cover)?.newBuilder()?.setQueryParameter("width", width.toString())?.build()?.toString()

    private fun api(vararg path: String): HttpUrl =
        home.newBuilder().addPathSegments("api/v1").apply { path.forEach(::addPathSegment) }.build()

    private suspend fun <T> read(request: Request.Builder, type: DeserializationStrategy<T>): T =
        send(request) { response ->
            try {
                json.decodeFromString(type, response.readLimited())
            } catch (e: SerializationException) {
                throw ServerException(NOT_A_SERVER, e)
            }
        }

    private suspend fun <T> send(request: Request.Builder, read: (Response) -> T): T =
        try {
            runInterruptible(Dispatchers.IO) {
                httpClient.newCall(request.build()).execute().use { read(it.requireSuccess()) }
            }
        } catch (e: IOException) {
            // Stopping a request also ends in an IOException, which is not a problem to show.
            currentCoroutineContext().ensureActive()
            throw e as? ServerException ?: UnreachableException(home.host, e)
        }

    private fun Response.requireSuccess(): Response {
        if (isSuccessful) return this
        val code = runCatching { json.decodeFromString(ApiError.serializer(), readLimited()).code }.getOrNull()
        throw when {
            code == "not_paired" -> NotPairedException()
            code == "wrong_code" -> ServerException("This code is wrong, already used, or more than 10 minutes old.")
            code == "title_not_found" -> ServerException("This title is no longer on the server.")
            isRedirect -> ServerException("The server moved to another address. Try it with https://.")
            code == null && this.code == 404 -> ServerException(NOT_A_SERVER)
            else -> ServerException("The server answered with error ${this.code}.")
        }
    }

    private fun Response.readLimited(): String {
        val buffer = Buffer()
        val source = body?.source() ?: throw ServerException("The server sent an empty answer.")
        while (source.read(buffer, 16_384L) != -1L) {
            if (buffer.size > MAX_ANSWER_BYTES) throw ServerException("The server's answer is too large.")
        }
        return buffer.readUtf8()
    }

    @Serializable
    private data class ApiError(val code: String)

    @Serializable
    private data class About(val epoch: String)

    @Serializable
    private data class PairRequest(val code: String, val deviceName: String)

    @Serializable
    private data class Paired(val deviceId: String, val token: String, val accountName: String)

    companion object {
        private const val DEFAULT_PORT = 7272
        private const val PAGE_SIZE = 100
        private const val MAX_ANSWER_BYTES = 8L * 1024L * 1024L
        private const val NOT_A_SERVER = "There is no Capsa Server at this address."

        private val json = Json {
            ignoreUnknownKeys = true
            // A kind this version doesn't know is shown as a book.
            coerceInputValues = true
        }

        private val baseClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(45, TimeUnit.SECONDS)
                // The API has no redirects, and following one could give the key or a code to someone else.
                .followRedirects(false)
                .build()
        }

        /** Exchanges the [code] shown by the server for a key of this device's own. */
        suspend fun pair(address: HttpUrl, code: String, deviceName: String): CapsaServer {
            val client = CapsaServerClient(address, token = null)
            // The code only goes to something that answers like a Capsa Server.
            client.read(Request.Builder().url(client.api("server")), About.serializer())
            val body = json.encodeToString(PairRequest.serializer(), PairRequest(code, deviceName))
            val request = Request.Builder().url(client.api("pair"))
                .post(body.toRequestBody("application/json".toMediaType()))
            val paired = client.read(request, Paired.serializer())
            return CapsaServer(address.toString(), paired.accountName, paired.deviceId, paired.token)
        }

        /**
         * The server that [input] stands for, or null. Without a scheme it is taken for a server at home, which has no
         * encryption of its own: [forHomeServer] refuses it if it turns out to be anywhere else.
         */
        fun parseAddress(input: String): HttpUrl? {
            val typed = input.trim()
            val isShort = "://" !in typed
            val url = (if (isShort) "http://$typed" else typed).toHttpUrlOrNull() ?: return null
            val hasPort = Regex(""":\d+(/|$)""").containsMatchIn(typed)
            return HttpUrl.Builder()
                .scheme(url.scheme)
                .host(url.host)
                .port(if (isShort && !hasPort) DEFAULT_PORT else url.port)
                .build()
        }
    }
}
