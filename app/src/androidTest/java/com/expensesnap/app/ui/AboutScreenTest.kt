package com.expensesnap.app.ui

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AboutScreenTest {

    @get:Rule
    val compose = createComposeRule()

    /** The privacy model is disclosed in plain language with the app version. */
    @Test
    fun aboutScreen_disclosesPrivacyModelAndVersion() {
        compose.setContent { AboutScreen(onBack = {}) }

        compose.onNodeWithText("About ExpenseSnap").assertIsDisplayed()
        compose.onNodeWithText("Your expense data never leaves this device.").assertIsDisplayed()

        val context = ApplicationProvider.getApplicationContext<Context>()
        val version = context.packageManager
            .getPackageInfo(context.packageName, 0).versionName
        compose.onNodeWithText("Version $version").assertIsDisplayed()

        // Key disclosures exist (lower bullets may need a scroll to display).
        compose.onNodeWithText(
            "Receipt photos are read on-device and deleted immediately after " +
                "the details are extracted. No image is ever stored."
        ).assertExists()
        compose.onNodeWithText(
            "Expenses are kept only on this device and are automatically " +
                "deleted after 30 days."
        ).assertExists()
    }

    @Test
    fun backButton_invokesCallback() {
        var backPressed = false
        compose.setContent { AboutScreen(onBack = { backPressed = true }) }

        compose.onNodeWithText("Back").performScrollTo().performClick()

        assertTrue(backPressed)
    }
}
