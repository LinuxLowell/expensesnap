package com.expensesnap.app

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.net.InetSocketAddress
import java.net.Socket
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * NFR-1: mechanical verification that the installed APK — after the full
 * dependency tree is merged — cannot reach the network.
 */
@RunWith(AndroidJUnit4::class)
class PrivacyAuditTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()

    /**
     * The merged manifest must request no network-related permission. This
     * catches a transitive dependency sneaking one in, which the source
     * manifest alone cannot prove.
     */
    @Test
    fun mergedManifest_requestsNoNetworkPermissions() {
        val info = context.packageManager.getPackageInfo(
            context.packageName,
            PackageManager.GET_PERMISSIONS,
        )
        val requested = info.requestedPermissions?.toList().orEmpty()

        assertFalse(requested.contains(Manifest.permission.INTERNET))
        assertFalse(requested.contains(Manifest.permission.ACCESS_NETWORK_STATE))
        assertFalse(requested.contains(Manifest.permission.ACCESS_WIFI_STATE))
        assertFalse(requested.contains(Manifest.permission.CHANGE_NETWORK_STATE))
    }

    /**
     * An actual socket attempt from the app's uid must be denied by the OS.
     * Targets localhost so nothing could leave the device even if the
     * assertion were wrong; without INTERNET the app's uid is not in the
     * inet group, so socket creation fails with EPERM/EACCES before any
     * connection logic runs (a listening port is not needed, and a plain
     * "connection refused" would fail the message assertion).
     */
    @Test
    fun socketConnect_isDeniedByMissingInternetPermission() {
        val failure = runCatching {
            Socket().use { socket ->
                socket.connect(InetSocketAddress("127.0.0.1", 80), 2_000)
            }
        }.exceptionOrNull()

        assertNotNull("Socket connect unexpectedly succeeded", failure)
        val message = failure!!.message.orEmpty()
        assertTrue(
            "Expected a permission denial, got: $failure",
            failure is SecurityException ||
                message.contains("EACCES") ||
                message.contains("EPERM") ||
                message.contains("Permission denied") ||
                message.contains("Operation not permitted"),
        )
    }
}
