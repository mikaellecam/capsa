package app.capsa.source.server

import app.capsa.core.model.CapsaServer
import app.capsa.core.model.MediaType
import app.capsa.core.model.SyncAnswer
import app.capsa.core.model.SyncRequest
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okhttp3.Cache
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okio.Buffer
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resumeWithException

/** Talks to one Capsa Server. The API is described in `docs/server-spec.md`. */
class CapsaServerClient private constructor(private val home: HttpUrl, token: String?, pageCache: Cache?) {

    /** Pages that were read are kept in [pageCache], which forgets the ones not read for longest. */
    constructor(server: CapsaServer, pageCache: Cache? = null) : this(server.url.toHttpUrl(), server.token, pageCache)

    /** Sends the device's key, and only ever to this server. It also loads the covers. */
    val httpClient: OkHttpClient = baseClient
        .let { if (home.isHttps) it else it.forHomeServer(home) }
        .newBuilder()
        .cache(pageCache)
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

    /** Every page of a comic, in reading order. */
    suspend fun pages(fileId: String): ServerPages =
        read(Request.Builder().url(api("files", fileId, "pages")), ServerPages.serializer())

    /**
     * Page [number] of a comic, counted from 1, exactly as stored in the file. [version] is the one its page list came
     * with. This blocks, as decoding the image does, and its thread must not be interrupted. Nothing has checked that
     * it is an image.
     */
    fun readPage(fileId: String, version: String, number: Int): ByteArray {
        val url = api("files", fileId, "pages", number.toString()).newBuilder().addQueryParameter("v", version).build()
        return execute(Request.Builder().url(url)) { it.readLimited(MAX_PAGE_BYTES).readByteArray() }
    }

    /** Saves a whole file to [destination]. Nothing in it has been checked. */
    suspend fun download(
        fileId: String,
        destination: File,
        maxBytes: Long = MAX_FILE_BYTES,
        /** Gets the bytes saved so far, and all there are if the server says so. */
        onProgress: (Long, Long?) -> Unit = { _, _ -> },
    ) = send(Request.Builder().url(api("files", fileId))) { it.saveTo(destination, maxBytes, onProgress) }

    /** Puts a title in the library of this account. It arrives with the next sync. */
    suspend fun addToLibrary(titleId: String) =
        send(Request.Builder().url(api("titles", titleId, "add")).post(ByteArray(0).toRequestBody())) { }

    suspend fun sync(request: SyncRequest): SyncAnswer {
        val body = json.encodeToString(SyncRequest.serializer(), request).toRequestBody(JSON_TYPE)
        return read(Request.Builder().url(api("sync")).post(body), SyncAnswer.serializer())
    }

    /** Null when [address] does not lead to this server. Nothing has checked that it is an image. */
    suspend fun cover(address: String, width: Int): ByteArray? {
        val url = coverUrl(address, width)?.toHttpUrlOrNull()?.takeIf { it.isSameServer(home) } ?: return null
        return send(Request.Builder().url(url)) { it.readLimited(MAX_PAGE_BYTES).readByteArray() }
    }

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
                json.decodeFromString(type, response.readLimited(MAX_ANSWER_BYTES).readUtf8())
            } catch (e: SerializationException) {
                throw ServerException(NOT_A_SERVER, e)
            }
        }

    /** Stopping cancels the call. Interrupting its thread instead would switch the page cache off for good. */
    private suspend fun <T> send(request: Request.Builder, read: (Response) -> T): T =
        suspendCancellableCoroutine { waiting ->
            val call = httpClient.newCall(request.build())
            waiting.invokeOnCancellation { call.cancel() }
            call.enqueue(
                object : Callback {
                    override fun onFailure(call: Call, e: IOException) =
                        waiting.resumeWithException(e.asServerException())

                    override fun onResponse(call: Call, response: Response) =
                        waiting.resumeWith(runCatching { response.readWith(read) })
                },
            )
        }

    private fun <T> execute(request: Request.Builder, read: (Response) -> T): T =
        try {
            httpClient.newCall(request.build()).execute()
        } catch (e: IOException) {
            throw e.asServerException()
        }.readWith(read)

    private fun <T> Response.readWith(read: (Response) -> T): T =
        try {
            use { read(it.requireSuccess()) }
        } catch (e: IOException) {
            throw e.asServerException()
        }

    private fun IOException.asServerException() = this as? ServerException ?: UnreachableException(home.host, this)

    private fun Response.requireSuccess(): Response {
        if (isSuccessful) return this
        val code = runCatching {
            json.decodeFromString(ApiError.serializer(), readLimited(MAX_ANSWER_BYTES).readUtf8()).code
        }.getOrNull()
        throw when {
            code == "not_paired" -> NotPairedException()
            code == "wrong_password" -> ServerException("The username or the password is wrong.")
            code == "password_change_needed" -> PasswordChangeNeededException()
            code == "bad_password" -> ServerException("A password needs at least 8 characters.")
            code == "too_many_attempts" -> ServerException("Too many attempts. Wait a moment, then try again.")
            code == "wrong_code" -> ServerException("This QR code was already used, or is more than 10 minutes old.")
            code == "title_not_found" -> ServerException("This title is no longer on the server.")
            code == "file_not_found" -> ServerException("This file is not on the server now.")
            isRedirect -> ServerException("The server moved to another address. Try it with https://.")
            code == null && this.code == 404 -> ServerException(NOT_A_SERVER)
            else -> ServerException("The server answered with error ${this.code}.")
        }
    }

    private fun Response.readLimited(maxBytes: Long): Buffer {
        val buffer = Buffer()
        val source = body?.source() ?: throw ServerException("The server sent an empty answer.")
        while (source.read(buffer, 16_384L) != -1L) {
            if (buffer.size > maxBytes) throw ServerException("The server's answer is too large.")
        }
        return buffer
    }

    private fun Response.saveTo(destination: File, maxBytes: Long, onProgress: (Long, Long?) -> Unit) {
        val size = body?.contentLength()?.takeIf { it >= 0 }
        requireRoom(size ?: 0, maxBytes)
        val input = body?.byteStream() ?: throw ServerException("The server sent an empty answer.")
        val chunk = ByteArray(64 * 1024)
        var total = 0L
        saving { destination.outputStream() }.use { output ->
            while (true) {
                val count = input.read(chunk)
                if (count < 0) return
                total += count
                requireRoom(total, maxBytes)
                saving { output.write(chunk, 0, count) }
                onProgress(total, size)
            }
        }
    }

    private fun requireRoom(bytes: Long, maxBytes: Long) {
        if (bytes > maxBytes) throw ServerException("There is not enough room for this file on this device.")
    }

    /** A full device is not a problem of the connection. */
    private inline fun <T> saving(write: () -> T): T =
        try {
            write()
        } catch (e: IOException) {
            throw ServerException("This file could not be saved. The device may be full.", e)
        }

    @Serializable
    private data class ApiError(val code: String)

    @Serializable
    private data class About(val epoch: String)

    @Serializable
    private data class PairRequest(val code: String, val deviceName: String)

    @Serializable
    private data class LoginRequest(
        val username: String,
        val password: String,
        val newPassword: String?,
        val deviceName: String,
    )

    @Serializable
    private data class Paired(val deviceId: String, val token: String, val accountName: String)

    companion object {
        private const val DEFAULT_PORT = 7272
        private const val PAGE_SIZE = 100
        private const val MAX_ANSWER_BYTES = 8L * 1024L * 1024L
        private const val MAX_PAGE_BYTES = 64L * 1024L * 1024L

        /** The same as for files from other places. */
        private const val MAX_FILE_BYTES = 250L * 1024L * 1024L
        private val JSON_TYPE = "application/json".toMediaType()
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

        /** Exchanges the [code] of a QR code for a key of this device's own. */
        suspend fun pair(address: HttpUrl, code: String, deviceName: String): CapsaServer =
            connect(address, "pair", json.encodeToString(PairRequest.serializer(), PairRequest(code, deviceName)))

        /**
         * Exchanges a password for a key of this device's own, so the password is not kept. [newPassword] replaces one
         * that was given out by an admin: without it, that ends in a [PasswordChangeNeededException].
         */
        suspend fun login(
            address: HttpUrl,
            username: String,
            password: String,
            newPassword: String?,
            deviceName: String,
        ): CapsaServer {
            val request = LoginRequest(username, password, newPassword, deviceName)
            return connect(address, "login", json.encodeToString(LoginRequest.serializer(), request))
        }

        private suspend fun connect(address: HttpUrl, path: String, body: String): CapsaServer {
            val client = CapsaServerClient(address, token = null, pageCache = null)
            // A password or code only goes to something that answers like a Capsa Server.
            client.read(Request.Builder().url(client.api("server")), About.serializer())
            val request = Request.Builder().url(client.api(path)).post(body.toRequestBody(JSON_TYPE))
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
