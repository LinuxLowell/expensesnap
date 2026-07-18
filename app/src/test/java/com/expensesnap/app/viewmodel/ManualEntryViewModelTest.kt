package com.expensesnap.app.viewmodel

import com.expensesnap.app.FakeCategoryDao
import com.expensesnap.app.FakeExpenseDao
import com.expensesnap.app.data.ExpenseSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.StandardTestDispatcher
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

class ManualEntryViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private lateinit var expenseDao: FakeExpenseDao
    private lateinit var viewModel: ManualEntryViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        expenseDao = FakeExpenseDao()
        viewModel = ManualEntryViewModel(expenseDao, FakeCategoryDao())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun save_withValidFields_insertsManualExpense() = runTest(dispatcher) {
        viewModel.onVendorChange("  Corner Cafe ")
        viewModel.onDateChange(1_780_000_000_000L)
        viewModel.onAmountChange("12.50")
        viewModel.onPaymentMethodChange("")

        var saved = false
        viewModel.save { saved = true }
        dispatcher.scheduler.advanceUntilIdle()

        assertTrue(saved)
        val expense = expenseDao.current.single()
        assertEquals("Corner Cafe", expense.vendor)
        assertEquals(1_780_000_000_000L, expense.date)
        assertEquals(12.50, expense.amount, 0.0001)
        assertEquals(ExpenseSource.MANUAL, expense.source)
        assertNull(expense.paymentMethod)
    }

    @Test
    fun save_withMissingRequiredFields_flagsErrorsAndDoesNotInsert() = runTest(dispatcher) {
        viewModel.onVendorChange("   ")
        viewModel.onAmountChange("not-a-number")
        // date left unset

        var saved = false
        viewModel.save { saved = true }
        dispatcher.scheduler.advanceUntilIdle()

        assertFalse(saved)
        assertTrue(expenseDao.current.isEmpty())
        assertTrue(viewModel.form.vendorError)
        assertTrue(viewModel.form.dateError)
        assertTrue(viewModel.form.amountError)
    }

    @Test
    fun save_withZeroAmount_rejectsAmount() = runTest(dispatcher) {
        viewModel.onVendorChange("Vendor")
        viewModel.onDateChange(1L)
        viewModel.onAmountChange("0")

        viewModel.save {}
        dispatcher.scheduler.advanceUntilIdle()

        assertTrue(expenseDao.current.isEmpty())
        assertTrue(viewModel.form.amountError)
        assertFalse(viewModel.form.vendorError)
        assertFalse(viewModel.form.dateError)
    }
}
