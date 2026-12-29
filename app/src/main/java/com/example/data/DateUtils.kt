package com.example.data

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * API 24-safe date utilities using Calendar + SimpleDateFormat (avoids java.time crashes on minSdk 24).
 */
object DateUtils {
    private val keyFormat: SimpleDateFormat
        get() = SimpleDateFormat("yyyy-MM-dd", Locale.US)

    private val shortDayFormat: SimpleDateFormat
        get() = SimpleDateFormat("EEE", Locale.getDefault())

    private val readableFormat: SimpleDateFormat
        get() = SimpleDateFormat("EEEE, MMM d", Locale.getDefault())

    private val monthDayFormat: SimpleDateFormat
        get() = SimpleDateFormat("MMM d", Locale.getDefault())

    fun todayKey(): String = keyFormat.format(Calendar.getInstance().time)

    fun dateKeyDaysAgo(daysAgo: Int): String {
        val cal = Calendar.getInstance()
        cal.add(Calendar.DAY_OF_YEAR, -daysAgo)
        return keyFormat.format(cal.time)
    }

    fun lastNDaysKeys(count: Int): List<String> =
        (count - 1 downTo 0).map { dateKeyDaysAgo(it) }

    fun previousDateKey(dateKey: String): String {
        val cal = parseToCalendar(dateKey) ?: return todayKey()
        cal.add(Calendar.DAY_OF_YEAR, -1)
        return keyFormat.format(cal.time)
    }

    fun dayOfMonthNumber(dateKey: String): String {
        val cal = parseToCalendar(dateKey) ?: return ""
        return cal.get(Calendar.DAY_OF_MONTH).toString()
    }

    fun shortWeekday(dateKey: String): String {
        val cal = parseToCalendar(dateKey) ?: return ""
        return shortDayFormat.format(cal.time).take(3)
    }

    fun readableLabel(dateKey: String): String {
        if (dateKey == todayKey()) return "Today · ${monthDay(dateKey)}"
        if (dateKey == dateKeyDaysAgo(1)) return "Yesterday · ${monthDay(dateKey)}"
        val cal = parseToCalendar(dateKey) ?: return dateKey
        return readableFormat.format(cal.time)
    }

    fun monthDay(dateKey: String): String {
        val cal = parseToCalendar(dateKey) ?: return dateKey
        return monthDayFormat.format(cal.time)
    }

    fun logDocId(habitId: String, dateKey: String): String =
        "${habitId}_${dateKey.replace("-", "")}"

    fun greetingForHour(hourOfDay: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)): String =
        when (hourOfDay) {
            in 5..11 -> "Good morning"
            in 12..16 -> "Good afternoon"
            in 17..21 -> "Good evening"
            else -> "Wind down well"
        }

    fun computeStreaks(completedDates: Set<String>, today: String = todayKey()): Pair<Long, Long> {
        if (completedDates.isEmpty()) return 0L to 0L

        // Current streak: count backwards from today, or yesterday if today isn't completed yet
        var current = 0L
        var cursor = if (completedDates.contains(today)) today else previousDateKey(today)
        var guard = 0
        while (completedDates.contains(cursor) && guard < 10000) {
            current++
            cursor = previousDateKey(cursor)
            guard++
        }

        // Best streak: sort chronologically and scan consecutive runs
        val sorted = completedDates.sorted()
        var best = 0L
        var run = 0L
        var prev: String? = null
        for (date in sorted) {
            if (prev != null && previousDateKey(date) == prev) {
                run++
            } else {
                run = 1L
            }
            if (run > best) best = run
            prev = date
        }

        return current to best
    }

    private fun parseToCalendar(dateKey: String): Calendar? {
        return try {
            val parsed = keyFormat.parse(dateKey) ?: return null
            Calendar.getInstance().apply { time = parsed }
        } catch (_: Exception) {
            null
        }
    }
}
