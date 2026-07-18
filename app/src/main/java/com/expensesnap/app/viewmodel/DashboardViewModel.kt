package com.expensesnap.app.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.expensesnap.app.ExpenseSnapApplication
import com.expensesnap.app.data.CategoryDao
import com.expensesnap.app.data.ExpenseDao
import java.time.Clock
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn

/**
 * Dashboard aggregation (FR-13/FR-14): defaults to the current week and
 * exposes total spend plus per-category sums for the selected period. The
 * user's calendar date comes from [clock] (device zone); the ranges are then
 * converted to UTC-midnight millis to match how expense dates are stored.
 */
class DashboardViewModel(
    expenseDao: ExpenseDao,
    categoryDao: CategoryDao,
    private val clock: Clock = Clock.systemDefaultZone(),
) : ViewModel() {

    enum class Period(val label: String, val summaryLabel: String) {
        WEEK("Week", "This Week"),
        MONTH("Month", "This Month"),
        YEAR("Year", "This Year"),
    }

    data class CategorySlice(val name: String, val amount: Double)

    data class UiState(
        val period: Period = Period.WEEK,
        val total: Double = 0.0,
        val slices: List<CategorySlice> = emptyList(),
        /** False until the first database emission — avoids an empty-state flash. */
        val loaded: Boolean = false,
    )

    private val period = MutableStateFlow(Period.WEEK)

    @OptIn(ExperimentalCoroutinesApi::class)
    val state: StateFlow<UiState> = period
        .flatMapLatest { selected ->
            val (from, to) = periodRange(selected, LocalDate.now(clock))
            combine(
                expenseDao.getByDateRange(from, to),
                categoryDao.getAll(),
            ) { expenses, categories ->
                val namesById = categories.associate { it.id to it.name }
                val slices = expenses
                    .groupBy { it.categoryId }
                    .map { (categoryId, group) ->
                        CategorySlice(
                            name = categoryId?.let { namesById[it] } ?: "Uncategorized",
                            amount = group.sumOf { it.amount },
                        )
                    }
                    .sortedByDescending { it.amount }
                UiState(
                    period = selected,
                    total = expenses.sumOf { it.amount },
                    slices = slices,
                    loaded = true,
                )
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState())

    fun onPeriodChange(newPeriod: Period) {
        period.value = newPeriod
    }

    companion object {
        /**
         * Inclusive UTC-midnight millis range for the [period] containing
         * [today]: week = Monday–Sunday, month = calendar month, year =
         * calendar year. Expense dates are stored as exact UTC midnights,
         * so an inclusive range between two UTC midnights catches every
         * expense on every day of the period.
         */
        fun periodRange(period: Period, today: LocalDate): Pair<Long, Long> {
            val (start, end) = when (period) {
                Period.WEEK -> {
                    val monday = today.with(DayOfWeek.MONDAY)
                    monday to monday.plusDays(6)
                }
                Period.MONTH ->
                    today.withDayOfMonth(1) to today.withDayOfMonth(today.lengthOfMonth())
                Period.YEAR ->
                    today.withDayOfYear(1) to today.withDayOfYear(today.lengthOfYear())
            }
            return start.toUtcMidnightMillis() to end.toUtcMidnightMillis()
        }

        private fun LocalDate.toUtcMidnightMillis(): Long =
            atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

        /** Factory wiring DAOs from the application's database singleton. */
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY]
                    as ExpenseSnapApplication
                DashboardViewModel(
                    expenseDao = app.database.expenseDao(),
                    categoryDao = app.database.categoryDao(),
                )
            }
        }
    }
}
