package app.capsa.core.model

import kotlinx.serialization.Serializable

/** The reader's own Capsa Server, and the key it gave to this device. */
@Serializable
data class CapsaServer(
    /** Scheme, host and port, with a slash at the end. */
    val url: String,
    val accountName: String,
    val deviceId: String,
    val token: String,
)
