package com.expensesnap.app.share

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import com.expensesnap.app.ExpenseSnapApplication
import com.expensesnap.app.MainActivity
import com.expensesnap.app.Routes
import com.expensesnap.app.data.ExpenseSource
import com.expensesnap.app.logic.CategoryClassifier
import com.expensesnap.app.ocr.ExtractionResult
import com.expensesnap.app.ui.ExtractionErrorModal
import com.expensesnap.app.ui.ReviewConfirmScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Share-sheet entry point (FR-3): mail apps sharing text/plain or text/html
 * land here. The shared body is parsed entirely on-device by
 * [ShareIntentHandler]; success reuses Phase 5's review screen with
 * source = EMAIL_SHARE, and a body with no expense data reuses the
 * "no data found" modal without saving anything (FR-4).
 *
 * The activity is translucent so the error modal floats over the mail app;
 * a successful parse draws the review screen on an opaque surface.
 */
class ShareReceiveActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as ExpenseSnapApplication
        setContent {
            MaterialTheme {
                val result by produceState<ExtractionResult?>(initialValue = null) {
                    value = withContext(Dispatchers.Default) {
                        val classifier = CategoryClassifier(
                            app.database.categoryDao(),
                            app.database.categoryKeywordDao(),
                        )
                        ShareIntentHandler(
                            classifyCategory = classifier::classifyToCategoryId,
                        ).handle(intent)
                    }
                }
                when (val current = result) {
                    // Text parsing is near-instant; no progress UI needed.
                    null -> Unit

                    is ExtractionResult.Success -> Surface(modifier = Modifier.fillMaxSize()) {
                        ReviewConfirmScreen(
                            fields = current.fields,
                            // No receipt image exists on the share path.
                            imagePath = null,
                            source = ExpenseSource.EMAIL_SHARE,
                            onSaved = { conversionNotice ->
                                Toast.makeText(
                                    this,
                                    conversionNotice ?: "Expense saved",
                                    Toast.LENGTH_LONG,
                                ).show()
                                finish()
                            },
                            onCancel = { finish() },
                        )
                    }

                    else -> ExtractionErrorModal(
                        error = current,
                        retakeLabel = "Close",
                        message = "We couldn't find an amount or a date in the shared " +
                            "email. You can enter the expense manually instead.",
                        onRetake = { finish() },
                        onManualEntry = {
                            startActivity(
                                Intent(this, MainActivity::class.java)
                                    .putExtra(
                                        MainActivity.EXTRA_START_DESTINATION,
                                        Routes.MANUAL_ENTRY,
                                    )
                                    .addFlags(
                                        Intent.FLAG_ACTIVITY_NEW_TASK or
                                            Intent.FLAG_ACTIVITY_CLEAR_TASK
                                    )
                            )
                            finish()
                        },
                    )
                }
            }
        }
    }
}
