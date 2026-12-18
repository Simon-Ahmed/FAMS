package com.fams.app.ui.screens.teacher

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.fams.app.domain.model.*
import com.fams.app.ui.screens.shared.AnnouncementSectionOption
import com.fams.app.ui.screens.shared.AnnouncementsScreen

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TeacherClassesScreen(state: TeacherUiState, viewModel: TeacherViewModel) {
    val classes = state.classSections
    val allSubjects = state.schedule.map { it.subjectId }.distinct().size
    val yearGroups = classes.groupBy { it.academicYear }
    val orderedYears = yearGroups.keys.sortedWith(
        compareBy<String> { it == "Academic year unavailable" }
            .thenByDescending { it }
    )

    var selectedSection by remember { mutableStateOf<Pair<String, String>?>(null) }
    var selectedTab by remember { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }
    var expandedYears by remember { mutableStateOf<Set<String>>(emptySet()) }
    var expandedStreams by remember { mutableStateOf<Set<String>>(emptySet()) }

    BackHandler(enabled = selectedSection != null) {
        selectedSection = null
    }

    LaunchedEffect(orderedYears) {
        if (expandedYears.isEmpty() && orderedYears.isNotEmpty()) {
            val firstYear = orderedYears.first()
            expandedYears = setOf(firstYear)
            val firstStream = yearGroups[firstYear]
                ?.groupBy { it.streamKey }
                ?.keys
                ?.firstOrNull()
            if (firstStream != null) {
                expandedStreams = setOf("$firstYear::$firstStream")
            }
        }
    }

    val filteredClasses = remember(classes, searchQuery) {
        if (searchQuery.isBlank()) classes
        else classes.filter { cs ->
            cs.sectionName.contains(searchQuery, ignoreCase = true) ||
                cs.streamName.contains(searchQuery, ignoreCase = true) ||
                cs.subjectNames.any { it.contains(searchQuery, ignoreCase = true) }
        }
    }
    val filteredYearGroups = remember(filteredClasses) { filteredClasses.groupBy { it.academicYear } }
    val filteredOrderedYears = remember(filteredYearGroups) {
        filteredYearGroups.keys.sortedWith(
            compareBy<String> { it == "Academic year unavailable" }
                .thenByDescending { it }
        )
    }

    // Handle quick action pre-selection from Home screen
    LaunchedEffect(state.quickActionSubTab, state.quickActionSectionId, classes) {
        val subTab = state.quickActionSubTab
        val sectionId = state.quickActionSectionId
        if (subTab != null) {
            selectedTab = subTab
            // Auto-select section: use provided sectionId or first available
            val target = if (sectionId != null)
                classes.firstOrNull { it.sectionId == sectionId }
            else classes.firstOrNull()
            if (target != null) {
                selectedSection = target.sectionId to target.sectionName
                viewModel.loadSectionData(target.sectionId)
            }
        }
    }

    if (selectedSection == null) {
        // Section list
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                SectionOverview(
                    sectionCount = classes.size,
                    subjectCount = allSubjects
                )
            }

            item {
                Text(
                    "My classes",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    "Choose a class to manage attendance, materials, and assessments.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            state.classGroupingError?.let { error ->
                item {
                    Text(
                        "Some class grouping details could not be loaded: $error",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }

            if (classes.isNotEmpty()) {
                item {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text("Search section, stream, or subject") },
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
                }
            }

            if (filteredClasses.isEmpty()) {
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Column(
                            modifier = Modifier.padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Default.School,
                                contentDescription = null,
                                modifier = Modifier.size(48.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                if (classes.isEmpty()) "No classes assigned" else "No matching classes",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                if (classes.isEmpty()) "The coordinator needs to publish a schedule before you can manage your classes."
                                else "Try a different section or subject name.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            if (searchQuery.isNotBlank()) {
                                TextButton(onClick = { searchQuery = "" }) {
                                    Text("Clear search")
                                }
                            }
                        }
                    }
                }
            } else {
                val isSearching = searchQuery.isNotBlank()
                filteredOrderedYears.forEach { academicYear ->
                    val yearSections = filteredYearGroups.getValue(academicYear)
                    val yearExpanded = isSearching || academicYear in expandedYears
                    item(key = "academic-year:$academicYear") {
                        HierarchyHeader(
                            title = academicYear,
                            subtitle = "${yearSections.size} sections",
                            icon = Icons.Default.DateRange,
                            expanded = yearExpanded,
                            modifier = Modifier.padding(horizontal = 16.dp),
                            onClick = {
                                expandedYears = if (yearExpanded) {
                                    expandedYears - academicYear
                                } else {
                                    expandedYears + academicYear
                                }
                            }
                        )
                    }

                    if (yearExpanded) {
                        val streamGroups = yearSections
                            .groupBy { it.streamKey }
                            .toList()
                            .sortedBy { (_, streamSections) ->
                                streamSections.first().streamName.lowercase()
                            }
                        streamGroups.forEach { (streamKey, streamSections) ->
                            val expandedKey = "$academicYear::$streamKey"
                            val streamExpanded = isSearching || expandedKey in expandedStreams
                            item(key = "stream:$expandedKey") {
                                HierarchyHeader(
                                    title = streamSections.first().streamName,
                                    subtitle = "${streamSections.size} sections",
                                    icon = Icons.Default.Groups,
                                    expanded = streamExpanded,
                                    modifier = Modifier.padding(start = 32.dp, end = 16.dp),
                                    onClick = {
                                        expandedStreams = if (streamExpanded) {
                                            expandedStreams - expandedKey
                                        } else {
                                            expandedStreams + expandedKey
                                        }
                                    }
                                )
                            }

                            if (streamExpanded) {
                                items(
                                    streamSections.sortedBy { it.sectionName },
                                    key = { "section:${it.sectionId}" }
                                ) { classSection ->
                                    SectionCard(
                                        name = classSection.sectionName,
                                        subjects = classSection.subjectNames,
                                        modifier = Modifier.padding(start = 48.dp),
                                        onClick = {
                                            selectedSection =
                                                classSection.sectionId to classSection.sectionName
                                            viewModel.loadSectionData(classSection.sectionId)
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(8.dp)) }
        }
    } else {
        val (sectionId, sectionName) = selectedSection!!

        Column(modifier = Modifier.fillMaxSize()) {
            // Header
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.primary
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { selectedSection = null }) {
                            Icon(
                                Icons.Default.ArrowBack,
                                contentDescription = "Back",
                                tint = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                sectionName,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            val subjects = state.schedule
                                .filter { it.sectionId == sectionId }
                                .map { it.subjectName }.distinct()
                            Text(
                                subjects.joinToString(" • "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.82f)
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.16f)
                        ) {
                            Icon(
                                Icons.Default.Class,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                }
            }

            ScrollableTabRow(
                selectedTabIndex = selectedTab,
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.primary,
                edgePadding = 12.dp
            ) {
                val tabs = listOf(
                    "Attendance", "Materials", "Assignments", "Quizzes", "Grades", "Announcements"
                )
                tabs.forEachIndexed { i, t ->
                    Tab(
                        selected = selectedTab == i,
                        onClick = { selectedTab = i },
                        text = {
                            Text(
                                t,
                                maxLines = 1,
                                fontWeight = if (selectedTab == i) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    )
                }
            }

            when (selectedTab) {
                0 -> AttendanceTab(state, viewModel, sectionId)
                1 -> MaterialsTab(state, viewModel, sectionId)
                2 -> AssignmentsTab(state, viewModel, sectionId)
                3 -> QuizzesTab(state, viewModel, sectionId)
                4 -> GradesTab(state, viewModel, sectionId)
                5 -> AnnouncementsScreen(
                    announcements = state.announcements,
                    currentUserId = state.currentUser?.uid ?: "",
                    currentUserName = state.currentUser?.fullName ?: "",
                    canPost = true,
                    targetRole = "sections",
                    onPost = { _, _ -> },
                    onReply = { announcementId, message ->
                        viewModel.replyToAnnouncement(
                            announcementId,
                            AnnouncementReply(
                                authorId = state.currentUser?.uid ?: "",
                                authorName = state.currentUser?.fullName ?: "",
                                message = message
                            ),
                            sectionId
                        )
                    },
                    sectionOptions = state.classSections.map { classSection ->
                        AnnouncementSectionOption(
                            id = classSection.sectionId,
                            name = "${classSection.academicYear} · ${classSection.streamName} · ${classSection.sectionName}"
                        )
                    },
                    initialSectionIds = setOf(sectionId),
                    onPostToSections = { title, body, targetSectionIds ->
                        viewModel.postAnnouncement(
                            Announcement(
                                title = title,
                                body = body,
                                authorId = state.currentUser?.uid ?: "",
                                authorName = state.currentUser?.fullName ?: "",
                                targetRole = "sections",
                                targetSections = targetSectionIds
                            ),
                            sectionId
                        )
                    }
                )
            }
        }
    }
}

@Composable
private fun HierarchyHeader(
    title: String,
    subtitle: String,
    icon: ImageVector,
    expanded: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    ElevatedCard(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        onClick = onClick
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(10.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                contentDescription = if (expanded) "Collapse group" else "Expand group",
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SectionOverview(sectionCount: Int, subjectCount: Int) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.primaryContainer
    ) {
        Row(
            modifier = Modifier.padding(18.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primary
            ) {
                Icon(
                    Icons.Default.School,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.padding(12.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "Class workspace",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    "$sectionCount sections · $subjectCount subjects",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun SectionCard(
    name: String,
    subjects: List<String>,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    ElevatedCard(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        onClick = onClick
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Icon(
                    Icons.Default.Class,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(12.dp)
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    subjects.joinToString(" • "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Icon(
                Icons.Default.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
