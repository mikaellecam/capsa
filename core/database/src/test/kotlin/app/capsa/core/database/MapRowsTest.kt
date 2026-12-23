package app.capsa.core.database

import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.single
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class MapRowsTest {

    @Test
    fun `converts rows in order and off the collecting thread`() = runBlocking {
        val collector = Thread.currentThread()
        val rows = flowOf(listOf(1, 2, 3)).mapRows { it * 10 to Thread.currentThread() }.single()

        assertEquals(listOf(10, 20, 30), rows.map { it.first })
        rows.forEach { assertNotEquals(collector, it.second) }
    }
}
