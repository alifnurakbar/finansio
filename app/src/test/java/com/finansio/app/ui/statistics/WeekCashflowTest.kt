package com.finansio.app.ui.statistics

import com.finansio.app.data.local.entity.TransactionEntity
import com.finansio.app.data.local.entity.TransactionType
import com.finansio.app.util.DateUtils
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar

class WeekCashflowTest {

    private fun at(year: Int, month: Int, day: Int, hour: Int = 7, minute: Int = 0) =
        Calendar.getInstance(DateUtils.localeID).apply { clear(); set(year, month, day, hour, minute) }

    private fun tx(date: Calendar, amount: Long, type: TransactionType) =
        TransactionEntity(0, amount, type, null, "", null, date.timeInMillis)

    private val monday = at(2026, Calendar.DECEMBER, 28, 0).timeInMillis

    @Test
    fun `minggu dimulai Senin walau hari ini Minggu dan bisa digeser`() {
        assertEquals(monday, DateUtils.getStartOfWeek(0, at(2027, Calendar.JANUARY, 3, 23, 59)))
        assertEquals(monday, DateUtils.getStartOfWeek(0, at(2026, Calendar.DECEMBER, 28, 0)))
        assertEquals(at(2027, Calendar.JANUARY, 4, 0).timeInMillis, DateUtils.getStartOfWeek(1, at(2026, Calendar.DECEMBER, 30)))
        assertEquals("28 Des - 3 Jan 2027", DateUtils.formatWeekRange(monday))
    }

    @Test
    fun `transaksi masuk ke hari yang benar`() {
        val days = buildWeek(
            listOf(
                tx(at(2027, Calendar.JANUARY, 1, 0), 1_500_000, TransactionType.INCOME),
                tx(at(2027, Calendar.JANUARY, 2), 18_000, TransactionType.EXPENSE),
                tx(at(2027, Calendar.JANUARY, 3, 23, 59), 30_000, TransactionType.EXPENSE),
                tx(at(2027, Calendar.JANUARY, 4, 0), 85_000, TransactionType.EXPENSE)
            ),
            monday
        )
        assertEquals(listOf(0L, 0L, 0L, 0L, 1_500_000L, 0L, 0L), days.map { it.income })
        assertEquals(listOf(0L, 0L, 0L, 0L, 0L, 18_000L, 30_000L), days.map { it.expense })
        assertEquals("Jum\n1", days[4].label)
        assertEquals("Jumat, 1 Jan 2027", days[4].detailLabel)
    }
}
