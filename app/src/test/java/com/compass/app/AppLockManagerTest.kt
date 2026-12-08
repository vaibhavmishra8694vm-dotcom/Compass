package com.compass.app

import com.compass.app.data.AppLockScope
import com.compass.app.data.AppLockTimeout
import com.compass.app.data.ScreenshotProtection
import com.compass.app.utils.AppLockManager
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppLockManagerTest {

    @Test
    fun `cold start locks only when appLockEnabled is true`() {
        val disabled = AppLockManager.onColdStart(appLockEnabled = false)
        assertFalse(disabled.isLocked)
        assertFalse(AppLockManager.shouldAutoPrompt(disabled))

        val enabled = AppLockManager.onColdStart(appLockEnabled = true)
        assertTrue(enabled.isLocked)
        assertTrue(AppLockManager.shouldAutoPrompt(enabled))
    }

    @Test
    fun `backgrounded with IMMEDIATELY locks immediately without configuration change`() {
        val unlocked = AppLockManager.onUnlocked(AppLockManager.onColdStart(true))
        assertFalse(unlocked.isLocked)

        // Screen rotation / configuration change must never lock
        val afterRotation = AppLockManager.onBackgrounded(
            state = unlocked,
            appLockEnabled = true,
            timeout = AppLockTimeout.IMMEDIATELY,
            nowElapsedMs = 1_000L,
            isBiometricPromptInFlight = false,
            isChangingConfigurations = true,
        )
        assertFalse(afterRotation.isLocked)

        // Real backgrounding with IMMEDIATELY locks right away
        val afterRealBg = AppLockManager.onBackgrounded(
            state = unlocked,
            appLockEnabled = true,
            timeout = AppLockTimeout.IMMEDIATELY,
            nowElapsedMs = 2_000L,
            isBiometricPromptInFlight = false,
            isChangingConfigurations = false,
        )
        assertTrue(afterRealBg.isLocked)
        assertTrue(AppLockManager.shouldAutoPrompt(afterRealBg))
    }

    @Test
    fun `timeout options 30s 1min and 5min enforce strictly greater elapsed durations`() {
        val unlocked = AppLockManager.onUnlocked(AppLockManager.onColdStart(true))

        val timeouts = listOf(
            AppLockTimeout.SECONDS_30 to 30_000L,
            AppLockTimeout.MINUTE_1 to 60_000L,
            AppLockTimeout.MINUTES_5 to 300_000L,
        )

        for ((timeout, limitMs) in timeouts) {
            val bg = AppLockManager.onBackgrounded(
                state = unlocked,
                appLockEnabled = true,
                timeout = timeout,
                nowElapsedMs = 10_000L,
            )
            assertFalse(bg.isLocked)

            // Exactly at limit -> remains unlocked
            val atLimit = AppLockManager.onForegrounded(
                state = bg,
                appLockEnabled = true,
                timeout = timeout,
                nowElapsedMs = 10_000L + limitMs,
            )
            assertFalse("Timeout $timeout should stay unlocked at exact boundary", atLimit.isLocked)

            // 1 ms past limit -> locks
            val pastLimit = AppLockManager.onForegrounded(
                state = bg,
                appLockEnabled = true,
                timeout = timeout,
                nowElapsedMs = 10_000L + limitMs + 1L,
            )
            assertTrue("Timeout $timeout should lock after exceeding boundary", pastLimit.isLocked)
        }
    }

    @Test
    fun `in-flight biometric prompt does not trigger background re-lock`() {
        val locked = AppLockManager.onColdStart(true)
        val unlocked = AppLockManager.onUnlocked(locked)

        val bgDuringPrompt = AppLockManager.onBackgrounded(
            state = unlocked,
            appLockEnabled = true,
            timeout = AppLockTimeout.IMMEDIATELY,
            nowElapsedMs = 5_000L,
            isBiometricPromptInFlight = true,
        )
        assertFalse(bgDuringPrompt.isLocked)
    }

    @Test
    fun `markPromptTriggered prevents re-prompting for the same lock generation`() {
        val locked = AppLockManager.onColdStart(true)
        assertTrue(AppLockManager.shouldAutoPrompt(locked))

        val prompted = AppLockManager.markPromptTriggered(locked)
        assertTrue(prompted.isLocked)
        assertFalse(AppLockManager.shouldAutoPrompt(prompted))

        // Unlocking and relocking increments generation, enabling auto-prompt again
        val unlocked = AppLockManager.onUnlocked(prompted)
        val relocked = AppLockManager.onBackgrounded(
            state = unlocked,
            appLockEnabled = true,
            timeout = AppLockTimeout.IMMEDIATELY,
            nowElapsedMs = 1_000L,
        )
        assertTrue(AppLockManager.shouldAutoPrompt(relocked))
    }

    @Test
    fun `app lock scopes distinguish full lock vs places and sharing lock`() {
        assertTrue(AppLockManager.isFullAppLocked(true, AppLockScope.ENTIRE_APP, true))
        assertFalse(AppLockManager.isFullAppLocked(true, AppLockScope.PLACES_AND_SHARING, true))

        assertTrue(AppLockManager.isPlacesLocked(true, true))
        assertTrue(AppLockManager.isShareLocked(true, true))
        assertFalse(AppLockManager.isPlacesLocked(true, false))
        assertFalse(AppLockManager.isShareLocked(false, true))
    }

    @Test
    fun `screenshot protection policy protects sensitive surfaces, entire app, and lock screen`() {
        // OFF never protects normal or sensitive, EXCEPT when lock screen is visible
        assertFalse(AppLockManager.shouldApplyFlagSecure(ScreenshotProtection.OFF, false, false))
        assertFalse(AppLockManager.shouldApplyFlagSecure(ScreenshotProtection.OFF, false, true))
        assertTrue(AppLockManager.shouldApplyFlagSecure(ScreenshotProtection.OFF, true, false))

        // SENSITIVE_ONLY protects sensitive surfaces and lock screen, not main compass
        assertFalse(AppLockManager.shouldApplyFlagSecure(ScreenshotProtection.SENSITIVE_ONLY, false, false))
        assertTrue(AppLockManager.shouldApplyFlagSecure(ScreenshotProtection.SENSITIVE_ONLY, false, true))
        assertTrue(AppLockManager.shouldApplyFlagSecure(ScreenshotProtection.SENSITIVE_ONLY, true, false))

        // ENTIRE_APP always protects
        assertTrue(AppLockManager.shouldApplyFlagSecure(ScreenshotProtection.ENTIRE_APP, false, false))
        assertTrue(AppLockManager.shouldApplyFlagSecure(ScreenshotProtection.ENTIRE_APP, false, true))
        assertTrue(AppLockManager.shouldApplyFlagSecure(ScreenshotProtection.ENTIRE_APP, true, false))
    }
}
