package com.expensesnap.app.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.expensesnap.app.data.AppDatabase
import com.expensesnap.app.data.CategoryEntity
import com.expensesnap.app.data.DatabaseSeeder
import com.expensesnap.app.data.ExpenseEntity
import com.expensesnap.app.data.ExpenseSource
import com.expensesnap.app.viewmodel.CategoryViewModel
import com.expensesnap.app.viewmodel.ManualEntryViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Category CRUD and reassignment-on-delete (FR-9/FR-10) against a real Room database. */
@RunWith(AndroidJUnit4::class)
class CategoryManagementScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private lateinit var database: AppDatabase
    private lateinit var viewModel: CategoryViewModel

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        runBlocking {
            DatabaseSeeder(database.categoryDao(), database.categoryKeywordDao()).seedIfNeeded()
        }
        viewModel = CategoryViewModel(
            database.categoryDao(),
            database.expenseDao(),
            database.categoryKeywordDao(),
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    private fun categories(): List<CategoryEntity> =
        runBlocking { database.categoryDao().getAll().first() }

    private fun categoryId(name: String): String = categories().first { it.name == name }.id

    private fun insertExpense(categoryId: String?): ExpenseEntity {
        val expense = ExpenseEntity(
            vendor = "Vendor",
            date = 1_783_641_600_000L,
            amount = 10.0,
            categoryId = categoryId,
            paymentMethod = null,
            source = ExpenseSource.MANUAL,
        )
        runBlocking { database.expenseDao().insert(expense) }
        return expense
    }

    private fun setScreenContent() {
        compose.setContent {
            CategoryManagementScreen(onBack = {}, viewModel = viewModel)
        }
    }

    /** FR-9: the default set is present; FR-10: a new category can be added. */
    @Test
    fun defaultsAreListed_andNewCategoryCanBeAdded() {
        setScreenContent()

        DatabaseSeeder.DEFAULT_CATEGORY_NAMES.forEach { name ->
            compose.onNodeWithText(name).assertIsDisplayed()
        }

        compose.onNodeWithText("Add Category").performClick()
        compose.onNodeWithTag("category-name-field").performTextReplacement("Subscriptions")
        compose.onNodeWithTag("category-dialog-confirm").performClick()

        compose.waitUntil(timeoutMillis = 5_000) {
            categories().any { it.name == "Subscriptions" }
        }
        compose.onNodeWithText("Subscriptions").assertIsDisplayed()
    }

    /** FR-10: renaming keeps the id, so every referencing expense follows the new name. */
    @Test
    fun renameCategory_updatesNameAndKeepsId() {
        val restaurantsId = categoryId("Restaurants")
        val expense = insertExpense(restaurantsId)
        setScreenContent()

        compose.onNodeWithTag("rename-Restaurants").performClick()
        compose.onNodeWithTag("category-name-field").performTextReplacement("Dining Out")
        compose.onNodeWithTag("category-dialog-confirm").performClick()

        compose.waitUntil(timeoutMillis = 5_000) {
            categories().first { it.id == restaurantsId }.name == "Dining Out"
        }
        compose.onNodeWithText("Dining Out").assertIsDisplayed()
        // The expense still points at the same id — the rename is visible everywhere.
        assertEquals(
            restaurantsId,
            runBlocking { database.expenseDao().getById(expense.id) }!!.categoryId,
        )
    }

    /** FR-10: deleting an unused category needs no prompt. */
    @Test
    fun deleteUnusedCategory_removesItWithoutPrompt() {
        setScreenContent()

        compose.onNodeWithTag("delete-Entertainment").performClick()

        compose.waitUntil(timeoutMillis = 5_000) {
            compose.onAllNodesWithText("Entertainment").fetchSemanticsNodes().isEmpty()
        }
        assertEquals(0, compose.onAllNodesWithTag("reassign-dialog").fetchSemanticsNodes().size)
        assertTrue(categories().none { it.name == "Entertainment" })
    }

    /** FR-10: deleting a category in use prompts, and reassignment moves the expenses. */
    @Test
    fun deleteCategoryInUse_promptsAndReassignsExpenses() {
        val travelId = categoryId("Travel")
        val restaurantsId = categoryId("Restaurants")
        val expense = insertExpense(travelId)
        setScreenContent()

        compose.onNodeWithTag("delete-Travel").performClick()

        compose.waitUntil(timeoutMillis = 5_000) {
            compose.onAllNodesWithTag("reassign-dialog").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("1 expense uses this category. Choose where it should go:")
            .assertIsDisplayed()
        compose.onNodeWithTag("reassign-option-Restaurants").performClick()
        compose.onNodeWithText("Delete Category").performClick()

        compose.waitUntil(timeoutMillis = 5_000) {
            categories().none { it.id == travelId }
        }
        assertEquals(
            restaurantsId,
            runBlocking { database.expenseDao().getById(expense.id) }!!.categoryId,
        )
    }

    /** Keywords can be added and removed per category via the keyword dialog. */
    @Test
    fun keywordDialog_addsAndRemovesKeywords() {
        setScreenContent()

        compose.onNodeWithTag("keywords-Groceries").performClick()
        compose.waitUntil(timeoutMillis = 5_000) {
            compose.onAllNodesWithTag("keyword-dialog").fetchSemanticsNodes().isNotEmpty()
        }
        // Seeded keywords are listed ("aldi" sorts first, so it is composed
        // even though the LazyColumn may not fit all seven Groceries rows).
        compose.onNodeWithText("aldi").assertExists()

        compose.onNodeWithTag("keyword-input").performTextReplacement("Corner Market")
        compose.onNodeWithTag("add-keyword").performClick()
        compose.waitUntil(timeoutMillis = 5_000) {
            compose.onAllNodesWithText("corner market").fetchSemanticsNodes().isNotEmpty()
        }

        compose.onNodeWithTag("remove-keyword-corner market").performClick()
        compose.waitUntil(timeoutMillis = 5_000) {
            compose.onAllNodesWithText("corner market").fetchSemanticsNodes().isEmpty()
        }

        val groceriesId = categoryId("Groceries")
        val keywords = runBlocking {
            database.categoryKeywordDao().getForCategory(groceriesId).first()
        }
        assertTrue(keywords.none { it.keyword == "corner market" })
        assertTrue(keywords.any { it.keyword == "trader joe" })
    }

    /** FR-10: the user may instead leave the expenses uncategorized. */
    @Test
    fun deleteCategoryInUse_canLeaveExpensesUncategorized() {
        val travelId = categoryId("Travel")
        val expense = insertExpense(travelId)
        setScreenContent()

        compose.onNodeWithTag("delete-Travel").performClick()

        compose.waitUntil(timeoutMillis = 5_000) {
            compose.onAllNodesWithTag("reassign-dialog").fetchSemanticsNodes().isNotEmpty()
        }
        // "Leave uncategorized" is the pre-selected default.
        compose.onNodeWithText("Delete Category").performClick()

        compose.waitUntil(timeoutMillis = 5_000) {
            categories().none { it.id == travelId }
        }
        assertNull(runBlocking { database.expenseDao().getById(expense.id) }!!.categoryId)
    }

    /** FR-10: a newly added category is immediately offered in the manual-entry dropdown. */
    @Test
    fun newCategory_appearsInManualEntryDropdown() {
        runBlocking { database.categoryDao().insert(CategoryEntity(name = "Gear")) }
        val manualEntryViewModel =
            ManualEntryViewModel(database.expenseDao(), database.categoryDao())
        compose.setContent {
            ManualEntryScreen(
                onSaved = {},
                onCancel = {},
                viewModel = manualEntryViewModel,
            )
        }

        compose.onNodeWithText("Uncategorized").performClick()

        compose.waitUntil(timeoutMillis = 5_000) {
            compose.onAllNodesWithText("Gear").fetchSemanticsNodes().isNotEmpty()
        }
    }
}
