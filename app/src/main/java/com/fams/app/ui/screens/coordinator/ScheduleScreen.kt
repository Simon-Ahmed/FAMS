package com.fams.app.ui.screens.coordinator

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.fams.app.domain.model.AcademicPeriod
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScheduleScreen(
    initialStep: Int = 0,
    navigationRequest: Int = 0,
    onActivePeriodChanged: (AcademicPeriod?) -> Unit = {},
    onAcademicStructureChanged: () -> Unit = {},
    onNavigateToSections: () -> Unit = {},
    viewModel: ScheduleViewModel = viewModel(factory = ScheduleViewModel.Factory)
) {
    val uiState by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    var selectedStep by rememberSaveable { mutableIntStateOf(initialStep) }
    var requestedSetupTab by rememberSaveable { mutableIntStateOf(0) }
    var requestedDataTab by rememberSaveable { mutableIntStateOf(0) }
    var setupNavRequest by rememberSaveable { mutableIntStateOf(0) }

    LaunchedEffect(navigationRequest) {
        selectedStep = initialStep.coerceIn(0, 3)
    }

    LaunchedEffect(uiState.activeAcademicPeriod?.id) {
        onActivePeriodChanged(uiState.activeAcademicPeriod)
    }

    val termReady = uiState.activeAcademicPeriod != null && uiState.sections.isNotEmpty()
    val setupReady = uiState.subjects.isNotEmpty() && uiState.rooms.isNotEmpty() && uiState.timeSlots.isNotEmpty()
    val teachersReady = uiState.requirements.isNotEmpty() && uiState.requirements.all { it.isSufficient }
    val reviewReady = uiState.publishedEntries.isNotEmpty()

    val steps = listOf(
        ScheduleStep("Term", Icons.Default.Event, termReady),
        ScheduleStep("Setup", Icons.Default.Tune, setupReady),
        ScheduleStep("Teachers", Icons.Default.Groups, teachersReady),
        ScheduleStep("Review", Icons.Default.CheckCircle, reviewReady)
    )

    LaunchedEffect(uiState.successMessage, uiState.errorMessage) {
        val message = uiState.successMessage ?: uiState.errorMessage
        if (message != null) {
            snackbarHostState.showSnackbar(message)
            viewModel.clearMessages()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            SchedulePageHeader(
                uiState = uiState,
                onJumpTo = { step, setupTab, dataTab ->
                    selectedStep = step
                    if (step == 1) {
                        requestedSetupTab = setupTab
                        requestedDataTab = dataTab
                        setupNavRequest++
                    }
                }
            )
            ScheduleStepSelector(
                steps = steps,
                selectedStep = selectedStep,
                onStepSelected = { selectedStep = it }
            )

            Box(modifier = Modifier.weight(1f)) {
                when (selectedStep) {
                    0 -> AcademicPeriodStep(
                        uiState = uiState,
                        viewModel = viewModel,
                        onAcademicStructureChanged = onAcademicStructureChanged,
                        onNavigateToSections = onNavigateToSections
                    )
                    1 -> ScheduleSetupStep(
                        uiState = uiState,
                        viewModel = viewModel,
                        initialSection = requestedSetupTab,
                        initialDataSection = requestedDataTab,
                        navigationRequest = setupNavRequest
                    )
                    2 -> TeacherAssignTab(uiState, viewModel)
                    3 -> GeneratePanel(uiState, viewModel)
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }
}

private data class ScheduleStep(
    val title: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val isCompleted: Boolean = false
)

private data class ReadinessCheckItem(
    val label: String,
    val isReady: Boolean,
    val step: Int,
    val setupTab: Int = 0,
    val dataTab: Int = 0
)

@Composable
private fun SchedulePageHeader(
    uiState: ScheduleUiState,
    onJumpTo: (step: Int, setupTab: Int, dataTab: Int) -> Unit
) {
    val checklist = listOf(
        ReadinessCheckItem("Active term", uiState.activeAcademicPeriod != null, step = 0),
        ReadinessCheckItem("Sections", uiState.sections.isNotEmpty(), step = 0),
        ReadinessCheckItem("Subjects", uiState.subjects.isNotEmpty(), step = 1, setupTab = 1, dataTab = 0),
        ReadinessCheckItem("Rooms", uiState.rooms.isNotEmpty(), step = 1, setupTab = 1, dataTab = 1),
        ReadinessCheckItem("Time slots", uiState.timeSlots.isNotEmpty(), step = 1, setupTab = 1, dataTab = 2),
        ReadinessCheckItem(
            "Teacher coverage",
            uiState.requirements.isNotEmpty() && uiState.requirements.all { it.isSufficient },
            step = 2
        )
    )
    val readyItems = checklist.count { it.isReady }
    var showChecklist by rememberSaveable { mutableStateOf(false) }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.primaryContainer
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primary
                ) {
                    Icon(
                        Icons.Default.CalendarMonth,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.padding(9.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Schedule builder",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        uiState.activeAcademicPeriod?.displayName
                            ?: "Create an academic year and term to begin scheduling.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showChecklist = !showChecklist },
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Ready $readyItems/6",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (readyItems == 6) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.Bold
                )
                LinearProgressIndicator(
                    progress = { readyItems / 6f },
                    modifier = Modifier.weight(1f),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                )
                Icon(
                    if (showChecklist) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (showChecklist) "Hide readiness checklist" else "Show readiness checklist",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }

            AnimatedVisibility(visible = showChecklist) {
                Column(
                    modifier = Modifier.padding(top = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        "Tap any item to jump to its setup section:",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    checklist.chunked(2).forEach { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            rowItems.forEach { item ->
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable {
                                            onJumpTo(item.step, item.setupTab, item.dataTab)
                                            showChecklist = false
                                        },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (item.isReady)
                                        MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)
                                    else MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            if (item.isReady) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                                            contentDescription = null,
                                            modifier = Modifier.size(15.dp),
                                            tint = if (item.isReady) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.error
                                        )
                                        Text(
                                            item.label,
                                            style = MaterialTheme.typography.labelMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            color = if (item.isReady) MaterialTheme.colorScheme.onSurface
                                            else MaterialTheme.colorScheme.onErrorContainer
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ScheduleStepSelector(
    steps: List<ScheduleStep>,
    selectedStep: Int,
    onStepSelected: (Int) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        steps.forEachIndexed { index, step ->
            val selected = selectedStep == index
            FilterChip(
                selected = selected,
                onClick = { onStepSelected(index) },
                label = {
                    Text(
                        "${index + 1}. ${step.title}",
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1
                    )
                },
                leadingIcon = {
                    Icon(
                        step.icon,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                },
                trailingIcon = if (step.isCompleted && !selected) {
                    {
                        Icon(
                            Icons.Default.CheckCircle,
                            contentDescription = "Completed",
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                } else null,
                shape = RoundedCornerShape(14.dp),
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                    selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimary
                )
            )
        }
    }
}

@Composable
private fun AcademicPeriodStep(
    uiState: ScheduleUiState,
    viewModel: ScheduleViewModel,
    onAcademicStructureChanged: () -> Unit,
    onNavigateToSections: () -> Unit
) {
    var showCreateDialog by rememberSaveable { mutableStateOf(false) }
    var periodToActivate by remember { mutableStateOf<AcademicPeriod?>(null) }
    var showAddSectionDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (uiState.activeAcademicPeriod == null)
                        MaterialTheme.colorScheme.secondaryContainer
                    else MaterialTheme.colorScheme.primaryContainer
                )
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        if (uiState.activeAcademicPeriod == null) "No active term"
                        else "Active academic period",
                        style = MaterialTheme.typography.labelLarge
                    )
                    Text(
                        uiState.activeAcademicPeriod?.displayName ?: "Create and activate a term",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        "Schedules published while this period is active will be kept with it.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        item {
            Button(
                onClick = { showCreateDialog = true },
                enabled = !uiState.isLoading,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            ) {
                Icon(Icons.Default.Add, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Create academic year / term")
            }
        }

        item {
            AcademicStructureTree(
                uiState = uiState,
                viewModel = viewModel,
                onAcademicStructureChanged = onAcademicStructureChanged,
                onNavigateToSections = onNavigateToSections,
                onActivatePeriod = { periodToActivate = it },
                onAddSection = { showAddSectionDialog = true }
            )
        }
    }

    if (showCreateDialog) {
        CreateAcademicPeriodDialog(
            onDismiss = { showCreateDialog = false },
            onCreate = { year, term, start, end ->
                viewModel.createAcademicPeriod(year, term, start, end)
                showCreateDialog = false
            }
        )
    }

    if (showAddSectionDialog) {
        AddSectionDialog(
            streams = uiState.academicStreams,
            subjects = uiState.subjects,
            onDismiss = { showAddSectionDialog = false },
            onConfirm = { name, capacity, streamId ->
                viewModel.createSection(
                    name = name,
                    capacity = capacity,
                    streamId = streamId,
                    onCreated = onAcademicStructureChanged
                )
                showAddSectionDialog = false
            }
        )
    }

    periodToActivate?.let { period ->
        AlertDialog(
            onDismissRequest = { periodToActivate = null },
            title = { Text("Activate ${period.displayName}?") },
            text = {
                Text(
                    if (uiState.academicPeriods.none { it.isActive }) {
                        "This will make the period active. Existing schedules without a term will remain accessible under this first period."
                    } else {
                        "New schedules will be saved under this period, and teachers and students will see its published timetable."
                    }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.activateAcademicPeriod(period.id)
                        periodToActivate = null
                    }
                ) { Text("Activate") }
            },
            dismissButton = {
                TextButton(onClick = { periodToActivate = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun AcademicStructureTree(
    uiState: ScheduleUiState,
    viewModel: ScheduleViewModel,
    onAcademicStructureChanged: () -> Unit,
    onNavigateToSections: () -> Unit,
    onActivatePeriod: (AcademicPeriod) -> Unit,
    onAddSection: () -> Unit
) {
    var expandedYear by rememberSaveable { mutableStateOf("") }
    var expandedTermId by rememberSaveable { mutableStateOf("") }
    var expandedStreamId by rememberSaveable { mutableStateOf("") }
    var expandedLegacyTermId by rememberSaveable { mutableStateOf("") }
    var streamForCourses by remember { mutableStateOf<com.fams.app.domain.model.AcademicStream?>(null) }

    LaunchedEffect(uiState.activeAcademicPeriod?.id) {
        uiState.activeAcademicPeriod?.let { period ->
            expandedYear = period.academicYear
            expandedTermId = period.id
        }
    }

    val years = uiState.academicPeriods
        .groupBy { it.academicYear }
        .entries
        .sortedByDescending { it.key }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text("Academic structure", style = MaterialTheme.typography.titleMedium)
        if (years.isEmpty()) {
            Text(
                "Create an academic year and term to start building the structure.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        years.forEach { (year, periods) ->
            val sectionCount = periods.sumOf {
                uiState.sectionsByPeriodId[it.id].orEmpty().size
            }
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        expandedYear = if (expandedYear == year) "" else year
                    },
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer
                )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        if (expandedYear == year) Icons.Default.ExpandMore
                        else Icons.Default.ChevronRight,
                        contentDescription = if (expandedYear == year) "Collapse year" else "Expand year"
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 8.dp)
                    ) {
                        Text(year, style = MaterialTheme.typography.titleMedium)
                        Text(
                            "${periods.size} terms • $sectionCount sections",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (expandedYear == year) {
                periods.forEach { period ->
                    val periodStreams = uiState.streamsByPeriodId[period.id].orEmpty()
                    val periodSections = uiState.sectionsByPeriodId[period.id].orEmpty()
                    val isActivePeriod = period.id == uiState.activeAcademicPeriod?.id

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 18.dp)
                            .clickable {
                                expandedTermId =
                                    if (expandedTermId == period.id) "" else period.id
                            },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            if (expandedTermId == period.id) Icons.Default.ExpandMore
                            else Icons.Default.ChevronRight,
                            contentDescription = if (expandedTermId == period.id) {
                                "Collapse term"
                            } else {
                                "Expand term"
                            },
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 6.dp, vertical = 8.dp)
                        ) {
                            Text(period.termName, style = MaterialTheme.typography.titleSmall)
                            Text(
                                "${period.startDate} – ${period.endDate} • " +
                                    "${periodStreams.size} streams • " +
                                    "${periodSections.size} sections",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (isActivePeriod) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Text(
                                    "Active",
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        } else {
                            TextButton(
                                onClick = { onActivatePeriod(period) },
                                enabled = !uiState.isLoading
                            ) { Text("Activate") }
                        }
                    }

                    if (expandedTermId == period.id) {
                        if (isActivePeriod) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(start = 42.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (periodStreams.none {
                                        it.name.equals("Natural Science", ignoreCase = true)
                                    }
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            viewModel.createAcademicStream(
                                                "Natural Science",
                                                onCreated = onAcademicStructureChanged
                                            )
                                        },
                                        enabled = !uiState.isLoading
                                    ) { Text("Add Natural Science") }
                                }
                                if (periodStreams.none {
                                        it.name.equals("Social Science", ignoreCase = true)
                                    }
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            viewModel.createAcademicStream(
                                                "Social Science",
                                                onCreated = onAcademicStructureChanged
                                            )
                                        },
                                        enabled = !uiState.isLoading
                                    ) { Text("Add Social Science") }
                                }
                            }
                        }

                        if (periodStreams.isEmpty() &&
                            periodSections.none { it.streamId.isBlank() }
                        ) {
                            Text(
                                if (isActivePeriod) {
                                    "Add a stream to organize sections under this term."
                                } else {
                                    "No streams have been created for this term."
                                },
                                modifier = Modifier.padding(start = 66.dp, top = 4.dp),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        periodStreams.forEach { stream ->
                            val streamSections =
                                periodSections.filter { it.streamId == stream.id }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 42.dp)
                                    .clickable {
                                        expandedStreamId =
                                            if (expandedStreamId == stream.id) "" else stream.id
                                    },
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    if (expandedStreamId == stream.id) Icons.Default.ExpandMore
                                    else Icons.Default.ChevronRight,
                                    contentDescription = if (expandedStreamId == stream.id) {
                                        "Collapse stream"
                                    } else {
                                        "Expand stream"
                                    },
                                    tint = MaterialTheme.colorScheme.tertiary
                                )
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(horizontal = 6.dp, vertical = 8.dp)
                                ) {
                                    Text(stream.name, style = MaterialTheme.typography.titleSmall)
                                    val meta = buildList {
                                        add("${streamSections.size} sections")
                                        if (stream.subjectIds.isNotEmpty()) add("${stream.subjectIds.size} courses")
                                        if (stream.requiresCoc) add("COC required")
                                        if (stream.quota != null) add("Quota ${stream.quota}")
                                    }.joinToString(" • ")
                                    Text(
                                        meta,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (isActivePeriod) {
                                    if (uiState.subjects.isNotEmpty()) {
                                        TextButton(
                                            onClick = { streamForCourses = stream },
                                            enabled = !uiState.isLoading
                                        ) { Text("Courses") }
                                    }
                                    TextButton(
                                        onClick = {
                                            viewModel.deleteAcademicStream(
                                                stream,
                                                onDeleted = onAcademicStructureChanged
                                            )
                                        },
                                        enabled = streamSections.isEmpty() && !uiState.isLoading
                                    ) { Text("Remove") }
                                }
                            }

                            if (expandedStreamId == stream.id) {
                                if (streamSections.isEmpty()) {
                                    Text(
                                        "No sections in this stream yet.",
                                        modifier = Modifier.padding(
                                            start = 90.dp,
                                            top = 4.dp,
                                            bottom = 8.dp
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                } else {
                                    streamSections.forEach { section ->
                                        OutlinedCard(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(start = 74.dp, bottom = 4.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(10.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(
                                                    Icons.Default.Groups,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary
                                                )
                                                Column(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .padding(start = 10.dp)
                                                ) {
                                                    Text(
                                                        section.name,
                                                        style = MaterialTheme.typography.titleSmall
                                                    )
                                                    Text(
                                                        "${section.studentCount} / " +
                                                            "${section.maxCapacity} students",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme
                                                            .onSurfaceVariant
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        val legacySections = periodSections.filter { it.streamId.isBlank() }
                        if (legacySections.isNotEmpty()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 42.dp)
                                    .clickable {
                                        expandedLegacyTermId =
                                            if (expandedLegacyTermId == period.id) "" else period.id
                                    },
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    if (expandedLegacyTermId == period.id) {
                                        Icons.Default.ExpandMore
                                    } else {
                                        Icons.Default.ChevronRight
                                    },
                                    contentDescription = null
                                )
                                Text(
                                    "Other / legacy sections (${legacySections.size})",
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
                                    style = MaterialTheme.typography.titleSmall
                                )
                            }
                            if (expandedLegacyTermId == period.id) {
                                legacySections.forEach { section ->
                                    OutlinedCard(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 74.dp, bottom = 4.dp)
                                    ) {
                                        Text(
                                            "${section.name} • ${section.studentCount} / " +
                                                "${section.maxCapacity} students",
                                            modifier = Modifier.padding(10.dp),
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                    }
                                }
                            }
                        }

                        if (isActivePeriod && periodStreams.isNotEmpty()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 42.dp, top = 4.dp, bottom = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = onAddSection,
                                    enabled = !uiState.isLoading
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null)
                                    Spacer(Modifier.width(6.dp))
                                    Text("Add section")
                                }
                                TextButton(onClick = onNavigateToSections) {
                                    Text("Manage sections")
                                }
                            }
                        }
                    }
                    HorizontalDivider(modifier = Modifier.padding(start = 24.dp))
                }
            }
        }
    }

    streamForCourses?.let { stream ->
        StreamCoursesChecklistDialog(
            stream = stream,
            subjects = uiState.subjects,
            onDismiss = { streamForCourses = null },
            onSave = { subjectIds ->
                viewModel.updateStreamSubjects(
                    stream = stream,
                    subjectIds = subjectIds,
                    onUpdated = onAcademicStructureChanged
                )
                streamForCourses = null
            }
        )
    }
}

@Composable
private fun CreateAcademicPeriodDialog(
    onDismiss: () -> Unit,
    onCreate: (String, String, String, String) -> Unit
) {
    var academicYear by rememberSaveable { mutableStateOf("") }
    var termName by rememberSaveable { mutableStateOf("Semester 1") }
    var startDate by rememberSaveable { mutableStateOf("") }
    var endDate by rememberSaveable { mutableStateOf("") }
    var showStartDatePicker by remember { mutableStateOf(false) }
    var showEndDatePicker by remember { mutableStateOf(false) }

    val startMillis = startDate.toDateMillis()
    val endMillis = endDate.toDateMillis()
    val dateRangeError = startMillis != null && endMillis != null && endMillis < startMillis

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create academic period") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = academicYear,
                    onValueChange = { academicYear = it },
                    label = { Text("Academic year (e.g. 2026/2027)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = termName,
                    onValueChange = { termName = it },
                    label = { Text("Term (e.g. Semester 1)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showStartDatePicker = true }
                ) {
                    OutlinedTextField(
                        value = startDate,
                        onValueChange = {},
                        enabled = false,
                        readOnly = true,
                        label = { Text("Start date") },
                        placeholder = { Text("Select start date") },
                        trailingIcon = {
                            Icon(Icons.Default.CalendarMonth, contentDescription = "Choose start date")
                        },
                        colors = OutlinedTextFieldDefaults.colors(
                            disabledTextColor = MaterialTheme.colorScheme.onSurface,
                            disabledBorderColor = MaterialTheme.colorScheme.outline,
                            disabledLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            disabledPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            disabledTrailingIconColor = MaterialTheme.colorScheme.onSurfaceVariant
                        ),
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showEndDatePicker = true }
                ) {
                    OutlinedTextField(
                        value = endDate,
                        onValueChange = {},
                        enabled = false,
                        readOnly = true,
                        isError = dateRangeError,
                        label = { Text("End date") },
                        placeholder = { Text("Select end date") },
                        supportingText = if (dateRangeError) {
                            { Text("End date must be on or after start date") }
                        } else null,
                        trailingIcon = {
                            Icon(Icons.Default.CalendarMonth, contentDescription = "Choose end date")
                        },
                        colors = OutlinedTextFieldDefaults.colors(
                            disabledTextColor = MaterialTheme.colorScheme.onSurface,
                            disabledBorderColor = if (dateRangeError) MaterialTheme.colorScheme.error
                            else MaterialTheme.colorScheme.outline,
                            disabledLabelColor = if (dateRangeError) MaterialTheme.colorScheme.error
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            disabledPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            disabledTrailingIconColor = if (dateRangeError) MaterialTheme.colorScheme.error
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        ),
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onCreate(academicYear, termName, startDate, endDate) },
                enabled = academicYear.isNotBlank() && termName.isNotBlank() &&
                    startDate.isNotBlank() && endDate.isNotBlank() && !dateRangeError
            ) { Text("Create") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )

    if (showStartDatePicker) {
        AcademicDatePickerDialog(
            title = "Select start date",
            initialDateMillis = startDate.toDateMillis(),
            onDismiss = { showStartDatePicker = false },
            onSelect = { millis ->
                startDate = millis.toIsoDate()
                showStartDatePicker = false
            }
        )
    }

    if (showEndDatePicker) {
        AcademicDatePickerDialog(
            title = "Select end date",
            initialDateMillis = endDate.toDateMillis(),
            onDismiss = { showEndDatePicker = false },
            onSelect = { millis ->
                endDate = millis.toIsoDate()
                showEndDatePicker = false
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AcademicDatePickerDialog(
    title: String,
    initialDateMillis: Long?,
    onDismiss: () -> Unit,
    onSelect: (Long) -> Unit
) {
    val state = rememberDatePickerState(initialSelectedDateMillis = initialDateMillis)
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = { state.selectedDateMillis?.let(onSelect) },
                enabled = state.selectedDateMillis != null
            ) {
                Text("Select")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    ) {
        DatePicker(
            state = state,
            title = { Text(title, modifier = Modifier.padding(start = 24.dp, top = 16.dp)) }
        )
    }
}

private fun String.toDateMillis(): Long? = runCatching {
    LocalDate.parse(this)
        .atStartOfDay(ZoneOffset.UTC)
        .toInstant()
        .toEpochMilli()
}.getOrNull()

private fun Long.toIsoDate(): String =
    Instant.ofEpochMilli(this).atZone(ZoneOffset.UTC).toLocalDate().toString()

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ScheduleSetupStep(
    uiState: ScheduleUiState,
    viewModel: ScheduleViewModel,
    initialSection: Int = 0,
    initialDataSection: Int = 0,
    navigationRequest: Int = 0
) {
    var selectedSection by rememberSaveable { mutableIntStateOf(initialSection.coerceIn(0, 2)) }
    LaunchedEffect(navigationRequest) {
        if (navigationRequest > 0) {
            selectedSection = initialSection.coerceIn(0, 2)
        }
    }
    val setupSections = listOf("Workload", "Academic data", "Requirements")

    Column(modifier = Modifier.fillMaxSize()) {
        SecondaryTabRow(selectedTabIndex = selectedSection) {
            setupSections.forEachIndexed { index, label ->
                Tab(
                    selected = selectedSection == index,
                    onClick = { selectedSection = index },
                    text = { Text(label) }
                )
            }
        }

        when (selectedSection) {
            0 -> ConfigPanel(uiState, viewModel)
            1 -> AcademicDataTab(
                uiState = uiState,
                viewModel = viewModel,
                initialSection = initialDataSection,
                sectionRequest = navigationRequest
            )
            2 -> RequirementsPanel(uiState, viewModel)
        }
    }
}
