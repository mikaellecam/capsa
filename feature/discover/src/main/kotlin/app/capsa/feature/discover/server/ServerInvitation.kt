package app.capsa.feature.discover.server

import android.net.Uri
import app.capsa.source.server.CapsaServerClient

/** What the QR code of a Capsa Server leads to: `capsa://connect?address=…&code=…`. */
data class ServerInvitation(val address: String, val code: String) {
    companion object {
        fun from(link: Uri): ServerInvitation? {
            if (link.scheme != "capsa" || link.host != "connect") return null
            val address = link.getQueryParameter("address")?.let(CapsaServerClient::parseAddress) ?: return null
            val code = link.getQueryParameter("code")?.takeIf { it.isNotBlank() } ?: return null
            return ServerInvitation(address.toString(), code)
        }
    }
}
