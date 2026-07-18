package com.expensesnap.app.viewmodel

import com.expensesnap.app.FakeCategoryDao
import com.expensesnap.app.FakeCategoryKeywordDao
import com.expensesnap.app.FakeExpenseDao
import com.expensesnap.app.data.CategoryEntity
import com.expensesnap.app.data.ExpenseDao
import com.expensesnap.app.data.ExpenseEntity
import com.expensesnap.app.data.ExpenseSource
import com.expensesnap.app.logic.CategoryClassifier
import com.expensesnap.app.ocr.ExtractedFields
import kotlinx.coroutines.runBlocking
import java.io.File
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ReviewViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private val expenseDao = FakeExpenseDao()
    private val categoryDao = FakeCategoryDao()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private val extracted = ExtractedFields(
        vendor = "CORNER MARKET",
        dateMillis = 1_783_641_600_000L, // 2026-07-10T00:00Z
        amount = 12.67,
        categoryId = "cat-groceries",
        paymentMethod = "Visa",
    )

    private fun tempImage(): File =
        File.createTempFile("receipt-", ".jpg").apply { writeBytes(byteArrayOf(1, 2, 3)) }

    @Test
    fun prefill_populatesForm_andSecondCallDoesNotClobberEdits() {
        val vm = ReviewViewModel(expenseDao, categoryDao)

        vm.prefill(extracted)
        assertEquals("CORNER MARKET", vm.form.vendor)
        assertEquals("12.67", vm.form.amountText)
        assertEquals("cat-groceries", vm.form.categoryId)
        assertEquals("Visa", vm.form.paymentMethod)

        vm.onVendorChange("Corner Bakery")
        vm.prefill(extracted) // recomposition must not reset the user's edit
        assertEquals("Corner Bakery", vm.form.vendor)
    }

    @Test
    fun save_persistsCorrectedValues_withPhotoSource_andDeletesImage() = runTest(testDispatcher.scheduler) {
        val vm = ReviewViewModel(expenseDao, categoryDao)
        val image = tempImage()
        vm.prefill(extracted)
        vm.onVendorChange("Corner Bakery")
        vm.onAmountChange("15.00")

        var saved = false
        vm.save(image.absolutePath) { saved = true }
        advanceUntilIdle()

        assertTrue(saved)
        val expense = expenseDao.current.single()
        assertEquals("Corner Bakery", expense.vendor)
        assertEquals(15.00, expense.amount, 0.001)
        assertEquals(1_783_641_600_000L, expense.date)
        assertEquals(ExpenseSource.PHOTO, expense.source)
        assertFalse("image must be deleted after save (FR-12)", image.exists())
    }

    @Test
    fun save_withInvalidFields_flagsErrors_andKeepsImage() = runTest(testDispatcher.scheduler) {
        val vm = ReviewViewModel(expenseDao, categoryDao)
        val image = tempImage()
        vm.prefill(ExtractedFields(dateMillis = extracted.dateMillis)) // no vendor/amount

        var saved = false
        vm.save(image.absolutePath) { saved = true }
        advanceUntilIdle()

        assertFalse(saved)
        assertTrue(vm.form.vendorError)
        assertTrue(vm.form.amountError)
        assertFalse(vm.form.dateError)
        assertTrue(expenseDao.current.isEmpty())
        assertTrue("image must survive a rejected save", image.exists())
        image.delete()
    }

    @Test
    fun save_whenInsertFails_keepsImage_andFlagsFailure() = runTest(testDispatcher.scheduler) {
        val failingDao = object : ExpenseDao by expenseDao {
            override suspend fun insert(expense: ExpenseEntity) = error("disk full")
        }
        val vm = ReviewViewModel(failingDao, categoryDao)
        val image = tempImage()
        vm.prefill(extracted)

        var saved = false
        vm.save(image.absolutePath) { saved = true }
        advanceUntilIdle()

        assertFalse(saved)
        assertTrue(vm.form.saveFailed)
        assertFalse(vm.form.saving)
        assertTrue("image must survive a failed insert", image.exists())
        image.delete()
    }

    @Test
    fun save_withUserCorrectedCategory_teachesTheClassifier() = runTest(testDispatcher.scheduler) {
        val keywordDao = FakeCategoryKeywordDao()
        val classifier = CategoryClassifier(categoryDao, keywordDao)
        runBlocking {
            categoryDao.insert(CategoryEntity(id = "cat-groceries", name = "Groceries"))
            categoryDao.insert(CategoryEntity(id = "cat-dining", name = "Dining"))
        }
        val vm = ReviewViewModel(expenseDao, categoryDao, classifier)
        vm.prefill(extracted) // auto-assigned: cat-groceries

        vm.onCategoryChange("cat-dining") // the user disagrees
        var saved = false
        vm.save(imagePath = null) { saved = true }
        advanceUntilIdle()

        assertTrue(saved)
        val learned = keywordDao.current.single()
        assertEquals("cat-dining", learned.categoryId)
        assertEquals("corner market", learned.keyword)
        // The same vendor now classifies into the corrected category.
        assertEquals("cat-dining", classifier.classifyToCategoryId("CORNER MARKET", null))
    }

    @Test
    fun save_withUnchangedCategory_teachesNothing() = runTest(testDispatcher.scheduler) {
        val keywordDao = FakeCategoryKeywordDao()
        val classifier = CategoryClassifier(categoryDao, keywordDao)
        runBlocking {
            categoryDao.insert(CategoryEntity(id = "cat-groceries", name = "Groceries"))
        }
        val vm = ReviewViewModel(expenseDao, categoryDao, classifier)
        vm.prefill(extracted)

        var saved = false
        vm.save(imagePath = null) { saved = true }
        advanceUntilIdle()

        assertTrue(saved)
        assertTrue(keywordDao.current.isEmpty())
    }

    @Test
    fun save_correctedToUncategorized_teachesNothing() = runTest(testDispatcher.scheduler) {
        val keywordDao = FakeCategoryKeywordDao()
        val classifier = CategoryClassifier(categoryDao, keywordDao)
        val vm = ReviewViewModel(expenseDao, categoryDao, classifier)
        vm.prefill(extracted)

        vm.onCategoryChange(null)
        var saved = false
        vm.save(imagePath = null) { saved = true }
        advanceUntilIdle()

        assertTrue(saved)
        assertTrue(keywordDao.current.isEmpty())
    }

    @Test
    fun discard_deletesImageWithoutSaving() {
        val vm = ReviewViewModel(expenseDao, categoryDao)
        val image = tempImage()

        vm.discard(image.absolutePath)

        assertFalse(image.exists())
        assertTrue(expenseDao.current.isEmpty())
    }
}
