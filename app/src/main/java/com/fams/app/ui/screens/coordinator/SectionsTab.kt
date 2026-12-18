package com.fams.app.ui.screens.coordinator

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.fams.app.domain.model.AcademicStream
import com.fams.app.domain.model.Section
import com.fams.app.domain.model.Subject
import com.fams.app.ui.components.SelectableItem
import com.fams.app.ui.components.SelectionModeHeader
import kotlin.math.ceil
import androidx.compose.material3.ExperimentalMaterial3Api


@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SectionsTab(uiState: CoordinatorUiState, viewModel: CoordinatorViewModel) {
    var showAutoDialog by remember { mutableStateOf(false) }
    var showManualDialog by remember { mutableStateOf(false) }
    var showConfigDialog by remember { mutableStateOf(false) }
    var showStreamCoursesDialog by remember { mutableStateOf(false) }
    var isSelectionMode by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedFilterStreamId by remember { mutableStateOf("All") }
    var streamMenuExpanded by remember { mutableStateOf(false) }
    var selectedStreamId by rememberSaveable { mutableStateOf("") }
    val selectedSections = remember { mutableStateListOf<String>() }

    LaunchedEffect(uiState.academicStreams) {
        if (uiState.academicStreams.none { it.id == selectedStreamId }) {
            selectedStreamId = uiState.academicStreams.firstOrNull()?.id.orEmpty()
        }
        if (selectedFilterStreamId != "All" && uiState.academicStreams.none { it.id == selectedFilterStreamId }) {
            selectedFilterStreamId = "All"
        }
    }

    val filteredSections by remember(uiState.sections, searchQuery, selectedFilterStreamId) {
        derivedStateOf {
            uiState.sections.filter { section ->
                val matchesSearch = searchQuery.isBlank() ||
                    section.name.contains(searchQuery, ignoreCase = true) ||
                    section.streamName.contains(searchQuery, ignoreCase = true) ||
                    section.id.contains(searchQuery, ignoreCase = true)
                val matchesFilter = selectedFilterStreamId == "All" || section.streamId == selectedFilterStreamId
                matchesSearch && matchesFilter
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        if (isSelectionMode) {
            SelectionModeHeader(
                totalCount = filteredSections.size,
                selectedCount = selectedSections.size,
                onSelectAll = { selectedSections.clear(); selectedSections.addAll(filteredSections.map { it.id }) },
                onDeselectAll = { selectedSections.clear() },
                onDeleteSelected = { showDeleteConfirm = true },
                onExitSelection = { isSelectionMode = false; selectedSections.clear() }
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
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Sections (${filteredSections.size}/${uiState.sections.size})",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                uiState.activeAcademicPeriod?.displayName
                                    ?: "Create and activate an academic term first.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (filteredSections.isNotEmpty()) {
                            IconButton(
                                onClick = { isSelectionMode = true },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    Icons.Default.Checklist,
                                    contentDescription = "Select sections",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text("Search sections or streams") },
                        singleLine = true,
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Search") },
                        trailingIcon = {
                            if (searchQuery.isNotBlank()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Default.Close, contentDescription = "Clear search")
                                }
                            }
                        }
                    )
                    if (uiState.academicStreams.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = selectedFilterStreamId == "All",
                                onClick = { selectedFilterStreamId = "All" },
                                label = { Text("All streams") }
                            )
                            uiState.academicStreams.forEach { stream ->
                                FilterChip(
                                    selected = selectedFilterStreamId == stream.id,
                                    onClick = { selectedFilterStreamId = stream.id },
                                    label = { Text(stream.name) }
                                )
                            }
                        }
                    }
                }
            }
            HorizontalDivider()
        }

        Box(modifier = Modifier.weight(1f)) {
            if (uiState.isLoading) {
                CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item {
                        if (!isSelectionMode) {
                            if (uiState.academicStreams.isNotEmpty()) {
                                ExposedDropdownMenuBox(
                                    expanded = streamMenuExpanded,
                                    onExpandedChange = { streamMenuExpanded = it }
                                ) {
                                    OutlinedTextField(
                                        value = uiState.academicStreams.firstOrNull {
                                            it.id == selectedStreamId
                                        }?.name ?: "Select stream",
                                        onValueChange = {},
                                        readOnly = true,
                                        label = { Text("Create sections in stream") },
                                        trailingIcon = {
                                            ExposedDropdownMenuDefaults.TrailingIcon(streamMenuExpanded)
                                        },
                                        modifier = Modifier.fillMaxWidth().menuAnchor()
                                    )
                                    ExposedDropdownMenu(
                                        expanded = streamMenuExpanded,
                                        onDismissRequest = { streamMenuExpanded = false }
                                    ) {
                                        uiState.academicStreams.forEach { stream ->
                                            DropdownMenuItem(
                                                text = { Text(stream.name) },
                                                onClick = {
                                                    selectedStreamId = stream.id
                                                    streamMenuExpanded = false
                                                }
                                            )
                                        }
                                    }
                                }
                                val activeStream = uiState.academicStreams.firstOrNull { it.id == selectedStreamId }
                                if (activeStream != null && uiState.subjects.isNotEmpty()) {
                                    Spacer(Modifier.height(6.dp))
                                    val assignedCredits = uiState.subjects
                                        .filter { it.id in activeStream.subjectIds }
                                        .sumOf { it.creditHours }
                                    OutlinedButton(
                                        onClick = { showStreamCoursesDialog = true },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Icon(Icons.Default.Checklist, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            if (activeStream.subjectIds.isEmpty()) "Set Stream Courses (${activeStream.name})"
                                            else "Stream Courses: ${activeStream.subjectIds.size} (${assignedCredits}/35 cr)"
                                        )
                                    }
                                }
                            } else {
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.secondaryContainer
                                    )
                                ) {
                                    Text(
                                        "Create a Natural Science or Social Science stream in Schedule > Term before creating sections.",
                                        modifier = Modifier.padding(12.dp),
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                            Spacer(Modifier.height(12.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { showConfigDialog = true },
                                    modifier = Modifier.weight(1f),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                                ) {
                                    Icon(Icons.Default.Settings, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Max: ${uiState.maxStudentsPerSection}", maxLines = 1)
                                }
                                OutlinedButton(
                                    onClick = { showAutoDialog = true },
                                    modifier = Modifier.weight(1f),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                                ) {
                                    Icon(Icons.Default.AutoAwesome, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Auto-Generate", maxLines = 1)
                                }
                            }
                            val unassignedCount = uiState.studentsNeedingSectionAssignment
                            if (unassignedCount > 0 && uiState.sections.isNotEmpty()) {
                                Spacer(Modifier.height(6.dp))
                                Button(
                                    onClick = { viewModel.autoAssignStudentsToSections() },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Default.SortByAlpha, null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("Auto-Assign $unassignedCount Active-Term Students")
                                }
                            }
                        }
                    }
                    if (filteredSections.isEmpty()) {
                        item {
                            val hasFilter = searchQuery.isNotBlank() || selectedFilterStreamId != "All"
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
                                        Icons.Default.GridView,
                                        contentDescription = null,
                                        modifier = Modifier.size(36.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        if (hasFilter) "No matching sections" else "No sections yet",
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Text(
                                        if (hasFilter) "Try adjusting your search or stream filter."
                                        else "Tap + to create a section or use Auto-Generate above.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (hasFilter) {
                                        TextButton(onClick = {
                                            searchQuery = ""
                                            selectedFilterStreamId = "All"
                                        }) {
                                            Text("Clear filters")
                                        }
                                    }
                                }
                            }
                        }
                    }
                    items(filteredSections, key = { it.id }) { section ->
                        SelectableItem(
                            id = section.id,
                            isSelectionMode = isSelectionMode,
                            isSelected = section.id in selectedSections,
                            onLongPress = { isSelectionMode = true; selectedSections.add(section.id) },
                            onToggle = {
                                if (section.id in selectedSections) selectedSections.remove(section.id)
                                else selectedSections.add(section.id)
                            }
                        ) {
                            SectionCard(
                                section = section,
                                onDelete = if (!isSelectionMode) ({ viewModel.deleteSection(section.id) }) else null
                            )
                        }
                    }
                }
            }
            if (!isSelectionMode && uiState.academicStreams.isNotEmpty()) {
                FloatingActionButton(
                    onClick = { showManualDialog = true },
                    modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp)
                ) { Icon(Icons.Default.Add, contentDescription = "Add section") }
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete ${selectedSections.size} Sections?") },
            text = { Text("This will permanently delete the selected sections.") },
            confirmButton = {
                Button(onClick = {
                    viewModel.deleteSections(selectedSections.toList())
                    selectedSections.clear(); isSelectionMode = false; showDeleteConfirm = false
                }, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") } }
        )
    }

    if (showConfigDialog) {
        MaxStudentsConfigDialog(
            current = uiState.maxStudentsPerSection,
            onDismiss = { showConfigDialog = false },
            onConfirm = { max -> viewModel.setMaxStudentsPerSection(max); showConfigDialog = false }
        )
    }

    if (showAutoDialog) {
        AutoGenerateSectionsDialog(
            totalStudents = uiState.students.size,
            maxPerSection = uiState.maxStudentsPerSection,
            streamName = uiState.academicStreams.firstOrNull { it.id == selectedStreamId }?.name.orEmpty(),
            onDismiss = { showAutoDialog = false },
            onConfirm = { count, capacity ->
                viewModel.autoGenerateSections(count, capacity, selectedStreamId)
                showAutoDialog = false
            }
        )
    }

    if (showManualDialog) {
        AddSectionDialog(
            streams = uiState.academicStreams,
            subjects = uiState.subjects,
            onDismiss = { showManualDialog = false },
            onConfirm = { name, capacity, streamId ->
                viewModel.addSection(name, capacity, streamId)
                showManualDialog = false
            }
        )
    }

    if (showStreamCoursesDialog) {
        val activeStream = uiState.academicStreams.firstOrNull { it.id == selectedStreamId }
        if (activeStream != null) {
            StreamCoursesChecklistDialog(
                stream = activeStream,
                subjects = uiState.subjects,
                onDismiss = { showStreamCoursesDialog = false },
                onSave = { subjectIds ->
                    viewModel.updateStreamSubjects(activeStream, subjectIds)
                    showStreamCoursesDialog = false
                }
            )
        }
    }
}

@Composable
fun MaxStudentsConfigDialog(current: Int, onDismiss: () -> Unit, onConfirm: (Int) -> Unit) {
    var value by remember { mutableStateOf(current.toString()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Max Students per Section") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Used to auto-calculate how many sections are needed.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedTextField(value = value, onValueChange = { value = it },
                    label = { Text("Max students per section") }, modifier = Modifier.fillMaxWidth(),
                    singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    supportingText = { Text("e.g. 30 → 250 students = 9 sections") })
            }
        },
        confirmButton = {
            val parsed = value.toIntOrNull() ?: 0
            Button(
                onClick = { onConfirm(parsed) },
                enabled = parsed > 0
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun AutoGenerateSectionsDialog(
    totalStudents: Int,
    maxPerSection: Int,
    streamName: String,
    onDismiss: () -> Unit,
    onConfirm: (Int, Int) -> Unit
) {
    val sectionsNeeded = if (maxPerSection > 0) ceil(totalStudents.toDouble() / maxPerSection).toInt() else 0
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Auto-Generate Sections") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Registered students: $totalStudents")
                        Text("Max per section: $maxPerSection")
                        Text("Stream: $streamName")
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                        Text("Sections to create: $sectionsNeeded",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary)
                        if (sectionsNeeded in 1..26)
                            Text("Section A – Section ${'A' + sectionsNeeded - 1}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                if (maxPerSection <= 0)
                    Text("Set max students per section first.", color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            Button(onClick = { if (sectionsNeeded > 0) onConfirm(sectionsNeeded, maxPerSection) },
                enabled = sectionsNeeded > 0) {
                Icon(Icons.Default.AutoAwesome, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Generate $sectionsNeeded Sections")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun SectionCard(section: Section, onDelete: (() -> Unit)?) {
    var showDeleteConfirm by remember { mutableStateOf(false) }
    val fillPercent = if (section.maxCapacity > 0) section.studentCount.toFloat() / section.maxCapacity else 0f

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(section.name, style = MaterialTheme.typography.titleMedium)
                        val isFull = section.maxCapacity > 0 && section.studentCount >= section.maxCapacity
                        val spotsOpen = (section.maxCapacity - section.studentCount).coerceAtLeast(0)
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = if (isFull) MaterialTheme.colorScheme.errorContainer
                            else MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = if (isFull) "Full" else "$spotsOpen open",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isFull) MaterialTheme.colorScheme.onErrorContainer
                                else MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                    if (section.streamName.isNotBlank()) {
                        Text(
                            section.streamName,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    val infoText = buildString {
                        append("${section.studentCount} / ${section.maxCapacity} students")
                        if (section.subjectIds.isNotEmpty()) {
                            append(" • ${section.subjectIds.size} courses")
                        }
                    }
                    Text(infoText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (onDelete != null) {
                    IconButton(onClick = { showDeleteConfirm = true }) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete", tint = MaterialTheme.colorScheme.error)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { fillPercent.coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth(),
                color = if (fillPercent >= 1f) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
            )
        }
    }

    if (showDeleteConfirm && onDelete != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete Section") },
            text = { Text("Delete '${section.name}'? This cannot be undone.") },
            confirmButton = {
                Button(onClick = { onDelete(); showDeleteConfirm = false },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") } }
        )
    }
}

private const val MAX_STREAM_CREDIT_HOURS = 35

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddSectionDialog(
    streams: List<AcademicStream>,
    subjects: List<Subject>,
    onDismiss: () -> Unit,
    onConfirm: (String, Int, String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var capacity by remember { mutableStateOf("30") }
    var selectedStreamId by remember { mutableStateOf(streams.firstOrNull()?.id.orEmpty()) }
    var streamExpanded by remember { mutableStateOf(false) }

    val selectedStream = streams.firstOrNull { it.id == selectedStreamId }
    val streamSubjects = remember(selectedStream, subjects) {
        if (selectedStream == null) emptyList()
        else if (selectedStream.subjectIds.isNotEmpty()) {
            subjects.filter { it.id in selectedStream.subjectIds }
        } else {
            subjects.filter { it.appliesToStream(selectedStream, selectedStream.id, selectedStream.name) }
        }
    }
    val streamCredits = streamSubjects.sumOf { it.creditHours }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Section") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it },
                    label = { Text("Section Name (e.g. Section A)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                ExposedDropdownMenuBox(
                    expanded = streamExpanded,
                    onExpandedChange = { streamExpanded = it }
                ) {
                    OutlinedTextField(
                        value = selectedStream?.name ?: "",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Academic stream") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(streamExpanded) },
                        modifier = Modifier.fillMaxWidth().menuAnchor()
                    )
                    ExposedDropdownMenu(
                        expanded = streamExpanded,
                        onDismissRequest = { streamExpanded = false }
                    ) {
                        streams.forEach { stream ->
                            DropdownMenuItem(
                                text = { Text(stream.name) },
                                onClick = {
                                    selectedStreamId = stream.id
                                    streamExpanded = false
                                }
                            )
                        }
                    }
                }
                OutlinedTextField(value = capacity, onValueChange = { capacity = it },
                    label = { Text("Max Capacity") }, modifier = Modifier.fillMaxWidth(), singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))

                if (selectedStream != null && streamSubjects.isNotEmpty()) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Text(
                            text = "${selectedStream.name} courses: ${streamSubjects.size} (${streamCredits}/$MAX_STREAM_CREDIT_HOURS cr)",
                            modifier = Modifier.padding(10.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(name, capacity.toIntOrNull() ?: 30, selectedStreamId)
                },
                enabled = name.isNotBlank() && selectedStreamId.isNotBlank() &&
                    (capacity.toIntOrNull() ?: 0) > 0
            ) { Text("Create") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun StreamCoursesChecklistDialog(
    stream: AcademicStream,
    subjects: List<Subject>,
    onDismiss: () -> Unit,
    onSave: (List<String>) -> Unit
) {
    val recommendedIds = remember(stream, subjects) {
        subjects.filter { it.appliesToStream(stream, stream.id, stream.name) }.map { it.id }
    }
    val selectedSubjectIds = remember(stream, subjects) {
        mutableStateListOf<String>().apply {
            if (stream.subjectIds.isNotEmpty()) {
                addAll(stream.subjectIds.filter { id -> subjects.any { it.id == id } })
            } else {
                var runningCredits = 0
                for (subj in subjects.filter { it.id in recommendedIds }) {
                    if (runningCredits + subj.creditHours <= MAX_STREAM_CREDIT_HOURS) {
                        add(subj.id)
                        runningCredits += subj.creditHours
                    }
                }
            }
        }
    }

    val totalCredits = subjects.filter { it.id in selectedSubjectIds }.sumOf { it.creditHours }
    val isOverloaded = totalCredits > MAX_STREAM_CREDIT_HOURS

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text("${stream.name} Courses", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Select courses for this stream (max $MAX_STREAM_CREDIT_HOURS cr)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("${selectedSubjectIds.size} selected", style = MaterialTheme.typography.labelLarge)
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (isOverloaded) MaterialTheme.colorScheme.errorContainer
                        else MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = "$totalCredits / $MAX_STREAM_CREDIT_HOURS cr",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isOverloaded) MaterialTheme.colorScheme.onErrorContainer
                            else MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
                if (isOverloaded) {
                    Text(
                        "Overload! Maximum allowed is $MAX_STREAM_CREDIT_HOURS credit hours. Uncheck some courses.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                if (subjects.isEmpty()) {
                    Text(
                        "No courses available yet. Add courses under Schedule > Setup > Academic data.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    subjects.forEach { subject ->
                        val isChecked = subject.id in selectedSubjectIds
                        val isRecommended = subject.id in recommendedIds
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (isChecked) selectedSubjectIds.remove(subject.id)
                                    else selectedSubjectIds.add(subject.id)
                                }
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = isChecked,
                                onCheckedChange = { checked ->
                                    if (checked && !isChecked) selectedSubjectIds.add(subject.id)
                                    else if (!checked) selectedSubjectIds.remove(subject.id)
                                }
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                val title = if (subject.code.isNotBlank()) "${subject.code} • ${subject.name}" else subject.name
                                Text(title, style = MaterialTheme.typography.bodySmall)
                                val tag = if (isRecommended) "${subject.creditHours} cr • Recommended" else "${subject.creditHours} cr"
                                Text(
                                    tag,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isRecommended) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(selectedSubjectIds.toList()) },
                enabled = !isOverloaded && subjects.isNotEmpty()
            ) { Text("Save Courses") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
