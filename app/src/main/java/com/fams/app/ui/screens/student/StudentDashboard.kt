package com.fams.app.ui.screens.student

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.fams.app.ui.components.NotificationsSheet
import com.fams.app.ui.i18n.LocalAppStrings
import com.fams.app.ui.screens.shared.AnnouncementsScreen

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudentDashboard(
    isDarkTheme: Boolean,
    onThemeToggle: () -> Unit,
    onSignOut: () -> Unit,
    viewModel: StudentViewModel = viewModel(factory = StudentViewModel.Factory)
) {
    val state by viewModel.state.collectAsState()
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var showNotifications by remember { mutableStateOf(false) }
    val saveableStateHolder = rememberSaveableStateHolder()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.successMessage, state.errorMessage) {
        val msg = state.successMessage ?: state.errorMessage
        if (msg != null) { snackbarHostState.showSnackbar(msg); viewModel.clearMessages() }
    }

    // Full-screen quiz takeover
    if (state.activeQuiz != null) {
        QuizTakingScreen(
            quiz = state.activeQuiz!!,
            onSubmit = { answers -> viewModel.submitQuiz(answers) },
            quizSessions = state.quizSessions.filter { it.quizId == state.activeQuiz!!.id },
            currentUserId = state.currentUser?.uid ?: ""
        )
        return
    }

    val strings = LocalAppStrings.current
    val tabs = listOf(
        strings.home to Icons.Default.Home,
        strings.schedule to Icons.Default.CalendarMonth,
        strings.courses to Icons.Default.MenuBook,
        strings.chat to Icons.Default.Forum,
        strings.profile to Icons.Default.Apps
    )

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(tabs[selectedTab].first) },
                actions = {
                    val unread = state.notifications.count { !it.isRead }
                    BadgedBox(badge = { if (unread > 0) Badge { Text(unread.toString()) } }) {
                        IconButton(onClick = { showNotifications = true }) {
                            Icon(Icons.Default.Notifications, contentDescription = "Notifications")
                        }
                    }
                    IconButton(onClick = onThemeToggle) {
                        Icon(
                            if (isDarkTheme) Icons.Default.LightMode else Icons.Default.DarkMode,
                            contentDescription = "Toggle theme"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    titleContentColor = MaterialTheme.colorScheme.onPrimary,
                    actionIconContentColor = MaterialTheme.colorScheme.onPrimary
                )
            )
        },
        bottomBar = {
            NavigationBar {
                tabs.forEachIndexed { i, (label, icon) ->
                    NavigationBarItem(
                        selected = selectedTab == i,
                        onClick = { selectedTab = i },
                        icon = { Icon(icon, contentDescription = label) },
                        label = {
                            Text(
                                text = label,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    )
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        Box(modifier = Modifier.padding(padding)) {
            saveableStateHolder.SaveableStateProvider(selectedTab) {
                when (selectedTab) {
                    0 -> StudentHomeScreen(state, viewModel)
                    1 -> StudentScheduleScreen(state)
                    2 -> StudentCoursesScreen(state, viewModel)
                    3 -> StudentCommunityScreen(state, viewModel)
                    4 -> StudentMoreScreen(state, viewModel, onSignOut, onThemeToggle, isDarkTheme)
                }
            }
        }
    }

    if (showNotifications) {
        NotificationsSheet(
            notifications = state.notifications,
            onMarkRead = { viewModel.markNotificationRead(it) },
            onDismiss = { showNotifications = false }
        )
    }
}

@Composable
private fun StudentCommunityScreen(state: StudentUiState, viewModel: StudentViewModel) {
    var subTab by rememberSaveable { mutableIntStateOf(0) }
    Column(modifier = Modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = subTab) {
            Tab(selected = subTab == 0, onClick = { subTab = 0 }, text = { Text("Announcements") })
            Tab(selected = subTab == 1, onClick = { subTab = 1 }, text = { Text("Chat") })
        }
        when (subTab) {
            0 -> AnnouncementsScreen(
                announcements = state.announcements,
                currentUserId = state.currentUser?.uid ?: "",
                currentUserName = state.currentUser?.fullName ?: "",
                canPost = false,
                targetRole = "student",
                onPost = { _, _ -> },
                onReply = { annId, msg -> viewModel.replyToAnnouncement(annId, msg) }
            )
            1 -> StudentChatScreen(state, viewModel)
        }
    }
}

private enum class StudentMoreDestination(val title: String) {
    HUB("More"),
    PROFILE("Profile"),
    NOTES("Notes"),
    TODO("To-Do List"),
    UNIVERSITY_INFO("University Info")
}

@Composable
private fun StudentMoreScreen(
    state: StudentUiState,
    viewModel: StudentViewModel,
    onSignOut: () -> Unit,
    onThemeToggle: () -> Unit,
    isDarkTheme: Boolean
) {
    var activeDestination by rememberSaveable { mutableStateOf(StudentMoreDestination.HUB) }

    if (activeDestination == StudentMoreDestination.HUB) {
        val items = listOf(
            Triple(StudentMoreDestination.PROFILE, Icons.Default.Person, "Profile, Academic Summary & Sign Out"),
            Triple(StudentMoreDestination.NOTES, Icons.Default.NoteAlt, "Personal study notes"),
            Triple(StudentMoreDestination.TODO, Icons.Default.Checklist, "Tasks and study checklist"),
            Triple(StudentMoreDestination.UNIVERSITY_INFO, Icons.Default.Info, "Campus guides and university info")
        )
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(items.size) { index ->
                val (dest, icon, subtitle) = items[index]
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { activeDestination = dest }
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp).fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(dest.title, style = MaterialTheme.typography.titleMedium)
                            Text(
                                subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(Icons.Default.ChevronRight, contentDescription = null)
                    }
                }
            }
        }
    } else {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                IconButton(onClick = { activeDestination = StudentMoreDestination.HUB }) {
                    Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                }
                Text(activeDestination.title, style = MaterialTheme.typography.titleLarge)
            }
            when (activeDestination) {
                StudentMoreDestination.PROFILE ->
                    StudentProfileScreen(state, onSignOut, onThemeToggle, isDarkTheme)
                StudentMoreDestination.NOTES ->
                    NotesScreen(state, viewModel)
                StudentMoreDestination.TODO ->
                    TodoScreen(state, viewModel)
                StudentMoreDestination.UNIVERSITY_INFO ->
                    UniversityInfoScreen(state, viewModel)
                StudentMoreDestination.HUB -> Unit
            }
        }
    }
}
