package com.expensesnap.app.viewmodel

import com.expensesnap.app.FakeCategoryDao
import com.expensesnap.app.FakeExpenseDao
import com.expensesnap.app.data.CategoryEntity
import com.expensesnap.app.data.ExpenseEntity
import com.expensesnap.app.data.ExpenseSource
import com.expensesnap.app.viewmodel.DashboardViewModel.Period
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class DashboardViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private lateinit var expenseDao: FakeExpenseDao
    private lateinit var categoryDao: FakeCategoryDao
    private lateinit var viewModel: DashboardViewModel

    // Wednesday 2026-07-08: week = Mon 07-06 .. Sun 07-12.
    private val today = LocalDate.of(2026, 7, 8)
    private val clock = Clock.fixed(
        today.atStartOfDay(ZoneOffset.UTC).toInstant(),
        ZoneOffset.UTC,
    )

    private val groceries = CategoryEntity(id = "cat-groceries", name = "Groceries")
    private val travel = CategoryEntity(id = "cat-travel", name = "Travel")

    private fun utc(year: Int, month: Int, day: Int): Long =
        LocalDate.of(year, month, day).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

    private fun expense(dateMillis: Long, amount: Double, categoryId: String?) = ExpenseEntity(
        vendor = "Vendor",
        date = dateMillis,
        amount = amount,
        categoryId = categoryId,
        paymentMethod = null,
        source = ExpenseSource.MANUAL,
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        expenseDao = FakeExpenseDao()
        categoryDao = FakeCategoryDao(expenseDao)
        runBlocking {
            categoryDao.insertAll(listOf(groceries, travel))
            // In current week (Mon 07-06 .. Sun 07-12):
            expenseDao.insert(expense(utc(2026, 7, 6), 30.00, groceries.id))
            expenseDao.insert(expense(utc(2026, 7, 12), 12.50, null))
            // In current month only:
            expenseDao.insert(expense(utc(2026, 7, 1), 40.00, groceries.id))
            // In current year only:
            expenseDao.insert(expense(utc(2026, 1, 15), 100.00, travel.id))
            // Previous year — never included:
            expenseDao.insert(expense(utc(2025, 12, 31), 999.00, travel.id))
        }
        viewModel = DashboardViewModel(expenseDao, categoryDao, clock)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun kotlinx.coroutines.test.TestScope.collectedState(): DashboardViewModel.UiState {
        backgroundScope.launch { viewModel.state.collect {} }
        dispatcher.scheduler.advanceUntilIdle()
        return viewModel.state.value
    }

    @Test
    fun defaultPeriod_isCurrentWeek_withPerCategorySlices() = runTest(dispatcher) {
        val state = collectedState()

        assertEquals(Period.WEEK, state.period)
        assertTrue(state.loaded)
        assertEquals(42.50, state.total, 0.001)
        assertEquals(
            listOf("Groceries" to 30.00, "Uncategorized" to 12.50),
            state.slices.map { it.name to it.amount },
        )
    }

    @Test
    fun switchingToMonth_recalculatesTotalAndSlices() = runTest(dispatcher) {
        collectedState()
        viewModel.onPeriodChange(Period.MONTH)
        dispatcher.scheduler.advanceUntilIdle()

        val state = viewModel.state.value
        assertEquals(Period.MONTH, state.period)
        assertEquals(82.50, state.total, 0.001)
        assertEquals(
            listOf("Groceries" to 70.00, "Uncategorized" to 12.50),
            state.slices.map { it.name to it.amount },
        )
    }

    @Test
    fun switchingToYear_includesWholeCalendarYear_sortedByAmountDesc() = runTest(dispatcher) {
        collectedState()
        viewModel.onPeriodChange(Period.YEAR)
        dispatcher.scheduler.advanceUntilIdle()

        val state = viewModel.state.value
        assertEquals(182.50, state.total, 0.001)
        assertEquals(
            listOf("Travel" to 100.00, "Groceries" to 70.00, "Uncategorized" to 12.50),
            state.slices.map { it.name to it.amount },
        )
    }

    @Test
    fun periodWithNoExpenses_isLoadedAndEmpty() = runTest(dispatcher) {
        runBlocking { expenseDao.current.forEach { expenseDao.delete(it) } }

        val state = collectedState()
        assertTrue(state.loaded)
        assertTrue(state.slices.isEmpty())
        assertEquals(0.0, state.total, 0.001)
    }

    @Test
    fun stateIsNotLoaded_beforeFirstEmission() {
        assertFalse(viewModel.state.value.loaded)
    }

    // --- periodRange (pure date-range utility) ---

    @Test
    fun periodRange_week_isMondayThroughSunday() {
        val expected = utc(2026, 7, 6) to utc(2026, 7, 12)
        // Same week whether today is the Monday, a midweek day, or the Sunday.
        assertEquals(expected, DashboardViewModel.periodRange(Period.WEEK, LocalDate.of(2026, 7, 6)))
        assertEquals(expected, DashboardViewModel.periodRange(Period.WEEK, LocalDate.of(2026, 7, 8)))
        assertEquals(expected, DashboardViewModel.periodRange(Period.WEEK, LocalDate.of(2026, 7, 12)))
    }

    @Test
    fun periodRange_month_coversFirstThroughLastDay() {
        assertEquals(
            utc(2026, 2, 1) to utc(2026, 2, 28),
            DashboardViewModel.periodRange(Period.MONTH, LocalDate.of(2026, 2, 15)),
        )
        assertEquals(
            utc(2028, 2, 1) to utc(2028, 2, 29), // leap year
            DashboardViewModel.periodRange(Period.MONTH, LocalDate.of(2028, 2, 15)),
        )
    }

    @Test
    fun periodRange_year_coversWholeCalendarYear() {
        assertEquals(
            utc(2026, 1, 1) to utc(2026, 12, 31),
            DashboardViewModel.periodRange(Period.YEAR, LocalDate.of(2026, 7, 8)),
        )
    }
}
