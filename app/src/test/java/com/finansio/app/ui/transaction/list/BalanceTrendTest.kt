package com.finansio.app.ui.transaction.list

import com.finansio.app.data.local.entity.TransactionEntity
import com.finansio.app.data.local.entity.TransactionType
import com.finansio.app.util.DateUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class BalanceTrendTest {

    private fun at(day: Int, month: Int = Calendar.DECEMBER): Calendar =
        Calendar.getInstance(DateUtils.localeID).apply { clear(); set(2026, month, day, 23, 30) }

    private fun tx(day: Int, amount: Long, type: TransactionType) =
        TransactionEntity(amount = amount, type = type, categoryId = null, categoryName = "", note = null, date = at(day).timeInMillis)

    private val sample = listOf(
        tx(20, 400_000, TransactionType.EXPENSE),
        tx(3, 1_500_000, TransactionType.INCOME),
        tx(10, 1_000_000, TransactionType.INCOME)
    )

    @Test
    fun `titik terakhir sama dengan total balance`() {
        val trend = buildBalanceTrend(sample, 2026, Calendar.DECEMBER)
        assertEquals(listOf(START_DAY, 3, 10, 20, END_DAY), trend.points.map { it.day })
        assertEquals(listOf(0L, 1_500_000L, 2_500_000L, 2_100_000L, 2_100_000L), trend.points.map { it.balance })
        assertEquals(400_000L, trend.points.sumOf { it.expense })
        assertEquals(2_500_000L, trend.points.sumOf { it.income })
    }

    @Test
    fun `dua pemasukan di tanggal sama dijumlahkan tapi rinciannya tetap ada`() {
        val trend = buildBalanceTrend(
            listOf(tx(10, 500_000, TransactionType.INCOME), tx(10, 500_000, TransactionType.INCOME)),
            2026, Calendar.DECEMBER
        )
        val day = trend.points.single { it.day == 10 }
        assertEquals(1_000_000L, day.income)
        assertEquals(2, day.transactions.size)
    }

    @Test
    fun `bulan tanpa transaksi hanya punya titik awal`() {
        assertEquals(listOf(BalancePoint(0, 0, 0, 0)), buildBalanceTrend(emptyList(), 2026, Calendar.DECEMBER).points)
    }

    @Test
    fun `kurva tidak pernah melewati nilai asli`() {
        val v = listOf(0f, 1500f, 500f, 520f, 2100f, 2100f, -300f)
        val m = monotoneSlopes(v)
        for (i in 0 until v.lastIndex) {
            val lo = minOf(v[i], v[i + 1]) - 0.01f
            val hi = maxOf(v[i], v[i + 1]) + 0.01f
            for (k in 0..20) {
                val u = k / 20f
                val w = 1 - u
                val y = w * w * w * v[i] + 3 * w * w * u * (v[i] + m[i] / 3) +
                    3 * w * u * u * (v[i + 1] - m[i + 1] / 3) + u * u * u * v[i + 1]
                assertTrue("segmen $i: $y", y in lo..hi)
            }
        }
    }

    @Test
    fun `sumbu bulat dan memuat semua nilai`() {
        assertEquals(listOf(0L, 1_000_000L, 2_000_000L, 3_000_000L), balanceAxisTicks(listOf(0, 2_100_000)))
        assertEquals(listOf(-60_000L, -40_000L, -20_000L, 0L), balanceAxisTicks(listOf(0, -60_000)))
        assertEquals(listOf(0L), balanceAxisTicks(listOf(0, 0)))
        assertEquals(listOf(-1L, 0L, 1L, 2L), balanceAxisTicks(listOf(-1, 2)))
    }
}
