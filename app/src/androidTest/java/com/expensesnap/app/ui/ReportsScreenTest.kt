package com.expensesnap.app.ui

import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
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
import com.expensesnap.app.viewmodel.ReportsViewModel
import java.text.NumberFormat
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Locale
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Reports (FR-16) against a real Room database and the real clock. Expected
 * totals are computed per period from the same inserted expenses, so the
 * assertions hold on any calendar date the test runs.
 */
@RunWith(AndroidJUnit4::class)
class ReportsScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private lateinit var database: AppDatabase
    private lateinit var viewModel: ReportsViewModel

    private val currency = NumberFormat.getCurrencyInstance(Locale.US)
    private val today: LocalDate = LocalDate.now()

    private val inserted = mutableListOf<ExpenseEntity>()

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        runBlocking {
            DatabaseSeeder(database.categoryDao(), database.categoryKeywordDao()).seedIfNeeded()
        }
        viewModel = ReportsViewModel(database.expenseDao(), database.categoryDao())
    }

    @After
    fun tearDown() {
        database.close()
    }

    private fun insertExpense(date: LocalDate, amount: Double, categoryName: String?, vendor: String) {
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
        inserted += expense
    }

    private fun expectedTotal(period: Period): Double {
        val (from, to) = DashboardViewModel.periodRange(period, today)
        return inserted.filter { it.date in from..to }.sumOf { it.amount }
    }

    private fun seedExpenses() {
        // Same vendor across two categories: the vendor row must show the
        // merged sum while the category rows stay separate.
        insertExpense(today, 30.00, "Groceries", "Fresh Foods Market")
        insertExpense(today, 5.25, "Restaurants", "Fresh Foods Market")
        insertExpense(today, 12.50, null, "Corner Cafe")
        insertExpense(today.withDayOfYear(1), 100.00, "Travel", "Skyline Airways")
    }

    private fun setReportsContent() {
        compose.setContent {
            ReportsScreen(onBack = {}, viewModel = viewModel)
        }
    }

    private fun waitForTotal() {
        compose.waitUntil(timeoutMillis = 10_000) {
            compose.onAllNodesWithTag("report-total").fetchSemanticsNodes().isNotEmpty()
        }
    }

    /** FR-16: month is the default filter, with both breakdowns aggregated. */
    @Test
    fun reportsOpen_onCurrentMonth_withCategoryAndVendorBreakdowns() {
        seedExpenses()
        setReportsContent()
        waitForTotal()

        compose.onNodeWithTag("period-Month").assertIsSelected()
        compose.onNodeWithTag("report-total")
            .assertTextEquals(currency.format(expectedTotal(Period.MONTH)))

        compose.onNodeWithText("By Category").assertExists()
        compose.onNodeWithText("By Vendor").assertExists()
        // Category rows keep the two categories separate…
        compose.onNodeWithText("Groceries").assertExists()
        compose.onNodeWithText("Restaurants").assertExists()
        compose.onNodeWithText("Uncategorized").assertExists()
        compose.onNodeWithText(currency.format(30.00)).assertExists()
        compose.onNodeWithText(currency.format(5.25)).assertExists()
        // …while the vendor row merges them.
        compose.onNodeWithText("Fresh Foods Market").assertExists()
        compose.onNodeWithText(currency.format(35.25)).assertExists()
        // $12.50 appears in both breakdowns (Uncategorized and Corner Cafe).
        assertTrue(
            compose.onAllNodesWithText(currency.format(12.50))
                .fetchSemanticsNodes().size == 2,
        )
    }

    /** FR-16: switching the filter to year recalculates both breakdowns. */
    @Test
    fun switchingToYear_recalculatesBothBreakdowns() {
        seedExpenses()
        setReportsContent()
        waitForTotal()

        compose.onNodeWithTag("period-Year").performClick()
        compose.waitUntil(timeoutMillis = 10_000) {
            viewModel.state.value.let { it.loaded && it.period == Period.YEAR }
        }

        compose.onNodeWithTag("report-total")
            .assertTextEquals(currency.format(expectedTotal(Period.YEAR)))
        val expectVendors = viewModel.state.value.byVendor.map { it.name }
        assertTrue("Skyline Airways" in expectVendors)
        compose.onNodeWithText("Skyline Airways").assertExists()
        compose.onNodeWithText("Travel").assertExists()
        // $100.00 appears in both breakdowns (Travel and Skyline Airways).
        assertTrue(
            compose.onAllNodesWithText(currency.format(100.00))
                .fetchSemanticsNodes().size == 2,
        )
    }

    /** An empty period shows the empty message, not blank sections. */
    @Test
    fun periodWithNoExpenses_showsEmptyMessage() {
        setReportsContent()

        compose.waitUntil(timeoutMillis = 10_000) {
            compose.onAllNodesWithTag("reports-empty").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("No expenses in this period.").assertExists()
    }
}
