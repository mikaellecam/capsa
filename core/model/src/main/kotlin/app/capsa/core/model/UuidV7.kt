package app.capsa.core.model

import java.security.SecureRandom
import java.util.UUID

/**
 * Generates RFC 9562 UUIDv7 identifiers (time-ordered, globally unique)
 * so every local record is sync-ready across Android, iOS, and Desktop.
 */
object UuidV7 {
    private val random = SecureRandom()

    fun generate(timestampMs: Long = System.currentTimeMillis()): String {
        val randBytes = ByteArray(10)
        random.nextBytes(randBytes)

        val msb = ((timestampMs and 0xFFFFFFFFFFFFL) shl 16) or
            (0x7000L) or
            ((randBytes[0].toLong() and 0x0FL) shl 8) or
            (randBytes[1].toLong() and 0xFFL)

        val lsb = (0x8000000000000000uL.toLong()) or
            ((randBytes[2].toLong() and 0x3FL) shl 56) or
            ((randBytes[3].toLong() and 0xFFL) shl 48) or
            ((randBytes[4].toLong() and 0xFFL) shl 40) or
            ((randBytes[5].toLong() and 0xFFL) shl 32) or
            ((randBytes[6].toLong() and 0xFFL) shl 24) or
            ((randBytes[7].toLong() and 0xFFL) shl 16) or
            ((randBytes[8].toLong() and 0xFFL) shl 8) or
            (randBytes[9].toLong() and 0xFFL)

        return UUID(msb, lsb).toString()
    }
}
