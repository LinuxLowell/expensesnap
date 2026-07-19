package com.expensesnap.app.viewmodel

import com.expensesnap.app.FakeCategoryDao
import com.expensesnap.app.FakeExpenseDao
import com.expensesnap.app.FakeSettingsRepository
import com.expensesnap.app.data.AppSettings
import com.expensesnap.app.data.CategoryEntity
import com.expensesnap.app.data.Currency
import com.expensesnap.app.data.ExpenseEntity
import com.expensesnap.app.data.ExpenseSource
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

/**
 * Multi-currency dashboard aggregation (FR-20/FR-21): totals and slices are
 * always in the primary currency; unconvertible foreign expenses are
 * excluded and counted; feature off keeps v1 aggregation byte-for-byte.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class DashboardViewModelCurrencyTest {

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

    private fun utc(year: Int, month: Int, day: Int): Long =
        LocalDate.of(year, month, day).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        expenseDao = FakeExpenseDao()
        categoryDao = FakeCategoryDao(expenseDao)
        runBlocking {
            categoryDao.insert(groceries)
            // Plain USD expense in the current week.
            expenseDao.insert(
                ExpenseEntity(
                    vendor = "US Vendor", date = utc(2026, 7, 6), amount = 30.00,
                    categoryId = groceries.id, paymentMethod = null,
                    source = ExpenseSource.MANUAL,
                )
            )
            // EUR expense WITH a stored conversion to USD (20 EUR -> 22 USD).
            expenseDao.insert(
                ExpenseEntity(
                    vendor = "EU Vendor", date = utc(2026, 7, 7), amount = 20.00,
                    categoryId = groceries.id, paymentMethod = null,
                    source = ExpenseSource.MANUAL,
                    currency = "EUR", convertedAmount = 22.00, convertedTo = "USD",
                    conversionRate = 1.10, rateDate = utc(2026, 7, 7),
                )
            )
            // COP expense WITHOUT a conversion (rate fetch failed / disabled).
            expenseDao.insert(
                ExpenseEntity(
                    vendor = "CO Vendor", date = utc(2026, 7, 8), amount = 45_000.00,
                    categoryId = null, paymentMethod = null,
                    source = ExpenseSource.MANUAL,
                    currency = "COP",
                )
            )
        }
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun TestScope.collectedState(vm: DashboardViewModel): DashboardViewModel.UiState {
        backgroundScope.launch { vm.state.collect {} }
        dispatcher.scheduler.advanceUntilIdle()
        return vm.state.value
    }

    @Test
    fun featureOn_totalsInPrimary_convertedCounted_unconvertedExcludedAndCounted() =
        runTest(dispatcher) {
            val vm = DashboardViewModel(
                expenseDao, categoryDao, clock,
                FakeSettingsRepository(AppSettings(multiCurrencyEnabled = true)),
            )
            val state = collectedState(vm)

            // 30 USD at face value + 22 USD converted; COP excluded.
            assertEquals(52.00, state.total, 0.001)
            assertEquals(Currency.USD, state.primaryCurrency)
            assertEquals(1, state.unconvertedCount)
            assertEquals(
                listOf("Groceries" to 52.00),
                state.slices.map { it.name to it.amount },
            )
        }

    @Test
    fun featureOn_primaryEur_onlyExpressibleAmountsCount() = runTest(dispatcher) {
        // With EUR as primary: the EUR expense counts at face value (20);
        // the USD and COP records have no conversion TO EUR -> excluded.
        val vm = DashboardViewModel(
            expenseDao, categoryDao, clock,
            FakeSettingsRepository(
                AppSettings(multiCurrencyEnabled = true, primaryCurrency = Currency.EUR),
            ),
        )
        val state = collectedState(vm)

        assertEquals(20.00, state.total, 0.001)
        assertEquals(Currency.EUR, state.primaryCurrency)
        assertEquals(2, state.unconvertedCount)
    }

    /**
     * Feature off = v1 semantics: every stored amount summed at face value,
     * no currency awareness, no exclusions. (All records are USD in real
     * feature-off data; this also pins that the flag alone flips behavior.)
     */
    @Test
    fun featureOff_sumsRawAmounts_reportsNoUnconverted() = runTest(dispatcher) {
        val vm = DashboardViewModel(
            expenseDao, categoryDao, clock,
            FakeSettingsRepository(AppSettings(multiCurrencyEnabled = false)),
        )
        val state = collectedState(vm)

        assertEquals(30.00 + 20.00 + 45_000.00, state.total, 0.001)
        assertEquals(0, state.unconvertedCount)
    }

    @Test
    fun noSettingsRepository_behavesAsFeatureOff() = runTest(dispatcher) {
        val vm = DashboardViewModel(expenseDao, categoryDao, clock)
        val state = collectedState(vm)

        assertEquals(45_050.00, state.total, 0.001)
        assertEquals(0, state.unconvertedCount)
    }
}
