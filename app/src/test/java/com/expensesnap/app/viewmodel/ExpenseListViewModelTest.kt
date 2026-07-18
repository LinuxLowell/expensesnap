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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class ExpenseListViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private lateinit var expenseDao: FakeExpenseDao
    private lateinit var categoryDao: FakeCategoryDao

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

    private fun expense(
        id: String,
        dateMillis: Long,
        amount: Double,
        categoryId: String?,
        vendor: String = "Vendor",
    ) = ExpenseEntity(
        id = id,
        vendor = vendor,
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
            // In current week, inserted oldest-date last to prove sorting:
            expenseDao.insert(expense("wk-mon", utc(2026, 7, 6), 30.00, groceries.id))
            expenseDao.insert(expense("wk-wed", utc(2026, 7, 8), 12.50, null))
            expenseDao.insert(expense("wk-tue", utc(2026, 7, 7), 5.25, groceries.id))
            // In current month only:
            expenseDao.insert(expense("month", utc(2026, 7, 1), 40.00, groceries.id))
            // In current year only:
            expenseDao.insert(expense("year", utc(2026, 1, 15), 100.00, travel.id))
            // Previous year — never included:
            expenseDao.insert(expense("prev-year", utc(2025, 12, 31), 999.00, travel.id))
        }
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun viewModel(initialPeriod: Period = Period.WEEK) =
        ExpenseListViewModel(expenseDao, categoryDao, initialPeriod, clock)

    private fun TestScope.collectedState(
        viewModel: ExpenseListViewModel,
    ): ExpenseListViewModel.UiState {
        backgroundScope.launch { viewModel.state.collect {} }
        dispatcher.scheduler.advanceUntilIdle()
        return viewModel.state.value
    }

    @Test
    fun defaultPeriod_listsCurrentWeek_mostRecentFirst_withCategoryNames() =
        runTest(dispatcher) {
            val vm = viewModel()
            val state = collectedState(vm)

            assertEquals(Period.WEEK, state.period)
            assertTrue(state.loaded)
            assertEquals(
                listOf("wk-wed", "wk-tue", "wk-mon"),
                state.rows.map { it.expense.id },
            )
            assertEquals(
                listOf("Uncategorized", "Groceries", "Groceries"),
                state.rows.map { it.categoryName },
            )
        }

    @Test
    fun initialPeriod_fromDashboard_isApplied() = runTest(dispatcher) {
        val vm = viewModel(initialPeriod = Period.MONTH)
        val state = collectedState(vm)

        assertEquals(Period.MONTH, state.period)
        assertTrue(state.rows.any { it.expense.id == "month" })
    }

    @Test
    fun switchingToYear_includesWholeCalendarYear_neverPreviousYear() = runTest(dispatcher) {
        val vm = viewModel()
        collectedState(vm)
        vm.onPeriodChange(Period.YEAR)
        dispatcher.scheduler.advanceUntilIdle()

        val ids = vm.state.value.rows.map { it.expense.id }
        assertEquals(
            listOf("wk-wed", "wk-tue", "wk-mon", "month", "year"),
            ids,
        )
        assertTrue("prev-year" !in ids)
    }

    /**
     * Data-consistency AC: a delete made from the list must flow through to
     * the dashboard's aggregates via the shared reactive DAO — no manual
     * refresh anywhere.
     */
    @Test
    fun delete_removesRow_andDashboardRecalculatesReactively() = runTest(dispatcher) {
        val listVm = viewModel()
        val dashboardVm = DashboardViewModel(expenseDao, categoryDao, clock)
        val state = collectedState(listVm)
        assertEquals(47.75, dashboardVm.state.first { it.loaded }.total, 0.001)

        val toDelete = state.rows.first { it.expense.id == "wk-wed" }.expense
        listVm.delete(toDelete)
        dispatcher.scheduler.advanceUntilIdle()

        assertEquals(
            listOf("wk-tue", "wk-mon"),
            listVm.state.value.rows.map { it.expense.id },
        )
        // The dashboard sees the same change with no refresh call anywhere.
        assertEquals(35.25, dashboardVm.state.first { it.loaded }.total, 0.001)
    }

    @Test
    fun periodWithNoExpenses_isLoadedAndEmpty() = runTest(dispatcher) {
        runBlocking { expenseDao.current.forEach { expenseDao.delete(it) } }
        val vm = viewModel()

        val state = collectedState(vm)

        assertTrue(state.loaded)
        assertTrue(state.rows.isEmpty())
    }
}
