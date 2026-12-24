package app.capsa.core.database

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VolumeLabelTest {
    @Test
    fun `names the volume and chapter only when they say something`() {
        assertEquals("Vol. 2", volumeLabel(2f, 1f))
        assertEquals("Ch. 14.5", volumeLabel(null, 14.5f))
        assertEquals("Vol. 3 · Ch. 20", volumeLabel(3f, 20f))
        assertNull(volumeLabel(null, 1f))
        assertNull(volumeLabel(null, null))
    }
}
