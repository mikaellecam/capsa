package app.capsa.source.server

import app.capsa.core.model.CapsaServer
import app.capsa.core.model.MediaType
import app.capsa.core.model.SyncChange
import app.capsa.core.model.SyncRequest
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.buildJsonObject
import okhttp3.Cache
import okhttp3.Request
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.file.Files
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread

class CapsaServerClientTest {

    private val requests = CopyOnWriteArrayList<String>()

    /** Answers by the start of the request line, such as "GET /api/v1/server". */
    private fun withServer(answers: Map<String, Pair<Int, String>>, test: suspend (home: String) -> Unit) {
        ServerSocket(0, 5, InetAddress.getByName("127.0.0.1")).use { socket ->
            thread(isDaemon = true) {
                runCatching { while (true) socket.accept().use { answer(it, answers) } }
            }
            runBlocking { test("http://127.0.0.1:${socket.localPort}/") }
        }
    }

    private fun answer(client: Socket, answers: Map<String, Pair<Int, String>>) {
        val reader = client.getInputStream().bufferedReader()
        val head = generateSequence { reader.readLine()?.ifEmpty { null } }.joinToString("\n")
        val length = Regex("Content-Length: (\\d+)").find(head)?.groupValues?.get(1)?.toInt() ?: 0
        requests += head + "\n" + CharArray(length).also { reader.read(it) }.concatToString()
        val (status, body) = answers.entries.first { head.startsWith(it.key) }.value
        val size = body.toByteArray().size
        val headers = "Cache-Control: private, max-age=31536000, immutable\r\nLocation: https://example.org/\r\n" +
            "Content-Length: $size\r\nConnection: close"
        client.getOutputStream().write("HTTP/1.1 $status X\r\n$headers\r\n\r\n$body".toByteArray())
    }

    private fun client(home: String) = CapsaServerClient(CapsaServer(home, "Ana", "d1", "secret"))

    private fun messageOf(block: suspend () -> Unit): String =
        assertThrows(ServerException::class.java) { runBlocking { block() } }.message

    @Test
    fun `understands short addresses`() {
        val expected = mapOf(
            "192.168.1.10" to "http://192.168.1.10:7272/",
            " nas.local/ " to "http://nas.local:7272/",
            "nas:80" to "http://nas/",
            "nas:9000" to "http://nas:9000/",
            "[fd00::1]" to "http://[fd00::1]:7272/",
            "http://nas" to "http://nas/",
            "https://capsa.example.org/api/v1/server?x=1" to "https://capsa.example.org/",
            "https://me:pw@capsa.example.org" to "https://capsa.example.org/",
        )
        expected.forEach { (typed, url) -> assertEquals(url, CapsaServerClient.parseAddress(typed)?.toString()) }
        listOf("", "my server", "ftp://nas").forEach { assertNull(it, CapsaServerClient.parseAddress(it)) }
    }

    @Test
    fun `pairs, then sends its key`() {
        val answers = mapOf(
            "GET /api/v1/server" to (200 to """{"name":"Capsa Server","epoch":"e"}"""),
            "POST /api/v1/pair" to (200 to """{"deviceId":"d1","token":"secret","accountName":"Ana"}"""),
            "GET /api/v1/titles?" to
                (200 to """{"total":1,"titles":[{"id":"t1","kind":"COMIC","name":"Akira","partCount":2,"new":1}]}"""),
            "DELETE /api/v1/devices/d1" to (204 to ""),
        )
        withServer(answers) { home ->
            val address = CapsaServerClient.parseAddress(home)!!
            val server = CapsaServerClient.pair(address, "ABCD-EFGH", "Phone")
            assertEquals(CapsaServer(home, "Ana", "d1", "secret"), server)
            assertTrue(requests.last().endsWith("""{"code":"ABCD-EFGH","deviceName":"Phone"}"""))
            assertTrue(requests.none { "Authorization" in it })

            val found = CapsaServerClient(server).titles("a&b", MediaType.MANGA)
            assertEquals(listOf("Akira" to MediaType.BOOK), found.titles.map { it.name to it.kind })
            assertTrue(requests.last(), "query=a%26b" in requests.last() && "kind=MANGA" in requests.last())
            assertTrue("Authorization: Bearer secret" in requests.last())
            assertTrue("Host: ${home.removePrefix("http://").removeSuffix("/")}" in requests.last())
            CapsaServerClient(server).disconnect("d1")
        }
    }

    @Test
    fun `signs in with a password`() {
        val paired = """{"deviceId":"d1","token":"secret","accountName":"Ana"}"""
        val about = "GET /api/v1/server" to (200 to """{"name":"Capsa Server","epoch":"e"}""")
        withServer(mapOf(about, "POST /api/v1/login" to (200 to paired))) { home ->
            val address = CapsaServerClient.parseAddress(home)!!
            val server = CapsaServerClient.login(address, "ana", "first", "my \"own\"", "Phone")
            assertEquals(CapsaServer(home, "Ana", "d1", "secret"), server)
            val sent = """{"username":"ana","password":"first","newPassword":"my \"own\"","deviceName":"Phone"}"""
            assertTrue(requests.last(), requests.last().endsWith(sent))
        }
        withServer(mapOf(about, "POST /api/v1/login" to (403 to """{"code":"password_change_needed"}"""))) { home ->
            val address = CapsaServerClient.parseAddress(home)!!
            assertThrows(PasswordChangeNeededException::class.java) {
                runBlocking { CapsaServerClient.login(address, "ana", "first", null, "Phone") }
            }
        }
    }

    @Test
    fun `syncs and adds titles`() {
        val answers = mapOf(
            "POST /api/v1/titles/t1/add" to (204 to ""),
            "POST /api/v1/sync" to (
                200 to """{"epoch":"e","startOver":false,"cursor":7,"more":false,"later":1,"results":[],"changes":[
                    {"kind":"work","id":"t1","group":"rating","rev":7,"changedAt":5,"value":{"rating":8.5}}]}"""
                ),
            "GET /api/v1/titles/t1/cover" to (200 to "image"),
        )
        withServer(answers) { home ->
            client(home).addToLibrary("t1")
            val change = SyncChange("work", "t1", "status", baseRev = 0, changedAt = 4, buildJsonObject { })
            val answer = client(home).sync(SyncRequest(epoch = null, clientNow = 9, changes = listOf(change)))
            assertEquals(listOf(7L, 5L), answer.changes.single().let { listOf(it.rev, it.changedAt) })
            val sent = """{"clientNow":9,"changes":[{"kind":"work","id":"t1","group":"status","baseRev":0,""" +
                """"changedAt":4,"value":{}}]}"""
            assertTrue(requests.last(), requests.last().endsWith(sent))

            assertEquals("image", client(home).cover("/api/v1/titles/t1/cover?v=1", 100)?.decodeToString())
            assertNull("the key stays with the server", client(home).cover("https://example.org/cover", 100))
        }
    }

    @Test
    fun `explains what went wrong`() {
        val answers = mapOf(
            "GET /api/v1/titles?" to (401 to """{"code":"not_paired","message":"x"}"""),
            "GET /api/v1/titles/gone" to (404 to """{"code":"title_not_found","message":"x"}"""),
            "GET /api/v1/titles/moved" to (308 to ""),
            "GET /api/v1/server" to (200 to "<html>A router</html>"),
        )
        withServer(answers) { home ->
            assertThrows(NotPairedException::class.java) { runBlocking { client(home).titles() } }
            assertTrue("no longer on the server" in messageOf { client(home).title("gone") })
            assertTrue("https://" in messageOf { client(home).title("moved") })
            val address = CapsaServerClient.parseAddress(home)!!
            assertTrue("no Capsa Server" in messageOf { CapsaServerClient.pair(address, "ABCD-EFGH", "Phone") })
            assertTrue("the code is not sent to it", requests.none { it.startsWith("POST") })
        }
        assertTrue("Couldn't reach" in messageOf { client("http://127.0.0.1:1/").titles() })
        assertTrue("own network" in messageOf { client("http://93.184.216.34/").titles() })
    }

    @Test
    fun `reads pages once and saves files`() {
        val answers = mapOf(
            "GET /api/v1/files/f1/pages " to (200 to """{"version":"v1","pages":[{"width":8,"height":9},{}]}"""),
            "GET /api/v1/files/f1/pages/2?v=v1 " to (200 to "image"),
            "GET /api/v1/files/f1 " to (200 to "book"),
            "GET /api/v1/files/gone" to (404 to """{"code":"file_not_found","message":"x"}"""),
        )
        val folder = Files.createTempDirectory("capsa").toFile()
        withServer(answers) { home ->
            Cache(File(folder, "pages"), 1_000_000L).use { cache ->
                val client = CapsaServerClient(CapsaServer(home, "Ana", "d1", "secret"), cache)
                val list = client.pages("f1")
                assertEquals(ServerPages("v1", listOf(ServerPage(8, 9), ServerPage(0, 0))), list)
                repeat(2) { assertEquals("image", client.readPage("f1", list.version, 2).decodeToString()) }
                assertEquals("the second time it comes from the cache", 2, requests.size)

                val file = File(folder, "book")
                val progress = mutableListOf<Pair<Long, Long?>>()
                client.download("f1", file, onProgress = { done, total -> progress += done to total })
                assertEquals("book", file.readText())
                assertEquals(4L to 4L, progress.last())
                assertTrue("enough room" in messageOf { client.download("f1", file, maxBytes = 3) })
                assertTrue("not on the server now" in messageOf { client.download("gone", file) })
                assertTrue("could not be saved" in messageOf { client.download("f1", File(folder, "no/folder")) })
            }
        }
        folder.deleteRecursively()
    }

    @Test
    fun `stops at once when a server doesn't answer`() {
        ServerSocket(0, 5, InetAddress.getByName("127.0.0.1")).use { silent ->
            val client = client("http://127.0.0.1:${silent.localPort}/")
            val start = System.nanoTime()
            assertNull(runBlocking { withTimeoutOrNull(200) { client.titles() } })
            assertTrue(System.nanoTime() - start < 5_000_000_000L)
        }
    }

    @Test
    fun `keeps its key away from other servers`() {
        val client = client("http://127.0.0.1:1/")
        assertEquals("http://127.0.0.1:1/c?v=1&width=300", client.coverUrl("/c?v=1", 300))
        val elsewhere = Request.Builder().url("http://127.0.0.1:2/c").build()
        val error = assertThrows(ServerException::class.java) { client.httpClient.newCall(elsewhere).execute() }
        assertTrue("outside" in error.message)
    }

    @Test
    fun `tells own networks from the internet`() {
        val own = listOf("192.168.1.10", "10.0.0.2", "172.20.0.1", "127.0.0.1", "100.100.1.1", "fd00::1", "fe80::1")
        val public = listOf("93.184.216.34", "172.32.0.1", "100.128.0.1", "2606:4700::1111")
        own.forEach { assertTrue(it, InetAddress.getByName(it).isOnOwnNetwork()) }
        public.forEach { assertTrue(it, !InetAddress.getByName(it).isOnOwnNetwork()) }
    }
}
