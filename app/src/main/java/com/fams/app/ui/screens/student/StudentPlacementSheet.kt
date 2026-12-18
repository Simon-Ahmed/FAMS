package com.fams.app.ui.screens.student

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.fams.app.domain.model.AcademicTrack
import com.fams.app.domain.model.PlacementApplication
import com.fams.app.domain.model.PlacementCycle
import com.fams.app.domain.model.PlacementCycleStatus

@Composable
fun StudentPlacementBanner(
    cycle: PlacementCycle,
    application: PlacementApplication?,
    onOpenWizard: () -> Unit
) {
    val isPublished = cycle.status == PlacementCycleStatus.PUBLISHED
    val assigned = application?.assignedOption.orEmpty()

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = !isPublished || assigned.isBlank(), onClick = onOpenWizard),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isPublished && assigned.isNotBlank())
                MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.tertiaryContainer
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (isPublished && assigned.isNotBlank()) Icons.Default.CheckCircle else Icons.Default.AssignmentTurnedIn,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = cycle.title.ifBlank { cycle.stage.label },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                val subtitle = when {
                    isPublished && assigned.isNotBlank() ->
                        "Placed in: $assigned"
                    application != null ->
                        "Choices submitted (${application.rankedChoices.firstOrNull().orEmpty()}) • ${cycle.status.label}"
                    else ->
                        "Choice window open • Deadline: ${cycle.deadline.ifBlank { "Soon" }}"
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (!isPublished) {
                FilledTonalButton(
                    onClick = onOpenWizard,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(if (application == null) "Choose" else "Edit")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudentPlacementWizardDialog(
    cycle: PlacementCycle,
    streamName: String?,
    existingApplication: PlacementApplication?,
    onDismiss: () -> Unit,
    onSubmit: (List<String>) -> Unit
) {
    val track = remember(streamName) {
        val s = streamName.orEmpty()
        if (s.contains("Social", ignoreCase = true) || s.contains("Law", ignoreCase = true)) {
            AcademicTrack.SOCIAL_SCIENCE
        } else {
            AcademicTrack.NATURAL_SCIENCE
        }
    }

    val eligibleOptions = remember(cycle, track) {
        cycle.options.filter { it.parentTrack == track || it.parentTrack == AcademicTrack.SHARED }
    }

    val selectedChoices = remember(existingApplication, eligibleOptions) {
        mutableStateListOf<String>().apply {
            val existing = existingApplication?.rankedChoices.orEmpty()
                .filter { name -> eligibleOptions.any { it.streamName == name } }
            addAll(existing)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(cycle.title.ifBlank { cycle.stage.label })
                Text(
                    "Track: ${track.label} • Tap options in order of preference",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.heightIn(max = 380.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (selectedChoices.isNotEmpty()) {
                    Text(
                        "Your Priority: ${selectedChoices.mapIndexed { idx, s -> "${idx + 1}. $s" }.joinToString("  •  ")}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    itemsIndexed(eligibleOptions, key = { _, o -> o.streamName }) { _, option ->
                        val rank = selectedChoices.indexOf(option.streamName)
                        val isSelected = rank >= 0
                        OutlinedCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (isSelected) selectedChoices.remove(option.streamName)
                                    else selectedChoices.add(option.streamName)
                                },
                            colors = CardDefaults.outlinedCardColors(
                                containerColor = if (isSelected)
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                else MaterialTheme.colorScheme.surface
                            )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(option.streamName, style = MaterialTheme.typography.titleSmall)
                                    val info = buildString {
                                        append(if (option.requiresCoc) "COC Exam Required" else "Direct / Mark-Based")
                                        if (option.quota != null) append(" • ${option.quota} seats")
                                    }
                                    Text(
                                        info,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (isSelected) {
                                    Badge { Text("#${rank + 1}") }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSubmit(selectedChoices.toList()) },
                enabled = selectedChoices.isNotEmpty()
            ) {
                Text("Submit Choices")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
