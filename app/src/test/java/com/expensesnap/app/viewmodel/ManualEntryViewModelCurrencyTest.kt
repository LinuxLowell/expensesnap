package com.expensesnap.app.viewmodel

import com.expensesnap.app.FakeCategoryDao
import com.expensesnap.app.FakeExchangeRateApi
import com.expensesnap.app.FakeExchangeRateDao
import com.expensesnap.app.FakeExpenseDao
import com.expensesnap.app.FakeSettingsRepository
import com.expensesnap.app.currency.CurrencyConverter
import com.expensesnap.app.data.AppSettings
import com.expensesnap.app.data.Currency
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Multi-currency behavior of manual entry (FR-20/FR-21). */
@OptIn(ExperimentalCoroutinesApi::class)
class ManualEntryViewModelCurrencyTest {

    private val testDispatcher = StandardTestDispatcher()
    private val expenseDao = FakeExpenseDao()
    private val categoryDao = FakeCategoryDao()
    private val rateDao = FakeExchangeRateDao()

    private val date = LocalDate.of(2026, 7, 14)
    private val dateMillis = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun viewModel(
        settings: AppSettings,
        api: FakeExchangeRateApi = FakeExchangeRateApi(),
    ): ManualEntryViewModel {
        val settingsRepository = FakeSettingsRepository(settings)
        return ManualEntryViewModel(
            expenseDao = expenseDao,
            categoryDao = categoryDao,
            settingsRepository = settingsRepository,
            converter = CurrencyConverter(rateDao, api) { settingsRepository.settings.value },
        )
    }

    private fun ManualEntryViewModel.fillValidForm() {
        onVendorChange("Mercado Central")
        onDateChange(dateMillis)
        onAmountChange("50000.00")
    }

    @Test
    fun featureOn_defaultsSelectorToPrimaryCurrency() {
        val vm = viewModel(
            AppSettings(multiCurrencyEnabled = true, primaryCurrency = Currency.EUR),
        )
        assertTrue(vm.currencyEnabled)
        assertEquals(Currency.EUR, vm.form.currency)
    }

    @Test
    fun featureOff_noCurrencyState_savesUsd_noNetwork() = runTest(testDispatcher.scheduler) {
        val api = FakeExchangeRateApi(rates = mapOf(date to 0.00024))
        val vm = viewModel(AppSettings(), api)

        assertFalse(vm.currencyEnabled)
        assertNull(vm.form.currency)

        vm.fillValidForm()
        var notice: String? = "sentinel"
        vm.save { notice = it }
        advanceUntilIdle()

        val expense = expenseDao.current.single()
        assertEquals(Currency.USD.code, expense.currency)
        assertNull(expense.convertedAmount)
        assertNull(notice)
        assertEquals(0, api.callCount)
    }

    @Test
    fun foreignCurrencySelected_convertsWithTransactionDateRate() =
        runTest(testDispatcher.scheduler) {
            val api = FakeExchangeRateApi(rates = mapOf(date to 0.00024))
            val vm = viewModel(
                AppSettings(multiCurrencyEnabled = true, onlineConversionEnabled = true),
                api,
            )
            vm.fillValidForm()
            vm.onCurrencyChange(Currency.COP)

            vm.save { }
            advanceUntilIdle()

            val expense = expenseDao.current.single()
            assertEquals(Currency.COP.code, expense.currency)
            assertEquals(50_000.00, expense.amount, 1e-9)
            assertEquals(12.0, expense.convertedAmount!!, 1e-9)
            assertEquals(Currency.USD.code, expense.convertedTo)
            assertEquals(0.00024, expense.conversionRate!!, 1e-12)
            assertEquals(dateMillis, expense.rateDate)
        }

    @Test
    fun apiToggleOff_savesOriginalOnly_withUnavailableNotice() =
        runTest(testDispatcher.scheduler) {
            val api = FakeExchangeRateApi(rates = mapOf(date to 0.00024))
            val vm = viewModel(AppSettings(multiCurrencyEnabled = true), api)
            vm.fillValidForm()
            vm.onCurrencyChange(Currency.COP)

            var notice: String? = null
            vm.save { notice = it }
            advanceUntilIdle()

            val expense = expenseDao.current.single()
            assertEquals(Currency.COP.code, expense.currency)
            assertNull(expense.convertedAmount)
            assertTrue(notice!!.contains("can't be fetched"))
            assertEquals(0, api.callCount)
        }
}
