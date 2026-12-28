package com.finansio.app.ui.transaction.history

import com.finansio.app.data.local.entity.TransactionEntity
import com.finansio.app.data.local.entity.TransactionType
import com.finansio.app.util.DateUtils
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date

/** Transaksi satu tanggal di Riwayat. [net] = uang masuk dikurangi uang keluar hari itu. */
data class DayGroup(val startOfDay: Long, val net: Long, val transactions: List<TransactionEntity>) {
    /** Misalnya "Rabu, 20 Januari". Tahun sudah tertulis di pemilih bulan. */
    val label: String get() = SimpleDateFormat("EEEE, d MMMM", DateUtils.localeID).format(Date(startOfDay))
}

/** Kelompokkan per tanggal. Di tanggal yang sama, urutannya mengikuti waktu lalu urutan pencatatan. */
fun groupByDay(transactions: List<TransactionEntity>, newestFirst: Boolean): List<DayGroup> {
    val calendar = Calendar.getInstance(DateUtils.localeID)
    val oldestFirst = transactions
        .sortedWith(compareBy({ it.date }, { it.id }))
        .groupBy { tx ->
            calendar.timeInMillis = tx.date
            calendar.set(Calendar.HOUR_OF_DAY, 0)
            calendar.set(Calendar.MINUTE, 0)
            calendar.set(Calendar.SECOND, 0)
            calendar.set(Calendar.MILLISECOND, 0)
            calendar.timeInMillis
        }
        .map { (day, txs) ->
            DayGroup(day, txs.sumOf { if (it.type == TransactionType.INCOME) it.amount else -it.amount }, txs)
        }
    return if (newestFirst) oldestFirst.reversed().map { it.copy(transactions = it.transactions.reversed()) } else oldestFirst
}
