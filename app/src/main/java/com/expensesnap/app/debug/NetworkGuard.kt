package com.expensesnap.app.debug

import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.StrictMode

/**
 * NFR-1 enforcement for debug builds: the app must never touch the network.
 *
 * The OS-level guarantee is the absence of the INTERNET permission — any
 * network call would fail with a SecurityException even in release builds.
 * This guard exists on top of that so debug builds fail loudly and
 * attributably (a StrictMode NetworkViolation naming the call site) instead
 * of surfacing as some library's swallowed SecurityException.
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
