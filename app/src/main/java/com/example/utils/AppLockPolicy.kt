package com.example.utils

/**
 * Pure timeout and gating rules for App Lock (cold start and >30 seconds in background).
 */
object AppLockPolicy {

    const val BACKGROUND_LOCK_TIMEOUT_MS = 30_000L

    /**
     * Returns true when the app should launch in a locked state on cold start.
     */
    fun shouldLockOnColdStart(appLockEnabled: Boolean): Boolean = appLockEnabled

    /**
     * Returns true when [appLockEnabled] is on and the app stayed in the background for
     * strictly more than [timeoutMs] (default 30 seconds) before returning to the foreground.
     */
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

    /**
     * Returns true when sensitive app / Places content must remain hidden behind the lock screen.
     */
    fun isLocked(appLockEnabled: Boolean, isUnlocked: Boolean): Boolean =
        appLockEnabled && !isUnlocked
}
