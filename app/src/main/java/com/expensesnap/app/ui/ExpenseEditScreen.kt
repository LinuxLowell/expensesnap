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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.expensesnap.app.viewmodel.ExpenseEditViewModel

/**
 * Edit screen for a saved expense (FR-18): the same fields, layout, and
 * validation as the extraction review screen (via [ExpenseFormFields]), but
 * saving updates the existing record in place instead of inserting.
 *
 * Multi-currency (FR-21): for a foreign-currency expense that has no
 * conversion to the primary yet, this screen offers the recovery paths —
 * saving retries the online lookup, or the user types an exchange rate
 * manually. [onSaved]'s argument is an optional conversion notice.
 */
@Composable
fun ExpenseEditScreen(
    expenseId: String,
    onSaved: (conversionNotice: String?) -> Unit,
    onCancel: () -> Unit,
    viewModel: ExpenseEditViewModel = viewModel(factory = ExpenseEditViewModel.Factory),
) {
    LaunchedEffect(Unit) { viewModel.load(expenseId) }

    val form = viewModel.form
    val categories by viewModel.categories.collectAsState()

    // The expense vanished between list and edit (deleted elsewhere or
    // purged): there is nothing to edit, so leave quietly.
    if (form.notFound) {
        LaunchedEffect(form.notFound) { onCancel() }
        return
    }
    if (!form.loaded) return // load is imminent; avoid a blank-form flash

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Edit Expense", style = MaterialTheme.typography.headlineMedium)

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

        if (viewModel.needsConversion) {
            Text(
                "This expense hasn't been converted to " +
                    "${viewModel.primaryCurrency.code} yet. Saving will retry the " +
                    "online rate lookup, or you can enter a rate yourself:",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
                value = form.manualRateText,
                onValueChange = viewModel::onManualRateChange,
                label = {
                    Text(
                        "1 ${form.currency?.code} = ? " +
                            viewModel.primaryCurrency.code + " (optional)"
                    )
                },
                isError = form.manualRateError,
                supportingText = if (form.manualRateError) {
                    { Text("Enter a valid rate greater than zero") }
                } else null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            viewModel.conversionUnavailableNotice?.let { notice ->
                Text(
                    notice,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }

        if (form.saveFailed) {
            Text(
                "Couldn't save the changes. Please try again.",
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
            )
        }

        Spacer(Modifier.height(8.dp))

        Row(modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(
                onClick = onCancel,
                modifier = Modifier.weight(1f),
                enabled = !form.saving,
            ) { Text("Cancel") }
            Spacer(Modifier.width(16.dp))
            Button(
                onClick = { viewModel.save(onSaved) },
                modifier = Modifier.weight(1f),
                enabled = !form.saving,
            ) { Text("Save") }
        }
    }
}
