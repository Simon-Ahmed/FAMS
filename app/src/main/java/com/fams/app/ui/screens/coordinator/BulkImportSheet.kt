package com.fams.app.ui.screens.coordinator

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.fams.app.data.repository.CreatedCredential

@Composable
fun BulkImportStudentsButton(
    uiState: CoordinatorUiState,
    viewModel: CoordinatorViewModel
) {
    val context = LocalContext.current
    BulkImportButton(
        buttonLabel = "Import Students from Excel",
        uiState = uiState,
        onImportUri = { uri -> viewModel.bulkImportStudents(context, uri) },
        onClearErrors = viewModel::clearImportErrors,
        onClearCredentials = viewModel::clearBulkCredentials
    )
}

@Composable
fun BulkImportTeachersButton(
    uiState: CoordinatorUiState,
    viewModel: CoordinatorViewModel
) {
    val context = LocalContext.current
    BulkImportButton(
        buttonLabel = "Import Teachers from Excel",
        uiState = uiState,
        onImportUri = { uri -> viewModel.bulkImportTeachers(context, uri) },
        onClearErrors = viewModel::clearImportErrors,
        onClearCredentials = viewModel::clearBulkCredentials
    )
}

@Composable
private fun BulkImportButton(
    buttonLabel: String,
    uiState: CoordinatorUiState,
    onImportUri: (Uri) -> Unit,
    onClearErrors: () -> Unit,
    onClearCredentials: () -> Unit
) {
    var showFailedDialog by remember { mutableStateOf(false) }

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) onImportUri(uri)
    }

    OutlinedButton(
        onClick = { launcher.launch("*/*") },
        modifier = Modifier.fillMaxWidth()
    ) {
        Icon(Icons.Default.UploadFile, null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(buttonLabel)
    }

    if (uiState.importFailedRows.isNotEmpty()) {
        TextButton(onClick = { showFailedDialog = true }, modifier = Modifier.fillMaxWidth()) {
            Icon(
                Icons.Default.Warning,
                null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(4.dp))
            Text(
                "${uiState.importFailedRows.size} rows failed — tap to view",
                color = MaterialTheme.colorScheme.error
            )
        }
    }

    if (uiState.bulkCreatedCredentials.isNotEmpty()) {
        BulkCredentialsDialog(
            credentials = uiState.bulkCreatedCredentials,
            onDismiss = onClearCredentials
        )
    }

    if (showFailedDialog) {
        ImportErrorsDialog(
            rows = uiState.importFailedRows,
            onDismiss = {
                showFailedDialog = false
                onClearErrors()
            }
        )
    }
}

@Composable
fun BulkCredentialsDialog(
    credentials: List<CreatedCredential>,
    onDismiss: () -> Unit
) {
    val clipboardManager = LocalClipboardManager.current
    val context = LocalContext.current

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Imported Accounts (${credentials.size})") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Temporary passwords are shown once. Copy or share them securely before closing.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                LazyColumn(
                    modifier = Modifier.heightIn(max = 280.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(credentials) { item ->
                        OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(item.fullName, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    item.email,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    "Temp password: ${item.temporaryPassword}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val csv = buildString {
                    appendLine("Full Name,Email,Temporary Password")
                    credentials.forEach {
                        appendLine("${it.fullName},${it.email},${it.temporaryPassword}")
                    }
                }
                clipboardManager.setText(AnnotatedString(csv))
                Toast.makeText(context, "Credentials copied as CSV", Toast.LENGTH_SHORT).show()
            }) {
                Text("Copy All (CSV)")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Done") }
        }
    )
}

@Composable
fun ImportErrorsDialog(rows: List<String>, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Import Errors") },
        text = {
            LazyColumn(modifier = Modifier.heightIn(max = 300.dp)) {
                items(rows) { row ->
                    Text(
                        "• $row",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(vertical = 2.dp)
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
fun ExcelFormatHint(isStudent: Boolean) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Default.Info,
                    null,
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    "Excel Format",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.height(4.dp))
            if (isStudent) {
                Text(
                    "Column A: Student ID\nColumn B: Full Name\nColumn C: Email\nColumn D: Phone",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Text(
                    "Column A: Teacher ID\nColumn B: Full Name\nColumn C: Email\nColumn D: Phone\nColumn E: Specialization",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
