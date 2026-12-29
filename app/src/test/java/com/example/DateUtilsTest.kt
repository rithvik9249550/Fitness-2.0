package com.example

import com.example.data.DateUtils
import com.example.data.HabitCategory
import com.example.data.HabitColor
import com.example.data.MoodLevel
import com.example.data.TimeOfDaySlot
import org.junit.Assert.assertEquals
import org.junit.Test

class DateUtilsTest {
    @Test
    fun `computeStreaks returns zero for empty dates`() {
        val (current, best) = DateUtils.computeStreaks(emptySet(), today = "2026-12-29")
        assertEquals(0L, current)
        assertEquals(0L, best)
    }

    @Test
    fun `computeStreaks handles active streak through today`() {
        val dates = setOf("2026-12-26", "2026-12-27", "2026-12-28", "2026-12-29")
        val (current, best) = DateUtils.computeStreaks(dates, today = "2026-12-29")
        assertEquals(4L, current)
        assertEquals(4L, best)
    }

    @Test
    fun `computeStreaks preserves streak when yesterday completed but today pending`() {
        val dates = setOf("2026-12-20", "2026-12-21", "2026-12-22", "2026-12-27", "2026-12-28")
        val (current, best) = DateUtils.computeStreaks(dates, today = "2026-12-29")
        assertEquals(2L, current)
        assertEquals(3L, best)
    }

    @Test
    fun `logDocId builds deterministic firestore safe key`() {
        assertEquals("abc123_20261229", DateUtils.logDocId("abc123", "2026-12-29"))
    }

    @Test
    fun `enum safeParse falls back cleanly on unknown values`() {
        assertEquals(HabitCategory.ROUTINE, HabitCategory.safeParse("UNKNOWN"))
        assertEquals(TimeOfDaySlot.ANYTIME, TimeOfDaySlot.safeParse("MIDNIGHT"))
        assertEquals(HabitColor.SAGE, HabitColor.safeParse("NEON"))
        assertEquals(MoodLevel.GOOD, MoodLevel.safeParse("INVALID"))
    }
}
