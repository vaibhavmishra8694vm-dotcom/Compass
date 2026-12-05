package com.example.ui.common

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.net.toUri
import com.example.data.CoordinatePrecision
import com.example.utils.AppErrorReporter
import com.example.utils.Formatters

/**
 * Pure intent and clipboard dispatchers for sharing, copying, and opening coordinates in Maps
 * without requesting any network permissions or making any network calls.
 *
 * All coordinate payloads are rounded according to the user's [CoordinatePrecision] setting
 * before leaving the app.
 */
object LocationShareActions {

    private const val DEFAULT_MAPS_LABEL = "My location"

    /** Launches the Android plain-text share chooser with pre-formatted coordinate text. */
    fun sharePlainText(
        context: Context,
        text: String,
        chooserTitle: String,
    ) {
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        val chooser = Intent.createChooser(sendIntent, chooserTitle)
        runCatching { context.startActivity(chooser) }
            .onFailure { err -> AppErrorReporter.recordError("SharePlainText", err) }
    }

    /** Copies [text] to the system clipboard and returns true if the clip was written. */
    fun copyPlainText(
        context: Context,
        clipLabel: String,
        text: String,
    ): Boolean = runCatching {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            ?: return@runCatching false
        clipboard.setPrimaryClip(ClipData.newPlainText(clipLabel, text))
        true
    }.onFailure { err ->
        AppErrorReporter.recordError("CopyPlainText", err)
    }.getOrDefault(false)

    /**
     * Opens the given coordinates in an installed maps app via a `geo:` URI, falling back to a
     * standard HTTPS Maps URL if no `geo:` handler exists, and invoking [onUnavailable] if neither
     * can be launched.
     */
    fun openInMaps(
        context: Context,
        latitude: Double,
        longitude: Double,
        precision: CoordinatePrecision,
        label: String? = null,
        onUnavailable: () -> Unit = {},
    ) {
        val (latStr, lonStr) = Formatters.formatShareCoordinates(latitude, longitude, precision)
        val cleanLabel = label?.trim()?.takeIf { it.isNotEmpty() } ?: DEFAULT_MAPS_LABEL
        val geoUri = "geo:$latStr,$lonStr?q=$latStr,$lonStr(${Uri.encode(cleanLabel)})".toUri()
        val geoIntent = Intent(Intent.ACTION_VIEW, geoUri)
        try {
            context.startActivity(geoIntent)
            return
        } catch (_: ActivityNotFoundException) {
            // Fall through to standard https maps URL
        } catch (err: Exception) {
            AppErrorReporter.recordError("OpenInMapsGeo", err)
        }

        val webUri = "https://www.google.com/maps/search/?api=1&query=$latStr,$lonStr".toUri()
        val webIntent = Intent(Intent.ACTION_VIEW, webUri)
        try {
            context.startActivity(webIntent)
        } catch (err: Exception) {
            AppErrorReporter.recordError("OpenInMapsWeb", err)
            onUnavailable()
        }
    }
}
