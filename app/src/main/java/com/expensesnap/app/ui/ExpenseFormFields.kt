package com.expensesnap.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.expensesnap.app.data.CategoryEntity
import com.expensesnap.app.data.Currency
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

private val DATE_FORMAT = DateTimeFormatter.ofPattern("MMM d, yyyy")

/**
 * Formats a UTC-midnight expense date for display. DatePickerState (and every
 * stored expense date) is UTC-midnight based, so formatting must also happen
 * in UTC to avoid off-by-one-day display.
 */
fun formatUtcDate(millis: Long): String =
    Instant.ofEpochMilli(millis).atOffset(ZoneOffset.UTC).toLocalDate().format(DATE_FORMAT)

/**
 * The editable expense form — vendor, date (with picker), amount, category
 * dropdown, and payment method — shared by the extraction review screen,
 * manual entry, and expense editing so the fields and their validation
 * display stay identical everywhere.
 *
 * Multi-currency (FR-20): the currency selector renders ONLY when
 * [currencyEnabled] — with the feature off the form is pixel-identical to
 * v1. A null [currency] while enabled means "not identified yet"; the field
 * shows "Select currency" and [currencyError] marks a blocked save.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExpenseFormFields(
    vendor: String,
    onVendorChange: (String) -> Unit,
    vendorError: Boolean,
    dateMillis: Long?,
    onDateChange: (Long?) -> Unit,
    dateError: Boolean,
    amountText: String,
    onAmountChange: (String) -> Unit,
    amountError: Boolean,
    categoryId: String?,
    categories: List<CategoryEntity>,
    onCategoryChange: (String?) -> Unit,
    paymentMethod: String,
    onPaymentMethodChange: (String) -> Unit,
    currencyEnabled: Boolean = false,
    currency: Currency? = null,
    onCurrencyChange: (Currency) -> Unit = {},
    currencyError: Boolean = false,
) {
    var showDatePicker by remember { mutableStateOf(false) }
    var categoryMenuExpanded by remember { mutableStateOf(false) }
    var currencyMenuExpanded by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        OutlinedTextField(
            value = vendor,
            onValueChange = onVendorChange,
            label = { Text("Vendor *") },
            isError = vendorError,
            supportingText = if (vendorError) {
                { Text("Vendor is required") }
            } else null,
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )

        OutlinedTextField(
            value = dateMillis?.let { formatUtcDate(it) } ?: "",
            onValueChange = {},
            readOnly = true,
            label = { Text("Date *") },
            isError = dateError,
            supportingText = if (dateError) {
                { Text("Date is required") }
            } else null,
            trailingIcon = {
                TextButton(onClick = { showDatePicker = true }) { Text("Pick") }
            },
            modifier = Modifier.fillMaxWidth(),
        )

        if (currencyEnabled) {
            ExposedDropdownMenuBox(
                expanded = currencyMenuExpanded,
                onExpandedChange = { currencyMenuExpanded = it },
            ) {
                OutlinedTextField(
                    value = currency?.let { "${it.code} — ${it.displayName}" }
                        ?: "Select currency",
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Currency *") },
                    isError = currencyError,
                    supportingText = if (currencyError) {
                        { Text("Select the currency for this expense") }
                    } else null,
                    trailingIcon = {
                        ExposedDropdownMenuDefaults.TrailingIcon(expanded = currencyMenuExpanded)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .menuAnchor(),
                )
                ExposedDropdownMenu(
                    expanded = currencyMenuExpanded,
                    onDismissRequest = { currencyMenuExpanded = false },
                ) {
                    Currency.SUPPORTED.forEach { option ->
                        DropdownMenuItem(
                            text = { Text("${option.code} — ${option.displayName}") },
                            onClick = {
                                onCurrencyChange(option)
                                currencyMenuExpanded = false
                            },
                        )
                    }
                }
            }
        }

        OutlinedTextField(
            value = amountText,
            onValueChange = onAmountChange,
            label = {
                // Feature off keeps the exact v1 label.
                Text(
                    if (currencyEnabled) {
                        "Amount (${currency?.code ?: "currency not set"}) *"
                    } else {
                        "Amount (USD) *"
                    }
                )
            },
            isError = amountError,
            supportingText = if (amountError) {
                { Text("Enter a valid amount greater than zero") }
            } else null,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )

        ExposedDropdownMenuBox(
            expanded = categoryMenuExpanded,
            onExpandedChange = { categoryMenuExpanded = it },
        ) {
            OutlinedTextField(
                value = categories.firstOrNull { it.id == categoryId }?.name
                    ?: "Uncategorized",
                onValueChange = {},
                readOnly = true,
                label = { Text("Category") },
                trailingIcon = {
                    ExposedDropdownMenuDefaults.TrailingIcon(expanded = categoryMenuExpanded)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .menuAnchor(),
            )
            ExposedDropdownMenu(
                expanded = categoryMenuExpanded,
                onDismissRequest = { categoryMenuExpanded = false },
            ) {
                DropdownMenuItem(
                    text = { Text("Uncategorized") },
                    onClick = {
                        onCategoryChange(null)
                        categoryMenuExpanded = false
                    },
                )
                categories.forEach { category ->
                    DropdownMenuItem(
                        text = { Text(category.name) },
                        onClick = {
                            onCategoryChange(category.id)
                            categoryMenuExpanded = false
                        },
                    )
                }
            }
        }

        OutlinedTextField(
            value = paymentMethod,
            onValueChange = onPaymentMethodChange,
            label = { Text("Payment method (optional)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = dateMillis
                ?: LocalDate.now().atStartOfDay(ZoneOffset.UTC)
                    .toInstant().toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDateChange(datePickerState.selectedDateMillis)
                        showDatePicker = false
                    },
                ) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Cancel") }
            },
        ) {
            DatePicker(state = datePickerState)
        }
    }
}
