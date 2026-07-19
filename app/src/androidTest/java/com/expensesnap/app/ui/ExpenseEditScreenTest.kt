package com.expensesnap.app.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.expensesnap.app.data.AppDatabase
import com.expensesnap.app.data.DatabaseSeeder
import com.expensesnap.app.data.ExpenseEntity
import com.expensesnap.app.data.ExpenseSource
import com.expensesnap.app.logic.CategoryClassifier
import com.expensesnap.app.viewmodel.ExpenseEditViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Expense editing (FR-18) against a real Room database: loaded values appear
 * in the shared form, saving UPDATEs the row in place, and category changes
 * feed the classifier's learning loop like the review screen does.
 */
@RunWith(AndroidJUnit4::class)
class ExpenseEditScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private lateinit var database: AppDatabase
    private lateinit var viewModel: ExpenseEditViewModel
    private lateinit var expense: ExpenseEntity

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        runBlocking {
            DatabaseSeeder(database.categoryDao(), database.categoryKeywordDao()).seedIfNeeded()
        }
        viewModel = ExpenseEditViewModel(
            database.expenseDao(),
            database.categoryDao(),
            classifier = CategoryClassifier(
                database.categoryDao(),
                database.categoryKeywordDao(),
            ),
        )
        val groceriesId = runBlocking {
            database.categoryDao().getAll().first().first { it.name == "Groceries" }.id
        }
        expense = ExpenseEntity(
            vendor = "Corner Market",
            date = 1_783_641_600_000L, // 2026-07-10T00:00Z
            amount = 12.67,
            categoryId = groceriesId,
            paymentMethod = "Visa",
            source = ExpenseSource.PHOTO,
            createdAt = 1_700_000_000_000L,
        )
        runBlocking { database.expenseDao().insert(expense) }
    }

    @After
    fun tearDown() {
        database.close()
    }

    private fun setEditContent(onSaved: (String?) -> Unit = {}) {
        compose.setContent {
            ExpenseEditScreen(
                expenseId = expense.id,
                onSaved = onSaved,
                onCancel = {},
                viewModel = viewModel,
            )
        }
    }

    private fun waitForForm() {
        compose.waitUntil(timeoutMillis = 10_000) {
            compose.onAllNodesWithText("Corner Market").fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun savedValues_appearPrefilled_andEditsUpdateRowInPlace() {
        var saved = false
        setEditContent(onSaved = { saved = true })
        waitForForm()

        compose.onNodeWithText("Corner Market").assertIsDisplayed()
        compose.onNodeWithText("Jul 10, 2026").assertIsDisplayed()
        compose.onNodeWithText("12.67").assertIsDisplayed()
        compose.onNodeWithText("Groceries").assertIsDisplayed()
        compose.onNodeWithText("Visa").assertIsDisplayed()

        compose.onNodeWithText("Corner Market").performTextReplacement("Corner Bakery")
        compose.onNodeWithText("12.67").performTextReplacement("15.00")
        compose.onNodeWithText("Save").performClick()

        compose.waitUntil(timeoutMillis = 10_000) { saved }
        val updated = runBlocking { database.expenseDao().getAll().first() }.single()
        assertEquals(expense.id, updated.id) // UPDATE, not a new row
        assertEquals("Corner Bakery", updated.vendor)
        assertEquals(15.00, updated.amount, 0.001)
        assertEquals(expense.date, updated.date)
        assertEquals(ExpenseSource.PHOTO, updated.source)
        assertEquals(1_700_000_000_000L, updated.createdAt)
    }

    @Test
    fun changingCategory_updatesRow_andTeachesClassifier() {
        var saved = false
        setEditContent(onSaved = { saved = true })
        waitForForm()

        compose.onNodeWithText("Groceries").performClick() // open the dropdown
        compose.waitUntil(timeoutMillis = 5_000) {
            compose.onAllNodesWithText("Restaurants").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Restaurants").performClick()
        compose.onNodeWithText("Save").performClick()

        compose.waitUntil(timeoutMillis = 10_000) { saved }
        val restaurantsId = runBlocking {
            database.categoryDao().getAll().first().first { it.name == "Restaurants" }.id
        }
        val updated = runBlocking { database.expenseDao().getAll().first() }.single()
        assertEquals(restaurantsId, updated.categoryId)
        // The correction was learned, same as on the review screen.
        val learned = runBlocking {
            database.categoryKeywordDao().getForCategory(restaurantsId).first()
        }
        assertTrue(learned.any { it.keyword == "corner market" })
    }
}
