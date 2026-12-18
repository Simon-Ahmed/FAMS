package com.fams.app.ui.screens.coordinator

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.fams.app.domain.model.User
import com.fams.app.domain.model.UserRole
import com.fams.app.ui.components.SelectableItem
import com.fams.app.ui.components.SelectionModeHeader
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll


@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudentsTab(
    uiState: CoordinatorUiState,
    viewModel: CoordinatorViewModel
) {
    var showAddDialog by remember { mutableStateOf(false) }
    var isSelectionMode by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    val selected = remember { mutableStateListOf<String>() }
    var sectionFilterExpanded by remember { mutableStateOf(false) }
    var showBulkImport by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize()) {
        if (isSelectionMode) {
            SelectionModeHeader(
                totalCount = viewModel.filteredStudents.size,
                selectedCount = selected.size,
                onSelectAll = { selected.clear(); selected.addAll(viewModel.filteredStudents.map { it.uid }) },
                onDeselectAll = { selected.clear() },
                onDeleteSelected = { showDeleteConfirm = true },
                onExitSelection = { isSelectionMode = false; selected.clear() }
            )
        } else {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Students (${viewModel.filteredStudents.size}/${uiState.students.size})",
                            style = MaterialTheme.typography.titleMedium
                        )
                        if (viewModel.filteredStudents.isNotEmpty()) {
                            IconButton(
                                onClick = { isSelectionMode = true },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    Icons.Default.Checklist,
                                    contentDescription = "Select students",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                    OutlinedTextField(
                        value = uiState.searchQuery,
                        onValueChange = { viewModel.updateSearchQuery(it) },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text("Search name, email, or ID") },
                        singleLine = true,
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Search") },
                        trailingIcon = {
                            if (uiState.searchQuery.isNotBlank()) {
                                IconButton(onClick = { viewModel.updateSearchQuery("") }) {
                                    Icon(Icons.Default.Close, contentDescription = "Clear search")
                                }
                            }
                        }
                    )
                    ExposedDropdownMenuBox(
                        expanded = sectionFilterExpanded,
                        onExpandedChange = { sectionFilterExpanded = it }
                    ) {
                        val sectionFilterLabel = if (uiState.selectedSectionId == "All") {
                            "All sections"
                        } else {
                            uiState.sections.find { it.id == uiState.selectedSectionId }?.name ?: "All sections"
                        }
                        OutlinedTextField(
                            value = sectionFilterLabel,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Section") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(sectionFilterExpanded) },
                            modifier = Modifier.fillMaxWidth().menuAnchor()
                        )
                        ExposedDropdownMenu(
                            expanded = sectionFilterExpanded,
                            onDismissRequest = { sectionFilterExpanded = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("All sections") },
                                onClick = {
                                    viewModel.updateSelectedSection("All")
                                    sectionFilterExpanded = false
                                }
                            )
                            uiState.sections.forEach { section ->
                                DropdownMenuItem(
                                    text = { Text(section.name) },
                                    onClick = {
                                        viewModel.updateSelectedSection(section.id)
                                        sectionFilterExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }
            }
            HorizontalDivider()
        }

        Box(modifier = Modifier.weight(1f)) {
            if (uiState.isLoading && !uiState.isImporting) {
                CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item {
                        if (!isSelectionMode) {
                            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { showBulkImport = !showBulkImport },
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(
                                                Icons.Default.UploadFile,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Text("Bulk import from Excel", style = MaterialTheme.typography.labelLarge)
                                        }
                                        Icon(
                                            if (showBulkImport) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                            contentDescription = if (showBulkImport) "Hide import options" else "Show import options"
                                        )
                                    }
                                    AnimatedVisibility(visible = showBulkImport) {
                                        Column(
                                            modifier = Modifier.padding(top = 10.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            BulkImportStudentsButton(uiState, viewModel)
                                            ExcelFormatHint(isStudent = true)
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (viewModel.filteredStudents.isEmpty()) {
                        item {
                            val hasFilter = uiState.searchQuery.isNotBlank() || uiState.selectedSectionId != "All"
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        Icons.Default.PersonSearch,
                                        contentDescription = null,
                                        modifier = Modifier.size(36.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        if (hasFilter) "No matching students" else "No students yet",
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Text(
                                        if (hasFilter) "Try adjusting your search or section filter."
                                        else "Add students individually or import from Excel.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (hasFilter) {
                                        TextButton(onClick = {
                                            viewModel.updateSearchQuery("")
                                            viewModel.updateSelectedSection("All")
                                        }) {
                                            Text("Clear filters")
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (!uiState.canProvisionStudents) {
                        item {
                            AcademicSetupRequiredCard(
                                message = if (!uiState.academicStructureReady) {
                                    "Create a term, add a stream and section, and add at least one course before adding students."
                                } else if (!uiState.teacherAssignmentsReady) {
                                    "Assign at least one teacher to every course from Schedule > Teachers before adding students."
                                } else {
                                    "${uiState.studentsNeedingSectionAssignment} existing " +
                                        "active-term students need a valid section before adding more."
                                },
                                actionLabel = if (
                                    uiState.academicStructureReady &&
                                    uiState.teacherAssignmentsReady &&
                                    uiState.studentsNeedingSectionAssignment > 0
                                ) {
                                    "Auto-assign to active-term sections"
                                } else {
                                    null
                                },
                                onAction = viewModel::autoAssignStudentsToSections,
                                actionEnabled = !uiState.isLoading
                            )
                        }
                    }
                    items(viewModel.filteredStudents, key = { it.uid }) { student ->
                        SelectableItem(
                            id = student.uid,
                            isSelectionMode = isSelectionMode,
                            isSelected = student.uid in selected,
                            onLongPress = { isSelectionMode = true; selected.add(student.uid) },
                            onToggle = {
                                if (student.uid in selected) selected.remove(student.uid)
                                else selected.add(student.uid)
                            }
                        ) {
                            StudentCard(
                                student = student,
                                sections = uiState.sections,
                                isSelectionMode = isSelectionMode,
                                onPromote = { viewModel.promoteToClassRep(student.uid) },
                                onDemote = { viewModel.demoteToStudent(student.uid) },
                                onMoveSection = { viewModel.moveStudentToSection(student.uid, it) }
                            )
                        }
                    }
                }
            }
            if (!isSelectionMode && uiState.canProvisionStudents) {
                FloatingActionButton(
                    onClick = { showAddDialog = true },
                    modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp)
                ) { Icon(Icons.Default.PersonAdd, contentDescription = "Add student") }
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete ${selected.size} Students?") },
            text = { Text("This will permanently delete the selected student accounts.") },
            confirmButton = {
                Button(onClick = {
                    viewModel.deleteUsers(selected.toList())
                    selected.clear(); isSelectionMode = false; showDeleteConfirm = false
                }, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)) {
                    Text("Delete")
                }
            },
            dismissButton = { TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") } }
        )
    }

    if (showAddDialog) {
        AddStudentDialog(
            sections = uiState.sections,
            onDismiss = { showAddDialog = false },
            onConfirm = { fullName, email, phone, studentId, sectionId ->
                viewModel.addStudent(fullName, email, phone, studentId, sectionId)
                showAddDialog = false
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudentCard(
    student: User,
    sections: List<com.fams.app.domain.model.Section>,
    isSelectionMode: Boolean = false,
    onPromote: () -> Unit,
    onDemote: () -> Unit,
    onMoveSection: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    var showMoveDialog by remember { mutableStateOf(false) }
    val isClassRep = student.role == UserRole.CLASS_REP
    val studentSection = sections.find { it.id == student.sectionId }
    val sectionName = studentSection?.let { section ->
        listOf(section.streamName, section.name).filter { it.isNotBlank() }.joinToString(" - ")
    } ?: "No section in active term"

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(student.fullName, style = MaterialTheme.typography.titleMedium)
                        if (isClassRep) { Badge { Text("Rep") } }
                    }
                    val subtitle = listOf(student.email, student.studentId)
                        .filter { it.isNotBlank() }
                        .joinToString(" • ")
                    Text(subtitle, style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(sectionName, style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary)
                }
                if (!isSelectionMode) {
                    IconButton(onClick = { expanded = !expanded }) {
                        Icon(if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = "Expand")
                    }
                }
            }

            if (expanded && !isSelectionMode) {
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                if (student.studentId.isNotBlank())
                    Text("ID: ${student.studentId}", style = MaterialTheme.typography.bodySmall)
                if (student.phone.isNotBlank())
                    Text("Phone: ${student.phone}", style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!isClassRep) {
                        OutlinedButton(onClick = onPromote) {
                            Icon(Icons.Default.Star, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Make Rep")
                        }
                    } else {
                        OutlinedButton(onClick = onDemote) {
                            Icon(Icons.Default.StarBorder, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Remove Rep")
                        }
                    }
                    OutlinedButton(onClick = { showMoveDialog = true }) {
                        Icon(Icons.Default.SwapHoriz, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Move")
                    }
                }
            }
        }
    }

    if (showMoveDialog) {
        MoveSectionDialog(sections = sections, currentSectionId = student.sectionId,
            onDismiss = { showMoveDialog = false },
            onConfirm = { sectionId -> onMoveSection(sectionId); showMoveDialog = false })
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddStudentDialog(
    sections: List<com.fams.app.domain.model.Section>,
    onDismiss: () -> Unit,
    onConfirm: (String, String, String, String, String) -> Unit
) {
    var fullName by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var studentId by remember { mutableStateOf("") }
    var selectedSectionId by remember { mutableStateOf(sections.firstOrNull()?.id.orEmpty()) }
    var sectionExpanded by remember { mutableStateOf(false) }

    AlertDialog(onDismissRequest = onDismiss, title = { Text("Add Student") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = fullName, onValueChange = { fullName = it },
                    label = { Text("Full Name") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(value = email, onValueChange = { email = it },
                    label = { Text("Email") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(value = phone, onValueChange = { phone = it },
                    label = { Text("Phone") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(value = studentId, onValueChange = { studentId = it },
                    label = { Text("Student ID") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                ExposedDropdownMenuBox(expanded = sectionExpanded, onExpandedChange = { sectionExpanded = it }) {
                    OutlinedTextField(
                        value = sections.find { it.id == selectedSectionId }?.name ?: "Select Section",
                        onValueChange = {}, readOnly = true, label = { Text("Required section") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(sectionExpanded) },
                        modifier = Modifier.fillMaxWidth().menuAnchor())
                    ExposedDropdownMenu(expanded = sectionExpanded, onDismissRequest = { sectionExpanded = false }) {
                        sections.forEach { section ->
                            DropdownMenuItem(
                                text = { Text("${section.name} (${section.studentCount}/${section.maxCapacity})") },
                                onClick = { selectedSectionId = section.id; sectionExpanded = false })
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(fullName, email, phone, studentId, selectedSectionId) },
                enabled = fullName.isNotBlank() && email.isNotBlank() &&
                    selectedSectionId.isNotBlank()
            ) { Text("Add") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun AcademicSetupRequiredCard(
    message: String,
    actionLabel: String? = null,
    onAction: () -> Unit = {},
    actionEnabled: Boolean = true
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.Info, contentDescription = null)
                Text(message, style = MaterialTheme.typography.bodySmall)
            }
            if (actionLabel != null) {
                Button(
                    onClick = onAction,
                    enabled = actionEnabled,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(actionLabel)
                }
            }
        }
    }
}

@Composable
fun MoveSectionDialog(
    sections: List<com.fams.app.domain.model.Section>,
    currentSectionId: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var selectedSectionId by remember { mutableStateOf(currentSectionId) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Move to Section") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                sections.forEach { section ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        RadioButton(selected = selectedSectionId == section.id,
                            onClick = { selectedSectionId = section.id })
                        Text("${section.name} (${section.studentCount}/${section.maxCapacity})")
                    }
                }
            }
        },
        confirmButton = { Button(onClick = { onConfirm(selectedSectionId) }) { Text("Move") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
