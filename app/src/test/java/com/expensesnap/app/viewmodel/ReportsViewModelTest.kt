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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class ReportsViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private lateinit var expenseDao: FakeExpenseDao
    private lateinit var categoryDao: FakeCategoryDao
    private lateinit var viewModel: ReportsViewModel

    private val today = LocalDate.of(2026, 7, 8)
    private val clock = Clock.fixed(
        today.atStartOfDay(ZoneOffset.UTC).toInstant(),
        ZoneOffset.UTC,
    )

    private val groceries = CategoryEntity(id = "cat-groceries", name = "Groceries")
    private val dining = CategoryEntity(id = "cat-dining", name = "Dining")
    private val travel = CategoryEntity(id = "cat-travel", name = "Travel")

    private fun utc(year: Int, month: Int, day: Int): Long =
        LocalDate.of(year, month, day).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

    private fun expense(dateMillis: Long, amount: Double, categoryId: String?, vendor: String) =
        ExpenseEntity(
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
            categoryDao.insertAll(listOf(groceries, dining, travel))
            // Current month (July 2026). "Fresh Foods Market" spans two
            // categories — the vendor breakdown must merge them while the
            // category breakdown keeps them apart.
            expenseDao.insert(expense(utc(2026, 7, 6), 30.00, groceries.id, "Fresh Foods Market"))
            expenseDao.insert(expense(utc(2026, 7, 2), 40.00, groceries.id, "Fresh Foods Market"))
            expenseDao.insert(expense(utc(2026, 7, 3), 5.00, dining.id, "Fresh Foods Market"))
            expenseDao.insert(expense(utc(2026, 7, 12), 12.50, null, "Corner Cafe"))
            // Current year only:
            expenseDao.insert(expense(utc(2026, 1, 15), 100.00, travel.id, "Skyline Airways"))
            // Previous year — never included:
            expenseDao.insert(expense(utc(2025, 12, 31), 999.00, travel.id, "Old Vendor"))
        }
        viewModel = ReportsViewModel(expenseDao, categoryDao, clock)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun kotlinx.coroutines.test.TestScope.collectedState(): ReportsViewModel.UiState {
        backgroundScope.launch { viewModel.state.collect {} }
        dispatcher.scheduler.advanceUntilIdle()
        return viewModel.state.value
    }

    @Test
    fun defaultPeriod_isMonth_withIndependentCategoryAndVendorBreakdowns() = runTest(dispatcher) {
        val state = collectedState()

        assertEquals(Period.MONTH, state.period)
        assertTrue(state.loaded)
        assertEquals(87.50, state.total, 0.001)
        assertEquals(
            listOf("Groceries" to 70.00, "Uncategorized" to 12.50, "Dining" to 5.00),
            state.byCategory.map { it.name to it.amount },
        )
        assertEquals(
            listOf("Fresh Foods Market" to 75.00, "Corner Cafe" to 12.50),
            state.byVendor.map { it.name to it.amount },
        )
    }

    @Test
    fun switchingToYear_recalculatesBothBreakdowns() = runTest(dispatcher) {
        collectedState()
        viewModel.onPeriodChange(Period.YEAR)
        dispatcher.scheduler.advanceUntilIdle()

        val state = viewModel.state.value
        assertEquals(Period.YEAR, state.period)
        assertEquals(187.50, state.total, 0.001)
        assertEquals(
            listOf("Travel" to 100.00, "Groceries" to 70.00, "Uncategorized" to 12.50, "Dining" to 5.00),
            state.byCategory.map { it.name to it.amount },
        )
        assertEquals(
            listOf(
                "Skyline Airways" to 100.00,
                "Fresh Foods Market" to 75.00,
                "Corner Cafe" to 12.50,
            ),
            state.byVendor.map { it.name to it.amount },
        )
    }

    @Test
    fun periodWithNoExpenses_isLoadedAndEmpty() = runTest(dispatcher) {
        runBlocking { expenseDao.current.forEach { expenseDao.delete(it) } }

        val state = collectedState()
        assertTrue(state.loaded)
        assertTrue(state.byCategory.isEmpty())
        assertTrue(state.byVendor.isEmpty())
        assertEquals(0.0, state.total, 0.001)
    }
}
