package com.fams.app.ui.components

import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.fams.app.data.offline.NetworkMonitor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

@Composable
fun PdfViewerDialog(
    url: String,
    fileName: String,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var retryCount by remember(url) { mutableIntStateOf(0) }
    var downloadedFile by remember(url) { mutableStateOf<File?>(null) }
    var isLoading by remember(url) { mutableStateOf(true) }
    var errorMessage by remember(url) { mutableStateOf<String?>(null) }
    var pageIndex by remember(url) { mutableIntStateOf(0) }
    var pageCount by remember(url) { mutableIntStateOf(0) }
    var renderedPage by remember(url) { mutableStateOf<Bitmap?>(null) }
    var renderer by remember(url) { mutableStateOf<PdfRenderer?>(null) }
    var descriptor by remember(url) { mutableStateOf<ParcelFileDescriptor?>(null) }

    LaunchedEffect(url, retryCount) {
        renderer?.close()
        descriptor?.close()
        renderer = null
        descriptor = null
        renderedPage?.recycle()
        renderedPage = null
        pageCount = 0
        pageIndex = 0

        if (!NetworkMonitor.isOnline.value) {
            isLoading = false
            errorMessage = "Connect to the internet to open this PDF."
            return@LaunchedEffect
        }

        isLoading = true
        errorMessage = null
        downloadedFile = withContext(Dispatchers.IO) {
            downloadPdf(context.cacheDir, url)
        }.onFailure {
            errorMessage = it.message ?: "Unable to open this PDF."
        }.getOrNull()
        isLoading = false
    }

    LaunchedEffect(downloadedFile) {
        val file = downloadedFile ?: return@LaunchedEffect
        val result = withContext(Dispatchers.IO) {
            runCatching {
                val fileDescriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
                val pdfRenderer = PdfRenderer(fileDescriptor)
                fileDescriptor to pdfRenderer
            }
        }
        result.onSuccess { (fileDescriptor, pdfRenderer) ->
            descriptor = fileDescriptor
            renderer = pdfRenderer
            pageCount = pdfRenderer.pageCount
        }.onFailure {
            errorMessage = "The PDF could not be rendered: ${it.message ?: "unsupported document"}"
            isLoading = false
        }
    }

    LaunchedEffect(renderer, pageIndex) {
        val pdfRenderer = renderer ?: return@LaunchedEffect
        val newPage = withContext(Dispatchers.IO) {
            runCatching {
                if (pageIndex !in 0 until pdfRenderer.pageCount) return@runCatching null
                pdfRenderer.openPage(pageIndex).use { page ->
                    val maxWidth = 1600
                    val maxHeight = 2200
                    val scale = minOf(
                        maxWidth.toFloat() / page.width,
                        maxHeight.toFloat() / page.height,
                        1f
                    )
                    val width = (page.width * scale).toInt().coerceAtLeast(1)
                    val height = (page.height * scale).toInt().coerceAtLeast(1)
                    Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { bitmap ->
                        bitmap.eraseColor(android.graphics.Color.WHITE)
                        page.render(
                            bitmap,
                            null,
                            null,
                            PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY
                        )
                    }
                }
            }.getOrElse {
                errorMessage = "The PDF page could not be rendered: ${it.message ?: "unsupported page"}"
                null
            }
        }
        if (newPage != null) {
            val previousPage = renderedPage
            renderedPage = newPage
            previousPage?.recycle()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            renderedPage?.recycle()
            renderer?.close()
            descriptor?.close()
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.primary
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onDismiss) {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = "Close PDF",
                                tint = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                        Text(
                            fileName.ifBlank { "PDF document" },
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimary,
                            maxLines = 1
                        )
                        IconButton(
                            onClick = {
                                try {
                                    context.startActivity(
                                        android.content.Intent(
                                            android.content.Intent.ACTION_VIEW,
                                            android.net.Uri.parse(url)
                                        )
                                    )
                                } catch (_: Exception) {
                                    Toast.makeText(
                                        context,
                                        "No browser available to open this PDF.",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }
                        ) {
                            Icon(
                                Icons.Default.OpenInNew,
                                contentDescription = "Open in browser",
                                tint = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    when {
                        isLoading -> {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                CircularProgressIndicator()
                                Text(
                                    "Loading PDF...",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        errorMessage != null -> {
                            PdfError(
                                message = errorMessage!!,
                                onRetry = {
                                    downloadedFile = null
                                    isLoading = true
                                    errorMessage = null
                                    pageIndex = 0
                                    retryCount++
                                },
                                onOpenBrowser = {
                                    try {
                                        context.startActivity(
                                            android.content.Intent(
                                                android.content.Intent.ACTION_VIEW,
                                                android.net.Uri.parse(url)
                                            )
                                        )
                                    } catch (_: Exception) {
                                        Toast.makeText(
                                            context,
                                            "No browser available to open this PDF.",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                }
                            )
                        }
                        renderedPage != null -> {
                            Image(
                                bitmap = renderedPage!!.asImageBitmap(),
                                contentDescription = "PDF page ${pageIndex + 1}",
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Fit
                            )
                        }
                    }

                    if (pageCount > 0) {
                        PdfPageNavigator(
                            pageIndex = pageIndex,
                            pageCount = pageCount,
                            onPrevious = {
                                pageIndex = (pageIndex - 1).coerceAtLeast(0)
                            },
                            onNext = {
                                pageIndex = (pageIndex + 1).coerceAtMost(pageCount - 1)
                            },
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .padding(
                                    start = 12.dp,
                                    end = 12.dp,
                                    bottom = 12.dp
                                )
                                .navigationBarsPadding()
                        )
                    }
                }
            }

        }
    }
}

@Composable
private fun PdfPageNavigator(
    pageIndex: Int,
    pageCount: Int,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
        tonalElevation = 8.dp,
        shadowElevation = 16.dp,
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LinearProgressIndicator(
                progress = { (pageIndex + 1).toFloat() / pageCount },
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilledTonalButton(
                    onClick = onPrevious,
                    enabled = pageIndex > 0,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        Icons.Default.ChevronLeft,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("Previous")
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            "${pageIndex + 1} / $pageCount",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            "Page",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                FilledTonalButton(
                    onClick = onNext,
                    enabled = pageIndex < pageCount - 1,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Next")
                    Spacer(Modifier.width(4.dp))
                    Icon(
                        Icons.Default.ChevronRight,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun PdfError(
    message: String,
    onRetry: () -> Unit,
    onOpenBrowser: () -> Unit
) {
    Column(
        modifier = Modifier.padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            Icons.Default.ErrorOutline,
            contentDescription = null,
            modifier = Modifier.size(48.dp),
            tint = MaterialTheme.colorScheme.error
        )
        Text(
            "Unable to open PDF",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
        Text(
            message,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onRetry) {
                Icon(Icons.Default.Refresh, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Retry")
            }
            Button(onClick = onOpenBrowser) {
                Icon(Icons.Default.OpenInNew, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Open browser")
            }
        }
    }
}

private fun downloadPdf(cacheDir: File, url: String): Result<File> {
    return runCatching {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 20_000
        connection.readTimeout = 30_000
        connection.instanceFollowRedirects = true
        connection.requestMethod = "GET"
        connection.connect()

        if (connection.responseCode !in 200..299) {
            if (url.contains("res.cloudinary.com", ignoreCase = true) &&
                connection.responseCode == HttpURLConnection.HTTP_UNAUTHORIZED
            ) {
                throw IllegalStateException(
                    "This older Cloudinary PDF is restricted. Ask the teacher to re-upload it; new uploads use Firebase Storage."
                )
            }
            throw IllegalStateException(
                "PDF access failed (${connection.responseCode}). Check Cloudinary delivery settings."
            )
        }

        val contentType = connection.contentType.orEmpty().lowercase()
        if (contentType.isNotBlank() &&
            contentType !in listOf("application/pdf", "application/octet-stream") &&
            !contentType.startsWith("application/pdf")
        ) {
            throw IllegalStateException("The link did not return a PDF document.")
        }

        val file = File.createTempFile("fams_pdf_", ".pdf", cacheDir)
        connection.inputStream.use { input ->
            FileOutputStream(file).use { output ->
                input.copyTo(output)
            }
        }
        if (file.length() == 0L) {
            file.delete()
            throw IllegalStateException("The PDF file is empty.")
        }
        file
    }
}
