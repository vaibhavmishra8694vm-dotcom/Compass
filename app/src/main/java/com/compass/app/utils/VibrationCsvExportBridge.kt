package com.compass.app.utils

import android.app.Activity
import android.content.Intent
import android.net.Uri
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Zero-permission CSV export bridge using Android Storage Access Framework
 * (`Intent.ACTION_CREATE_DOCUMENT`) with a fixed 16-bit request code so nested Composables
 * inside `FragmentActivity` never exceed Android's 16-bit requestCode limit.
 */
object VibrationCsvExportBridge {
    const val REQUEST_CODE_EXPORT_CSV = 1005

    private var pendingCsvContent: String? = null
    private var pendingCallback: ((Result<Uri>) -> Unit)? = null

    fun launchCsvExport(
        activity: Activity,
        suggestedFileName: String,
        csvContent: String,
        onResult: (Result<Uri>) -> Unit,
    ) {
        val previous = pendingCallback
        clearPending()
        previous?.invoke(Result.failure(IllegalStateException("CSV export superseded by a new request")))
        pendingCsvContent = csvContent
        pendingCallback = onResult
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "text/csv"
            putExtra(Intent.EXTRA_TITLE, suggestedFileName)
        }
        runCatching {
            @Suppress("DEPRECATION")
            activity.startActivityForResult(intent, REQUEST_CODE_EXPORT_CSV)
        }.onFailure { err ->
            clearPending()
            onResult(Result.failure(err))
        }
    }

    fun onActivityResult(
        activity: Activity,
        requestCode: Int,
        resultCode: Int,
        data: Intent?,
    ): Boolean {
        if (requestCode != REQUEST_CODE_EXPORT_CSV) return false
        val csv = pendingCsvContent
        val callback = pendingCallback
        clearPending()

        val targetUri = data?.data
        if (resultCode != Activity.RESULT_OK || targetUri == null || csv == null) {
            return true
        }

        val resolver = activity.applicationContext.contentResolver
        CoroutineScope(Dispatchers.IO).launch {
            val writeResult = runCatching {
                val stream = resolver.openOutputStream(targetUri)
                    ?: error("Unable to open destination file")
                stream.use { out ->
                    out.write(csv.toByteArray(Charsets.UTF_8))
                    out.flush()
                }
                targetUri
            }.onFailure { err ->
                AppErrorReporter.recordError("VibrationCsvExport", err)
            }
            withContext(Dispatchers.Main) {
                callback?.invoke(writeResult)
            }
        }
        return true
    }

    private fun clearPending() {
        pendingCsvContent = null
        pendingCallback = null
    }
}
