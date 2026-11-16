package com.example.ui.components

import android.content.Context
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.example.R
import com.example.utils.AppErrorReporter
import com.example.utils.findFragmentActivity

private const val ALLOWED_AUTHENTICATORS =
    BiometricManager.Authenticators.BIOMETRIC_WEAK or
        BiometricManager.Authenticators.DEVICE_CREDENTIAL

/**
 * Returns true if the device has biometrics or a PIN/pattern/password enrolled for App Lock.
 * Wrapped in [runCatching] so vendor-specific BiometricManager implementations never crash.
 */
fun canAuthenticateAppLock(context: Context): Boolean = runCatching {
    val result = BiometricManager.from(context).canAuthenticate(ALLOWED_AUTHENTICATORS)
    result == BiometricManager.BIOMETRIC_SUCCESS
}.onFailure { err ->
    AppErrorReporter.recordError("Biometric", err)
}.getOrDefault(false)

/**
 * Launches AndroidX [BiometricPrompt] allowing biometric or device credential (PIN/pattern/password).
 * Note: negativeButtonText must NOT be set when DEVICE_CREDENTIAL is included.
 * If the device lacks biometric hardware or enrolled credentials, or if starting the prompt throws,
 * [onSkipLock] is invoked so the lock never blocks opening the app.
 */
fun promptBiometricUnlock(
    activity: FragmentActivity,
    title: String,
    subtitle: String,
    unavailableMessage: String,
    onPromptActiveChanged: (Boolean) -> Unit,
    onSuccess: () -> Unit,
    onSkipLock: () -> Unit = onSuccess,
    onError: (String) -> Unit,
) {
    if (!canAuthenticateAppLock(activity)) {
        onPromptActiveChanged(false)
        onSkipLock()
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
                BiometricPrompt.ERROR_HW_NOT_PRESENT,
                BiometricPrompt.ERROR_HW_UNAVAILABLE,
                BiometricPrompt.ERROR_NO_BIOMETRICS,
                BiometricPrompt.ERROR_NO_DEVICE_CREDENTIAL,
                BiometricPrompt.ERROR_SECURITY_UPDATE_REQUIRED,
                -> {
                    // Device has no usable biometrics or screen lock; skip app lock instead of trapping user
                    onSkipLock()
                }

                BiometricPrompt.ERROR_USER_CANCELED,
                BiometricPrompt.ERROR_NEGATIVE_BUTTON,
                BiometricPrompt.ERROR_CANCELED,
                -> Unit

                else -> {
                    onError(errString.toString().ifBlank { unavailableMessage })
                }
            }
        }
    }

    runCatching {
        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setAllowedAuthenticators(ALLOWED_AUTHENTICATORS)
            .build()
        BiometricPrompt(activity, executor, callback).authenticate(promptInfo)
    }.onFailure { err ->
        AppErrorReporter.recordError("BiometricPrompt", err)
        onPromptActiveChanged(false)
        // Never block opening the app if BiometricPrompt throws at startup
        onSkipLock()
    }
}

/**
 * Full-screen Material 3 gate rendered when App Lock is enabled and authentication is required.
 */
@Composable
fun AppLockGateScreen(
    onPromptActiveChanged: (Boolean) -> Unit,
    onUnlocked: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findFragmentActivity() }
    val isDarkTheme = MaterialTheme.colorScheme.background.luminance() < 0.5f
    var authError by remember { mutableStateOf<String?>(null) }

    val promptTitle = stringResource(R.string.app_lock_prompt_title)
    val promptSubtitle = stringResource(R.string.app_lock_prompt_subtitle)
    val unavailableMessage = stringResource(R.string.app_lock_error_unavailable)

    fun triggerPrompt() {
        authError = null
        if (activity == null || !canAuthenticateAppLock(context)) {
            onPromptActiveChanged(false)
            onUnlocked()
            return
        }
        promptBiometricUnlock(
            activity = activity,
            title = promptTitle,
            subtitle = promptSubtitle,
            unavailableMessage = unavailableMessage,
            onPromptActiveChanged = onPromptActiveChanged,
            onSuccess = onUnlocked,
            onSkipLock = onUnlocked,
            onError = { message -> authError = message },
        )
    }

    LaunchedEffect(activity) {
        triggerPrompt()
    }

    Surface(
        modifier = modifier
            .fillMaxSize()
            .testTag("app_lock_screen"),
        color = MaterialTheme.colorScheme.background,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 420.dp),
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = if (isDarkTheme) 0.dp else 3.dp,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(30.dp),
                        )
                    }

                    Text(
                        text = stringResource(R.string.app_lock_screen_title),
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                    )

                    Text(
                        text = stringResource(R.string.app_lock_screen_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )

                    val currentError = authError
                    if (!currentError.isNullOrBlank()) {
                        Text(
                            text = currentError,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            textAlign = TextAlign.Center,
                        )
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    Button(
                        onClick = { triggerPrompt() },
                        shape = CircleShape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("app_lock_unlock_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Fingerprint,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.size(8.dp))
                        Text(text = stringResource(R.string.app_lock_unlock_button))
                    }
                }
            }
        }
    }
}
