package app.capsa.feature.reader.book

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/**
 * Opens a file on the IO dispatcher and always hands it back, even if the caller was cancelled meanwhile.
 * A plain `withContext(Dispatchers.IO)` would drop the result, leaving the file open with no owner.
 * The caller must close what it gets if it no longer needs it.
 */
internal suspend fun <T> openOnIo(open: () -> T): T = withContext(NonCancellable) {
    withContext(Dispatchers.IO) { open() }
}
