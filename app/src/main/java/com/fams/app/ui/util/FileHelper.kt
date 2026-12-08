package com.fams.app.ui.util

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import com.fams.app.data.offline.NetworkMonitor

object FileHelper {

    private val HTTP_URL_REGEX = Regex(
        "^(https?://)?[a-zA-Z0-9.-]+\\.[a-zA-Z]{2,}(/.*)?$",
        RegexOption.IGNORE_CASE
    )

    fun isValidHttpUrl(url: String): Boolean {
        val trimmed = url.trim()
        if (trimmed.isBlank()) return false
        return (trimmed.startsWith("http://", ignoreCase = true) ||
                trimmed.startsWith("https://", ignoreCase = true)) &&
                HTTP_URL_REGEX.matches(trimmed)
    }

    fun getFileNameFromUri(context: Context, uri: Uri): String {
        var name = ""
        try {
            if (uri.scheme == "content") {
                context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (index != -1) {
                            name = cursor.getString(index) ?: ""
                        }
                    }
                }
            }
        } catch (_: Exception) { }
        if (name.isBlank()) {
            name = uri.lastPathSegment ?: "Attached_File"
        }
        return name
    }

    fun openFileOrUrl(
        context: Context,
        fileUrl: String,
        attachmentType: String = "url",
        mimeType: String = "*/*"
    ) {
        val cleanUrl = fileUrl.trim()
        if (cleanUrl.isBlank()) {
            Toast.makeText(context, "No file attachment or URL provided.", Toast.LENGTH_SHORT).show()
            return
        }

        val isHttp = cleanUrl.startsWith("http://", ignoreCase = true) ||
                cleanUrl.startsWith("https://", ignoreCase = true)

        if (attachmentType == "url" || isHttp) {
            if (!NetworkMonitor.isOnline.value) {
                Toast.makeText(
                    context,
                    "Network offline. Connect to the internet to open external link.",
                    Toast.LENGTH_SHORT
                ).show()
                return
            }

            val targetUrl = if (isHttp) cleanUrl else "https://$cleanUrl"
            try {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(targetUrl))
                context.startActivity(intent)
            } catch (e: ActivityNotFoundException) {
                Toast.makeText(context, "No web browser available to open URL.", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(context, "Unable to open link: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        } else {
            // Local file (content:// or file://)
            try {
                val uri = Uri.parse(cleanUrl)
                val intent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, mimeType)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(intent)
            } catch (e: ActivityNotFoundException) {
                Toast.makeText(context, "No app available on this device to view this file.", Toast.LENGTH_SHORT).show()
            } catch (e: SecurityException) {
                Toast.makeText(context, "Permission error. Local file access expired.", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(context, "Unable to open file: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }
}
