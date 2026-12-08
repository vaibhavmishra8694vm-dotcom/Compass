package com.compass.app.utils

import com.compass.app.data.AppLockScope
import com.compass.app.data.AppLockTimeout
import com.compass.app.data.ScreenshotProtection

/**
 * Pure, testable session state for App Lock.
 * Keeps track of whether the app is currently locked, when it was backgrounded,
 * and which lock generation has already triggered an automatic biometric prompt
 * so screen rotation never re-locks or re-prompts.
 */
data class AppLockSessionState(
    val isLocked: Boolean = false,
    val backgroundedAtElapsedMs: Long? = null,
    val lockGeneration: Int = 0,
    val promptedGeneration: Int = -1,
)

/**
 * Pure App Lock manager handling cold start, timeout rules, scope rules,
 * configuration-change safety, and screenshot-protection policy evaluation.
 */
object AppLockManager {

    fun shouldLockOnColdStart(appLockEnabled: Boolean): Boolean = appLockEnabled

    fun onColdStart(appLockEnabled: Boolean): AppLockSessionState =
        if (appLockEnabled) {
            AppLockSessionState(
                isLocked = true,
                backgroundedAtElapsedMs = null,
                lockGeneration = 1,
                promptedGeneration = -1,
            )
        } else {
            AppLockSessionState()
        }

    fun shouldLockAfterBackground(
        appLockEnabled: Boolean,
        backgroundedAtElapsedMs: Long?,
        resumedAtElapsedMs: Long,
        timeout: AppLockTimeout = AppLockTimeout.SECONDS_30,
    ): Boolean {
        if (!appLockEnabled || backgroundedAtElapsedMs == null) return false
        val elapsedMs = resumedAtElapsedMs - backgroundedAtElapsedMs
        return when (timeout) {
            AppLockTimeout.IMMEDIATELY -> elapsedMs >= 0L
            else -> elapsedMs > timeout.durationMs
        }
    }

    fun onBackgrounded(
        state: AppLockSessionState,
        appLockEnabled: Boolean,
        timeout: AppLockTimeout,
        nowElapsedMs: Long,
        isBiometricPromptInFlight: Boolean = false,
        isChangingConfigurations: Boolean = false,
    ): AppLockSessionState {
        if (!appLockEnabled || isBiometricPromptInFlight || isChangingConfigurations) {
            return state
        }
        return if (timeout == AppLockTimeout.IMMEDIATELY) {
            val nextGeneration = if (state.isLocked) state.lockGeneration else state.lockGeneration + 1
            state.copy(
                isLocked = true,
                backgroundedAtElapsedMs = nowElapsedMs,
                lockGeneration = nextGeneration,
            )
        } else {
            state.copy(backgroundedAtElapsedMs = nowElapsedMs)
        }
    }

    fun onForegrounded(
        state: AppLockSessionState,
        appLockEnabled: Boolean,
        timeout: AppLockTimeout,
        nowElapsedMs: Long,
        isBiometricPromptInFlight: Boolean = false,
    ): AppLockSessionState {
        if (isBiometricPromptInFlight) return state
        val shouldLock = shouldLockAfterBackground(
            appLockEnabled = appLockEnabled,
            backgroundedAtElapsedMs = state.backgroundedAtElapsedMs,
            resumedAtElapsedMs = nowElapsedMs,
            timeout = timeout,
        )
        return if (shouldLock) {
            val nextGeneration = if (state.isLocked) state.lockGeneration else state.lockGeneration + 1
            state.copy(
                isLocked = true,
                backgroundedAtElapsedMs = null,
                lockGeneration = nextGeneration,
            )
        } else {
            state.copy(backgroundedAtElapsedMs = null)
        }
    }

    fun onUnlocked(state: AppLockSessionState): AppLockSessionState =
        state.copy(
            isLocked = false,
            backgroundedAtElapsedMs = null,
            promptedGeneration = state.lockGeneration,
        )

    fun onAppLockDisabled(): AppLockSessionState = AppLockSessionState()

    fun onAppLockEnabledAlreadyAuthenticated(state: AppLockSessionState): AppLockSessionState =
        state.copy(
            isLocked = false,
            backgroundedAtElapsedMs = null,
            promptedGeneration = state.lockGeneration,
        )

    fun shouldAutoPrompt(state: AppLockSessionState): Boolean =
        state.isLocked && state.promptedGeneration != state.lockGeneration

    fun markPromptTriggered(state: AppLockSessionState): AppLockSessionState =
        state.copy(promptedGeneration = state.lockGeneration)

    fun isFullAppLocked(
        appLockEnabled: Boolean,
        scope: AppLockScope,
        isLocked: Boolean,
    ): Boolean = appLockEnabled && isLocked && scope == AppLockScope.ENTIRE_APP

    fun isPlacesLocked(
        appLockEnabled: Boolean,
        isLocked: Boolean,
    ): Boolean = appLockEnabled && isLocked

    fun isShareLocked(
        appLockEnabled: Boolean,
        isLocked: Boolean,
    ): Boolean = appLockEnabled && isLocked

    fun shouldApplyFlagSecure(
        protection: ScreenshotProtection,
        isLockScreenVisible: Boolean,
        isSensitiveSurfaceVisible: Boolean,
    ): Boolean {
        if (isLockScreenVisible) return true
        return when (protection) {
            ScreenshotProtection.OFF -> false
            ScreenshotProtection.SENSITIVE_ONLY -> isSensitiveSurfaceVisible
            ScreenshotProtection.ENTIRE_APP -> true
        }
    }
}
