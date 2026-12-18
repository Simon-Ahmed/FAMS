package com.fams.app.ui.screens.classrep

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.fams.app.domain.model.*
import com.fams.app.ui.components.FamsStatCard
import com.fams.app.ui.i18n.LocalAppStrings
import com.fams.app.ui.shared.schedule.AcademicScheduleScreen
import java.text.SimpleDateFormat
import java.util.*

// ── Home Screen ───────────────────────────────────────────────────────────────

@Composable
fun ClassRepHomeScreen(
    state: ClassRepUiState,
    viewModel: ClassRepViewModel,
    onNavigateToTab: (Int) -> Unit = {}
) {
    val presentCount = state.attendanceRecords.count { it.status == AttendanceStatus.PRESENT }
    val myAttendanceRate = if (state.attendanceRecords.isEmpty()) 0
    else ((presentCount.toFloat() / state.attendanceRecords.size) * 100f).toInt()

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item {
            Text("Class Rep — ${state.currentUser?.fullName ?: ""}",
                style = MaterialTheme.typography.headlineSmall)
            Text(SimpleDateFormat("EEEE, MMM d", Locale.getDefault()).format(Date()),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FamsStatCard(
                    Modifier
                        .weight(1f)
                        .clickable { onNavigateToTab(1) },
                    Icons.Default.Today,
                    "Today's Classes",
                    state.todayClasses.size.toString(),
                    MaterialTheme.colorScheme.primaryContainer
                )
                FamsStatCard(
                    Modifier
                        .weight(1f)
                        .clickable { onNavigateToTab(2) },
                    Icons.Default.BarChart,
                    "My Attendance",
                    "$myAttendanceRate%",
                    MaterialTheme.colorScheme.secondaryContainer
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FamsStatCard(
                    Modifier
                        .weight(1f)
                        .clickable { onNavigateToTab(2) },
                    Icons.Default.Assignment,
                    "Assignments",
                    state.assignments.size.toString(),
                    MaterialTheme.colorScheme.tertiaryContainer
                )
                FamsStatCard(
                    Modifier
                        .weight(1f)
                        .clickable { onNavigateToTab(3) },
                    Icons.Default.Campaign,
                    "Announcements",
                    state.announcements.size.toString(),
                    MaterialTheme.colorScheme.surfaceVariant
                )
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Today's Classes", style = MaterialTheme.typography.titleMedium)
                if (state.schedule.isNotEmpty()) {
                    TextButton(
                        onClick = { onNavigateToTab(1) },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                    ) {
                        Text("Full Schedule")
                    }
                }
            }
        }
        if (state.todayClasses.isEmpty()) {
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        "No classes scheduled today",
                        modifier = Modifier.padding(16.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        items(state.todayClasses, key = { it.id.ifBlank { "${it.day}_${it.startTime}_${it.subjectId}" } }) { entry ->
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onNavigateToTab(1) }
            ) {
                Row(modifier = Modifier.padding(12.dp).fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(entry.subjectName, style = MaterialTheme.typography.titleSmall)
                        Text("${entry.teacherName} • ${entry.startTime}–${entry.endTime}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(
                        entry.roomName,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Announcements", style = MaterialTheme.typography.titleMedium)
                if (state.announcements.isNotEmpty()) {
                    TextButton(
                        onClick = { onNavigateToTab(3) },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                    ) {
                        Text("View All")
                    }
                }
            }
        }
        if (state.announcements.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Text(
                        "No announcements posted yet.",
                        modifier = Modifier.padding(16.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            items(state.announcements.take(3), key = { it.id }) { ann ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onNavigateToTab(3) }
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(ann.title, style = MaterialTheme.typography.titleSmall)
                        Text(ann.body, style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                        Text("— ${ann.authorName}", style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }
}

// ── Schedule Screen ───────────────────────────────────────────────────────────

@Composable
fun ClassRepScheduleScreen(state: ClassRepUiState) {
    AcademicScheduleScreen(
        schedule = state.schedule,
        todayClasses = state.todayClasses,
        isLoading = state.isLoading
    )
}

// ── Chat Screen ───────────────────────────────────────────────────────────────

@Composable
fun ClassRepChatScreen(state: ClassRepUiState, viewModel: ClassRepViewModel) {
    com.fams.app.ui.screens.shared.SharedChatScreen(
        currentUserId = state.currentUser?.uid ?: "",
        currentUserName = state.currentUser?.fullName ?: "",
        chatThreads = state.chatThreads,
        messages = state.messages,
        availableUsers = state.availableUsers,
        onLoadMessages = { otherId -> viewModel.loadMessages(otherId) },
        onSendMessage = { receiverId, receiverName, text ->
            viewModel.sendMessage(receiverId, receiverName, text)
        },
        onLoadAvailableUsers = { viewModel.loadAvailableUsers() }
    )
}
