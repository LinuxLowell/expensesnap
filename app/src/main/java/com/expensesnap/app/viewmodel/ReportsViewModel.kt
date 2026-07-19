package com.expensesnap.app.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.expensesnap.app.ExpenseSnapApplication
import com.expensesnap.app.data.AppSettings
import com.expensesnap.app.data.CategoryDao
import com.expensesnap.app.data.Currency
import com.expensesnap.app.data.ExpenseDao
import com.expensesnap.app.data.SettingsRepository
import com.expensesnap.app.viewmodel.DashboardViewModel.Period
import java.time.Clock
import java.time.LocalDate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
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
 *
 * Multi-currency: amounts aggregate in the primary currency using the same
 * [DashboardViewModel.splitByConvertibility] rules as the dashboard —
 * unconvertible foreign expenses are excluded and counted, never mixed in
 * raw.
 */
class ReportsViewModel(
    expenseDao: ExpenseDao,
    categoryDao: CategoryDao,
    private val clock: Clock = Clock.systemDefaultZone(),
    settingsRepository: SettingsRepository? = null,
) : ViewModel() {

    data class ReportRow(val name: String, val amount: Double)

    data class UiState(
        val period: Period = Period.MONTH,
        val total: Double = 0.0,
        val byCategory: List<ReportRow> = emptyList(),
        val byVendor: List<ReportRow> = emptyList(),
        /** Currency every amount in this state is denominated in. */
        val primaryCurrency: Currency = Currency.USD,
        /** Expenses excluded for lack of a conversion to the primary (FR-21). */
        val unconvertedCount: Int = 0,
        /** False until the first database emission — avoids an empty-state flash. */
        val loaded: Boolean = false,
    )

    private val period = MutableStateFlow(Period.MONTH)

    private val settingsFlow: Flow<AppSettings> =
        settingsRepository?.settings ?: MutableStateFlow(AppSettings())

    @OptIn(ExperimentalCoroutinesApi::class)
    val state: StateFlow<UiState> = combine(period, settingsFlow, ::Pair)
        .flatMapLatest { (selected, settings) ->
            val (from, to) = DashboardViewModel.periodRange(selected, LocalDate.now(clock))
            combine(
                expenseDao.getByDateRange(from, to),
                categoryDao.getAll(),
            ) { expenses, categories ->
                val namesById = categories.associate { it.id to it.name }
                val (countable, unconverted) =
                    DashboardViewModel.splitByConvertibility(expenses, settings)
                UiState(
                    period = selected,
                    total = countable.sumOf { (_, amount) -> amount },
                    byCategory = countable
                        .groupBy { (expense, _) -> expense.categoryId }
                        .map { (categoryId, group) ->
                            ReportRow(
                                name = categoryId?.let { namesById[it] } ?: "Uncategorized",
                                amount = group.sumOf { (_, amount) -> amount },
                            )
                        }
                        .sortedByDescending { it.amount },
                    byVendor = countable
                        .groupBy { (expense, _) -> expense.vendor }
                        .map { (vendor, group) ->
                            ReportRow(
                                name = vendor,
                                amount = group.sumOf { (_, amount) -> amount },
                            )
                        }
                        .sortedByDescending { it.amount },
                    primaryCurrency = settings.primaryCurrency,
                    unconvertedCount = unconverted,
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
                    settingsRepository = app.settingsRepository,
                )
            }
        }
    }
}
