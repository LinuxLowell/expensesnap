package com.expensesnap.app.share

import android.content.Intent
import android.content.pm.PackageManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.expensesnap.app.ExpenseSnapApplication
import com.expensesnap.app.data.DatabaseSeeder
import com.expensesnap.app.data.ExpenseSource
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
 * End-to-end share intake (FR-3, FR-4) against the real app singleton:
 * the activity is launched exactly as a mail app's share sheet would,
 * and saves land in the real on-device database.
 */
@RunWith(AndroidJUnit4::class)
class ShareIntakeTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    private val app = ApplicationProvider.getApplicationContext<ExpenseSnapApplication>()

    // "Whole Foods" hits a seeded Groceries keyword, so the review screen
    // must show the auto-assigned category.
    private val receiptEmail = """
        Whole Foods Market
        Order Confirmation
        Date: 07/08/2026
        Subtotal: ${'$'}54.10
        Tax: ${'$'}4.33
        Total: ${'$'}58.43
        Paid with Visa ending 4242
    """.trimIndent()

    @Before
    fun setUp() {
        // Application.onCreate seeds asynchronously; make it deterministic.
        runBlocking {
            DatabaseSeeder(
                app.database.categoryDao(),
                app.database.categoryKeywordDao(),
            ).seedIfNeeded()
        }
        clearExpenses()
    }

    @After
    fun tearDown() {
        clearExpenses()
    }

    private fun clearExpenses() = runBlocking {
        val dao = app.database.expenseDao()
        dao.getAll().first().forEach { dao.delete(it) }
    }

    private fun shareIntent(text: String): Intent =
        Intent(app, ShareReceiveActivity::class.java)
            .setAction(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_TEXT, text)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** FR-3: the app resolves as a share target for both supported MIME types. */
    @Test
    fun appResolvesAsShareTarget_forPlainTextAndHtml() {
        for (mimeType in listOf("text/plain", "text/html")) {
            val resolved = app.packageManager.queryIntentActivities(
                Intent(Intent.ACTION_SEND).setType(mimeType),
                PackageManager.MATCH_DEFAULT_ONLY,
            )
            assertTrue(
                "expected ShareReceiveActivity to resolve for $mimeType",
                resolved.any {
                    it.activityInfo.packageName == app.packageName &&
                        it.activityInfo.name == ShareReceiveActivity::class.java.name
                },
            )
        }
    }

    /** FR-3: a shared receipt email pre-fills review and saves with EMAIL_SHARE source. */
    @Test
    fun sharedReceiptEmail_prefillsReview_andSavesWithEmailShareSource() {
        ActivityScenario.launch<ShareReceiveActivity>(shareIntent(receiptEmail)).use {
            compose.waitUntil(timeoutMillis = 10_000) {
                compose.onAllNodesWithText("Whole Foods Market")
                    .fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithText("Jul 8, 2026").assertIsDisplayed()
            compose.onNodeWithText("58.43").assertIsDisplayed()
            compose.onNodeWithText("Groceries").assertIsDisplayed()
            compose.onNodeWithText("Visa").assertIsDisplayed()

            compose.onNodeWithText("Save").performClick()

            compose.waitUntil(timeoutMillis = 10_000) {
                runBlocking { app.database.expenseDao().getAll().first() }.isNotEmpty()
            }
        }
        val expense = runBlocking { app.database.expenseDao().getAll().first() }.single()
        assertEquals("Whole Foods Market", expense.vendor)
        assertEquals(58.43, expense.amount, 0.001)
        assertEquals(ExpenseSource.EMAIL_SHARE, expense.source)
        assertEquals("Visa", expense.paymentMethod)
    }

    /** FR-4: a non-receipt email shows the no-data modal and saves nothing. */
    @Test
    fun sharedNonReceiptEmail_showsNoDataModal_andSavesNothing() {
        val prose = "Hey, are we still on for lunch tomorrow? Let me know. - Sam"
        ActivityScenario.launch<ShareReceiveActivity>(shareIntent(prose)).use {
            compose.waitUntil(timeoutMillis = 10_000) {
                compose.onAllNodesWithTag("error-no-data")
                    .fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithTag("error-no-data").assertIsDisplayed()
            compose.onNodeWithText("Close").assertIsDisplayed()
            compose.onNodeWithText("Enter Manually").assertIsDisplayed()
        }
        val expenses = runBlocking { app.database.expenseDao().getAll().first() }
        assertEquals(0, expenses.size)
    }

    /**
     * Revised for FR-21: INTERNET now exists in the merged manifest (opt-in
     * exchange-rate lookups), but share parsing still runs with no way to
     * even observe connectivity; PrivacyAuditTest owns the full
     * network-posture audit.
     */
    @Test
    fun appCannotObserveConnectivity() {
        assertEquals(
            PackageManager.PERMISSION_DENIED,
            app.packageManager.checkPermission(
                android.Manifest.permission.ACCESS_NETWORK_STATE,
                app.packageName,
            ),
        )
    }
}
