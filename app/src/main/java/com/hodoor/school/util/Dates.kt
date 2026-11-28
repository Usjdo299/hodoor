package com.hodoor.school.util

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object Dates {
    private val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    fun today(): String = fmt.format(Date())
    fun of(millis: Long): String = fmt.format(Date(millis))
    fun timeOf(millis: Long): String =
        SimpleDateFormat("hh:mm a", Locale("ar")).format(Date(millis))

    fun daysAgo(n: Int): String {
        val c = Calendar.getInstance()
        c.add(Calendar.DAY_OF_YEAR, -n)
        return fmt.format(c.time)
    }

    fun dayOfWeek(date: String): Int { // 1=Mon..7=Sun
        val d = fmt.parse(date) ?: return 1
        val c = Calendar.getInstance()
        c.time = d
        return when (c.get(Calendar.DAY_OF_WEEK)) {
            Calendar.MONDAY -> 1; Calendar.TUESDAY -> 2; Calendar.WEDNESDAY -> 3
            Calendar.THURSDAY -> 4; Calendar.FRIDAY -> 5; Calendar.SATURDAY -> 6
            else -> 7
        }
    }

    fun weekdayAr(date: String): String = when (dayOfWeek(date)) {
        1 -> "الاثنين"; 2 -> "الثلاثاء"; 3 -> "الأربعاء"; 4 -> "الخميس"
        5 -> "الجمعة"; 6 -> "السبت"; else -> "الأحد"
    }

    fun addDays(date: String, n: Int): String {
        val d = fmt.parse(date) ?: return date
        val c = Calendar.getInstance(); c.time = d; c.add(Calendar.DAY_OF_YEAR, n)
        return fmt.format(c.time)
    }

    fun nowMillis(): Long = System.currentTimeMillis()

    /** minutes since midnight */
    fun minutesNow(): Int {
        val c = Calendar.getInstance()
        return c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE)
    }
}
