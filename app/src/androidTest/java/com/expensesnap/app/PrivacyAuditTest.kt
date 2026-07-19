package com.expensesnap.app

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.expensesnap.app.viewmodel.SettingsViewModel
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * NFR-1: mechanical verification of the installed APK's network posture —
 * after the full dependency tree is merged.
 *
 * Since FR-21 the app holds INTERNET for exactly one opt-in feature
 * (exchange-rate lookups), so the audit is no longer "no network
 * permission" but: no network permission beyond INTERNET itself, and no
 * network behavior unless the user's off-by-default opt-ins say so. The
 * behavioral half is covered by the JVM tests on CurrencyConverter (toggle
 * off -> zero API calls) plus the seams asserted here.
 */
@RunWith(AndroidJUnit4::class)
class PrivacyAuditTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()

    /**
     * The merged manifest's network posture must be exactly: INTERNET and
     * nothing else network-related. In particular no ACCESS_NETWORK_STATE —
     * the app must not even observe connectivity (rate lookups just fail
     * gracefully offline) — and nothing a transitive dependency sneaked in,
     * which the source manifest alone cannot prove. (Non-network
     * permissions like WorkManager's WAKE_LOCK are out of scope here, as
     * they were for the v1 audit.)
     */
    @Test
    fun mergedManifest_holdsInternetAndNoOtherNetworkPermission() {
        val info = context.packageManager.getPackageInfo(
            context.packageName,
            PackageManager.GET_PERMISSIONS,
        )
        val requested = info.requestedPermissions?.toList().orEmpty()

        assertTrue(requested.contains(Manifest.permission.INTERNET))
        assertFalse(requested.contains(Manifest.permission.ACCESS_NETWORK_STATE))
        assertFalse(requested.contains(Manifest.permission.ACCESS_WIFI_STATE))
        assertFalse(requested.contains(Manifest.permission.CHANGE_NETWORK_STATE))
        assertFalse(requested.contains(Manifest.permission.CHANGE_WIFI_STATE))
        assertFalse(requested.contains(Manifest.permission.BLUETOOTH))
        assertFalse(requested.contains(Manifest.permission.NFC))
    }

    /**
     * The network opt-ins must be OFF on a fresh install — the defaults ARE
     * the privacy guarantee for users who never touch Settings.
     */
    @Test
    fun freshInstall_defaultsToNoNetworkFeatures() {
        val app = context.applicationContext as ExpenseSnapApplication
        val settings = app.settingsRepository.settings.value
        assertFalse(
            "online conversion must be off by default",
            settings.onlineConversionEnabled,
        )
        assertFalse(
            "multi-currency must be off by default",
            settings.multiCurrencyEnabled,
        )
    }

    /**
     * The FR-21 disclosure must plainly name what is transmitted and what
     * never is — this is the text the user must acknowledge before the
     * online toggle can turn on.
     */
    @Test
    fun networkDisclosure_namesExactlyWhatLeavesTheDevice() {
        val disclosure = SettingsViewModel.NETWORK_DISCLOSURE
        assertTrue(disclosure.contains("currency codes"))
        assertTrue(disclosure.contains("transaction date"))
        assertTrue(disclosure.contains("No receipt data"))
    }
}
