package com.expensesnap.app.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.expensesnap.app.ExpenseSnapApplication
import com.expensesnap.app.data.CategoryDao
import com.expensesnap.app.data.ExpenseDao
import com.expensesnap.app.data.ExpenseEntity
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
import kotlinx.coroutines.launch

/**
 * Expense list (FR-17): every saved expense in the selected period, most
 * recent first, with its category name resolved for display. Reuses the
 * dashboard's [Period]/[DashboardViewModel.periodRange] so the list scopes to
 * exactly the same date windows, and [initialPeriod] lets the dashboard hand
 * over whichever period the user was already viewing.
 *
 * Rows come straight from the same reactive Room flows the dashboard uses,
 * so edits and deletes made here propagate to the dashboard (and vice versa)
 * without any manual refresh.
 */
class ExpenseListViewModel(
    private val expenseDao: ExpenseDao,
    categoryDao: CategoryDao,
    initialPeriod: Period = Period.WEEK,
    private val clock: Clock = Clock.systemDefaultZone(),
) : ViewModel() {

    /** One list row: the expense plus its display-ready category name. */
    data class ExpenseRow(val expense: ExpenseEntity, val categoryName: String)

    data class UiState(
        val period: Period = Period.WEEK,
        val rows: List<ExpenseRow> = emptyList(),
        /** False until the first database emission — avoids an empty-state flash. */
        val loaded: Boolean = false,
    )

    private val period = MutableStateFlow(initialPeriod)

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
                    rows = expenses
                        .sortedWith(
                            compareByDescending<ExpenseEntity> { it.date }
                                .thenByDescending { it.createdAt }
                        )
                        .map { expense ->
                            ExpenseRow(
                                expense = expense,
                                categoryName = expense.categoryId?.let { namesById[it] }
                                    ?: "Uncategorized",
                            )
                        },
                    loaded = true,
                )
            }
        }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            UiState(period = initialPeriod),
        )

    fun onPeriodChange(newPeriod: Period) {
        period.value = newPeriod
    }

    /**
     * Permanently removes [expense]. The UI must have confirmed with the user
     * first — this is the post-confirmation step, not the trigger.
     */
    fun delete(expense: ExpenseEntity) {
        viewModelScope.launch { expenseDao.delete(expense) }
    }

    companion object {
        /**
         * Factory wiring DAOs from the application's database singleton;
         * [initialPeriod] carries the dashboard's current selection over.
         */
        fun factory(initialPeriod: Period): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY]
                    as ExpenseSnapApplication
                ExpenseListViewModel(
                    expenseDao = app.database.expenseDao(),
                    categoryDao = app.database.categoryDao(),
                    initialPeriod = initialPeriod,
                )
            }
        }
    }
}
