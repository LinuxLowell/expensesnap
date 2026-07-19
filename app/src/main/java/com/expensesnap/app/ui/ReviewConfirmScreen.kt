package com.expensesnap.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.expensesnap.app.data.ExpenseSource
import com.expensesnap.app.ocr.ExtractedFields
import com.expensesnap.app.viewmodel.ReviewViewModel

/**
 * Editable review/confirm screen (FR-7): shows the fields extracted from a
 * captured receipt, lets the user correct any of them, and saves via
 * [ReviewViewModel] (which then discards the temporary image, FR-12).
 *
 * Multi-currency (FR-20): when detection couldn't identify the receipt's
 * currency, a prompt asks the user to pick one from the supported list —
 * the record cannot be saved until they do.
 *
 * [onSaved]'s argument is an optional conversion notice to show with the
 * save confirmation (null when there is nothing to add).
 */
@Composable
fun ReviewConfirmScreen(
    fields: ExtractedFields,
    imagePath: String?,
    onSaved: (conversionNotice: String?) -> Unit,
    onCancel: () -> Unit,
    source: ExpenseSource = ExpenseSource.PHOTO,
    viewModel: ReviewViewModel = viewModel(factory = ReviewViewModel.Factory),
) {
    LaunchedEffect(Unit) { viewModel.prefill(fields) }

    val form = viewModel.form
    val categories by viewModel.categories.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Review Expense", style = MaterialTheme.typography.headlineMedium)
        Text(
            "Check what we read from your receipt and fix anything that's off.",
            style = MaterialTheme.typography.bodyMedium,
        )

        if (viewModel.currencyEnabled && form.currencyUnidentified && form.currency == null) {
            Text(
                "We couldn't tell which currency this receipt uses. " +
                    "Please select it below before saving.",
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
            )
        }

        ExpenseFormFields(
            vendor = form.vendor,
            onVendorChange = viewModel::onVendorChange,
            vendorError = form.vendorError,
            dateMillis = form.dateMillis,
            onDateChange = viewModel::onDateChange,
            dateError = form.dateError,
            amountText = form.amountText,
            onAmountChange = viewModel::onAmountChange,
            amountError = form.amountError,
            categoryId = form.categoryId,
            categories = categories,
            onCategoryChange = viewModel::onCategoryChange,
            paymentMethod = form.paymentMethod,
            onPaymentMethodChange = viewModel::onPaymentMethodChange,
            currencyEnabled = viewModel.currencyEnabled,
            currency = form.currency,
            onCurrencyChange = viewModel::onCurrencyChange,
            currencyError = form.currencyError,
        )

        viewModel.conversionUnavailableNotice?.let { notice ->
            Text(
                notice,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )
        }

        if (form.saveFailed) {
            Text(
                "Couldn't save the expense. Please try again.",
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
            )
        }

        Spacer(Modifier.height(8.dp))

        Row(modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(
                onClick = {
                    viewModel.discard(imagePath)
                    onCancel()
                },
                modifier = Modifier.weight(1f),
                enabled = !form.saving,
            ) { Text("Cancel") }
            Spacer(Modifier.width(16.dp))
            Button(
                onClick = { viewModel.save(imagePath, source, onSaved) },
                modifier = Modifier.weight(1f),
                enabled = !form.saving,
            ) { Text("Save") }
        }
    }
}
