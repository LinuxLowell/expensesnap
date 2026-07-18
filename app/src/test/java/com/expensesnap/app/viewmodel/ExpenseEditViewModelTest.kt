package com.expensesnap.app.viewmodel

import com.expensesnap.app.FakeCategoryDao
import com.expensesnap.app.FakeCategoryKeywordDao
import com.expensesnap.app.FakeExpenseDao
import com.expensesnap.app.data.CategoryEntity
import com.expensesnap.app.data.ExpenseDao
import com.expensesnap.app.data.ExpenseEntity
import com.expensesnap.app.data.ExpenseSource
import com.expensesnap.app.logic.CategoryClassifier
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ExpenseEditViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private val expenseDao = FakeExpenseDao()
    private val categoryDao = FakeCategoryDao()
    private val keywordDao = FakeCategoryKeywordDao()

    private val saved = ExpenseEntity(
        id = "exp-1",
        vendor = "Corner Market",
        date = 1_783_641_600_000L, // 2026-07-10T00:00Z
        amount = 12.67,
        categoryId = "cat-groceries",
        paymentMethod = "Visa",
        source = ExpenseSource.PHOTO,
        createdAt = 1_700_000_000_000L,
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        runBlocking {
            categoryDao.insert(CategoryEntity(id = "cat-groceries", name = "Groceries"))
            categoryDao.insert(CategoryEntity(id = "cat-dining", name = "Dining"))
            expenseDao.insert(saved)
        }
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun viewModel(withClassifier: Boolean = false) = ExpenseEditViewModel(
        expenseDao,
        categoryDao,
        classifier = if (withClassifier) CategoryClassifier(categoryDao, keywordDao) else null,
    )

    @Test
    fun load_prefillsFormFromSavedExpense() = runTest(testDispatcher.scheduler) {
        val vm = viewModel()

        vm.load("exp-1")
        advanceUntilIdle()

        assertTrue(vm.form.loaded)
        assertEquals("Corner Market", vm.form.vendor)
        assertEquals(1_783_641_600_000L, vm.form.dateMillis)
        assertEquals("12.67", vm.form.amountText)
        assertEquals("cat-groceries", vm.form.categoryId)
        assertEquals("Visa", vm.form.paymentMethod)
    }

    @Test
    fun load_runsOnce_andDoesNotClobberEdits() = runTest(testDispatcher.scheduler) {
        val vm = viewModel()
        vm.load("exp-1")
        advanceUntilIdle()

        vm.onVendorChange("Corner Bakery")
        vm.load("exp-1") // recomposition must not reset the user's edit
        advanceUntilIdle()

        assertEquals("Corner Bakery", vm.form.vendor)
    }

    @Test
    fun load_unknownId_flagsNotFound() = runTest(testDispatcher.scheduler) {
        val vm = viewModel()

        vm.load("no-such-id")
        advanceUntilIdle()

        assertTrue(vm.form.notFound)
        assertFalse(vm.form.loaded)
    }

    @Test
    fun save_updatesRowInPlace_preservingIdSourceAndCreatedAt() =
        runTest(testDispatcher.scheduler) {
            val vm = viewModel()
            vm.load("exp-1")
            advanceUntilIdle()
            vm.onVendorChange("Corner Bakery")
            vm.onAmountChange("15.00")

            var savedCallback = false
            vm.save { savedCallback = true }
            advanceUntilIdle()

            assertTrue(savedCallback)
            val expense = expenseDao.current.single() // UPDATE, not a second row
            assertEquals("exp-1", expense.id)
            assertEquals("Corner Bakery", expense.vendor)
            assertEquals(15.00, expense.amount, 0.001)
            assertEquals(1_783_641_600_000L, expense.date)
            assertEquals(ExpenseSource.PHOTO, expense.source)
            // Editing must not reset the 30-day retention clock (FR-11).
            assertEquals(1_700_000_000_000L, expense.createdAt)
        }

    @Test
    fun save_withInvalidFields_flagsErrors_andLeavesRowUntouched() =
        runTest(testDispatcher.scheduler) {
            val vm = viewModel()
            vm.load("exp-1")
            advanceUntilIdle()
            vm.onVendorChange("")
            vm.onAmountChange("not a number")

            var savedCallback = false
            vm.save { savedCallback = true }
            advanceUntilIdle()

            assertFalse(savedCallback)
            assertTrue(vm.form.vendorError)
            assertTrue(vm.form.amountError)
            assertFalse(vm.form.dateError)
            assertEquals(saved, expenseDao.current.single())
        }

    @Test
    fun save_whenUpdateFails_flagsFailure() = runTest(testDispatcher.scheduler) {
        val failingDao = object : ExpenseDao by expenseDao {
            override suspend fun update(expense: ExpenseEntity) = error("disk full")
        }
        val vm = ExpenseEditViewModel(failingDao, categoryDao)
        vm.load("exp-1")
        advanceUntilIdle()

        var savedCallback = false
        vm.save { savedCallback = true }
        advanceUntilIdle()

        assertFalse(savedCallback)
        assertTrue(vm.form.saveFailed)
        assertFalse(vm.form.saving)
    }

    @Test
    fun save_withChangedCategory_teachesTheClassifier() = runTest(testDispatcher.scheduler) {
        val vm = viewModel(withClassifier = true)
        vm.load("exp-1")
        advanceUntilIdle()

        vm.onCategoryChange("cat-dining") // reclassified by the user
        var savedCallback = false
        vm.save { savedCallback = true }
        advanceUntilIdle()

        assertTrue(savedCallback)
        assertEquals("cat-dining", expenseDao.current.single().categoryId)
        val learned = keywordDao.current.single()
        assertEquals("cat-dining", learned.categoryId)
        assertEquals("corner market", learned.keyword)
    }

    @Test
    fun save_withUnchangedCategory_teachesNothing() = runTest(testDispatcher.scheduler) {
        val vm = viewModel(withClassifier = true)
        vm.load("exp-1")
        advanceUntilIdle()
        vm.onAmountChange("20.00")

        vm.save {}
        advanceUntilIdle()

        assertTrue(keywordDao.current.isEmpty())
    }

    @Test
    fun save_changedToUncategorized_teachesNothing() = runTest(testDispatcher.scheduler) {
        val vm = viewModel(withClassifier = true)
        vm.load("exp-1")
        advanceUntilIdle()

        vm.onCategoryChange(null)
        vm.save {}
        advanceUntilIdle()

        assertTrue(keywordDao.current.isEmpty())
        assertEquals(null, expenseDao.current.single().categoryId)
    }
}
