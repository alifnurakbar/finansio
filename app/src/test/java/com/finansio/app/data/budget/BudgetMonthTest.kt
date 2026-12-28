package com.finansio.app.data.budget

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar

class BudgetMonthTest {

    private fun date(year: Int, month: Int, day: Int) = Calendar.getInstance().apply { clear(); set(year, month, day, 12, 0) }

    @Test
    fun `bulan depan ikut dipantau walau ganti tahun`() {
        assertEquals(listOf("202612", "202701"), BudgetMonth.watched(date(2026, Calendar.DECEMBER, 31)).map { it.key })
        assertEquals(listOf("202701", "202702"), BudgetMonth.watched(date(2027, Calendar.JANUARY, 31)).map { it.key })
    }

    @Test
    fun `sisa hari dihitung dari hari ini atau sebulan penuh`() {
        val now = date(2026, Calendar.DECEMBER, 28)
        assertEquals(4, BudgetMonth(2026, Calendar.DECEMBER).daysLeft(now))
        assertEquals(31, BudgetMonth(2027, Calendar.JANUARY).daysLeft(now))
    }
}
