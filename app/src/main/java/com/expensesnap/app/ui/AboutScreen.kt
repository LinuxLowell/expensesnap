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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

/**
 * Privacy disclosure screen (NFR-1/NFR-8 transparency): states plainly that
 * expense data never leaves the device and how data is handled, including
 * the one optional, off-by-default network feature (FR-21 exchange-rate
 * lookups). Static text only — the guarantees themselves are enforced by
 * the opt-in gating in Settings, FR-12's image deletion, and the 30-day
 * purge worker.
 */
@Composable
fun AboutScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val versionName = remember {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "?"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp)
            .testTag("about-screen"),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("About ExpenseSnap", style = MaterialTheme.typography.headlineMedium)
        Text(
            text = "Version $versionName",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Text("Your privacy", style = MaterialTheme.typography.titleMedium)
        Text(
            text = "Your expense data never leaves this device.",
            style = MaterialTheme.typography.bodyLarge,
        )
        PrivacyPoint(
            "ExpenseSnap makes no network connections unless you opt in to " +
                "online currency conversion in Settings (off by default). Even " +
                "then, only currency codes and a date are sent to look up an " +
                "exchange rate — never your receipts, amounts, vendors, or " +
                "anything else."
        )
        PrivacyPoint(
            "Receipt photos are read on-device and deleted immediately after " +
                "the details are extracted. No image is ever stored."
        )
        PrivacyPoint(
            "Expenses are kept only on this device and are automatically " +
                "deleted after 30 days."
        )
        PrivacyPoint("No account, no sign-in, no analytics, and no tracking of any kind.")
        PrivacyPoint(
            "ExpenseSnap is open source under the MIT license, so anyone can " +
                "verify these claims in the code."
        )

        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            onClick = onBack,
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp),
        ) {
            Text("Back", style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
private fun PrivacyPoint(text: String) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Text("•", style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.width(8.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}
