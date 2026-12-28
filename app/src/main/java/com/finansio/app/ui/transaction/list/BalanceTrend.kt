package com.finansio.app.ui.transaction.list

import com.finansio.app.data.local.entity.TransactionEntity
import com.finansio.app.data.local.entity.TransactionType
import com.finansio.app.util.DateUtils
import java.util.Calendar
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow

/** Titik pembuka (saldo 0, sebelum ada transaksi) dan penutup (saldo akhir) di grafik. */
const val START_DAY = 0
const val END_DAY = 32

/** Satu titik di grafik saldo: total masuk/keluar pada tanggal itu, transaksinya, dan saldo setelahnya. */
data class BalancePoint(
    val day: Int,
    val income: Long,
    val expense: Long,
    val balance: Long,
    val transactions: List<TransactionEntity> = emptyList()
)

/** Saldo berjalan sebulan. Titik terakhir selalu sama dengan Total Balance bulan itu. */
data class BalanceTrend(val year: Int, val month: Int, val points: List<BalancePoint>)

/**
 * Saldo berjalan: titik awal, satu titik untuk setiap tanggal yang punya transaksi, lalu titik akhir.
 * Titik akhir membuat bukit transaksi terakhir tergambar utuh, tidak terpotong di tepi grafik.
 */
fun buildBalanceTrend(transactions: List<TransactionEntity>, year: Int, month: Int): BalanceTrend {
    val calendar = Calendar.getInstance(DateUtils.localeID)
    val byDay = transactions.groupBy {
        calendar.timeInMillis = it.date
        calendar.get(Calendar.DAY_OF_MONTH)
    }.toSortedMap()

    var balance = 0L
    val points = byDay.map { (day, txs) ->
        val income = txs.filter { it.type == TransactionType.INCOME }.sumOf { it.amount }
        val expense = txs.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amount }
        balance += income - expense
        BalancePoint(day, income, expense, balance, txs.sortedBy { it.id })
    }
    val start = BalancePoint(START_DAY, 0, 0, 0)
    if (points.isEmpty()) return BalanceTrend(year, month, listOf(start))
    return BalanceTrend(year, month, listOf(start) + points + BalancePoint(END_DAY, 0, 0, balance))
}

/**
 * Kemiringan tiap titik untuk kurva halus monoton (Fritsch-Carlson, jarak antar titik = 1).
 * Kurvanya tidak pernah melewati nilai kedua titik di ujungnya, jadi puncak gunung
 * selalu tepat di angka yang sebenarnya.
 */
fun monotoneSlopes(values: List<Float>): List<Float> {
    if (values.size < 2) return values.map { 0f }
    val deltas = values.zipWithNext { a, b -> b - a }
    return values.indices.map { i ->
        when (i) {
            0, values.lastIndex -> 0f // landai di kedua ujung, seperti kaki dan puncak gunung
            else -> {
                val a = deltas[i - 1]
                val b = deltas[i]
                if (a * b <= 0f) 0f else 2f * a * b / (a + b)
            }
        }
    }
}

/** Label sumbu yang bulat (kelipatan 1, 2, 2,5, atau 5 x 10^n), selalu memuat 0 dan semua nilai. */
fun balanceAxisTicks(values: List<Long>): List<Long> {
    val min = minOf(0L, values.minOrNull() ?: 0L)
    val max = maxOf(0L, values.maxOrNull() ?: 0L)
    if (min == max) return listOf(0L)
    val rough = ((max - min) / 3.0).coerceAtLeast(1.0)
    val magnitude = 10.0.pow(floor(log10(rough)))
    val step = listOf(1.0, 2.0, 2.5, 5.0, 10.0)
        .first { it * magnitude >= rough * 0.999 }
        .let { kotlin.math.ceil(it * magnitude).toLong() }
    val first = Math.floorDiv(min, step)
    val last = -Math.floorDiv(-max, step)
    return (first..last).map { it * step }
}
