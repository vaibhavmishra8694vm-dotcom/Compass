package com.compass.app.ui.common

import androidx.activity.compose.BackHandler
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.window.DialogProperties
import com.compass.app.R
import com.compass.app.utils.findFragmentActivity

/**
 * Full-screen Material 3 Lock screen rendered on top of protected content when App Lock is required.
 * Intercepts Back navigation via [BackHandler], avoids re-prompting on screen rotation via
 * [shouldAutoPrompt] + [onAutoPromptConsumed], and stays locked on failed or cancelled attempts.
 */
@Composable
fun AppLockGateScreen(
    onPromptActiveChanged: (Boolean) -> Unit,
    onUnlocked: () -> Unit,
    modifier: Modifier = Modifier,
    shouldAutoPrompt: Boolean = true,
    onAutoPromptConsumed: () -> Unit = {},
    screenTitle: String = stringResource(R.string.app_lock_screen_title),
    screenSubtitle: String = stringResource(R.string.app_lock_screen_subtitle),
    consumeBackNavigation: Boolean = true,
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findFragmentActivity() }
    val isDarkTheme = MaterialTheme.colorScheme.background.luminance() < 0.5f
    var authError by remember { mutableStateOf<String?>(null) }

    val promptTitle = stringResource(R.string.app_lock_prompt_title)
    val promptSubtitle = stringResource(R.string.app_lock_prompt_subtitle)
    val unavailableMessage = stringResource(R.string.app_lock_error_unavailable)
    val cancelledMessage = stringResource(R.string.app_lock_cancelled_message)

    if (consumeBackNavigation) {
        BackHandler(enabled = true) {
            // Intentionally block Back press so locked state cannot be bypassed
        }
    }

    fun triggerPrompt() {
        authError = null
        if (activity == null) {
            onPromptActiveChanged(false)
            authError = unavailableMessage
            return
        }
        if (!canAuthenticateAppLock(context)) {
            // If user removed system screen lock after enabling App Lock, unlock so user isn't trapped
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
            onCancelled = { authError = cancelledMessage },
            onUnavailable = { onUnlocked() },
            onError = { message -> authError = message },
        )
    }

    LaunchedEffect(activity, shouldAutoPrompt) {
        if (shouldAutoPrompt && activity != null) {
            onAutoPromptConsumed()
            triggerPrompt()
        }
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
                        text = screenTitle,
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                    )

                    Text(
                        text = screenSubtitle,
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
                            modifier = Modifier.testTag("app_lock_error_text"),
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

/**
 * Dialog shown when the user tries to turn on App Lock on a device with no PIN, pattern,
 * password, or biometric credential enrolled. Explains how to configure one and provides a direct
 * button to system Security Settings while keeping App Lock OFF.
 */
@Composable
fun NoScreenLockDialog(
    onOpenSecuritySettings: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(securePolicy = LocalSecureFlagPolicy.current),
        title = {
            Text(text = stringResource(R.string.no_screen_lock_dialog_title))
        },
        text = {
            Text(text = stringResource(R.string.no_screen_lock_dialog_message))
        },
        confirmButton = {
            Button(
                onClick = onOpenSecuritySettings,
                shape = CircleShape,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("open_security_settings_button"),
            ) {
                Text(text = stringResource(R.string.open_security_settings_button))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.minimumInteractiveComponentSize(),
            ) {
                Text(text = stringResource(R.string.dialog_cancel))
            }
        },
        modifier = Modifier.testTag("no_screen_lock_dialog"),
    )
}
