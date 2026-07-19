package com.expensesnap.app.debug

import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.StrictMode

/**
 * NFR-1 enforcement for debug builds. Since FR-21 the app holds the
 * INTERNET permission for one purpose — opt-in exchange-rate lookups, which
 * run on a background dispatcher — so this guard can no longer promise
 * "no network ever". What it still enforces loudly in debug builds:
 *
 *  - No network on the MAIN thread, ever (penaltyDeathOnNetwork): the rate
 *    client is IO-dispatched, so any main-thread violation is a bug.
 *  - Every socket the process opens is logged (UntaggedSocketViolation /
 *    CleartextNetworkViolation), so the network audit can grep logcat and
 *    verify the ONLY connections are the rate lookups the user opted into.
 */
object NetworkGuard {

    /**
     * Installs the guard. No-op in release builds (checked via
     * [ApplicationInfo.FLAG_DEBUGGABLE]; BuildConfig generation is disabled
     * in this project).
     */
    fun install(context: Context) {
        val debuggable =
            context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
        if (!debuggable) return

        // Thread policy: detect network use and kill the process on
        // violation. Applies to the thread that calls install() — the main
        // thread, when called from Application.onCreate().
        StrictMode.setThreadPolicy(
            StrictMode.ThreadPolicy.Builder(StrictMode.getThreadPolicy())
                .detectNetwork()
                .penaltyLog()
                .penaltyDeathOnNetwork()
                .build()
        )

        // VM policy: process-wide backstop for network use on background
        // threads, which the thread policy above cannot see. Any socket a
        // library opens is untagged and triggers an UntaggedSocketViolation
        // in logcat, which the Phase 10 audit greps for.
        StrictMode.setVmPolicy(
            StrictMode.VmPolicy.Builder(StrictMode.getVmPolicy())
                .detectUntaggedSockets()
                .detectCleartextNetwork()
                .penaltyLog()
                .build()
        )
    }
}
