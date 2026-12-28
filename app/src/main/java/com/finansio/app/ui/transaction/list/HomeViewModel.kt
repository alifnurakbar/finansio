package com.finansio.app.ui.transaction.list

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.finansio.app.data.local.entity.TransactionEntity
import com.finansio.app.data.local.entity.TransactionType
import com.finansio.app.data.repository.TransactionRepository
import com.finansio.app.ui.MonthFilterViewModel
import com.finansio.app.ui.SelectedMonth
import com.finansio.app.util.DateUtils
import kotlinx.coroutines.flow.*

/** State Beranda: total pemasukan/pengeluaran, saldo, grafik saldo harian, dan 5 transaksi terbaru, semuanya untuk bulan yang dipilih. */
class HomeViewModel(
    private val repository: TransactionRepository,
    private val monthFilterViewModel: MonthFilterViewModel
) : ViewModel() {

    private val selectedMonth: StateFlow<SelectedMonth> = monthFilterViewModel.selectedMonth

    val totalIncome: StateFlow<Long> = selectedMonth.flatMapLatest { m ->
        repository.getTotalByTypeAndDateRange(
            TransactionType.INCOME,
            DateUtils.getStartOfMonth(m.year, m.month),
            DateUtils.getEndOfMonth(m.year, m.month)
        )
    }.map { it ?: 0L }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0L)

    val totalExpense: StateFlow<Long> = selectedMonth.flatMapLatest { m ->
        repository.getTotalByTypeAndDateRange(
            TransactionType.EXPENSE,
            DateUtils.getStartOfMonth(m.year, m.month),
            DateUtils.getEndOfMonth(m.year, m.month)
        )
    }.map { it ?: 0L }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0L)

    val balance: StateFlow<Long> = combine(totalIncome, totalExpense) { income, expense ->
        income - expense
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0L)

    private val currentMonthTransactions: Flow<List<TransactionEntity>> = selectedMonth.flatMapLatest { m ->
        repository.getByDateRange(
            DateUtils.getStartOfMonth(m.year, m.month),
            DateUtils.getEndOfMonth(m.year, m.month)
        )
    }

    // 5 transaksi terbaru (income maupun outcome) dari bulan yang dipilih saja, bukan semua bulan.
    // getByDateRange sudah diurutkan dari tanggal terbaru.
    val transactions: StateFlow<List<TransactionEntity>> = currentMonthTransactions
        .map { it.take(5) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** Saldo berjalan per tanggal untuk grafik; titik terakhirnya sama dengan [balance]. */
    val balanceTrend: StateFlow<BalanceTrend> = selectedMonth.flatMapLatest { m ->
        repository.getByDateRange(
            DateUtils.getStartOfMonth(m.year, m.month),
            DateUtils.getEndOfMonth(m.year, m.month)
        ).map { buildBalanceTrend(it, m.year, m.month) }
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        selectedMonth.value.let { buildBalanceTrend(emptyList(), it.year, it.month) }
    )
}
