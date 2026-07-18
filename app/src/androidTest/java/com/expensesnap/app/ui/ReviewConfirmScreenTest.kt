package com.expensesnap.app.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.expensesnap.app.data.AppDatabase
import com.expensesnap.app.data.DatabaseSeeder
import com.expensesnap.app.data.ExpenseSource
import com.expensesnap.app.ocr.ExtractedFields
import com.expensesnap.app.viewmodel.ReviewViewModel
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ReviewConfirmScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private lateinit var database: AppDatabase
    private lateinit var viewModel: ReviewViewModel
    private lateinit var image: File

    private val extracted = ExtractedFields(
        vendor = "CORNER MARKET",
        dateMillis = 1_783_641_600_000L, // 2026-07-10T00:00Z
        amount = 12.67,
        categoryId = null, // resolved per-test once the seeded ids are known
        paymentMethod = "Visa",
    )

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        runBlocking {
            DatabaseSeeder(database.categoryDao(), database.categoryKeywordDao()).seedIfNeeded()
        }
        viewModel = ReviewViewModel(database.expenseDao(), database.categoryDao())
        image = File.createTempFile("receipt-", ".jpg", context.cacheDir)
            .apply { writeBytes(byteArrayOf(1, 2, 3)) }
    }

    @After
    fun tearDown() {
        database.close()
        image.delete()
    }

    @Test
    fun extractedFields_appearPrefilled_andEditedValueIsPersisted() {
        val groceriesId = runBlocking {
            database.categoryDao().getAll().first().first { it.name == "Groceries" }.id
        }
        var saved = false
        compose.setContent {
            ReviewConfirmScreen(
                fields = extracted.copy(categoryId = groceriesId),
                imagePath = image.absolutePath,
                onSaved = { saved = true },
                onCancel = {},
                viewModel = viewModel,
            )
        }

        // FR-7: extracted values are pre-filled and visible.
        compose.onNodeWithText("CORNER MARKET").assertIsDisplayed()
        compose.onNodeWithText("Jul 10, 2026").assertIsDisplayed()
        compose.onNodeWithText("12.67").assertIsDisplayed()
        compose.onNodeWithText("Groceries").assertIsDisplayed()
        compose.onNodeWithText("Visa").assertIsDisplayed()

        // Correct two fields, then save.
        compose.onNodeWithText("CORNER MARKET").performTextReplacement("Corner Bakery")
        compose.onNodeWithText("12.67").performTextReplacement("15.00")
        compose.onNodeWithText("Save").performClick()

        compose.waitUntil(timeoutMillis = 10_000) { saved }
        val expense = runBlocking { database.expenseDao().getAll().first() }.single()
        assertEquals("Corner Bakery", expense.vendor)
        assertEquals(15.00, expense.amount, 0.001)
        assertEquals(1_783_641_600_000L, expense.date)
        assertEquals(groceriesId, expense.categoryId)
        assertEquals(ExpenseSource.PHOTO, expense.source)
        // FR-12: the temporary receipt image is gone after save.
        assertFalse(image.exists())
    }

    @Test
    fun cancel_discardsImage_withoutSaving() {
        var cancelled = false
        compose.setContent {
            ReviewConfirmScreen(
                fields = extracted,
                imagePath = image.absolutePath,
                onSaved = {},
                onCancel = { cancelled = true },
                viewModel = viewModel,
            )
        }

        compose.onNodeWithText("Cancel").performClick()

        compose.waitUntil(timeoutMillis = 5_000) { cancelled }
        assertFalse(image.exists())
        val expenses = runBlocking { database.expenseDao().getAll().first() }
        assertEquals(0, expenses.size)
    }
}
