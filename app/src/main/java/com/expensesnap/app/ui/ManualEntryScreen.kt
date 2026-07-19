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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.expensesnap.app.viewmodel.ManualEntryViewModel

/**
 * Manual cash-expense entry form (FR-5): vendor, date, amount, category
 * (from the seeded/managed list), and optional payment method. With
 * multi-currency enabled (FR-20) a currency selector appears, pre-set to
 * the primary currency; [onSaved]'s argument is an optional conversion
 * notice (null when there is nothing to add).
 */
@Composable
fun ManualEntryScreen(
    onSaved: (conversionNotice: String?) -> Unit,
    onCancel: () -> Unit,
    viewModel: ManualEntryViewModel = viewModel(factory = ManualEntryViewModel.Factory),
) {
    val form = viewModel.form
    val categories by viewModel.categories.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Add Expense", style = MaterialTheme.typography.headlineMedium)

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
