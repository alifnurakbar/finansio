package com.finansio.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.finansio.app.data.repository.CategoryRepository
import com.finansio.app.data.repository.TransactionRepository
import com.finansio.app.ui.category.CategoryViewModel
import com.finansio.app.ui.MonthFilterViewModel
import com.finansio.app.ui.statistics.StatisticsViewModel
import com.finansio.app.ui.transaction.form.TransactionFormViewModel
import com.finansio.app.ui.transaction.history.TransactionHistoryViewModel
import com.finansio.app.ui.transaction.list.HomeViewModel

/** Pabrik ViewModel: memberikan repository yang dibutuhkan ke setiap ViewModel. */
@Suppress("UNCHECKED_CAST")
class FinansioViewModelFactory(
    private val transactionRepository: TransactionRepository,
    private val categoryRepository: CategoryRepository,
    private val aiRepository: com.finansio.app.data.repository.AiRepository,
    private val monthFilterViewModel: MonthFilterViewModel,
    private val budgetRepository: com.finansio.app.data.repository.BudgetRepository
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return when {
            modelClass.isAssignableFrom(HomeViewModel::class.java) -> {
                HomeViewModel(transactionRepository, monthFilterViewModel) as T
            }
            modelClass.isAssignableFrom(StatisticsViewModel::class.java) -> {
                StatisticsViewModel(transactionRepository, monthFilterViewModel, aiRepository) as T
            }
            modelClass.isAssignableFrom(CategoryViewModel::class.java) -> {
                CategoryViewModel(categoryRepository) as T
            }
            modelClass.isAssignableFrom(TransactionFormViewModel::class.java) -> {
                TransactionFormViewModel(transactionRepository, categoryRepository) as T
            }
            modelClass.isAssignableFrom(TransactionHistoryViewModel::class.java) -> {
                TransactionHistoryViewModel(transactionRepository, monthFilterViewModel) as T
            }
            modelClass.isAssignableFrom(com.finansio.app.ui.scanner.ScanResultViewModel::class.java) -> {
                com.finansio.app.ui.scanner.ScanResultViewModel(aiRepository, categoryRepository, transactionRepository) as T
            }
            modelClass.isAssignableFrom(com.finansio.app.ui.budget.BudgetViewModel::class.java) -> {
                com.finansio.app.ui.budget.BudgetViewModel(budgetRepository, categoryRepository, monthFilterViewModel) as T
            }
            modelClass.isAssignableFrom(com.finansio.app.ui.chat.ChatViewModel::class.java) -> {
                com.finansio.app.ui.chat.ChatViewModel(
                    aiRepository,
                    com.finansio.app.data.chat.FinanceContextBuilder(transactionRepository, budgetRepository)
                ) as T
            }
            else -> throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }
}
