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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.expensesnap.app.data.Currency
import com.expensesnap.app.viewmodel.SettingsViewModel

/**
 * Settings (FR-20/FR-21): the multi-currency toggle, the primary-currency
 * picker, and the online-conversion toggle. Both toggles default OFF; the
 * online toggle can only turn on through the explicit network disclosure
 * dialog — the sole place in the app where any network use is consented to.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    viewModel: SettingsViewModel = viewModel(factory = SettingsViewModel.Factory),
) {
    val settings by viewModel.settings.collectAsState()
    var currencyMenuExpanded by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp)
            .testTag("settings-screen"),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Settings", style = MaterialTheme.typography.headlineMedium)

        Text("Currency", style = MaterialTheme.typography.titleMedium)

        SettingToggleRow(
            title = "Enable multi-currency",
            description = "Track expenses in USD, EUR, or COP. Off: the app is " +
                "USD-only, exactly as before.",
            checked = settings.multiCurrencyEnabled,
            onCheckedChange = viewModel::setMultiCurrencyEnabled,
            testTag = "toggle-multi-currency",
        )

        if (settings.multiCurrencyEnabled) {
            ExposedDropdownMenuBox(
                expanded = currencyMenuExpanded,
                onExpandedChange = { currencyMenuExpanded = it },
            ) {
                OutlinedTextField(
                    value = settings.primaryCurrency.let { "${it.code} — ${it.displayName}" },
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Primary currency") },
                    supportingText = {
                        Text("Dashboard and report totals are always shown in this currency.")
                    },
                    trailingIcon = {
                        ExposedDropdownMenuDefaults.TrailingIcon(expanded = currencyMenuExpanded)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .menuAnchor()
                        .testTag("primary-currency-field"),
                )
                ExposedDropdownMenu(
                    expanded = currencyMenuExpanded,
                    onDismissRequest = { currencyMenuExpanded = false },
                ) {
                    Currency.SUPPORTED.forEach { option ->
                        DropdownMenuItem(
                            text = { Text("${option.code} — ${option.displayName}") },
                            onClick = {
                                viewModel.setPrimaryCurrency(option)
                                currencyMenuExpanded = false
                            },
                        )
                    }
                }
            }
        }

        SettingToggleRow(
            title = "Enable online currency conversion",
            description = "Look up exchange rates online to convert foreign amounts " +
                "to your primary currency. This is the only feature that uses the " +
                "network, and it is off by default.",
            checked = settings.onlineConversionEnabled,
            onCheckedChange = viewModel::onOnlineConversionToggle,
            testTag = "toggle-online-conversion",
        )

        if (settings.multiCurrencyEnabled && !settings.onlineConversionEnabled) {
            Text(
                "With online conversion off, exchange rates cannot be fetched: " +
                    "foreign-currency expenses are saved in their original currency " +
                    "and stay out of dashboard totals until you enter a rate " +
                    "manually or enable this option.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            onClick = onBack,
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp),
        ) { Text("Back", style = MaterialTheme.typography.titleMedium) }
    }

    // FR-21: the disclosure is a hard gate, not an FYI — "Enable" is the
    // only path that turns the setting on.
    if (viewModel.disclosurePending) {
        AlertDialog(
            modifier = Modifier.testTag("network-disclosure-dialog"),
            onDismissRequest = viewModel::dismissDisclosure,
            title = { Text("What leaves your device") },
            text = { Text(SettingsViewModel.NETWORK_DISCLOSURE) },
            confirmButton = {
                TextButton(
                    onClick = viewModel::acknowledgeDisclosure,
                    modifier = Modifier.testTag("disclosure-accept"),
                ) { Text("I understand — enable") }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissDisclosure) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(16.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag),
        )
    }
}
