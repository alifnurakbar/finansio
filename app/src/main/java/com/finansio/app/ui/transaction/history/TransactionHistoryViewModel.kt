package com.finansio.app.ui.transaction.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.finansio.app.data.repository.TransactionRepository
import com.finansio.app.ui.MonthFilterViewModel
import com.finansio.app.ui.SelectedMonth
import com.finansio.app.util.DateUtils
import kotlinx.coroutines.flow.*
import java.util.Calendar

/**
 * State halaman riwayat: transaksi bulan yang dipilih, difilter berdasarkan kata kunci.
 * Bulannya memakai MonthFilterViewModel yang sama dengan Beranda, jadi riwayat selalu
 * terbuka di bulan yang sedang dilihat di Beranda (dan sebaliknya).
 */
class TransactionHistoryViewModel(
    private val repository: TransactionRepository,
    private val monthFilterViewModel: MonthFilterViewModel
) : ViewModel() {

    val searchQuery = MutableStateFlow("")

    private val selectedMonth: StateFlow<SelectedMonth> = monthFilterViewModel.selectedMonth

    val monthLabel: StateFlow<String> = selectedMonth.map { m ->
        DateUtils.formatMonthYear(m.year, m.month)
    }.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000),
        DateUtils.formatMonthYear(selectedMonth.value.year, selectedMonth.value.month)
    )

    /** Riwayat tidak bisa maju melewati bulan sekarang. */
    val canGoNext: StateFlow<Boolean> = selectedMonth.map { isBeforeCurrentMonth(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), isBeforeCurrentMonth(selectedMonth.value))

    // Transaksi bulan yang dipilih (income maupun outcome), terbaru di atas
    private val allTransactionsForMonth = selectedMonth.flatMapLatest { m ->
        repository.getByDateRange(
            DateUtils.getStartOfMonth(m.year, m.month),
            DateUtils.getEndOfMonth(m.year, m.month)
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Difilter dengan kata kunci pencarian
    val filteredTransactions = combine(allTransactionsForMonth, searchQuery) { transactions, query ->
        if (query.isBlank()) {
            transactions
        } else {
            transactions.filter { tx ->
                val noteMatch = tx.note?.contains(query, ignoreCase = true) == true
                val categoryMatch = tx.categoryName.contains(query, ignoreCase = true)
                noteMatch || categoryMatch
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun nextMonth() {
        if (isBeforeCurrentMonth(selectedMonth.value)) monthFilterViewModel.nextMonth()
    }

    fun previousMonth() {
        monthFilterViewModel.prevMonth()
    }

    fun updateSearchQuery(query: String) {
        searchQuery.value = query
    }

    private fun isBeforeCurrentMonth(m: SelectedMonth): Boolean {
        val now = Calendar.getInstance(DateUtils.localeID)
        val nowYear = now.get(Calendar.YEAR)
        val nowMonth = now.get(Calendar.MONTH)
        return m.year < nowYear || (m.year == nowYear && m.month < nowMonth)
    }
}
