package com.compass.app.ui.common

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.window.SecureFlagPolicy
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.compass.app.R
import com.compass.app.utils.AppErrorReporter

/**
 * CompositionLocal propagating the active [SecureFlagPolicy] to every Compose
 * ModalBottomSheet, Dialog, and Popup window so FLAG_SECURE applies across all layers.
 */
val LocalSecureFlagPolicy = compositionLocalOf { SecureFlagPolicy.SecureOn }

private const val ALLOWED_AUTHENTICATORS_API30 =
    BiometricManager.Authenticators.BIOMETRIC_WEAK or
        BiometricManager.Authenticators.DEVICE_CREDENTIAL

/**
 * Small 16-bit request code (< 65535) for legacy device credential fallback on API 24-29.
 */
const val REQUEST_CODE_CONFIRM_CREDENTIAL = 1003

/**
 * Bridges legacy `KeyguardManager.createConfirmDeviceCredentialIntent` results on API 24-29
 * via MainActivity.onActivityResult without using `rememberLauncherForActivityResult` inside
 * nested composables on FragmentActivity.
 */
object DeviceCredentialBridge {
    private var pendingCallback: ((Boolean) -> Unit)? = null

    fun onActivityResult(requestCode: Int, resultCode: Int): Boolean {
        if (requestCode != REQUEST_CODE_CONFIRM_CREDENTIAL) return false
        val callback = pendingCallback
        pendingCallback = null
        callback?.invoke(resultCode == Activity.RESULT_OK)
        return true
    }

    @Suppress("DEPRECATION")
    fun launchConfirmCredential(
        activity: FragmentActivity,
        title: String,
        subtitle: String,
        onPromptActiveChanged: (Boolean) -> Unit,
        onSuccess: () -> Unit,
        onCancelled: () -> Unit,
        onUnavailable: () -> Unit,
    ) {
        val keyguardManager = runCatching {
            activity.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        }.getOrNull()
        if (keyguardManager == null || !runCatching { keyguardManager.isDeviceSecure }.getOrDefault(false)) {
            onPromptActiveChanged(false)
            onUnavailable()
            return
        }
        val intent = runCatching {
            keyguardManager.createConfirmDeviceCredentialIntent(title, subtitle)
        }.onFailure { err ->
            AppErrorReporter.recordError("ConfirmCredentialIntent", err)
        }.getOrNull()

        if (intent == null || activity.isFinishing || activity.isDestroyed) {
            onPromptActiveChanged(false)
            onUnavailable()
            return
        }

        onPromptActiveChanged(true)
        pendingCallback = { succeeded ->
            onPromptActiveChanged(false)
            if (succeeded) {
                onSuccess()
            } else {
                onCancelled()
            }
        }
        runCatching {
            activity.startActivityForResult(intent, REQUEST_CODE_CONFIRM_CREDENTIAL)
        }.onFailure { err ->
            AppErrorReporter.recordError("ConfirmCredentialStart", err)
            pendingCallback = null
            onPromptActiveChanged(false)
            onUnavailable()
        }
    }
}

private fun isDeviceSecure(context: Context): Boolean = runCatching {
    val km = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
    km?.isDeviceSecure == true
}.getOrDefault(false)

private fun isBiometricWeakAvailable(context: Context): Boolean = runCatching {
    BiometricManager.from(context).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) ==
        BiometricManager.BIOMETRIC_SUCCESS
}.getOrDefault(false)

/**
 * Returns true if the device has biometrics or a screen lock (PIN/pattern/password) enrolled.
 * Uses [BiometricManager.Authenticators.BIOMETRIC_WEAK] + [BiometricManager.Authenticators.DEVICE_CREDENTIAL]
 * on API 30+, and falls back to [BiometricManager.Authenticators.BIOMETRIC_WEAK] or
 * [KeyguardManager.isDeviceSecure] on API 24-29.
 */
fun canAuthenticateAppLock(context: Context): Boolean = runCatching {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        BiometricManager.from(context).canAuthenticate(ALLOWED_AUTHENTICATORS_API30) ==
            BiometricManager.BIOMETRIC_SUCCESS
    } else {
        isBiometricWeakAvailable(context) || isDeviceSecure(context)
    }
}.onFailure { err ->
    AppErrorReporter.recordError("Biometric", err)
}.getOrDefault(false)

/**
 * Launches AndroidX [BiometricPrompt] (or Keyguard credential confirmation on API 24-29 when
 * biometrics are unavailable or user selects screen-lock fallback).
 *
 * Cancellation or failed attempts NEVER call [onSuccess]; they call [onCancelled] / [onError] so
 * locked surfaces stay locked until valid authentication succeeds.
 */
fun promptBiometricUnlock(
    activity: FragmentActivity,
    title: String,
    subtitle: String,
    unavailableMessage: String,
    onPromptActiveChanged: (Boolean) -> Unit,
    onSuccess: () -> Unit,
    onCancelled: () -> Unit = {},
    onUnavailable: () -> Unit = {},
    onError: (String) -> Unit,
) {
    if (!canAuthenticateAppLock(activity)) {
        onPromptActiveChanged(false)
        onUnavailable()
        return
    }

    val useDeviceCredLabel = activity.getString(R.string.app_lock_use_device_credential)

    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R && !isBiometricWeakAvailable(activity)) {
        DeviceCredentialBridge.launchConfirmCredential(
            activity = activity,
            title = title,
            subtitle = subtitle,
            onPromptActiveChanged = onPromptActiveChanged,
            onSuccess = onSuccess,
            onCancelled = onCancelled,
            onUnavailable = onUnavailable,
        )
        return
    }

    val executor = ContextCompat.getMainExecutor(activity)
    onPromptActiveChanged(true)

    val callback = object : BiometricPrompt.AuthenticationCallback() {
        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
            super.onAuthenticationSucceeded(result)
            onPromptActiveChanged(false)
            onSuccess()
        }

        override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
            super.onAuthenticationError(errorCode, errString)
            onPromptActiveChanged(false)
            when (errorCode) {
                BiometricPrompt.ERROR_NEGATIVE_BUTTON -> {
                    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R && isDeviceSecure(activity)) {
                        DeviceCredentialBridge.launchConfirmCredential(
                            activity = activity,
                            title = title,
                            subtitle = subtitle,
                            onPromptActiveChanged = onPromptActiveChanged,
                            onSuccess = onSuccess,
                            onCancelled = onCancelled,
                            onUnavailable = onUnavailable,
                        )
                    } else {
                        onCancelled()
                    }
                }

                BiometricPrompt.ERROR_HW_NOT_PRESENT,
                BiometricPrompt.ERROR_HW_UNAVAILABLE,
                BiometricPrompt.ERROR_NO_BIOMETRICS,
                BiometricPrompt.ERROR_NO_DEVICE_CREDENTIAL,
                BiometricPrompt.ERROR_SECURITY_UPDATE_REQUIRED,
                -> {
                    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R && isDeviceSecure(activity)) {
                        DeviceCredentialBridge.launchConfirmCredential(
                            activity = activity,
                            title = title,
                            subtitle = subtitle,
                            onPromptActiveChanged = onPromptActiveChanged,
                            onSuccess = onSuccess,
                            onCancelled = onCancelled,
                            onUnavailable = onUnavailable,
                        )
                    } else {
                        onUnavailable()
                    }
                }

                BiometricPrompt.ERROR_USER_CANCELED,
                BiometricPrompt.ERROR_CANCELED,
                -> {
                    onCancelled()
                }

                else -> {
                    onError(errString.toString().ifBlank { unavailableMessage })
                }
            }
        }
    }

    runCatching {
        val builder = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            builder.setAllowedAuthenticators(ALLOWED_AUTHENTICATORS_API30)
        } else {
            builder
                .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK)
                .setNegativeButtonText(useDeviceCredLabel)
        }
        BiometricPrompt(activity, executor, callback).authenticate(builder.build())
    }.onFailure { err ->
        AppErrorReporter.recordError("BiometricPrompt", err)
        onPromptActiveChanged(false)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R && isDeviceSecure(activity)) {
            DeviceCredentialBridge.launchConfirmCredential(
                activity = activity,
                title = title,
                subtitle = subtitle,
                onPromptActiveChanged = onPromptActiveChanged,
                onSuccess = onSuccess,
                onCancelled = onCancelled,
                onUnavailable = onUnavailable,
            )
        } else {
            onError(unavailableMessage)
        }
    }
}

/**
 * Opens Android Security Settings (or falls back to general Settings) so the user can enroll
 * a PIN, pattern, password, or biometric credential for App Lock.
 */
fun openSystemSecuritySettings(context: Context) {
    val securityIntent = Intent(Settings.ACTION_SECURITY_SETTINGS).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    val launched = runCatching {
        context.startActivity(securityIntent)
        true
    }.onFailure { err ->
        AppErrorReporter.recordError("SecuritySettingsIntent", err)
    }.getOrDefault(false)
    if (!launched) {
        val fallbackIntent = Intent(Settings.ACTION_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(fallbackIntent) }
            .onFailure { err -> AppErrorReporter.recordError("FallbackSettingsIntent", err) }
    }
}
