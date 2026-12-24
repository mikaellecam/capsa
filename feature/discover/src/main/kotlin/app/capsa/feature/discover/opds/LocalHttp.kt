package app.capsa.feature.discover.opds

import okhttp3.Dns
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import java.net.Inet6Address
import java.net.InetAddress
import java.net.Proxy

/**
 * Stands in for the address of a home server without encryption. Android blocks http:// for the whole app except for
 * this name, which no other code uses and which can't exist on the internet, so web pages, covers and every other
 * connection stay encrypted. Must match network_security_config.xml.
 */
private const val HOME_SERVER_ALIAS = "home-server.capsa.invalid"

internal fun HttpUrl.toAlias(): HttpUrl = newBuilder().host(HOME_SERVER_ALIAS).build()

/** Undoes [toAlias], so links in a page resolve against the real address. */
internal fun HttpUrl.fromAlias(server: HttpUrl): HttpUrl =
    if (host == HOME_SERVER_ALIAS) newBuilder().host(server.host).build() else this

/** A client that reaches only [server], and only while it is on the reader's own network. */
internal fun OkHttpClient.forHomeServer(server: HttpUrl): OkHttpClient = newBuilder()
    .proxy(Proxy.NO_PROXY)
    .dns(
        object : Dns {
            override fun lookup(hostname: String): List<InetAddress> =
                InetAddress.getAllByName(server.host).filter { it.isOnOwnNetwork() }.ifEmpty {
                    throw OpdsException("http:// only works for servers on your own network. Use https:// instead.")
                }
        },
    )
    .addNetworkInterceptor { chain ->
        val realUrl = chain.request().url.fromAlias(server)
        val response = chain.proceed(chain.request().newBuilder().header("Host", realUrl.hostHeader()).build())
        val redirect = response.header("Location")?.let(realUrl::resolve)
        if (redirect != null && redirect.isSameServer(server)) {
            response.newBuilder().header("Location", redirect.toAlias().toString()).build()
        } else {
            response
        }
    }
    .build()

internal fun HttpUrl.isSameServer(other: HttpUrl): Boolean =
    scheme == other.scheme && host == other.host && port == other.port

private fun HttpUrl.hostHeader(): String {
    val name = if (':' in host) "[$host]" else host
    return if (port == HttpUrl.defaultPort(scheme)) name else "$name:$port"
}

/** Home and office networks, this device, and private networks such as Tailscale (100.64.0.0/10). */
internal fun InetAddress.isOnOwnNetwork(): Boolean {
    if (isLoopbackAddress || isSiteLocalAddress || isLinkLocalAddress) return true
    val first = address[0].toInt() and 0xff
    val second = address[1].toInt() and 0xff
    return if (this is Inet6Address) first and 0xfe == 0xfc else first == 100 && second in 64..127
}
