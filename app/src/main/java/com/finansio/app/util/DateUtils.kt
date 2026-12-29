package com.finansio.app.util

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** Pembantu tanggal: awal/akhir bulan dan minggu, serta format tanggal Bahasa Indonesia. */
object DateUtils {
    val localeID = Locale("in", "ID")

    fun getStartOfMonth(): Long = getStartOfMonth(
        Calendar.getInstance(localeID).get(Calendar.YEAR),
        Calendar.getInstance(localeID).get(Calendar.MONTH)
    )

    fun getStartOfMonth(year: Int, month: Int): Long {
        val calendar = Calendar.getInstance(localeID)
        calendar.set(year, month, 1, 0, 0, 0)
        calendar.set(Calendar.MILLISECOND, 0)
        return calendar.timeInMillis
    }

    fun getEndOfMonth(): Long = getEndOfMonth(
        Calendar.getInstance(localeID).get(Calendar.YEAR),
        Calendar.getInstance(localeID).get(Calendar.MONTH)
    )

    fun getEndOfMonth(year: Int, month: Int): Long {
        val calendar = Calendar.getInstance(localeID)
        calendar.set(year, month, 1, 23, 59, 59)
        calendar.set(Calendar.MILLISECOND, 999)
        calendar.set(Calendar.DAY_OF_MONTH, calendar.getActualMaximum(Calendar.DAY_OF_MONTH))
        return calendar.timeInMillis
    }

    fun formatMonthYear(year: Int, month: Int): String {
        val calendar = Calendar.getInstance(localeID)
        calendar.set(year, month, 1)
        val sdf = java.text.SimpleDateFormat("MMMM yyyy", localeID)
        return sdf.format(calendar.time)
    }

    /** Senin pukul 00.00. [weeksFromNow] = 0 minggu ini, -1 minggu lalu, 1 minggu depan. */
    fun getStartOfWeek(weeksFromNow: Int = 0, now: Calendar = Calendar.getInstance(localeID)): Long {
        val calendar = now.clone() as Calendar
        // Calendar: Minggu = 1, Senin = 2, jadi Senin = 0 ... Minggu = 6 hari sejak awal pekan
        val daysSinceMonday = (calendar.get(Calendar.DAY_OF_WEEK) + 5) % 7
        calendar.set(Calendar.HOUR_OF_DAY, 0)
        calendar.set(Calendar.MINUTE, 0)
        calendar.set(Calendar.SECOND, 0)
        calendar.set(Calendar.MILLISECOND, 0)
        calendar.add(Calendar.DAY_OF_YEAR, weeksFromNow * 7 - daysSinceMonday)
        return calendar.timeInMillis
    }

    /** Minggu pukul 23.59 dari minggu yang dimulai pada [startOfWeek]. */
    fun getEndOfWeek(startOfWeek: Long): Long = addDays(startOfWeek, 7) - 1

    fun addDays(timestamp: Long, days: Int): Long = Calendar.getInstance(localeID).apply {
        timeInMillis = timestamp
        add(Calendar.DAY_OF_YEAR, days)
    }.timeInMillis

    /** Misalnya "28 Des - 3 Jan 2027". */
    fun formatWeekRange(startOfWeek: Long): String {
        val start = SimpleDateFormat("d MMM", localeID).format(Date(startOfWeek))
        val end = SimpleDateFormat("d MMM yyyy", localeID).format(Date(getEndOfWeek(startOfWeek)))
        return "$start - $end"
    }

    fun formatDisplayDate(timestamp: Long): String {
        val sdf = SimpleDateFormat("dd MMM yyyy", localeID)
        return sdf.format(Date(timestamp))
    }

    fun getMonthYearLabel(): String {
        val sdf = SimpleDateFormat("MMMM yyyy", localeID)
        return sdf.format(Date())
    }

    fun getMonthLabel(monthOffset: Int): String {
        val calendar = Calendar.getInstance(localeID)
        calendar.add(Calendar.MONTH, monthOffset)
        val sdf = SimpleDateFormat("MMMM yyyy", localeID)
        return sdf.format(calendar.time)
    }
}
