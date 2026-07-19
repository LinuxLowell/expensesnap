package com.expensesnap.app.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat

/**
 * Returns a click action that runs [onGranted] once the camera permission
 * is held, launching the OS permission prompt first if needed; [onDenied]
 * fires when the user refuses. Shared by the home capture button and the
 * dashboard empty-state CTA.
 */
@Composable
fun rememberCameraGuardedAction(
    onGranted: () -> Unit,
    onDenied: () -> Unit,
): () -> Unit {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) onGranted() else onDenied()
    }
    return {
        val hasPermission = ContextCompat.checkSelfPermission(
            context, Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        if (hasPermission) onGranted() else launcher.launch(Manifest.permission.CAMERA)
    }
}

/**
 * Main screen: a single tap on "Capture Receipt" opens the camera directly
 * (FR-1); "Add Manually" opens the cash-expense form (FR-5); "View
 * Dashboard" opens spending totals (FR-13); "Manage Categories" opens
 * category management (FR-10); "About" opens the privacy disclosure
 * (NFR-1). The only thing that can precede the camera is the OS runtime
 * permission prompt on first use.
 */
@Composable
fun HomeScreen(
    onCaptureReceipt: () -> Unit,
    onAddManually: () -> Unit,
    onViewDashboard: () -> Unit,
    onManageCategories: () -> Unit,
    onSettings: () -> Unit = {},
    onAbout: () -> Unit,
) {
    var permissionDenied by remember { mutableStateOf(false) }

    val captureAction = rememberCameraGuardedAction(
        onGranted = onCaptureReceipt,
        onDenied = { permissionDenied = true },
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = "ExpenseSnap",
            style = MaterialTheme.typography.headlineLarge,
        )
        Spacer(Modifier.height(32.dp))
        Button(
            onClick = {
                permissionDenied = false
                captureAction()
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(72.dp),
        ) {
            Text("Capture Receipt", style = MaterialTheme.typography.titleLarge)
        }
        Spacer(Modifier.height(16.dp))
        OutlinedButton(
            onClick = onAddManually,
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp),
        ) {
            Text("Add Manually", style = MaterialTheme.typography.titleMedium)
        }
        Spacer(Modifier.height(16.dp))
        OutlinedButton(
            onClick = onViewDashboard,
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp),
        ) {
            Text("View Dashboard", style = MaterialTheme.typography.titleMedium)
        }
        Spacer(Modifier.height(16.dp))
        TextButton(onClick = onManageCategories) {
            Text("Manage Categories")
        }
        TextButton(onClick = onSettings) {
            Text("Settings")
        }
        TextButton(onClick = onAbout) {
            Text("About & Privacy")
        }
        if (permissionDenied) {
            Spacer(Modifier.height(16.dp))
            Text(
                text = "Camera permission is required to capture receipts. " +
                    "You can still add expenses manually.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}
