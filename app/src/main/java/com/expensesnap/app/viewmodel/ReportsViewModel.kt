package com.expensesnap.app.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.expensesnap.app.ExpenseSnapApplication
import com.expensesnap.app.data.CategoryDao
import com.expensesnap.app.data.ExpenseDao
import com.expensesnap.app.viewmodel.DashboardViewModel.Period
import java.time.Clock
import java.time.LocalDate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn

/**
 * Monthly/annual reports (FR-16): aggregates the selected period's expenses
 * by category and, independently, by vendor. Period-range math is shared
 * with the dashboard ([DashboardViewModel.periodRange]); the reports UI
 * offers only Month and Year.
 */
class ReportsViewModel(
    expenseDao: ExpenseDao,
    categoryDao: CategoryDao,
    private val clock: Clock = Clock.systemDefaultZone(),
) : ViewModel() {

    data class ReportRow(val name: String, val amount: Double)

    data class UiState(
        val period: Period = Period.MONTH,
        val total: Double = 0.0,
        val byCategory: List<ReportRow> = emptyList(),
        val byVendor: List<ReportRow> = emptyList(),
        /** False until the first database emission — avoids an empty-state flash. */
        val loaded: Boolean = false,
    )

    private val period = MutableStateFlow(Period.MONTH)

    @OptIn(ExperimentalCoroutinesApi::class)
    val state: StateFlow<UiState> = period
        .flatMapLatest { selected ->
            val (from, to) = DashboardViewModel.periodRange(selected, LocalDate.now(clock))
            combine(
                expenseDao.getByDateRange(from, to),
                categoryDao.getAll(),
            ) { expenses, categories ->
                val namesById = categories.associate { it.id to it.name }
                UiState(
                    period = selected,
                    total = expenses.sumOf { it.amount },
                    byCategory = expenses
                        .groupBy { it.categoryId }
                        .map { (categoryId, group) ->
                            ReportRow(
                                name = categoryId?.let { namesById[it] } ?: "Uncategorized",
                                amount = group.sumOf { it.amount },
                            )
                        }
                        .sortedByDescending { it.amount },
                    byVendor = expenses
                        .groupBy { it.vendor }
                        .map { (vendor, group) ->
                            ReportRow(name = vendor, amount = group.sumOf { it.amount })
                        }
                        .sortedByDescending { it.amount },
                    loaded = true,
                )
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState())

    fun onPeriodChange(newPeriod: Period) {
        period.value = newPeriod
    }

    companion object {
        /** Factory wiring DAOs from the application's database singleton. */
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY]
                    as ExpenseSnapApplication
                ReportsViewModel(
                    expenseDao = app.database.expenseDao(),
                    categoryDao = app.database.categoryDao(),
                )
            }
        }
    }
}
