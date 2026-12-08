package app.capsa.core.security

import java.net.URI
import java.util.Locale

/**
 * Lightweight, 100% FOSS host/URL filter and SSRF guard for the Hardened In-App Browser
 * and future QuickJS plugin runtime.
 */
object BrowserSecurityGuard {
    private val blockedHosts = setOf(
        "doubleclick.net",
        "googlesyndication.com",
        "googleadservices.com",
        "google-analytics.com",
        "googletagmanager.com",
        "adservice.google.com",
        "facebook.net",
        "connect.facebook.net",
        "pixel.facebook.com",
        "adnxs.com",
        "taboola.com",
        "outbrain.com",
        "popads.net",
        "popcash.net",
        "propellerads.com",
        "exoclick.com",
        "juicyads.com",
        "mc.yandex.ru",
        "scorecardresearch.com",
        "quantserve.com",
        "criteo.com",
        "amazon-adsystem.com",
        "hotjar.com",
        "mixpanel.com",
        "segment.io",
        "sentry.io",
    )

    private val blockedSchemes = listOf("intent:", "market:", "javascript:")
    private val loopbackHosts = setOf("localhost", "::1", "[::1]")
    private val readableExtensions = listOf(".epub", ".cbz", ".cbr", ".cb7", ".pdf")

    fun isAdOrTrackerUrl(url: String): Boolean {
        val host = extractHost(url) ?: return false
        return blockedHosts.any { blocked ->
            host == blocked || host.endsWith(".$blocked")
        }
    }

    fun isBlockedNavigationUrl(url: String): Boolean {
        val lower = url.trim().lowercase(Locale.ROOT)
        if (blockedSchemes.any { lower.startsWith(it) }) {
            return true
        }
        return lower.endsWith(".apk") || lower.contains(".apk?")
    }

    fun isInterceptableReadingDownload(url: String): Boolean {
        val path = try {
            URI(url).path?.lowercase(Locale.ROOT) ?: url.lowercase(Locale.ROOT)
        } catch (_: Exception) {
            url.lowercase(Locale.ROOT)
        }
        return readableExtensions.any { path.endsWith(it) }
    }

    /**
     * Blocks private LAN / loopback / link-local IPs to prevent SSRF from untrusted JS plugins.
     */
    fun isPrivateOrLoopbackHost(host: String): Boolean {
        val normalized = host.lowercase(Locale.ROOT).trim()
        if (normalized in loopbackHosts || normalized.endsWith(".local")) return true
        val parts = normalized.split('.').mapNotNull { it.toIntOrNull() }
        if (parts.size != 4) return false
        return isPrivateIpv4(firstOctet = parts[0], secondOctet = parts[1])
    }

    private fun isPrivateIpv4(firstOctet: Int, secondOctet: Int): Boolean = when (firstOctet) {
        0, 10, 127 -> true
        169 -> secondOctet == 254
        172 -> secondOctet in 16..31
        192 -> secondOctet == 168
        else -> false
    }

    private fun extractHost(url: String): String? = try {
        URI(url).host?.lowercase(Locale.ROOT)
    } catch (_: Exception) {
        null
    }
}
