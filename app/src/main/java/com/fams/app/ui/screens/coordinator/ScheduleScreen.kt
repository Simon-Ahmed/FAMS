package com.fams.app.ui.screens.coordinator

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScheduleScreen(
    viewModel: ScheduleViewModel = viewModel(factory = ScheduleViewModel.Factory)
) {
    val uiState by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    var selectedStep by rememberSaveable { mutableIntStateOf(0) }

    val steps = listOf(
        ScheduleStep("Setup", "Subjects, rooms and time slots", Icons.Default.Tune),
        ScheduleStep("Teachers", "Assign teachers and availability", Icons.Default.Groups),
        ScheduleStep("Review", "Generate and publish timetable", Icons.Default.CheckCircle)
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
            SchedulePageHeader(uiState)
            ScheduleStepSelector(
                steps = steps,
                selectedStep = selectedStep,
                onStepSelected = { selectedStep = it }
            )

            when (selectedStep) {
                0 -> ScheduleSetupStep(uiState, viewModel)
                1 -> TeacherAssignTab(uiState, viewModel)
                2 -> GeneratePanel(uiState, viewModel)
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
    val description: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector
)

@Composable
private fun SchedulePageHeader(uiState: ScheduleUiState) {
    val readyItems = listOf(
        uiState.sections.isNotEmpty(),
        uiState.subjects.isNotEmpty(),
        uiState.rooms.isNotEmpty(),
        uiState.timeSlots.isNotEmpty(),
        uiState.requirements.all { it.isSufficient }
    ).count { it }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.primaryContainer
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primary
                ) {
                    Icon(
                        Icons.Default.CalendarMonth,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.padding(11.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Schedule builder",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "Set up, assign, and publish in three simple steps.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Ready checklist",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    "$readyItems / 5 complete",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (readyItems == 5) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.Bold
                )
            }
            LinearProgressIndicator(
                progress = { readyItems / 5f },
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
            )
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
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        steps.forEachIndexed { index, step ->
            val selected = selectedStep == index
            FilterChip(
                selected = selected,
                onClick = { onStepSelected(index) },
                label = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            "${index + 1}. ${step.title}",
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        )
                        Text(
                            step.description,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1
                        )
                    }
                },
                leadingIcon = {
                    Icon(
                        step.icon,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                },
                modifier = Modifier.weight(1f),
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ScheduleSetupStep(uiState: ScheduleUiState, viewModel: ScheduleViewModel) {
    var selectedSection by rememberSaveable { mutableIntStateOf(0) }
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
            1 -> AcademicDataTab(uiState, viewModel)
            2 -> RequirementsPanel(uiState, viewModel)
        }
    }
}
