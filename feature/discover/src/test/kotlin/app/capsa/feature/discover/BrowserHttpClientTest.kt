package app.capsa.feature.discover

import okhttp3.Request
import org.junit.Assert.assertEquals
import org.junit.Test
import java.net.InetAddress
import java.net.ServerSocket
import kotlin.concurrent.thread

class BrowserHttpClientTest {

    @Test
    fun `each redirect only gets the cookies of its own site`() {
        val cookies = mapOf("127.0.0.1" to "session=secret", "localhost" to "other=1")
        assertEquals(
            listOf("/start session=secret", "/same session=secret", "/other other=1"),
            requestsSeen { url -> cookies.entries.firstOrNull { "//${it.key}:" in url }?.value },
        )
    }

    @Test
    fun `sends no cookie to a site that has none`() {
        assertEquals(
            listOf("/start session=secret", "/same session=secret", "/other null"),
            requestsSeen { url -> "session=secret".takeIf { "//127.0.0.1:" in url } },
        )
    }

    /** Downloads /start, which redirects within 127.0.0.1 and then to localhost, a different site to the client. */
    private fun requestsSeen(cookiesFor: (String) -> String?): List<String> =
        ServerSocket(0, 0, InetAddress.getByName(null)).use { server ->
            val seen = mutableListOf<String>()
            val redirects = mapOf(
                "/start" to "http://127.0.0.1:${server.localPort}/same",
                "/same" to "http://localhost:${server.localPort}/other",
            )
            val worker = thread(isDaemon = true) {
                repeat(redirects.size + 1) {
                    server.accept().use { socket ->
                        val lines = socket.getInputStream().bufferedReader().lineSequence()
                            .takeWhile { it.isNotEmpty() }.toList()
                        val path = lines.first().split(" ")[1]
                        val cookie = lines.firstOrNull { it.startsWith("Cookie: ") }?.removePrefix("Cookie: ")
                        seen += "$path $cookie"
                        val head = redirects[path]?.let { "302 Found\r\nLocation: $it" } ?: "200 OK"
                        val response = "HTTP/1.1 $head\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
                        socket.getOutputStream().write(response.toByteArray())
                    }
                }
            }
            val request = Request.Builder().url("http://127.0.0.1:${server.localPort}/start").build()
            browserHttpClient(cookiesFor).newCall(request).execute().use { assertEquals(200, it.code) }
            worker.join(5_000)
            seen
        }
}
