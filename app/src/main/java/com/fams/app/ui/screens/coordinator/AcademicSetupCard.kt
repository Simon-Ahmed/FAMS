package com.fams.app.ui.screens.coordinator

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun AcademicSetupCard(
    uiState: CoordinatorUiState,
    onNavigate: (CoordinatorSetupAction) -> Unit
) {
    var showAllSteps by rememberSaveable { mutableStateOf(false) }
    val steps = listOf(
        SetupChecklistStep(
            title = "Create and activate an academic term",
            description = "Choose the academic year, term, and date range.",
            complete = uiState.activeAcademicPeriod != null,
            action = CoordinatorSetupAction.ACADEMIC_PERIOD
        ),
        SetupChecklistStep(
            title = "Create term streams",
            description = "Add Natural Science and/or Social Science.",
            complete = uiState.academicStreams.isNotEmpty(),
            action = CoordinatorSetupAction.STREAMS
        ),
        SetupChecklistStep(
            title = "Create class sections",
            description = "Add sections under a stream.",
            complete = uiState.sections.isNotEmpty(),
            action = CoordinatorSetupAction.SECTIONS
        ),
        SetupChecklistStep(
            title = "Add courses",
            description = "Add at least one course before creating accounts.",
            complete = uiState.subjects.isNotEmpty(),
            action = CoordinatorSetupAction.SUBJECTS
        ),
        SetupChecklistStep(
            title = "Create teacher accounts",
            description = if (uiState.canProvisionTeachers) {
                "Teacher accounts are ready to be added."
            } else {
                "Available after a term, stream, section, and course are set up."
            },
            complete = uiState.teachers.isNotEmpty(),
            action = CoordinatorSetupAction.TEACHERS
        ),
        SetupChecklistStep(
            title = "Assign teachers to courses",
            description = if (uiState.teachers.isEmpty()) {
                "Create teacher accounts first."
            } else {
                "Assign at least one teacher to every course."
            },
            complete = uiState.teacherAssignmentsReady,
            action = CoordinatorSetupAction.TEACHER_ASSIGNMENTS
        ),
        SetupChecklistStep(
            title = "Enroll students",
            description = if (uiState.students.isNotEmpty() && !uiState.studentsEnrolled) {
                "Assign existing students to valid sections before adding more."
            } else if (uiState.canProvisionStudents) {
                "New student accounts must be assigned to a section."
            } else {
                "Available after every course has a teacher."
            },
            complete = uiState.studentsEnrolled,
            action = CoordinatorSetupAction.STUDENTS
        )
    )
    val completedCount = steps.count { it.complete }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Academic setup", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Complete the term, stream, and course setup before enrolling students.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    "$completedCount/${steps.size}",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            LinearProgressIndicator(
                progress = { completedCount.toFloat() / steps.size },
                modifier = Modifier.fillMaxWidth()
            )
            if (showAllSteps) {
                steps.forEach { step ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = if (step.complete) Icons.Default.CheckCircle
                            else Icons.Default.RadioButtonUnchecked,
                            contentDescription = if (step.complete) "Complete" else "Incomplete",
                            tint = if (step.complete) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(step.title, style = MaterialTheme.typography.bodyMedium)
                            Text(
                                step.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(onClick = { onNavigate(step.action) }) {
                            Text(if (step.complete) "Review" else "Open")
                        }
                    }
                }
            } else {
                val nextStep = steps.firstOrNull { !it.complete } ?: steps.first()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = if (completedCount == steps.size) Icons.Default.CheckCircle
                        else Icons.Default.RadioButtonUnchecked,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            if (completedCount == steps.size) "Setup complete" else "Next: ${nextStep.title}",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            if (completedCount == steps.size) "Review any setup item."
                            else nextStep.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    TextButton(onClick = { onNavigate(nextStep.action) }) {
                        Text(if (completedCount == steps.size) "Review" else "Open")
                    }
                }
            }
            TextButton(
                onClick = { showAllSteps = !showAllSteps },
                modifier = Modifier.align(Alignment.End)
            ) {
                Text(if (showAllSteps) "Show less" else "View all steps")
            }
        }
    }
}

private data class SetupChecklistStep(
    val title: String,
    val description: String,
    val complete: Boolean,
    val action: CoordinatorSetupAction
)
