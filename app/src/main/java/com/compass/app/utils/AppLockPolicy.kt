package com.compass.app.utils

import com.compass.app.data.AppLockTimeout

/**
 * Compatibility facade delegating to [AppLockManager] for pure timeout and gating rules.
 */
object AppLockPolicy {

    const val BACKGROUND_LOCK_TIMEOUT_MS = 30_000L

    fun shouldLockOnColdStart(appLockEnabled: Boolean): Boolean =
        AppLockManager.shouldLockOnColdStart(appLockEnabled)

    fun shouldLockAfterBackground(
        appLockEnabled: Boolean,
        backgroundedAtElapsedMs: Long?,
        resumedAtElapsedMs: Long,
        timeoutMs: Long = BACKGROUND_LOCK_TIMEOUT_MS,
    ): Boolean {
        if (!appLockEnabled || backgroundedAtElapsedMs == null) return false
        val elapsedMs = resumedAtElapsedMs - backgroundedAtElapsedMs
        return elapsedMs > timeoutMs
    }

    fun shouldLockAfterBackground(
        appLockEnabled: Boolean,
        backgroundedAtElapsedMs: Long?,
        resumedAtElapsedMs: Long,
        timeout: AppLockTimeout,
    ): Boolean = AppLockManager.shouldLockAfterBackground(
        appLockEnabled = appLockEnabled,
        backgroundedAtElapsedMs = backgroundedAtElapsedMs,
        resumedAtElapsedMs = resumedAtElapsedMs,
        timeout = timeout,
    )

    fun isLocked(appLockEnabled: Boolean, isUnlocked: Boolean): Boolean =
        appLockEnabled && !isUnlocked
}
