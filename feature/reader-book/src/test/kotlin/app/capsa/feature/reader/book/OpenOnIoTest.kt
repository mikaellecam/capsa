package app.capsa.feature.reader.book

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.concurrent.CountDownLatch

class OpenOnIoTest {
    @Test
    fun handsBackTheOpenedFileWhenCancelledWhileOpening() = runBlocking {
        val opening = CountDownLatch(1)
        val cancelled = CountDownLatch(1)
        var received: String? = null
        val job = launch {
            received = openOnIo {
                opening.countDown()
                cancelled.await()
                "book"
            }
        }
        launch(Dispatchers.IO) {
            opening.await()
            job.cancel()
            cancelled.countDown()
        }
        job.join()
        assertEquals("book", received)
    }
}
