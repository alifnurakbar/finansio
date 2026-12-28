package com.finansio.app.ui.transaction.history

import com.finansio.app.data.local.entity.TransactionEntity
import com.finansio.app.data.local.entity.TransactionType
import com.finansio.app.util.DateUtils
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar

class DayGroupTest {

    private fun tx(id: Int, day: Int, hour: Int, amount: Long, type: TransactionType) = TransactionEntity(
        id, amount, type, null, "", null,
        Calendar.getInstance(DateUtils.localeID).apply { clear(); set(2027, Calendar.JANUARY, day, hour, 0) }.timeInMillis
    )

    private val sample = listOf(
        tx(1, 1, 0, 1_500_000, TransactionType.INCOME),
        tx(2, 10, 7, 500_000, TransactionType.INCOME),
        tx(3, 10, 23, 200_000, TransactionType.EXPENSE),
        tx(4, 4, 7, 85_000, TransactionType.EXPENSE)
    )

    @Test
    fun `terbaru dimulai dari akhir bulan`() {
        val groups = groupByDay(sample, newestFirst = true)
        assertEquals(listOf(listOf(3, 2), listOf(4), listOf(1)), groups.map { g -> g.transactions.map { it.id } })
    }

    @Test
    fun `terlama dimulai dari tanggal satu`() {
        val groups = groupByDay(sample, newestFirst = false)
        assertEquals(listOf(listOf(1), listOf(4), listOf(2, 3)), groups.map { g -> g.transactions.map { it.id } })
    }

    @Test
    fun `angka di judul adalah masuk dikurangi keluar`() {
        assertEquals(listOf(1_500_000L, -85_000L, 300_000L), groupByDay(sample, newestFirst = false).map { it.net })
        assertEquals(emptyList<DayGroup>(), groupByDay(emptyList(), newestFirst = true))
    }

    @Test
    fun `judul tanggal memakai bahasa Indonesia`() {
        assertEquals("Jumat, 1 Januari", groupByDay(sample, newestFirst = false).first().label)
    }
}
