package com.finansio.app.data.budget

import com.finansio.app.util.DateUtils
import java.util.Calendar

/** Satu bulan anggaran. [month] dimulai dari 0 (Calendar.JANUARY = 0). */
data class BudgetMonth(val year: Int, val month: Int) {
    /** Penanda bulan di SharedPreferences, misalnya "202701". */
    val key: String get() = "%04d%02d".format(year, month + 1)
    val label: String get() = DateUtils.formatMonthYear(year, month)

    /** Sisa hari termasuk hari ini; untuk bulan yang belum mulai, seluruh hari di bulan itu. */
    fun daysLeft(now: Calendar = Calendar.getInstance()): Int {
        val first = Calendar.getInstance().apply { clear(); set(year, month, 1) }
        val days = first.getActualMaximum(Calendar.DAY_OF_MONTH)
        val isCurrent = now.get(Calendar.YEAR) == year && now.get(Calendar.MONTH) == month
        return if (isCurrent) days - now.get(Calendar.DAY_OF_MONTH) + 1 else days
    }

    companion object {
        fun current(now: Calendar = Calendar.getInstance()) =
            BudgetMonth(now.get(Calendar.YEAR), now.get(Calendar.MONTH))

        /** Bulan yang dipantau: bulan berjalan dan bulan depan, karena transaksi boleh dicatat lebih awal. */
        fun watched(now: Calendar = Calendar.getInstance()): List<BudgetMonth> {
            val next = (now.clone() as Calendar).apply {
                set(Calendar.DAY_OF_MONTH, 1)
                add(Calendar.MONTH, 1)
            }
            return listOf(current(now), current(next))
        }
    }
}
