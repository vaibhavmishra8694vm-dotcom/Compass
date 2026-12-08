package com.compass.app.utils

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.compass.app.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Unwraps [ContextWrapper] chains safely to locate the hosting [Activity], if any.
 */
fun Context.findActivity(): Activity? {
    var current: Context? = this
    var depth = 0
    while (current is ContextWrapper && depth < 20) {
        if (current is Activity) return current
        current = current.baseContext
        depth++
    }
    return current as? Activity
}

/**
 * Unwraps [ContextWrapper] chains safely to locate the hosting [FragmentActivity], if any.
 */
fun Context.findFragmentActivity(): FragmentActivity? = findActivity() as? FragmentActivity

/**
 * Global in-memory safety net that records caught exceptions from sensor, location, camera,
 * biometric, or widget layers so debug builds can display the last error on screen without
 * needing Logcat and without ever logging coordinates or personal data.
 */
object AppErrorReporter {
    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    fun recordError(layer: String, throwable: Throwable): String {
        val reason = throwable.message
            ?.lineSequence()
            ?.firstOrNull()
            ?.take(160)
            ?.takeIf { it.isNotBlank() }
            ?: "unexpected error"
        val formatted = "$layer: ${throwable::class.java.simpleName}: $reason"
        if (BuildConfig.DEBUG) {
            _lastError.value = formatted
        }
        return formatted
    }

    fun clearError() {
        _lastError.value = null
    }
}

/**
 * On-screen diagnostic banner shown only in [BuildConfig.DEBUG] when a sensor, location,
 * camera, or startup exception is caught by the global safety net.
 */
@Composable
fun DebugErrorBanner(modifier: Modifier = Modifier) {
    if (!BuildConfig.DEBUG) return
    val errorText by AppErrorReporter.lastError.collectAsStateWithLifecycle()
    val currentError = errorText ?: return

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .testTag("debug_error_banner"),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.ErrorOutline,
                contentDescription = null,
            )
            Text(
                text = currentError,
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                modifier = Modifier.weight(1f),
            )
            IconButton(
                onClick = { AppErrorReporter.clearError() },
                modifier = Modifier.testTag("debug_error_dismiss_button"),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = "Dismiss error",
                )
            }
        }
    }
}
