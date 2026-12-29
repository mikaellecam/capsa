package app.capsa.source.server

import java.io.IOException

/** [message] is written for the user. */
open class ServerException(override val message: String, cause: Throwable? = null) : IOException(message, cause)

/** The server does not know this device, or no longer does. */
class NotPairedException : ServerException("This device is no longer connected to your server. Connect it again.")

/** The password was given out by an admin, and only lets this person choose their own. */
class PasswordChangeNeededException :
    ServerException("This password was only for the first time. Choose your own to continue.")

/** Nothing answered. */
class UnreachableException(host: String, cause: IOException) : ServerException("Couldn't reach $host.", cause)
