package app.capsa.feature.reader.book

import app.capsa.core.model.ReaderNightModeConfig
import app.capsa.feature.reader.book.components.applyWarmthToHex
import app.capsa.feature.reader.book.components.formatMinutesOfDay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReaderNightModeTest {

    @Test
    fun overnightScheduleMatchesLateNightAndEarlyMorning() {
        val config = ReaderNightModeConfig(
            scheduleEnabled = true,
            startMinutes = 22 * 60,
            endMinutes = 7 * 60,
        )
        assertTrue(config.isWithinSchedule(22 * 60))
        assertTrue(config.isWithinSchedule(23 * 60 + 45))
        assertTrue(config.isWithinSchedule(0))
        assertTrue(config.isWithinSchedule(6 * 60 + 59))
        assertFalse(config.isWithinSchedule(7 * 60))
        assertFalse(config.isWithinSchedule(14 * 60))
        assertFalse(config.isWithinSchedule(21 * 60 + 59))
    }

    @Test
    fun daytimeScheduleMatchesBetweenStartAndEnd() {
        val config = ReaderNightModeConfig(
            scheduleEnabled = true,
            startMinutes = 9 * 60,
            endMinutes = 17 * 60,
        )
        assertFalse(config.isWithinSchedule(8 * 60 + 59))
        assertTrue(config.isWithinSchedule(9 * 60))
        assertTrue(config.isWithinSchedule(13 * 60))
        assertFalse(config.isWithinSchedule(17 * 60))
    }

    @Test
    fun scheduleOverrideTakesPrecedenceWhenProvided() {
        val scheduled = ReaderNightModeConfig(
            enabled = false,
            scheduleEnabled = true,
            startMinutes = 22 * 60,
            endMinutes = 7 * 60,
        )
        assertTrue(scheduled.isActiveAt(23 * 60, scheduleOverrideActive = null))
        assertFalse(scheduled.isActiveAt(23 * 60, scheduleOverrideActive = false))
        assertTrue(scheduled.isActiveAt(14 * 60, scheduleOverrideActive = true))

        val manual = ReaderNightModeConfig(enabled = true, scheduleEnabled = false)
        assertTrue(manual.isActiveAt(14 * 60, scheduleOverrideActive = false))
    }

    @Test
    fun warmthPreservesTrueAmoledBlackAndCutsBlueChannel() {
        assertEquals("#000000", applyWarmthToHex("#000000", 0.8f))
        assertEquals("#FFFFFF", applyWarmthToHex("#FFFFFF", 0f))

        val warmedWhite = applyWarmthToHex("#FFFFFF", 0.5f)
        val r = warmedWhite.substring(1, 3).toInt(16)
        val g = warmedWhite.substring(3, 5).toInt(16)
        val b = warmedWhite.substring(5, 7).toInt(16)
        assertEquals(255, r)
        assertTrue("Green should soften slightly ($g)", g in 210..230)
        assertTrue("Blue should be strongly reduced ($b)", b in 150..175)
    }

    @Test
    fun formatMinutesOfDayFormatsZeroPadded24h() {
        assertEquals("00:00", formatMinutesOfDay(0))
        assertEquals("07:05", formatMinutesOfDay(7 * 60 + 5))
        assertEquals("22:30", formatMinutesOfDay(22 * 60 + 30))
    }
}
