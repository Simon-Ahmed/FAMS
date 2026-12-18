package com.fams.app.ui.screens.coordinator

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.fams.app.domain.model.AcademicTrack
import com.fams.app.domain.model.PlacementApplication
import com.fams.app.domain.model.PlacementCycleStatus
import com.fams.app.domain.model.PlacementOption
import com.fams.app.domain.model.PlacementStage
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlacementManagerScreen(
    onBack: () -> Unit,
    viewModel: PlacementViewModel = viewModel(factory = PlacementViewModel.Factory)
) {
    val uiState by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    var selectedTab by remember { mutableIntStateOf(0) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var editingOption by remember { mutableStateOf<PlacementOption?>(null) }
    var editingApp by remember { mutableStateOf<PlacementApplication?>(null) }
    var showPublishConfirm by remember { mutableStateOf(false) }
    var trackFilter by remember { mutableStateOf<AcademicTrack?>(null) }
    var cocOnlyFilter by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }

    BackHandler(onBack = onBack)

    LaunchedEffect(uiState.successMessage, uiState.errorMessage) {
        val msg = uiState.errorMessage ?: uiState.successMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearMessages()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Stream & Dept Placement", style = MaterialTheme.typography.titleLarge)
                        Text(
                            uiState.activePeriod?.displayName ?: "No active term",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { showCreateDialog = true }) {
                        Icon(Icons.Default.Add, contentDescription = "New cycle")
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
        ) {
            if (uiState.cycles.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    uiState.cycles.forEach { cycle ->
                        FilterChip(
                            selected = uiState.selectedCycle?.id == cycle.id,
                            onClick = { viewModel.selectCycle(cycle) },
                            label = { Text(cycle.title.ifBlank { cycle.stage.label }) }
                        )
                    }
                }
            }

            val cycle = uiState.selectedCycle
            if (uiState.isLoading && cycle == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else if (cycle == null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                Icons.Default.AssignmentTurnedIn,
                                contentDescription = null,
                                modifier = Modifier.size(44.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text("No placement cycle yet", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Create a Semester 2 Stream or Year 2 Department placement cycle with quotas and COC rules.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Button(onClick = { showCreateDialog = true }) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Create Placement Cycle")
                            }
                        }
                    }
                }
            } else {
                SecondaryTabRow(selectedTabIndex = selectedTab) {
                    Tab(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        text = { Text("Setup & Quotas") }
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        text = { Text("Applicants (${uiState.applications.size})") }
                    )
                    Tab(
                        selected = selectedTab == 2,
                        onClick = { selectedTab = 2 },
                        text = { Text("Run & Publish") }
                    )
                }

                when (selectedTab) {
                    0 -> LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(cycle.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    Text(
                                        "${cycle.stage.label} • Deadline: ${cycle.deadline.ifBlank { "Not set" }}",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                    Row(
                                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        PlacementCycleStatus.values().forEach { st ->
                                            FilterChip(
                                                selected = cycle.status == st,
                                                onClick = { viewModel.updateCycleStatus(st) },
                                                label = { Text(st.label) }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        item {
                            Text("Streams / Departments & Quotas (tap to edit)", style = MaterialTheme.typography.titleSmall)
                        }
                        items(cycle.options, key = { it.streamName }) { option ->
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { editingOption = option }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(option.streamName, style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            buildString {
                                                append(option.parentTrack.label)
                                                append(" • ")
                                                append(if (option.requiresCoc) "COC Required" else "No COC")
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = MaterialTheme.colorScheme.secondaryContainer
                                    ) {
                                        Text(
                                            text = option.quota?.let { "Quota: $it" } ?: "Unlimited",
                                            style = MaterialTheme.typography.labelSmall,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    1 -> {
                        val cocOptionNames = cycle.options.filter { it.requiresCoc }.map { it.streamName.lowercase() }.toSet()
                        val filteredApps = uiState.applications.filter { app ->
                            val matchesTrack = trackFilter == null || app.parentTrack == trackFilter
                            val matchesCoc = !cocOnlyFilter || app.rankedChoices.any { it.lowercase() in cocOptionNames }
                            val matchesQuery = searchQuery.isBlank() ||
                                app.studentName.contains(searchQuery, ignoreCase = true) ||
                                app.studentNumber.contains(searchQuery, ignoreCase = true)
                            matchesTrack && matchesCoc && matchesQuery
                        }
                        Column(modifier = Modifier.fillMaxSize()) {
                            Column(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = searchQuery,
                                    onValueChange = { searchQuery = it },
                                    modifier = Modifier.fillMaxWidth(),
                                    placeholder = { Text("Search student name or ID") },
                                    singleLine = true,
                                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) }
                                )
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    FilterChip(
                                        selected = trackFilter == null,
                                        onClick = { trackFilter = null },
                                        label = { Text("All tracks") }
                                    )
                                    FilterChip(
                                        selected = trackFilter == AcademicTrack.NATURAL_SCIENCE,
                                        onClick = { trackFilter = AcademicTrack.NATURAL_SCIENCE },
                                        label = { Text("Natural Science") }
                                    )
                                    FilterChip(
                                        selected = trackFilter == AcademicTrack.SOCIAL_SCIENCE,
                                        onClick = { trackFilter = AcademicTrack.SOCIAL_SCIENCE },
                                        label = { Text("Social Science") }
                                    )
                                    FilterChip(
                                        selected = cocOnlyFilter,
                                        onClick = { cocOnlyFilter = !cocOnlyFilter },
                                        label = { Text("COC Applicants") }
                                    )
                                }
                            }
                            LazyColumn(
                                contentPadding = PaddingValues(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (filteredApps.isEmpty()) {
                                    item {
                                        Text(
                                            "No matching applications yet.",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                items(filteredApps, key = { it.id }) { app ->
                                    Card(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { editingApp = app }
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(14.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(app.studentName, style = MaterialTheme.typography.titleSmall)
                                                Text(
                                                    "Choices: ${app.rankedChoices.joinToString(" > ").ifBlank { "None" }}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                Text(
                                                    "Mark: ${app.academicMark} • COC: ${app.cocScore?.toString() ?: "Pending"}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                                if (app.assignedOption.isNotBlank()) {
                                                    Text(
                                                        "Assigned: ${app.assignedOption}",
                                                        style = MaterialTheme.typography.labelMedium,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                            }
                                            Icon(Icons.Default.Edit, contentDescription = "Edit scores")
                                        }
                                    }
                                }
                            }
                        }
                    }

                    2 -> LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item {
                            Button(
                                onClick = { viewModel.runPreview() },
                                modifier = Modifier.fillMaxWidth(),
                                enabled = !uiState.isLoading
                            ) {
                                Icon(Icons.Default.AutoAwesome, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("Run Placement Preview")
                            }
                        }
                        val preview = uiState.previewResult
                        if (preview != null) {
                            item {
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text("Preview Summary", style = MaterialTheme.typography.titleSmall)
                                        Text("Placed: ${preview.placedCount} • Unplaced: ${preview.unplacedCount}")
                                    }
                                }
                            }
                            items(preview.summaries, key = { it.option.streamName }) { summary ->
                                Card(modifier = Modifier.fillMaxWidth()) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(14.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(summary.option.streamName, style = MaterialTheme.typography.titleSmall)
                                            Text(
                                                "Cutoff: ${summary.cutoffScore?.let { String.format("%.1f", it) } ?: "--"}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        val quotaLabel = summary.option.quota?.let { "/$it" } ?: ""
                                        Text(
                                            "${summary.placedCount}$quotaLabel",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                            item {
                                Button(
                                    onClick = { showPublishConfirm = true },
                                    modifier = Modifier.fillMaxWidth(),
                                    enabled = !uiState.isLoading
                                ) {
                                    Icon(Icons.Default.Publish, contentDescription = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text("Publish Placements")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        CreatePlacementCycleDialog(
            onDismiss = { showCreateDialog = false },
            onCreate = { title, stage, deadline ->
                viewModel.createCycle(title, stage, deadline)
                showCreateDialog = false
            }
        )
    }

    editingOption?.let { opt ->
        EditPlacementOptionDialog(
            option = opt,
            onDismiss = { editingOption = null },
            onSave = { quota, requiresCoc ->
                viewModel.updateOptionQuota(opt.streamName, quota, requiresCoc)
                editingOption = null
            }
        )
    }

    editingApp?.let { app ->
        EditApplicantScoresDialog(
            application = app,
            onDismiss = { editingApp = null },
            onSave = { mark, coc ->
                viewModel.updateApplicantScores(app.id, mark, coc)
                editingApp = null
            }
        )
    }

    if (showPublishConfirm) {
        AlertDialog(
            onDismissRequest = { showPublishConfirm = false },
            title = { Text("Publish Placements?") },
            text = { Text("Students will see their assigned stream/department and their active stream will be updated.") },
            confirmButton = {
                Button(onClick = {
                    viewModel.publishPlacements()
                    showPublishConfirm = false
                }) { Text("Publish") }
            },
            dismissButton = {
                TextButton(onClick = { showPublishConfirm = false }) { Text("Cancel") }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CreatePlacementCycleDialog(
    onDismiss: () -> Unit,
    onCreate: (String, PlacementStage, String) -> Unit
) {
    var stage by remember { mutableStateOf(PlacementStage.SEM2_STREAM) }
    var title by remember { mutableStateOf(stage.label) }
    var deadline by remember { mutableStateOf("") }
    var showDatePicker by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create Placement Cycle") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PlacementStage.values().forEach { s ->
                        FilterChip(
                            selected = stage == s,
                            onClick = {
                                stage = s
                                title = s.label
                            },
                            label = {
                                Text(
                                    if (s == PlacementStage.SEM2_STREAM) "Sem 2 Stream" else "Year 2 Dept",
                                    maxLines = 1
                                )
                            }
                        )
                    }
                }
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Cycle Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showDatePicker = true }
                ) {
                    OutlinedTextField(
                        value = deadline,
                        onValueChange = {},
                        enabled = false,
                        readOnly = true,
                        label = { Text("Choice Deadline") },
                        placeholder = { Text("Select deadline") },
                        trailingIcon = { Icon(Icons.Default.CalendarMonth, contentDescription = null) },
                        colors = OutlinedTextFieldDefaults.colors(
                            disabledTextColor = MaterialTheme.colorScheme.onSurface,
                            disabledBorderColor = MaterialTheme.colorScheme.outline,
                            disabledLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            disabledPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            disabledTrailingIconColor = MaterialTheme.colorScheme.onSurfaceVariant
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onCreate(title, stage, deadline) },
                enabled = title.isNotBlank() && deadline.isNotBlank()
            ) { Text("Create") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )

    if (showDatePicker) {
        val initialMillis = runCatching {
            LocalDate.parse(deadline).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        }.getOrNull()
        val state = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        state.selectedDateMillis?.let { millis ->
                            deadline = Instant.ofEpochMilli(millis)
                                .atZone(ZoneOffset.UTC).toLocalDate().toString()
                        }
                        showDatePicker = false
                    },
                    enabled = state.selectedDateMillis != null
                ) { Text("Select") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Cancel") }
            }
        ) {
            DatePicker(state = state)
        }
    }
}

@Composable
private fun EditPlacementOptionDialog(
    option: PlacementOption,
    onDismiss: () -> Unit,
    onSave: (Int?, Boolean) -> Unit
) {
    var quotaText by remember { mutableStateOf(option.quota?.toString() ?: "") }
    var requiresCoc by remember { mutableStateOf(option.requiresCoc) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(option.streamName) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = quotaText,
                    onValueChange = { quotaText = it },
                    label = { Text("Seat Quota (leave blank for unlimited)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("COC Exam Required")
                    Switch(checked = requiresCoc, onCheckedChange = { requiresCoc = it })
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val parsed = quotaText.trim().toIntOrNull()?.takeIf { it > 0 }
                onSave(parsed, requiresCoc)
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun EditApplicantScoresDialog(
    application: PlacementApplication,
    onDismiss: () -> Unit,
    onSave: (Double, Double?) -> Unit
) {
    var markText by remember { mutableStateOf(application.academicMark.toString()) }
    var cocText by remember { mutableStateOf(application.cocScore?.toString() ?: "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(application.studentName) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = markText,
                    onValueChange = { markText = it },
                    label = { Text("Academic Mark / GPA Score") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = cocText,
                    onValueChange = { cocText = it },
                    label = { Text("COC Exam Score (optional)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val mark = markText.toDoubleOrNull() ?: application.academicMark
                    val coc = cocText.trim().toDoubleOrNull()
                    onSave(mark, coc)
                }
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
