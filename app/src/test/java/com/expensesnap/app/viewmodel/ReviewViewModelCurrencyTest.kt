package com.expensesnap.app.viewmodel

import com.expensesnap.app.FakeCategoryDao
import com.expensesnap.app.FakeExchangeRateApi
import com.expensesnap.app.FakeExchangeRateDao
import com.expensesnap.app.FakeExpenseDao
import com.expensesnap.app.FakeSettingsRepository
import com.expensesnap.app.currency.CurrencyConverter
import com.expensesnap.app.data.AppSettings
import com.expensesnap.app.data.Currency
import com.expensesnap.app.ocr.ExtractedFields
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Multi-currency behavior of the review screen (FR-20/FR-21): the
 * detection-failure prompt, the feature-off guarantee (no currency UI, no
 * network), the toggle-off messaging, and the stored conversion snapshot.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ReviewViewModelCurrencyTest {

    private val testDispatcher = StandardTestDispatcher()
    private val expenseDao = FakeExpenseDao()
    private val categoryDao = FakeCategoryDao()
    private val rateDao = FakeExchangeRateDao()

    // Friday 2026-07-10, matching the extracted receipt date below.
    private val receiptDate = LocalDate.of(2026, 7, 10)
    private val receiptDateMillis =
        receiptDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

    private val extractedEur = ExtractedFields(
        vendor = "CAFÉ MADRID",
        dateMillis = receiptDateMillis,
        amount = 20.00,
        currency = Currency.EUR,
    )

    /** A receipt whose "$" could be USD or COP: detection returned null. */
    private val extractedAmbiguous = ExtractedFields(
        vendor = "CORNER MARKET",
        dateMillis = receiptDateMillis,
        amount = 12.67,
        currency = null,
    )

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
    ): ReviewViewModel {
        val settingsRepository = FakeSettingsRepository(settings)
        return ReviewViewModel(
            expenseDao = expenseDao,
            categoryDao = categoryDao,
            settingsRepository = settingsRepository,
            converter = CurrencyConverter(rateDao, api) { settingsRepository.settings.value },
        )
    }

    // ---- FR-20: detection failure -> user prompt, save blocked ----

    @Test
    fun ambiguousCurrency_flagsPrompt_andBlocksSaveUntilUserSelects() =
        runTest(testDispatcher.scheduler) {
            val vm = viewModel(AppSettings(multiCurrencyEnabled = true))
            vm.prefill(extractedAmbiguous)

            assertTrue("review must prompt for the currency", vm.form.currencyUnidentified)
            assertNull(vm.form.currency)

            var saved = false
            vm.save(imagePath = null) { saved = true }
            advanceUntilIdle()

            assertFalse("save must be blocked without a currency", saved)
            assertTrue(vm.form.currencyError)
            assertTrue(expenseDao.current.isEmpty())

            // The user selects from the supported list; the save unblocks.
            vm.onCurrencyChange(Currency.USD)
            vm.save(imagePath = null) { saved = true }
            advanceUntilIdle()

            assertTrue(saved)
            assertEquals(Currency.USD.code, expenseDao.current.single().currency)
        }

    @Test
    fun detectedCurrency_prefillsSelector_noPrompt() {
        val vm = viewModel(AppSettings(multiCurrencyEnabled = true))
        vm.prefill(extractedEur)

        assertEquals(Currency.EUR, vm.form.currency)
        assertFalse(vm.form.currencyUnidentified)
    }

    // ---- FR-20: feature off -> no currency UI, no network, v1 record ----

    @Test
    fun featureOff_ignoresDetectedCurrency_savesUsd_andNeverTouchesNetwork() =
        runTest(testDispatcher.scheduler) {
            val api = FakeExchangeRateApi(rates = mapOf(receiptDate to 1.10))
            // Even with online conversion somehow on, the feature being off
            // must mean no currency behavior at all.
            val vm = viewModel(
                AppSettings(multiCurrencyEnabled = false, onlineConversionEnabled = true),
                api,
            )
            vm.prefill(extractedEur) // detection said EUR; feature off ignores it

            assertFalse("no currency UI when the feature is off", vm.currencyEnabled)
            assertNull(vm.form.currency)
            assertFalse(vm.form.currencyUnidentified)
            assertNull(vm.conversionUnavailableNotice)

            var notice: String? = "sentinel"
            vm.save(imagePath = null) { notice = it }
            advanceUntilIdle()

            val expense = expenseDao.current.single()
            assertEquals(Currency.USD.code, expense.currency)
            assertNull(expense.convertedAmount)
            assertNull(expense.convertedTo)
            assertNull(expense.conversionRate)
            assertNull(expense.rateDate)
            assertNull("no conversion notice when the feature is off", notice)
            assertEquals("no network with the feature off", 0, api.callCount)
        }

    // ---- FR-21: online toggle off -> unavailable messaging, original kept ----

    @Test
    fun apiToggleOff_savesOriginalOnly_andSaysRatesCannotBeFetched() =
        runTest(testDispatcher.scheduler) {
            val api = FakeExchangeRateApi(rates = mapOf(receiptDate to 1.10))
            val vm = viewModel(
                AppSettings(multiCurrencyEnabled = true, onlineConversionEnabled = false),
                api,
            )
            vm.prefill(extractedEur)

            // The form already warns before saving.
            assertNotNull(vm.conversionUnavailableNotice)
            assertTrue(
                vm.conversionUnavailableNotice!!.contains("online currency conversion"),
            )

            var notice: String? = null
            vm.save(imagePath = null) { notice = it }
            advanceUntilIdle()

            val expense = expenseDao.current.single()
            assertEquals(Currency.EUR.code, expense.currency)
            assertEquals(20.00, expense.amount, 1e-9)
            assertNull("no conversion may be stored", expense.convertedAmount)
            assertNotNull("the user must be told rates cannot be fetched", notice)
            assertTrue(notice!!.contains("can't be fetched"))
            assertEquals("toggle off means zero network calls", 0, api.callCount)
        }

    // ---- FR-21: successful conversion stores the auditable snapshot ----

    @Test
    fun foreignCurrency_withOnlineConversion_storesOriginalAndConversion() =
        runTest(testDispatcher.scheduler) {
            val api = FakeExchangeRateApi(rates = mapOf(receiptDate to 1.10))
            val vm = viewModel(
                AppSettings(multiCurrencyEnabled = true, onlineConversionEnabled = true),
                api,
            )
            vm.prefill(extractedEur)

            var notice: String? = "sentinel"
            vm.save(imagePath = null) { notice = it }
            advanceUntilIdle()

            val expense = expenseDao.current.single()
            // Original values preserved verbatim...
            assertEquals(Currency.EUR.code, expense.currency)
            assertEquals(20.00, expense.amount, 1e-9)
            // ...plus the reproducible conversion snapshot.
            assertEquals(22.00, expense.convertedAmount!!, 1e-9)
            assertEquals(Currency.USD.code, expense.convertedTo)
            assertEquals(1.10, expense.conversionRate!!, 1e-9)
            assertEquals(receiptDateMillis, expense.rateDate)
            assertFalse(expense.usedFallbackRateDate)
            assertNull("exact-date conversion needs no notice", notice)
        }

    @Test
    fun sameCurrencyAsPrimary_storesNoConversion_andNoNetwork() =
        runTest(testDispatcher.scheduler) {
            val api = FakeExchangeRateApi(rates = mapOf(receiptDate to 1.10))
            val vm = viewModel(
                AppSettings(
                    multiCurrencyEnabled = true,
                    primaryCurrency = Currency.EUR,
                    onlineConversionEnabled = true,
                ),
                api,
            )
            vm.prefill(extractedEur)

            vm.save(imagePath = null) { }
            advanceUntilIdle()

            val expense = expenseDao.current.single()
            assertEquals(Currency.EUR.code, expense.currency)
            assertNull(expense.convertedAmount)
            assertEquals(0, api.callCount)
        }
}
