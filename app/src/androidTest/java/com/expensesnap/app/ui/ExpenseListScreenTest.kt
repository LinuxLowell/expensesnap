package com.expensesnap.app.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.expensesnap.app.data.AppDatabase
import com.expensesnap.app.data.DatabaseSeeder
import com.expensesnap.app.data.ExpenseEntity
import com.expensesnap.app.data.ExpenseSource
import com.expensesnap.app.viewmodel.DashboardViewModel
import com.expensesnap.app.viewmodel.DashboardViewModel.Period
import com.expensesnap.app.viewmodel.ExpenseListViewModel
import java.text.NumberFormat
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Locale
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Expense list (FR-17) against a real Room database and the real clock:
 * period-scoped rows, edit handoff, and confirmed (never silent) deletion.
 */
@RunWith(AndroidJUnit4::class)
class ExpenseListScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private lateinit var database: AppDatabase
    private lateinit var viewModel: ExpenseListViewModel

    private val currency = NumberFormat.getCurrencyInstance(Locale.US)
    private val today: LocalDate = LocalDate.now()

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        runBlocking {
            DatabaseSeeder(database.categoryDao(), database.categoryKeywordDao()).seedIfNeeded()
        }
        viewModel = ExpenseListViewModel(
            database.expenseDao(),
            database.categoryDao(),
            initialPeriod = Period.WEEK,
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    private fun insertExpense(
        vendor: String,
        date: LocalDate,
        amount: Double,
        categoryName: String?,
    ): ExpenseEntity {
        val categoryId = categoryName?.let { name ->
            runBlocking { database.categoryDao().getAll().first() }.first { it.name == name }.id
        }
        val expense = ExpenseEntity(
            vendor = vendor,
            date = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
            amount = amount,
            categoryId = categoryId,
            paymentMethod = null,
            source = ExpenseSource.MANUAL,
        )
        runBlocking { database.expenseDao().insert(expense) }
        return expense
    }

    private fun setListContent(onEditExpense: (String) -> Unit = {}) {
        compose.setContent {
            ExpenseListScreen(
                initialPeriod = Period.WEEK,
                onEditExpense = onEditExpense,
                onBack = {},
                viewModel = viewModel,
            )
        }
    }

    private fun waitForRow(expense: ExpenseEntity) {
        compose.waitUntil(timeoutMillis = 10_000) {
            compose.onAllNodesWithTag("expense-row-${expense.id}")
                .fetchSemanticsNodes().isNotEmpty()
        }
    }

    /** FR-17: rows show vendor, date, amount, and category, scoped to the period. */
    @Test
    fun rows_showVendorDateAmountCategory_andPeriodToggleRescopes() {
        val cafe = insertExpense("Corner Cafe", today, 12.50, "Restaurants")
        val flight = insertExpense("Skyline Airways", today.withDayOfYear(1), 100.00, "Travel")
        setListContent()
        waitForRow(cafe)

        compose.onNodeWithText("Corner Cafe").assertIsDisplayed()
        compose.onNodeWithText(currency.format(12.50)).assertIsDisplayed()
        compose.onNodeWithText("${formatUtcDate(cafe.date)} · Restaurants").assertIsDisplayed()

        // Jan 1 is outside the current week except when the test runs in the
        // first calendar week of the year — derive the expectation instead of
        // hardcoding it, like the dashboard/reports suites do.
        val (from, to) = DashboardViewModel.periodRange(Period.WEEK, today)
        if (flight.date !in from..to) {
            assertEquals(
                0,
                compose.onAllNodesWithTag("expense-row-${flight.id}")
                    .fetchSemanticsNodes().size,
            )
        }

        compose.onNodeWithTag("period-Year").performClick()
        waitForRow(flight)
        compose.onNodeWithText("Skyline Airways").assertIsDisplayed()
        compose.onNodeWithText("${formatUtcDate(flight.date)} · Travel").assertIsDisplayed()
    }

    /** FR-18 entry: tapping a row hands the expense id to the edit callback. */
    @Test
    fun tappingRow_opensEditWithExpenseId() {
        val expense = insertExpense("Corner Cafe", today, 12.50, null)
        var editedId: String? = null
        setListContent(onEditExpense = { editedId = it })
        waitForRow(expense)

        compose.onNodeWithTag("expense-row-${expense.id}").performClick()

        assertEquals(expense.id, editedId)
    }

    /** Deletion requires explicit confirmation and then removes the record. */
    @Test
    fun delete_confirmsFirst_thenRemovesFromDatabase() {
        val expense = insertExpense("Corner Cafe", today, 12.50, "Restaurants")
        setListContent()
        waitForRow(expense)

        compose.onNodeWithTag("delete-expense-${expense.id}").performClick()

        compose.onNodeWithTag("delete-expense-dialog").assertIsDisplayed()
        // Nothing is deleted until the user confirms.
        assertEquals(
            1,
            runBlocking { database.expenseDao().getAll().first() }.size,
        )

        compose.onNodeWithTag("confirm-delete-expense").performClick()

        compose.waitUntil(timeoutMillis = 10_000) {
            runBlocking { database.expenseDao().getAll().first() }.isEmpty()
        }
        compose.waitUntil(timeoutMillis = 10_000) {
            compose.onAllNodesWithTag("expense-list-empty").fetchSemanticsNodes().isNotEmpty()
        }
    }

    /** Cancelling the confirmation keeps the record — no silent deletes either way. */
    @Test
    fun delete_cancelled_keepsExpense() {
        val expense = insertExpense("Corner Cafe", today, 12.50, null)
        setListContent()
        waitForRow(expense)

        compose.onNodeWithTag("delete-expense-${expense.id}").performClick()
        compose.onNodeWithText("Cancel").performClick()

        compose.onNodeWithTag("expense-row-${expense.id}").assertIsDisplayed()
        assertEquals(
            1,
            runBlocking { database.expenseDao().getAll().first() }.size,
        )
    }
}
