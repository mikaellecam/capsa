package app.capsa.feature.discover.opds

import app.capsa.core.model.OpdsServer
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread

class LocalHttpTest {

    private val requests = CopyOnWriteArrayList<String>()

    /** Serves [pages] by path; a page that starts with "/" is a redirect there. */
    private fun withServer(pages: Map<String, String>, test: (home: String) -> Unit) {
        ServerSocket(0, 5, InetAddress.getByName("127.0.0.1")).use { socket ->
            val home = "http://127.0.0.1:${socket.localPort}"
            thread(isDaemon = true) {
                runCatching { while (true) socket.accept().use { answer(it, home, pages) } }
            }
            test(home)
        }
    }

    private fun answer(client: Socket, home: String, pages: Map<String, String>) {
        val lines = client.getInputStream().bufferedReader().lineSequence()
        val request = lines.takeWhile { it != "" }.joinToString("\n").also(requests::add)
        val page = pages.getValue(request.split(" ")[1])
        val answer = if (page.startsWith("/")) {
            "HTTP/1.1 301 Moved\r\nLocation: $home$page\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
        } else {
            val feed = """<feed xmlns="http://www.w3.org/2005/Atom"><title>Home</title>$page</feed>"""
            "HTTP/1.1 200 OK\r\nContent-Length: ${feed.length}\r\nConnection: close\r\n\r\n$feed"
        }
        client.getOutputStream().write(answer.toByteArray())
    }

    private fun folder(title: String, href: String) =
        """<entry><title>$title</title><link type="application/atom+xml" href="$href"/></entry>"""

    @Test
    fun `reads an unencrypted home server under its real address`() {
        withServer(mapOf("/opds" to "/opds/", "/opds/" to folder("All", "all"))) { home ->
            val server = OpdsServer("Home", "$home/opds", "me", "pw")
            val feed = runBlocking { OpdsClient().fetchFeed(server, server.url) }

            assertEquals("$home/opds/all", feed.entries.single().feedUrl)
            assertEquals(2, requests.size)
            requests.forEach {
                assertTrue(it, "Host: ${home.removePrefix("http://")}" in it)
                assertTrue(it, "Authorization: Basic" in it)
            }
        }
    }

    @Test
    fun `finds the files inside a matching series`() {
        val file = """<link rel="http://opds-spec.org/acquisition" type="application/epub+zip" href="/f.epub"/>"""
        val pages = mapOf(
            "/find/dune" to folder("Dune", "/series/1") + folder("Janet of the Dunes", "/series/2"),
            "/series/1" to "<entry><title>&#x2B58; Volume 1</title>$file</entry>",
        )
        withServer(pages) { home ->
            val server = OpdsServer("Home", "$home/opds", searchTemplate = "$home/find/{searchTerms}")
            val books = runBlocking { OpdsClient().findBooks(server, "dune") }
            assertEquals(listOf("Volume 1" to "$home/f.epub"), books.map { it.title to it.download?.url })
        }
    }

    @Test
    fun `refuses unencrypted servers and links on the internet`() {
        val outside = OpdsServer("Far", "http://93.184.216.34/opds")
        val home = OpdsServer("Home", "http://192.168.1.10/opds")
        assertThrows(OpdsException::class.java) { runBlocking { OpdsClient().fetchFeed(outside, outside.url) } }
        listOf("http://example.org/x", "http://192.168.1.10:81/x").forEach {
            assertThrows(OpdsException::class.java) { runBlocking { OpdsClient().fetchFeed(home, it) } }
        }
        val own = listOf("192.168.1.10", "10.0.0.2", "172.20.0.1", "127.0.0.1", "100.100.1.1", "fd00::1", "fe80::1")
        val public = listOf("93.184.216.34", "172.32.0.1", "100.128.0.1", "2606:4700::1111")
        own.forEach { assertTrue(it, InetAddress.getByName(it).isOnOwnNetwork()) }
        public.forEach { assertTrue(it, !InetAddress.getByName(it).isOnOwnNetwork()) }
    }
}
