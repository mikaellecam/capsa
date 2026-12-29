package app.capsa.source.server

import java.io.IOException

/** [message] is written for the user. */
open class ServerException(override val message: String, cause: Throwable? = null) : IOException(message, cause)

/** The server does not know this device, or no longer does. */
class NotPairedException : ServerException("This device is no longer connected to your server. Connect it again.")

/** Nothing answered. */
class UnreachableException(host: String, cause: IOException) : ServerException("Couldn't reach $host.", cause)
