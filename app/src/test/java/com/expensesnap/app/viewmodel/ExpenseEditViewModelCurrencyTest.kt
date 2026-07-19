package com.expensesnap.app.viewmodel

import com.expensesnap.app.FakeCategoryDao
import com.expensesnap.app.FakeExchangeRateApi
import com.expensesnap.app.FakeExchangeRateDao
import com.expensesnap.app.FakeExpenseDao
import com.expensesnap.app.FakeSettingsRepository
import com.expensesnap.app.currency.CurrencyConverter
import com.expensesnap.app.data.AppSettings
import com.expensesnap.app.data.Currency
import com.expensesnap.app.data.ExpenseEntity
import com.expensesnap.app.data.ExpenseSource
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * FR-21 recovery paths on the edit screen: an unconverted foreign expense
 * gets converted by a manual rate or by the retried online lookup on save,
 * and the original amount/currency are never overwritten.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ExpenseEditViewModelCurrencyTest {

    private val testDispatcher = StandardTestDispatcher()
    private val expenseDao = FakeExpenseDao()
    private val categoryDao = FakeCategoryDao()
    private val rateDao = FakeExchangeRateDao()

    private val date = LocalDate.of(2026, 7, 10)
    private val dateMillis = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

    /** A EUR expense saved earlier without a conversion (lookup had failed). */
    private val unconverted = ExpenseEntity(
        id = "exp-1",
        vendor = "CAFÉ MADRID",
        date = dateMillis,
        amount = 20.00,
        categoryId = null,
        paymentMethod = null,
        source = ExpenseSource.PHOTO,
        currency = "EUR",
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        runBlocking { expenseDao.insert(unconverted) }
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun viewModel(
        settings: AppSettings,
        api: FakeExchangeRateApi = FakeExchangeRateApi(),
    ): ExpenseEditViewModel {
        val settingsRepository = FakeSettingsRepository(settings)
        return ExpenseEditViewModel(
            expenseDao = expenseDao,
            categoryDao = categoryDao,
            settingsRepository = settingsRepository,
            converter = CurrencyConverter(rateDao, api) { settingsRepository.settings.value },
        )
    }

    @Test
    fun unconvertedForeignExpense_flagsNeedsConversion() = runTest(testDispatcher.scheduler) {
        val vm = viewModel(AppSettings(multiCurrencyEnabled = true))
        vm.load("exp-1")
        advanceUntilIdle()

        assertTrue(vm.needsConversion)
        assertEquals(Currency.EUR, vm.form.currency)
    }

    @Test
    fun manualRate_convertsOnSave_preservingOriginal() = runTest(testDispatcher.scheduler) {
        // Online conversion off — the manual rate is the user's way through.
        val api = FakeExchangeRateApi()
        val vm = viewModel(AppSettings(multiCurrencyEnabled = true), api)
        vm.load("exp-1")
        advanceUntilIdle()

        vm.onManualRateChange("1.12")
        var saved = false
        vm.save { saved = true }
        advanceUntilIdle()

        assertTrue(saved)
        val expense = expenseDao.current.single()
        assertEquals("EUR", expense.currency)
        assertEquals(20.00, expense.amount, 1e-9) // original untouched
        assertEquals(22.40, expense.convertedAmount!!, 1e-9)
        assertEquals(1.12, expense.conversionRate!!, 1e-9)
        assertEquals("USD", expense.convertedTo)
        assertEquals(dateMillis, expense.rateDate)
        assertEquals("manual rate must not query the network", 0, api.callCount)
    }

    @Test
    fun invalidManualRate_blocksSave() = runTest(testDispatcher.scheduler) {
        val vm = viewModel(AppSettings(multiCurrencyEnabled = true))
        vm.load("exp-1")
        advanceUntilIdle()

        vm.onManualRateChange("zero")
        var saved = false
        vm.save { saved = true }
        advanceUntilIdle()

        assertTrue(vm.form.manualRateError)
        assertEquals(false, saved)
        assertNull(expenseDao.current.single().convertedAmount)
    }

    @Test
    fun saveWithOnlineConversionOn_retriesLookup_andConverts() =
        runTest(testDispatcher.scheduler) {
            val api = FakeExchangeRateApi(rates = mapOf(date to 1.10))
            val vm = viewModel(
                AppSettings(multiCurrencyEnabled = true, onlineConversionEnabled = true),
                api,
            )
            vm.load("exp-1")
            advanceUntilIdle()

            var notice: String? = "sentinel"
            vm.save { notice = it }
            advanceUntilIdle()

            val expense = expenseDao.current.single()
            assertEquals(22.00, expense.convertedAmount!!, 1e-9)
            assertEquals(1.10, expense.conversionRate!!, 1e-9)
            assertNull(notice)
            assertEquals(1, api.callCount)
        }

    @Test
    fun featureOff_editLeavesCurrencyColumnsUntouched() = runTest(testDispatcher.scheduler) {
        val vm = viewModel(AppSettings(multiCurrencyEnabled = false))
        vm.load("exp-1")
        advanceUntilIdle()

        vm.onVendorChange("Renamed Vendor")
        var saved = false
        vm.save { saved = true }
        advanceUntilIdle()

        assertTrue(saved)
        val expense = expenseDao.current.single()
        assertEquals("Renamed Vendor", expense.vendor)
        // The stored EUR record keeps its currency even though the feature
        // is off — editing must never rewrite currency data invisibly.
        assertEquals("EUR", expense.currency)
    }
}
