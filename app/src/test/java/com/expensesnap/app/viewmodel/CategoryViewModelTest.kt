package com.expensesnap.app.viewmodel

import com.expensesnap.app.FakeCategoryDao
import com.expensesnap.app.FakeCategoryKeywordDao
import com.expensesnap.app.FakeExpenseDao
import com.expensesnap.app.data.CategoryEntity
import com.expensesnap.app.data.CategoryKeywordEntity
import com.expensesnap.app.data.ExpenseEntity
import com.expensesnap.app.data.ExpenseSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class CategoryViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private lateinit var expenseDao: FakeExpenseDao
    private lateinit var categoryDao: FakeCategoryDao
    private lateinit var keywordDao: FakeCategoryKeywordDao
    private lateinit var viewModel: CategoryViewModel

    private val groceries = CategoryEntity(id = "cat-groceries", name = "Groceries", isDefault = true)
    private val travel = CategoryEntity(id = "cat-travel", name = "Travel", isDefault = true)
    private val dining = CategoryEntity(id = "cat-dining", name = "Dining", isDefault = true)

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        expenseDao = FakeExpenseDao()
        categoryDao = FakeCategoryDao(expenseDao)
        keywordDao = FakeCategoryKeywordDao()
        runBlocking { categoryDao.insertAll(listOf(groceries, travel, dining)) }
        viewModel = CategoryViewModel(categoryDao, expenseDao, keywordDao)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun currentCategories(): List<CategoryEntity> =
        runBlocking { categoryDao.getAll().first() }

    private fun expense(categoryId: String?) = ExpenseEntity(
        vendor = "Vendor",
        date = 1_783_641_600_000L,
        amount = 10.0,
        categoryId = categoryId,
        paymentMethod = null,
        source = ExpenseSource.MANUAL,
    )

    @Test
    fun add_trimsName_andInsertsCategory() = runTest(dispatcher) {
        var error: String? = "unset"
        viewModel.add("  Subscriptions ") { error = it }
        dispatcher.scheduler.advanceUntilIdle()

        assertNull(error)
        assertTrue(currentCategories().any { it.name == "Subscriptions" })
    }

    @Test
    fun add_blankName_reportsError_andInsertsNothing() = runTest(dispatcher) {
        var error: String? = null
        viewModel.add("   ") { error = it }
        dispatcher.scheduler.advanceUntilIdle()

        assertNotNull(error)
        assertEquals(3, currentCategories().size)
    }

    @Test
    fun add_duplicateName_isRejectedCaseInsensitively() = runTest(dispatcher) {
        var error: String? = null
        viewModel.add("groceries") { error = it }
        dispatcher.scheduler.advanceUntilIdle()

        assertNotNull(error)
        assertEquals(3, currentCategories().size)
    }

    @Test
    fun rename_updatesName_andKeepsId() = runTest(dispatcher) {
        var error: String? = "unset"
        viewModel.rename(dining, "Restaurants") { error = it }
        dispatcher.scheduler.advanceUntilIdle()

        assertNull(error)
        val renamed = currentCategories().first { it.id == dining.id }
        assertEquals("Restaurants", renamed.name)
    }

    @Test
    fun rename_toAnotherCategorysName_reportsError() = runTest(dispatcher) {
        var error: String? = null
        viewModel.rename(dining, "Travel") { error = it }
        dispatcher.scheduler.advanceUntilIdle()

        assertNotNull(error)
        assertEquals("Dining", currentCategories().first { it.id == dining.id }.name)
    }

    @Test
    fun requestDelete_unusedCategory_deletesImmediately() = runTest(dispatcher) {
        viewModel.requestDelete(travel)
        dispatcher.scheduler.advanceUntilIdle()

        assertNull(viewModel.pendingDelete)
        assertTrue(currentCategories().none { it.id == travel.id })
    }

    @Test
    fun requestDelete_categoryInUse_promptsInsteadOfDeleting() = runTest(dispatcher) {
        expenseDao.insert(expense(travel.id))
        expenseDao.insert(expense(travel.id))

        viewModel.requestDelete(travel)
        dispatcher.scheduler.advanceUntilIdle()

        val pending = viewModel.pendingDelete
        assertNotNull(pending)
        assertEquals(travel.id, pending!!.category.id)
        assertEquals(2, pending.expenseCount)
        // Nothing deleted until the user chooses (FR-10).
        assertTrue(currentCategories().any { it.id == travel.id })
    }

    @Test
    fun confirmDelete_reassignsExpenses_toChosenCategory() = runTest(dispatcher) {
        expenseDao.insert(expense(travel.id))
        viewModel.requestDelete(travel)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.confirmDelete(dining.id)
        dispatcher.scheduler.advanceUntilIdle()

        assertNull(viewModel.pendingDelete)
        assertTrue(currentCategories().none { it.id == travel.id })
        assertEquals(dining.id, expenseDao.current.single().categoryId)
    }

    @Test
    fun confirmDelete_withNull_leavesExpensesUncategorized() = runTest(dispatcher) {
        expenseDao.insert(expense(travel.id))
        viewModel.requestDelete(travel)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.confirmDelete(null)
        dispatcher.scheduler.advanceUntilIdle()

        assertNull(viewModel.pendingDelete)
        assertTrue(currentCategories().none { it.id == travel.id })
        assertNull(expenseDao.current.single().categoryId)
    }

    @Test
    fun cancelDelete_keepsCategoryAndExpenses() = runTest(dispatcher) {
        expenseDao.insert(expense(travel.id))
        viewModel.requestDelete(travel)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.cancelDelete()

        assertNull(viewModel.pendingDelete)
        assertTrue(currentCategories().any { it.id == travel.id })
        assertEquals(travel.id, expenseDao.current.single().categoryId)
    }

    @Test
    fun addKeyword_normalizesToLowercase_andInserts() = runTest(dispatcher) {
        var error: String? = "unset"
        viewModel.addKeyword(groceries, "  Trader Joe ") { error = it }
        dispatcher.scheduler.advanceUntilIdle()

        assertNull(error)
        val keyword = keywordDao.current.single()
        assertEquals("trader joe", keyword.keyword)
        assertEquals(groceries.id, keyword.categoryId)
    }

    @Test
    fun addKeyword_blankOrDuplicate_reportsError() = runTest(dispatcher) {
        viewModel.addKeyword(groceries, "aldi")
        dispatcher.scheduler.advanceUntilIdle()

        var blankError: String? = null
        viewModel.addKeyword(groceries, "   ") { blankError = it }
        var duplicateError: String? = null
        viewModel.addKeyword(groceries, "ALDI") { duplicateError = it }
        dispatcher.scheduler.advanceUntilIdle()

        assertNotNull(blankError)
        assertNotNull(duplicateError)
        assertEquals(1, keywordDao.current.size)
    }

    @Test
    fun addKeyword_sameWordOnAnotherCategory_isAllowed() = runTest(dispatcher) {
        viewModel.addKeyword(groceries, "corner")
        viewModel.addKeyword(dining, "corner")
        dispatcher.scheduler.advanceUntilIdle()

        assertEquals(2, keywordDao.current.size)
    }

    @Test
    fun removeKeyword_deletesIt() = runTest(dispatcher) {
        val keyword = CategoryKeywordEntity(categoryId = groceries.id, keyword = "aldi")
        runBlocking { keywordDao.insert(keyword) }

        viewModel.removeKeyword(keyword)
        dispatcher.scheduler.advanceUntilIdle()

        assertTrue(keywordDao.current.isEmpty())
    }

    @Test
    fun keywordsFor_reportsOnlyThatCategorysKeywords() = runTest(dispatcher) {
        runBlocking {
            keywordDao.insert(CategoryKeywordEntity(categoryId = groceries.id, keyword = "aldi"))
            keywordDao.insert(CategoryKeywordEntity(categoryId = dining.id, keyword = "cafe"))
        }

        val keywords = viewModel.keywordsFor(groceries.id).first()

        assertEquals(listOf("aldi"), keywords.map { it.keyword })
    }

    @Test
    fun requestDelete_lastRemainingCategory_isDisallowed() = runTest(dispatcher) {
        viewModel.requestDelete(travel)
        viewModel.requestDelete(dining)
        dispatcher.scheduler.advanceUntilIdle()
        assertEquals(1, currentCategories().size)

        viewModel.requestDelete(groceries)
        dispatcher.scheduler.advanceUntilIdle()

        assertNull(viewModel.pendingDelete)
        assertEquals(listOf(groceries.id), currentCategories().map { it.id })
    }
}
