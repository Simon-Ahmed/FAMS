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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.fams.app.data.repository.CreatedCredential
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
@OptIn(ExperimentalMaterial3Api::class)
fun BulkImportStudentsButton(
    uiState: CoordinatorUiState,
    viewModel: CoordinatorViewModel
) {
    val context = LocalContext.current
    var selectedSectionId by rememberSaveable { mutableStateOf("") }
    var sectionMenuExpanded by remember { mutableStateOf(false) }

    LaunchedEffect(uiState.sections) {
        if (uiState.sections.none { it.id == selectedSectionId }) {
            selectedSectionId = uiState.sections.firstOrNull()?.id.orEmpty()
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        ExposedDropdownMenuBox(
            expanded = sectionMenuExpanded,
            onExpandedChange = { sectionMenuExpanded = it }
        ) {
            OutlinedTextField(
                value = uiState.sections.find { it.id == selectedSectionId }?.name
                    ?: "Select section for imported students",
                onValueChange = {},
                readOnly = true,
                label = { Text("Enroll imported students in") },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(sectionMenuExpanded) },
                modifier = Modifier.fillMaxWidth().menuAnchor(),
                enabled = uiState.canProvisionStudents && !uiState.isImporting
            )
            ExposedDropdownMenu(
                expanded = sectionMenuExpanded,
                onDismissRequest = { sectionMenuExpanded = false }
            ) {
                uiState.sections.forEach { section ->
                    DropdownMenuItem(
                        text = { Text(section.name) },
                        onClick = {
                            selectedSectionId = section.id
                            sectionMenuExpanded = false
                        }
                    )
                }
            }
        }
        Text(
            "All students in this spreadsheet will be enrolled in the selected section.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        BulkImportButton(
            buttonLabel = "Import Students from Excel",
            uiState = uiState,
            enabled = uiState.canProvisionStudents && selectedSectionId.isNotBlank(),
            onImportUri = { uri ->
                viewModel.bulkImportStudents(context, uri, selectedSectionId)
            },
            credentialsFileName = "student_credentials.csv",
            onClearErrors = viewModel::clearImportErrors,
            onDismissCredentials = viewModel::dismissBulkCredentialsDialog
        )
    }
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
        enabled = uiState.canProvisionTeachers,
        onImportUri = { uri -> viewModel.bulkImportTeachers(context, uri) },
        credentialsFileName = "teacher_credentials.csv",
        onClearErrors = viewModel::clearImportErrors,
        onDismissCredentials = viewModel::dismissBulkCredentialsDialog
    )
}

@Composable
private fun BulkImportButton(
    buttonLabel: String,
    uiState: CoordinatorUiState,
    enabled: Boolean,
    onImportUri: (Uri) -> Unit,
    credentialsFileName: String,
    onClearErrors: () -> Unit,
    onDismissCredentials: () -> Unit
) {
    var showFailedDialog by remember { mutableStateOf(false) }
    var isExporting by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) onImportUri(uri)
    }
    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri: Uri? ->
        if (uri != null) {
            val csv = uiState.bulkCreatedCredentials.toCredentialsCsv()
            scope.launch {
                isExporting = true
                try {
                    withContext(Dispatchers.IO) {
                        val output = context.contentResolver.openOutputStream(uri)
                            ?: throw IllegalStateException("Could not open the selected file.")
                        output.use { it.write(csv.toByteArray(Charsets.UTF_8)) }
                    }
                    Toast.makeText(context, "Credentials exported as CSV.", Toast.LENGTH_LONG).show()
                } catch (error: Exception) {
                    if (error is CancellationException) throw error
                    Toast.makeText(
                        context,
                        "Could not export credentials: ${error.message ?: "Unknown error"}",
                        Toast.LENGTH_LONG
                    ).show()
                } finally {
                    isExporting = false
                }
            }
        }
    }

    if (uiState.bulkCreatedCredentials.isNotEmpty()) {
        OutlinedButton(
            onClick = { exportLauncher.launch(credentialsFileName) },
            modifier = Modifier.fillMaxWidth(),
            enabled = !isExporting && !uiState.isImporting
        ) {
            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(if (isExporting) "Exporting credentials…" else "Export credentials as CSV")
        }
    }

    OutlinedButton(
        onClick = { launcher.launch("*/*") },
        modifier = Modifier.fillMaxWidth(),
        enabled = enabled && !uiState.isLoading && !uiState.isImporting
    ) {
        Icon(Icons.Default.UploadFile, null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(buttonLabel)
    }

    uiState.importProgress?.let { progress ->
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.secondaryContainer
            )
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        if (uiState.isImporting) "Importing records" else "Import complete",
                        style = MaterialTheme.typography.titleSmall
                    )
                    if (progress.total > 0) {
                        Text(
                            "${progress.processed.coerceAtMost(progress.total)} / ${progress.total}",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                if (progress.total > 0) {
                    LinearProgressIndicator(
                        progress = {
                            (progress.processed.toFloat() / progress.total).coerceIn(0f, 1f)
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        "${progress.succeeded} accounts created • ${progress.failed} issues",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else if (uiState.isImporting) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    Text(
                        "Reading spreadsheet…",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Text(
                        "No data rows were available to process.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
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

    if (uiState.showBulkCredentialsDialog && uiState.bulkCreatedCredentials.isNotEmpty()) {
        BulkCredentialsDialog(
            credentials = uiState.bulkCreatedCredentials,
            onDismiss = onDismissCredentials,
            onExport = { exportLauncher.launch(credentialsFileName) }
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
    onDismiss: () -> Unit,
    onExport: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Imported Accounts (${credentials.size})") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Export the credentials to a CSV file and share it securely. " +
                        "Temporary passwords will not be shown again after you leave this screen.",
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
                                    "Username: ${item.email}",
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
            Button(onClick = onExport) {
                Icon(Icons.Default.Download, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Export as CSV")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Done") }
        }
    )
}

private fun List<CreatedCredential>.toCredentialsCsv(): String = buildString {
    appendLine(listOf("Full Name", "Username (Email)", "Temporary Password").toCsvRow())
    this@toCredentialsCsv.forEach { credential ->
        appendLine(
            listOf(
                credential.fullName,
                credential.email,
                credential.temporaryPassword
            ).toCsvRow()
        )
    }
}

private fun List<String>.toCsvRow(): String =
    joinToString(",") { value -> "\"${value.replace("\"", "\"\"")}\"" }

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
                    "Column A: Student ID\nColumn B: Full Name\nColumn C: Email\nColumn D: Phone\nChoose the section for this entire import above.",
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
